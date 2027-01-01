package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.styles.BlendParams
import io.github.nullangst.corkcam.core.styles.DtPlugin
import io.github.nullangst.corkcam.core.styles.ModuleOrder
import io.github.nullangst.corkcam.core.styles.ModuleStack
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.decoders.Lut3dV3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Module parameters as Darktable 5.6 and 5.8 write them. The layouts here are
 * typed out from Darktable's own structs, not taken from the decoders, so a
 * decoder with a wrong version, size or field order fails.
 */
class DarktableVersionsTest {

    private fun plugin(operation: String, version: Int, vararg values: Any): DtPlugin {
        val b = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in values) if (v is Float) b.putFloat(v) else b.putInt(v as Int)
        return DtPlugin(0, operation, version, b.array(), true, ByteArray(0), 14, 0, "")
    }

    @Test
    fun exposureFrom56And58() {
        val v7 = ModuleOrder.decode(plugin("exposure", 7, 0, -0.001f, 0.7f, 50f, -4f, 1, 1)).getOrThrow()
        assertEquals(0.7f, v7.f("exposure"), 1e-6f)
        assertEquals(-0.001f, v7.f("black"), 1e-6f)
        assertTrue(v7.b("compensate_hilite_pres"))
        val v6 = ModuleOrder.decode(plugin("exposure", 6, 0, 0f, 0.5f, 50f, -4f, 0)).getOrThrow()
        assertEquals(0.5f, v6.f("exposure"), 1e-6f)
    }

    @Test
    fun rgbLevelsIsVersion1() {
        val p = ModuleOrder.decode(plugin("rgblevels", 1, 0, 1, 0.01f, 0.45f, 0.9f, 0f, 0.5f, 1f, 0f, 0.5f, 1f)).getOrThrow()
        assertEquals(0.01f, p.f("levels_0_0"), 1e-6f)
        assertEquals(0.9f, p.f("levels_0_2"), 1e-6f)
        // What "Save as style" writes has to be a version Darktable knows, or it drops the module.
        val written = ModuleStack.toStyleEntries(ModuleStack.build(Recipe(), BundledStyles.library)).first { it.params.operation == "rgblevels" }
        assertEquals(1, written.params.layout.version)
    }

    @Test
    fun sigmoidFrom56And58() {
        val common = arrayOf<Any>(1.6f, 0.1f, 100f, 0.5f, 0, 80f, 0.11f, 0.01f, 0.22f, 0.02f, 0.33f, 0.03f, 0.9f, 1)
        for (p in listOf(plugin("sigmoid", 3, *common), plugin("sigmoid", 4, *common, 1))) {
            val s = ModuleOrder.decode(p).getOrThrow()
            assertEquals(1.6f, s.f("middle_grey_contrast"), 1e-6f)
            assertEquals(0.01f, s.f("red_rotation"), 1e-6f)
            assertEquals(0.22f, s.f("green_inset"), 1e-6f)
            assertEquals(0.03f, s.f("blue_rotation"), 1e-6f)
            assertEquals(0.9f, s.f("purity"), 1e-6f)
        }
    }

    @Test
    fun lut3dMatchesDarktablesSize() {
        assertEquals(512 + 3 * 4 + 2048 * 2 * 3 + 128, Lut3dV3.size)
    }

    @Test
    fun unknownVersionsSayWhich() {
        val newer = ModuleOrder.decode(plugin("sigmoid", 9)).exceptionOrNull()!!.message!!
        assertTrue(newer, newer.contains("newer") && newer.contains("v3 and v4"))
        val older = ModuleOrder.decode(plugin("exposure", 2)).exceptionOrNull()!!.message!!
        assertTrue(older, older.contains("older"))
    }

    @Test
    fun flexiMasksCountAsMasks() {
        fun mode(m: Int) = BlendParams.parse(ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(m).putInt(4).putInt(0x18).putFloat(0f).putFloat(100f).array())
        assertTrue(mode(1 or 16).usesMask)
        assertTrue(mode(1 or 2).usesMask)
        assertFalse(mode(1).usesMask)
    }
}
