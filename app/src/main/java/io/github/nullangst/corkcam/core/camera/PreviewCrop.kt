package io.github.nullangst.corkcam.core.camera

/**
 * The phone's preview is 3:4 and the viewfinder shows the film's shape, so the
 * middle of the preview fills it and the rest is cut off. Used for drawing and
 * for finding out what a tap points at.
 */
class PreviewCrop(viewWidth: Float, viewHeight: Float) {
    /** Share of the upright preview's width and height that is shown. */
    val keepX: Float
    val keepY: Float

    init {
        val shape = viewWidth / viewHeight
        keepX = minOf(1f, shape / PREVIEW_SHAPE)
        keepY = minOf(1f, PREVIEW_SHAPE / shape)
    }

    /** A tap at [x], [y] (0 to 1 in the view) as a point on the sensor, which is mounted a quarter turn round. */
    fun meterPoint(x: Float, y: Float) = MeterPoint(0.5f + (y - 0.5f) * keepY, 0.5f - (x - 0.5f) * keepX)

    companion object {
        /** Width over height of the preview on an upright phone. */
        private const val PREVIEW_SHAPE = PreviewRenderer.PREVIEW_H.toFloat() / PreviewRenderer.PREVIEW_W
    }
}
