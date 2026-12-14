package com.pedidos.proveedores.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreDialog(
  isRunning: Boolean,
  statusMessage: String?,
  onExportBackup: (Uri) -> Unit,
  onRestoreBackup: (Uri) -> Unit,
  onDismiss: () -> Unit,
) {
  var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip")
  ) { uri ->
    if (uri != null) onExportBackup(uri)
  }

  val restoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) pendingRestoreUri = uri
  }

  AlertDialog(
    onDismissRequest = { if (!isRunning) onDismiss() },
    icon = { Icon(Icons.Rounded.Backup, contentDescription = null) },
    title = { Text("Respaldo y restauración") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Guarda todos tus proveedores, catálogos, fotos de productos, pedidos e historial de precios en un solo archivo .zip para cambiar de teléfono o resguardar tus datos.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Por seguridad, el respaldo .zip no incluye tus claves API privadas (Gemini / Supabase).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(10.dp),
          )
        }

        if (isRunning) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(vertical = 6.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(
              text = statusMessage ?: "Procesando respaldo...",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        } else {
          if (!statusMessage.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          Button(
            onClick = {
              val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
              exportLauncher.launch("isaac-orders-respaldo-$stamp.zip")
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Exportar respaldo (.zip)")
          }

          OutlinedButton(
            onClick = {
              restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Restaurar desde respaldo (.zip)")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, enabled = !isRunning) {
        Text("Cerrar")
      }
    },
  )

  pendingRestoreUri?.let { uri ->
    AlertDialog(
      onDismissRequest = { pendingRestoreUri = null },
      title = { Text("¿Restaurar respaldo?") },
      text = {
        Text("Se reemplazarán los proveedores, catálogos, fotos y pedidos actuales por los del archivo .zip seleccionado. Esta acción no se puede deshacer.")
      },
      confirmButton = {
        Button(
          onClick = {
            pendingRestoreUri = null
            onRestoreBackup(uri)
          }
        ) {
          Text("Sí, restaurar")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingRestoreUri = null }) {
          Text("Cancelar")
        }
      },
    )
  }
}
