package com.pedidos.proveedores.ui

import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.OrderFractionCalculator
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Producto
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class PersistedManualItem(
  val codigo: String = "",
  val nombre: String,
  val unidad: String = "u",
  val precioUnitario: Double? = null,
  val cantidad: Double,
)

@Serializable
internal data class PersistedOrderDraft(
  val editingPedidoId: Long? = null,
  val proveedorId: Long? = null,
  val quantitiesByProductId: Map<Long, Double> = emptyMap(),
  val customPricesByProductId: Map<Long, Double> = emptyMap(),
  val customUnitsByProductId: Map<Long, String> = emptyMap(),
  val clearedPriceProductIds: Set<Long> = emptySet(),
  val manualItems: List<PersistedManualItem> = emptyList(),
  val notas: String = "",
  val incluirPrecios: Boolean = false,
)

/**
 * Controlador puro de lógica multi-borrador por proveedor.
 * Permite conservar un carrito independiente para cada distribuidor en memoria y SQLite (`order_drafts`)
 * sin que cambiar de proveedor borre los productos que ya habías elegido.
 */
class OrderDraftController {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val draftsByProveedor = mutableMapOf<Long, OrderDraftState>()

  fun hasContent(draft: OrderDraftState): Boolean =
    draft.itemCount > 0 || draft.notas.isNotBlank() || draft.editingPedidoId != null

  fun hydrateAll(rawByProveedor: Map<Long, String>, validProveedorIds: Set<Long>): Map<Long, OrderDraftState> {
    draftsByProveedor.clear()
    for ((provId, raw) in rawByProveedor) {
      if (provId != 0L && provId !in validProveedorIds) continue
      val decoded = decodeDraft(raw) ?: continue
      val resolvedProv = decoded.proveedorId ?: provId.takeIf { it > 0L } ?: continue
      if (resolvedProv in validProveedorIds && hasContent(decoded)) {
        draftsByProveedor[resolvedProv] = decoded.copy(proveedorId = resolvedProv)
      }
    }
    return draftsByProveedor.toMap()
  }

  fun store(draft: OrderDraftState) {
    val provId = draft.proveedorId ?: return
    if (hasContent(draft)) {
      draftsByProveedor[provId] = draft
    } else {
      draftsByProveedor.remove(provId)
    }
  }

  fun getForProveedor(proveedorId: Long): OrderDraftState? = draftsByProveedor[proveedorId]

  fun removeForProveedor(proveedorId: Long) {
    draftsByProveedor.remove(proveedorId)
  }

  fun draftCountsByProveedor(): Map<Long, Int> =
    draftsByProveedor.mapValues { it.value.itemCount }.filterValues { it > 0 }

  fun encodeDraft(draft: OrderDraftState): String? {
    if (!hasContent(draft)) return null
    val payload = PersistedOrderDraft(
      editingPedidoId = draft.editingPedidoId,
      proveedorId = draft.proveedorId,
      quantitiesByProductId = draft.quantitiesByProductId,
      customPricesByProductId = draft.customPricesByProductId,
      customUnitsByProductId = draft.customUnitsByProductId,
      clearedPriceProductIds = draft.clearedPriceProductIds,
      manualItems = draft.manualItems.map {
        PersistedManualItem(
          codigo = it.codigo,
          nombre = it.nombre,
          unidad = it.unidad,
          precioUnitario = it.precioUnitario,
          cantidad = it.cantidad,
        )
      },
      notas = draft.notas,
      incluirPrecios = draft.incluirPrecios,
    )
    return runCatching { json.encodeToString(payload) }.getOrNull()
  }

  fun decodeDraft(raw: String): OrderDraftState? {
    val persisted = runCatching { json.decodeFromString<PersistedOrderDraft>(raw) }.getOrNull() ?: return null
    return OrderDraftState(
      editingPedidoId = persisted.editingPedidoId,
      proveedorId = persisted.proveedorId,
      quantitiesByProductId = persisted.quantitiesByProductId,
      customPricesByProductId = persisted.customPricesByProductId,
      customUnitsByProductId = persisted.customUnitsByProductId,
      clearedPriceProductIds = persisted.clearedPriceProductIds,
      manualItems = persisted.manualItems.map {
        PedidoItem(
          codigo = it.codigo,
          nombre = it.nombre,
          unidad = it.unidad,
          precioUnitario = it.precioUnitario,
          cantidad = it.cantidad,
        )
      },
      notas = persisted.notas,
      incluirPrecios = persisted.incluirPrecios,
    )
  }

  fun applyFraction(base: OrderDraftState, producto: Producto, fraction: OrderFraction): OrderDraftState {
    val resolved = OrderFractionCalculator.resolve(producto, fraction)
    val currentQty = base.quantitiesByProductId[producto.id] ?: 0.0
    val updatedQty = if (currentQty <= 0.0) {
      base.quantitiesByProductId + (producto.id to 1.0)
    } else {
      base.quantitiesByProductId
    }
    val updatedUnits = if (resolved.isCatalogBaseUnit && resolved.unitLabel.equals(producto.unidad.trim(), ignoreCase = true)) {
      base.customUnitsByProductId - producto.id
    } else {
      base.customUnitsByProductId + (producto.id to resolved.unitLabel)
    }
    val (updatedPrices, updatedCleared) = when {
      resolved.isCatalogBaseUnit -> {
        (base.customPricesByProductId - producto.id) to (base.clearedPriceProductIds - producto.id)
      }
      resolved.estimatedPrice != null -> {
        (base.customPricesByProductId + (producto.id to resolved.estimatedPrice)) to (base.clearedPriceProductIds - producto.id)
      }
      else -> {
        (base.customPricesByProductId - producto.id) to (base.clearedPriceProductIds + producto.id)
      }
    }
    return base.copy(
      proveedorId = producto.proveedorId,
      quantitiesByProductId = updatedQty,
      customPricesByProductId = updatedPrices,
      customUnitsByProductId = updatedUnits,
      clearedPriceProductIds = updatedCleared,
    )
  }

  fun draftFromPedido(
    pedido: Pedido,
    provProducts: Map<Long, Producto>,
    asDuplicate: Boolean,
  ): OrderDraftState {
    val quantities = mutableMapOf<Long, Double>()
    val customPrices = mutableMapOf<Long, Double>()
    val customUnits = mutableMapOf<Long, String>()
    val clearedPrices = mutableSetOf<Long>()
    val manuals = mutableListOf<PedidoItem>()

    for (item in pedido.items) {
      val prodId = item.productoId
      val prod = prodId?.let { provProducts[it] }
      if (prodId != null && prod != null) {
        quantities[prodId] = (quantities[prodId] ?: 0.0) + item.cantidad
        if (item.precioUnitario != null) {
          customPrices[prodId] = item.precioUnitario
          clearedPrices.remove(prodId)
        } else if (prod.precio != null) {
          clearedPrices.add(prodId)
        }
        val cleanItemUnit = item.unidad.trim()
        if (cleanItemUnit.isNotBlank() && !cleanItemUnit.equals(prod.unidad.trim(), ignoreCase = true)) {
          customUnits[prodId] = cleanItemUnit
        }
      } else {
        manuals.add(item.copy(id = 0L, pedidoId = 0L))
      }
    }

    return OrderDraftState(
      editingPedidoId = if (asDuplicate) null else pedido.id,
      proveedorId = pedido.proveedorId,
      quantitiesByProductId = quantities,
      customPricesByProductId = customPrices,
      customUnitsByProductId = customUnits,
      clearedPriceProductIds = clearedPrices,
      manualItems = manuals,
      notas = pedido.notas,
      incluirPrecios = pedido.incluirPrecios,
    )
  }
}
