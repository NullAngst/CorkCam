package io.github.nullangst.corkcam.core.camera

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.abs

/**
 * Which way up the phone is held, in quarter turns clockwise from upright.
 * The photo's orientation and the camera screen's layout both follow this, so
 * a picture always comes out the way the screen showed it.
 */
object PhoneTurn {

    /** [current] stays until the phone is clearly past it, so the layout doesn't flip back and forth at 45 degrees. */
    fun next(current: Int, degrees: Int): Int {
        val away = abs(Math.floorMod(degrees - current + 180, 360) - 180)
        return if (away <= Constants.TURN_HOLD_DEGREES) current else ((degrees + 45) / 90 * 90) % 360
    }

    /**
     * How far to turn what's drawn, clockwise, so it reads upright. The window
     * itself never rotates, since that would restart the camera. Upside down
     * keeps the upright layout.
     */
    fun screenRotation(turn: Int): Int = when (turn) {
        90 -> 270
        270 -> 90
        else -> 0
    }
}
