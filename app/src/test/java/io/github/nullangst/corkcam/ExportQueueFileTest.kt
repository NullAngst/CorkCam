package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.jobs.ExportQueueFile
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ExportQueueFileTest {

    private fun queue() = ExportQueueFile(File.createTempFile("export_queue", ".txt").apply { delete(); deleteOnExit() })

    @Test
    fun finishedExportsAreNotResumed() {
        val q = queue()
        q.add("IMG_1")
        q.add("IMG_2")
        q.remove("IMG_1")
        assertEquals(listOf("IMG_2"), q.takeForResume().first)
    }

    @Test
    fun anExportThatKeepsKillingTheAppIsDropped() {
        val q = queue()
        q.add("IMG_BAD")
        assertEquals(listOf("IMG_BAD"), q.takeForResume().first)
        assertEquals(listOf("IMG_BAD"), q.takeForResume().first)
        val (resume, dropped) = q.takeForResume()
        assertEquals(emptyList<String>(), resume)
        assertEquals(listOf("IMG_BAD"), dropped)
    }

    @Test
    fun orderIsKeptAndDuplicatesIgnored() {
        val q = queue()
        q.add("A"); q.add("B"); q.add("A"); q.add("C")
        assertEquals(listOf("A", "B", "C"), q.takeForResume().first)
    }
}
