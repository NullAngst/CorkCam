package io.github.nullangst.corkcam.core.storage

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.GrainPin

/** White balance presets in kelvin and tint. AS_SHOT uses the DNG's neutral. */
enum class WbPreset(val label: String, val kelvin: Float?, val tint: Float) {
    AS_SHOT("As shot", null, 0f),
    DAYLIGHT("Daylight", 5500f, 0f),
    CLOUDY("Cloudy", 6500f, 0f),
    SHADE("Shade", 7500f, 0f),
    TUNGSTEN("Tungsten", 2850f, 0f),
    FLUORESCENT("Fluorescent", 4000f, 10f),
    FLASH("Flash", 5900f, 0f),
    CUSTOM("Custom", null, 0f);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: AS_SHOT
    }
}

/** Crop in normalized coordinates of the developed frame (before the user crop). */
data class CropRect(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Facts about the capture, written once and never edited. */
data class CaptureInfo(
    val cameraId: String = "",
    val physicalCameraId: String = "",
    val rawPath: String = "",
    /** Equivalent focal length of the DNG as saved (after any in-sensor crop). */
    val dngEquivalentFocalMm: Float = 24f,
    val phoneAperture: Float = 1.68f,
    val exposureSeconds: Double = 0.0,
    val iso: Int = 0,
    val ev100: Double = 0.0,
    val timestamp: Long = 0L,
    val stackFrames: Int = 1,
)

/**
 * Everything needed to develop a frame from its DNG. Nothing is baked into the
 * DNG; edit mode only changes this.
 */
data class Recipe(
    val schema: Int = RecipeSchema.CURRENT,
    val mode: EmulationMode = EmulationMode.FULL,
    val bodyId: String = Constants.BUNDLED_BODY_ID,
    val lensId: String = Constants.BUNDLED_LENS_ID,
    val filmStyle: String = Constants.DEFAULT_FILM_STYLE,
    val grainStyle: String = Constants.DEFAULT_GRAIN_STYLE,
    val grainPin: GrainPin = GrainPin.AUTO,
    val grainAmount: Float = 1f,
    /** Meter offset minus push, set at capture. Drives the grain blend. */
    val grainOffsetEv: Float = 0f,
    val simulatedAperture: Float = 1.8f,
    val wbPreset: WbPreset = WbPreset.AS_SHOT,
    val wbKelvin: Float = 5500f,
    val wbTint: Float = 0f,
    val exposureEv: Float = 0f,
    val levelsBlack: Float = 0f,
    val levelsGrey: Float = 0.5f,
    val levelsWhite: Float = 1f,
    val lensCorrection: Boolean = true,
    val lutPath: String = "",
    val lutStrength: Float = 1f,
    val lutColorSpace: Int = 0,
    val lutInterpolation: Int = 0,
    val crop: CropRect = CropRect(),
    val rotationDeg: Float = 0f,
    val cropLocked: Boolean = true,
    val halationStrength: Float = Constants.FILM_HALATION_STRENGTH,
    val halationRadius: Float = Constants.FILM_HALATION_RADIUS,
    val highlightRecovery: Float = 1f,
    val noiseLuma: Float = 0f,
    val noiseChroma: Float = 0f,
    /** Advanced panel edits, keyed "operation.field". They win over the style's values. */
    val overrides: Map<String, Float> = emptyMap(),
    val capture: CaptureInfo = CaptureInfo(),
)
