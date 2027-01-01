package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import org.json.JSONObject

/**
 * What a film stock needs beyond its Darktable style, from a `*.film.json`
 * next to it: its speed, how much it glows around highlights, and the film
 * simulation table that draws its color, if it has one.
 */
data class FilmProfile(
    /** Full name of the style this belongs to, such as `film|Kodak Portra 400`. */
    val style: String,
    val iso: Int = Constants.DEFAULT_BOX_ISO,
    val halationStrength: Float = Constants.FILM_HALATION_STRENGTH,
    val halationRadius: Float = Constants.FILM_HALATION_RADIUS,
    /** A scene-referred `.cube` (V-Log in, sRGB out), bundled or in the LUT folder. Empty for none. */
    val filmLut: String = "",
    /** spektrafilm's name for the stock that [filmLut] was baked from, as Darktable's module stores it. */
    val spektrafilm: String = "",
    /** Color of the cartridge's label on the camera screen, 0xAARRGGBB. Null picks one from the name. */
    val color: Int? = null,
) {
    fun toJson(): String = JSONObject().apply {
        put("style", style)
        put("iso", iso)
        put("halation", JSONObject().apply {
            put("strength", halationStrength.toDouble())
            put("radius", halationRadius.toDouble())
        })
        if (filmLut.isNotEmpty()) put("film_lut", filmLut)
        if (spektrafilm.isNotEmpty()) put("spektrafilm", spektrafilm)
        color?.let { put("color", "#%06X".format(it and 0xFFFFFF)) }
    }.toString(2)

    companion object {
        /** Speeds film is sold at. A number in a stock's name counts as its ISO only when it is one of these. */
        internal val FILM_SPEEDS = setOf(
            12, 20, 25, 32, 40, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 3200, 6400,
        )

        fun parse(json: String): FilmProfile {
            val o = JSONObject(json)
            val halation = o.optJSONObject("halation")
            val iso = o.getInt("iso")
            require(iso in 1..25600) { "iso $iso is out of range" }
            return FilmProfile(
                style = o.getString("style"),
                iso = iso,
                halationStrength = (halation?.optDouble("strength") ?: Double.NaN).orDefault(Constants.FILM_HALATION_STRENGTH),
                halationRadius = (halation?.optDouble("radius") ?: Double.NaN).orDefault(Constants.FILM_HALATION_RADIUS),
                filmLut = o.optString("film_lut", ""),
                spektrafilm = o.optString("spektrafilm", ""),
                color = o.optString("color", "").takeIf { it.isNotEmpty() }?.let(::parseColor),
            )
        }

        /** For a stock without a profile: the speed is the number in its name, as in `Ektar 100` or `Vision3 500T`. */
        fun fromName(style: String): FilmProfile {
            val name = style.substringAfterLast('|')
            val iso = Regex("\\d+").findAll(name).mapNotNull { it.value.toIntOrNull() }.lastOrNull { it in FILM_SPEEDS }
            return FilmProfile(style, iso ?: Constants.DEFAULT_BOX_ISO)
        }

        private fun parseColor(hex: String): Int {
            require(Regex("#[0-9A-Fa-f]{6}").matches(hex)) { "color $hex should look like #D69A2D" }
            return hex.drop(1).toInt(16) or (0xFF shl 24)
        }

        private fun Double.orDefault(d: Float) = if (isNaN()) d else toFloat()
    }
}
