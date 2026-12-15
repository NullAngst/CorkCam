package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.f32

/**
 * Darktable white balance, parameter version 3. Recognized so it is reported
 * clearly, but never applied: its coefficients are multipliers for the camera
 * the style was made on, and mean nothing on another sensor.
 */
val TemperatureV3 = StructLayout(
    "temperature", 3, listOf(
        f32("red", default = 1f),
        f32("green", default = 1f),
        f32("blue", default = 1f),
        f32("g2", default = 1f),
    )
)
