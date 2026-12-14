package com.pedidos.proveedores.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.BusinessProfile

@Composable
fun BusinessProfileDialog(
  initial: BusinessProfile,
  onSave: (nombre: String, rif: String, direccion: String, telefono: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var nombre by remember(initial) { mutableStateOf(initial.nombreNegocio) }
  var rif by remember(initial) { mutableStateOf(initial.rif) }
  var direccion by remember(initial) { mutableStateOf(initial.direccion) }
  var telefono by remember(initial) { mutableStateOf(initial.telefono) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.Business, contentDescription = null) },
    title = { Text("Datos de tu negocio (OC PDF)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Se incluirán en el encabezado de cada Orden de Compra formal en PDF que envíes a tus proveedores.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = nombre,
          onValueChange = { nombre = it },
          label = { Text("Razón social / Nombre del negocio") },
          placeholder = { Text("Ej. Inversiones Isaac C.A.") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = rif,
          onValueChange = { rif = it },
          label = { Text("RIF / NIT") },
          placeholder = { Text("Ej. J-40123456-7") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = direccion,
          onValueChange = { direccion = it },
          label = { Text("Dirección de entrega") },
          placeholder = { Text("Ej. Av. Principal, Local 4") },
          maxLines = 2,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = telefono,
          onValueChange = { telefono = it },
          label = { Text("Teléfono de contacto") },
          placeholder = { Text("Ej. +58 412 555-0000") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(nombre, rif, direccion, telefono)
          onDismiss()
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
