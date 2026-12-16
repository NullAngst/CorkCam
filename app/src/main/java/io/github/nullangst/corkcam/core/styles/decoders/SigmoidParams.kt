package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

/** Darktable sigmoid, parameter version 3 (with the primaries controls). */
val SigmoidV3 = StructLayout(
    "sigmoid", 3, listOf(
        f32("middle_grey_contrast", "Contrast", 0.1f, 10f, 1.5f, editable = true),
        f32("contrast_skewness", "Skew", -1f, 1f, 0f, editable = true),
        f32("display_white_target", "Target white", 20f, 1600f, 100f, editable = true),
        f32("display_black_target", "Target black", 0f, 20f, 0.0152f, editable = true),
        i32("color_processing", 0),
        f32("hue_preservation", "Preserve hue", 0f, 100f, 100f, editable = true),
        f32("red_inset"), f32("green_inset"), f32("blue_inset"),
        f32("red_rotation"), f32("green_rotation"), f32("blue_rotation"),
        f32("purity"),
        i32("base_primaries", 0),
    )
)
