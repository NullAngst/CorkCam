package io.github.nullangst.corkcam.core.emulation

/**
 * The four presets, each a set of layers. Labels name what is on, since
 * "No lens" and "Film only" didn't say. Enum names stay as they were because
 * recipes and settings store them.
 */
enum class EmulationMode(
    val label: String,
    val body: Boolean,
    val lens: Boolean,
    val filmColor: Boolean,
    val grain: Boolean,
) {
    FULL("Camera + lens + film", body = true, lens = true, filmColor = true, grain = true),
    NO_LENS("Camera + film", body = true, lens = false, filmColor = true, grain = true),
    FILM_ONLY("Film", body = false, lens = false, filmColor = true, grain = true),
    GRAIN_ONLY("Grain", body = false, lens = false, filmColor = false, grain = true);

    /** One line on what this mode does, for the look picker. */
    val description: String get() = when (this) {
        FULL -> "Camera body (shutter, ISO, metering, 3:2 frame), the lens's framing and character, film color and grain."
        NO_LENS -> "Camera body (shutter, ISO, metering, 3:2 frame), film color and grain. The phone camera's own framing, full resolution."
        FILM_ONLY -> "Film color and grain on the phone's own framing and controls."
        GRAIN_ONLY -> "35mm grain only. Colors stay as the phone captured them."
    }

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: FULL
    }
}

/** Exposure modes on the camera screen. Aperture priority uses the simulated f-stop. */
enum class ExposureMode(val label: String, val short: String) {
    AUTO("Auto", "A"),
    SHUTTER_PRIORITY("Shutter priority", "S"),
    APERTURE_PRIORITY("Aperture priority", "Av"),
    MANUAL("Manual", "M");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: AUTO
    }
}

/** Grain choice for a frame: follow exposure, or pin one of the grain styles. */
enum class GrainPin(val label: String) {
    AUTO("Auto (follows exposure)"),
    BOX("Box speed"),
    OVER("Overexposed"),
    UNDER("Underexposed");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: AUTO
    }
}
