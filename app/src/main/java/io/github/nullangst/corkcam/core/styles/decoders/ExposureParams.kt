package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.bool
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

private val V6_FIELDS = listOf(
    i32("mode", 0),
    f32("black", "Black level correction", -1f, 1f),
    f32("exposure", "Exposure", -18f, 18f),
    f32("deflicker_percentile", "Deflicker percentile", 0f, 100f, 50f),
    f32("deflicker_target_level", "Deflicker target", -18f, 18f, -4f),
    bool("compensate_exposure_bias", false),
)

/** Darktable exposure, parameter version 6. CorkCam writes this one, since every later Darktable upgrades it. */
val ExposureV6 = StructLayout("exposure", 6, V6_FIELDS)

/** Darktable exposure, parameter version 7 (Darktable 5.6 and 5.8). */
val ExposureV7 = StructLayout("exposure", 7, V6_FIELDS + bool("compensate_hilite_pres", true))
