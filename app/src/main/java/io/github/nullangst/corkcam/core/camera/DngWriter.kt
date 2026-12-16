package io.github.nullangst.corkcam.core.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.Image
import android.util.Size
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes DNGs with Android's DngCreator, using the characteristics of the
 * physical camera that took the frame so color matrices and lens data match.
 * DngCreator also writes the lens shading map (GainMap) and distortion
 * (WarpRectilinear) opcodes when the result carries them.
 */
object DngWriter {

    fun write(raw: CapturedRaw, orientation: Int, out: OutputStream) {
        val image = raw.images.first()
        DngCreator(raw.unit.chars, raw.result).use { dng ->
            dng.setOrientation(orientation)
            if (image.format == ImageFormat.RAW10) {
                // DngCreator only takes 16-bit samples, so RAW10 is unpacked first.
                dng.writeByteBuffer(out, Size(image.width, image.height), unpackRaw10(image), 0)
            } else {
                dng.writeImage(out, image)
            }
        }
    }

    /**
     * RAW10 to little-endian 16-bit samples in a direct buffer, outside the
     * Java heap. RAW10 packs four pixels in five bytes: the high 8 bits of
     * each, then one byte holding the four low 2-bit pairs.
     */
    fun unpackRaw10(image: Image): ByteBuffer {
        val w = image.width
        val h = image.height
        val plane = image.planes[0]
        val src = plane.buffer
        val stride = plane.rowStride
        val out = ByteBuffer.allocateDirect(w * h * 2).order(ByteOrder.LITTLE_ENDIAN)
        val row = ByteArray(w / 4 * 5)
        val samples = ShortArray(w)
        val sb = out.asShortBuffer()
        for (y in 0 until h) {
            src.position(y * stride)
            src.get(row, 0, row.size)
            unpackRaw10Row(row, samples, w)
            sb.put(samples)
        }
        out.position(0)
        return out
    }

    /** One row of RAW10 bytes to [w] samples. Separate so it can be unit tested without an Image. */
    fun unpackRaw10Row(row: ByteArray, samples: ShortArray, w: Int) {
        var i = 0
        var x = 0
        while (x + 3 < w) {
            val lo = row[i + 4].toInt() and 0xff
            samples[x] = (((row[i].toInt() and 0xff) shl 2) or (lo and 3)).toShort()
            samples[x + 1] = (((row[i + 1].toInt() and 0xff) shl 2) or ((lo shr 2) and 3)).toShort()
            samples[x + 2] = (((row[i + 2].toInt() and 0xff) shl 2) or ((lo shr 4) and 3)).toShort()
            samples[x + 3] = (((row[i + 3].toInt() and 0xff) shl 2) or ((lo shr 6) and 3)).toShort()
            i += 5
            x += 4
        }
    }

    /** Writes a merged stack, already compacted to width x height samples. */
    fun writeMerged(raw: CapturedRaw, samples: ShortArray, width: Int, height: Int, orientation: Int, out: OutputStream) {
        val buf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        buf.asShortBuffer().put(samples)
        buf.position(0)
        DngCreator(raw.unit.chars, raw.result).use { dng ->
            dng.setOrientation(orientation)
            dng.writeByteBuffer(out, Size(width, height), buf, 0)
        }
    }

    /** Samples of an Image as a ShortArray, with the row stride in samples. */
    fun samplesOf(image: Image): Pair<ShortArray, Int> {
        val plane = image.planes[0]
        val stride = plane.rowStride / 2
        val sb = plane.buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
        val out = ShortArray(sb.remaining())
        sb.get(out)
        return out to stride
    }

    fun rawCropRegion(raw: CapturedRaw): android.graphics.Rect? =
        raw.result.get(CaptureResult.SCALER_RAW_CROP_REGION)
}
