package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.debug.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Debug: turn it on, use the app, then download the log, which also turns it off. */
@Composable
fun DebugSettings() {
    val app = CorkCamApp.instance
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(app.settings.current.debug) }
    var confirm by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Debug")
                Text("Logs camera, capture, sensor, processing and UI details while on.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = on, onCheckedChange = { v ->
                on = v
                app.settings.update { it.copy(debug = v) }
                if (v) DebugLog.start(app) else DebugLog.log("debug", "turned off without downloading")
                if (!v) result = null
            })
        }
        if (on) {
            Button(onClick = { confirm = true }, modifier = Modifier.padding(top = 8.dp)) { Text("Download log and turn off debug") }
        }
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Download debug log") },
            text = { Text("The log contains your phone model and file names. Check it before sharing it in an issue.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { runCatching { DebugLog.downloadAndStop(app) }.getOrNull() }
                        app.settings.update { it.copy(debug = false) }
                        on = false
                        result = if (uri != null) "Saved to Downloads" else "Could not save the log"
                    }
                }) { Text("Download") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
