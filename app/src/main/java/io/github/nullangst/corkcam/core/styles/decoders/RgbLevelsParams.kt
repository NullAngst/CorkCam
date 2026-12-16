package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

/**
 * Darktable rgb levels, parameter version 2. `levels_c_k` is channel c
 * (0 = linked or red, 1 green, 2 blue) and k (0 black, 1 grey, 2 white).
 */
val RgbLevelsV2 = StructLayout(
    "rgblevels", 2, listOf(
        i32("autoscale", 0),
        i32("preserve_colors", 0),
        f32("levels_0_0", "Black point", 0f, 1f, 0f, 100f, editable = true),
        f32("levels_0_1", "Grey point", 0f, 1f, 0.5f, 100f, editable = true),
        f32("levels_0_2", "White point", 0f, 1f, 1f, 100f, editable = true),
        f32("levels_1_0", default = 0f),
        f32("levels_1_1", default = 0.5f),
        f32("levels_1_2", default = 1f),
        f32("levels_2_0", default = 0f),
        f32("levels_2_1", default = 0.5f),
        f32("levels_2_2", default = 1f),
    )
)
