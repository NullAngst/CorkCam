package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Auto mode's film camera: which shutter speed it would pick for a scene on a
 * given film. In dim light the lens stays wide open at the slowest speed that
 * can be held by hand. As the light grows, the shutter and the aperture take
 * half of it each, until the shutter runs out and the lens closes down alone,
 * or the lens runs out and the shutter speeds up alone.
 */
object FilmProgram {

    /** [ev100] already has any compensation taken off. [slowest] is the handheld limit. */
    fun shutterFor(
        ev100: Double,
        boxIso: Int,
        lens: LensProfile?,
        phoneAperture: Double,
        slowest: Double,
        fastest: Double,
    ): Double {
        val widest = ExposureSolver.widest(lens, phoneAperture)
        val narrowest = lens?.apertureMin ?: Constants.NARROWEST_F_STOP
        val light = 2.0.pow(ev100) * boxIso / 100.0
        val spare = ExposureSolver.log2(light * slowest / (widest * widest))
        if (spare <= 0.0) return slowest
        val t = (slowest / 2.0.pow(spare / 2.0)).coerceAtLeast(fastest)
        if (sqrt(t * light) <= narrowest) return t
        return (narrowest * narrowest / light).coerceIn(fastest, slowest)
    }
}
