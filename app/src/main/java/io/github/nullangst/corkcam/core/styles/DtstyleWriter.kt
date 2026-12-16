package io.github.nullangst.corkcam.core.styles

/** Writes a `.dtstyle` file that Darktable 5.x can import. */
object DtstyleWriter {

    class Entry(val params: ModuleParams, val opacity: Float = 1f, val enabled: Boolean = true)

    fun write(name: String, description: String, entries: List<Entry>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<darktable_style version=\"1.0\">\n<info>\n")
        sb.append("<name>").append(escape(name)).append("</name>\n")
        sb.append("<description>").append(escape(description)).append("</description>\n")
        sb.append("</info>\n<style>\n")
        entries.forEachIndexed { num, e ->
            val layout = e.params.layout
            val cst = if (layout.operation == "grain") BlendParams.CST_LAB else BlendParams.CST_RGB_SCENE
            sb.append("<plugin>\n")
            sb.append("<num>").append(num).append("</num>\n")
            sb.append("<module>").append(layout.version).append("</module>\n")
            sb.append("<operation>").append(layout.operation).append("</operation>\n")
            sb.append("<op_params>").append(bytesToHex(layout.encode(e.params))).append("</op_params>\n")
            sb.append("<enabled>").append(if (e.enabled) 1 else 0).append("</enabled>\n")
            sb.append("<blendop_params>")
                .append(bytesToHex(BlendParams.defaultBlob(cst, (e.opacity * 100f).coerceIn(0f, 100f))))
                .append("</blendop_params>\n")
            sb.append("<blendop_version>").append(BlendParams.BLEND_VERSION).append("</blendop_version>\n")
            sb.append("<multi_priority>0</multi_priority>\n<multi_name></multi_name>\n")
            sb.append("<multi_name_hand_edited>0</multi_name_hand_edited>\n</plugin>\n")
        }
        sb.append("</style>\n</darktable_style>\n")
        return sb.toString()
    }

    private fun escape(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
