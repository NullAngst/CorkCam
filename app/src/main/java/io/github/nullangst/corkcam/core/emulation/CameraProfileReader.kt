package io.github.nullangst.corkcam.core.emulation

import org.json.JSONArray
import org.json.JSONObject

/** Parses `*.body.json` and `*.lens.json` camera profiles. */
object CameraProfileReader {

    fun parseBody(json: String): BodyProfile {
        val o = JSONObject(json)
        val frame = o.getJSONArray("frame_mm")
        val modes = o.optJSONArray("exposure_modes")?.strings()?.map { ExposureMode.valueOf(it.uppercase()) }
            ?: listOf(ExposureMode.AUTO, ExposureMode.SHUTTER_PRIORITY, ExposureMode.MANUAL)
        val speeds = o.getJSONArray("shutter_speeds").let { arr ->
            (0 until arr.length()).map { parseShutter(arr.get(it)) }
        }.sorted()
        require(speeds.isNotEmpty()) { "shutter_speeds is empty" }
        val iso = o.getJSONArray("iso_range")
        val metering = o.optJSONObject("metering")
        val comp = o.optJSONObject("exposure_comp")
        return BodyProfile(
            id = o.getString("id"),
            name = o.getString("name"),
            frameWidthMm = frame.getDouble(0),
            frameHeightMm = frame.getDouble(1),
            exposureModes = modes,
            shutterSpeeds = speeds,
            bulb = o.optBoolean("bulb", false),
            isoMin = iso.getInt(0),
            isoMax = iso.getInt(1),
            metering = MeteringPattern.valueOf(metering?.optString("pattern", "center_weighted")?.uppercase() ?: "CENTER_WEIGHTED"),
            spotSizePct = metering?.optDouble("spot_size_pct", 3.0) ?: 3.0,
            exposureCompSteps = comp?.optJSONArray("steps")?.doubles() ?: emptyList(),
            backlightEv = comp?.optDouble("backlight_ev")?.takeIf { !it.isNaN() },
            focusScreen = FocusScreen.valueOf(o.optString("focus_screen", "plain_matte").uppercase()),
        )
    }

    fun parseLens(json: String): LensProfile {
        val o = JSONObject(json)
        val ap = o.getJSONArray("aperture_range")
        val lc = o.optJSONObject("lateral_color")
        return LensProfile(
            id = o.getString("id"),
            name = o.getString("name"),
            focalMm = o.getDouble("focal_mm"),
            apertureMax = ap.getDouble(0),
            apertureMin = ap.getDouble(1),
            vignetting = o.optJSONArray("vignetting").apertureValues(),
            softness = o.optJSONArray("softness").apertureValues(),
            lateralColorRed = lc?.optDouble("red", 1.0) ?: 1.0,
            lateralColorBlue = lc?.optDouble("blue", 1.0) ?: 1.0,
            distortion = o.optDouble("distortion", 0.0),
            flare = o.optDouble("flare", 0.0),
            glow = o.optJSONArray("glow").apertureValues(),
            tint = o.optJSONArray("tint")?.doubles()?.also { require(it.size == 3) { "tint needs three values" } }
                ?: listOf(1.0, 1.0, 1.0),
        )
    }

    /** Accepts seconds as a number or a fraction string like "1/250". */
    fun parseShutter(v: Any): Double = when (v) {
        is Number -> v.toDouble()
        is String -> if ('/' in v) {
            val (a, b) = v.split('/')
            a.trim().toDouble() / b.trim().toDouble()
        } else v.toDouble()
        else -> throw IllegalArgumentException("bad shutter speed $v")
    }

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    private fun JSONArray.doubles() = (0 until length()).map { getDouble(it) }

    private fun JSONArray?.apertureValues(): List<ApertureValue> {
        if (this == null) return emptyList()
        return (0 until length()).map {
            val pair = getJSONArray(it)
            ApertureValue(pair.getDouble(0), pair.getDouble(1))
        }
    }
}
