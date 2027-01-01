package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.core.camera.CameraUnit
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.storage.CameraProfiles
import io.github.nullangst.corkcam.core.styles.DecodedStyle
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import kotlin.math.roundToInt

/** The look: mode, film stock or grain, body, lens, and phone camera when the lens layer is off. */
class LookChoice(
    val mode: EmulationMode,
    val filmStyle: String,
    val grainStyle: String,
    val bodyId: String,
    val lensId: String,
)

/** The look as a sheet from the bottom of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookSheet(
    choice: LookChoice,
    styles: StyleLibrary,
    profiles: CameraProfiles?,
    phoneCameras: List<CameraUnit>,
    phoneCameraEq: Double?,
    onChange: (LookChoice) -> Unit,
    onPhoneCamera: (Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LookOptions(
            choice, styles, profiles, phoneCameras, phoneCameraEq, onChange, onPhoneCamera,
            Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState()),
        )
    }
}

/** Every layer of the look in one list. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LookOptions(
    choice: LookChoice,
    styles: StyleLibrary,
    profiles: CameraProfiles?,
    phoneCameras: List<CameraUnit>,
    phoneCameraEq: Double?,
    onChange: (LookChoice) -> Unit,
    onPhoneCamera: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Section("Mode")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EmulationMode.entries.forEach { m ->
                FilterChip(selected = choice.mode == m, onClick = { onChange(choice.copyWith(mode = m)) }, label = { Text(m.label) })
            }
        }
        Text(choice.mode.description, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        if (choice.mode.filmColor) {
            Section("Film stock")
            styles.filmStyles.forEach { s ->
                StyleRow(s, styles.filmFor(s.style.fullName).iso, s.style.fullName == choice.filmStyle) { onChange(choice.copyWith(filmStyle = s.style.fullName)) }
            }
        } else {
            Section("35mm grain")
            styles.grainStyles.forEach { s ->
                StyleRow(s, styles.filmFor(s.style.fullName).iso, s.style.fullName == choice.grainStyle) { onChange(choice.copyWith(grainStyle = s.style.fullName)) }
            }
        }
        if (choice.mode.body && profiles != null) {
            Section("Camera body")
            profiles.bodies.forEach { b ->
                PickRow(b.name, b.id == choice.bodyId) { onChange(choice.copyWith(bodyId = b.id)) }
            }
        }
        if (choice.mode.lens && profiles != null) {
            Section("Lens")
            profiles.lenses.forEach { l ->
                PickRow(l.name, l.id == choice.lensId) { onChange(choice.copyWith(lensId = l.id)) }
            }
        } else if (phoneCameras.isNotEmpty()) {
            Section("Phone camera")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                phoneCameras.forEach { u ->
                    val eq = u.equivalentFocalMm.toDouble()
                    FilterChip(
                        selected = phoneCameraEq?.let { kotlin.math.abs(it - eq) < 0.5 } ?: (u === phoneCameras.minBy { kotlin.math.abs(it.equivalentFocalMm - 24f) }),
                        onClick = { onPhoneCamera(eq) },
                        label = { Text("${eq.roundToInt()}mm") },
                    )
                }
            }
        }
    }
}

private fun LookChoice.copyWith(
    mode: EmulationMode = this.mode,
    filmStyle: String = this.filmStyle,
    grainStyle: String = this.grainStyle,
    bodyId: String = this.bodyId,
    lensId: String = this.lensId,
) = LookChoice(mode, filmStyle, grainStyle, bodyId, lensId)

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
}

@Composable
private fun StyleRow(s: DecodedStyle, iso: Int, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.weight(1f)) {
            Text(s.style.displayName)
            val sub = listOfNotNull("ISO $iso", s.style.description.takeIf { it.isNotBlank() }).joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        if (s.report.hasWarnings) Icon(Icons.Filled.Warning, contentDescription = "Some modules were skipped", tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun PickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
