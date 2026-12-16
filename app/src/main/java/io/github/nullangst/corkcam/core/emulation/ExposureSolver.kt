package io.github.nullangst.corkcam.core.emulation

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the phone sensor can do, from CameraCharacteristics. */
data class SensorLimits(val isoMin: Int, val isoMax: Int, val secondsMin: Double, val secondsMax: Double)

/**
 * A solved exposure. [meterOffsetEv] is how far it sits from the meter.
 * [grainOffsetEv] is what the negative would have seen: the meter offset minus
 * any push from running above box speed. [warning] is set when the film camera
 * would have blinked its over or under warning.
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
     * Running above box speed is a push and coarsens grain. Running below it is
     * not credited as a pull: the phone lowers ISO in bright light only because
     * its aperture is fixed, where a film camera would have stopped down.
     */
    fun grainOffset(meterOffsetEv: Double, iso: Int, boxIso: Int): Double =
        meterOffsetEv - maxOf(0.0, log2(iso.toDouble() / boxIso))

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
        return finish(ev100, aperture, t, iso, boxIso, lens, simulatedFrom = chosen)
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
        return finish(ev100, aperture, t, iso, boxIso, lens, simulatedFrom = chosen)
    }

    /** ISO for the chosen shutter, falling back to a shorter phone exposure at minimum ISO. */
    private fun phoneExposureFor(target: Double, aperture: Double, chosen: Double, limits: SensorLimits): Pair<Double, Int> {
        val iso = isoFor(target, aperture, chosen)
        if (iso >= limits.isoMin) {
            return chosen to iso.coerceAtMost(limits.isoMax.toDouble()).roundToInt()
        }
        val t = secondsFor(target, aperture, limits.isoMin.toDouble()).coerceIn(limits.secondsMin, limits.secondsMax)
        return t to limits.isoMin
    }

    /** You set both; the app only reports where that sits. */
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
        return finish(ev100, aperture, t, s, boxIso, lens)
    }

    internal fun finish(
        ev100: Double,
        aperture: Double,
        t: Double,
        iso: Int,
        boxIso: Int,
        lens: LensProfile?,
        biasEv: Double = 0.0,
        simulatedFrom: Double = t,
    ): SolvedExposure {
        val meter = meterOffset(ev100, aperture, t, iso.toDouble())
        val grain = grainOffset(meter - biasEv, iso, boxIso)
        val rawF = simulatedAperture(ev100, simulatedFrom, boxIso)
        var warning: String? = null
        val f = if (lens != null) {
            when {
                rawF < lens.apertureMax -> { warning = "under"; lens.apertureMax }
                rawF > lens.apertureMin -> { warning = "over"; lens.apertureMin }
                else -> rawF
            }
        } else rawF
        return SolvedExposure(t, iso, meter, grain, f, warning)
    }
}
