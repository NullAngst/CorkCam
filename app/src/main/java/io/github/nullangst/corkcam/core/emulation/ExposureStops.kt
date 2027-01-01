package io.github.nullangst.corkcam.core.emulation

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** The steps the camera screen's wheel has, and how each one is written. */
object ExposureStops {

    /** Shutter speeds for when no camera body is emulated, fastest first. */
    val PHONE_SPEEDS: List<Double> = listOf(
        1.0 / 8000, 1.0 / 4000, 1.0 / 2000, 1.0 / 1000, 1.0 / 500, 1.0 / 250, 1.0 / 125, 1.0 / 60,
        1.0 / 30, 1.0 / 15, 1.0 / 8, 1.0 / 4, 1.0 / 2, 1.0, 2.0, 4.0, 8.0, 15.0, 30.0,
    )

    val ISOS: List<Int> = listOf(25, 50, 100, 200, 400, 800, 1600, 3200, 6400, 12800)

    /** Exposure compensation from -3 to +3 EV in thirds. */
    val COMPENSATION: List<Double> = (-9..9).map { it / 3.0 }

    /** The one closest to [target] in stops. */
    fun nearest(values: List<Double>, target: Double): Double = values.minByOrNull { abs(ln(it / target)) } ?: target

    /** 1/250, 1/2, 1", 2.5" */
    fun speed(seconds: Double): String = when {
        seconds < 1.0 -> "1/${(1.0 / seconds).roundToInt()}"
        seconds % 1.0 == 0.0 -> "${seconds.toInt()}\""
        else -> "%.1f\"".format(seconds)
    }

    /** What's engraved on a shutter dial: 250 for 1/250. */
    fun dialMark(seconds: Double): String = speed(seconds).removePrefix("1/")
}
