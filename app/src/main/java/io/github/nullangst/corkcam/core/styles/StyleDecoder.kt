package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.emulation.FilmProfile

/** One usable module instance from a style. */
class ResolvedModule(
    val params: ModuleParams,
    val opacity: Float,
    val multiPriority: Int,
    val multiName: String,
)

/**
 * What happened to each plugin of a style, shown on the style's info sheet.
 * Modules the style itself has switched off are in neither list.
 */
class StyleReport(val used: List<String>, val skipped: List<String>) {
    val hasWarnings: Boolean get() = skipped.isNotEmpty()
}

class DecodedStyle(
    val style: DtStyle,
    val modules: List<ResolvedModule>,
    val report: StyleReport,
    /** The film simulation that draws this style's color and tone, if it has one. */
    val simulation: FilmSimulation? = null,
) {
    fun first(operation: String): ResolvedModule? = modules.firstOrNull { it.params.operation == operation }
}

/** Turns a style's plugins into ordered, decoded modules plus a report. */
object StyleDecoder {

    /** [films] are the known film profiles, for styles that use Darktable's film simulation. */
    fun decode(style: DtStyle, films: List<FilmProfile> = emptyList()): DecodedStyle {
        val used = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val modules = mutableListOf<ResolvedModule>()
        var simulation: FilmSimulation? = null

        for (plugin in style.plugins) {
            val label = plugin.operation + if (plugin.multiName.isNotBlank()) " (${plugin.multiName})" else ""
            if (!plugin.enabled) continue
            if (plugin.operation == FilmSimulation.OPERATION) {
                FilmSimulation.of(plugin, films)
                    .onSuccess {
                        simulation = it
                        used += "$label (baked ${it.film.spektrafilm}, the module's other settings don't apply)"
                    }
                    .onFailure { e -> skipped += "$label: ${e.message}" }
                continue
            }
            val blend = BlendParams.parse(plugin.blendParams)
            if (blend.usesMask) {
                skipped += "$label: uses a mask, which CorkCam does not support, so it was left out"
                continue
            }
            val decoded = ModuleOrder.decode(plugin)
            decoded.onSuccess { params ->
                val note = if (blend.isNormalBlend) "" else " (blend mode treated as normal)"
                used += label + note
                modules += ResolvedModule(params, (blend.opacity / 100f).coerceIn(0f, 1f), plugin.multiPriority, plugin.multiName)
            }.onFailure { e ->
                skipped += "$label: ${e.message}"
            }
        }

        modules.sortWith(compareBy({ ModuleOrder.rank(it.params.operation) }, { it.multiPriority }))
        return DecodedStyle(style, modules, StyleReport(used, skipped), simulation)
    }
}
