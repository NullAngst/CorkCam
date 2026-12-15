package io.github.nullangst.corkcam.core.styles

import org.w3c.dom.Element
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Reads `.dtstyle` XML as Darktable writes it. */
object DtstyleReader {

    fun read(input: InputStream, source: StyleSource, fileName: String): DtStyle {
        val factory = DocumentBuilderFactory.newInstance()
        // Style files are local, but external entities are never needed.
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val doc = factory.newDocumentBuilder().parse(input)
        val root = doc.documentElement
        require(root.tagName == "darktable_style") { "not a darktable style (root is <${root.tagName}>)" }

        val info = root.child("info")
        val name = info?.childText("name")?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')
        val description = info?.childText("description") ?: ""

        val styleEl = root.child("style") ?: throw IllegalArgumentException("no <style> element")
        val plugins = styleEl.getElementsByTagName("plugin").let { list ->
            (0 until list.length).map { idx ->
                val p = list.item(idx) as Element
                DtPlugin(
                    num = p.childText("num")?.trim()?.toIntOrNull() ?: idx,
                    operation = p.childText("operation")?.trim() ?: "",
                    version = p.childText("module")?.trim()?.toIntOrNull() ?: 0,
                    opParams = hexToBytes(p.childText("op_params") ?: ""),
                    enabled = (p.childText("enabled")?.trim() ?: "1") != "0",
                    blendParams = runCatching { hexToBytes(p.childText("blendop_params") ?: "") }.getOrDefault(ByteArray(0)),
                    blendVersion = p.childText("blendop_version")?.trim()?.toIntOrNull() ?: 0,
                    multiPriority = p.childText("multi_priority")?.trim()?.toIntOrNull() ?: 0,
                    multiName = p.childText("multi_name") ?: "",
                )
            }
        }
        return DtStyle(name, description, plugins, source, fileName)
    }

    private fun Element.child(tag: String): Element? {
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n is Element && n.tagName == tag) return n
        }
        return null
    }

    private fun Element.childText(tag: String): String? = child(tag)?.textContent
}
