package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.styles.ResolvedModule

/** Steps 11 and 12: runs one film style module, dispatching on its operation. */
object FilmColor {

    fun run(input: GlTexture, module: ResolvedModule): GlTexture = when (module.params.operation) {
        "colorequal" -> ColorEqualStep.run(input, module.params, module.opacity)
        "colorbalancergb" -> ColorBalanceRgbStep.run(input, module.params, module.opacity)
        "rgbcurve" -> RgbCurveStep.run(input, module.params, module.opacity)
        else -> throw IllegalArgumentException("${module.params.operation} is not a film color module")
    }
}
