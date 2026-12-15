package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.GrainFamily
import io.github.nullangst.corkcam.core.emulation.GrainSettings

/**
 * All known styles, bundled and from the profile folder. A folder style with
 * the same full name as a bundled one replaces it.
 */
class StyleLibrary(styles: List<DtStyle>) {

    val all: List<DecodedStyle>

    init {
        val byName = LinkedHashMap<String, DtStyle>()
        styles.filter { it.source == StyleSource.BUNDLED }.forEach { byName[it.fullName] = it }
        styles.filter { it.source == StyleSource.FOLDER }.forEach { byName[it.fullName] = it }
        all = byName.values.map { StyleDecoder.decode(it) }.sortedBy { it.style.fullName.lowercase() }
    }

    fun get(fullName: String): DecodedStyle? = all.firstOrNull { it.style.fullName == fullName }

    /** Styles that are film looks, not grain-only variants. */
    val filmStyles: List<DecodedStyle> get() = all.filterNot { isGrainStyle(it.style.fullName) }

    /** Grain-only styles, for the Grain only mode picker. */
    val grainStyles: List<DecodedStyle> get() = all.filter { it.style.fullName.endsWith(Constants.GRAIN_STYLE_SUFFIX) }

    /**
     * The grain family for a film style name ("film|Kodak Gold 200") or a grain
     * style name ("film|Kodak Gold 200 grain"): the box, over and under styles.
     */
    fun grainFamily(name: String): GrainFamily? {
        val base = name.removeSuffix(Constants.GRAIN_STYLE_SUFFIX)
        val box = grainOf(base + Constants.GRAIN_STYLE_SUFFIX) ?: return null
        return GrainFamily(box, grainOf(base + Constants.GRAIN_OVER_SUFFIX), grainOf(base + Constants.GRAIN_UNDER_SUFFIX))
    }

    private fun grainOf(fullName: String): GrainSettings? =
        get(fullName)?.first("grain")?.let { GrainSettings.of(it.params) }

    companion object {
        fun isGrainStyle(name: String) =
            name.endsWith(Constants.GRAIN_STYLE_SUFFIX) ||
                name.endsWith(Constants.GRAIN_OVER_SUFFIX) ||
                name.endsWith(Constants.GRAIN_UNDER_SUFFIX)
    }
}
