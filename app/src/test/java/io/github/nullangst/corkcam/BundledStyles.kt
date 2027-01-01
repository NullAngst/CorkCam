package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.emulation.FilmProfile
import io.github.nullangst.corkcam.core.styles.DtStyle
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import io.github.nullangst.corkcam.core.styles.StyleSource
import java.io.File

/** The styles and film profiles the app ships with, read from the source tree. */
object BundledStyles {
    private val files = File("src/main/assets/styles").listFiles()!!.sorted()

    val styles: List<DtStyle> = files.filter { it.name.endsWith(".dtstyle") }.map { f ->
        f.inputStream().use { DtstyleReader.read(it, StyleSource.BUNDLED, f.name) }
    }
    val films: List<FilmProfile> = files.filter { it.name.endsWith(".film.json") }.map { FilmProfile.parse(it.readText()) }
    val library = StyleLibrary(styles, films)
}
