package io.github.nullangst.corkcam.core.camera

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
        DngCreator(raw.unit.chars, raw.result).use { dng ->
            dng.setOrientation(orientation)
            dng.writeImage(out, raw.images.first())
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
