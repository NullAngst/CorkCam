package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.GrainBlend
import io.github.nullangst.corkcam.core.emulation.GrainOffset
import io.github.nullangst.corkcam.core.emulation.GrainSettings
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.decoders.ExposureV6
import io.github.nullangst.corkcam.core.styles.decoders.GrainV2
import io.github.nullangst.corkcam.core.styles.decoders.Lut3dV3
import io.github.nullangst.corkcam.core.styles.decoders.RgbLevelsV1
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
    /** Film simulation table that draws the stock's color and tone in place of [sigmoid]. Empty for none. */
    val filmLut: String,
    /** Darktable's film simulation module, kept for "Save as style". */
    val simulation: DtPlugin?,
    val grain: GrainSettings?,
    val halationStrength: Float,
    val halationRadius: Float,
)

/**
 * Builds the effective modules for a frame: the film style's modules, the
 * Basic panel values, and Advanced overrides on top, honoring the mode's layers.
 * The color style's own grain is always switched off; grain comes from
 * the stock's grain styles, blended by exposure.
 */
object ModuleStack {

    private val colorOps = setOf("colorequal", "colorbalancergb", "rgbcurve")
    private val UNCHANGED = Recipe()

    fun build(recipe: Recipe, library: StyleLibrary): EffectiveLook {
        val mode = recipe.mode
        val film = if (mode.filmColor) library.get(recipe.filmStyle) else null
        val stock = film?.let { library.filmFor(recipe.filmStyle) }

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

        // The Basic panel's levels win over the style's once they have been moved.
        val levels = (film?.first("rgblevels")?.params?.copy() ?: RgbLevelsV1.defaults()).also {
            if (recipe.levelsBlack != UNCHANGED.levelsBlack) it.set("levels_0_0", recipe.levelsBlack)
            if (recipe.levelsGrey != UNCHANGED.levelsGrey) it.set("levels_0_1", recipe.levelsGrey)
            if (recipe.levelsWhite != UNCHANGED.levelsWhite) it.set("levels_0_2", recipe.levelsWhite)
            applyOverrides(it, recipe)
        }

        val sigmoid = (film?.first("sigmoid")?.params?.copy() ?: defaultSigmoid(film != null)).also {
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
            filmLut = stock?.filmLut ?: "",
            simulation = film?.simulation?.plugin,
            grain = grain,
            halationStrength = stock?.let { recipe.halationStrength ?: it.halationStrength } ?: 0f,
            halationRadius = recipe.halationRadius ?: stock?.halationRadius ?: Constants.FILM_HALATION_RADIUS,
        )
    }

    private fun resolveGrain(recipe: Recipe, library: StyleLibrary, film: DecodedStyle?): GrainSettings? {
        val familyName = if (film != null) recipe.filmStyle else recipe.grainStyle
        library.grainFamily(familyName)?.let {
            val offset = GrainOffset.of(recipe, library.filmFor(familyName).iso)
            return GrainBlend.settingsFor(it, offset, recipe.grainPin, recipe.grainAmount)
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

    /** The current look as style entries, for "Save as style". The film simulation goes in separately, as it was read. */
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
        // With a film simulation, Darktable's sigmoid has to be off: both are tone mappers.
        out += DtstyleWriter.Entry(look.sigmoid, enabled = look.filmLut.isEmpty())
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
