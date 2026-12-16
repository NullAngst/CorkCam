package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Confirms deleting frames. The RAW (DNG and recipe) always goes; the PNG and
 * JPG exports go too when the box is ticked. Off by default, since exports
 * are usually the keepers.
 */
@Composable
fun DeleteFramesDialog(count: Int, onDismiss: () -> Unit, onDelete: (withExports: Boolean) -> Unit) {
    var withExports by rememberSaveable { mutableStateOf(false) }
    val what = if (count == 1) "this frame" else "$count frames"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $what?") },
        text = {
            Column {
                Text(
                    if (withExports) "Deletes the DNG, its recipe, and its PNG and JPG exports. This can't be undone."
                    else "Deletes the DNG and its recipe from RAW. Exports stay. This can't be undone.",
                )
                Row(
                    Modifier.fillMaxWidth().clickable { withExports = !withExports },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = withExports, onCheckedChange = { withExports = it })
                    Text("Also delete exported PNG and JPG", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(withExports) }) {
                Text(if (withExports) "Delete RAW and exports" else "Delete RAW only", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
