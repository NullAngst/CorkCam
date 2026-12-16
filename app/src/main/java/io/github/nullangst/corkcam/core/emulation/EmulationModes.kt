package io.github.nullangst.corkcam.core.emulation

/** The four presets, each a set of layers. */
enum class EmulationMode(
    val label: String,
    val body: Boolean,
    val lens: Boolean,
    val filmColor: Boolean,
    val grain: Boolean,
) {
    FULL("Full", body = true, lens = true, filmColor = true, grain = true),
    NO_LENS("No lens", body = true, lens = false, filmColor = true, grain = true),
    FILM_ONLY("Film only", body = false, lens = false, filmColor = true, grain = true),
    GRAIN_ONLY("Grain only", body = false, lens = false, filmColor = false, grain = true);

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
