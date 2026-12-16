package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.pipeline.RawWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RawWindowTest {

    @Test
    fun fiftyMillimeterFrameUsesTheMiddleOfTheSensor() {
        // A landscape 3:2 50mm frame on a 24mm 4080x3064 sensor held in portrait (upright 3064x4080).
        val w = RawWindow.forFrame(4080, 3064, 6, floatArrayOf(0.256f, 0.378f, 0.744f, 0.622f))
        assertTrue(w.width < 4080 && w.height < 3064)
        assertEquals(0, w.x % 2)
        assertEquals(0, w.y % 2)
        assertEquals(0, w.width % 2)
        // Centered within a pixel pair.
        assertTrue(kotlin.math.abs((w.x + w.width / 2) - 2040) <= 2)
        assertTrue(kotlin.math.abs((w.y + w.height / 2) - 1532) <= 2)
        // Landscape upright on a sensor turned 90 degrees: the window is taller than wide.
        assertTrue(w.height > w.width)
        // Roughly a quarter of the sensor once the margin is added.
        assertTrue(w.width.toLong() * w.height < 4080L * 3064 / 3)
    }

    @Test
    fun wideFramesUseTheWholeSensor() {
        val w = RawWindow.forFrame(4080, 3064, 1, floatArrayOf(0.02f, 0.05f, 0.98f, 0.95f))
        assertEquals(0, w.x)
        assertEquals(4080, w.width)
        assertEquals(3064, w.height)
    }

    @Test
    fun windowStaysOnTheSensor() {
        val w = RawWindow.forFrame(8160, 6128, 3, floatArrayOf(0.0f, 0.0f, 0.3f, 0.3f))
        assertTrue(w.x >= 0 && w.y >= 0)
        assertTrue(w.x + w.width <= 8160 && w.y + w.height <= 6128)
    }
}
