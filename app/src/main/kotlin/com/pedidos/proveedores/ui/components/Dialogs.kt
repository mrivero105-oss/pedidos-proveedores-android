package com.pedidos.proveedores.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.OrderFractionCalculator
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.parser.PriceParser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProveedorFormDialog(
  initial: Proveedor? = null,
  onDismiss: () -> Unit,
  onSave: (Proveedor) -> Unit,
) {
  var nombre by remember { mutableStateOf(initial?.nombre.orEmpty()) }
  var telefono by remember { mutableStateOf(initial?.telefonoWhatsApp.orEmpty()) }
  var notas by remember { mutableStateOf(initial?.notas.orEmpty()) }
  var pedidoMinUsdText by remember {
    mutableStateOf(initial?.pedidoMinimoUsd?.let { PriceParser.formatQuantity(it) }.orEmpty())
  }
  var pedidoMinBultosText by remember {
    mutableStateOf(initial?.pedidoMinimoBultos?.toString().orEmpty())
  }
  var diasPedido by remember { mutableStateOf(initial?.diasPedidoSet() ?: emptySet()) }
  var diasDespacho by remember { mutableStateOf(initial?.diasDespachoSet() ?: emptySet()) }
  var diasCreditoText by remember {
    mutableStateOf(if ((initial?.diasCredito ?: 0) > 0) initial!!.diasCredito.toString() else "")
  }
  var showCommercialSection by remember { mutableStateOf(initial?.tieneCondicionesComerciales() == true) }
  var showError by remember { mutableStateOf(false) }

  val creditPresets = listOf(0, 7, 15, 30)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Nuevo proveedor" else "Editar proveedor") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = nombre,
          onValueChange = {
            nombre = it
            showError = false
          },
          label = { Text("Nombre del proveedor *") },
          placeholder = { Text("Ej. Grupo Amanecer") },
          singleLine = true,
          isError = showError,
          supportingText = if (showError) {
            { Text("Ingresa un nombre") }
          } else null,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = telefono,
          onValueChange = { telefono = it },
          label = { Text("WhatsApp (con código de país)") },
          placeholder = { Text("Ej. +58 412 555-1234") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          supportingText = { Text("Se usará para abrir directo su chat de WhatsApp") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notas,
          onValueChange = { notas = it },
          label = { Text("Notas (opcional)") },
          placeholder = { Text("Contacto, vendedor, condiciones extra...") },
          maxLines = 2,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider()
        TextButton(
          onClick = { showCommercialSection = !showCommercialSection },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Condiciones comerciales (mínimo, días, crédito)",
              style = MaterialTheme.typography.labelLarge,
            )
            Icon(
              imageVector = if (showCommercialSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        if (showCommercialSection) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = pedidoMinUsdText,
              onValueChange = { pedidoMinUsdText = it },
              label = { Text("Mín. USD") },
              placeholder = { Text("50") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = pedidoMinBultosText,
              onValueChange = { pedidoMinBultosText = it.filter { ch -> ch.isDigit() }.take(4) },
              label = { Text("Mín. bultos") },
              placeholder = { Text("5") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }

          Text("Días para hacer pedido", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Proveedor.DAY_SHORT_LABELS.forEach { (day, label) ->
              val selected = day in diasPedido
              FilterChip(
                selected = selected,
                onClick = {
                  diasPedido = if (selected) diasPedido - day else diasPedido + day
                },
                label = { Text(label) },
              )
            }
          }

          Text("Días de despacho / entrega", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Proveedor.DAY_SHORT_LABELS.forEach { (day, label) ->
              val selected = day in diasDespacho
              FilterChip(
                selected = selected,
                onClick = {
                  diasDespacho = if (selected) diasDespacho - day else diasDespacho + day
                },
                label = { Text(label) },
              )
            }
          }

          Text("Plazo de crédito del proveedor", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            creditPresets.forEach { preset ->
              val currentVal = diasCreditoText.trim().toIntOrNull() ?: 0
              FilterChip(
                selected = currentVal == preset,
                onClick = {
                  diasCreditoText = if (preset == 0) "" else preset.toString()
                },
                label = { Text(if (preset == 0) "Contado" else "${preset}d") },
              )
            }
          }
          OutlinedTextField(
            value = diasCreditoText,
            onValueChange = { diasCreditoText = it.filter { ch -> ch.isDigit() }.take(3) },
            label = { Text("Días de crédito (0 = contado)") },
            placeholder = { Text("Ej. 15") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (nombre.isBlank()) {
            showError = true
          } else {
            val minUsd = PriceParser.parse(pedidoMinUsdText)?.takeIf { it > 0.0 }
            val minBultos = pedidoMinBultosText.trim().toIntOrNull()?.takeIf { it > 0 }
            val creditDays = (diasCreditoText.trim().toIntOrNull() ?: 0).coerceIn(0, 365)
            onSave(
              (initial ?: Proveedor(nombre = nombre)).copy(
                nombre = nombre.trim(),
                telefonoWhatsApp = telefono.trim(),
                notas = notas.trim(),
                pedidoMinimoUsd = minUsd,
                pedidoMinimoBultos = minBultos,
                diasPedido = Proveedor.formatDaysCsv(diasPedido),
                diasDespacho = Proveedor.formatDaysCsv(diasDespacho),
                diasCredito = creditDays,
              )
            )
          }
        }
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductoFormDialog(
  title: String,
  initialCodigo: String = "",
  initialNombre: String = "",
  initialUnidad: String = "bulto",
  initialPrecio: Double? = null,
  initialCategoria: String = "",
  initialImagePath: String? = null,
  allowPhotoPicker: Boolean = false,
  onSearchWebImage: ((currentName: String, currentCode: String) -> Unit)? = null,
  onDismiss: () -> Unit,
  onSave: (codigo: String, nombre: String, unidad: String, precio: Double?, categoria: String, newPhotoUri: Uri?) -> Unit,
) {
  var codigo by remember { mutableStateOf(initialCodigo) }
  var nombre by remember { mutableStateOf(initialNombre) }
  var unidad by remember { mutableStateOf(initialUnidad.ifBlank { "u" }) }
  var precioText by remember { mutableStateOf(initialPrecio?.let { PriceParser.formatQuantity(it) }.orEmpty()) }
  var categoria by remember { mutableStateOf(initialCategoria) }
  var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
  var nameError by remember { mutableStateOf(false) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri != null) pickedPhotoUri = uri
  }

  val quickUnits = listOf("bulto", "caja", "pack", "u", "kg", "bolsa", "lt")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (allowPhotoPicker || onSearchWebImage != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            ProductThumbnail(
              imagePath = initialImagePath,
              contentDescription = "Foto del producto",
              size = 46.dp,
            )
            if (onSearchWebImage != null) {
              OutlinedButton(
                onClick = { onSearchWebImage(nombre.trim(), codigo.trim()) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Buscar")
              }
            }
            if (allowPhotoPicker) {
              OutlinedButton(
                onClick = { photoPickerLauncher.launch("image/*") },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                  when {
                    pickedPhotoUri != null -> "Lista"
                    !initialImagePath.isNullOrBlank() && onSearchWebImage == null -> "Cambiar foto"
                    else -> "Galería"
                  }
                )
              }
            }
          }
        }
        OutlinedTextField(
          value = nombre,
          onValueChange = {
            nombre = it
            nameError = false
          },
          label = { Text("Nombre del producto *") },
          isError = nameError,
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = codigo,
            onValueChange = { codigo = it },
            label = { Text("Cód. barras / SKU") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = precioText,
            onValueChange = { precioText = it },
            label = { Text("Costo / Precio") },
            placeholder = { Text("Opcional") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = unidad,
          onValueChange = { unidad = it },
          label = { Text("Unidad / Empaque por bulto") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          quickUnits.forEach { u ->
            FilterChip(
              selected = unidad.equals(u, ignoreCase = true),
              onClick = { unidad = u },
              label = { Text(u) },
            )
          }
        }
        OutlinedTextField(
          value = categoria,
          onValueChange = { categoria = it },
          label = { Text("Categoría / Rubro (opcional)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (nombre.isBlank()) {
            nameError = true
          } else {
            onSave(
              codigo.trim(),
              nombre.trim(),
              unidad.trim().ifBlank { "u" },
              PriceParser.parse(precioText),
              categoria.trim(),
              pickedPhotoUri,
            )
          }
        }
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualOrderItemDialog(
  onDismiss: () -> Unit,
  onAdd: (nombre: String, cantidad: Double, unidad: String, precio: Double?) -> Unit,
) {
  var nombre by remember { mutableStateOf("") }
  var cantidadText by remember { mutableStateOf("1") }
  var unidad by remember { mutableStateOf("bulto") }
  var precioText by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Ítem fuera de catálogo") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        OutlinedTextField(
          value = nombre,
          onValueChange = {
            nombre = it
            error = null
          },
          label = { Text("Producto *") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = "Presentación / fracción",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          OrderFraction.entries.forEach { frac ->
            val selected = OrderFractionCalculator.detectCatalogBaseFraction(unidad) == frac
            FilterChip(
              selected = selected,
              onClick = { unidad = frac.defaultUnit },
              shape = CircleShape,
              label = { Text(frac.shortLabel) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = cantidadText,
            onValueChange = {
              cantidadText = it
              error = null
            },
            label = { Text("Cantidad *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = unidad,
            onValueChange = { unidad = it },
            label = { Text("Unidad") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = precioText,
          onValueChange = { precioText = it },
          label = { Text("Costo / Precio (opcional)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
          Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val qty = PriceParser.parseDecimalInput(cantidadText)
          when {
            nombre.isBlank() -> error = "Ingresa el nombre del producto"
            qty == null || qty <= 0.0 -> error = "Ingresa una cantidad mayor a 0"
            else -> onAdd(nombre.trim(), qty, unidad.trim().ifBlank { "u" }, PriceParser.parseDecimalInput(precioText))
          }
        }
      ) {
        Text("Agregar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuantityInputDialog(
  producto: Producto,
  currentQuantity: Double,
  currentUnitPrice: Double?,
  currentUnit: String = producto.unidad,
  onDismiss: () -> Unit,
  onConfirm: (cantidad: Double, unitPrice: Double?, customUnit: String, savePriceToCatalog: Boolean) -> Unit,
) {
  var qtyText by remember(producto.id) {
    mutableStateOf(if (currentQuantity > 0.0) PriceParser.formatQuantity(currentQuantity) else "1")
  }
  var unitText by remember(producto.id) {
    mutableStateOf(currentUnit.trim().ifBlank { producto.unidad.trim().ifBlank { "u" } })
  }
  var priceText by remember(producto.id) {
    mutableStateOf(currentUnitPrice?.let { PriceParser.formatQuantity(it) }.orEmpty())
  }
  var calcHint by remember(producto.id) { mutableStateOf<String?>(null) }
  var saveToCatalog by remember(producto.id) { mutableStateOf(false) }
  var invalid by remember(producto.id) { mutableStateOf(false) }

  val activeFraction = remember(unitText, producto.unidad) {
    OrderFractionCalculator.detectActiveFraction(unitText, producto.unidad)
  }
  val isSameAsCatalogUnit = remember(unitText, producto.unidad) {
    unitText.trim().equals(producto.unidad.trim(), ignoreCase = true)
  }
  val quickQuantities = listOf(0.5, 1.0, 2.0, 3.0, 6.0, 12.0)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(producto.nombre) },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        val catalogInfo = buildString {
          append("Catálogo: ${producto.unidad.ifBlank { "u" }}")
          producto.precio?.let { append(" · ${PriceParser.formatCurrency(it)}") }
        }
        Text(
          text = catalogInfo,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
          text = "Pedir por:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          OrderFraction.entries.forEach { frac ->
            FilterChip(
              selected = activeFraction == frac,
              onClick = {
                val res = OrderFractionCalculator.resolve(producto, frac)
                unitText = res.unitLabel
                priceText = res.estimatedPrice?.let { PriceParser.formatQuantity(it) }.orEmpty()
                calcHint = res.calculationNote
                if (!res.isCatalogBaseUnit) saveToCatalog = false
              },
              shape = CircleShape,
              label = { Text(frac.shortLabel) },
            )
          }
        }

        OutlinedTextField(
          value = unitText,
          onValueChange = {
            unitText = it
            calcHint = null
            if (!it.trim().equals(producto.unidad.trim(), ignoreCase = true)) {
              saveToCatalog = false
            }
          },
          label = { Text("Presentación en el pedido") },
          placeholder = { Text("unidad, media caja, paquete, bulto...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = qtyText,
          onValueChange = {
            qtyText = it
            invalid = false
          },
          label = { Text("Cantidad (0 para quitar)") },
          singleLine = true,
          isError = invalid,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          quickQuantities.forEach { q ->
            val label = if (q == 0.5) "½" else PriceParser.formatQuantity(q)
            val currentParsed = PriceParser.parseDecimalInput(qtyText)
            FilterChip(
              selected = currentParsed != null && kotlin.math.abs(currentParsed - q) < 0.001,
              onClick = {
                qtyText = PriceParser.formatQuantity(q)
                invalid = false
              },
              shape = CircleShape,
              label = { Text(label) },
            )
          }
        }

        OutlinedTextField(
          value = priceText,
          onValueChange = { priceText = it },
          label = { Text("Costo por ${unitText.trim().ifBlank { "unidad" }} (opcional)") },
          placeholder = { Text("Ej. 12,50") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        if (!calcHint.isNullOrBlank()) {
          Text(
            text = calcHint!!,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        if (priceText.isNotBlank() && isSameAsCatalogUnit) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saveToCatalog, onCheckedChange = { saveToCatalog = it })
            Text(
              "Guardar este costo también en el catálogo",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsedQty = if (qtyText.isBlank()) 0.0 else PriceParser.parseDecimalInput(qtyText)
          if (parsedQty == null || parsedQty < 0.0) {
            invalid = true
          } else {
            val parsedPrice = if (priceText.isBlank()) null else PriceParser.parseDecimalInput(priceText)
            val cleanUnit = unitText.trim().ifBlank { producto.unidad.trim().ifBlank { "u" } }
            onConfirm(
              parsedQty,
              parsedPrice,
              cleanUnit,
              saveToCatalog && parsedPrice != null && isSameAsCatalogUnit,
            )
          }
        }
      ) {
        Text("Aplicar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}
