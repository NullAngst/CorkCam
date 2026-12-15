package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.roundToInt

/**
 * Auto mode: nothing to set. Keeps ISO at the film's box speed while the light
 * allows, and raises it only once the shutter would drop below a handheld-safe
 * speed, 1 / (2 x equivalent focal length). Exposes a little under the meter
 * ([Constants.METER_BIAS_EV]) to protect single-frame RAW highlights; that bias
 * does not count toward grain, since the tone mapper lifts it back.
 */
object AutoExposure {

    fun solve(
        ev100: Double,
        aperture: Double,
        boxIso: Int,
        equivalentFocalMm: Double,
        limits: SensorLimits,
        body: BodyProfile?,
        lens: LensProfile?,
        compEv: Double = 0.0,
    ): SolvedExposure {
        val target = ev100 - Constants.METER_BIAS_EV - compEv
        val handheld = 1.0 / (Constants.HANDHELD_FACTOR * equivalentFocalMm.coerceAtLeast(10.0))

        // The phone's own limits decide the real exposure. A body's shutter range
        // would only throw frames away, since the phone can't stop down.
        var t = ExposureSolver.secondsFor(target, aperture, boxIso.toDouble())
        var iso = boxIso.toDouble()
        if (t > handheld) {
            t = maxOf(handheld, limits.secondsMin)
            iso = ExposureSolver.isoFor(target, aperture, t)
            if (iso > limits.isoMax) {
                iso = limits.isoMax.toDouble()
                t = ExposureSolver.secondsFor(target, aperture, iso)
            }
        } else if (t < limits.secondsMin) {
            t = limits.secondsMin
            iso = ExposureSolver.isoFor(target, aperture, t)
        }
        val isoInt = iso.coerceIn(limits.isoMin.toDouble(), limits.isoMax.toDouble()).roundToInt()
        t = t.coerceIn(limits.secondsMin, limits.secondsMax)
        // The aperture readout shows what the film camera would have used at its nearest shutter speed.
        val filmShutter = body?.let { t.coerceIn(it.fastest, it.slowest) } ?: t
        return ExposureSolver.finish(
            ev100, aperture, t, isoInt, boxIso, lens, Constants.METER_BIAS_EV, simulatedFrom = filmShutter,
        )
    }
}
