package io.github.nullangst.corkcam.ui

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.nullangst.corkcam.core.debug.CrashReport

/**
 * Shown once after a crash: save the report to Downloads to send it in, or
 * throw it away. Works with debug logging off.
 */
@Composable
fun CrashReportDialog() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(CrashReport.pending(context)) }
    if (!show) return
    AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("CorkCam crashed last time") },
        text = { Text("Save a crash report to Downloads? It has the error, your phone model and Android version, and the last things the app logged. No photos.") },
        confirmButton = {
            TextButton(onClick = {
                val saved = CrashReport.saveToDownloads(context)
                Toast.makeText(context, if (saved != null) "Crash report saved to Downloads" else "Couldn't save the crash report", Toast.LENGTH_LONG).show()
                show = false
            }) { Text("Save report") }
        },
        dismissButton = {
            TextButton(onClick = { CrashReport.dismiss(context); show = false }) { Text("Discard") }
        },
    )
}
