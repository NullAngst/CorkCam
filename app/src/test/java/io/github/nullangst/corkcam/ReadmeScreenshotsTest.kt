package io.github.nullangst.corkcam

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.MeterScale
import io.github.nullangst.corkcam.core.storage.ThemeChoice
import io.github.nullangst.corkcam.ui.CorkCamTheme
import io.github.nullangst.corkcam.ui.FinderColors
import io.github.nullangst.corkcam.ui.finder.FilmChoice
import io.github.nullangst.corkcam.ui.finder.Finder
import io.github.nullangst.corkcam.ui.finder.FinderActions
import io.github.nullangst.corkcam.ui.finder.FinderState
import io.github.nullangst.corkcam.ui.finder.LensChoice
import io.github.nullangst.corkcam.ui.finder.MeterReading
import io.github.nullangst.corkcam.ui.finder.TextButtonState
import io.github.nullangst.corkcam.ui.finder.Tray
import io.github.nullangst.corkcam.ui.finder.WheelModel
import io.github.nullangst.corkcam.ui.finder.glassShare
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the README's pictures: the real camera screen with a color pattern for
 * the camera to look at. They go to build/reports/readme, and the Update
 * screenshots workflow commits them to docs/screenshots.
 *
 * The patterns in src/test/resources/readme already went through each film's
 * viewfinder colors, because working those out needs a GPU.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h916dp-xhdpi")
class ReadmeScreenshotsTest {

    @get:Rule(order = 0) val activity = object : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }
    @get:Rule(order = 1) val compose = createComposeRule()

    private val library = BundledStyles.library
    private val speeds = listOf(1000, 500, 250, 125, 60, 30, 15, 8, 4, 2).map { 1.0 / it } + listOf(1.0, 2.0)

    /** What the camera sees on [film]. Square, so it fills the frame whichever way the phone is held. */
    private fun pattern(film: String): Bitmap = checkNotNull(patternOrNull(film)) { "no pattern for $film" }

    private fun patternOrNull(film: String): Bitmap? =
        javaClass.getResourceAsStream("/readme/${film.substringAfter('|').replace(' ', '_')}.png")?.use { BitmapFactory.decodeStream(it) }

    private fun state(film: String, lens: String, tray: Tray? = null, fStop: Double, speed: Double) = FinderState(
        films = library.filmStyles.map { FilmChoice(it.style.fullName, library.labelFor(it.style.fullName)) },
        filmId = film,
        // A film without a pattern shows its cartridge, like it does in the app until its preview is ready.
        previews = if (tray != Tray.FILM) emptyMap() else library.filmStyles.map { it.style.fullName }
            .mapNotNull { f -> patternOrNull(f)?.let { f to it.asImageBitmap() } }.toMap(),
        lenses = listOf(28.0 to 2.8, 50.0 to 1.8, 50.0 to 1.4, 135.0 to 2.8).map { (mm, f) ->
            LensChoice("${mm.toInt()} $f", "${mm.toInt()}mm", "f/${MeterScale.mark(f)}", mm, glassShare(mm, f))
        },
        lensId = lens,
        lookName = "All on",
        tray = tray,
        reading = MeterReading(MeterScale(lens.substringAfter(' ').toDouble(), if (lens.startsWith("50")) 16.0 else 22.0), fStop),
        wheel = WheelModel.speeds(speeds, ExposureMode.AUTO, speed, speed, hasManual = true),
        compensation = TextButtonState("Backlight", "+1.5 EV", false),
        splitImage = true,
        lastFrame = pattern(film).asImageBitmap(),
    )

    private fun draw(name: String, s: FinderState, seen: Bitmap) {
        // The camera's picture stays put on the phone, so held sideways the world is turned on it.
        val onPhone = seen.turned(s.screenRotation)
        compose.setContent {
            CorkCamTheme(ThemeChoice.OLED) {
                // Room for the status bar and the gesture bar, as on a phone.
                Box(Modifier.background(FinderColors.Black).padding(top = 30.dp, bottom = 14.dp)) {
                    Finder(s, FinderActions()) {
                        Image(onPhone.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        compose.waitForIdle()
        val screen = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val file = File("build/reports/readme").apply { mkdirs() }.resolve("$name.png")
        file.outputStream().use { inPhone(screen.turned(-s.screenRotation)).compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("$file is empty", file.length() > 10_000)
    }

    private fun Bitmap.turned(degrees: Int): Bitmap =
        if (degrees == 0) this else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    /** A plain phone around the screen, so its black edges show on a dark page too. */
    private fun inPhone(screen: Bitmap): Bitmap {
        val rim = 20f
        val corner = 76f
        val out = Bitmap.createBitmap(screen.width + 2 * rim.toInt(), screen.height + 2 * rim.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val body = RectF(0f, 0f, out.width.toFloat(), out.height.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF7A6F62.toInt()
        c.drawRoundRect(body, corner + rim, corner + rim, p)
        p.color = 0xFF2B2622.toInt()
        body.inset(3f, 3f)
        c.drawRoundRect(body, corner + rim - 3, corner + rim - 3, p)
        body.inset(rim - 3, rim - 3)
        c.clipPath(Path().apply { addRoundRect(body, corner, corner, Path.Direction.CW) })
        c.drawBitmap(screen, rim, rim, null)
        return out
    }

    @Test fun readyToShoot() = draw("camera", state("film|Kodak Gold 200", "50 1.8", fStop = 4.0, speed = 1.0 / 500), pattern("film|Kodak Gold 200"))

    @Test fun filmList() = draw("films", state("film|CineStill 800T", "50 1.4", Tray.FILM, fStop = 8.0, speed = 1.0 / 1000), pattern("film|CineStill 800T"))

    @Test fun lensList() = draw("lenses", state("film|Kodak Tri-X 400", "28 2.8", Tray.LENS, fStop = 8.0, speed = 1.0 / 500), pattern("film|Kodak Tri-X 400 28mm"))

    @Test fun sideways() {
        val film = "film|Kodak Portra 400"
        draw(
            "sideways",
            state(film, "50 1.4", fStop = 5.6, speed = 1.0 / 250).copy(
                screenRotation = 90,
                wheel = WheelModel.speeds(speeds, ExposureMode.MANUAL, 1.0 / 250, null, hasManual = true),
                compensation = TextButtonState("ISO", "400", false),
                negative = pattern(film).asImageBitmap(),
            ),
            pattern(film),
        )
    }
}
