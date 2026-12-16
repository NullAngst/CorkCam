package io.github.nullangst.corkcam.core.luts

/**
 * Builds a LUT from a HaldCLUT image's pixels. A level-L HaldCLUT is a square
 * image L^3 pixels wide holding an (L^2)^3 cube, red changing fastest.
 */
object HaldClutParser {

    fun parse(argb: IntArray, width: Int, height: Int): Lut3d {
        require(width == height) { "HaldCLUT images are square, got ${width}x$height" }
        var level = 2
        while (level * level * level < width) level++
        require(level * level * level == width) { "image width $width is not a HaldCLUT size (level^3)" }
        val size = level * level
        val data = FloatArray(size * size * size * 3)
        for (i in 0 until size * size * size) {
            val px = argb[i]
            data[i * 3] = ((px shr 16) and 0xff) / 255f
            data[i * 3 + 1] = ((px shr 8) and 0xff) / 255f
            data[i * 3 + 2] = (px and 0xff) / 255f
        }
        return Lut3d(size, data)
    }
}
