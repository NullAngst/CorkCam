package io.github.nullangst.corkcam.core.camera

/** A small still of the viewfinder in the camera's own colors: 0xAARRGGBB, top row first. */
class PreviewPicture(val width: Int, val height: Int, val argb: IntArray) {

    /** Turned back by a [screenRotation] of 90 or 270, so it's upright on a screen layout that is turned by it. */
    fun upright(screenRotation: Int): PreviewPicture {
        if (screenRotation != 90 && screenRotation != 270) return this
        val out = IntArray(argb.size)
        for (y in 0 until height) for (x in 0 until width) {
            // See FinderLayout.onPhone for where a point of the turned layout lands on the phone.
            val (ux, uy) = if (screenRotation == 90) y to width - 1 - x else height - 1 - y to x
            out[uy * height + ux] = argb[y * width + x]
        }
        return PreviewPicture(height, width, out)
    }

    companion object {
        /** From what OpenGL reads back: RGBA bytes, bottom row first. */
        fun fromGl(width: Int, height: Int, rgba: (Int) -> Byte): PreviewPicture {
            val out = IntArray(width * height)
            for (y in 0 until height) for (x in 0 until width) {
                val i = ((height - 1 - y) * width + x) * 4
                fun c(k: Int) = rgba(i + k).toInt() and 0xff
                out[y * width + x] = (0xff shl 24) or (c(0) shl 16) or (c(1) shl 8) or c(2)
            }
            return PreviewPicture(width, height, out)
        }
    }
}
