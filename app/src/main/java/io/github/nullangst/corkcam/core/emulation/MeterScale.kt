package io.github.nullangst.corkcam.core.emulation

import kotlin.math.abs
import kotlin.math.ln

/**
 * The f-stop scale next to the viewfinder's frame: which stops are marked for
 * a lens, and where the needle sits between them.
 */
class MeterScale(val widest: Double, val narrowest: Double) {

    /** The lens's own ends, and the full stops between them that leave room for the ends' numbers. */
    val stops: List<Double> =
        listOf(widest) + FULL_STOPS.filter { it > widest * END_ROOM && it < narrowest / END_ROOM } + narrowest

    /** 0 at the widest stop, 1 at the narrowest. Outside that, the lens can't do it. */
    fun position(fStop: Double): Double = ln(fStop / widest) / ln(narrowest / widest)

    fun nearest(fStop: Double): Double = stops.minBy { abs(ln(it / fStop)) }

    companion object {
        private val FULL_STOPS = listOf(1.0, 1.4, 2.0, 2.8, 4.0, 5.6, 8.0, 11.0, 16.0, 22.0, 32.0, 45.0)
        private const val END_ROOM = 1.2

        /** Lens markings drop the zero: 5.6 but 8. */
        fun mark(fStop: Double): String = if (abs(fStop - Math.rint(fStop)) < 0.05) "${Math.rint(fStop).toInt()}" else "%.1f".format(fStop)
    }
}
