package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.storage.ExportNames
import io.github.nullangst.corkcam.ui.parseNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValueEntryAndNamesTest {

    @Test
    fun typedNumbersIgnoreUnitsAndCommas() {
        assertEquals(5500f, parseNumber("5500 K")!!, 0f)
        assertEquals(-1.5f, parseNumber("-1,5 EV")!!, 1e-6f)
        assertEquals(2.8f, parseNumber("f/2.8")!!, 1e-6f)
        assertEquals(42f, parseNumber(" 42% ")!!, 0f)
        assertEquals(0.3f, parseNumber("+0.3")!!, 1e-6f)
    }

    @Test
    fun junkIsRejected() {
        assertNull(parseNumber(""))
        assertNull(parseNumber("abc"))
        assertNull(parseNumber("-"))
        assertNull(parseNumber("1.2.3"))
    }

    @Test
    fun exportNamesFollowTheFrame() {
        assertEquals("CorkCam_20261215_223321_616", ExportNames.base("IMG_20261215_223321_616"))
        assertEquals("CorkCam_IMPORT_1765850000000_0", ExportNames.base("IMPORT_1765850000000_0"))
    }
}
