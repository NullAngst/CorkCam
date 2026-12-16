package io.github.nullangst.corkcam.core.storage

import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/**
 * A streaming PNG writer: RGB, 8 or 16 bits, rows fed in strips so a full
 * frame never sits in memory. sRGB files get an `sRGB` chunk; Display P3 files
 * get a `cICP` chunk (P3 primaries, sRGB transfer). EXIF goes in `eXIf`,
 * XMP in an `iTXt` chunk.
 */
class PngExport(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int,
    private val sixteenBit: Boolean,
    displayP3: Boolean,
    exif: ByteArray?,
    xmp: String?,
) {
    private val idat = IdatStream()
    private val deflater = Deflater(6)
    private val zout = DeflaterOutputStream(idat, deflater, 1 shl 16)
    private var rowsWritten = 0
    private val bpp = if (sixteenBit) 6 else 3
    private var prev = ByteArray(width * bpp)

    init {
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        val ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height)
            .put((if (sixteenBit) 16 else 8).toByte()).put(2).put(0).put(0).put(0).array()
        chunk("IHDR", ihdr)
        if (displayP3) chunk("cICP", byteArrayOf(12, 13, 0, 1)) else chunk("sRGB", byteArrayOf(0))
        exif?.let { chunk("eXIf", it) }
        xmp?.let {
            val key = "XML:com.adobe.xmp".toByteArray(Charsets.ISO_8859_1)
            val body = key + byteArrayOf(0, 0, 0, 0, 0) + it.toByteArray(Charsets.UTF_8)
            chunk("iTXt", body)
        }
    }

    /** Adds rows of 16-bit RGB values (0..65535), three per pixel. */
    fun writeRows(rgb16: IntArray, rows: Int) {
        val row = ByteArray(width * bpp)
        val filtered = ByteArray(width * bpp + 1)
        for (r in 0 until rows) {
            val base = r * width * 3
            if (sixteenBit) {
                for (i in 0 until width * 3) {
                    val v = rgb16[base + i]
                    row[i * 2] = (v ushr 8).toByte()
                    row[i * 2 + 1] = v.toByte()
                }
            } else {
                for (i in 0 until width * 3) row[i] = ((rgb16[base + i] * 255 + 32767) / 65535).toByte()
            }
            // Filter type 4 (Paeth) compresses photos well.
            filtered[0] = 4
            for (i in row.indices) {
                val a = if (i >= bpp) row[i - bpp].toInt() and 0xff else 0
                val b = prev[i].toInt() and 0xff
                val c = if (i >= bpp) prev[i - bpp].toInt() and 0xff else 0
                val p = a + b - c
                val pa = kotlin.math.abs(p - a)
                val pb = kotlin.math.abs(p - b)
                val pc = kotlin.math.abs(p - c)
                val pred = if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
                filtered[i + 1] = ((row[i].toInt() and 0xff) - pred).toByte()
            }
            zout.write(filtered)
            prev = row.copyOf()
            rowsWritten++
        }
    }

    fun finish() {
        check(rowsWritten == height) { "wrote $rowsWritten of $height rows" }
        zout.finish()
        idat.flushChunk()
        chunk("IEND", ByteArray(0))
        out.flush()
        deflater.end()
    }

    private fun chunk(type: String, data: ByteArray) {
        val t = type.toByteArray(Charsets.US_ASCII)
        out.write(ByteBuffer.allocate(4).putInt(data.size).array())
        out.write(t)
        out.write(data)
        val crc = CRC32()
        crc.update(t)
        crc.update(data)
        out.write(ByteBuffer.allocate(4).putInt(crc.value.toInt()).array())
    }

    /** Collects compressed bytes and emits them as IDAT chunks of up to 256 KB. */
    private inner class IdatStream : OutputStream() {
        private val buf = java.io.ByteArrayOutputStream(1 shl 18)
        override fun write(b: Int) {
            buf.write(b)
            if (buf.size() >= 1 shl 18) flushChunk()
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            buf.write(b, off, len)
            if (buf.size() >= 1 shl 18) flushChunk()
        }
        fun flushChunk() {
            if (buf.size() == 0) return
            chunk("IDAT", buf.toByteArray())
            buf.reset()
        }
    }
}
