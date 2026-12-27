package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.OrderFractionCalculator
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.model.StockAlertLevel
import com.pedidos.proveedores.domain.model.classifyStockAlert
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.OrderDraftState
import com.pedidos.proveedores.ui.components.EditorialSectionHeader
import com.pedidos.proveedores.ui.components.IndustrialSurfaceGroup
import com.pedidos.proveedores.ui.components.ManualOrderItemDialog
import com.pedidos.proveedores.ui.components.ProductThumbnail
import com.pedidos.proveedores.ui.components.QuantityInputDialog
import com.pedidos.proveedores.ui.components.StatusDotLabel
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed

/**
 * Pestaña 1 — Pedir (Industrial Pro):
 * Selector desplegable compacto de proveedor + acciones secundarias agrupadas en menú ⋮
 * para liberar espacio vertical real y mostrar más productos en pantalla.
 */
@Composable
fun NuevoPedidoScreen(
  proveedores: List<ProveedorResumen>,
  allProductos: List<Producto>,
  allCatalogos: List<CatalogoArchivo>,
  draft: OrderDraftState,
  currentPedidoPreview: Pedido?,
  lowStockThreshold: Double = 5.0,
  posMinStockById: Map<String, Double> = emptyMap(),
  draftCountsByProveedor: Map<Long, Int> = emptyMap(),
  onSelectProveedor: (Long) -> Unit,
  onOpenBarcodeScanner: () -> Unit = {},
  onOpenVoiceOrder: () -> Unit = {},
  onIncrementProduct: (Producto) -> Unit,
  onDecrementProduct: (Producto) -> Unit,
  onSelectProductFraction: (Producto, OrderFraction) -> Unit,
  onSetProductQuantityAndPrice: (Producto, Double, Double?, String?, Boolean) -> Unit,
  onAddManualItem: (nombre: String, cantidad: Double, unidad: String, precio: Double?) -> Unit,
  onRemoveManualItem: (Int) -> Unit,
  onNotesChange: (String) -> Unit,
  onClearDraft: () -> Unit,
  onOpenProveedorCatalog: (Long) -> Unit,
  onOpenPdf: (rutaLocal: String, titulo: String) -> Unit,
  onSaveDraft: () -> Unit,
  onOpenWhatsAppPreview: () -> Unit,
  onGoToProveedores: () -> Unit,
  onPrefillLowStock: () -> Unit = {},
  onPrefillOutOfStock: () -> Unit = {},
  onPrefillHabitual: () -> Unit = {},
  onSearchProductsFts: suspend (query: String, proveedorId: Long) -> List<Producto> = { _, _ -> emptyList() },
  modifier: Modifier = Modifier,
) {
  var searchQuery by remember { mutableStateOf("") }
  var onlySelected by remember { mutableStateOf(false) }
  var onlyOutOfStock by remember { mutableStateOf(false) }
  var onlyLowStock by remember { mutableStateOf(false) }
  var showManualDialog by remember { mutableStateOf(false) }
  var showClearConfirm by remember { mutableStateOf(false) }
  var showProviderMenu by remember { mutableStateOf(false) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var quantityDialogProduct by remember { mutableStateOf<Producto?>(null) }

  if (proveedores.isEmpty()) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          Icons.Rounded.Storefront,
          contentDescription = null,
          modifier = Modifier.size(36.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Primero agrega un proveedor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
          "Crea tus proveedores en Resumen o sincroniza desde Isaac POS en Ajustes.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onGoToProveedores,
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
          ),
          shape = RoundedCornerShape(8.dp),
        ) { Text("Ir a Resumen") }
      }
    }
    return
  }

  val matchedProvResumen = proveedores.firstOrNull { it.proveedor.id == draft.proveedorId }
  val selectedProvResumen = matchedProvResumen ?: proveedores.first()
  val selectedProv = selectedProvResumen.proveedor

  LaunchedEffect(matchedProvResumen, selectedProv.id) {
    if (matchedProvResumen == null) onSelectProveedor(selectedProv.id)
  }

  val provProducts = remember(allProductos, selectedProv.id) {
    allProductos.filter { it.proveedorId == selectedProv.id }
  }
  val latestPdf = remember(allCatalogos, selectedProv.id) {
    allCatalogos.firstOrNull { it.proveedorId == selectedProv.id && it.formato == CatalogoFormato.PDF }
  }

  val hasPosStockData = remember(provProducts) { provProducts.any { it.stockPos != null } }
  val outOfStockCount = remember(provProducts) { provProducts.count { it.stockPos != null && it.stockPos <= 0.0 } }
  val lowStockCount = remember(provProducts, lowStockThreshold, posMinStockById) {
    provProducts.count { prod ->
      val minPos = prod.isaacPosId?.let { posMinStockById[it] }
      val level = classifyStockAlert(prod.stockPos, minPos, lowStockThreshold)
      level == StockAlertLevel.AGOTADO || level == StockAlertLevel.POR_AGOTARSE
    }
  }

  var ftsIds by remember { mutableStateOf<Set<Long>?>(null) }
  LaunchedEffect(searchQuery, selectedProv.id, provProducts) {
    val q = searchQuery.trim()
    ftsIds = if (q.length < 2) null else onSearchProductsFts(q, selectedProv.id).map { it.id }.toSet()
  }

  val filteredProducts = remember(
    provProducts,
    searchQuery,
    ftsIds,
    onlySelected,
    onlyOutOfStock,
    onlyLowStock,
    lowStockThreshold,
    posMinStockById,
    draft.quantitiesByProductId,
  ) {
    val q = searchQuery.trim()
    val ftsSet = ftsIds
    provProducts.filter { prod ->
      val matchesFilter = !onlySelected || (draft.quantitiesByProductId[prod.id] ?: 0.0) > 0.0
      val minPos = prod.isaacPosId?.let { posMinStockById[it] }
      val level = classifyStockAlert(prod.stockPos, minPos, lowStockThreshold)
      val matchesOut = !onlyOutOfStock || level == StockAlertLevel.AGOTADO
      val matchesLowStock = !onlyLowStock || (level == StockAlertLevel.AGOTADO || level == StockAlertLevel.POR_AGOTARSE)
      val matchesQuery = q.isEmpty() || if (ftsSet != null && ftsSet.isNotEmpty()) {
        prod.id in ftsSet
      } else {
        val low = q.lowercase()
        prod.nombre.lowercase().contains(low) ||
          prod.codigo.lowercase().contains(low) ||
          prod.categoria.lowercase().contains(low)
      }
      matchesFilter && matchesOut && matchesLowStock && matchesQuery
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
  ) {
    // 1. Cabecera ultra-compacta: selector desplegable de proveedor + EAN + Voz + Menú ⋮
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(modifier = Modifier.weight(1f)) {
          Surface(
            onClick = { showProviderMenu = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (draft.editingPedidoId != null) "Editando borrador" else "Proveedor",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val cnt = draftCountsByProveedor[selectedProv.id] ?: 0
                Text(
                  text = if (cnt > 0) "${selectedProv.nombre} ($cnt)" else selectedProv.nombre,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Cambiar proveedor",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          DropdownMenu(expanded = showProviderMenu, onDismissRequest = { showProviderMenu = false }) {
            proveedores.forEach { item ->
              val dCnt = draftCountsByProveedor[item.proveedor.id] ?: 0
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (dCnt > 0) "${item.proveedor.nombre} ($dCnt)" else item.proveedor.nombre,
                    fontWeight = if (item.proveedor.id == selectedProv.id) FontWeight.SemiBold else FontWeight.Normal,
                  )
                },
                onClick = {
                  showProviderMenu = false
                  onSelectProveedor(item.proveedor.id)
                },
              )
            }
          }
        }

        Surface(
          onClick = onOpenBarcodeScanner,
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.size(38.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Escanear EAN", modifier = Modifier.size(18.dp))
          }
        }
        Surface(
          onClick = onOpenVoiceOrder,
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.size(38.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Mic, contentDescription = "Dictar por voz", modifier = Modifier.size(18.dp))
          }
        }
        Box {
          Surface(
            onClick = { showMoreMenu = true },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Rounded.MoreVert, contentDescription = "Más acciones", modifier = Modifier.size(18.dp))
            }
          }
          DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
            DropdownMenuItem(
              text = { Text("Agregar ítem manual") },
              onClick = { showMoreMenu = false; showManualDialog = true },
            )
            if (outOfStockCount > 0) {
              DropdownMenuItem(
                text = { Text("Prellenar agotados ($outOfStockCount)") },
                onClick = { showMoreMenu = false; onPrefillOutOfStock(); onlySelected = true },
              )
            }
            if (lowStockCount > 0) {
              DropdownMenuItem(
                text = { Text("Prellenar bajo mínimo ($lowStockCount)") },
                onClick = { showMoreMenu = false; onPrefillLowStock(); onlySelected = true },
              )
            }
            DropdownMenuItem(
              text = { Text("Prellenar pedido habitual") },
              onClick = { showMoreMenu = false; onPrefillHabitual(); onlySelected = true },
            )
            if (latestPdf != null) {
              DropdownMenuItem(
                text = { Text("Ver catálogo PDF") },
                onClick = { showMoreMenu = false; onOpenPdf(latestPdf.rutaLocal, latestPdf.nombreArchivo) },
              )
            }
            if (draft.itemCount > 0) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              DropdownMenuItem(
                text = { Text("Limpiar borrador", color = ZeroStockRed) },
                onClick = { showMoreMenu = false; showClearConfirm = true },
              )
            }
          }
        }
      }

      // 2. Buscador + filtros minimalistas en línea
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Buscar producto o código...", style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
        trailingIcon = if (searchQuery.isNotEmpty()) {
          {
            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(30.dp)) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar", modifier = Modifier.size(16.dp))
            }
          }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
      )

      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
          CompactFilterPill(
            text = "En pedido (${draft.itemCount})",
            selected = onlySelected,
            onClick = { onlySelected = !onlySelected },
          )
        }
        if (hasPosStockData && outOfStockCount > 0) {
          item {
            CompactFilterPill(
              text = "Agotados ($outOfStockCount)",
              selected = onlyOutOfStock,
              dotColor = ZeroStockRed,
              onClick = {
                onlyOutOfStock = !onlyOutOfStock
                if (onlyOutOfStock) onlyLowStock = false
              },
            )
          }
        }
        if (hasPosStockData && lowStockCount > 0) {
          item {
            CompactFilterPill(
              text = "Bajo mín. ($lowStockCount)",
              selected = onlyLowStock,
              dotColor = LowStockAmber,
              onClick = {
                onlyLowStock = !onlyLowStock
                if (onlyLowStock) onlyOutOfStock = false
              },
            )
          }
        }
      }

      // 3. Indicador discreto de pedido mínimo si aplica
      val minUsd = selectedProv.pedidoMinimoUsd
      val minBultos = selectedProv.pedidoMinimoBultos
      if (minUsd != null || minBultos != null) {
        val currentUsd = currentPedidoPreview?.totalEstimado ?: 0.0
        val currentBultos = currentPedidoPreview?.totalCantidad ?: 0.0
        val usdRatio = if (minUsd != null && minUsd > 0.0) (currentUsd / minUsd).toFloat().coerceIn(0f, 1f) else 1f
        val bultosRatio = if (minBultos != null && minBultos > 0.0) (currentBultos / minBultos).toFloat().coerceIn(0f, 1f) else 1f
        val progress = minOf(usdRatio, bultosRatio)
        val reached = (minUsd == null || currentUsd >= minUsd) && (minBultos == null || currentBultos >= minBultos)
        val barColor = if (reached) HealthyStockGreen else MaterialTheme.colorScheme.primary
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = if (reached) "Mínimo alcanzado" else buildList {
                if (minUsd != null && currentUsd < minUsd) add("Faltan ${PriceParser.formatCurrency(minUsd - currentUsd)}")
                if (minBultos != null && currentBultos < minBultos) add("Faltan ${PriceParser.formatQuantity(minBultos - currentBultos)} b.")
              }.joinToString(" · "),
              style = MaterialTheme.typography.labelSmall,
              color = if (reached) HealthyStockGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = buildList {
                if (minUsd != null) add("${PriceParser.formatCurrency(currentUsd)} / ${PriceParser.formatCurrency(minUsd)}")
                if (minBultos != null) add("${PriceParser.formatQuantity(currentBultos)} / $minBultos b.")
              }.joinToString(" · "),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          LinearProgressIndicator(
            progress = { progress },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
              .fillMaxWidth()
              .height(3.dp)
              .clip(RoundedCornerShape(2.dp)),
          )
        }
      }
    }

    // 4. Catálogo continuo tipo registro (ledger)
    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp),
    ) {
      if (provProducts.isEmpty()) {
        item {
          IndustrialSurfaceGroup {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("${selectedProv.nombre} aún no tiene catálogo.", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              Text(
                "Sube su PDF, Excel o CSV antes de pedir, o agrega productos manualmente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onOpenProveedorCatalog(selectedProv.id) },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                  ),
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Subir catálogo")
                }
                OutlinedButton(onClick = { showManualDialog = true }, shape = RoundedCornerShape(8.dp)) {
                  Text("Ítem manual")
                }
              }
            }
          }
        }
      } else if (filteredProducts.isEmpty()) {
        item {
          Text(
            text = if (onlySelected) "Todavía no agregaste productos a este pedido."
            else "No hay productos para \"$searchQuery\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        }
      } else {
        item {
          IndustrialSurfaceGroup {
            filteredProducts.forEachIndexed { idx, producto ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              val qty = draft.quantitiesByProductId[producto.id] ?: 0.0
              val effectivePrice = draft.effectivePriceFor(producto)
              val effectiveUnit = draft.effectiveUnitFor(producto)
              val effectiveMin = maxOf(
                lowStockThreshold,
                producto.isaacPosId?.let { posMinStockById[it] } ?: lowStockThreshold,
              )
              ProductOrderLedgerRow(
                producto = producto,
                effectiveUnit = effectiveUnit,
                effectivePrice = effectivePrice,
                lowStockThreshold = effectiveMin,
                quantity = qty,
                onIncrement = { onIncrementProduct(producto) },
                onDecrement = { onDecrementProduct(producto) },
                onSelectFraction = { fraction -> onSelectProductFraction(producto, fraction) },
                onQuantityClick = { quantityDialogProduct = producto },
              )
            }
          }
        }
      }

      if (draft.manualItems.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EditorialSectionHeader("Ítems manuales (${draft.manualItems.size})")
            IndustrialSurfaceGroup {
              draft.manualItems.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.nombre, style = MaterialTheme.typography.titleSmall)
                    val line = buildString {
                      append("${PriceParser.formatQuantity(item.cantidad)} ${item.unidad}")
                      item.precioUnitario?.let { append(" · ${PriceParser.formatCurrency(it)}") }
                    }
                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  IconButton(onClick = { onRemoveManualItem(index) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
      }

      item {
        OutlinedTextField(
          value = draft.notas,
          onValueChange = onNotesChange,
          label = { Text("Notas para el proveedor (opcional)") },
          placeholder = { Text("Ej. Entregar mañana antes de las 11am") },
          maxLines = 2,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // 5. Barra inferior plana fija con línea 1dp (cero sombra ni cápsula)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface),
    ) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val itemsCount = currentPedidoPreview?.items?.size ?: 0
          Text(
            text = "$itemsCount ítem(s) · Total est.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = currentPedidoPreview?.totalEstimado?.let { PriceParser.formatCurrency(it) } ?: "$0.00",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        OutlinedButton(
          onClick = onSaveDraft,
          enabled = draft.itemCount > 0,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Text("Borrador")
        }
        Button(
          onClick = onOpenWhatsAppPreview,
          enabled = draft.itemCount > 0,
          shape = RoundedCornerShape(8.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
          ),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Enviar")
        }
      }
    }
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Limpiar borrador") },
      text = { Text("Se quitarán los ${draft.itemCount} ítem(s) del borrador de ${selectedProv.nombre}.") },
      confirmButton = {
        Button(onClick = { showClearConfirm = false; onClearDraft() }) { Text("Limpiar") }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text("Cancelar") }
      },
    )
  }

  if (showManualDialog) {
    ManualOrderItemDialog(
      onDismiss = { showManualDialog = false },
      onAdd = { nombre, cantidad, unidad, precio ->
        showManualDialog = false
        onAddManualItem(nombre, cantidad, unidad, precio)
      },
    )
  }

  quantityDialogProduct?.let { prod ->
    QuantityInputDialog(
      producto = prod,
      currentQuantity = draft.quantitiesByProductId[prod.id] ?: 0.0,
      currentUnitPrice = draft.effectivePriceFor(prod),
      currentUnit = draft.effectiveUnitFor(prod),
      onDismiss = { quantityDialogProduct = null },
      onConfirm = { newQty, newPrice, customUnit, saveToCatalog ->
        quantityDialogProduct = null
        onSetProductQuantityAndPrice(prod, newQty, newPrice, customUnit, saveToCatalog)
      },
    )
  }
}

@Composable
private fun CompactFilterPill(
  text: String,
  selected: Boolean,
  dotColor: Color? = null,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(6.dp),
    color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      1.dp,
      if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (dotColor != null && !selected) {
        Box(
          modifier = Modifier
            .size(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(dotColor),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun ProductOrderLedgerRow(
  producto: Producto,
  effectiveUnit: String,
  effectivePrice: Double?,
  lowStockThreshold: Double,
  quantity: Double,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onSelectFraction: (OrderFraction) -> Unit,
  onQuantityClick: () -> Unit,
) {
  val isSelected = quantity > 0.0
  val activeFraction = remember(effectiveUnit, producto.unidad) {
    OrderFractionCalculator.detectActiveFraction(effectiveUnit, producto.unidad)
  }
  val isFractioned = !effectiveUnit.trim().equals(producto.unidad.trim(), ignoreCase = true)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else Color.Transparent
      )
      .clickable(onClick = onQuantityClick)
      .padding(horizontal = 13.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      if (!producto.imagenRuta.isNullOrBlank()) {
        ProductThumbnail(
          imagePath = producto.imagenRuta,
          contentDescription = producto.nombre,
          size = 38.dp,
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = producto.nombre,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val line = buildList {
            add(effectiveUnit.ifBlank { "u" })
            effectivePrice?.let { add(PriceParser.formatCurrency(it)) }
          }.joinToString(" · ")
          Text(
            text = line,
            style = MaterialTheme.typography.bodySmall,
            color = if (isFractioned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (producto.stockPos != null) {
            val stDot = when {
              producto.stockPos <= 0.0 -> ZeroStockRed
              producto.stockPos <= lowStockThreshold -> LowStockAmber
              else -> HealthyStockGreen
            }
            StatusDotLabel(
              text = if (producto.stockPos <= 0.0) "0" else PriceParser.formatQuantity(producto.stockPos),
              dotColor = stDot,
              textColor = if (producto.stockPos <= 0.0) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      if (!isSelected) {
        Surface(
          onClick = onIncrement,
          shape = RoundedCornerShape(7.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
            Text("Pedir", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
          }
        }
      } else {
        Surface(
          shape = RoundedCornerShape(7.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(29.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onDecrement),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Rounded.Remove, contentDescription = "Restar", modifier = Modifier.size(15.dp))
            }
            Text(
              text = PriceParser.formatQuantity(quantity),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier
                .clickable(onClick = onQuantityClick)
                .padding(horizontal = 10.dp),
            )
            Box(
              modifier = Modifier
                .size(29.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onIncrement),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "Sumar", modifier = Modifier.size(15.dp))
            }
          }
        }
      }
    }

    // Control segmentado sobrio para fraccionar (Unidad · ½ Caja · Paq. · Bulto)
    if (isSelected) {
      Surface(
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          OrderFraction.entries.forEach { frac ->
            val sel = activeFraction == frac
            Surface(
              onClick = { onSelectFraction(frac) },
              shape = RoundedCornerShape(5.dp),
              color = if (sel) MaterialTheme.colorScheme.surface else Color.Transparent,
              border = if (sel) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
              modifier = Modifier.weight(1f),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 5.dp),
              ) {
                Text(
                  text = frac.shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                  color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }
}
