package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.ParamField
import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.bool
import io.github.nullangst.corkcam.core.styles.f32

/** The eight hue nodes of Darktable's color equalizer, in struct order. */
val COLOR_EQUAL_NODES = listOf("red", "orange", "yellow", "green", "cyan", "blue", "lavender", "magenta")

private fun nodeFields(prefix: String, label: String, min: Float, max: Float, default: Float, display: Float) =
    COLOR_EQUAL_NODES.map { n ->
        f32("${prefix}_$n", "$label $n", min, max, default, display, editable = true)
    }

/** Darktable color equalizer, parameter version 4. */
val ColorEqualV4 = StructLayout(
    "colorequal", 4,
    listOf<ParamField>(
        f32("threshold", "Saturation threshold", 0f, 0.3f, 0.1f),
        f32("smoothing_hue", "Hue curve", 0.05f, 2f, 1f, editable = true),
        f32("contrast", "Contrast", -1f, 1f),
        f32("white_level", "White level", -2f, 16f, 1f),
        f32("chroma_size", "Analysis radius", 1f, 10f, 1.5f),
        f32("param_size", "Effect radius", 1f, 128f, 1f),
        bool("use_filter", true),
    ) +
        nodeFields("sat", "Saturation", 0f, 2f, 1f, 100f) +
        nodeFields("hue", "Hue", -180f, 180f, 0f, 1f) +
        nodeFields("bright", "Brightness", 0f, 2f, 1f, 100f) +
        listOf(f32("hue_shift", "Node hue shift", -23f, 23f))
)
