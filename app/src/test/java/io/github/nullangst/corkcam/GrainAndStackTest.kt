package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.GrainBlend
import io.github.nullangst.corkcam.core.emulation.GrainPin
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.ModuleStack
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import io.github.nullangst.corkcam.core.styles.StyleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class GrainAndStackTest {

    private val library = StyleLibrary(
        File("src/main/assets/styles").listFiles()!!.sorted().map { f ->
            f.inputStream().use { DtstyleReader.read(it, StyleSource.BUNDLED, f.name) }
        }
    )

    @Test
    fun familyIsFound() {
        val fam = library.grainFamily("film|Kodak Gold 200")
        assertNotNull(fam)
        assertEquals(16f, fam!!.box.strength, 1e-4f)
        assertEquals(11f, fam.over!!.strength, 1e-4f)
        assertEquals(22f, fam.under!!.strength, 1e-4f)
    }

    @Test
    fun grainBlendsWithExposure() {
        val fam = library.grainFamily("film|Kodak Gold 200")!!
        assertEquals(16f, GrainBlend.settingsFor(fam, 0.0, GrainPin.AUTO).strength, 1e-4f)
        assertEquals(11f, GrainBlend.settingsFor(fam, 1.0, GrainPin.AUTO).strength, 1e-4f)
        assertEquals(22f, GrainBlend.settingsFor(fam, -1.0, GrainPin.AUTO).strength, 1e-4f)
        assertEquals(19f, GrainBlend.settingsFor(fam, -0.5, GrainPin.AUTO).strength, 1e-4f)
        assertEquals(22f, GrainBlend.settingsFor(fam, -3.0, GrainPin.AUTO).strength, 1e-4f)
        val half = GrainBlend.settingsFor(fam, 0.5, GrainPin.AUTO)
        assertEquals(925f, half.coarseness, 0.2f)
        assertEquals(82.5f, half.midtonesBias, 1e-3f)
        assertEquals(22f, GrainBlend.settingsFor(fam, 1.0, GrainPin.UNDER).strength, 1e-4f)
        assertEquals(8f, GrainBlend.settingsFor(fam, 0.0, GrainPin.AUTO, 0.5f).strength, 1e-4f)
    }

    @Test
    fun fullModeUsesGrainStylesNotTheColorStylesGrain() {
        val look = ModuleStack.build(Recipe(), library)
        assertEquals(16f, look.grain!!.strength, 1e-4f)
        assertEquals(2, look.colorModules.size)
        assertEquals("colorequal", look.colorModules[0].params.operation)
        assertEquals("colorbalancergb", look.colorModules[1].params.operation)
        assertEquals(2.0f, look.sigmoid.f("display_black_target"), 1e-4f)
    }

    @Test
    fun grainOnlyHasNoColorModules() {
        val look = ModuleStack.build(Recipe(mode = EmulationMode.GRAIN_ONLY), library)
        assertEquals(0, look.colorModules.size)
        assertEquals(16f, look.grain!!.strength, 1e-4f)
        assertEquals(0f, look.halationStrength, 0f)
    }

    @Test
    fun overridesWin() {
        val look = ModuleStack.build(
            Recipe(overrides = mapOf("colorbalancergb.vibrance" to 0.4f, "grain.strength" to 5f)), library,
        )
        assertEquals(0.4f, look.colorModules[1].params.f("vibrance"), 1e-6f)
        assertEquals(5f, look.grain!!.strength, 1e-6f)
    }

    @Test
    fun missingStyleMeansNoColor() {
        val look = ModuleStack.build(Recipe(filmStyle = "film|Nope"), library)
        assertEquals(0, look.colorModules.size)
        assertNull(look.lut)
    }
}
