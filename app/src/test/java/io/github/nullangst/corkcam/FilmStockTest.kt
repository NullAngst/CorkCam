package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.CameraProfileReader
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.FilmProfile
import io.github.nullangst.corkcam.core.luts.CubeParser
import io.github.nullangst.corkcam.core.luts.FilmLut
import io.github.nullangst.corkcam.core.storage.CameraProfiles
import io.github.nullangst.corkcam.core.storage.CaptureInfo
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.DtstyleWriter
import io.github.nullangst.corkcam.core.styles.FilmSimulation
import io.github.nullangst.corkcam.core.styles.ModuleStack
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import io.github.nullangst.corkcam.core.styles.StyleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class FilmStockTest {

    private val library = BundledStyles.library

    private fun cube(name: String) = FilmLut(File("src/main/assets/luts/$name").inputStream().use { CubeParser.parse(it) })

    @Test
    fun everyStockIsComplete() {
        val speeds = mapOf(
            "film|CineStill 800T" to 800, "film|Kodak Gold 200" to 200, "film|Kodak Portra 400" to 400,
            "film|Kodak T-Max P3200" to 3200, "film|Kodak Tri-X 400" to 400,
        )
        assertEquals(speeds.keys, library.filmStyles.map { it.style.fullName }.toSet())
        for ((name, iso) in speeds) {
            assertEquals(name, iso, library.filmFor(name).iso)
            assertEquals("$name grain", iso, library.filmFor("$name grain").iso)
            val grain = library.grainFamily(name)
            assertNotNull("$name has no grain", grain)
            assertTrue(name, grain!!.over!!.strength < grain.box.strength && grain.box.strength < grain.under!!.strength)
            val decoded = library.get(name)!!
            assertTrue("$name skipped ${decoded.report.skipped}", decoded.report.skipped.isEmpty())
        }
    }

    @Test
    fun filmLutsKeepGreyAndReachWhite() {
        for (film in BundledStyles.films.filter { it.filmLut.isNotEmpty() }) {
            val f = cube(film.filmLut)
            fun out(x: Float): Double {
                val v = FilmLut.vLog(x * f.inputGain)
                val g = f.lut.lookup(floatArrayOf(v, v, v))[1].toDouble()
                return (if (g <= 0.04045) g / 12.92 else ((g + 0.055) / 1.055).pow(2.4)) * f.outputGain
            }
            assertEquals(film.style, 0.1845, out(0.1845f), 0.01)
            assertEquals(film.style, 0.95, out(30f), 0.02)
            assertTrue(film.style, out(0.002f) < 0.02)
        }
    }

    /** Hashes worked out with Darktable's own dt_hash. */
    @Test
    fun stockNamesHashAsInDarktable() {
        assertEquals(-1818906320, FilmSimulation.nameHash("kodak_portra_400"))
        assertEquals(-334295990, FilmSimulation.nameHash("kodak_vision3_500t"))
        assertEquals("cinestill_800t.cube", ModuleStack.build(Recipe(filmStyle = "film|CineStill 800T"), library).filmLut)
    }

    @Test
    fun aStockWithoutABakeIsReported() {
        val d = StyleLibrary(BundledStyles.styles, emptyList()).get("film|Kodak Portra 400")!!
        assertEquals(1, d.report.skipped.size)
        assertTrue(d.report.skipped[0], d.report.skipped[0].startsWith("spektrafilm"))
    }

    @Test
    fun savedStyleKeepsTheFilmSimulation() {
        val look = ModuleStack.build(Recipe(filmStyle = "film|Kodak Portra 400"), library)
        val xml = DtstyleWriter.write("film|Mine", "", ModuleStack.toStyleEntries(look), listOfNotNull(look.simulation))
        val saved = DtstyleReader.read(xml.byteInputStream(), StyleSource.FOLDER, "Mine.dtstyle")
        // Two tone mappers would fight in Darktable, so sigmoid is written switched off.
        assertEquals(false, saved.plugins.first { it.operation == "sigmoid" }.enabled)
        val again = StyleLibrary(BundledStyles.styles + saved, BundledStyles.films)
        assertEquals("kodak_portra_400.cube", ModuleStack.build(Recipe(filmStyle = "film|Mine"), again).filmLut)
    }

    @Test
    fun speedFromTheNameWithoutAProfile() {
        assertEquals(400, FilmProfile.fromName("film|Fuji Superia X-Tra 400").iso)
        assertEquals(500, FilmProfile.fromName("film|Vision3 500T").iso)
        assertEquals(200, FilmProfile.fromName("film|My look 2027").iso)
        assertEquals(200, FilmProfile.fromName("film|HP5+").iso)
    }

    @Test
    fun aFilmProfileWithALutIsAStockByItself() {
        val ektar = FilmProfile.parse("""{"style": "film|Kodak Ektar 100", "iso": 100, "film_lut": "ektar.cube"}""")
        val lib = StyleLibrary(BundledStyles.styles, BundledStyles.films + ektar)
        assertEquals("ektar.cube", ModuleStack.build(Recipe(filmStyle = "film|Kodak Ektar 100"), lib).filmLut)
        assertEquals(ektar, FilmProfile.parse(ektar.toJson()))
    }

    @Test
    fun changingTheStockChangesTheGrain() {
        // Shot on ISO 400 film that had to be pushed a stop and a half.
        val shot = Recipe(
            mode = EmulationMode.FULL, filmStyle = "film|Kodak Tri-X 400", grainOffsetEv = -1.5f,
            capture = CaptureInfo(iso = 300, boxIso = 400, filmMarginEv = -1.5f),
        )
        val pushed = ModuleStack.build(shot, library).grain!!
        assertEquals(library.grainFamily(shot.filmStyle)!!.under!!.strength, pushed.strength, 1e-3f)
        val fast = shot.copy(filmStyle = "film|Kodak T-Max P3200")
        assertEquals(library.grainFamily(fast.filmStyle)!!.box.strength, ModuleStack.build(fast, library).grain!!.strength, 1e-3f)
    }

    @Test
    fun halationIsTheStocksUntilItIsChanged() {
        val r = Recipe(filmStyle = "film|CineStill 800T")
        val cine = ModuleStack.build(r, library).halationStrength
        assertTrue(cine > 4 * ModuleStack.build(r.copy(filmStyle = "film|Kodak Gold 200"), library).halationStrength)
        assertEquals(0.05f, ModuleStack.build(r.copy(halationStrength = 0.05f), library).halationStrength, 1e-6f)
    }

    @Test
    fun bundledLensesLoadAndMissingOnesFallBackToTheDefault() {
        val lenses = File("src/main/assets/profiles").listFiles()!!.filter { it.name.endsWith(".lens.json") }
            .map { CameraProfileReader.parseLens(it.readText()) }.sortedBy { it.focalMm }
        assertEquals(listOf(28.0, 50.0, 50.0, 135.0), lenses.map { it.focalMm })
        for (l in lenses) {
            assertTrue(l.name, l.vignettingAt(l.apertureMax) > l.vignettingAt(8.0))
            assertEquals(l.name, 0.0, l.softnessAt(8.0), 1e-9)
        }
        val body = CameraProfileReader.parseBody(File("src/main/assets/profiles/ae1.body.json").readText())
        val profiles = CameraProfiles(listOf(body), lenses, emptyList())
        assertEquals("canon-fd-50-1.8-sc", profiles.lens("a-lens-that-was-deleted").id)
        assertEquals("canon-newfd-135-2.8", profiles.lens("canon-newfd-135-2.8").id)
    }

    @Test
    fun fastLensGlowsOnlyWideOpen() {
        val l = CameraProfileReader.parseLens(File("src/main/assets/profiles/fd50_14_ssc.lens.json").readText())
        assertTrue(l.glowAt(1.4) > 0.3)
        assertEquals(0.0, l.glowAt(2.8), 1e-9)
        assertEquals(listOf(1.0, 1.0, 1.0), l.tint)
    }
}
