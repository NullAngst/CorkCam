package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.GrainBlend
import io.github.nullangst.corkcam.core.emulation.GrainSettings
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.decoders.ExposureV6
import io.github.nullangst.corkcam.core.styles.decoders.GrainV2
import io.github.nullangst.corkcam.core.styles.decoders.Lut3dV3
import io.github.nullangst.corkcam.core.styles.decoders.RgbLevelsV2
import io.github.nullangst.corkcam.core.styles.decoders.SigmoidV3

/** The LUT step's settings, resolved. */
data class LutChoice(val path: String, val colorSpace: Int, val interpolation: Int, val strength: Float)

/** Everything the film and look steps of the pipeline need for one frame. */
class EffectiveLook(
    /** Style modules run in the film color step, in Darktable order (colorequal, colorbalancergb, rgbcurve). */
    val colorModules: List<ResolvedModule>,
    val vignette: ResolvedModule?,
    val exposureEv: Float,
    val exposureBlack: Float,
    val levels: ModuleParams,
    val sigmoid: ModuleParams,
    val lut: LutChoice?,
    val grain: GrainSettings?,
    val halationStrength: Float,
    val halationRadius: Float,
)

/**
 * Builds the effective modules for a frame: the film style's modules, the
 * Basic panel values, and Advanced overrides on top, honoring the mode's layers.
 * In Full mode the color style's own grain is switched off and grain comes from
 * the stock's grain styles, blended by exposure.
 */
object ModuleStack {

    private val colorOps = setOf("colorequal", "colorbalancergb", "rgbcurve")

    fun build(recipe: Recipe, library: StyleLibrary): EffectiveLook {
        val mode = recipe.mode
        val film = if (mode.filmColor) library.get(recipe.filmStyle) else null

        val styleModules = film?.modules ?: emptyList()
        val colorModules = styleModules
            .filter { it.params.operation in colorOps }
            .map { m ->
                val first = styleModules.first { it.params.operation == m.params.operation } === m
                withOverrides(m, recipe, firstOfOp = first)
            }

        val vignette = film?.first("vignette")?.let { withOverrides(it, recipe, true) }

        val styleExposure = film?.first("exposure")?.params
        val exposureEv = recipe.exposureEv + (styleExposure?.f("exposure") ?: 0f)
        val exposureBlack = styleExposure?.f("black") ?: 0f

        val levels = (film?.first("rgblevels")?.params?.copy() ?: RgbLevelsV2.defaults()).also {
            it.set("levels_0_0", recipe.levelsBlack)
            it.set("levels_0_1", recipe.levelsGrey)
            it.set("levels_0_2", recipe.levelsWhite)
            applyOverrides(it, recipe)
        }

        val sigmoid = (film?.first("sigmoid")?.params?.copy() ?: defaultSigmoid(mode.filmColor)).also {
            applyOverrides(it, recipe)
        }

        val lut = when {
            recipe.lutPath.isNotBlank() -> LutChoice(recipe.lutPath, recipe.lutColorSpace, recipe.lutInterpolation, recipe.lutStrength)
            else -> film?.first("lut3d")?.let {
                val p = it.params
                LutChoice(p.s("filepath"), p.i("colorspace"), p.i("interpolation"), it.opacity)
            }?.takeIf { it.path.isNotBlank() }
        }

        val grain = if (!mode.grain) null else resolveGrain(recipe, library, film)?.let { g ->
            GrainSettings(
                recipe.overrides["grain.scale"] ?: g.scale,
                recipe.overrides["grain.strength"] ?: g.strength,
                recipe.overrides["grain.midtones_bias"] ?: g.midtonesBias,
            )
        }

        return EffectiveLook(
            colorModules = colorModules,
            vignette = vignette,
            exposureEv = exposureEv,
            exposureBlack = exposureBlack,
            levels = levels,
            sigmoid = sigmoid,
            lut = lut,
            grain = grain,
            halationStrength = if (mode.filmColor) recipe.halationStrength else 0f,
            halationRadius = recipe.halationRadius,
        )
    }

    private fun resolveGrain(recipe: Recipe, library: StyleLibrary, film: DecodedStyle?): GrainSettings? {
        val familyName = if (film != null) recipe.filmStyle else recipe.grainStyle
        library.grainFamily(familyName)?.let {
            return GrainBlend.settingsFor(it, recipe.grainOffsetEv.toDouble(), recipe.grainPin, recipe.grainAmount)
        }
        // No grain styles for this stock: fall back to a grain module inside the style itself.
        val own = (film ?: library.get(recipe.grainStyle))?.first("grain") ?: return null
        val g = GrainSettings.of(own.params)
        return g.copy(strength = g.strength * recipe.grainAmount)
    }

    fun defaultSigmoid(film: Boolean): ModuleParams = SigmoidV3.defaults().also {
        it.set("middle_grey_contrast", if (film) Constants.FILM_SIGMOID_CONTRAST else Constants.NEUTRAL_SIGMOID_CONTRAST)
        it.set("contrast_skewness", if (film) Constants.FILM_SIGMOID_SKEW else 0f)
        it.set("display_black_target", if (film) Constants.FILM_SIGMOID_BLACK_PCT else Constants.NEUTRAL_SIGMOID_BLACK_PCT)
        it.set("display_white_target", Constants.FILM_SIGMOID_WHITE_PCT)
    }

    private fun withOverrides(m: ResolvedModule, recipe: Recipe, firstOfOp: Boolean): ResolvedModule {
        if (!firstOfOp) return m
        val p = m.params.copy()
        applyOverrides(p, recipe)
        return ResolvedModule(p, m.opacity, m.multiPriority, m.multiName)
    }

    private fun applyOverrides(p: ModuleParams, recipe: Recipe) {
        val prefix = p.operation + "."
        for ((key, value) in recipe.overrides) {
            if (!key.startsWith(prefix)) continue
            val field = p.layout.field(key.removePrefix(prefix)) ?: continue
            p.set(field.name, if (field.type == ParamField.Type.F32) value else value.toInt())
        }
    }

    /** The current look as style entries, for "Save as style". */
    fun toStyleEntries(look: EffectiveLook): List<DtstyleWriter.Entry> {
        val out = mutableListOf<DtstyleWriter.Entry>()
        if (look.exposureEv != 0f || look.exposureBlack != 0f) {
            out += DtstyleWriter.Entry(ExposureV6.defaults().also {
                it.set("exposure", look.exposureEv)
                it.set("black", look.exposureBlack)
            })
        }
        look.colorModules.forEach { out += DtstyleWriter.Entry(it.params, it.opacity) }
        out += DtstyleWriter.Entry(look.levels)
        out += DtstyleWriter.Entry(look.sigmoid)
        look.lut?.let { l ->
            out += DtstyleWriter.Entry(Lut3dV3.defaults().also {
                it.set("filepath", l.path)
                it.set("colorspace", l.colorSpace)
                it.set("interpolation", l.interpolation)
            }, l.strength)
        }
        look.vignette?.let { out += DtstyleWriter.Entry(it.params, it.opacity) }
        look.grain?.let { g ->
            out += DtstyleWriter.Entry(GrainV2.defaults().also {
                it.set("scale", g.scale)
                it.set("strength", g.strength)
                it.set("midtones_bias", g.midtonesBias)
            })
        }
        return out
    }
}
