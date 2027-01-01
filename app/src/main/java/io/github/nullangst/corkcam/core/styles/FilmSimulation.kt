package io.github.nullangst.corkcam.core.styles

import io.github.nullangst.corkcam.core.emulation.FilmProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Darktable 5.8's spektrafilm module in a style. CorkCam doesn't run the
 * module's spectral model. It draws the stock from a table baked from that
 * same model, so only the module's choice of film is read, and the module
 * itself is kept to write back out.
 */
class FilmSimulation(val plugin: DtPlugin, val film: FilmProfile) {

    companion object {
        const val OPERATION = "spektrafilm"

        /** Finds the film profile for the stock a spektrafilm plugin names, or says why there is none. */
        fun of(plugin: DtPlugin, films: List<FilmProfile>): Result<FilmSimulation> {
            val hash = filmHash(plugin)
            val film = films.firstOrNull { it.filmLut.isNotBlank() && it.spektrafilm.isNotBlank() && nameHash(it.spektrafilm) == hash }
                ?: return Result.failure(
                    IllegalArgumentException("no film profile has a film LUT baked from this stock (see Adding a film stock in the README)")
                )
            return Result.success(FilmSimulation(plugin, film))
        }

        /** The module's parameters start with a hash of the film's name. */
        private fun filmHash(plugin: DtPlugin): Int? =
            if (plugin.opParams.size < 4) null
            else ByteBuffer.wrap(plugin.opParams).order(ByteOrder.LITTLE_ENDIAN).getInt(0)

        /** Darktable's hash of a stock name: 64-bit djb2, folded to 32 bits. */
        internal fun nameHash(name: String): Int {
            var h = 5381L
            for (b in name.toByteArray(Charsets.UTF_8)) h = (h * 33) xor (b.toLong() and 0xff)
            val folded = (h xor (h ushr 32)).toInt()
            return if (folded == 0) 1 else folded
        }
    }
}
