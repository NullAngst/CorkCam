package io.github.nullangst.corkcam.ui.finder

/** A rectangle in dp, as the user sees the screen: left to right and top to bottom, whichever way the phone is turned. */
data class Area(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
}

/** Space the system needs at each edge, in dp: the camera cutout and the gesture bar. */
data class Edges(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    /** The same edges named the way they are after the layout is turned by [screenRotation]. */
    fun turned(screenRotation: Int) = when (screenRotation) {
        90 -> Edges(left = top, top = right, right = bottom, bottom = left)
        270 -> Edges(left = bottom, top = left, right = top, bottom = right)
        else -> this
    }
}

/**
 * Where everything on the camera screen goes. The frame gets all the room the
 * controls leave. Upright, they're below it. Sideways, film and lens are at
 * the left hand, and exposure and the shutter at the right, as on a camera.
 */
class FinderLayout private constructor(
    val sideways: Boolean,
    /** The picture, in the film's shape. */
    val frame: Area,
    /** The f-stop scale, along the frame's edge. */
    val scale: Area,
    val wheel: Area,
    /** Where the film and lens lists open. Upright that's over the scale and the wheel. */
    val tray: Area,
    val film: Area,
    val lens: Area,
    /** The shutter button with its ring. */
    val shutter: Area,
    val gallery: Area,
    /** Flash, self-timer and settings. Upright, [extras] sits in the middle of it. */
    val icons: Area,
    /** Compensation (or ISO) and focus. */
    val extras: Area,
) {
    companion object {
        private const val SHUTTER = 90f
        private const val GALLERY_WIDTH = 66f
        private const val GALLERY_HEIGHT = 58f

        /** [aspect] is the film's long side over its short side: 1.5 for 35mm. */
        fun upright(width: Float, height: Float, edges: Edges, aspect: Float): FinderLayout {
            val pad = 16f
            val left = edges.left + pad
            val right = width - edges.right - pad
            val top = edges.top + 8f
            val bottom = height - edges.bottom - 10f
            val middle = (left + right) / 2

            val controls = 6f + 46f + 8f + 48f + 18f + SHUTTER + 12f + GALLERY_HEIGHT
            val frameHeight = minOf((right - left) * aspect, bottom - top - controls).coerceAtLeast(MIN_FRAME)
            val frameWidth = frameHeight / aspect
            // Taller screens than the film's shape needs: the room goes between the groups.
            val spare = (bottom - top - controls - frameHeight).coerceAtLeast(0f)

            val frame = Area(middle - frameWidth / 2, top + spare * 0.25f, frameWidth, frameHeight)
            val scaleWidth = maxOf(frameWidth, minOf(right - left, 340f))
            val scale = Area(middle - scaleWidth / 2, frame.bottom + 6f, scaleWidth, 46f)
            val wheel = Area(0f, scale.bottom + 8f, width, 48f)
            val shutter = Area(middle - SHUTTER / 2, wheel.bottom + 18f + spare * 0.4f, SHUTTER, SHUTTER)
            val row = shutter.bottom + 12f + spare * 0.35f
            val gallery = Area(left, row, GALLERY_WIDTH, GALLERY_HEIGHT)
            val icons = Area(gallery.right + 8f, row, right - gallery.right - 8f, GALLERY_HEIGHT)
            val trayTop = frame.bottom + 8f
            return FinderLayout(
                sideways = false,
                frame = frame,
                scale = scale,
                wheel = wheel,
                tray = Area(0f, trayTop, width, wheel.bottom - trayTop),
                film = Area(left, shutter.top + 9f, shutter.left - 8f - left, 72f),
                lens = Area(shutter.right + 8f, shutter.top + 9f, right - shutter.right - 8f, 72f),
                shutter = shutter,
                gallery = gallery,
                icons = icons,
                extras = icons,
            )
        }

        /** With a list open the frame makes room for it, so nothing ever covers the picture. */
        fun sideways(width: Float, height: Float, edges: Edges, aspect: Float, trayOpen: Boolean): FinderLayout {
            val left = edges.left + 8f
            val right = width - edges.right - 10f
            val top = edges.top + 14f
            val bottom = height - edges.bottom - 14f
            val inner = bottom - top
            val middle = (top + bottom) / 2

            val rail = 76f
            val button = 108f
            val film = Area(left, top, rail, button)
            val gap = ((inner - 2 * button - GALLERY_HEIGHT) / 2).coerceIn(0f, 16f)
            val lens = Area(left, film.bottom + gap, rail, button)
            val gallery = Area(left + (rail - GALLERY_WIDTH) / 2, bottom - GALLERY_HEIGHT, GALLERY_WIDTH, GALLERY_HEIGHT)

            val shutter = Area(right - SHUTTER, middle - SHUTTER / 2, SHUTTER, SHUTTER)
            val wheelHeight = minOf(236f, inner - 2 * 62f)
            val wheel = Area(shutter.left - 8f - 72f, middle - wheelHeight / 2, 72f, wheelHeight)
            val scale = Area(wheel.left - 8f - 56f, top, 56f, inner)

            val tray = Area(film.right + 10f, top, 138f, inner)
            val frameRight = scale.left - 10f
            val frameLeft = if (trayOpen) tray.right + 10f else film.right + 10f
            val frameWidth = minOf(frameRight - frameLeft, inner * aspect).coerceAtLeast(MIN_FRAME)
            val frameHeight = frameWidth / aspect
            return FinderLayout(
                sideways = true,
                frame = Area(frameRight - frameWidth, middle - frameHeight / 2, frameWidth, frameHeight),
                scale = scale,
                wheel = wheel,
                tray = tray,
                film = film,
                lens = lens,
                shutter = shutter,
                gallery = gallery,
                icons = Area(wheel.left, top, right - wheel.left, 48f),
                extras = Area(wheel.left, bottom - 48f, right - wheel.left, 48f),
            )
        }

        private const val MIN_FRAME = 120f

        /**
         * Where [area] of a layout turned by [screenRotation] is on the phone's own screen,
         * [phoneWidth] by [phoneHeight]. The camera's picture is placed with this, because it
         * already is the right way up and must not turn with the controls.
         */
        fun onPhone(area: Area, screenRotation: Int, phoneWidth: Float, phoneHeight: Float): Area = when (screenRotation) {
            90 -> Area(phoneWidth - area.bottom, area.left, area.height, area.width)
            270 -> Area(area.top, phoneHeight - area.right, area.height, area.width)
            else -> area
        }
    }
}
