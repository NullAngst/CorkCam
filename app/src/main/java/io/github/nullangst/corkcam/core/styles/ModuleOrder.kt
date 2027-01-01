package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.styles.decoders.ColorBalanceRgbV5
import io.github.nullangst.corkcam.core.styles.decoders.ColorEqualV4
import io.github.nullangst.corkcam.core.styles.decoders.ExposureV6
import io.github.nullangst.corkcam.core.styles.decoders.ExposureV7
import io.github.nullangst.corkcam.core.styles.decoders.GrainV2
import io.github.nullangst.corkcam.core.styles.decoders.Lut3dV3
import io.github.nullangst.corkcam.core.styles.decoders.RgbCurveV1
import io.github.nullangst.corkcam.core.styles.decoders.RgbLevelsV1
import io.github.nullangst.corkcam.core.styles.decoders.SigmoidV3
import io.github.nullangst.corkcam.core.styles.decoders.SigmoidV4
import io.github.nullangst.corkcam.core.styles.decoders.TemperatureV3
import io.github.nullangst.corkcam.core.styles.decoders.VignetteV4

/**
 * The supported modules, in the order Darktable runs them in its pixel pipe.
 * Style plugins are sorted by this list, never by their order in the file. A
 * module Darktable has changed is listed once per parameter version, newest
 * first, so styles saved by an older Darktable keep working.
 */
object ModuleOrder {
    val layouts: List<StructLayout> = listOf(
        ExposureV7,
        ExposureV6,
        ColorEqualV4,
        ColorBalanceRgbV5,
        RgbCurveV1,
        RgbLevelsV1,
        SigmoidV4,
        SigmoidV3,
        Lut3dV3,
        VignetteV4,
        GrainV2,
    )

    /** Recognized, reported, never applied. */
    private val recognizedOnly = mapOf(
        TemperatureV3.operation to "white balance coefficients belong to the camera the style was made on",
    )

    fun rank(operation: String): Int = layouts.indexOfFirst { it.operation == operation }.let {
        if (it < 0) Int.MAX_VALUE else it
    }

    /** Decodes one plugin, or says why it can't be used. */
    fun decode(plugin: DtPlugin): Result<ModuleParams> {
        recognizedOnly[plugin.operation]?.let { reason -> return unusable("${plugin.operation} skipped: $reason") }
        val known = layouts.filter { it.operation == plugin.operation }
        if (known.isEmpty()) return unusable("${plugin.operation} is not supported")
        val layout = known.firstOrNull { it.version == plugin.version }
        if (layout != null) return runCatching { layout.decode(plugin.opParams) }
        val versions = known.map { it.version }.sorted().joinToString(" and ") { "v$it" }
        return unusable(
            if (plugin.version < known.minOf { it.version }) {
                "${plugin.operation} v${plugin.version} is older than the supported $versions; re-save the style in a current Darktable"
            } else {
                "${plugin.operation} v${plugin.version} is newer than the supported $versions"
            }
        )
    }

    private fun unusable(reason: String): Result<ModuleParams> = Result.failure(IllegalArgumentException(reason))
}
