package io.github.nullangst.corkcam.core.emulation

/**
 * What a film cartridge on the camera screen says: [name] and [box] in two
 * short lines, and the color of its label as 0xAARRGGBB. `Kodak Tri-X 400` is
 * Tri-X over 400, since the maker's name doesn't fit and isn't needed.
 */
data class FilmLabel(val name: String, val box: String, val color: Int) {

    companion object {
        private val MAKERS = setOf("adox", "agfa", "agfaphoto", "ferrania", "foma", "fuji", "fujifilm", "ilford", "kodak", "konica", "lomography", "orwo", "rollei")

        /** Label colors for stocks whose film profile doesn't name one. */
        private val COLORS = listOf(0xFFB5654A, 0xFF6E8B5B, 0xFF5B7FA6, 0xFF9A7AA0, 0xFFC2A14D, 0xFF4F9A8C).map { it.toInt() }

        /** [stock] is the style's name without its group, such as `Kodak Gold 200`. */
        fun of(stock: String, film: FilmProfile): FilmLabel {
            val words = stock.split(' ').filter { it.isNotBlank() }
            val box = words.lastOrNull { w -> w.filter(Char::isDigit).toIntOrNull() in FilmProfile.FILM_SPEEDS }
            val rest = if (box == null) words else words.toMutableList().apply { removeAt(lastIndexOf(box)) }
            val name = if (rest.size > 1 && rest.first().lowercase() in MAKERS) rest.drop(1) else rest
            return FilmLabel(
                name = name.joinToString(" ").ifEmpty { stock },
                box = box ?: "ISO ${film.iso}",
                color = film.color ?: COLORS[Math.floorMod(stock.hashCode(), COLORS.size)],
            )
        }
    }
}
