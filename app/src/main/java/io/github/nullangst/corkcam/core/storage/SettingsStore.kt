package io.github.nullangst.corkcam.core.storage

import android.content.Context
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.pipeline.steps.OutputSpace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeChoice(val label: String) { LIGHT("Light"), DARK("Dark"), OLED("OLED black") }
enum class ExportSize(val label: String, val longEdge: Int?) {
    FULL("Full", null), LONG_4096("4096 px long edge", 4096), LONG_2048("2048 px long edge", 2048)
}

/** Everything in Settings, as one immutable value. */
data class AppSettings(
    val theme: ThemeChoice = ThemeChoice.DARK,
    val followSystem: Boolean = true,
    val darkVariant: ThemeChoice = ThemeChoice.DARK,
    val cameraAlwaysDark: Boolean = true,
    val storageUri: String = "",
    val lutUri: String = "",
    val profileUri: String = "",
    val cameraProfileUri: String = "",
    val mode: EmulationMode = EmulationMode.FULL,
    val exposureMode: ExposureMode = ExposureMode.AUTO,
    val bodyId: String = Constants.BUNDLED_BODY_ID,
    val lensId: String = Constants.BUNDLED_LENS_ID,
    val filmStyle: String = Constants.DEFAULT_FILM_STYLE,
    val grainStyle: String = Constants.DEFAULT_GRAIN_STYLE,
    val stackEnabled: Boolean = false,
    val stackFrames: Int = Constants.STACK_DEFAULT_FRAMES,
    /** Auto stacks frames on its own once it has to push ISO in low light. */
    val autoStack: Boolean = true,
    /** Try 50 MP RAW for tight lenses on phones that don't officially offer it to other apps. */
    val experimentalFullRes: Boolean = true,
    val livePreviewLook: Boolean = true,
    val showHistogram: Boolean = true,
    val showZebras: Boolean = false,
    val showLevel: Boolean = false,
    val showGrid: Boolean = false,
    val showFrameLines: Boolean = true,
    val focusPeaking: Boolean = true,
    val focusScreenOverlay: Boolean = true,
    val exportPng: Boolean = true,
    val exportJpg: Boolean = false,
    val pngSixteenBit: Boolean = true,
    val jpgQuality: Int = Constants.JPG_DEFAULT_QUALITY,
    val outputSpace: OutputSpace = OutputSpace.SRGB,
    val exportSize: ExportSize = ExportSize.FULL,
    val debug: Boolean = false,
)

/** Persists [AppSettings] in SharedPreferences and publishes changes. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state
    val current: AppSettings get() = _state.value

    fun update(change: (AppSettings) -> AppSettings) {
        val next = change(_state.value)
        save(next)
        _state.value = next
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        fun <T : Enum<T>> enum(key: String, values: Array<T>, default: T) =
            values.firstOrNull { it.name == prefs.getString(key, null) } ?: default
        return AppSettings(
            theme = enum("theme", ThemeChoice.entries.toTypedArray(), d.theme),
            followSystem = prefs.getBoolean("follow_system", d.followSystem),
            darkVariant = enum("dark_variant", ThemeChoice.entries.toTypedArray(), d.darkVariant),
            cameraAlwaysDark = prefs.getBoolean("camera_always_dark", d.cameraAlwaysDark),
            storageUri = prefs.getString("storage_uri", "") ?: "",
            lutUri = prefs.getString("lut_uri", "") ?: "",
            profileUri = prefs.getString("profile_uri", "") ?: "",
            cameraProfileUri = prefs.getString("camera_profile_uri", "") ?: "",
            mode = enum("mode", EmulationMode.entries.toTypedArray(), d.mode),
            exposureMode = enum("exposure_mode", ExposureMode.entries.toTypedArray(), d.exposureMode),
            bodyId = prefs.getString("body_id", d.bodyId) ?: d.bodyId,
            lensId = prefs.getString("lens_id", d.lensId) ?: d.lensId,
            filmStyle = prefs.getString("film_style", d.filmStyle) ?: d.filmStyle,
            grainStyle = prefs.getString("grain_style", d.grainStyle) ?: d.grainStyle,
            stackEnabled = prefs.getBoolean("stack_enabled", d.stackEnabled),
            stackFrames = prefs.getInt("stack_frames", d.stackFrames),
            autoStack = prefs.getBoolean("auto_stack", d.autoStack),
            experimentalFullRes = prefs.getBoolean("experimental_full_res", d.experimentalFullRes),
            livePreviewLook = prefs.getBoolean("live_preview_look", d.livePreviewLook),
            showHistogram = prefs.getBoolean("show_histogram", d.showHistogram),
            showZebras = prefs.getBoolean("show_zebras", d.showZebras),
            showLevel = prefs.getBoolean("show_level", d.showLevel),
            showGrid = prefs.getBoolean("show_grid", d.showGrid),
            showFrameLines = prefs.getBoolean("show_frame_lines", d.showFrameLines),
            focusPeaking = prefs.getBoolean("focus_peaking", d.focusPeaking),
            focusScreenOverlay = prefs.getBoolean("focus_screen_overlay", d.focusScreenOverlay),
            exportPng = prefs.getBoolean("export_png", d.exportPng),
            exportJpg = prefs.getBoolean("export_jpg", d.exportJpg),
            pngSixteenBit = prefs.getBoolean("png_16", d.pngSixteenBit),
            jpgQuality = prefs.getInt("jpg_quality", d.jpgQuality),
            outputSpace = enum("output_space", OutputSpace.entries.toTypedArray(), d.outputSpace),
            exportSize = enum("export_size", ExportSize.entries.toTypedArray(), d.exportSize),
            debug = prefs.getBoolean("debug", d.debug),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putBoolean("follow_system", s.followSystem)
            .putString("dark_variant", s.darkVariant.name)
            .putBoolean("camera_always_dark", s.cameraAlwaysDark)
            .putString("storage_uri", s.storageUri)
            .putString("lut_uri", s.lutUri)
            .putString("profile_uri", s.profileUri)
            .putString("camera_profile_uri", s.cameraProfileUri)
            .putString("mode", s.mode.name)
            .putString("exposure_mode", s.exposureMode.name)
            .putString("body_id", s.bodyId)
            .putString("lens_id", s.lensId)
            .putString("film_style", s.filmStyle)
            .putString("grain_style", s.grainStyle)
            .putBoolean("stack_enabled", s.stackEnabled)
            .putInt("stack_frames", s.stackFrames)
            .putBoolean("auto_stack", s.autoStack)
            .putBoolean("experimental_full_res", s.experimentalFullRes)
            .putBoolean("live_preview_look", s.livePreviewLook)
            .putBoolean("show_histogram", s.showHistogram)
            .putBoolean("show_zebras", s.showZebras)
            .putBoolean("show_level", s.showLevel)
            .putBoolean("show_grid", s.showGrid)
            .putBoolean("show_frame_lines", s.showFrameLines)
            .putBoolean("focus_peaking", s.focusPeaking)
            .putBoolean("focus_screen_overlay", s.focusScreenOverlay)
            .putBoolean("export_png", s.exportPng)
            .putBoolean("export_jpg", s.exportJpg)
            .putBoolean("png_16", s.pngSixteenBit)
            .putInt("jpg_quality", s.jpgQuality)
            .putString("output_space", s.outputSpace.name)
            .putString("export_size", s.exportSize.name)
            .putBoolean("debug", s.debug)
            .apply()
    }
}
