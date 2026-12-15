package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.chars
import io.github.nullangst.corkcam.core.styles.i32

/** LUT color spaces, numbered as Darktable's lut3d module numbers them. */
enum class LutColorSpace(val dt: Int, val label: String) {
    SRGB(0, "sRGB"),
    ARGB(1, "Adobe RGB"),
    REC709(2, "Rec.709"),
    LIN_REC709(3, "linear sRGB / Rec.709"),
    LIN_REC2020(4, "linear Rec.2020");

    companion object {
        fun of(dt: Int) = entries.firstOrNull { it.dt == dt } ?: SRGB
    }
}

/** LUT interpolation, numbered as Darktable numbers it. */
enum class LutInterpolation(val dt: Int, val label: String) {
    TETRAHEDRAL(0, "Tetrahedral"),
    TRILINEAR(1, "Trilinear"),
    PYRAMID(2, "Pyramid");

    companion object {
        fun of(dt: Int) = entries.firstOrNull { it.dt == dt } ?: TETRAHEDRAL
    }
}

/**
 * Darktable LUT 3D, parameter version 3. `filepath` is relative to the LUT
 * root folder, which in CorkCam is the LUT folder picked in settings.
 */
val Lut3dV3 = StructLayout(
    "lut3d", 3, listOf(
        chars("filepath", 512),
        i32("colorspace", 0),
        i32("interpolation", 0),
        i32("nb_keypoints", 0),
        chars("c_clut", 2048 * 2 * 3),
        chars("lutname", 128),
        i32("gmic_version", 0),
    )
)
