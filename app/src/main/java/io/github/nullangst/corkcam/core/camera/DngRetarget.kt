package io.github.nullangst.corkcam.core.camera

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import kotlin.math.roundToLong

/**
 * Rebuilds a DNG around a bigger image. Android's DngCreator refuses frames
 * larger than the sensor size the phone officially reports, which is the
 * 12 MP binned size on phones that don't claim full-resolution support. So
 * DngCreator writes a DNG for a blank frame of the size it accepts, getting
 * the color matrices, lens shading, distortion and EXIF right, and this
 * rewrites that file with the real full-resolution samples, scaling every
 * pixel-sized value (crop, active area, gain map bounds) to match.
 *
 * Handles the uncompressed single-image DNGs DngCreator writes: one image in
 * IFD0, an EXIF IFD, either byte order.
 */
object DngRetarget {

    private const val TAG_CFA_PATTERN = 33422
    private const val TAG_BLACK_REPEAT = 50713
    private const val TAG_BLACK = 50714
    private const val TAG_WHITE = 50717
    private const val TAG_WIDTH = 256
    private const val TAG_HEIGHT = 257
    private const val TAG_STRIP_OFFSETS = 273
    private const val TAG_ROWS_PER_STRIP = 278
    private const val TAG_STRIP_BYTES = 279
    private const val TAG_SUB_IFDS = 330
    private const val TAG_EXIF_IFD = 34665
    private const val TAG_GPS_IFD = 34853
    private const val TAG_INTEROP_IFD = 40965
    private const val TAG_PIXEL_X = 40962
    private const val TAG_PIXEL_Y = 40963
    private const val TAG_CROP_ORIGIN = 50719
    private const val TAG_CROP_SIZE = 50720
    private const val TAG_ACTIVE_AREA = 50829
    private val OPCODE_LISTS = setOf(51008, 51009, 51022)
    private const val OPCODE_GAIN_MAP = 9

    private const val SHORT = 3
    private const val LONG = 4
    private const val RATIONAL = 5

    private class Entry(val tag: Int, val type: Int, val count: Int, var bytes: ByteArray)

    /**
     * What differs between the full-resolution frame and the template besides
     * size: its color filter layout (and old site to new site, so each gain
     * map follows its color), and its black and white levels. Null keeps the
     * template's value.
     */
    class Overrides(
        val cfa: ByteArray? = null,
        val siteMap: IntArray? = null,
        val black: FloatArray? = null,
        val white: Int? = null,
    )

    private fun typeSize(type: Int) = when (type) {
        1, 2, 6, 7 -> 1
        3, 8 -> 2
        4, 9, 11 -> 4
        5, 10, 12 -> 8
        else -> 1
    }

    /**
     * [template] is DngCreator's file for the blank frame. [samples] holds
     * [width] x [height] 16-bit samples in the template's byte order
     * (see [byteOrder]), row by row with no padding.
     */
    fun write(template: ByteBuffer, width: Int, height: Int, samples: ByteBuffer, out: OutputStream, overrides: Overrides = Overrides()) {
        val order = byteOrder(template)
        val src = template.duplicate().order(order)
        val ifd0 = readIfd(src, src.getInt(4))
        val oldW = number(ifd0.first { it.tag == TAG_WIDTH }, order, 0)
        val oldH = number(ifd0.first { it.tag == TAG_HEIGHT }, order, 0)
        val sx = width.toDouble() / oldW
        val sy = height.toDouble() / oldH
        val exif = ifd0.firstOrNull { it.tag == TAG_EXIF_IFD }?.let { readIfd(src, number(it, order, 0).toInt()) }
            ?.filter { it.tag != TAG_INTEROP_IFD }
            ?.onEach { e -> if (e.tag == TAG_PIXEL_X) setLong(e, width, order) else if (e.tag == TAG_PIXEL_Y) setLong(e, height, order) }

        val dropped = buildSet {
            add(TAG_SUB_IFDS); add(TAG_GPS_IFD)
            if (overrides.black != null) { add(TAG_BLACK_REPEAT); add(TAG_BLACK) }
            if (overrides.white != null) add(TAG_WHITE)
        }
        val kept = ifd0.filter { it.tag !in dropped }.map { e ->
            when (e.tag) {
                TAG_CFA_PATTERN -> overrides.cfa?.takeIf { e.count == 4 }?.let { Entry(e.tag, e.type, 4, it.copyOf()) } ?: e
                TAG_WIDTH -> long(e.tag, width, order)
                TAG_HEIGHT -> long(e.tag, height, order)
                TAG_ROWS_PER_STRIP -> long(e.tag, height, order)
                TAG_STRIP_BYTES -> long(e.tag, width * height * 2, order)
                TAG_STRIP_OFFSETS -> long(e.tag, 0, order)
                TAG_CROP_ORIGIN, TAG_CROP_SIZE -> scaled(e, order, doubleArrayOf(sx, sy))
                TAG_ACTIVE_AREA -> scaled(e, order, doubleArrayOf(sy, sx, sy, sx))
                in OPCODE_LISTS -> Entry(e.tag, e.type, e.count, scaleOpcodes(e.bytes, sx, sy, overrides.siteMap))
                else -> e
            }
        }
        val added = buildList {
            overrides.black?.let { b ->
                add(Entry(TAG_BLACK_REPEAT, SHORT, 2, ByteBuffer.allocate(4).order(order).putShort(2).putShort(2).array()))
                // Rationals in thousandths keep the fractional dynamic black level.
                val bytes = ByteBuffer.allocate(32).order(order)
                for (i in 0 until 4) bytes.putInt((b[i % b.size] * 1000).toInt()).putInt(1000)
                add(Entry(TAG_BLACK, RATIONAL, 4, bytes.array()))
            }
            overrides.white?.let { add(long(TAG_WHITE, it, order)) }
        }
        // TIFF wants entries in tag order.
        val main = (kept + added).sortedBy { it.tag }

        // Layout: header, IFD0 and its values, EXIF IFD and its values, then the samples.
        val ifd0Size = ifdSize(main)
        val exifAt = 8 + ifd0Size
        val exifSize = exif?.let { ifdSize(it) } ?: 0
        val imageAt = align(exifAt + exifSize)
        main.firstOrNull { it.tag == TAG_EXIF_IFD }?.let { setLong(it, exifAt, order) }
        main.first { it.tag == TAG_STRIP_OFFSETS }.let { setLong(it, imageAt, order) }

        val head = ByteBuffer.allocate(imageAt).order(order)
        head.put(if (order == ByteOrder.LITTLE_ENDIAN) byteArrayOf(0x49, 0x49) else byteArrayOf(0x4D, 0x4D))
        head.putShort(42)
        head.putInt(8)
        putIfd(head, main, 8)
        exif?.let { putIfd(head, it, exifAt) }
        out.write(head.array())
        val ch = Channels.newChannel(out)
        val px = samples.duplicate()
        px.position(0)
        px.limit(width * height * 2)
        while (px.hasRemaining()) ch.write(px)
        out.flush()
    }

    /** The template's CFAPattern (4 codes), or null if it has none. */
    fun cfaPattern(template: ByteBuffer): ByteArray? {
        val order = byteOrder(template)
        val src = template.duplicate().order(order)
        val e = readIfd(src, src.getInt(4)).firstOrNull { it.tag == TAG_CFA_PATTERN && it.count == 4 } ?: return null
        return e.bytes
    }

    /** The template's byte order, which the samples must be written in. */
    fun byteOrder(template: ByteBuffer): ByteOrder =
        if (template.get(0) == 0x4D.toByte()) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN

    private fun readIfd(buf: ByteBuffer, at: Int): List<Entry> {
        val n = buf.getShort(at).toInt() and 0xffff
        return List(n) { i ->
            val p = at + 2 + i * 12
            val tag = buf.getShort(p).toInt() and 0xffff
            val type = buf.getShort(p + 2).toInt() and 0xffff
            val count = buf.getInt(p + 4)
            val size = typeSize(type) * count
            val from = if (size <= 4) p + 8 else buf.getInt(p + 8)
            Entry(tag, type, count, ByteArray(size) { buf.get(from + it) })
        }
    }

    private fun ifdSize(entries: List<Entry>): Int =
        2 + entries.size * 12 + 4 + entries.sumOf { if (it.bytes.size > 4) align(it.bytes.size) else 0 }

    private fun putIfd(buf: ByteBuffer, entries: List<Entry>, at: Int) {
        var data = at + 2 + entries.size * 12 + 4
        buf.position(at)
        buf.putShort(entries.size.toShort())
        for (e in entries) {
            buf.putShort(e.tag.toShort())
            buf.putShort(e.type.toShort())
            buf.putInt(e.count)
            if (e.bytes.size <= 4) {
                buf.put(e.bytes)
                repeat(4 - e.bytes.size) { buf.put(0) }
            } else {
                buf.putInt(data)
                val keep = buf.position()
                buf.position(data)
                buf.put(e.bytes)
                if (e.bytes.size % 2 == 1) buf.put(0)
                data += align(e.bytes.size)
                buf.position(keep)
            }
        }
        buf.putInt(0)
        buf.position(data)
    }

    private fun align(n: Int) = (n + 1) and 1.inv()

    private fun number(e: Entry, order: ByteOrder, i: Int): Long {
        val b = ByteBuffer.wrap(e.bytes).order(order)
        return when (e.type) {
            SHORT -> (b.getShort(i * 2).toInt() and 0xffff).toLong()
            LONG -> b.getInt(i * 4).toLong() and 0xffffffffL
            else -> b.getInt(i * 4).toLong()
        }
    }

    private fun long(tag: Int, v: Int, order: ByteOrder) =
        Entry(tag, LONG, 1, ByteBuffer.allocate(4).order(order).putInt(v).array())

    private fun setLong(e: Entry, v: Int, order: ByteOrder) {
        if (e.type == LONG && e.count == 1) e.bytes = ByteBuffer.allocate(4).order(order).putInt(v).array()
        else if (e.type == SHORT && e.count == 1 && v <= 0xffff) e.bytes = ByteBuffer.allocate(2).order(order).putShort(v.toShort()).array()
    }

    /** Multiplies each value by its scale (cycling through [scales]), keeping the type. */
    private fun scaled(e: Entry, order: ByteOrder, scales: DoubleArray): Entry {
        val src = ByteBuffer.wrap(e.bytes).order(order)
        val dst = ByteBuffer.allocate(e.bytes.size).order(order)
        for (i in 0 until e.count) {
            val s = scales[i % scales.size]
            when (e.type) {
                SHORT -> dst.putShort(((src.getShort(i * 2).toInt() and 0xffff) * s).roundToLong().toInt().coerceIn(0, 0xffff).toShort())
                LONG -> dst.putInt(((src.getInt(i * 4).toLong() and 0xffffffffL) * s).roundToLong().toInt())
                RATIONAL -> {
                    val num = src.getInt(i * 8).toLong() and 0xffffffffL
                    dst.putInt((num * s).roundToLong().toInt())
                    dst.putInt(src.getInt(i * 8 + 4))
                }
                else -> return e
            }
        }
        return Entry(e.tag, e.type, e.count, dst.array())
    }

    /**
     * Opcode lists are big-endian whatever the file's order. Only GainMap
     * carries pixel coordinates (its area); everything else is normalized.
     * A GainMap's top and left below its pitch are the CFA phase, so they stay.
     */
    internal fun scaleOpcodes(bytes: ByteArray, sx: Double, sy: Double, siteMap: IntArray? = null): ByteArray {
        val b = ByteBuffer.wrap(bytes.copyOf()).order(ByteOrder.BIG_ENDIAN)
        val n = b.getInt(0)
        var p = 4
        repeat(n) {
            val id = b.getInt(p)
            val size = b.getInt(p + 12)
            val params = p + 16
            if (id == OPCODE_GAIN_MAP && size >= 32) {
                val top = b.getInt(params)
                val left = b.getInt(params + 4)
                val bottom = b.getInt(params + 8)
                val right = b.getInt(params + 12)
                val rowPitch = b.getInt(params + 24)
                val colPitch = b.getInt(params + 28)
                var newTop = if (top < rowPitch) top else (top * sy).roundToLong().toInt()
                var newLeft = if (left < colPitch) left else (left * sx).roundToLong().toInt()
                // A per-site map moves to wherever its color sits in the new layout.
                if (siteMap != null && rowPitch == 2 && colPitch == 2 && top < 2 && left < 2) {
                    val site = siteMap[top * 2 + left]
                    newTop = site shr 1
                    newLeft = site and 1
                }
                b.putInt(params, newTop)
                b.putInt(params + 4, newLeft)
                b.putInt(params + 8, (bottom * sy).roundToLong().toInt())
                b.putInt(params + 12, (right * sx).roundToLong().toInt())
            }
            p = params + size
        }
        return b.array()
    }
}
