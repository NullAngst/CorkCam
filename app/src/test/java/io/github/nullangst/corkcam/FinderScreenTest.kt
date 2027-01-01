package io.github.nullangst.corkcam

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.MeterScale
import io.github.nullangst.corkcam.ui.CorkCamTheme
import io.github.nullangst.corkcam.ui.FinderColors
import io.github.nullangst.corkcam.ui.finder.Area
import io.github.nullangst.corkcam.ui.finder.Edges
import io.github.nullangst.corkcam.ui.finder.FilmChoice
import io.github.nullangst.corkcam.ui.finder.Finder
import io.github.nullangst.corkcam.ui.finder.FinderActions
import io.github.nullangst.corkcam.ui.finder.FinderLayout
import io.github.nullangst.corkcam.ui.finder.FinderState
import io.github.nullangst.corkcam.ui.finder.LensChoice
import io.github.nullangst.corkcam.ui.finder.MeterReading
import io.github.nullangst.corkcam.ui.finder.TextButtonState
import io.github.nullangst.corkcam.ui.finder.Tray
import io.github.nullangst.corkcam.ui.finder.WheelModel
import io.github.nullangst.corkcam.ui.finder.focusLabel
import io.github.nullangst.corkcam.ui.finder.glassShare
import io.github.nullangst.corkcam.ui.finder.lensLines
import io.github.nullangst.corkcam.core.storage.ThemeChoice
import io.github.nullangst.corkcam.ui.leanFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

private const val WIDTH = 412
private const val HEIGHT = 916

/**
 * Draws the real camera screen with real fonts and presses its buttons,
 * upright and both ways sideways. Pictures of it go to build/reports/finder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w${WIDTH}dp-h${HEIGHT}dp-xhdpi")
class FinderScreenTest {

    /** The empty activity Compose tests run in. Declaring it here keeps it out of the app's manifest. */
    @get:Rule(order = 0) val activity = object : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }
    @get:Rule(order = 1) val compose = createComposeRule()

    private val library = BundledStyles.library
    private val speeds = listOf(1000, 500, 250, 125, 60, 30, 15, 8, 4, 2).map { 1.0 / it } + listOf(1.0, 2.0)
    private val pressed = mutableListOf<String>()

    private fun state(rotation: Int = 0, tray: Tray? = null, film: String = "film|CineStill 800T") = FinderState(
        screenRotation = rotation,
        films = library.filmStyles.map { FilmChoice(it.style.fullName, library.labelFor(it.style.fullName)) },
        filmId = film,
        lenses = listOf(28.0 to 2.8, 50.0 to 1.8, 50.0 to 1.4, 135.0 to 2.8).map { (mm, f) ->
            LensChoice("$mm/$f", "${mm.toInt()}mm", "f/${MeterScale.mark(f)}", mm, glassShare(mm, f))
        },
        lensId = "50.0/1.8",
        lookName = "All on",
        tray = tray,
        reading = MeterReading(MeterScale(1.8, 16.0), 4.0),
        wheel = WheelModel.speeds(speeds, ExposureMode.AUTO, 1.0 / 125, 1.0 / 500, hasManual = true),
        compensation = TextButtonState("Backlight", "+1.5 EV", false),
        splitImage = true,
    )

    private var shown by mutableStateOf(state())

    private fun show(s: FinderState) {
        shown = s
        compose.setContent {
            CorkCamTheme(ThemeChoice.OLED) {
                Finder(
                    shown,
                    FinderActions(
                        onShutter = { pressed += "shutter" }, onGallery = { pressed += "gallery" }, onSettings = { pressed += "settings" },
                        onFlash = { pressed += "flash" }, onTimer = { pressed += "timer" },
                        onTray = { pressed += "tray $it"; shown = shown.copy(tray = it) },
                        onFilm = { pressed += it; shown = shown.copy(filmId = it) },
                        onLens = { pressed += it; shown = shown.copy(lensId = it) },
                        onLook = { pressed += "look" },
                        onWheel = { shown = shown.copy(wheel = shown.wheel.copy(selected = it, picked = null)); pressed += "wheel ${shown.wheel.items[it].label}" },
                        onManual = { pressed += "manual" }, onHoldStop = { pressed += "hold $it" },
                        onCompensation = { pressed += "compensation" }, onFocusMode = { pressed += "focus" },
                        onFocus = { shown = shown.copy(focus = it) },
                    ),
                ) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF6D8FB8), Color(0xFFC9B48A), Color(0xFF5A5248))))) }
            }
        }
        compose.waitForIdle()
    }

    private fun press(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    private val buttons = listOf(
        "Shutter" to "shutter", "Gallery" to "gallery", "Settings" to "settings", "Flash off" to "flash", "Self-timer off" to "timer",
        "Backlight +1.5 EV" to "compensation", "Focus Auto" to "focus", "Switch to Manual" to "manual", "Shutter speed 1/1000" to "wheel 1000",
    )

    private fun layout(rotation: Int, tray: Boolean = false) =
        if (rotation == 0) FinderLayout.upright(WIDTH.toFloat(), HEIGHT.toFloat(), Edges(), 1.5f)
        else FinderLayout.sideways(HEIGHT.toFloat(), WIDTH.toFloat(), Edges(), 1.5f, tray)

    private fun onPhone(a: Area, rotation: Int) = FinderLayout.onPhone(a, rotation, WIDTH.toFloat(), HEIGHT.toFloat())

    /** The screen as pixels, also saved for looking at. */
    private fun picture(name: String): Bitmap {
        val b = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        File("build/reports/finder").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    private fun assertColor(what: String, expected: Color, b: Bitmap, x: Float, y: Float) {
        val scale = b.width / WIDTH.toFloat()
        val p = b.getPixel((x * scale).toInt(), (y * scale).toInt())
        val e = expected.toArgb()
        val far = listOf(16, 8, 0).maxOf { abs((p shr it and 0xff) - (e shr it and 0xff)) }
        assertTrue("$what at $x, $y is %06X, not %06X".format(p and 0xffffff, e and 0xffffff), far < 12)
    }

    private fun textFits() {
        val texts = compose.onAllNodes(SemanticsMatcher("has text") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }, useUnmergedTree = true).fetchSemanticsNodes()
        val cut = texts.mapNotNull { n ->
            val r = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
            val t = r.firstOrNull() ?: return@mapNotNull null
            // Not hasVisualOverflow: that compares against the room there was, so short labels count as cut off.
            val needs = t.multiParagraph.maxIntrinsicWidth
            val room = t.layoutInput.constraints.maxWidth
            val tooWide = t.layoutInput.maxLines == 1 && needs > room + 1
            val tooTall = t.multiParagraph.height > t.size.height + 1
            if (tooWide || tooTall) "'${t.layoutInput.text}' needs $needs x ${t.multiParagraph.height} px, has $room x ${t.size.height}" else null
        }
        assertEquals("text that doesn't fit", emptyList<String>(), cut)
        assertTrue("only ${texts.size} texts on the screen", texts.size > 8)
    }

    private fun everyButtonWorks(rotation: Int) {
        show(state(rotation))
        textFits()
        for ((description, action) in buttons) {
            pressed.clear()
            press(description)
            assertEquals("$description, turned $rotation", listOf(action), pressed)
        }
        // Nothing you press is too small to hit.
        for (n in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
            val b = n.size
            val density = n.layoutInfo.density.density
            assertTrue("${n.config} is ${b.width / density} by ${b.height / density} dp", b.width >= 44 * density && b.height >= 44 * density)
        }
    }

    @Test fun everyButtonWorksUpright() = everyButtonWorks(0)
    @Test fun everyButtonWorksWithTheTopToTheLeft() = everyButtonWorks(90)
    @Test fun everyButtonWorksWithTheTopToTheRight() = everyButtonWorks(270)

    private fun looksRight(rotation: Int, name: String) {
        show(state(rotation))
        val b = picture(name)
        val l = layout(rotation)
        fun at(a: Area, x: Float, y: Float) = onPhone(Area(a.left + x, a.top + y, 0f, 0f), rotation).let { it.left to it.top }
        fun check(what: String, color: Color, a: Area, x: Float, y: Float) = at(a, x, y).let { (px, py) -> assertColor("$name: $what", color, b, px, py) }
        check("shutter", FinderColors.Cream, l.shutter, 45f, 45f)
        check("the gap in the shutter's ring", FinderColors.Black, l.shutter, 45f, 5f)
        // Just inside the copper window, beside the A.
        if (rotation == 0) check("wheel", FinderColors.Copper, l.wheel, l.wheel.width / 2 - 27f, 24f)
        else check("wheel", FinderColors.Copper, l.wheel, 6f, l.wheel.height / 2)
        check("wheel's background", FinderColors.Strip, l.wheel, if (rotation == 0) 4f else 4f, if (rotation == 0) 24f else 4f)
        // CineStill's teal label on the cartridge: 46 by 56, at the button's left upright and centered sideways.
        if (rotation == 0) check("cartridge", Color(0xFF3E8C93), l.film, 18f, (72f - 56f) / 2 + 20f)
        else check("cartridge", Color(0xFF3E8C93), l.film, (76f - 46f) / 2 + 18f, 20f)
        // The red ends of the scale: too bright is right, or up.
        check("red at the scale's start", FinderColors.Red, l.scale, 3f, 3f)
        // The camera's picture reaches the frame's corners and nothing beyond.
        check("outside the frame", FinderColors.Black, l.frame, l.frame.width / 2, if (rotation == 0) -3f else l.frame.height + 3f)
        val f = onPhone(l.frame, rotation)
        assertColor("$name: top of the picture", Color(0xFF6D8FB8), b, f.left + 3, f.top + 3)
        assertColor("$name: bottom of the picture", Color(0xFF5A5248), b, f.right - 3, f.bottom - 3)
    }

    @Test fun looksRightUpright() = looksRight(0, "upright")
    @Test fun looksRightWithTheTopToTheLeft() = looksRight(90, "sideways-90")
    @Test fun looksRightWithTheTopToTheRight() = looksRight(270, "sideways-270")

    /** The app caps the text's size on this screen, and everything has to fit at the cap. */
    private fun bigTextFits() {
        RuntimeEnvironment.setFontScale(1.5f)
        show(state())
        for (rotation in listOf(0, 90)) for (tray in listOf(null, Tray.FILM, Tray.LENS)) for (look in listOf("All on", "Grain only")) {
            shown = state(rotation, tray).copy(lookName = look, lensId = "135.0/2.8")
            compose.waitForIdle()
            textFits()
        }
    }

    @Test fun biggerTextFits() = bigTextFits()
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi") fun biggerTextFitsOnASmallPhone() = bigTextFits()

    private fun trays(rotation: Int) {
        show(state(rotation))
        press("Film: CineStill 800T")
        textFits()
        picture("films-$rotation")
        press("Gold 200")
        compose.onNodeWithContentDescription("Gold 200").assertIsSelected()
        press("Film: Gold 200")
        press("Lens: 50mm f/1.8")
        textFits()
        picture("lenses-$rotation")
        press("135mm f/2.8")
        press("Look mode: All on. All look options")
        press("Lens: 135mm f/2.8")
        assertEquals(listOf("tray FILM", "film|Kodak Gold 200", "tray null", "tray LENS", "135.0/2.8", "look", "tray null"), pressed)
        compose.onNodeWithContentDescription("Auto").assertExists()
    }

    @Test fun listsOpenPickAndCloseUpright() = trays(0)
    @Test fun listsOpenPickAndCloseSideways() = trays(90)

    /** A finger on the middle of the wheel, moving by [x] and [y] dp on the phone's own screen. */
    private fun drag(rotation: Int, x: Float, y: Float) {
        val w = onPhone(layout(rotation).wheel, rotation)
        compose.onRoot().performTouchInput {
            val from = Offset((w.left + w.width / 2).dp.toPx(), (w.top + w.height / 2).dp.toPx())
            swipe(from, from + Offset(x.dp.toPx(), y.dp.toPx()), 400)
        }
    }

    @Test fun theWheelFollowsAFinger() {
        show(state())
        // Two steps of 64 dp to the left, past 1000 to 500.
        drag(0, -135f, 0f)
        compose.waitForIdle()
        assertEquals(listOf("wheel 1000", "wheel 500"), pressed.distinct())
        compose.onNodeWithContentDescription("Shutter speed 1/500").assertIsSelected()
    }

    @Test fun theSidewaysWheelGoesUpAndDown() {
        show(state(90))
        // With the top of the phone to the left, up is toward the phone's right edge. Two steps of 44 dp.
        drag(90, 95f, 0f)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Shutter speed 1/500").assertIsSelected()
    }

    @Test fun manualFocusTurnsLikeARing() {
        show(state().copy(focus = 2f))
        picture("focus")
        compose.onNodeWithContentDescription("Focus distance").performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        assertEquals(4f, shown.focus)
        compose.onNodeWithContentDescription("Focus distance").performTouchInput { swipe(center, center - Offset(90.dp.toPx(), 0f), 400) }
        compose.waitForIdle()
        // A diopter is 90 dp, less the bit a drag needs to start.
        assertEquals(5f, shown.focus!!, 0.3f)
        assertEquals(listOf("∞", "5 m", "1.2 m", "45 cm", "10 cm"), listOf(0f, 0.2f, 0.85f, 2.2f, 10f).map(::focusLabel))
    }

    @Test fun messagesAndWarningsShow() {
        show(state(90).copy(reading = MeterReading(MeterScale(1.8, 16.0), 1.8, outside = -1), notes = listOf("Stack 4"), messages = listOf("Storage folder unavailable, pick it again in Settings"), debug = "Debug, 50 MP", waiting = 3, countdown = 2, timerSeconds = 2))
        for (t in listOf("Too dark", "Stack 4", "Debug, 50 MP")) compose.onNodeWithText(t).assertExists()
        compose.onNodeWithContentDescription("Gallery, 3 processing").assertExists()
        compose.onNodeWithContentDescription("The meter reads f/1.8, too dark for this lens").assertExists()
        picture("messages")
    }

    @Test fun apertureStopsCanBeHeldOnlyWhenTheCameraCan() {
        show(state())
        fun tap() = compose.onNodeWithContentDescription("The meter reads f/4").performTouchInput { click(center) }
        tap()
        assertTrue(pressed.isEmpty())
        shown = shown.copy(reading = shown.reading!!.copy(canHold = true))
        compose.waitForIdle()
        tap()
        assertEquals("the middle of 1.8 to 16", listOf("hold 5.6"), pressed)
    }

    @Test fun withoutACameraThePhonesSettingsReplaceTheNeedle() {
        show(state().copy(reading = null, phoneReadout = listOf("1/250", "ISO 145"), aspect = 4f / 3f))
        compose.onNodeWithText("ISO 145").assertExists()
        assertEquals(0, compose.onAllNodesWithContentDescription("The meter reads", substring = true).fetchSemanticsNodes().size)
        picture("phone")
    }

    @Test fun lensLinesShowLongerLenses() {
        val lines = lensLines(state().copy(lensId = "28.0/2.8"))
        assertEquals(listOf("50mm", "135mm"), lines.map { it.label })
        assertEquals(0.56f, lines[0].share, 0.001f)
        assertEquals(listOf("135mm"), lensLines(state()).map { it.label })
        assertTrue(lensLines(state().copy(lensId = "135.0/2.8")).isEmpty())
    }

    @Test fun theLevelLineStaysLevel() {
        // Leaning counterclockwise, the line turns clockwise to stay level. Each way of holding the phone has its own zero.
        assertEquals(10f, leanFrom(10f, 0), 0f)
        assertEquals(0f, leanFrom(90f, 90), 0f)
        assertEquals(-5f, leanFrom(85f, 90), 0f)
        assertEquals(5f, leanFrom(-85f, 270), 0f)
    }
}
