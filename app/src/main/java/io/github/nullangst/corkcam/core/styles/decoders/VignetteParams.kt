package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.bool
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

/** Darktable vignetting, parameter version 4. */
val VignetteV4 = StructLayout(
    "vignette", 4, listOf(
        f32("scale", "Scale", 0f, 100f, 80f, editable = true),
        f32("falloff_scale", "Fall-off strength", 0f, 100f, 50f, editable = true),
        f32("brightness", "Brightness", -1f, 1f, -0.5f, 100f, editable = true),
        f32("saturation", "Saturation", -1f, 1f, -0.5f, 100f, editable = true),
        f32("center_x", default = 0f),
        f32("center_y", default = 0f),
        bool("autoratio", false),
        f32("whratio", "Width/height ratio", 0f, 2f, 1f),
        f32("shape", "Shape", 0f, 5f, 1f),
        i32("dithering", 0),
        bool("unbound", true),
    )
)
