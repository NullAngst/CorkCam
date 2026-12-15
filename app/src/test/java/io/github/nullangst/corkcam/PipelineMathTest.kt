package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.CameraProfileReader
import io.github.nullangst.corkcam.core.pipeline.ColorScience
import io.github.nullangst.corkcam.core.pipeline.DngReader
import io.github.nullangst.corkcam.core.pipeline.FrameGeometry
import io.github.nullangst.corkcam.core.pipeline.steps.RgbCurveStep
import io.github.nullangst.corkcam.core.pipeline.steps.Sigmoid
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.storage.ExifBuilder
import io.github.nullangst.corkcam.core.storage.ExportMetadata
import io.github.nullangst.corkcam.core.storage.PngExport
import io.github.nullangst.corkcam.core.styles.ModuleStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import kotlin.math.pow

class PipelineMathTest {

    @Test
    fun sigmoidKeepsGreyAndHitsBlack() {
        for (film in listOf(true, false)) {
            val p = ModuleStack.defaultSigmoid(film)
            val c = Sigmoid.solve(p)
            fun f(x: Double): Double {
                val v = (x + c.fog).pow(c.power.toDouble())
                return c.white * (v / (c.exposure + v)).pow(c.paper.toDouble())
            }
            assertEquals(0.1845, f(0.1845), 2e-3)
            assertEquals(p.f("display_black_target") / 100.0, f(0.0), 1e-3)
            assertTrue(f(4.0) < c.white)
        }
    }

    @Test
    fun planckRoundTrip() {
        for (k in listOf(2850.0, 4000.0, 5500.0, 6504.0, 9000.0)) {
            for (tint in listOf(-20.0, 0.0, 15.0)) {
                val tt = ColorScience.xyToTempTint(ColorScience.tempTintToXy(k, tint))
                assertEquals(k, tt[0], k * 0.01)
                assertEquals(tint, tt[1], 1.0)
            }
        }
    }

    @Test
    fun curveIdentityAndMonotone() {
        val id = RgbCurveStep.bake(listOf(0f to 0f, 1f to 1f))
        assertEquals(0.5f, id[511], 2e-3f)
        val s = RgbCurveStep.bake(listOf(0f to 0f, 0.25f to 0.18f, 0.75f to 0.85f, 1f to 1f))
        for (i in 1 until s.size) assertTrue(s[i] >= s[i - 1] - 1e-6f)
    }

    @Test
    fun frameForFullModeIs50mmAt3by2() {
        val body = CameraProfileReader.parseBody(File("src/main/assets/profiles/ae1.body.json").readText())
        val lens = CameraProfileReader.parseLens(File("src/main/assets/profiles/fd50_18.lens.json").readText())
        // A 4080x3060 DNG from the 24mm-equivalent wide camera, shot in portrait.
        val f = FrameGeometry.compute(4080, 3060, 6, intArrayOf(0, 0, 4080, 3060), 24.0, lens, body, CropRect())
        assertTrue(f.fullHeight > f.fullWidth)
        assertEquals(1.5, f.fullHeight.toDouble() / f.fullWidth, 0.01)
        // 50mm on a 24mm frame is about a 2.08x crop of the 4080 px side.
        assertEquals(4080 / (50.0 / 24.0), f.fullHeight.toDouble(), 30.0)
        // Already cropped in the sensor: no further lens crop.
        val g = FrameGeometry.compute(4080, 3060, 1, intArrayOf(0, 0, 4080, 3060), 50.0, lens, body, CropRect())
        assertEquals(4080, g.fullWidth)
        assertEquals(2720, g.fullHeight)
    }

    @Test
    fun pngIsReadable() {
        val out = ByteArrayOutputStream()
        val meta = ExportMetadata("Google", "Pixel", "CorkCam", 0L, 1.0 / 250, 1.68, 200, 6.9, "Canon AE-1", "FD 50", "Kodak Gold 200", 2.8f, "box")
        for (sixteen in listOf(false, true)) {
            out.reset()
            val png = PngExport(out, 3, 2, sixteen, false, ExifBuilder.build(meta), "<x/>")
            png.writeRows(IntArray(3 * 3 * 2) { if (it % 3 == 0) 65535 else 0 }, 2)
            png.finish()
            val img = ImageIO.read(out.toByteArray().inputStream())
            assertEquals(3, img.width)
            assertEquals(2, img.height)
            assertEquals(0xff0000, img.getRGB(1, 1) and 0xffffff)
        }
    }

    @Test
    fun opcodeListsParse() {
        val b = ByteBuffer.allocate(4 + 16 + 4 + 6 * 8 + 16).order(ByteOrder.BIG_ENDIAN)
        b.putInt(1).putInt(1).putInt(0).putInt(0).putInt(4 + 6 * 8 + 16)
        b.putInt(1)
        doubleArrayOf(1.0, 0.01, 0.0, 0.0, 0.0, 0.0).forEach { b.putDouble(it) }
        b.putDouble(0.5).putDouble(0.5)
        val w = DngReader.parseWarp(b.array())!!
        assertEquals(1, w.planes.size)
        assertEquals(0.01, w.planes[0][1], 1e-12)
        assertEquals(0.5, w.centerX, 1e-12)
    }
}
