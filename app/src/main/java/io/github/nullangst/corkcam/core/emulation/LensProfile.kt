package io.github.nullangst.corkcam.core.emulation

/** One (f-stop, value) point of a per-aperture curve. */
data class ApertureValue(val fStop: Double, val value: Double)

/** A film lens: its focal length and optical character. */
data class LensProfile(
    val id: String,
    val name: String,
    val focalMm: Double,
    val apertureMax: Double,
    val apertureMin: Double,
    /** Corner falloff in stops per f-stop. */
    val vignetting: List<ApertureValue>,
    /** Corner blur, 0..1, per f-stop. */
    val softness: List<ApertureValue>,
    /** Radial size of the red and blue images relative to green, e.g. 1.0004. */
    val lateralColorRed: Double,
    val lateralColorBlue: Double,
    /** Distortion at the corner of the lens's frame, negative for barrel: -0.01 is 1% barrel. */
    val distortion: Double,
    /** Veiling glare strength, 0..1. */
    val flare: Double,
    /** Soft glow around bright areas per f-stop, 0..1, from a fast lens's spherical aberration. */
    val glow: List<ApertureValue> = emptyList(),
    /** Color the glass and coatings add: red, green and blue transmission, 1 is none lost. */
    val tint: List<Double> = listOf(1.0, 1.0, 1.0),
) {
    fun vignettingAt(f: Double) = interpolate(vignetting, f)
    fun softnessAt(f: Double) = interpolate(softness, f)
    fun glowAt(f: Double) = interpolate(glow, f)

    fun clampAperture(f: Double) = f.coerceIn(apertureMax, apertureMin)

    companion object {
        /** Linear interpolation over f-stop, held at the ends. */
        fun interpolate(points: List<ApertureValue>, f: Double): Double {
            if (points.isEmpty()) return 0.0
            val sorted = points.sortedBy { it.fStop }
            if (f <= sorted.first().fStop) return sorted.first().value
            if (f >= sorted.last().fStop) return sorted.last().value
            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val b = sorted[i + 1]
                if (f <= b.fStop) {
                    val t = (f - a.fStop) / (b.fStop - a.fStop)
                    return a.value + t * (b.value - a.value)
                }
            }
            return sorted.last().value
        }
    }
}
