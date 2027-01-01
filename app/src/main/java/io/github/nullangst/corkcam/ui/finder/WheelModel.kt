package io.github.nullangst.corkcam.ui.finder

import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.ExposureStops
import kotlin.math.abs

/** What the wheel sets right now. */
enum class WheelKind { SPEED, ISO, COMPENSATION }

/** One step of the wheel: what's written on it, and what a screen reader says. */
data class WheelItem(val label: String, val description: String)

/** The wheel's steps and which one is in the middle. */
data class WheelModel(
    val kind: WheelKind,
    val items: List<WheelItem>,
    val selected: Int,
    /** In Auto: the speed it picked, shown just before A. */
    val picked: String? = null,
    /** The M before that: null when there is no Manual to switch to, true while it's on. */
    val manual: Boolean? = null,
) {
    companion object {
        /** A, then [speeds] fastest first. Any mode that picks the speed by itself stands on A. */
        fun speeds(speeds: List<Double>, mode: ExposureMode, seconds: Double, pickedSeconds: Double?, hasManual: Boolean): WheelModel {
            val sets = mode == ExposureMode.SHUTTER_PRIORITY || mode == ExposureMode.MANUAL
            return WheelModel(
                kind = WheelKind.SPEED,
                items = listOf(WheelItem("A", "Auto")) + speeds.map { WheelItem(ExposureStops.dialMark(it), "Shutter speed ${ExposureStops.speed(it)}") },
                selected = if (sets) 1 + speeds.indexOf(ExposureStops.nearest(speeds, seconds)) else 0,
                picked = pickedSeconds?.takeIf { !sets }?.let(ExposureStops::speed),
                manual = if (hasManual) mode == ExposureMode.MANUAL else null,
            )
        }

        fun isos(iso: Int) = WheelModel(
            kind = WheelKind.ISO,
            items = ExposureStops.ISOS.map { WheelItem("$it", "ISO $it") },
            selected = ExposureStops.ISOS.indices.minBy { abs(ExposureStops.ISOS[it] - iso) },
        )

        fun compensation(ev: Double) = WheelModel(
            kind = WheelKind.COMPENSATION,
            items = ExposureStops.COMPENSATION.map { WheelItem(evMark(it), "Exposure compensation ${evMark(it)} EV") },
            selected = ExposureStops.COMPENSATION.indices.minBy { abs(ExposureStops.COMPENSATION[it] - ev) },
        )

        /** 0, +0.3, -1.7 */
        fun evMark(ev: Double): String = if (abs(ev) < 0.05) "0" else "%+.1f".format(ev)
    }
}
