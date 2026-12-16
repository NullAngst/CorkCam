package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.camera.DngRetarget
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Builds a tiny DNG-shaped TIFF the way DngCreator lays one out (image in
 * IFD0, an EXIF IFD, a GainMap opcode), retargets it to twice the size, and
 * reads the result back.
 */
class DngRetargetTest {

    private class E(val tag: Int, val type: Int, val count: Int, val bytes: ByteArray)

    private fun shorts(o: ByteOrder, vararg v: Int) = ByteBuffer.allocate(v.size * 2).order(o).apply { v.forEach { putShort(it.toShort()) } }.array()
    private fun longs(o: ByteOrder, vararg v: Int) = ByteBuffer.allocate(v.size * 4).order(o).apply { v.forEach { putInt(it) } }.array()

    private fun gainMapList(top: Int, left: Int, bottom: Int, right: Int): ByteArray {
        val params = ByteBuffer.allocate(80).order(ByteOrder.BIG_ENDIAN)
        params.putInt(top).putInt(left).putInt(bottom).putInt(right)
        params.putInt(0).putInt(1).putInt(2).putInt(2) // plane, planes, row pitch, col pitch
        params.putInt(1).putInt(1)                     // map points v, h
        params.putDouble(1.0).putDouble(1.0).putDouble(0.0).putDouble(0.0)
        params.putInt(1).putFloat(1.5f)                // map planes, one gain
        val b = ByteBuffer.allocate(4 + 16 + 80).order(ByteOrder.BIG_ENDIAN)
        b.putInt(1)
        b.putInt(9).putInt(0x01030000).putInt(0).putInt(80)
        b.put(params.array())
        return b.array()
    }

    /** Lays out entries like a TIFF writer would: IFD, then its overflow values. */
    private fun build(order: ByteOrder, w: Int, h: Int): ByteBuffer {
        val exifEntries = listOf(E(40962, 4, 1, longs(order, w)), E(40963, 4, 1, longs(order, h)))
        val ifd0 = mutableListOf(
            E(256, 4, 1, longs(order, w)), E(257, 4, 1, longs(order, h)),
            E(258, 3, 1, shorts(order, 16)), E(273, 4, 1, longs(order, 0)),
            E(278, 4, 1, longs(order, h)), E(279, 4, 1, longs(order, w * h * 2)),
            E(33422, 1, 4, byteArrayOf(1, 0, 2, 1)),
            E(34665, 4, 1, longs(order, 0)),
            E(50719, 4, 2, longs(order, 0, 0)), E(50720, 4, 2, longs(order, w, h)),
            E(50829, 3, 4, shorts(order, 0, 0, h, w)),
            E(51009, 7, 100, gainMapList(1, 0, h, w)),
        )
        fun size(es: List<E>) = 2 + es.size * 12 + 4 + es.sumOf { if (it.bytes.size > 4) it.bytes.size else 0 }
        val exifAt = 8 + size(ifd0)
        val imageAt = exifAt + size(exifEntries)
        ifd0[3] = E(273, 4, 1, longs(order, imageAt))
        ifd0[7] = E(34665, 4, 1, longs(order, exifAt))
        val buf = ByteBuffer.allocate(imageAt + w * h * 2).order(order)
        buf.put(if (order == ByteOrder.LITTLE_ENDIAN) byteArrayOf(0x49, 0x49) else byteArrayOf(0x4D, 0x4D)).putShort(42).putInt(8)
        fun put(es: List<E>, at: Int) {
            var data = at + 2 + es.size * 12 + 4
            buf.position(at); buf.putShort(es.size.toShort())
            for (e in es) {
                buf.putShort(e.tag.toShort()); buf.putShort(e.type.toShort()); buf.putInt(e.count)
                if (e.bytes.size <= 4) { buf.put(e.bytes); repeat(4 - e.bytes.size) { buf.put(0) } }
                else { buf.putInt(data); val k = buf.position(); buf.position(data); buf.put(e.bytes); data += e.bytes.size; buf.position(k) }
            }
            buf.putInt(0)
        }
        put(ifd0, 8)
        put(exifEntries, exifAt)
        buf.position(0)
        return buf
    }

    private class Read(val buf: ByteBuffer) {
        fun entry(ifdAt: Int, tag: Int): Pair<Int, Int>? {
            val n = buf.getShort(ifdAt).toInt()
            for (i in 0 until n) {
                val p = ifdAt + 2 + i * 12
                if ((buf.getShort(p).toInt() and 0xffff) == tag) return (buf.getShort(p + 2).toInt() and 0xffff) to p
            }
            return null
        }
        fun long(ifdAt: Int, tag: Int) = entry(ifdAt, tag)!!.second.let { buf.getInt(it + 8) }
        fun valueAt(ifdAt: Int, tag: Int) = entry(ifdAt, tag)!!.second.let { p -> val c = buf.getInt(p + 4); if (c * 2 <= 4 && buf.getShort(p + 2).toInt() == 3) p + 8 else buf.getInt(p + 8) }
    }

    private fun check(order: ByteOrder) {
        val template = build(order, 4, 2)
        val samples = ByteBuffer.allocate(8 * 4 * 2).order(order)
        for (i in 0 until 32) samples.putShort((i * 3).toShort())
        val out = ByteArrayOutputStream()
        DngRetarget.write(template, 8, 4, samples, out)
        val b = ByteBuffer.wrap(out.toByteArray()).order(order)
        val r = Read(b)
        val ifd = b.getInt(4)
        assertEquals(8, r.long(ifd, 256))
        assertEquals(4, r.long(ifd, 257))
        assertEquals(64, r.long(ifd, 279))
        val img = r.long(ifd, 273)
        assertEquals(0, img % 2)
        assertEquals(93, b.getShort(img + 31 * 2).toInt())
        // Default crop size doubled.
        val crop = r.long(ifd, 50720)
        assertEquals(8, b.getInt(crop)); assertEquals(4, b.getInt(crop + 4))
        // Active area (SHORT x4, out of line): bottom and right doubled.
        val area = r.valueAt(ifd, 50829)
        assertEquals(4, b.getShort(area + 4).toInt()); assertEquals(8, b.getShort(area + 6).toInt())
        // GainMap: top 1 is CFA phase and stays; bottom and right scale.
        val ops = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.BIG_ENDIAN)
        val opAt = r.entry(ifd, 51009)!!.second.let { b.getInt(it + 8) } + 20
        assertEquals(1, ops.getInt(opAt)); assertEquals(0, ops.getInt(opAt + 4))
        assertEquals(4, ops.getInt(opAt + 8)); assertEquals(8, ops.getInt(opAt + 12))
        // EXIF IFD moved and updated.
        val exif = r.long(ifd, 34665)
        assertEquals(8, r.long(exif, 40962))
        assertEquals(4, r.long(exif, 40963))
    }

    @Test
    fun layoutAndLevelsOverride() {
        val order = ByteOrder.LITTLE_ENDIAN
        val out = ByteArrayOutputStream()
        // GRBG declared, RGGB found: the map at site (1,0), blue in GRBG, moves to (1,1).
        val rggb = byteArrayOf(0, 1, 1, 2)
        val map = io.github.nullangst.corkcam.core.camera.CfaDetect.siteMap(byteArrayOf(1, 0, 2, 1), rggb)
        DngRetarget.write(build(order, 4, 2), 8, 4, ByteBuffer.allocate(64).order(order), out,
            DngRetarget.Overrides(cfa = rggb, siteMap = map, black = floatArrayOf(64f, 64f, 64f, 64f), white = 1023))
        val b = ByteBuffer.wrap(out.toByteArray()).order(order)
        val r = Read(b)
        val ifd = b.getInt(4)
        val cfa = r.entry(ifd, 33422)!!.second + 8
        assertEquals(listOf<Byte>(0, 1, 1, 2), (0 until 4).map { b.get(cfa + it) })
        assertEquals(1023, r.long(ifd, 50717))
        val black = r.long(ifd, 50714)
        assertEquals(64000, b.getInt(black)); assertEquals(1000, b.getInt(black + 4))
        // Tags stay in ascending order.
        val n = b.getShort(ifd).toInt()
        val tags = (0 until n).map { b.getShort(ifd + 2 + it * 12).toInt() and 0xffff }
        assertEquals(tags.sorted(), tags)
        val ops = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.BIG_ENDIAN)
        val opAt = r.entry(ifd, 51009)!!.second.let { b.getInt(it + 8) } + 20
        assertEquals(1, ops.getInt(opAt)); assertEquals(1, ops.getInt(opAt + 4))
    }

    @Test fun littleEndian() = check(ByteOrder.LITTLE_ENDIAN)
    @Test fun bigEndian() = check(ByteOrder.BIG_ENDIAN)
}
