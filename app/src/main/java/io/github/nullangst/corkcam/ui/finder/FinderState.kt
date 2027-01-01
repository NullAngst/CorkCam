package io.github.nullangst.corkcam.ui.finder

import androidx.compose.ui.graphics.ImageBitmap
import io.github.nullangst.corkcam.core.camera.FlashSetting
import io.github.nullangst.corkcam.core.emulation.FilmLabel
import io.github.nullangst.corkcam.core.emulation.MeterScale

/** Which list is open on the camera screen. */
enum class Tray { FILM, LENS }

/** One cartridge in the film list. [id] is the style's full name. */
data class FilmChoice(val id: String, val label: FilmLabel, val hasWarnings: Boolean = false)

/** One lens in the lens list, or one of the phone's own cameras when no lens is emulated. */
data class LensChoice(
    val id: String,
    /** 50mm */
    val title: String,
    /** f/1.8, or "phone" */
    val detail: String,
    val focalMm: Double,
    /** Size of the front glass in the drawing, as a share of the lens's diameter. */
    val glass: Float,
)

/** The needle and its scale. */
data class MeterReading(
    val scale: MeterScale,
    val fStop: Double,
    /** -1 when there is too little light for the lens, 1 when there is too much. */
    val outside: Int = 0,
    /** Aperture priority: the needle stays where it's put and the shutter follows. */
    val held: Boolean = false,
    val canHold: Boolean = false,
)

/** A button with two lines of text, such as Backlight over +1.5 EV. */
data class TextButtonState(val title: String, val detail: String, val on: Boolean)

/** Everything the camera screen shows. The screen that owns the camera fills it in; [Finder] only draws it. */
data class FinderState(
    /** Clockwise turn that makes the controls read upright: 0, 90 or 270. */
    val screenRotation: Int = 0,
    /** Long side over short side of the picture. */
    val aspect: Float = 1.5f,
    val films: List<FilmChoice> = emptyList(),
    val filmId: String = "",
    /** The viewfinder through each film, by [FilmChoice.id]. Empty until the first ones are ready. */
    val previews: Map<String, ImageBitmap> = emptyMap(),
    val lenses: List<LensChoice> = emptyList(),
    val lensId: String = "",
    /** Short name of the look mode, for the tile at the end of both lists. */
    val lookName: String = "",
    val tray: Tray? = null,
    /** Null when no camera is emulated. Then [phoneReadout] is shown in its place. */
    val reading: MeterReading? = null,
    val phoneReadout: List<String> = emptyList(),
    val wheel: WheelModel,
    val compensation: TextButtonState,
    /** Manual focus distance in diopters, null in autofocus. */
    val focus: Float? = null,
    val flash: FlashSetting = FlashSetting.OFF,
    val timerSeconds: Int = 0,
    val countdown: Int = 0,
    val ready: Boolean = true,
    val shooting: Boolean = false,
    val lastFrame: ImageBitmap? = null,
    /** The shot being developed, from the viewfinder, until its picture is ready. */
    val negative: ImageBitmap? = null,
    val waiting: Int = 0,
    val messages: List<String> = emptyList(),
    /** Short facts about the exposure: a stack of frames, how far off the meter Manual is. */
    val notes: List<String> = emptyList(),
    val debug: String? = null,
    val grid: Boolean = false,
    val splitImage: Boolean = false,
    /** Degrees clockwise that the level line is turned to stay level, or null without the level. */
    val lean: Float? = null,
    val histogram: IntArray? = null,
) {
    val film: FilmChoice? get() = films.firstOrNull { it.id == filmId }
    val lens: LensChoice? get() = lenses.firstOrNull { it.id == lensId }
}

/** What the camera screen can ask for. */
class FinderActions(
    val onShutter: () -> Unit = {},
    val onGallery: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onFlash: () -> Unit = {},
    val onTimer: () -> Unit = {},
    val onTray: (Tray?) -> Unit = {},
    val onFilm: (String) -> Unit = {},
    val onLens: (String) -> Unit = {},
    val onLook: () -> Unit = {},
    val onWheel: (Int) -> Unit = {},
    val onManual: () -> Unit = {},
    val onHoldStop: (Double) -> Unit = {},
    val onCompensation: () -> Unit = {},
    val onFocusMode: () -> Unit = {},
    val onFocus: (Float) -> Unit = {},
)
