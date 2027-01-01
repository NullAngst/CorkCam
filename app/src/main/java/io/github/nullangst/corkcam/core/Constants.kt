package io.github.nullangst.corkcam.core

/** Every constant the app uses lives here and nowhere else. */
object Constants {
    // Storage folder layout, created inside the folder the user picks.
    const val SUBFOLDER_RAW = "RAW"
    const val SUBFOLDER_PNG = "PNG-Export"
    const val SUBFOLDER_JPG = "JPG-Export"
    const val EXPORT_FILE_PREFIX = "CorkCam_"
    const val RAW_FILE_PREFIX = "IMG_"
    const val RECIPE_EXTENSION = ".json"
    const val DEBUG_LOG_PREFIX = "CorkCam_debug_"
    const val DEBUG_LOG_MAX_BYTES = 100L * 1024 * 1024

    // Bundled assets.
    const val ASSET_STYLES_DIR = "styles"
    /** Type for creating .dtstyle files. With an XML type, Android adds .xml to the name. */
    const val STYLE_FILE_TYPE = "application/octet-stream"
    const val ASSET_PROFILES_DIR = "profiles"
    const val ASSET_FILM_LUTS_DIR = "luts"
    const val BUNDLED_BODY_ID = "canon-ae1"
    const val BUNDLED_LENS_ID = "canon-fd-50-1.8-sc"
    const val DEFAULT_FILM_STYLE = "film|Kodak Gold 200"
    const val DEFAULT_GRAIN_STYLE = "film|Kodak Gold 200 grain"
    const val GRAIN_STYLE_SUFFIX = " grain"
    const val GRAIN_OVER_SUFFIX = " grain (overexposed)"
    const val GRAIN_UNDER_SUFFIX = " grain (underexposed)"

    // Exposure.
    const val METER_BIAS_EV = -0.3
    const val HANDHELD_FACTOR = 2.0
    /** Stops of shake that optical stabilization buys Auto's slowest handheld shutter. */
    const val OIS_HANDHELD_STOPS = 2.0
    /** Slowest shutter Auto uses with stabilization, for subject movement OIS can't fix. */
    const val OIS_SLOWEST_SECONDS = 1.0 / 15.0
    /** Stops above [AUTO_STACK_BASE_ISO] at which Auto starts stacking frames. */
    const val AUTO_STACK_PUSH_EV = 1.5
    /** Stacking is about the phone's own noise, so it starts at the same phone ISO with every film. */
    const val AUTO_STACK_BASE_ISO = 200
    /** How far past the lens's range, in stops, an exposure has to be before OVER or UNDER shows. */
    const val EXPOSURE_WARNING_STOPS = 0.15
    /** Narrowest f-stop the film exposure uses when no lens is emulated. */
    const val NARROWEST_F_STOP = 22.0
    const val GRAIN_BLEND_RANGE_EV = 1.0
    /** Film speed for a stock that has no film profile and no ISO in its name. */
    const val DEFAULT_BOX_ISO = 200
    const val EQUIVALENT_DIAGONAL_MM = 43.27

    // Camera screen.
    /** Degrees the phone can lean before the layout and the photo's orientation follow. */
    const val TURN_HOLD_DEGREES = 55
    /** Width of the viewfinder stills that the film list and the gallery button use. */
    const val PREVIEW_PICTURE_WIDTH = 160
    /** How often the film list's previews refresh. */
    const val FILM_PREVIEW_MS = 300L
    /** How long a shot's negative stays on the gallery button when nothing turns up to replace it. */
    const val NEGATIVE_KEEP_MS = 3000L

    // Stack mode.
    const val STACK_MIN_FRAMES = 2
    const val STACK_MAX_FRAMES = 8
    const val STACK_DEFAULT_FRAMES = 4

    // Darktable grain shows coarseness as scale * this factor.
    const val DARKTABLE_GRAIN_SCALE_FACTOR = 213.2f
    const val MIDDLE_GREY = 0.1845f

    // App-side film look that the styles leave to the app.
    const val FILM_SIGMOID_CONTRAST = 1.45f
    const val FILM_SIGMOID_SKEW = 0.0f
    const val FILM_SIGMOID_BLACK_PCT = 2.0f
    const val FILM_SIGMOID_WHITE_PCT = 100.0f
    const val NEUTRAL_SIGMOID_CONTRAST = 1.5f
    const val NEUTRAL_SIGMOID_BLACK_PCT = 0.0152f
    const val FILM_HALATION_STRENGTH = 0.12f
    const val FILM_HALATION_RADIUS = 0.6f
    /** White that a film simulation's paper white is lifted to, as a scanner's white point does. */
    const val FILM_LUT_WHITE = 0.95f

    // Processing.
    const val PREVIEW_LONG_EDGE = 2048
    const val THUMB_LONG_EDGE = 512
    const val FLOAT32_MAX_PIXELS = 16_000_000L
    const val JPG_DEFAULT_QUALITY = 95
    const val HIGHLIGHT_CLIP = 0.99f
    /** Grid of the color table the viewfinder's film look uses. */
    const val VIEWFINDER_LUT_SIZE = 33

    // Debug log sampling of preview frames.
    const val DEBUG_PREVIEW_SAMPLE_MS = 1000L

    const val PREFS_NAME = "corkcam"
    const val NOTIFICATION_CHANNEL = "develop"
}
