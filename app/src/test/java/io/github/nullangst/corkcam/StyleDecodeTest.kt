package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.styles.BlendParams
import io.github.nullangst.corkcam.core.styles.DtStyle
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.DtstyleWriter
import io.github.nullangst.corkcam.core.styles.FilmSimulation
import io.github.nullangst.corkcam.core.styles.ModuleOrder
import io.github.nullangst.corkcam.core.styles.StyleDecoder
import io.github.nullangst.corkcam.core.styles.StyleSource
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StyleDecodeTest {

    private fun load(name: String): DtStyle =
        File("src/main/assets/styles/$name").inputStream().use {
            DtstyleReader.read(it, StyleSource.BUNDLED, name)
        }

    private val eps = 1e-4f

    @Test
    fun colorStyleMatchesSpecTables() {
        val style = load("Kodak_Gold_200.dtstyle")
        assertEquals("film|Kodak Gold 200", style.fullName)
        assertEquals("film", style.group)
        assertEquals("Kodak Gold 200", style.displayName)

        val decoded = StyleDecoder.decode(style)
        assertTrue(decoded.report.skipped.toString(), decoded.report.skipped.isEmpty())

        val cb = decoded.first("colorbalancergb")!!.params
        assertEquals(0.004f, cb.f("global_Y"), eps)
        assertEquals(0.05f, cb.f("chroma_global"), eps)
        assertEquals(0.15f, cb.f("saturation_global"), eps)
        assertEquals(0.10f, cb.f("vibrance"), eps)
        assertEquals(0.10f, cb.f("contrast"), eps)
        assertEquals(0.025f, cb.f("shadows_C"), eps)
        assertEquals(160f, cb.f("shadows_H"), eps)
        assertEquals(0.03f, cb.f("midtones_C"), eps)
        assertEquals(50f, cb.f("midtones_H"), eps)
        assertEquals(0.07f, cb.f("highlights_C"), eps)
        assertEquals(65f, cb.f("highlights_H"), eps)
        assertEquals(0.20f, cb.f("saturation_shadows"), eps)
        assertEquals(-0.30f, cb.f("saturation_highlights"), eps)
        assertEquals(0.1845f, cb.f("grey_fulcrum"), eps)
        assertEquals(1, cb.i("saturation_formula"))

        val ce = decoded.first("colorequal")!!.params
        val sat = listOf(1.12f, 1.04f, 1.15f, 0.92f, 0.88f, 0.95f, 0.95f, 1.0f)
        val hue = listOf(4f, -2f, -6f, -12f, 0f, -8f, 0f, 0f)
        val bright = listOf(1.0f, 1.05f, 1.06f, 0.92f, 0.95f, 0.90f, 0.95f, 1.0f)
        val nodes = listOf("red", "orange", "yellow", "green", "cyan", "blue", "lavender", "magenta")
        nodes.forEachIndexed { i, n ->
            assertEquals("sat $n", sat[i], ce.f("sat_$n"), eps)
            assertEquals("hue $n", hue[i], ce.f("hue_$n"), eps)
            assertEquals("bright $n", bright[i], ce.f("bright_$n"), eps)
        }
        assertTrue(ce.b("use_filter"))
        assertEquals(1.5f, ce.f("chroma_size"), eps)

        val grain = decoded.first("grain")!!.params
        assertEquals(1000f, grain.f("scale") * 213.2f, 0.1f)
        assertEquals(14f, grain.f("strength"), eps)
        assertEquals(80f, grain.f("midtones_bias"), eps)
    }

    @Test
    fun grainStylesMatchSpecTable() {
        val expected = mapOf(
            "Kodak_Gold_200_Grain.dtstyle" to Triple(1000f, 16f, 80f),
            "Kodak_Gold_200_Grain_Overexposed.dtstyle" to Triple(850f, 11f, 85f),
            "Kodak_Gold_200_Grain_Underexposed.dtstyle" to Triple(1250f, 22f, 70f),
        )
        for ((file, t) in expected) {
            val g = StyleDecoder.decode(load(file)).first("grain")!!.params
            assertEquals(file, t.first, g.f("scale") * 213.2f, 0.1f)
            assertEquals(file, t.second, g.f("strength"), eps)
            assertEquals(file, t.third, g.f("midtones_bias"), eps)
            assertEquals(2, g.i("channel"))
        }
    }

    @Test
    fun everyBundledPluginRoundTripsByteForByte() {
        for (style in BundledStyles.styles) for (plugin in style.plugins) {
            // The film simulation is kept as it was read, never decoded.
            if (plugin.operation != FilmSimulation.OPERATION) {
                val params = ModuleOrder.decode(plugin).getOrThrow()
                assertArrayEquals("${style.fileName} ${plugin.operation}", plugin.opParams, params.layout.encode(params))
            }
            val blend = BlendParams.parse(plugin.blendParams)
            assertEquals(100f, blend.opacity, eps)
            assertTrue(!blend.usesMask)
            assertTrue(blend.isNormalBlend)
        }
    }

    @Test
    fun writerOutputReadsBack() {
        val original = StyleDecoder.decode(load("Kodak_Gold_200.dtstyle"))
        val xml = DtstyleWriter.write(
            "film|Test & Check", "round trip",
            original.modules.map { DtstyleWriter.Entry(it.params, it.opacity) },
        )
        val again = DtstyleReader.read(xml.byteInputStream(), StyleSource.FOLDER, "t.dtstyle")
        assertEquals("film|Test & Check", again.fullName)
        val decoded = StyleDecoder.decode(again)
        assertTrue(decoded.report.skipped.isEmpty())
        assertEquals(original.modules.size, decoded.modules.size)
        assertEquals(0.15f, decoded.first("colorbalancergb")!!.params.f("saturation_global"), eps)
    }

    @Test
    fun unknownAndMaskedPluginsAreReported() {
        val xml = """<?xml version="1.0"?>
            <darktable_style version="1.0"><info><name>x|y</name><description/></info><style>
            <plugin><num>0</num><module>1</module><operation>retouch</operation><op_params>00</op_params><enabled>1</enabled>
            <blendop_params></blendop_params><blendop_version>14</blendop_version><multi_priority>0</multi_priority><multi_name></multi_name></plugin>
            </style></darktable_style>"""
        val d = StyleDecoder.decode(DtstyleReader.read(xml.byteInputStream(), StyleSource.FOLDER, "x.dtstyle"))
        assertEquals(0, d.modules.size)
        assertEquals(1, d.report.skipped.size)
        assertTrue(d.report.skipped[0].contains("not supported"))
    }
}
