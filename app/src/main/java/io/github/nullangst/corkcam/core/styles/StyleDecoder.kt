package io.github.nullangst.corkcam.core.styles

/** One usable module instance from a style. */
class ResolvedModule(
    val params: ModuleParams,
    val opacity: Float,
    val multiPriority: Int,
    val multiName: String,
)

/** What happened to each plugin of a style, shown on the style's info sheet. */
class StyleReport(val used: List<String>, val skipped: List<String>) {
    val hasWarnings: Boolean get() = skipped.isNotEmpty()
}

class DecodedStyle(val style: DtStyle, val modules: List<ResolvedModule>, val report: StyleReport) {
    fun first(operation: String): ResolvedModule? = modules.firstOrNull { it.params.operation == operation }
}

/** Turns a style's plugins into ordered, decoded modules plus a report. */
object StyleDecoder {

    fun decode(style: DtStyle): DecodedStyle {
        val used = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val modules = mutableListOf<ResolvedModule>()

        for (plugin in style.plugins) {
            val label = plugin.operation + if (plugin.multiName.isNotBlank()) " (${plugin.multiName})" else ""
            if (!plugin.enabled) {
                skipped += "$label: disabled in the style"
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
        return DecodedStyle(style, modules, StyleReport(used, skipped))
    }
}
