package io.github.nullangst.corkcam.core.styles.decoders

import io.github.nullangst.corkcam.core.styles.StructLayout
import io.github.nullangst.corkcam.core.styles.f32
import io.github.nullangst.corkcam.core.styles.i32

/** Darktable color balance rgb, parameter version 5. */
val ColorBalanceRgbV5 = StructLayout(
    "colorbalancergb", 5, listOf(
        f32("shadows_Y", "Shadows lift luminance", -1f, 1f, display = 100f, editable = true),
        f32("shadows_C", "Shadows lift chroma", 0f, 0.5f, display = 100f, editable = true),
        f32("shadows_H", "Shadows lift hue", 0f, 360f, editable = true),
        f32("midtones_Y", "Midtones power luminance", -1f, 1f, display = 100f, editable = true),
        f32("midtones_C", "Midtones power chroma", 0f, 0.5f, display = 100f, editable = true),
        f32("midtones_H", "Midtones power hue", 0f, 360f, editable = true),
        f32("highlights_Y", "Highlights gain luminance", -1f, 1f, display = 100f, editable = true),
        f32("highlights_C", "Highlights gain chroma", 0f, 0.5f, display = 100f, editable = true),
        f32("highlights_H", "Highlights gain hue", 0f, 360f, editable = true),
        f32("global_Y", "Global offset luminance", -1f, 1f, display = 100f, editable = true),
        f32("global_C", "Global offset chroma", 0f, 0.5f, display = 100f, editable = true),
        f32("global_H", "Global offset hue", 0f, 360f, editable = true),
        f32("shadows_weight", "Shadows fall-off", 0f, 3f, 1f),
        f32("white_fulcrum", "White fulcrum", -16f, 16f),
        f32("highlights_weight", "Highlights fall-off", 0f, 3f, 1f),
        f32("chroma_shadows", "Chroma shadows", -1f, 1f, display = 100f, editable = true),
        f32("chroma_highlights", "Chroma highlights", -1f, 1f, display = 100f, editable = true),
        f32("chroma_global", "Chroma global", -1f, 1f, display = 100f, editable = true),
        f32("chroma_midtones", "Chroma midtones", -1f, 1f, display = 100f, editable = true),
        f32("saturation_global", "Saturation global", -1f, 1f, display = 100f, editable = true),
        f32("saturation_highlights", "Saturation highlights", -1f, 1f, display = 100f, editable = true),
        f32("saturation_midtones", "Saturation midtones", -1f, 1f, display = 100f, editable = true),
        f32("saturation_shadows", "Saturation shadows", -1f, 1f, display = 100f, editable = true),
        f32("hue_angle", "Hue shift", -180f, 180f, editable = true),
        f32("brilliance_global", "Brilliance global", -1f, 1f, display = 100f, editable = true),
        f32("brilliance_highlights", "Brilliance highlights", -1f, 1f, display = 100f, editable = true),
        f32("brilliance_midtones", "Brilliance midtones", -1f, 1f, display = 100f, editable = true),
        f32("brilliance_shadows", "Brilliance shadows", -1f, 1f, display = 100f, editable = true),
        f32("mask_grey_fulcrum", "Mask grey fulcrum", 0f, 1f, 0.1845f),
        f32("vibrance", "Vibrance", -1f, 1f, display = 100f, editable = true),
        f32("grey_fulcrum", "Contrast grey fulcrum", 0f, 1f, 0.1845f),
        f32("contrast", "Contrast", -1f, 1f, display = 100f, editable = true),
        i32("saturation_formula", 1),
    )
)
