package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.core.emulation.GrainPin
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.storage.FolderFile
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.WbPreset
import io.github.nullangst.corkcam.core.styles.decoders.LutColorSpace

/** A labelled slider showing its value. [display] scales the stored value for the label. */
@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, format: (Float) -> String = { "%.2f".format(it) }) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(format(value), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun PanelTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

/** The panel that opens by default: everything most edits need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BasicPanel(
    recipe: Recipe,
    lens: LensProfile?,
    luts: List<FolderFile>,
    lookLabel: String,
    onLook: () -> Unit,
    onChange: ((Recipe) -> Recipe) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        PanelTitle("Look")
        OutlinedButton(onClick = onLook, modifier = Modifier.fillMaxWidth()) { Text(lookLabel) }

        PanelTitle("White balance")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WbPreset.entries.filter { it != WbPreset.CUSTOM }.forEach { p ->
                FilterChip(selected = recipe.wbPreset == p, onClick = {
                    onChange { r -> r.copy(wbPreset = p, wbKelvin = p.kelvin ?: r.wbKelvin, wbTint = if (p.kelvin != null) p.tint else r.wbTint) }
                }, label = { Text(p.label) })
            }
        }
        SliderRow("Temperature", recipe.wbKelvin, 2000f..12000f, { v -> onChange { it.copy(wbPreset = WbPreset.CUSTOM, wbKelvin = v) } }) { "${it.toInt()} K" }
        SliderRow("Tint", recipe.wbTint, -60f..60f, { v -> onChange { it.copy(wbPreset = WbPreset.CUSTOM, wbTint = v) } }) { "%+.0f".format(it) }

        PanelTitle("Exposure")
        SliderRow("Exposure", recipe.exposureEv, -3f..3f, { v -> onChange { it.copy(exposureEv = v) } }) { "%+.2f EV".format(it) }

        PanelTitle("Levels")
        SliderRow("Black point", recipe.levelsBlack, 0f..0.2f, { v -> onChange { it.copy(levelsBlack = v) } }) { "%.1f%%".format(it * 100) }
        SliderRow("Grey point", recipe.levelsGrey, 0.2f..0.8f, { v -> onChange { it.copy(levelsGrey = v) } }) { "%.1f%%".format(it * 100) }
        SliderRow("White point", recipe.levelsWhite, 0.5f..2f, { v -> onChange { it.copy(levelsWhite = v) } }) { "%.1f%%".format(it * 100) }

        PanelTitle("Lens correction")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Correct the phone lens (distortion, fringing)", modifier = Modifier.weight(1f))
            Switch(checked = recipe.lensCorrection, onCheckedChange = { c -> onChange { it.copy(lensCorrection = c) } })
        }
        if (lens != null && recipe.mode.lens) {
            SliderRow("Simulated aperture", recipe.simulatedAperture, lens.apertureMax.toFloat()..lens.apertureMin.toFloat(), { v -> onChange { it.copy(simulatedAperture = v) } }) { "f/%.1f".format(it) }
        }

        PanelTitle("LUT")
        LutPicker(recipe, luts, onChange)

        if (recipe.mode.grain) {
            PanelTitle("Grain")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GrainPin.entries.forEach { p ->
                    FilterChip(selected = recipe.grainPin == p, onClick = { onChange { it.copy(grainPin = p) } }, label = { Text(p.label) })
                }
            }
            SliderRow("Amount", recipe.grainAmount, 0f..2f, { v -> onChange { it.copy(grainAmount = v) } }) { "%.0f%%".format(it * 100) }
        }

        PanelTitle("Crop")
        CropControls(recipe, onChange)
    }
}

@Composable
private fun LutPicker(recipe: Recipe, luts: List<FolderFile>, onChange: ((Recipe) -> Recipe) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.weight(1f)) {
            Text(recipe.lutPath.ifBlank { if (luts.isEmpty()) "No LUT folder set" else "None" }, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("None") }, onClick = { onChange { it.copy(lutPath = "") }; open = false })
            luts.forEach { f ->
                DropdownMenuItem(text = { Text(f.relativePath) }, onClick = { onChange { it.copy(lutPath = f.relativePath) }; open = false })
            }
        }
    }
    if (recipe.lutPath.isNotBlank()) {
        SliderRow("Strength", recipe.lutStrength, 0f..1f, { v -> onChange { it.copy(lutStrength = v) } }) { "%.0f%%".format(it * 100) }
        var spaceOpen by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LUT color space", modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { spaceOpen = true }) { Text(LutColorSpace.of(recipe.lutColorSpace).label) }
            DropdownMenu(expanded = spaceOpen, onDismissRequest = { spaceOpen = false }) {
                LutColorSpace.entries.forEach { cs ->
                    DropdownMenuItem(text = { Text(cs.label) }, onClick = { onChange { it.copy(lutColorSpace = cs.dt) }; spaceOpen = false })
                }
            }
        }
    }
}

/**
 * Crop as a centered zoom with offsets, plus straightening. Locked to the
 * frame's aspect (3:2 in film modes) unless unlocked.
 */
@Composable
private fun CropControls(recipe: Recipe, onChange: ((Recipe) -> Recipe) -> Unit) {
    val c = recipe.crop
    val zoom = 1f / c.width.coerceAtLeast(0.2f)
    val cx = (c.left + c.right) / 2
    val cy = (c.top + c.bottom) / 2
    fun crop(z: Float, x: Float, y: Float, aspectH: Float = 1f / z): CropRect {
        val hw = 0.5f / z
        val hh = 0.5f * aspectH
        val px = x.coerceIn(hw, 1 - hw)
        val py = y.coerceIn(hh, 1 - hh)
        return CropRect(px - hw, py - hh, px + hw, py + hh)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Keep aspect ratio", modifier = Modifier.weight(1f))
        Switch(checked = recipe.cropLocked, onCheckedChange = { l -> onChange { it.copy(cropLocked = l, crop = if (l) crop(zoom, cx, cy) else it.crop) } })
    }
    SliderRow("Crop", zoom, 1f..3f, { z -> onChange { it.copy(crop = crop(z, cx, cy, if (it.cropLocked) 1f / z else it.crop.height)) } }) { "%.2fx".format(it) }
    SliderRow("Horizontal", cx, 0f..1f, { x -> onChange { it.copy(crop = crop(zoom, x, cy, it.crop.height)) } }) { "%.0f%%".format(it * 100) }
    SliderRow("Vertical", cy, 0f..1f, { y -> onChange { it.copy(crop = crop(zoom, cx, y, it.crop.height)) } }) { "%.0f%%".format(it * 100) }
    if (!recipe.cropLocked) {
        SliderRow("Height", c.height, 0.2f..1f, { h -> onChange { it.copy(crop = crop(zoom, cx, cy, h)) } }) { "%.0f%%".format(it * 100) }
    }
    SliderRow("Straighten", recipe.rotationDeg, -10f..10f, { v -> onChange { it.copy(rotationDeg = v) } }) { "%+.1f°".format(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        OutlinedButton(onClick = { onChange { it.copy(crop = CropRect(), rotationDeg = 0f) } }, modifier = Modifier.width(140.dp)) { Text("Reset crop") }
    }
}
