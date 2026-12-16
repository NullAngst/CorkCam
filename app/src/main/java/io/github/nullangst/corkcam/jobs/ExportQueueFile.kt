package io.github.nullangst.corkcam.jobs

import java.io.File

/**
 * Exports waiting in the queue, saved to app storage so they survive Android
 * killing the app mid-batch. One line per frame: name, tab, how many times a
 * run has resumed it. A frame resumed [MAX_RESUMES] times without finishing
 * is dropped, so an export that crashes the app can't crash it on every launch.
 */
class ExportQueueFile(private val file: File) {

    private val lock = Any()

    fun add(name: String) = synchronized(lock) {
        val m = read()
        if (name !in m) { m[name] = 0; write(m) }
    }

    fun remove(name: String) = synchronized(lock) {
        val m = read()
        if (m.remove(name) != null) write(m)
    }

    /**
     * The names to resume at startup, oldest first, with their resume count
     * bumped. Names past the limit are dropped and returned separately.
     */
    fun takeForResume(): Pair<List<String>, List<String>> = synchronized(lock) {
        val m = read()
        val dropped = m.filterValues { it >= MAX_RESUMES }.keys.toList()
        dropped.forEach { m.remove(it) }
        m.replaceAll { _, n -> n + 1 }
        write(m)
        m.keys.toList() to dropped
    }

    private fun read(): LinkedHashMap<String, Int> {
        val m = LinkedHashMap<String, Int>()
        if (!file.exists()) return m
        file.readLines().forEach { line ->
            val parts = line.split('\t')
            if (parts[0].isNotBlank()) m[parts[0]] = parts.getOrNull(1)?.toIntOrNull() ?: 0
        }
        return m
    }

    private fun write(m: Map<String, Int>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(m.entries.joinToString("") { "${it.key}\t${it.value}\n" })
        tmp.renameTo(file)
    }

    companion object {
        const val MAX_RESUMES = 2
    }
}
