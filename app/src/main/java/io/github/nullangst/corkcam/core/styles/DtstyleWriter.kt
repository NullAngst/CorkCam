package io.github.nullangst.corkcam.core.styles

/**
 * Writes a `.dtstyle` file that Darktable 5.6 and later can import. Darktable
 * upgrades older module versions on its own but drops newer ones, so modules
 * are written at the version their [Entry] has, never a made-up one.
 */
object DtstyleWriter {

    class Entry(val params: ModuleParams, val opacity: Float = 1f, val enabled: Boolean = true)

    /** [raw] plugins go out exactly as they were read, for modules CorkCam keeps but doesn't decode. */
    fun write(name: String, description: String, entries: List<Entry>, raw: List<DtPlugin> = emptyList()): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<darktable_style version=\"1.0\">\n<info>\n")
        sb.append("<name>").append(escape(name)).append("</name>\n")
        sb.append("<description>").append(escape(description)).append("</description>\n")
        sb.append("</info>\n<style>\n")
        var num = 0
        for (e in entries) {
            val layout = e.params.layout
            val cst = if (layout.operation == "grain") BlendParams.CST_LAB else BlendParams.CST_RGB_SCENE
            sb.plugin(
                num++, layout.version, layout.operation, layout.encode(e.params), e.enabled,
                BlendParams.defaultBlob(cst, (e.opacity * 100f).coerceIn(0f, 100f)), BlendParams.BLEND_VERSION,
            )
        }
        for (p in raw) sb.plugin(num++, p.version, p.operation, p.opParams, p.enabled, p.blendParams, p.blendVersion)
        sb.append("</style>\n</darktable_style>\n")
        return sb.toString()
    }

    private fun StringBuilder.plugin(
        num: Int, version: Int, operation: String, opParams: ByteArray, enabled: Boolean, blendParams: ByteArray, blendVersion: Int,
    ) {
        append("<plugin>\n")
        append("<num>").append(num).append("</num>\n")
        append("<module>").append(version).append("</module>\n")
        append("<operation>").append(operation).append("</operation>\n")
        append("<op_params>").append(bytesToHex(opParams)).append("</op_params>\n")
        append("<enabled>").append(if (enabled) 1 else 0).append("</enabled>\n")
        append("<blendop_params>").append(bytesToHex(blendParams)).append("</blendop_params>\n")
        append("<blendop_version>").append(blendVersion).append("</blendop_version>\n")
        append("<multi_priority>0</multi_priority>\n<multi_name></multi_name>\n")
        append("<multi_name_hand_edited>0</multi_name_hand_edited>\n</plugin>\n")
    }

    private fun escape(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
