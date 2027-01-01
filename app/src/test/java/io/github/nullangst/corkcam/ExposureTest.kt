package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.AutoExposure
import io.github.nullangst.corkcam.core.emulation.CameraProfileReader
import io.github.nullangst.corkcam.core.emulation.ExposureSolver
import io.github.nullangst.corkcam.core.emulation.SensorLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExposureTest {

    private val limits = SensorLimits(50, 6400, 1.0 / 16000, 1.0)
    private val n = 1.68
    private val body = CameraProfileReader.parseBody(File("src/main/assets/profiles/ae1.body.json").readText())
    private val lens = CameraProfileReader.parseLens(File("src/main/assets/profiles/fd50_18.lens.json").readText())

    @Test
    fun evRoundTrips() {
        val ev = ExposureSolver.ev100(n, 1.0 / 250, 200.0)
        assertEquals(1.0 / 250, ExposureSolver.secondsFor(ev, n, 200.0), 1e-9)
        assertEquals(200.0, ExposureSolver.isoFor(ev, n, 1.0 / 250), 1e-6)
    }

    @Test
    fun autoShootsCleanInDaylight() {
        val e = AutoExposure.solve(12.0, n, 200, 50.0, limits, body, lens)
        assertEquals(limits.isoMin, e.iso)
        assertTrue(e.seconds < 1.0 / 100)
        assertEquals(0.0, e.grainOffsetEv, 1e-2)
        assertEquals(-0.3, e.meterOffsetEv, 1e-2)
        assertEquals(-0.3, e.biasEv, 1e-9)
    }

    @Test
    fun filmCameraExposesTheFilmProperly() {
        for (box in listOf(200, 400, 800, 3200)) for (ev in 4..14) {
            val e = AutoExposure.solve(ev.toDouble(), n, box, 50.0, limits, body, lens, stabilized = true)
            if (e.warning != null) continue
            val given = ExposureSolver.ev100(e.simulatedAperture, e.filmSeconds, box.toDouble())
            assertEquals("ISO $box at EV $ev", ev.toDouble(), given, 0.16)
        }
    }

    @Test
    fun noUnderWarningWhenTheLensCanOpenUp() {
        // The AE-1 takes this at about 1/600 and f/1.8, or closed down with a slower shutter.
        val e = AutoExposure.solve(10.0, n, 200, 50.0, limits, body, lens, stabilized = true)
        assertEquals(null, e.warning)
        assertTrue(e.simulatedAperture > 2.5)
        // A slower lens in the same light is fine too.
        val slow = lens.copy(apertureMax = 2.8)
        assertEquals(null, AutoExposure.solve(8.0, n, 200, 50.0, limits, body, slow, stabilized = true).warning)
        assertEquals("under", AutoExposure.solve(3.0, n, 200, 50.0, limits, body, slow, stabilized = true).warning)
    }

    @Test
    fun fastFilmDoesNotRaiseThePhonesIso() {
        val e = AutoExposure.solve(10.0, n, 3200, 50.0, limits, body, lens, stabilized = true, autoStack = true)
        assertTrue("phone ISO ${e.iso}", e.iso < 400)
        assertEquals(1, e.stackFrames)
        // In the dark it stacks like any other film, by the phone's own noise.
        val dark = AutoExposure.solve(1.0, n, 3200, 50.0, limits, body, lens, stabilized = true, autoStack = true)
        assertTrue(dark.stackFrames >= 2)
    }

    @Test
    fun brightSunWithFastFilmIsOverexposed() {
        assertEquals("over", AutoExposure.solve(15.0, n, 3200, 50.0, limits, body, lens).warning)
        assertEquals(null, AutoExposure.solve(15.0, n, 400, 50.0, limits, body, lens).warning)
    }

    @Test
    fun compensationReachesTheFilm() {
        val e = AutoExposure.solve(10.0, n, 200, 50.0, limits, body, lens, compEv = 1.5)
        assertEquals(1.5, e.grainOffsetEv, 1e-2)
    }

    @Test
    fun brightSunLowersIsoWithoutFinerGrain() {
        val e = AutoExposure.solve(15.0, n, 200, 50.0, limits, body, lens)
        assertTrue(e.iso < 200)
        assertEquals(0.0, e.grainOffsetEv, 1e-2)
    }

    @Test
    fun shutterPriorityInBrightLightStaysExposed() {
        val e = ExposureSolver.shutterPriority(15.0, n, 1.0 / 125, 200, limits, lens)
        assertEquals(50, e.iso)
        assertTrue(e.seconds < 1.0 / 125)
        assertEquals(0.0, e.meterOffsetEv, 1e-6)
    }

    @Test
    fun autoPushesInLowLightAndGrainFollows() {
        val e = AutoExposure.solve(5.0, n, 200, 50.0, limits, body, lens)
        assertEquals(1.0 / 100, e.seconds, 1e-9)
        assertTrue(e.iso > 200)
        // Wide open at 1/100, this much of the light is missing on ISO 200 film.
        val missing = ExposureSolver.log2(1.8 * 1.8 * 100.0 / (Math.pow(2.0, 5.0) * 2.0))
        assertEquals(-missing, e.grainOffsetEv, 1e-3)
        assertEquals(-missing, e.filmMarginEv, 1e-3)
    }

    @Test
    fun shutterPriorityReportsSimulatedAperture() {
        val ev = 13.0
        val e = ExposureSolver.shutterPriority(ev, n, 1.0 / 125, 200, limits, lens)
        val expected = kotlin.math.sqrt((1.0 / 125) * Math.pow(2.0, ev) * 2.0)
        assertEquals(expected, e.simulatedAperture, 1e-6)
        assertEquals(null, e.warning)
    }

    @Test
    fun manualOverexposureIsPositive() {
        val ev = 12.0
        val t = ExposureSolver.secondsFor(ev, n, 200.0)
        val e = ExposureSolver.manual(ev, n, t * 2, 200, 200, limits, lens)
        assertEquals(1.0, e.meterOffsetEv, 1e-6)
        assertEquals(1.0, e.grainOffsetEv, 1e-6)
    }

    @Test
    fun bodyProfileParses() {
        assertEquals("Canon AE-1", body.name)
        assertEquals(1.0 / 1000, body.fastest, 1e-12)
        assertEquals(2.0, body.slowest, 1e-12)
        assertEquals(1.5, body.backlightEv!!, 1e-12)
        assertEquals(1.0 / 125, body.snapShutter(1.0 / 140), 1e-12)
        assertEquals(1.5, body.aspect, 1e-12)
        assertEquals(1.5, lens.vignettingAt(1.8), 1e-12)
        assertEquals(0.575, lens.vignettingAt(3.4), 1e-9)
        assertEquals(0.0, lens.vignettingAt(11.0), 1e-12)
    }

    @Test
    fun stabilizationAllowsSlowerShutterAndLowerIso() {
        // Indoor light, about what the test shots metered.
        val plain = AutoExposure.solve(4.0, n, 200, 50.0, limits, body, lens)
        val ois = AutoExposure.solve(4.0, n, 200, 50.0, limits, body, lens, stabilized = true)
        assertEquals(1.0 / 100, plain.seconds, 1e-6)
        assertEquals(1.0 / 25, ois.seconds, 1e-6)
        assertTrue(ois.iso * 3.5 < plain.iso)
    }

    @Test
    fun stabilizedLimitNeverSlowerThanAFifteenth() {
        assertEquals(1.0 / 15, AutoExposure.handheldSeconds(24.0, stabilized = true), 1e-9)
        assertEquals(1.0 / 48, AutoExposure.handheldSeconds(24.0, stabilized = false), 1e-9)
    }

    @Test
    fun autoStackOnlyWhenPushedInLowLight() {
        val day = AutoExposure.solve(12.0, n, 200, 50.0, limits, body, lens, stabilized = true, autoStack = true)
        assertEquals(1, day.stackFrames)
        val dim = AutoExposure.solve(4.0, n, 200, 50.0, limits, body, lens, stabilized = true, autoStack = true)
        assertEquals(1, dim.stackFrames)
        val dark = AutoExposure.solve(1.0, n, 200, 50.0, limits, body, lens, stabilized = true, autoStack = true)
        assertTrue(dark.stackFrames >= 2)
        val off = AutoExposure.solve(1.0, n, 200, 50.0, limits, body, lens, stabilized = true, autoStack = false)
        assertEquals(1, off.stackFrames)
    }
}
