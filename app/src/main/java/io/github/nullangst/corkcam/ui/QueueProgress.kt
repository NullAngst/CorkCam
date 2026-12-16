package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.jobs.QueueStatus

/**
 * The develop queue's progress: what it is on, how far through the batch,
 * and the last error. Shows nothing when the queue is idle and clean.
 */
@Composable
fun QueueProgress(queue: QueueStatus, modifier: Modifier = Modifier) {
    if (!queue.busy && queue.lastError == null) return
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (queue.busy) {
            Row {
                Text(
                    queue.current.ifBlank { "Working" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (queue.batchTotal > 1) {
                    Text("${queue.batchDone + 1} of ${queue.batchTotal}", style = MaterialTheme.typography.bodySmall)
                }
            }
            // One job has no useful fraction to show, so it gets the moving bar.
            if (queue.batchTotal > 1) {
                LinearProgressIndicator(progress = { queue.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        queue.lastError?.let {
            Text("Last error: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
