package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.ParamField
import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.bool
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

const val RGBCURVE_MAX_NODES = 20

private fun curveNodes(): List<ParamField> = (0 until 3).flatMap { c ->
    (0 until RGBCURVE_MAX_NODES).flatMap { n -> listOf(f32("x_${c}_$n"), f32("y_${c}_$n")) }
}

/**
 * Darktable rgb curve, parameter version 1. Channel 0 is the linked RGB curve,
 * 1 and 2 are green and blue in independent mode. Curve types: 0 cubic spline,
 * 1 Catmull-Rom, 2 monotone Hermite.
 */
val RgbCurveV1 = StructLayout(
    "rgbcurve", 1,
    curveNodes() + listOf(
        i32("num_nodes_0", 2), i32("num_nodes_1", 2), i32("num_nodes_2", 2),
        i32("type_0", 2), i32("type_1", 2), i32("type_2", 2),
        i32("autoscale", 1),
        bool("compensate_middle_grey", false),
        i32("preserve_colors", 1),
    )
)

/** Reads one channel's nodes as (x, y) pairs. */
fun curvePoints(p: io.github.nullangst.corkcam.core.styles.ModuleParams, channel: Int): List<Pair<Float, Float>> {
    val n = p.i("num_nodes_$channel").coerceIn(0, RGBCURVE_MAX_NODES)
    return (0 until n).map { p.f("x_${channel}_$it") to p.f("y_${channel}_$it") }
}
