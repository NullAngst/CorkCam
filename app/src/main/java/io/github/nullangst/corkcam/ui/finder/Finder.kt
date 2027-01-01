package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors

/** Bigger text than this wouldn't fit on a wheel or a cartridge. */
private const val MAX_FONT_SCALE = 1.15f

/** In dp. A full size cartridge and the longest name that comes with the app need this much. */
private const val NARROW_BUTTON = 124f

/**
 * The camera screen, drawn from [state] alone: the viewfinder of an SLR with
 * the film and the lens as buttons. It knows nothing about the camera, so it
 * can be laid out and pressed in a test.
 *
 * Held sideways, the controls turn and move to where the hands are. The
 * window doesn't rotate, so [viewfinder], the camera's picture, keeps running
 * and only changes place. [panel] covers the controls when it's there.
 */
@Composable
fun Finder(
    state: FinderState,
    actions: FinderActions,
    modifier: Modifier = Modifier,
    panel: (@Composable () -> Unit)? = null,
    viewfinder: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        // A camera's controls are where they are in every language.
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE)),
    ) {
        BoxWithConstraints(modifier.fillMaxSize().background(FinderColors.Black)) {
            val safe = WindowInsets.safeDrawing
            val edges = with(LocalDensity.current) {
                Edges(
                    safe.getLeft(this, LayoutDirection.Ltr).toDp().value, safe.getTop(this).toDp().value,
                    safe.getRight(this, LayoutDirection.Ltr).toDp().value, safe.getBottom(this).toDp().value,
                )
            }
            val width = maxWidth.value
            val height = maxHeight.value
            val turn = state.screenRotation
            val layout =
                if (turn == 0) FinderLayout.upright(width, height, edges, state.aspect)
                else FinderLayout.sideways(height, width, edges.turned(turn), state.aspect, state.tray != null)
            Box(Modifier.area(FinderLayout.onPhone(layout.frame, turn, width, height))) { viewfinder() }
            Box(Modifier.turned(turn)) {
                Controls(layout, state, actions)
                panel?.invoke()
            }
        }
    }
}

@Composable
private fun Controls(l: FinderLayout, s: FinderState, a: FinderActions) {
    val side = l.sideways
    Box(Modifier.fillMaxSize()) {
        ViewfinderMarks(s, a.onFocus, Modifier.area(l.frame))

        // Upright, an open list takes the place of the scale and the wheel.
        if (side || s.tray == null) {
            if (s.reading != null) MeterNeedle(s.reading, side, a.onHoldStop, Modifier.area(l.scale))
            else PhoneReadout(s.phoneReadout, side, Modifier.area(l.scale))
            Wheel(s.wheel, side, a.onWheel, a.onManual, Modifier.area(l.wheel))
        }
        when (s.tray) {
            Tray.FILM -> FilmTray(s, side, a.onFilm, a.onLook, Modifier.area(l.tray))
            Tray.LENS -> LensTray(s, side, a.onLens, a.onLook, Modifier.area(l.tray))
            null -> Unit
        }

        // On a small phone the pictures shrink so the names still fit.
        val narrow = l.film.width < NARROW_BUTTON
        FilmButton(s.film, s.tray == Tray.FILM, side, narrow, { a.onTray(if (s.tray == Tray.FILM) null else Tray.FILM) }, Modifier.area(l.film))
        LensButton(s.lens, s.tray == Tray.LENS, side, narrow, { a.onTray(if (s.tray == Tray.LENS) null else Tray.LENS) }, Modifier.area(l.lens))
        ShutterButton(s.ready, s.shooting, a.onShutter, Modifier.area(l.shutter))
        FilmFrame(s.lastFrame, s.negative, s.waiting, a.onGallery, Modifier.area(l.gallery))

        val focus = TextButtonState("Focus", if (s.focus == null) "Auto" else "Manual", s.focus != null)
        if (side) {
            Row(Modifier.area(l.icons), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                FlashButton(s.flash, a.onFlash)
                TimerButton(s.timerSeconds, a.onTimer)
                SettingsButton(a.onSettings)
            }
            Row(Modifier.area(l.extras), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton(s.compensation, a.onCompensation)
                TextButton(focus, a.onFocusMode)
            }
        } else {
            Row(Modifier.area(l.icons), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                FlashButton(s.flash, a.onFlash)
                TimerButton(s.timerSeconds, a.onTimer)
                TextButton(s.compensation, a.onCompensation)
                TextButton(focus, a.onFocusMode)
                SettingsButton(a.onSettings)
            }
        }
    }
}

/** Without a film camera there's no needle, so this says what the phone is set to. */
@Composable
private fun PhoneReadout(lines: List<String>, vertical: Boolean, modifier: Modifier) {
    if (vertical) {
        Column(modifier, Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            lines.forEach { Text(it, style = FinderText.Scale, color = FinderColors.Cream, maxLines = 1, softWrap = false) }
        }
    } else {
        Row(modifier, Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            lines.forEach { Text(it, style = FinderText.Scale, color = FinderColors.Cream, maxLines = 1) }
        }
    }
}
