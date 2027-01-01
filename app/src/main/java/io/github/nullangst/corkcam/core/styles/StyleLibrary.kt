package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.FilmLabel
import io.github.nullangst.corkcam.core.emulation.FilmProfile
import io.github.nullangst.corkcam.core.emulation.GrainFamily
import io.github.nullangst.corkcam.core.emulation.GrainSettings

/**
 * All known styles and film profiles, bundled and from the profile folder. A
 * folder style with the same full name as a bundled one replaces it, and so
 * does a folder film profile for the same style: [films] lists bundled ones
 * first. A film profile with a film LUT is a stock by itself, with or without
 * a style.
 */
class StyleLibrary(styles: List<DtStyle>, films: List<FilmProfile> = emptyList()) {

    private val filmByStyle: Map<String, FilmProfile> = films.associateBy { it.style }

    val all: List<DecodedStyle>

    init {
        val byName = LinkedHashMap<String, DtStyle>()
        styles.filter { it.source == StyleSource.BUNDLED }.forEach { byName[it.fullName] = it }
        styles.filter { it.source == StyleSource.FOLDER }.forEach { byName[it.fullName] = it }
        for (f in filmByStyle.values) {
            if (f.filmLut.isNotBlank() && f.style !in byName) {
                byName[f.style] = DtStyle(f.style, "", emptyList(), StyleSource.FOLDER, "")
            }
        }
        val known = filmByStyle.values.toList()
        all = byName.values.map { StyleDecoder.decode(it, known) }.sortedBy { it.style.fullName.lowercase() }
    }

    fun get(fullName: String): DecodedStyle? = all.firstOrNull { it.style.fullName == fullName }

    /**
     * The film profile for a film or grain style: its own, else the one whose
     * film simulation it uses, else what its name says.
     */
    fun filmFor(styleName: String): FilmProfile {
        val name = stockOf(styleName)
        return filmByStyle[name] ?: get(name)?.simulation?.film ?: FilmProfile.fromName(name)
    }

    /** What the camera screen's cartridge says for a film or grain style. */
    fun labelFor(styleName: String): FilmLabel =
        FilmLabel.of(stockOf(styleName).substringAfterLast('|'), filmFor(styleName))

    /** Styles that are film looks, not grain-only variants. */
    val filmStyles: List<DecodedStyle> get() = all.filterNot { isGrainStyle(it.style.fullName) }

    /** Grain-only styles, for the Grain mode picker. */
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
        private val GRAIN_SUFFIXES = listOf(Constants.GRAIN_STYLE_SUFFIX, Constants.GRAIN_OVER_SUFFIX, Constants.GRAIN_UNDER_SUFFIX)

        fun isGrainStyle(name: String) = GRAIN_SUFFIXES.any { name.endsWith(it) }

        /** `film|Kodak Gold 200 grain` belongs to `film|Kodak Gold 200`. */
        private fun stockOf(name: String) = name.removeSuffix(GRAIN_SUFFIXES.firstOrNull { name.endsWith(it) } ?: "")
    }
}
