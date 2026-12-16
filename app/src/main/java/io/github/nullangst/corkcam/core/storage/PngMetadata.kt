package io.github.nullangst.corkcam.core.storage

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The facts written into exported files. EXIF stays truthful; emulation goes in XMP. */
class ExportMetadata(
    val make: String,
    val model: String,
    val software: String,
    val timestamp: Long,
    val exposureSeconds: Double,
    val fNumber: Double,
    val iso: Int,
    val focalLengthMm: Double,
    val body: String,
    val lens: String,
    val film: String,
    val simulatedAperture: Float,
    val grain: String,
)

/** Builds a minimal little-endian EXIF TIFF block for the PNG `eXIf` chunk. */
object ExifBuilder {

    private class Tag(val id: Int, val type: Int, val count: Int, val data: ByteArray)

    fun build(m: ExportMetadata): ByteArray {
        val date = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(m.timestamp))
        val ifd0 = mutableListOf(
            ascii(0x010f, m.make), ascii(0x0110, m.model), ascii(0x0131, m.software), ascii(0x0132, date),
        )
        val exif = mutableListOf(
            rational(0x829a, m.exposureSeconds), rational(0x829d, m.fNumber),
            short(0x8827, m.iso.coerceIn(0, 65535)), ascii(0x9003, date), rational(0x920a, m.focalLengthMm),
        )
        // Layout: header, IFD0 (with ExifIFD pointer), Exif IFD, then out-of-line values.
        val ifd0Count = ifd0.size + 1
        val ifd0Size = 2 + ifd0Count * 12 + 4
        val exifSize = 2 + exif.size * 12 + 4
        var dataOffset = 8 + ifd0Size + exifSize
        val out = ByteBuffer.allocate(dataOffset + (ifd0 + exif).sumOf { if (it.data.size > 4) it.data.size + 1 else 0 })
            .order(ByteOrder.LITTLE_ENDIAN)
        out.put('I'.code.toByte()).put('I'.code.toByte()).putShort(42).putInt(8)
        val extra = ByteArrayOutputStream()

        fun writeIfd(tags: List<Tag>, pointer: Int?) {
            val all = tags.toMutableList()
            if (pointer != null) all += Tag(0x8769, 4, 1, le32(pointer))
            all.sortBy { it.id }
            out.putShort(all.size.toShort())
            for (t in all) {
                out.putShort(t.id.toShort()).putShort(t.type.toShort()).putInt(t.count)
                if (t.data.size <= 4) {
                    out.put(t.data)
                    repeat(4 - t.data.size) { out.put(0) }
                } else {
                    out.putInt(dataOffset + extra.size())
                    extra.write(t.data)
                    if (t.data.size % 2 == 1) extra.write(0)
                }
            }
            out.putInt(0)
        }
        writeIfd(ifd0, 8 + ifd0Size)
        writeIfd(exif, null)
        out.put(extra.toByteArray())
        return out.array().copyOf(out.position())
    }

    private fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun ascii(id: Int, s: String): Tag {
        val b = (s + "\u0000").toByteArray(Charsets.US_ASCII)
        return Tag(id, 2, b.size, b)
    }

    private fun short(id: Int, v: Int) =
        Tag(id, 3, 1, ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())

    private fun rational(id: Int, v: Double): Tag {
        val den = if (v < 1.0 && v > 0.0) 1_000_000 else 1000
        val num = (v * den).toLong().coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(num).putInt(den).array()
        return Tag(id, 5, 1, b)
    }
}

/** The XMP packet describing the emulation, in a CorkCam namespace. */
object XmpBuilder {
    fun build(m: ExportMetadata): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
        return """<?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/">
 <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
  <rdf:Description rdf:about=""
    xmlns:corkcam="https://github.com/NullAngst/CorkCam/ns/1.0/"
    corkcam:Body="${esc(m.body)}"
    corkcam:Lens="${esc(m.lens)}"
    corkcam:Film="${esc(m.film)}"
    corkcam:SimulatedAperture="${m.simulatedAperture}"
    corkcam:Grain="${esc(m.grain)}"/>
 </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>"""
    }
}
