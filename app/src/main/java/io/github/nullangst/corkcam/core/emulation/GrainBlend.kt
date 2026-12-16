package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.styles.ModuleParams

/** Darktable grain settings: scale as stored, strength and midtones bias in percent. */
data class GrainSettings(val scale: Float, val strength: Float, val midtonesBias: Float) {
    val coarseness: Float get() = scale * Constants.DARKTABLE_GRAIN_SCALE_FACTOR

    companion object {
        fun of(p: ModuleParams) = GrainSettings(p.f("scale"), p.f("strength"), p.f("midtones_bias"))
    }
}

/** The grain styles of one film stock: box speed, and optional over and under variants. */
data class GrainFamily(val box: GrainSettings, val over: GrainSettings?, val under: GrainSettings?)

/**
 * Picks grain for a frame. In Auto, coarseness, strength and midtones bias
 * blend linearly from the underexposed style at -1 EV, through box speed at 0,
 * to the overexposed style at +1 EV, and hold past that.
 */
object GrainBlend {

    fun settingsFor(family: GrainFamily, offsetEv: Double, pin: GrainPin, amount: Float = 1f): GrainSettings {
        val base = when (pin) {
            GrainPin.BOX -> family.box
            GrainPin.OVER -> family.over ?: family.box
            GrainPin.UNDER -> family.under ?: family.box
            GrainPin.AUTO -> {
                val t = (offsetEv / Constants.GRAIN_BLEND_RANGE_EV).coerceIn(-1.0, 1.0).toFloat()
                if (t >= 0f) lerp(family.box, family.over ?: family.box, t)
                else lerp(family.box, family.under ?: family.box, -t)
            }
        }
        return base.copy(strength = base.strength * amount)
    }

    private fun lerp(a: GrainSettings, b: GrainSettings, t: Float) = GrainSettings(
        a.scale + (b.scale - a.scale) * t,
        a.strength + (b.strength - a.strength) * t,
        a.midtonesBias + (b.midtonesBias - a.midtonesBias) * t,
    )
}
