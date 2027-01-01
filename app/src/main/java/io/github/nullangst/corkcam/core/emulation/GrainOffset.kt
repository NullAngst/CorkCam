package io.github.nullangst.corkcam.core.emulation

import io.github.nullangst.corkcam.core.storage.Recipe

/**
 * Where a frame's exposure lands on a film, in stops, for the grain. Worked
 * out again from the light at capture, so changing the stock in the editor
 * gives the grain that stock would have had: a frame that had to be pushed
 * two stops on ISO 200 film needs no push on ISO 800.
 */
object GrainOffset {

    fun of(recipe: Recipe, boxIso: Int): Double {
        val c = recipe.capture
        // Imports and frames without exposure facts keep the offset they were written with.
        if (c.boxIso <= 0) return recipe.grainOffsetEv.toDouble()
        val margin = c.filmMarginEv + ExposureSolver.log2(boxIso.toDouble() / c.boxIso)
        return ExposureSolver.grainOffset(c.filmMeterOffsetEv.toDouble(), margin)
    }
}
