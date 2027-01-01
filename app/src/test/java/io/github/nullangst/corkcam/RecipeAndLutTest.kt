package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.GrainOffset
import io.github.nullangst.corkcam.core.emulation.GrainPin
import io.github.nullangst.corkcam.core.luts.CubeParser
import io.github.nullangst.corkcam.core.luts.HaldClutParser
import io.github.nullangst.corkcam.core.luts.ThreeDlParser
import io.github.nullangst.corkcam.core.storage.CaptureInfo
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.RecipeSchema
import io.github.nullangst.corkcam.core.storage.WbPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeAndLutTest {

    @Test
    fun recipeRoundTrips() {
        val r = Recipe(
            mode = EmulationMode.NO_LENS,
            grainPin = GrainPin.OVER,
            grainOffsetEv = -0.75f,
            wbPreset = WbPreset.CUSTOM,
            wbKelvin = 4300f,
            lutPath = "kodak/portra.cube",
            crop = CropRect(0.1f, 0.2f, 0.9f, 0.8f),
            overrides = mapOf("colorequal.sat_red" to 1.3f),
            halationStrength = 0.4f,
            capture = CaptureInfo(
                cameraId = "0", rawPath = "cropped_raw", iso = 400, timestamp = 123L,
                boxIso = 3200, filmMarginEv = -0.5f, filmMeterOffsetEv = 1.5f, exposureBiasEv = -0.3f,
            ),
        )
        assertEquals(r, RecipeSchema.fromJson(RecipeSchema.toJson(r)))
    }

    @Test
    fun schema1RecipesKeepTheirLookAndLearnTheirLight() {
        // As v0.7.0 wrote it: ISO 400 on a fixed ISO 200 film, so pushed a stop.
        val old = """{"schema": 1, "mode": "FULL", "film_style": "film|Kodak Gold 200", "grain_offset_ev": -1.0,
            "halation": {"strength": 0.11999999731779099, "radius": 0.6000000238418579},
            "capture": {"iso": 400, "ev100": 5.0, "exposure_seconds": 0.01}}"""
        val r = RecipeSchema.fromJson(old)
        assertEquals(null, r.halationStrength)
        assertEquals(null, r.halationRadius)
        assertEquals(-1.0, GrainOffset.of(r, 200), 1e-4)
        assertEquals(0.0, GrainOffset.of(r, 400), 1e-4)
        assertEquals(0.0, GrainOffset.of(r, 3200), 1e-4)
        assertEquals(-2.0, GrainOffset.of(r, 100), 1e-4)
        assertEquals(0f, r.capture.exposureBiasEv, 0f)
        // Halation somebody set by hand stays.
        assertEquals(0.5f, RecipeSchema.fromJson("""{"schema": 1, "halation": {"strength": 0.5, "radius": 0.6}}""").halationStrength)
        // An import has no light reading, so its offset never moves.
        val import = RecipeSchema.fromJson("""{"schema": 1, "grain_offset_ev": 0.0, "capture": {"iso": 800}}""")
        assertEquals(0.0, GrainOffset.of(import, 100), 1e-6)
    }

    @Test
    fun cubeIdentity() {
        val sb = StringBuilder("TITLE \"id\"\nLUT_3D_SIZE 2\n")
        for (b in 0..1) for (g in 0..1) for (r in 0..1) sb.append("$r $g $b\n")
        val lut = CubeParser.parse(sb.toString().byteInputStream())
        assertEquals(2, lut.size)
        val out = lut.lookup(floatArrayOf(0.25f, 0.5f, 0.75f))
        assertEquals(0.25f, out[0], 1e-5f)
        assertEquals(0.5f, out[1], 1e-5f)
        assertEquals(0.75f, out[2], 1e-5f)
    }

    @Test
    fun threeDlIdentity() {
        val sb = StringBuilder("0 1023\n")
        for (r in 0..1) for (g in 0..1) for (b in 0..1) sb.append("${r * 1023} ${g * 1023} ${b * 1023}\n")
        val lut = ThreeDlParser.parse(sb.toString().byteInputStream())
        val out = lut.lookup(floatArrayOf(1f, 0f, 0.5f))
        assertEquals(1f, out[0], 1e-5f)
        assertEquals(0f, out[1], 1e-5f)
        assertEquals(0.5f, out[2], 1e-5f)
    }

    @Test
    fun haldIdentityLevel2() {
        // Level 2: 8x8 image holding a 4^3 cube.
        val n = 4
        val px = IntArray(64) { i ->
            val r = i % n
            val g = (i / n) % n
            val b = i / (n * n)
            (0xff shl 24) or ((r * 85) shl 16) or ((g * 85) shl 8) or (b * 85)
        }
        val lut = HaldClutParser.parse(px, 8, 8)
        assertEquals(4, lut.size)
        val out = lut.lookup(floatArrayOf(1f, 0f, 1f / 3f))
        assertEquals(1f, out[0], 1e-4f)
        assertEquals(0f, out[1], 1e-4f)
        assertEquals(1f / 3f, out[2], 1e-3f)
    }
}
