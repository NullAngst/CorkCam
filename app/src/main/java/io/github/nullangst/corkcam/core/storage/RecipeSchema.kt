package io.github.nullangst.corkcam.core.storage

import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.ExposureSolver
import io.github.nullangst.corkcam.core.emulation.GrainPin
import org.json.JSONObject
import kotlin.math.abs

/**
 * Recipe JSON. Every file carries its schema version so later versions of the
 * app upgrade old recipes instead of breaking them.
 */
object RecipeSchema {
    const val CURRENT = 2

    /** What every schema 1 recipe had written out as its halation, when nobody had changed it. */
    private const val V1_HALATION_STRENGTH = 0.12
    private const val V1_HALATION_RADIUS = 0.6
    /** Every film was metered at ISO 200 up to v0.7.0. */
    private const val V1_BOX_ISO = 200

    fun toJson(r: Recipe): String {
        val o = JSONObject()
        o.put("schema", CURRENT)
        o.put("mode", r.mode.name)
        o.put("body_id", r.bodyId)
        o.put("lens_id", r.lensId)
        o.put("film_style", r.filmStyle)
        o.put("grain_style", r.grainStyle)
        o.put("grain_pin", r.grainPin.name)
        o.put("grain_amount", r.grainAmount.toDouble())
        o.put("grain_offset_ev", r.grainOffsetEv.toDouble())
        o.put("simulated_aperture", r.simulatedAperture.toDouble())
        o.put("wb_preset", r.wbPreset.name)
        o.put("wb_kelvin", r.wbKelvin.toDouble())
        o.put("wb_tint", r.wbTint.toDouble())
        o.put("exposure_ev", r.exposureEv.toDouble())
        o.put("levels", JSONObject().apply {
            put("black", r.levelsBlack.toDouble())
            put("grey", r.levelsGrey.toDouble())
            put("white", r.levelsWhite.toDouble())
        })
        o.put("lens_correction", r.lensCorrection)
        o.put("lut", JSONObject().apply {
            put("path", r.lutPath)
            put("strength", r.lutStrength.toDouble())
            put("colorspace", r.lutColorSpace)
            put("interpolation", r.lutInterpolation)
        })
        o.put("crop", JSONObject().apply {
            put("left", r.crop.left.toDouble())
            put("top", r.crop.top.toDouble())
            put("right", r.crop.right.toDouble())
            put("bottom", r.crop.bottom.toDouble())
            put("rotation_deg", r.rotationDeg.toDouble())
            put("locked", r.cropLocked)
        })
        // Left out when the frame uses the stock's own halation.
        o.put("halation", JSONObject().apply {
            r.halationStrength?.let { put("strength", it.toDouble()) }
            r.halationRadius?.let { put("radius", it.toDouble()) }
        })
        o.put("highlight_recovery", r.highlightRecovery.toDouble())
        o.put("noise", JSONObject().apply {
            put("luma", r.noiseLuma.toDouble())
            put("chroma", r.noiseChroma.toDouble())
        })
        o.put("overrides", JSONObject().apply { r.overrides.forEach { (k, v) -> put(k, v.toDouble()) } })
        val c = r.capture
        o.put("capture", JSONObject().apply {
            put("camera_id", c.cameraId)
            put("physical_camera_id", c.physicalCameraId)
            put("raw_path", c.rawPath)
            put("dng_equivalent_focal_mm", c.dngEquivalentFocalMm.toDouble())
            put("phone_aperture", c.phoneAperture.toDouble())
            put("exposure_seconds", c.exposureSeconds)
            put("iso", c.iso)
            put("ev100", c.ev100)
            put("timestamp", c.timestamp)
            put("stack_frames", c.stackFrames)
            put("box_iso", c.boxIso)
            put("film_margin_ev", c.filmMarginEv.toDouble())
            put("film_meter_offset_ev", c.filmMeterOffsetEv.toDouble())
            put("exposure_bias_ev", c.exposureBiasEv.toDouble())
        })
        return o.toString(2)
    }

    fun fromJson(json: String): Recipe {
        val o = upgrade(JSONObject(json))
        val d = Recipe()
        val levels = o.optJSONObject("levels")
        val lut = o.optJSONObject("lut")
        val crop = o.optJSONObject("crop")
        val hal = o.optJSONObject("halation")
        val noise = o.optJSONObject("noise")
        val cap = o.optJSONObject("capture")
        val overrides = o.optJSONObject("overrides")?.let { ov ->
            ov.keys().asSequence().associateWith { ov.getDouble(it).toFloat() }
        } ?: emptyMap()
        return Recipe(
            schema = CURRENT,
            mode = EmulationMode.of(o.optString("mode")),
            bodyId = o.optString("body_id", d.bodyId),
            lensId = o.optString("lens_id", d.lensId),
            filmStyle = o.optString("film_style", d.filmStyle),
            grainStyle = o.optString("grain_style", d.grainStyle),
            grainPin = GrainPin.of(o.optString("grain_pin")),
            grainAmount = o.f("grain_amount", d.grainAmount),
            grainOffsetEv = o.f("grain_offset_ev", d.grainOffsetEv),
            simulatedAperture = o.f("simulated_aperture", d.simulatedAperture),
            wbPreset = WbPreset.of(o.optString("wb_preset")),
            wbKelvin = o.f("wb_kelvin", d.wbKelvin),
            wbTint = o.f("wb_tint", d.wbTint),
            exposureEv = o.f("exposure_ev", d.exposureEv),
            levelsBlack = levels.f("black", d.levelsBlack),
            levelsGrey = levels.f("grey", d.levelsGrey),
            levelsWhite = levels.f("white", d.levelsWhite),
            lensCorrection = o.optBoolean("lens_correction", d.lensCorrection),
            lutPath = lut?.optString("path", "") ?: "",
            lutStrength = lut.f("strength", d.lutStrength),
            lutColorSpace = lut?.optInt("colorspace", 0) ?: 0,
            lutInterpolation = lut?.optInt("interpolation", 0) ?: 0,
            crop = CropRect(crop.f("left", 0f), crop.f("top", 0f), crop.f("right", 1f), crop.f("bottom", 1f)),
            rotationDeg = crop.f("rotation_deg", 0f),
            cropLocked = crop?.optBoolean("locked", true) ?: true,
            halationStrength = hal.optionalF("strength"),
            halationRadius = hal.optionalF("radius"),
            highlightRecovery = o.f("highlight_recovery", d.highlightRecovery),
            noiseLuma = noise.f("luma", 0f),
            noiseChroma = noise.f("chroma", 0f),
            overrides = overrides,
            capture = CaptureInfo(
                cameraId = cap?.optString("camera_id", "") ?: "",
                physicalCameraId = cap?.optString("physical_camera_id", "") ?: "",
                rawPath = cap?.optString("raw_path", "") ?: "",
                dngEquivalentFocalMm = cap.f("dng_equivalent_focal_mm", 24f),
                phoneAperture = cap.f("phone_aperture", 1.68f),
                exposureSeconds = cap?.optDouble("exposure_seconds", 0.0) ?: 0.0,
                iso = cap?.optInt("iso", 0) ?: 0,
                ev100 = cap?.optDouble("ev100", 0.0) ?: 0.0,
                timestamp = cap?.optLong("timestamp", 0L) ?: 0L,
                stackFrames = cap?.optInt("stack_frames", 1) ?: 1,
                boxIso = cap?.optInt("box_iso", 0) ?: 0,
                filmMarginEv = cap.f("film_margin_ev", 0f),
                filmMeterOffsetEv = cap.f("film_meter_offset_ev", 0f),
                exposureBiasEv = cap.f("exposure_bias_ev", 0f),
            ),
        )
    }

    /** Upgrades older recipe JSON in place, one schema at a time. */
    private fun upgrade(o: JSONObject): JSONObject {
        val v = o.optInt("schema", 1)
        require(v <= CURRENT) { "recipe schema $v is newer than this app understands ($CURRENT)" }
        if (v < 2) upgradeTo2(o)
        return o
    }

    /**
     * Schema 2 leaves halation out when it is the stock's own, and keeps what
     * the light was at capture so the grain can follow a change of film.
     * Schema 1 pushed by the phone's ISO over a fixed ISO 200, so both can be
     * worked back from the grain offset and the ISO.
     */
    private fun upgradeTo2(o: JSONObject) {
        o.optJSONObject("halation")?.let { h ->
            if (abs(h.optDouble("strength", 0.0) - V1_HALATION_STRENGTH) < 1e-4) h.remove("strength")
            if (abs(h.optDouble("radius", 0.0) - V1_HALATION_RADIUS) < 1e-4) h.remove("radius")
        }
        val cap = o.optJSONObject("capture") ?: return
        val iso = cap.optInt("iso", 0)
        // Imports have an ISO too, but no reading of the scene.
        if (iso <= 0 || cap.optDouble("ev100", 0.0) == 0.0) return
        val margin = ExposureSolver.log2(V1_BOX_ISO.toDouble() / iso)
        cap.put("box_iso", V1_BOX_ISO)
        cap.put("film_margin_ev", margin)
        cap.put("film_meter_offset_ev", o.optDouble("grain_offset_ev", 0.0) + maxOf(0.0, -margin))
    }

    private fun JSONObject?.optionalF(key: String): Float? =
        if (this == null || !has(key)) null else optDouble(key).toFloat()

    private fun JSONObject?.f(key: String, default: Float): Float =
        if (this == null || !has(key)) default else optDouble(key, default.toDouble()).toFloat()
}
