package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

/**
 * Darktable grain, parameter version 2. `scale` is stored divided by
 * Darktable's grain scale factor; the slider shows scale * 213.2.
 */
val GrainV2 = StructLayout(
    "grain", 2, listOf(
        i32("channel", 2),
        f32(
            "scale", "Coarseness", 20f / Constants.DARKTABLE_GRAIN_SCALE_FACTOR,
            6400f / Constants.DARKTABLE_GRAIN_SCALE_FACTOR, 1600f / Constants.DARKTABLE_GRAIN_SCALE_FACTOR,
            display = Constants.DARKTABLE_GRAIN_SCALE_FACTOR, editable = true,
        ),
        f32("strength", "Strength", 0f, 100f, 25f, editable = true),
        f32("midtones_bias", "Midtones bias", 0f, 100f, 100f, editable = true),
    )
)
