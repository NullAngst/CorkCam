package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.ui.finder.Area
import io.github.nullangst.corkcam.ui.finder.Edges
import io.github.nullangst.corkcam.ui.finder.FinderLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The camera screen has to fit every phone it runs on, both ways up. */
class FinderLayoutTest {

    /** Width, height, status bar or cutout, gesture or button bar. */
    private val phones = mapOf(
        "Pixel 11 Pro XL" to listOf(448f, 997f, 52f, 24f),
        "Pixel 10a" to listOf(411f, 923f, 40f, 24f),
        "mockup" to listOf(412f, 916f, 36f, 24f),
        "with a button bar" to listOf(411f, 891f, 36f, 48f),
        "larger display size" to listOf(360f, 800f, 36f, 24f),
        "small and squat" to listOf(360f, 720f, 24f, 24f),
    )

    private fun overlap(a: Area, b: Area) =
        a.left < b.right - 0.01f && b.left < a.right - 0.01f && a.top < b.bottom - 0.01f && b.top < a.bottom - 0.01f

    private fun check(name: String, l: FinderLayout, width: Float, height: Float, edges: Edges, tray: Boolean) {
        val parts = buildMap {
            put("frame", l.frame)
            put("film", l.film)
            put("lens", l.lens)
            put("shutter", l.shutter)
            put("gallery", l.gallery)
            put("icons", l.icons)
            if (l.sideways) put("extras", l.extras)
            if (l.sideways || !tray) { put("scale", l.scale); put("wheel", l.wheel) }
            if (tray) put("tray", l.tray)
        }.toList()
        for ((n, a) in parts) {
            assertTrue("$name: $n has no size: $a", a.width > 40 && a.height > 40)
            // The wheel and the upright tray run to the screen's sides on purpose.
            val side = if (!l.sideways && (n == "wheel" || n == "tray")) 0f else 1f
            assertTrue("$name: $n is off the screen: $a", a.left >= edges.left * side - 0.01f && a.right <= width - edges.right * side + 0.01f)
            assertTrue("$name: $n is off the screen: $a", a.top >= edges.top - 0.01f && a.bottom <= height - edges.bottom + 0.01f)
        }
        for (i in parts.indices) for (j in i + 1 until parts.size) {
            assertTrue("$name: ${parts[i]} overlaps ${parts[j]}", !overlap(parts[i].second, parts[j].second))
        }
    }

    @Test fun nothingOverlapsOnAnyPhone() {
        for ((name, p) in phones) {
            val (w, h, cutout, bar) = p
            for (aspect in listOf(1.5f, 4f / 3f)) for (tray in listOf(false, true)) {
                val up = Edges(top = cutout, bottom = bar)
                check("$name upright", FinderLayout.upright(w, h, up, aspect), w, h, up, tray)
                for (turn in listOf(90, 270)) {
                    val e = up.turned(turn)
                    check("$name sideways $turn", FinderLayout.sideways(h, w, e, aspect, tray), h, w, e, tray)
                }
            }
        }
    }

    @Test fun frameHasTheFilmsShapeAndIsTheBiggestThing() {
        for ((name, p) in phones) {
            val (w, h, cutout, bar) = p
            val up = FinderLayout.upright(w, h, Edges(top = cutout, bottom = bar), 1.5f)
            assertEquals(name, 1.5f, up.frame.height / up.frame.width, 0.001f)
            val side = FinderLayout.sideways(h, w, Edges(left = cutout, right = bar), 1.5f, false)
            assertEquals(name, 1.5f, side.frame.width / side.frame.height, 0.001f)
            assertTrue("$name: sideways frame ${side.frame}", side.frame.width > 0.42f * h)
        }
        val xl = phones.getValue("Pixel 11 Pro XL")
        val f = FinderLayout.upright(xl[0], xl[1], Edges(top = xl[2], bottom = xl[3]), 1.5f).frame
        assertTrue("the picture should nearly fill the width: $f", f.width > 0.9f * xl[0])
    }

    @Test fun theCamerasPictureLandsUnderTheTurnedFrame() {
        // Phone's top to the left: the layout's left edge is the phone's top.
        val a = Area(100f, 20f, 300f, 200f)
        assertEquals(Area(412f - 220f, 100f, 200f, 300f), FinderLayout.onPhone(a, 90, 412f, 916f))
        assertEquals(Area(20f, 916f - 400f, 200f, 300f), FinderLayout.onPhone(a, 270, 412f, 916f))
        assertEquals(a, FinderLayout.onPhone(a, 0, 412f, 916f))
        // And the phone's cutout is at the left that way round, at the right the other way.
        val e = Edges(top = 40f, bottom = 24f)
        assertEquals(Edges(left = 40f, right = 24f), e.turned(90))
        assertEquals(Edges(left = 24f, right = 40f), e.turned(270))
    }

    @Test fun anOpenListShrinksTheSidewaysFrameInsteadOfCoveringIt() {
        val e = Edges(left = 36f, right = 24f)
        val closed = FinderLayout.sideways(916f, 412f, e, 1.5f, false)
        val open = FinderLayout.sideways(916f, 412f, e, 1.5f, true)
        assertTrue(open.frame.width < closed.frame.width && open.tray.right <= open.frame.left)
        assertEquals("the needle still touches it", closed.frame.right, open.frame.right, 0f)
        assertEquals(closed.shutter, open.shutter)
    }
}
