package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.model.StockAlertLevel
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.OrderFractionCalculator
import com.pedidos.proveedores.domain.model.classifyStockAlert
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.OrderDraftState
import com.pedidos.proveedores.ui.components.ManualOrderItemDialog
import com.pedidos.proveedores.ui.components.ProductThumbnail
import com.pedidos.proveedores.ui.components.QuantityInputDialog
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.WhatsAppGreen
import com.pedidos.proveedores.ui.theme.ZeroStockRed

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
  var quantityDialogProduct by remember { mutableStateOf<Producto?>(null) }

  if (proveedores.isEmpty()) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          Icons.Rounded.Storefront,
          contentDescription = null,
          modifier = Modifier.size(48.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          "Primero agrega un proveedor",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          "Crea tus proveedores y sube sus catálogos en PDF, Excel o CSV para armar pedidos en segundos.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onGoToProveedores) {
          Text("Ir a Proveedores")
        }
      }
    }
    return
  }

  val matchedProvResumen = proveedores.firstOrNull { it.proveedor.id == draft.proveedorId }
  val selectedProvResumen = matchedProvResumen ?: proveedores.first()
  val selectedProv = selectedProvResumen.proveedor

  androidx.compose.runtime.LaunchedEffect(matchedProvResumen, selectedProv.id) {
    if (matchedProvResumen == null) {
      onSelectProveedor(selectedProv.id)
    }
  }

  val provProducts = remember(allProductos, selectedProv.id) {
    allProductos.filter { it.proveedorId == selectedProv.id }
  }
  val latestPdf = remember(allCatalogos, selectedProv.id) {
    allCatalogos.firstOrNull { it.proveedorId == selectedProv.id && it.formato == CatalogoFormato.PDF }
  }

  val hasPosStockData = remember(provProducts) { provProducts.any { it.stockPos != null } }
  val outOfStockCount = remember(provProducts) {
    provProducts.count { it.stockPos != null && it.stockPos <= 0.0 }
  }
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
    if (q.length < 2) {
      ftsIds = null
    } else {
      val hits = onSearchProductsFts(q, selectedProv.id)
      ftsIds = hits.map { it.id }.toSet()
    }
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

  Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (draft.editingPedidoId != null) "Editando borrador" else "Armar Pedido",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Borrador guardado automáticamente",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onOpenBarcodeScanner,
            modifier = Modifier.size(34.dp),
          ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Escanear EAN", modifier = Modifier.size(19.dp))
          }
          IconButton(
            onClick = onOpenVoiceOrder,
            modifier = Modifier.size(34.dp),
          ) {
            Icon(Icons.Rounded.Mic, contentDescription = "Dictar pedido por voz", modifier = Modifier.size(19.dp))
          }
          if (latestPdf != null) {
            TextButton(
              onClick = { onOpenPdf(latestPdf.rutaLocal, latestPdf.nombreArchivo) },
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) {
              Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(3.dp))
              Text("PDF", style = MaterialTheme.typography.labelMedium)
            }
          }
          TextButton(
            onClick = { showManualDialog = true },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text("Manual", style = MaterialTheme.typography.labelMedium)
          }
          if (draft.itemCount > 0) {
            TextButton(
              onClick = { showClearConfirm = true },
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) {
              Text("Limpiar", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }

      // Selector horizontal de proveedor (con contador de borradores guardados por proveedor)
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp),
      ) {
        items(proveedores, key = { it.proveedor.id }) { item ->
          val draftCnt = draftCountsByProveedor[item.proveedor.id] ?: 0
          val chipText = if (draftCnt > 0) "${item.proveedor.nombre} ($draftCnt)" else item.proveedor.nombre
          FilterChip(
            selected = item.proveedor.id == selectedProv.id,
            onClick = { onSelectProveedor(item.proveedor.id) },
            shape = CircleShape,
            label = { Text(chipText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          )
        }
      }

      if (showClearConfirm) {
        AlertDialog(
          onDismissRequest = { showClearConfirm = false },
          title = { Text("Limpiar borrador") },
          text = { Text("Se quitarán los ${draft.itemCount} ítem(s) del borrador de ${selectedProv.nombre}.") },
          confirmButton = {
            Button(
              onClick = {
                showClearConfirm = false
                onClearDraft()
              }
            ) { Text("Limpiar") }
          },
          dismissButton = {
            TextButton(onClick = { showClearConfirm = false }) { Text("Cancelar") }
          },
        )
      }

      Spacer(Modifier.height(6.dp))

      // Buscador editorial redondeado
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Buscar en ${selectedProv.nombre}...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
        trailingIcon = if (searchQuery.isNotEmpty()) {
          {
            IconButton(onClick = { searchQuery = "" }) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
            }
          }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
      )

      Spacer(Modifier.height(4.dp))
      // Una sola fila horizontal para todos los filtros + prellenar bajo stock (ahorra ~56.dp fijos)
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        item {
          FilterChip(
            selected = onlySelected,
            onClick = { onlySelected = !onlySelected },
            label = { Text("En pedido (${draft.itemCount})") },
          )
        }
        if (hasPosStockData && outOfStockCount > 0) {
          item {
            FilterChip(
              selected = onlyOutOfStock,
              onClick = {
                onlyOutOfStock = !onlyOutOfStock
                if (onlyOutOfStock) onlyLowStock = false
              },
              leadingIcon = {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ZeroStockRed, modifier = Modifier.size(15.dp))
              },
              label = { Text("Agotados ($outOfStockCount)") },
            )
          }
        }
        if (hasPosStockData) {
          item {
            FilterChip(
              selected = onlyLowStock,
              onClick = {
                onlyLowStock = !onlyLowStock
                if (onlyLowStock) onlyOutOfStock = false
              },
              label = { Text("Por agotarse ($lowStockCount)") },
            )
          }
        }
        if (outOfStockCount > 0) {
          item {
            FilterChip(
              selected = false,
              onClick = {
                onPrefillOutOfStock()
                onlySelected = true
              },
              leadingIcon = {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ZeroStockRed, modifier = Modifier.size(15.dp))
              },
              label = { Text("Pedir agotados ($outOfStockCount)") },
            )
          }
        }
        if (lowStockCount > 0) {
          item {
            FilterChip(
              selected = false,
              onClick = {
                onPrefillLowStock()
                onlySelected = true
              },
              leadingIcon = {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(15.dp))
              },
              label = { Text("Prellenar ($lowStockCount)") },
            )
          }
        }
        item {
          FilterChip(
            selected = false,
            onClick = {
              onPrefillHabitual()
              onlySelected = true
            },
            leadingIcon = {
              Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(15.dp))
            },
            label = { Text("Habitual") },
          )
        }
      }

      // Barra de progreso hacia pedido mínimo del proveedor (USD y/o bultos)
      val minUsd = selectedProv.pedidoMinimoUsd
      val minBultos = selectedProv.pedidoMinimoBultos
      if (minUsd != null || minBultos != null) {
        val currentUsd = currentPedidoPreview?.totalEstimado ?: 0.0
        val currentBultos = currentPedidoPreview?.totalCantidad ?: 0.0
        val usdRatio = if (minUsd != null && minUsd > 0.0) (currentUsd / minUsd).toFloat().coerceIn(0f, 1f) else 1f
        val bultosRatio = if (minBultos != null && minBultos > 0.0) (currentBultos / minBultos).toFloat().coerceIn(0f, 1f) else 1f
        val progress = minOf(usdRatio, bultosRatio)
        val reached = (minUsd == null || currentUsd >= minUsd) && (minBultos == null || currentBultos >= minBultos)
        val barColor = if (reached) HealthyStockGreen else LowStockAmber

        Spacer(Modifier.height(6.dp))
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.dp, barColor.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = barColor,
                  modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                val statusText = if (reached) {
                  "Pedido mínimo alcanzado"
                } else {
                  buildList {
                    if (minUsd != null && currentUsd < minUsd) {
                      add("Faltan ${PriceParser.formatCurrency(minUsd - currentUsd)}")
                    }
                    if (minBultos != null && currentBultos < minBultos) {
                      add("Faltan ${PriceParser.formatQuantity(minBultos - currentBultos)} bultos")
                    }
                  }.joinToString(" · ")
                }
                Text(
                  text = statusText,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = barColor,
                )
              }
              val goalText = buildList {
                if (minUsd != null) add("${PriceParser.formatCurrency(currentUsd)} / ${PriceParser.formatCurrency(minUsd)}")
                if (minBultos != null) add("${PriceParser.formatQuantity(currentBultos)} / $minBultos b.")
              }.joinToString(" · ")
              Text(
                text = goalText,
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
                .height(6.dp)
                .clip(CircleShape),
            )
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(top = 4.dp, bottom = 14.dp),
    ) {
      if (provProducts.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                "${selectedProv.nombre} aún no tiene productos en su catálogo.",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                "Puedes subir su catálogo en PDF, Excel o CSV antes de pedir, o añadir ítems manualmente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onOpenProveedorCatalog(selectedProv.id) }) {
                  Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Subir catálogo")
                }
                OutlinedButton(onClick = { showManualDialog = true }) {
                  Text("+ Ítem manual")
                }
              }
            }
          }
        }
      } else if (filteredProducts.isEmpty()) {
        item {
          Text(
            text = if (onlySelected) "Todavía no agregaste productos de este catálogo."
            else "No se encontraron productos para \"$searchQuery\".",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp),
          )
        }
      } else {
        items(filteredProducts, key = { "order_prod_${it.id}" }) { producto ->
          val qty = draft.quantitiesByProductId[producto.id] ?: 0.0
          val effectivePrice = draft.effectivePriceFor(producto)
          val effectiveUnit = draft.effectiveUnitFor(producto)
          val effectiveMin = maxOf(
            lowStockThreshold,
            producto.isaacPosId?.let { posMinStockById[it] } ?: lowStockThreshold,
          )
          ProductOrderCard(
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

      // Ítems manuales fuera de catálogo
      if (draft.manualItems.isNotEmpty()) {
        item {
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Ítems manuales (${draft.manualItems.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        itemsIndexed(draft.manualItems) { index, item ->
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(item.nombre, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                val qtyLine = buildString {
                  append("${PriceParser.formatQuantity(item.cantidad)} ${item.unidad}")
                  item.precioUnitario?.let { append(" · ${PriceParser.formatCurrency(it)}") }
                }
                Text(
                  qtyLine,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { onRemoveManualItem(index) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar")
              }
            }
          }
        }
      }

      // Notas del pedido
      item {
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
          value = draft.notas,
          onValueChange = onNotesChange,
          label = { Text("Notas para el proveedor (opcional)") },
          placeholder = { Text("Ej. Entregar mañana antes de las 11hs") },
          maxLines = 3,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // Tarjeta inferior editorial con totales y botones de envío (flotando limpia sobre el Dock)
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      shadowElevation = 4.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val itemsCount = currentPedidoPreview?.items?.size ?: 0
          val totalQty = currentPedidoPreview?.totalCantidad ?: 0.0
          Text(
            text = "$itemsCount producto(s) · Cant.: ${PriceParser.formatQuantity(totalQty)}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
          )
          currentPedidoPreview?.totalEstimado?.let { total ->
            Text(
              text = "Est.: ${PriceParser.formatCurrency(total)}",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onSaveDraft,
            enabled = draft.itemCount > 0,
            modifier = Modifier.weight(0.42f),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Borrador")
          }
          Button(
            onClick = onOpenWhatsAppPreview,
            enabled = draft.itemCount > 0,
            colors = ButtonDefaults.buttonColors(
              containerColor = WhatsAppGreen,
              contentColor = Color.White,
            ),
            modifier = Modifier.weight(0.58f),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Enviar WhatsApp")
          }
        }
      }
    }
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
private fun ProductOrderCard(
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

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
      } else {
        MaterialTheme.colorScheme.surface
      }
    ),
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onQuantityClick),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 13.dp, vertical = 11.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (!producto.imagenRuta.isNullOrBlank()) {
          ProductThumbnail(
            imagePath = producto.imagenRuta,
            contentDescription = producto.nombre,
            size = 42.dp,
          )
          Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = producto.nombre,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          val subtitle = buildList {
            add(effectiveUnit.ifBlank { "u" })
            if (effectivePrice != null) add(PriceParser.formatCurrency(effectivePrice))
            if (isSelected && effectivePrice != null && quantity != 1.0) {
              add("= ${PriceParser.formatCurrency(effectivePrice * quantity)}")
            }
          }.joinToString(" · ")
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (isFractioned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isFractioned) FontWeight.SemiBold else FontWeight.Normal,
          )
          if (producto.stockPos != null) {
            Spacer(Modifier.height(3.dp))
            StockPosBadge(stock = producto.stockPos, isLow = producto.stockPos <= lowStockThreshold)
          }
        }
        Spacer(Modifier.width(6.dp))
        if (!isSelected) {
          FilledTonalButton(
            onClick = onIncrement,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("Pedir", style = MaterialTheme.typography.labelLarge)
          }
        } else {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            FilledTonalIconButton(onClick = onDecrement, modifier = Modifier.size(32.dp)) {
              Icon(Icons.Rounded.Remove, contentDescription = "Restar", modifier = Modifier.size(16.dp))
            }
            Surface(
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.clickable(onClick = onQuantityClick),
            ) {
              Text(
                text = PriceParser.formatQuantity(quantity),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              )
            }
            FilledIconButton(onClick = onIncrement, modifier = Modifier.size(32.dp)) {
              Icon(Icons.Rounded.Add, contentDescription = "Sumar", modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      // Selector rápido de fracción en 1 toque cuando el producto ya está en el pedido
      if (isSelected) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OrderFraction.entries.forEach { frac ->
            val selectedFrac = activeFraction == frac
            Surface(
              onClick = { onSelectFraction(frac) },
              shape = CircleShape,
              color = if (selectedFrac) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.surface
              },
              border = BorderStroke(
                1.dp,
                if (selectedFrac) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier.weight(1f),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
              ) {
                Text(
                  text = frac.shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selectedFrac) FontWeight.Bold else FontWeight.Medium,
                  color = if (selectedFrac) {
                    MaterialTheme.colorScheme.onPrimary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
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
