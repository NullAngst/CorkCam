package io.github.nullangst.corkcam.core.pipeline

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A DNG GainMap opcode: a per-CFA-site gain grid, used for lens shading. */
class GainMap(
    val top: Int, val left: Int, val bottom: Int, val right: Int,
    val rowPitch: Int, val colPitch: Int,
    val pointsV: Int, val pointsH: Int,
    val spacingV: Double, val spacingH: Double,
    val originV: Double, val originH: Double,
    val gains: FloatArray,
)

/** A DNG WarpRectilinear opcode: radial and tangential coefficients per plane. */
class WarpRectilinear(
    /** Six coefficients per plane: kr0..kr3, kt0, kt1. */
    val planes: List<DoubleArray>,
    val centerX: Double,
    val centerY: Double,
)

/** The raw data and metadata of a Bayer DNG. */
class DngImage(
    /** Active-area samples, row-major, unsigned 16-bit stored in a ShortArray. */
    val samples: ShortArray,
    val width: Int,
    val height: Int,
    /** CFA color per 2x2 site, index = (y & 1) * 2 + (x & 1): 0 red, 1 green, 2 blue. */
    val cfa: IntArray,
    val blackLevels: FloatArray,
    val whiteLevel: Float,
    val colorMatrix1: DoubleArray?,
    val colorMatrix2: DoubleArray?,
    val forwardMatrix1: DoubleArray?,
    val forwardMatrix2: DoubleArray?,
    val cameraCalibration1: DoubleArray?,
    val cameraCalibration2: DoubleArray?,
    val illuminant1: Int,
    val illuminant2: Int,
    val asShotNeutral: DoubleArray?,
    val gainMaps: List<GainMap>,
    val warp: WarpRectilinear?,
    /** Default crop within the active area: x, y, width, height. */
    val defaultCrop: IntArray,
    val orientation: Int,
    val make: String,
    val model: String,
    val exposureSeconds: Double,
    val fNumber: Double,
    val iso: Int,
    val focalLengthMm: Double,
)

/**
 * Reads uncompressed Bayer DNGs, which is what Android's DngCreator writes.
 * Compressed DNGs (lossless JPEG, deflate) are rejected with a clear message.
 */
object DngReader {

    private const val TAG_NEW_SUBFILE = 254
    private const val TAG_WIDTH = 256
    private const val TAG_HEIGHT = 257
    private const val TAG_BITS = 258
    private const val TAG_COMPRESSION = 259
    private const val TAG_PHOTOMETRIC = 262
    private const val TAG_MAKE = 271
    private const val TAG_MODEL = 272
    private const val TAG_STRIP_OFFSETS = 273
    private const val TAG_ORIENTATION = 274
    private const val TAG_SAMPLES_PER_PIXEL = 277
    private const val TAG_ROWS_PER_STRIP = 278
    private const val TAG_STRIP_BYTES = 279
    private const val TAG_TILE_WIDTH = 322
    private const val TAG_TILE_LENGTH = 323
    private const val TAG_TILE_OFFSETS = 324
    private const val TAG_SUB_IFDS = 330
    private const val TAG_EXPOSURE_TIME = 33434
    private const val TAG_FNUMBER = 33437
    private const val TAG_CFA_REPEAT = 33421
    private const val TAG_CFA_PATTERN = 33422
    private const val TAG_EXIF_IFD = 34665
    private const val TAG_ISO = 34855
    private const val TAG_FOCAL_LENGTH = 37386
    private const val TAG_BLACK_REPEAT = 50713
    private const val TAG_BLACK = 50714
    private const val TAG_WHITE = 50717
    private const val TAG_CROP_ORIGIN = 50719
    private const val TAG_CROP_SIZE = 50720
    private const val TAG_CM1 = 50721
    private const val TAG_CM2 = 50722
    private const val TAG_CC1 = 50723
    private const val TAG_CC2 = 50724
    private const val TAG_AS_SHOT_NEUTRAL = 50728
    private const val TAG_ILLUM1 = 50778
    private const val TAG_ILLUM2 = 50779
    private const val TAG_ACTIVE_AREA = 50829
    private const val TAG_FM1 = 50964
    private const val TAG_FM2 = 50965
    private const val TAG_OPCODE2 = 51009
    private const val TAG_OPCODE3 = 51022

    private const val PHOTOMETRIC_CFA = 32803

    private class Entry(val tag: Int, val type: Int, val count: Int, val valueOffset: Int)

    private class Ifd(val entries: Map<Int, Entry>)

    fun read(data: ByteBuffer): DngImage {
        val buf = data.duplicate()
        require(buf.capacity() >= 8) { "empty or truncated DNG (${buf.capacity()} bytes)" }
        buf.order(
            when (buf.getShort(0).toInt()) {
                0x4949 -> ByteOrder.LITTLE_ENDIAN
                0x4d4d -> ByteOrder.BIG_ENDIAN
                else -> throw IllegalArgumentException("not a TIFF/DNG file")
            }
        )
        require(buf.getShort(2).toInt() == 42) { "not a TIFF/DNG file" }

        val ifd0 = readIfd(buf, buf.getInt(4))
        val candidates = mutableListOf(ifd0)
        ifd0.entries[TAG_SUB_IFDS]?.let { e -> ints(buf, e).forEach { candidates += readIfd(buf, it) } }
        val raw = candidates.firstOrNull {
            (it.int(buf, TAG_NEW_SUBFILE) ?: 0) == 0 && it.int(buf, TAG_PHOTOMETRIC) == PHOTOMETRIC_CFA
        } ?: throw IllegalArgumentException(
            if (candidates.any { it.int(buf, TAG_PHOTOMETRIC) == 34892 }) "linear (demosaiced) DNGs are not supported"
            else "no Bayer CFA image in this DNG"
        )
        val exif = ifd0.entries[TAG_EXIF_IFD]?.let { readIfd(buf, it.valueOffset) }

        val compression = raw.int(buf, TAG_COMPRESSION) ?: 1
        require(compression == 1) {
            "compressed DNGs are not supported yet (compression $compression); CorkCam reads uncompressed DNGs"
        }
        require((raw.int(buf, TAG_SAMPLES_PER_PIXEL) ?: 1) == 1) { "expected one sample per pixel" }
        val bits = raw.int(buf, TAG_BITS) ?: 16
        require(bits == 16 || bits == 8) { "$bits-bit packed raw data is not supported" }
        val fullW = raw.int(buf, TAG_WIDTH) ?: error("no width")
        val fullH = raw.int(buf, TAG_HEIGHT) ?: error("no height")

        val full = readPixels(buf, raw, fullW, fullH, bits)

        val active = raw.entries[TAG_ACTIVE_AREA]?.let { ints(buf, it) } ?: intArrayOf(0, 0, fullH, fullW)
        val (aTop, aLeft, aBottom, aRight) = active.toList()
        val w = aRight - aLeft
        val h = aBottom - aTop
        // Phone DNGs usually have no border, so skip the copy: on a 50 MP frame it's another 100 MB.
        val samples = if (aTop == 0 && aLeft == 0 && w == fullW && h == fullH) full else ShortArray(w * h).also { s ->
            for (y in 0 until h) System.arraycopy(full, (y + aTop) * fullW + aLeft, s, y * w, w)
        }

        val repeat = raw.entries[TAG_CFA_REPEAT]?.let { ints(buf, it) } ?: intArrayOf(2, 2)
        require(repeat[0] == 2 && repeat[1] == 2) { "only 2x2 CFA patterns are supported" }
        val pattern = raw.entries[TAG_CFA_PATTERN]?.let { bytes(buf, it) } ?: error("no CFAPattern")
        val cfa = IntArray(4) { i ->
            val y = ((i shr 1) + aTop) and 1
            val x = ((i and 1) + aLeft) and 1
            pattern[y * 2 + x].toInt().let { if (it == 3) 1 else it }
        }

        val blackRepeat = raw.entries[TAG_BLACK_REPEAT]?.let { ints(buf, it) } ?: intArrayOf(1, 1)
        val blackRaw = raw.entries[TAG_BLACK]?.let { doubles(buf, it) } ?: doubleArrayOf(0.0)
        val blacks = FloatArray(4) { i ->
            val y = ((i shr 1) + aTop) % blackRepeat[0]
            val x = ((i and 1) + aLeft) % blackRepeat[1]
            blackRaw.getOrElse(y * blackRepeat[1] + x) { blackRaw[0] }.toFloat()
        }
        val white = raw.entries[TAG_WHITE]?.let { doubles(buf, it)[0] }?.toFloat() ?: ((1 shl bits) - 1).toFloat()

        val cropOrigin = raw.entries[TAG_CROP_ORIGIN]?.let { doubles(buf, it) } ?: doubleArrayOf(0.0, 0.0)
        val cropSize = raw.entries[TAG_CROP_SIZE]?.let { doubles(buf, it) } ?: doubleArrayOf(w.toDouble(), h.toDouble())

        fun ifdOrMain(tag: Int) = raw.entries[tag] ?: ifd0.entries[tag]
        fun matrix(tag: Int) = ifdOrMain(tag)?.let { doubles(buf, it) }?.takeIf { it.size == 9 }
        fun str(tag: Int) = ifdOrMain(tag)?.let { ascii(buf, it) } ?: ""

        return DngImage(
            samples = samples, width = w, height = h, cfa = cfa,
            blackLevels = blacks, whiteLevel = white,
            colorMatrix1 = matrix(TAG_CM1), colorMatrix2 = matrix(TAG_CM2),
            forwardMatrix1 = matrix(TAG_FM1), forwardMatrix2 = matrix(TAG_FM2),
            cameraCalibration1 = matrix(TAG_CC1), cameraCalibration2 = matrix(TAG_CC2),
            illuminant1 = ifdOrMain(TAG_ILLUM1)?.let { ints(buf, it)[0] } ?: 21,
            illuminant2 = ifdOrMain(TAG_ILLUM2)?.let { ints(buf, it)[0] } ?: 0,
            asShotNeutral = ifdOrMain(TAG_AS_SHOT_NEUTRAL)?.let { doubles(buf, it) },
            gainMaps = raw.entries[TAG_OPCODE2]?.let { parseGainMaps(bytes(buf, it)) } ?: emptyList(),
            warp = raw.entries[TAG_OPCODE3]?.let { parseWarp(bytes(buf, it)) },
            defaultCrop = intArrayOf(
                cropOrigin[0].toInt(), cropOrigin[1].toInt(), cropSize[0].toInt(), cropSize[1].toInt(),
            ),
            orientation = ifd0.int(buf, TAG_ORIENTATION) ?: 1,
            make = str(TAG_MAKE),
            model = str(TAG_MODEL),
            exposureSeconds = exif?.entries?.get(TAG_EXPOSURE_TIME)?.let { doubles(buf, it)[0] } ?: 0.0,
            fNumber = exif?.entries?.get(TAG_FNUMBER)?.let { doubles(buf, it)[0] } ?: 0.0,
            iso = exif?.entries?.get(TAG_ISO)?.let { ints(buf, it)[0] } ?: 0,
            focalLengthMm = exif?.entries?.get(TAG_FOCAL_LENGTH)?.let { doubles(buf, it)[0] } ?: 0.0,
        )
    }

    private fun readPixels(buf: ByteBuffer, ifd: Ifd, w: Int, h: Int, bits: Int): ShortArray {
        val out = ShortArray(w * h)
        val bpp = bits / 8
        val tileOffsets = ifd.entries[TAG_TILE_OFFSETS]
        if (tileOffsets != null) {
            val tw = ifd.int(buf, TAG_TILE_WIDTH)!!
            val th = ifd.int(buf, TAG_TILE_LENGTH)!!
            val offsets = ints(buf, tileOffsets)
            val across = (w + tw - 1) / tw
            offsets.forEachIndexed { t, off ->
                val tx = (t % across) * tw
                val ty = (t / across) * th
                for (y in 0 until th) for (x in 0 until tw) {
                    val gx = tx + x
                    val gy = ty + y
                    if (gx < w && gy < h) out[gy * w + gx] = sample(buf, off + (y * tw + x) * bpp, bpp)
                }
            }
            return out
        }
        val offsets = ints(buf, ifd.entries[TAG_STRIP_OFFSETS] ?: error("no image data"))
        val rowsPerStrip = ifd.int(buf, TAG_ROWS_PER_STRIP) ?: h
        var idx = 0
        for (off in offsets) {
            val rows = minOf(rowsPerStrip, h - idx / w)
            val n = rows * w
            if (bpp == 2) {
                val slice = buf.duplicate().order(buf.order())
                slice.position(off)
                slice.asShortBuffer().get(out, idx, n)
            } else {
                for (i in 0 until n) out[idx + i] = (buf.get(off + i).toInt() and 0xff).toShort()
            }
            idx += n
            if (idx >= w * h) break
        }
        return out
    }

    private fun sample(buf: ByteBuffer, pos: Int, bpp: Int): Short =
        if (bpp == 2) buf.getShort(pos) else (buf.get(pos).toInt() and 0xff).toShort()

    private fun readIfd(buf: ByteBuffer, offset: Int): Ifd {
        val n = buf.getShort(offset).toInt() and 0xffff
        val map = HashMap<Int, Entry>()
        for (i in 0 until n) {
            val p = offset + 2 + i * 12
            val tag = buf.getShort(p).toInt() and 0xffff
            val type = buf.getShort(p + 2).toInt() and 0xffff
            val count = buf.getInt(p + 4)
            val size = typeSize(type) * count
            val valueOffset = if (size <= 4) p + 8 else buf.getInt(p + 8)
            map[tag] = Entry(tag, type, count, valueOffset)
        }
        return Ifd(map)
    }

    private fun Ifd.int(buf: ByteBuffer, tag: Int): Int? = entries[tag]?.let { ints(buf, it).firstOrNull() }

    private fun typeSize(type: Int) = when (type) {
        1, 2, 6, 7 -> 1
        3, 8 -> 2
        4, 9, 11 -> 4
        5, 10, 12 -> 8
        else -> 1
    }

    private fun ints(buf: ByteBuffer, e: Entry): IntArray = IntArray(e.count) { i ->
        when (e.type) {
            1, 7 -> buf.get(e.valueOffset + i).toInt() and 0xff
            6 -> buf.get(e.valueOffset + i).toInt()
            3 -> buf.getShort(e.valueOffset + i * 2).toInt() and 0xffff
            8 -> buf.getShort(e.valueOffset + i * 2).toInt()
            4, 9 -> buf.getInt(e.valueOffset + i * 4)
            else -> doubles(buf, e)[i].toInt()
        }
    }

    private fun doubles(buf: ByteBuffer, e: Entry): DoubleArray = DoubleArray(e.count) { i ->
        when (e.type) {
            5 -> {
                val p = e.valueOffset + i * 8
                (buf.getInt(p).toLong() and 0xffffffffL).toDouble() / (buf.getInt(p + 4).toLong() and 0xffffffffL).toDouble()
            }
            10 -> {
                val p = e.valueOffset + i * 8
                buf.getInt(p).toDouble() / buf.getInt(p + 4).toDouble()
            }
            11 -> buf.getFloat(e.valueOffset + i * 4).toDouble()
            12 -> buf.getDouble(e.valueOffset + i * 8)
            3 -> (buf.getShort(e.valueOffset + i * 2).toInt() and 0xffff).toDouble()
            8 -> buf.getShort(e.valueOffset + i * 2).toDouble()
            4 -> (buf.getInt(e.valueOffset + i * 4).toLong() and 0xffffffffL).toDouble()
            9 -> buf.getInt(e.valueOffset + i * 4).toDouble()
            else -> (buf.get(e.valueOffset + i).toInt() and 0xff).toDouble()
        }
    }

    private fun bytes(buf: ByteBuffer, e: Entry): ByteArray {
        val size = typeSize(e.type) * e.count
        return ByteArray(size) { buf.get(e.valueOffset + it) }
    }

    private fun ascii(buf: ByteBuffer, e: Entry): String =
        String(bytes(buf, e), Charsets.US_ASCII).trimEnd('\u0000', ' ')

    /** Opcode lists are always big-endian, whatever the file's byte order. */
    fun parseGainMaps(list: ByteArray): List<GainMap> {
        val b = ByteBuffer.wrap(list).order(ByteOrder.BIG_ENDIAN)
        val count = b.int
        val out = mutableListOf<GainMap>()
        repeat(count) {
            val id = b.int
            b.int // version
            b.int // flags
            val size = b.int
            val start = b.position()
            if (id == 9) {
                val top = b.int; val left = b.int; val bottom = b.int; val right = b.int
                b.int // plane
                b.int // planes
                val rowPitch = b.int; val colPitch = b.int
                val pv = b.int; val ph = b.int
                val sv = b.double; val sh = b.double
                val ov = b.double; val oh = b.double
                val mapPlanes = b.int
                // Only the first map plane is used; any others are skipped.
                val gains = FloatArray(pv * ph)
                for (idx in gains.indices) {
                    gains[idx] = b.float
                    repeat(mapPlanes - 1) { b.float }
                }
                out += GainMap(top, left, bottom, right, rowPitch, colPitch, pv, ph, sv, sh, ov, oh, gains)
            }
            b.position(start + size)
        }
        return out
    }

    fun parseWarp(list: ByteArray): WarpRectilinear? {
        val b = ByteBuffer.wrap(list).order(ByteOrder.BIG_ENDIAN)
        val count = b.int
        repeat(count) {
            val id = b.int
            b.int
            b.int
            val size = b.int
            val start = b.position()
            if (id == 1) {
                val planes = b.int
                val coeffs = List(planes) { DoubleArray(6) { b.double } }
                return WarpRectilinear(coeffs, b.double, b.double)
            }
            b.position(start + size)
        }
        return null
    }
}
