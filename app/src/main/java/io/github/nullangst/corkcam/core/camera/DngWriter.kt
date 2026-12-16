package io.github.nullangst.corkcam.core.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.Image
import android.util.Size
import io.github.nullangst.corkcam.core.debug.DebugLog
import java.io.File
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

    /**
     * A full-resolution frame copied out of the camera's buffer, so the
     * buffer can go back to the camera and the slow write can happen later.
     * [samples] are little-endian 16-bit, [width] x [height], no padding.
     */
    class FullResFrame(
        val samples: ByteBuffer,
        val width: Int,
        val height: Int,
        val format: Int,
        val result: CaptureResult,
        val chars: CameraCharacteristics,
        /** The size DngCreator accepts for this camera, for the template. */
        val accepted: Size,
    )

    /** [context] gives the scratch folder and the layout memory for full-resolution frames. */
    fun write(raw: CapturedRaw, orientation: Int, out: OutputStream, context: Context) {
        prepareFullRes(raw)?.let { writeFullRes(it, orientation, out, context); return }
        val image = raw.images.first()
        DngCreator(raw.unit.chars, raw.result).use { dng ->
            dng.setOrientation(orientation)
            if (image.format == ImageFormat.RAW10) {
                // DngCreator only takes 16-bit samples, so RAW10 is unpacked first.
                dng.writeByteBuffer(out, Size(image.width, image.height), unpackRaw10(image, ByteOrder.nativeOrder()), 0)
            } else {
                dng.writeImage(out, image)
            }
        }
    }

    /**
     * Copies a frame bigger than DngCreator accepts (full-resolution RAW on a
     * phone that doesn't officially support it) out of the camera buffer.
     * Null for frames DngCreator takes as they are.
     */
    fun prepareFullRes(raw: CapturedRaw): FullResFrame? {
        val image = raw.images.first()
        val chars = raw.unit.chars
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) ?: return null
        val preCorrection = chars.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
        val accepted = (image.width == pixelArray.width && image.height == pixelArray.height) ||
            (preCorrection != null && image.width == preCorrection.width() && image.height == preCorrection.height())
        if (accepted) return null
        val samples = if (image.format == ImageFormat.RAW10) unpackRaw10(image, ByteOrder.LITTLE_ENDIAN)
        else samplesInOrder(image, ByteOrder.LITTLE_ENDIAN)
        return FullResFrame(samples, image.width, image.height, image.format, raw.result, chars, pixelArray)
    }

    /**
     * Writes a prepared full-resolution frame: DngCreator writes the metadata
     * around a blank frame of the accepted size, then DngRetarget swaps in
     * the real samples. The slow part (remosaic, writing 100 MB), so it runs
     * off the shutter path.
     */
    fun writeFullRes(f: FullResFrame, orientation: Int, out: OutputStream, context: Context) {
        val template = File.createTempFile("retarget", ".dng", context.cacheDir)
        try {
            val blank = ByteBuffer.allocateDirect(f.accepted.width * f.accepted.height * 2)
            template.outputStream().buffered(1 shl 20).use { t ->
                DngCreator(f.chars, f.result).use { dng ->
                    dng.setOrientation(orientation)
                    dng.writeByteBuffer(t, f.accepted, blank, 0)
                }
            }
            java.io.RandomAccessFile(template, "r").use { file ->
                val map = file.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, file.length())
                val raw16 = inOrder(f.samples, DngRetarget.byteOrder(map))
                val (samples, overrides) = fullResFrame(f, map, raw16, context)
                DngRetarget.write(map, f.width, f.height, samples, out, overrides)
            }
        } finally {
            template.delete()
        }
    }

    /** The samples in [order], swapping bytes in place if they aren't already. */
    private fun inOrder(samples: ByteBuffer, order: ByteOrder): ByteBuffer {
        if (samples.order() == order) return samples
        val n = samples.capacity() / 2
        for (i in 0 until n) {
            val p = i * 2
            val a = samples.get(p)
            samples.put(p, samples.get(p + 1))
            samples.put(p + 1, a)
        }
        samples.order(order)
        return samples
    }

    /**
     * Full-resolution frames don't share the binned mode's levels (the Pixel
     * 11 Pro XL: 10-bit, black 64, against 12-bit, black 256), and their color
     * layout can differ: quad-Bayer data is remosaiced into the binned Bayer
     * layout, and Bayer data with a shifted layout gets the layout CfaDetect
     * finds (or the remembered one). Returns the samples to write and the
     * metadata overrides.
     */
    private fun fullResFrame(f: FullResFrame, template: ByteBuffer, samples: ByteBuffer, context: Context): Pair<ByteBuffer, DngRetarget.Overrides> {
        val black = f.result.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
        val white = f.result.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL) ?: if (f.format == ImageFormat.RAW10) 1023 else 65535
        val blackAvg = black?.average()?.toFloat() ?: 64f
        val declared = DngRetarget.cfaPattern(template)
        fun codes(p: ByteArray?) = p?.joinToString("") { "RGB"[it.toInt()].toString() } ?: "?"
        val neutral = f.result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)?.map { it.toFloat() }?.toFloatArray()
            ?: floatArrayOf(0.5f, 1f, 0.6f)
        val found = CfaDetect.detect(samples, f.width, f.height, blackAvg, white.toFloat(), neutral)
        DebugLog.log("capture", "full-resolution layout: $found declared=${codes(declared)}")

        if (found.quad && declared != null) {
            val start = System.currentTimeMillis()
            val bayer = QuadRemosaic.remosaic(samples, f.width, f.height, declared, blackAvg, white)
            DebugLog.log("capture", "quad-Bayer frame remosaiced to ${codes(declared)} in ${System.currentTimeMillis() - start} ms")
            return bayer to DngRetarget.Overrides(black = black, white = white)
        }

        val memory = CfaMemory(context)
        val pattern = memory.get()?.also { DebugLog.log("capture", "full-resolution layout (remembered): ${codes(it)}") }
            ?: found.pattern.also { if (found.confident) memory.save(it) }
        val siteMap = declared?.takeIf { !it.contentEquals(pattern) }?.let { CfaDetect.siteMap(it, pattern) }
        return samples to DngRetarget.Overrides(cfa = pattern, siteMap = siteMap, black = black, white = white)
    }

    /** RAW_SENSOR samples, padding dropped, in [order]. */
    private fun samplesInOrder(image: Image, order: ByteOrder): ByteBuffer {
        val (s, stride) = samplesOf(image)
        val out = ByteBuffer.allocateDirect(image.width * image.height * 2).order(order)
        val sb = out.asShortBuffer()
        for (y in 0 until image.height) sb.put(s, y * stride, image.width)
        out.position(0)
        return out
    }

    /**
     * RAW10 to little-endian 16-bit samples in a direct buffer, outside the
     * Java heap. RAW10 packs four pixels in five bytes: the high 8 bits of
     * each, then one byte holding the four low 2-bit pairs.
     */
    fun unpackRaw10(image: Image, order: ByteOrder): ByteBuffer {
        val w = image.width
        val h = image.height
        val plane = image.planes[0]
        val src = plane.buffer
        val stride = plane.rowStride
        val out = ByteBuffer.allocateDirect(w * h * 2).order(order)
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
