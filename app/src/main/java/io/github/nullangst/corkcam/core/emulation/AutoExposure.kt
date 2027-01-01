package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Auto mode: nothing to set. [FilmProgram] picks the shutter speed the film
 * camera would use on the loaded film, and the phone shoots at that speed with
 * whatever ISO it needs, as low as it goes. A fast film means a fast shutter,
 * never a high phone ISO, so the only grain in the picture is the film's.
 *
 * The shutter is never slower than a handheld-safe speed,
 * 1 / (2 x equivalent focal length). With optical stabilization that limit is
 * [Constants.OIS_HANDHELD_STOPS] slower, but never slower than
 * [Constants.OIS_SLOWEST_SECONDS], since OIS doesn't stop people moving.
 *
 * Exposes a little under the meter ([Constants.METER_BIAS_EV]) to protect
 * single-frame RAW highlights. The bias goes into the frame's recipe, and
 * developing lifts it back.
 *
 * With [autoStack], once the phone's ISO is [Constants.AUTO_STACK_PUSH_EV]
 * stops past [Constants.AUTO_STACK_BASE_ISO], it asks for a stack of frames,
 * more the darker it gets: averaging N frames cuts noise by sqrt(N).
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
        val slowest = handheldSeconds(equivalentFocalMm, stabilized)
            .coerceIn(limits.secondsMin, minOf(limits.secondsMax, body?.slowest ?: limits.secondsMax))
        val fastest = maxOf(body?.fastest ?: 0.0, limits.secondsMin).coerceAtMost(slowest)
        val film = FilmProgram.shutterFor(ev100 - compEv, boxIso, lens, aperture, slowest, fastest)

        val target = ev100 - Constants.METER_BIAS_EV - compEv
        var (t, iso) = ExposureSolver.phoneExposureFor(target, aperture, film, limits)
        if (iso >= limits.isoMax) {
            // Too dark even at the highest ISO: a slower shutter than is safe by hand beats a black frame.
            iso = limits.isoMax
            t = ExposureSolver.secondsFor(target, aperture, iso.toDouble()).coerceIn(t, limits.secondsMax)
        }
        val solved = ExposureSolver.finish(ev100, aperture, t, iso, boxIso, lens, film, compEv, Constants.METER_BIAS_EV)
        if (!autoStack) return solved
        val pushEv = ExposureSolver.log2(iso.toDouble() / Constants.AUTO_STACK_BASE_ISO)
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
