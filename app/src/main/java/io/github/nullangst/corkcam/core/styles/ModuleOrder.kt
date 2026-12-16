package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.styles.decoders.ColorBalanceRgbV5
import io.github.nullangst.corkcam.core.styles.decoders.ColorEqualV4
import io.github.nullangst.corkcam.core.styles.decoders.ExposureV6
import io.github.nullangst.corkcam.core.styles.decoders.GrainV2
import io.github.nullangst.corkcam.core.styles.decoders.Lut3dV3
import io.github.nullangst.corkcam.core.styles.decoders.RgbCurveV1
import io.github.nullangst.corkcam.core.styles.decoders.RgbLevelsV2
import io.github.nullangst.corkcam.core.styles.decoders.SigmoidV3
import io.github.nullangst.corkcam.core.styles.decoders.TemperatureV3
import io.github.nullangst.corkcam.core.styles.decoders.VignetteV4

/**
 * The supported modules, in the order Darktable runs them in its pixel pipe.
 * Style plugins are sorted by this list, never by their order in the file.
 */
object ModuleOrder {
    val layouts: List<StructLayout> = listOf(
        ExposureV6,
        ColorEqualV4,
        ColorBalanceRgbV5,
        RgbCurveV1,
        RgbLevelsV2,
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

    fun layoutFor(operation: String): StructLayout? = layouts.firstOrNull { it.operation == operation }

    /** Decodes one plugin, or says why it can't be used. */
    fun decode(plugin: DtPlugin): Result<ModuleParams> {
        recognizedOnly[plugin.operation]?.let { reason ->
            return Result.failure(IllegalArgumentException("${plugin.operation} skipped: $reason"))
        }
        val layout = layoutFor(plugin.operation)
            ?: return Result.failure(IllegalArgumentException("${plugin.operation} is not supported"))
        if (plugin.version < layout.version) {
            return Result.failure(
                IllegalArgumentException(
                    "${plugin.operation} v${plugin.version} is older than the supported v${layout.version}; " +
                        "re-save the style in a current Darktable"
                )
            )
        }
        if (plugin.version > layout.version) {
            return Result.failure(
                IllegalArgumentException(
                    "${plugin.operation} v${plugin.version} is newer than the supported v${layout.version}"
                )
            )
        }
        return runCatching { layout.decode(plugin.opParams) }
    }
}
