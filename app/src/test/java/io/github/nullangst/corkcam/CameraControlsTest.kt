package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.camera.PhoneTurn
import io.github.nullangst.corkcam.core.camera.PreviewCrop
import io.github.nullangst.corkcam.core.camera.PreviewPicture
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.ExposureStops
import io.github.nullangst.corkcam.core.emulation.FilmLabel
import io.github.nullangst.corkcam.core.emulation.FilmProfile
import io.github.nullangst.corkcam.core.emulation.MeterScale
import io.github.nullangst.corkcam.core.pipeline.LutPicture
import io.github.nullangst.corkcam.core.pipeline.ViewfinderLut
import io.github.nullangst.corkcam.ui.finder.WheelModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The camera screen's logic: scale, labels, wheel, rotation and previews. */
class CameraControlsTest {

    private fun marks(widest: Double, narrowest: Double) = MeterScale(widest, narrowest).stops.map(MeterScale::mark)

    @Test fun scaleHasTheLensesOwnEndsAndNoCrowdedStops() {
        assertEquals(listOf("1.8", "2.8", "4", "5.6", "8", "11", "16"), marks(1.8, 16.0))
        assertEquals(listOf("1.4", "2", "2.8", "4", "5.6", "8", "11", "16"), marks(1.4, 16.0))
        assertEquals(listOf("2.8", "4", "5.6", "8", "11", "16", "22"), marks(2.8, 22.0))
        assertEquals(listOf("2.8", "4", "5.6", "8", "11", "16", "22", "32"), marks(2.8, 32.0))
    }

    @Test fun needleIsEvenlySpacedInStops() {
        val s = MeterScale(2.0, 32.0)
        assertEquals(0.0, s.position(2.0), 1e-9)
        assertEquals(0.5, s.position(8.0), 1e-9)
        assertEquals(1.0, s.position(32.0), 1e-9)
        assertTrue(s.position(1.4) < 0 && s.position(45.0) > 1)
        assertEquals(5.6, MeterScale(1.8, 16.0).nearest(5.9), 0.0)
    }

    private fun label(stock: String, iso: Int = 200) = FilmLabel.of(stock, FilmProfile("film|$stock", iso))

    @Test fun cartridgeDropsTheMakerAndSplitsOffTheSpeed() {
        for ((stock, name, box) in listOf(
            Triple("Kodak Gold 200", "Gold", "200"),
            Triple("CineStill 800T", "CineStill", "800T"),
            Triple("Kodak Tri-X 400", "Tri-X", "400"),
            Triple("Kodak T-Max P3200", "T-Max", "P3200"),
            Triple("Ilford HP5 Plus 400", "HP5 Plus", "400"),
            Triple("Portra 400 pushed", "Portra pushed", "400"),
        )) {
            assertEquals(stock, name to box, label(stock).let { it.name to it.box })
        }
        // No speed in the name: the film profile's goes on the box. A lone word is never dropped.
        assertEquals("Summer evening" to "ISO 64", label("Summer evening", 64).let { it.name to it.box })
        assertEquals("Kodak" to "400", label("Kodak 400").let { it.name to it.box })
    }

    @Test fun labelColorComesFromTheProfileOrStaysTheSame() {
        val p = FilmProfile.parse("""{"style":"film|X","iso":100,"color":"#D69A2D"}""")
        assertEquals(0xFFD69A2D.toInt(), p.color)
        assertEquals(p, FilmProfile.parse(p.toJson()))
        assertNull(FilmProfile.parse("""{"style":"film|X","iso":100}""").color)
        assertEquals(label("Ektar 100").color, label("Ektar 100").color)
        assertTrue(runCatching { FilmProfile.parse("""{"style":"film|X","iso":100,"color":"gold"}""") }.isFailure)
    }

    @Test fun bundledFilmsHaveTheirOwnColors() {
        val lib = BundledStyles.library
        val labels = lib.filmStyles.map { lib.labelFor(it.style.fullName) }
        assertEquals(5, labels.size)
        assertEquals("every bundled film names its color", 5, lib.filmStyles.count { lib.filmFor(it.style.fullName).color != null })
        assertEquals(5, labels.map { it.color }.toSet().size)
        assertEquals(lib.labelFor("film|Kodak Gold 200"), lib.labelFor("film|Kodak Gold 200 grain"))
    }

    private val ae1 = listOf(1.0 / 1000, 1.0 / 500, 1.0 / 250, 1.0 / 125, 1.0 / 60, 1.0 / 30, 1.0 / 15, 1.0 / 8, 1.0 / 4, 1.0 / 2, 1.0, 2.0)

    @Test fun wheelStandsOnAInAutoAndOnTheSpeedOtherwise() {
        val auto = WheelModel.speeds(ae1, ExposureMode.AUTO, 1.0 / 60, 1.0 / 500, hasManual = true)
        assertEquals("A", auto.items[auto.selected].label)
        assertEquals("1/500", auto.picked)
        assertEquals(false, auto.manual)
        assertEquals(listOf("A", "1000", "500"), auto.items.take(3).map { it.label })
        assertEquals(listOf("2", "1\"", "2\""), auto.items.takeLast(3).map { it.label })

        val set = WheelModel.speeds(ae1, ExposureMode.SHUTTER_PRIORITY, 1.0 / 250, 1.0 / 500, hasManual = true)
        assertEquals("250", set.items[set.selected].label)
        assertNull(set.picked)
        assertEquals(true, WheelModel.speeds(ae1, ExposureMode.MANUAL, 1.0 / 250, null, hasManual = true).manual)
        assertNull(WheelModel.speeds(ae1, ExposureMode.AUTO, 1.0 / 250, null, hasManual = false).manual)
    }

    @Test fun wheelForIsoAndCompensation() {
        WheelModel.isos(320).let { assertEquals("400", it.items[it.selected].label) }
        WheelModel.compensation(0.0).let { assertEquals("0", it.items[it.selected].label) }
        WheelModel.compensation(-5 / 3.0).let { assertEquals("-1.7", it.items[it.selected].label) }
        assertEquals(19, ExposureStops.COMPENSATION.size)
        assertEquals("2.5\"", ExposureStops.speed(2.5))
    }

    @Test fun turningThePhoneNeedsAClearTilt() {
        assertEquals(0, PhoneTurn.next(0, 50))
        assertEquals(0, PhoneTurn.next(0, 310))
        assertEquals(90, PhoneTurn.next(0, 60))
        assertEquals(270, PhoneTurn.next(0, 300))
        assertEquals("doesn't flip straight back", 90, PhoneTurn.next(90, 40))
        assertEquals(0, PhoneTurn.next(90, 30))
        assertEquals(0, PhoneTurn.next(270, 359))
        assertEquals(listOf(0, 270, 0, 90), listOf(0, 90, 180, 270).map(PhoneTurn::screenRotation))
    }

    @Test fun picturesTurnWithTheLayout() {
        // 2 wide, 3 tall: a b / c d / e f
        val p = PreviewPicture(2, 3, intArrayOf(1, 2, 3, 4, 5, 6))
        // Phone's top to the left: what was the right column is the top row.
        p.upright(90).let { assertEquals(3, it.width); assertArrayEquals(intArrayOf(2, 4, 6, 1, 3, 5), it.argb) }
        p.upright(270).let { assertEquals(3, it.width); assertArrayEquals(intArrayOf(5, 3, 1, 6, 4, 2), it.argb) }
        assertArrayEquals(p.argb, p.upright(0).argb)
    }

    @Test fun tapsLandWhereTheyPointOnTheCroppedPreview() {
        // A 2:3 frame shows the whole height of the 3:4 preview and 8/9 of its width.
        val c = PreviewCrop(200f, 300f)
        assertEquals(8f / 9f, c.keepX, 1e-5f)
        assertEquals(1f, c.keepY, 1e-5f)
        assertEquals(0.5f, c.meterPoint(0.5f, 0.5f).x, 1e-5f)
        // Top left on the screen is the sensor's left edge, just inside its bottom.
        c.meterPoint(0f, 0f).let { assertEquals(0f, it.x, 1e-5f); assertEquals(17f / 18f, it.y, 1e-5f) }
        PreviewCrop(300f, 400f).let { assertEquals(1f, it.keepX, 1e-5f); assertEquals(1f, it.keepY, 1e-5f) }
    }

    @Test fun glPicturesAreFlippedAndPacked() {
        // Bottom row red, green; top row blue, white.
        val gl = byteArrayOf(-1, 0, 0, -1, 0, -1, 0, -1, 0, 0, -1, -1, -1, -1, -1, -1)
        val p = PreviewPicture.fromGl(2, 2) { gl[it] }
        assertArrayEquals(intArrayOf(0xFF0000FF.toInt(), -1, 0xFFFF0000.toInt(), 0xFF00FF00.toInt()), p.argb)
    }

    @Test fun filmPreviewsInterpolateTheTable() {
        val n = 5
        val table = ByteArray(n * n * n * 4)
        // Swaps red and blue, and halves green.
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            val i = ((b * n + g) * n + r) * 4
            table[i] = (b * 255 / (n - 1)).toByte()
            table[i + 1] = (g * 255 / (n - 1) / 2).toByte()
            table[i + 2] = (r * 255 / (n - 1)).toByte()
            table[i + 3] = -1
        }
        val colors = intArrayOf(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFC86432.toInt())
        val out = LutPicture.apply(ViewfinderLut(n, table), PreviewPicture(4, 1, colors)).argb
        colors.zip(out.toList()).forEach { (a, b) ->
            fun c(p: Int, s: Int) = p shr s and 0xff
            assertEquals(c(a, 0).toFloat(), c(b, 16).toFloat(), 1.5f)
            assertEquals(c(a, 8) / 2f, c(b, 8).toFloat(), 1.5f)
            assertEquals(c(a, 16).toFloat(), c(b, 0).toFloat(), 1.5f)
        }
        assertNotEquals(colors[0], out[0])
    }
}
