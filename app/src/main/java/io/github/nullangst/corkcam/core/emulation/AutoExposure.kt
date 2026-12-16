package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Auto mode: nothing to set. Keeps ISO at the film's box speed while the light
 * allows, and raises it only once the shutter would drop below a handheld-safe
 * speed, 1 / (2 x equivalent focal length). With optical stabilization that
 * limit is [Constants.OIS_HANDHELD_STOPS] slower, but never slower than
 * [Constants.OIS_SLOWEST_SECONDS], since OIS doesn't stop people moving.
 * Exposes a little under the meter ([Constants.METER_BIAS_EV]) to protect
 * single-frame RAW highlights; that bias does not count toward grain, since
 * the tone mapper lifts it back.
 *
 * With [autoStack], once the shutter is at that limit and ISO is pushed past
 * [Constants.AUTO_STACK_PUSH_EV] stops above box speed, it asks for a stack of
 * frames, more the darker it gets: averaging N frames cuts noise by sqrt(N).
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
        stabilized: Boolean = false,
        autoStack: Boolean = false,
    ): SolvedExposure {
        val target = ev100 - Constants.METER_BIAS_EV - compEv
        val handheld = handheldSeconds(equivalentFocalMm, stabilized)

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
        val solved = ExposureSolver.finish(
            ev100, aperture, t, isoInt, boxIso, lens, Constants.METER_BIAS_EV, simulatedFrom = filmShutter,
        )
        if (!autoStack || t < handheld * 0.99) return solved
        val pushEv = ExposureSolver.log2(isoInt.toDouble() / boxIso)
        if (pushEv < Constants.AUTO_STACK_PUSH_EV) return solved
        val frames = 2.0.pow(pushEv - 1.0).roundToInt().coerceIn(Constants.STACK_MIN_FRAMES, Constants.STACK_MAX_FRAMES)
        return solved.copy(stackFrames = frames)
    }

    /** Slowest shutter Auto will use handheld at this framing. */
    fun handheldSeconds(equivalentFocalMm: Double, stabilized: Boolean): Double {
        val base = 1.0 / (Constants.HANDHELD_FACTOR * equivalentFocalMm.coerceAtLeast(10.0))
        return if (stabilized) minOf(base * 2.0.pow(Constants.OIS_HANDHELD_STOPS), Constants.OIS_SLOWEST_SECONDS) else base
    }
}
