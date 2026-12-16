package io.github.nullangst.corkcam.core.styles

/** One `<plugin>` of a `.dtstyle` file, still undecoded. */
class DtPlugin(
    val num: Int,
    val operation: String,
    val version: Int,
    val opParams: ByteArray,
    val enabled: Boolean,
    val blendParams: ByteArray,
    val blendVersion: Int,
    val multiPriority: Int,
    val multiName: String,
)

/** Where a style came from. Bundled styles are read only. */
enum class StyleSource { BUNDLED, FOLDER }

/** A Darktable style, as read from a `.dtstyle` file. */
class DtStyle(
    val fullName: String,
    val description: String,
    val plugins: List<DtPlugin>,
    val source: StyleSource,
    val fileName: String,
) {
    /** Darktable groups styles with `|`: `film|Kodak Gold 200` is in group Film. */
    val group: String? get() = if ('|' in fullName) fullName.substringBeforeLast('|') else null

    /** The part after the last `|`, used as the film stock name. */
    val displayName: String get() = fullName.substringAfterLast('|')
}

internal fun hexToBytes(hex: String): ByteArray {
    val clean = hex.trim()
    require(clean.length % 2 == 0) { "odd-length hex" }
    return ByteArray(clean.length / 2) { i ->
        ((Character.digit(clean[2 * i], 16) shl 4) or Character.digit(clean[2 * i + 1], 16)).toByte()
    }
}

internal fun bytesToHex(bytes: ByteArray): String {
    val digits = "0123456789abcdef"
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val v = b.toInt() and 0xff
        sb.append(digits[v ushr 4]).append(digits[v and 0x0f])
    }
    return sb.toString()
}
