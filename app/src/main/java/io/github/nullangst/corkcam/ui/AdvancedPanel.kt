package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.EffectiveLook
import io.github.nullangst.corkcam.core.styles.ModuleParams

private val MODULE_TITLES = mapOf(
    "colorbalancergb" to "Color balance rgb",
    "colorequal" to "Color equalizer",
    "sigmoid" to "Tone mapping (sigmoid)",
    "vignette" to "Vignette",
    "rgbcurve" to "RGB curve",
)

/**
 * Collapsed by default. Each section is one supported Darktable module or one
 * app layer. Changes are stored as overrides on top of the style.
 */
@Composable
fun AdvancedPanel(recipe: Recipe, look: EffectiveLook, onChange: ((Recipe) -> Recipe) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Advanced", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) "Collapse" else "Expand")
        }
        if (!open) return@Column

        // A film simulation has its own tone curve, so the sigmoid controls would do nothing.
        val sigmoid = look.sigmoid.takeIf { look.filmLut.isEmpty() }
        val modules = look.colorModules.map { it.params } + listOfNotNull(sigmoid, look.vignette?.params)
        val seen = mutableSetOf<String>()
        for (p in modules) {
            if (!seen.add(p.operation)) continue
            ModuleSection(MODULE_TITLES[p.operation] ?: p.operation, p, recipe, onChange)
        }
        if (sigmoid == null) {
            Text("This stock's color and tone come from a film simulation. Use Exposure and Levels to adjust it.", style = MaterialTheme.typography.bodySmall)
        }
        if (look.colorModules.any { it.params.operation == "rgbcurve" }) {
            Text("Curves from the style are applied; edit their points in Darktable.", style = MaterialTheme.typography.bodySmall)
        }

        if (recipe.mode.filmColor) {
            PanelTitle("Halation")
            SliderRow("Strength", look.halationStrength, 0f..1f, { v -> onChange { it.copy(halationStrength = v) } }, onReset = { onChange { it.copy(halationStrength = null) } })
            SliderRow("Radius", look.halationRadius, 0.1f..3f, { v -> onChange { it.copy(halationRadius = v) } }, onReset = { onChange { it.copy(halationRadius = null) } }) { "%.1f%%".format(it) }
        }
        look.grain?.let { g ->
            PanelTitle("Grain")
            SliderRow("Coarseness", g.coarseness, 100f..3000f, { v -> override(onChange, "grain.scale", v / Constants.DARKTABLE_GRAIN_SCALE_FACTOR) }, onReset = { clearOverride(onChange, "grain.scale") }) { "%.0f".format(it) }
            SliderRow("Strength", g.strength, 0f..60f, { v -> override(onChange, "grain.strength", v) }, onReset = { clearOverride(onChange, "grain.strength") }) { "%.0f%%".format(it) }
            SliderRow("Midtones bias", g.midtonesBias, 0f..100f, { v -> override(onChange, "grain.midtones_bias", v) }, onReset = { clearOverride(onChange, "grain.midtones_bias") }) { "%.0f%%".format(it) }
        }
        PanelTitle("Highlights and noise")
        SliderRow("Highlight reconstruction", recipe.highlightRecovery, 0f..1f, { v -> onChange { it.copy(highlightRecovery = v) } }, default = 1f)
        SliderRow("Noise reduction, luminance", recipe.noiseLuma, 0f..1f, { v -> onChange { it.copy(noiseLuma = v) } }, default = 0f)
        SliderRow("Noise reduction, chroma", recipe.noiseChroma, 0f..1f, { v -> onChange { it.copy(noiseChroma = v) } }, default = 0f)
        Text(
            "Reset Advanced",
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onChange { it.copy(overrides = emptyMap()) } }.padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun ModuleSection(title: String, p: ModuleParams, recipe: Recipe, onChange: ((Recipe) -> Recipe) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
    }
    if (!open) return
    for (f in p.layout.fields.filter { it.editable }) {
        val key = "${p.operation}.${f.name}"
        val value = recipe.overrides[key] ?: p.f(f.name)
        SliderRow(f.label, value * f.display, f.min * f.display..f.max * f.display, { v -> override(onChange, key, v / f.display) }, onReset = { clearOverride(onChange, key) }) {
            if (f.display == 100f) "%.1f%%".format(it) else "%.2f".format(it)
        }
    }
}

private fun override(onChange: ((Recipe) -> Recipe) -> Unit, key: String, value: Float) =
    onChange { it.copy(overrides = it.overrides + (key to value)) }

/** Drops an override so the style's own value comes back. */
private fun clearOverride(onChange: ((Recipe) -> Recipe) -> Unit, key: String) =
    onChange { it.copy(overrides = it.overrides - key) }
