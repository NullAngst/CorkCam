package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Every look option, over the camera screen. Unlike a sheet, it turns with the controls. */
@Composable
fun LookPanel(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // Taps beside the panel close it, and none of them reach the camera.
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
        Surface(
            Modifier.align(Alignment.Center).widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 16.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
                Button(onDismiss, Modifier.align(Alignment.End).padding(top = 8.dp)) { Text("Done") }
            }
        }
    }
}
