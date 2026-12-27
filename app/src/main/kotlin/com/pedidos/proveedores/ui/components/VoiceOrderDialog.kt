package com.pedidos.proveedores.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.domain.voice.VoiceOrderParser
import com.pedidos.proveedores.domain.voice.VoiceParsedEntry
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber

/**
 * Diálogo de dictado de pedidos por voz (español) usando SpeechRecognizer nativo de Android
 * con fallback automático a RecognizerIntent y vista previa editable antes de agregar ítems.
 */
@Composable
fun VoiceOrderDialog(
  catalogProducts: List<Producto>,
  onApplyEntries: (List<VoiceParsedEntry>) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var spokenText by remember { mutableStateOf("") }
  var isListening by remember { mutableStateOf(false) }
  var statusHint by remember { mutableStateOf("Toca \"Hablar\" y dicta ej.: \"dos bultos de harina pan, media caja de aceite\"") }

  val recognizer = remember(context) {
    if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
  }

  val fallbackIntentLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult(),
  ) { res ->
    val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
    val text = matches?.firstOrNull().orEmpty()
    if (text.isNotBlank()) {
      spokenText = if (spokenText.isBlank()) text else "$spokenText, $text"
      statusHint = "Revisa las coincidencias antes de agregar."
    }
  }

  fun startListening() {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-VE")
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_PROMPT, "Dicta los productos y cantidades")
    }
    if (recognizer != null) {
      isListening = true
      statusHint = "Escuchando..."
      recognizer.startListening(intent)
    } else {
      runCatching { fallbackIntentLauncher.launch(intent) }.onFailure {
        statusHint = "Este teléfono no tiene reconocimiento de voz disponible. Puedes escribir la lista abajo."
      }
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) startListening()
    else statusHint = "Permiso de micrófono denegado. También puedes escribir tu lista abajo."
  }

  DisposableEffect(recognizer) {
    recognizer?.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) { isListening = true }
      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() { isListening = false }
      override fun onError(error: Int) {
        isListening = false
        statusHint = "No se pudo captar audio (código $error). Intenta de nuevo o escribe abajo."
      }
      override fun onResults(results: Bundle?) {
        isListening = false
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (text.isNotBlank()) {
          spokenText = if (spokenText.isBlank()) text else "$spokenText, $text"
          statusHint = "Revisa los productos detectados."
        }
      }
      override fun onPartialResults(partialResults: Bundle?) {
        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (partial.isNotBlank()) statusHint = "Oyendo: \"$partial\""
      }
      override fun onEvent(eventType: Int, params: Bundle?) {}
    })
    onDispose {
      runCatching { recognizer?.destroy() }
    }
  }

  val parsedEntries = remember(spokenText, catalogProducts) {
    VoiceOrderParser.parseAndMatch(spokenText, catalogProducts)
  }
  val matchedCount = parsedEntries.count { it.matchedProduct != null }

  Dialog(
    onDismissRequest = {
      runCatching { recognizer?.stopListening() }
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Dictar pedido por voz", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
          }
        }

        Text(statusHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(
            onClick = {
              if (isListening) {
                runCatching { recognizer?.stopListening() }
                isListening = false
              } else {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) startListening() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isListening) "Detener" else "Hablar")
          }
        }

        OutlinedTextField(
          value = spokenText,
          onValueChange = { spokenText = it },
          label = { Text("Texto dictado o escrito") },
          placeholder = { Text("Ej.: dos bultos de harina, media caja de aceite") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )

        if (parsedEntries.isNotEmpty()) {
          Text(
            text = "Detectados: ${parsedEntries.size} (${matchedCount} coinciden con el catálogo)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 200.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(parsedEntries) { entry ->
              val ok = entry.matchedProduct != null
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = (if (ok) HealthyStockGreen else LowStockAmber).copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = entry.matchedProduct?.nombre ?: "Manual: ${entry.searchText}",
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "${PriceParser.formatQuantity(entry.quantity)} ${entry.fraction?.label ?: (entry.matchedProduct?.unidad ?: "u")}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = if (ok) "Catálogo" else "Manual",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (ok) HealthyStockGreen else LowStockAmber,
                  )
                }
              }
            }
          }
        }

        Button(
          onClick = { onApplyEntries(parsedEntries) },
          enabled = parsedEntries.isNotEmpty(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Agregar ${parsedEntries.size} ítem(s) al pedido")
        }
      }
    }
  }
}
