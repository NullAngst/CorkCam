package io.github.nullangst.corkcam.core.storage

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/** One file found under a granted folder. */
class FolderFile(val uri: Uri, val name: String, val relativePath: String, val lastModified: Long, val size: Long)

/**
 * The single-folder grants from the Storage Access Framework. Each picker asks
 * for exactly one folder and keeps that one persistable permission.
 */
object FolderGrants {

    fun persist(resolver: ContentResolver, uri: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        resolver.takePersistableUriPermission(uri, flags)
    }

    fun release(resolver: ContentResolver, uri: Uri) {
        runCatching {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    /** True while the app still holds a grant for [uri]. A moved or deleted folder loses it. */
    fun isGranted(resolver: ContentResolver, uri: String, write: Boolean): Boolean {
        if (uri.isBlank()) return false
        val u = Uri.parse(uri)
        return resolver.persistedUriPermissions.any {
            it.uri == u && it.isReadPermission && (!write || it.isWritePermission)
        }
    }

    /** Lists files with one of [extensions] under a granted folder, subfolders included. */
    fun scan(tree: DocumentFile?, extensions: Set<String>, prefix: String = ""): List<FolderFile> {
        if (tree == null || !tree.isDirectory) return emptyList()
        val out = mutableListOf<FolderFile>()
        for (f in tree.listFiles()) {
            val name = f.name ?: continue
            if (f.isDirectory) {
                out += scan(f, extensions, "$prefix$name/")
            } else if (extensions.any { name.lowercase().endsWith(".$it") }) {
                out += FolderFile(f.uri, name, prefix + name, f.lastModified(), f.length())
            }
        }
        return out
    }
}
