package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the phone sensor can do, from CameraCharacteristics. */
data class SensorLimits(val isoMin: Int, val isoMax: Int, val secondsMin: Double, val secondsMax: Double)

/**
 * A solved exposure. [seconds] and [iso] are what the phone shoots;
 * [filmSeconds] and [simulatedAperture] are what the film camera would have
 * used for the same picture on the chosen film. The two differ because the
 * phone can't stop down and doesn't need the film's speed.
 *
 * [meterOffsetEv] is how far the phone's exposure sits from the meter, and
 * [grainOffsetEv] is what the negative would have seen. [filmMarginEv] is how
 * many stops of light the film had to spare with the lens wide open; negative
 * is how far it has to be pushed. [warning] is set when the film camera would
 * have blinked its over or under warning.
 */
data class SolvedExposure(
    val seconds: Double,
    val iso: Int,
    val meterOffsetEv: Double,
    val grainOffsetEv: Double,
    val simulatedAperture: Double,
    val warning: String? = null,
    /** Frames Auto wants stacked for this exposure; 1 is a single frame. */
    val stackFrames: Int = 1,
    val filmSeconds: Double = seconds,
    val filmMarginEv: Double = 0.0,
    /** Deliberate underexposure to protect highlights, lifted back when developing. */
    val biasEv: Double = 0.0,
)

/**
 * Exposure arithmetic. EV100 is the scene brightness at ISO 100, measured with
 * the phone's fixed aperture N: EV100 = log2(N^2 / t) - log2(ISO / 100).
 */
object ExposureSolver {

    fun log2(x: Double) = ln(x) / ln(2.0)

    fun ev100(aperture: Double, seconds: Double, iso: Double): Double =
        log2(aperture * aperture / seconds) - log2(iso / 100.0)

    fun secondsFor(ev100: Double, aperture: Double, iso: Double): Double =
        aperture * aperture / (2.0.pow(ev100) * iso / 100.0)

    fun isoFor(ev100: Double, aperture: Double, seconds: Double): Double =
        100.0 * aperture * aperture / (seconds * 2.0.pow(ev100))

    /** The f-stop that would expose film at [boxIso] correctly with this shutter. */
    fun simulatedAperture(ev100: Double, seconds: Double, boxIso: Int): Double =
        sqrt(seconds * 2.0.pow(ev100) * boxIso / 100.0)

    fun meterOffset(ev100: Double, aperture: Double, seconds: Double, iso: Double): Double =
        log2(seconds * iso * 2.0.pow(ev100) / (100.0 * aperture * aperture))

    /**
     * Light the film didn't get is made up by pushing it, which coarsens the
     * grain. Light to spare is not credited as a pull: a film camera would
     * have stopped down. [marginEv] is [SolvedExposure.filmMarginEv].
     */
    fun grainOffset(meterOffsetEv: Double, marginEv: Double): Double =
        meterOffsetEv - maxOf(0.0, -marginEv)

    /**
     * You set the shutter speed the film camera uses; ISO follows, shown as a
     * simulated aperture. When even the lowest ISO would overexpose at that speed
     * (the phone can't stop down), the phone shortens its own exposure instead,
     * so the frame stays correctly exposed and the emulated settings stay as set.
     */
    fun shutterPriority(
        ev100: Double,
        aperture: Double,
        seconds: Double,
        boxIso: Int,
        limits: SensorLimits,
        lens: LensProfile?,
        compEv: Double = 0.0,
    ): SolvedExposure {
        val chosen = seconds.coerceIn(limits.secondsMin, limits.secondsMax)
        val (t, iso) = phoneExposureFor(ev100 - compEv, aperture, chosen, limits)
        return finish(ev100, aperture, t, iso, boxIso, lens, chosen, compEv)
    }

    /** You set the simulated f-stop; the shutter follows as the film camera would pick it. */
    fun aperturePriority(
        ev100: Double,
        aperture: Double,
        fStop: Double,
        boxIso: Int,
        limits: SensorLimits,
        body: BodyProfile?,
        lens: LensProfile?,
        compEv: Double = 0.0,
    ): SolvedExposure {
        val target = ev100 - compEv
        var chosen = fStop * fStop * 100.0 / (2.0.pow(target) * boxIso)
        if (body != null) chosen = body.snapShutter(chosen.coerceIn(body.fastest, body.slowest))
        chosen = chosen.coerceIn(limits.secondsMin, limits.secondsMax)
        val (t, iso) = phoneExposureFor(target, aperture, chosen, limits)
        return finish(ev100, aperture, t, iso, boxIso, lens, chosen, compEv)
    }

    /**
     * The phone's exposure for the film camera's shutter speed: whatever ISO
     * that takes. At minimum ISO the exposure gets shorter instead, and past
     * maximum ISO it stays short of the target.
     */
    internal fun phoneExposureFor(target: Double, aperture: Double, chosen: Double, limits: SensorLimits): Pair<Double, Int> {
        val iso = isoFor(target, aperture, chosen)
        if (iso >= limits.isoMin) {
            return chosen to iso.coerceAtMost(limits.isoMax.toDouble()).roundToInt()
        }
        val t = secondsFor(target, aperture, limits.isoMin.toDouble()).coerceIn(limits.secondsMin, limits.secondsMax)
        return t to limits.isoMin
    }

    /**
     * You set both; the app only reports where that sits. The ISO you set is
     * taken as the speed the film is rated at, so going past the box is a push.
     */
    fun manual(
        ev100: Double,
        aperture: Double,
        seconds: Double,
        iso: Int,
        boxIso: Int,
        limits: SensorLimits,
        lens: LensProfile?,
    ): SolvedExposure {
        val t = seconds.coerceIn(limits.secondsMin, limits.secondsMax)
        val s = iso.coerceIn(limits.isoMin, limits.isoMax)
        val meter = meterOffset(ev100, aperture, t, s.toDouble())
        val margin = log2(boxIso.toDouble() / s)
        val (f, warning) = onLens(simulatedAperture(ev100, t, boxIso), lens, aperture)
        return SolvedExposure(t, s, meter, grainOffset(meter, margin), f, warning, filmSeconds = t, filmMarginEv = margin)
    }

    /**
     * Puts the film camera's side next to the phone's exposure [t] and [iso].
     * [filmSeconds] is the film camera's shutter, [compEv] the compensation
     * both share, and [biasEv] the phone's own highlight protection, which the
     * negative never saw.
     */
    internal fun finish(
        ev100: Double,
        aperture: Double,
        t: Double,
        iso: Int,
        boxIso: Int,
        lens: LensProfile?,
        filmSeconds: Double,
        compEv: Double = 0.0,
        biasEv: Double = 0.0,
    ): SolvedExposure {
        val meter = meterOffset(ev100, aperture, t, iso.toDouble())
        val rawF = simulatedAperture(ev100 - compEv, filmSeconds, boxIso)
        val margin = 2.0 * log2(rawF / widest(lens, aperture))
        val (f, warning) = onLens(rawF, lens, aperture)
        return SolvedExposure(
            t, iso, meter, grainOffset(meter - biasEv, margin), f, warning,
            filmSeconds = filmSeconds, filmMarginEv = margin, biasEv = biasEv,
        )
    }

    /** Widest f-stop of the emulated lens, or of the phone when no lens is emulated. */
    internal fun widest(lens: LensProfile?, phoneAperture: Double) = lens?.apertureMax ?: phoneAperture

    /** The f-stop the lens can actually set, and the warning when that isn't enough. */
    private fun onLens(rawF: Double, lens: LensProfile?, phoneAperture: Double): Pair<Double, String?> {
        if (lens == null) return rawF to null
        val stops = Constants.EXPOSURE_WARNING_STOPS
        val warning = when {
            2.0 * log2(widest(lens, phoneAperture) / rawF) > stops -> "under"
            2.0 * log2(rawF / lens.apertureMin) > stops -> "over"
            else -> null
        }
        return lens.clampAperture(rawF) to warning
    }
}
