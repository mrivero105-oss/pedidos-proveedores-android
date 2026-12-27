package com.pedidos.proveedores.domain.barcode

import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor

data class BarcodeMatchResult(
  val normalizedCode: String,
  val localProducts: List<Pair<Producto, Proveedor?>>,
  val posProduct: IsaacPosProducto?,
) {
  val hasAnyMatch: Boolean get() = localProducts.isNotEmpty() || posProduct != null
}

/**
 * Normaliza y busca códigos de barras (EAN-13, UPC-A, EAN-8, SKU) contra el catálogo local
 * y el caché de Isaac POS. En comparación de proveedores ordena primero los de menor costo.
 */
object BarcodeCatalogLookup {

  fun normalizeBarcode(raw: String): String {
    val trimmed = raw.trim()
    val digits = trimmed.filter { it.isDigit() }
    if (digits.length == 12 && trimmed.all { it.isDigit() || it.isWhitespace() || it == '-' }) {
      // UPC-A de 12 dígitos equivalente a EAN-13 con cero inicial
      return "0$digits"
    }
    return if (digits.length in 8..14 && trimmed.all { it.isDigit() || it.isWhitespace() || it == '-' }) {
      digits
    } else {
      trimmed.lowercase()
    }
  }

  fun codesMatch(candidate: String, scannedNormalized: String): Boolean {
    if (candidate.isBlank() || scannedNormalized.isBlank()) return false
    val normCand = normalizeBarcode(candidate)
    if (normCand == scannedNormalized) return true
    val candDigits = normCand.filter { it.isDigit() }.trimStart('0')
    val scanDigits = scannedNormalized.filter { it.isDigit() }.trimStart('0')
    return candDigits.length >= 6 && candDigits == scanDigits
  }

  fun lookup(
    rawCode: String,
    productos: List<Producto>,
    proveedores: List<Proveedor>,
    posProducts: List<IsaacPosProducto>,
  ): BarcodeMatchResult {
    val norm = normalizeBarcode(rawCode)
    if (norm.isBlank()) {
      return BarcodeMatchResult(norm, emptyList(), null)
    }
    val provById = proveedores.associateBy { it.id }
    val posMatch = posProducts.firstOrNull { codesMatch(it.codigoBarra, norm) }
    val matchingProds = productos
      .filter { p ->
        codesMatch(p.codigo, norm) || (posMatch != null && p.isaacPosId == posMatch.productoId)
      }
      .sortedWith(compareBy<Producto> { it.precio == null }.thenBy { it.precio ?: Double.MAX_VALUE })
      .map { p -> p to provById[p.proveedorId] }

    return BarcodeMatchResult(
      normalizedCode = norm,
      localProducts = matchingProds,
      posProduct = posMatch,
    )
  }

  fun matchOrderItem(
    rawCode: String,
    items: List<PedidoItem>,
  ): PedidoItem? {
    val norm = normalizeBarcode(rawCode)
    if (norm.isBlank()) return null
    return items.firstOrNull { codesMatch(it.codigo, norm) }
  }
}
