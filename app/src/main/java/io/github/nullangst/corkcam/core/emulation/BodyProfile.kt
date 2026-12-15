package io.github.nullangst.corkcam.core.emulation

import kotlin.math.abs
import kotlin.math.ln

enum class MeteringPattern { CENTER_WEIGHTED, AVERAGE, SPOT }
enum class FocusScreen { SPLIT_IMAGE, MICROPRISM, PLAIN_MATTE }

/** A film camera body: how it shoots, not how it looks. */
data class BodyProfile(
    val id: String,
    val name: String,
    val frameWidthMm: Double,
    val frameHeightMm: Double,
    val exposureModes: List<ExposureMode>,
    /** Shutter speeds in seconds, fastest first. */
    val shutterSpeeds: List<Double>,
    val bulb: Boolean,
    val isoMin: Int,
    val isoMax: Int,
    val metering: MeteringPattern,
    val spotSizePct: Double,
    /** Compensation steps in EV. Empty when the body has a fixed [backlightEv] button instead. */
    val exposureCompSteps: List<Double>,
    val backlightEv: Double?,
    val focusScreen: FocusScreen,
) {
    val aspect: Double get() = frameWidthMm / frameHeightMm
    val diagonalMm: Double get() = kotlin.math.sqrt(frameWidthMm * frameWidthMm + frameHeightMm * frameHeightMm)

    /** The body speed closest to [seconds] in stops. */
    fun snapShutter(seconds: Double): Double =
        shutterSpeeds.minByOrNull { abs(ln(it / seconds)) } ?: seconds

    val fastest: Double get() = shutterSpeeds.minOrNull() ?: (1.0 / 1000)
    val slowest: Double get() = shutterSpeeds.maxOrNull() ?: 1.0
}
