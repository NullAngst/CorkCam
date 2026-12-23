package io.github.nullangst.corkcam.core.storage

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

/** One child of a folder, with what listing needs, read in the same query. */
class DocumentEntry(val uri: Uri, val name: String, val size: Long, val lastModified: Long)

/**
 * Lists a folder's children in one query. DocumentFile.listFiles() returns
 * bare handles, and every name(), length() or lastModified() on them is its
 * own content-provider query, so listing a few hundred frames that way costs
 * over a thousand queries.
 */
object DocumentListing {

    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    fun children(resolver: ContentResolver, dir: DocumentFile): List<DocumentEntry> {
        val dirUri = dir.uri
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(dirUri, DocumentsContract.getDocumentId(dirUri))
        val out = ArrayList<DocumentEntry>()
        resolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val size = if (c.isNull(2)) 0L else c.getLong(2)
                val modified = if (c.isNull(3)) 0L else c.getLong(3)
                out += DocumentEntry(DocumentsContract.buildDocumentUriUsingTree(dirUri, id), name, size, modified)
            }
        }
        return out
    }

    fun delete(resolver: ContentResolver, uri: Uri): Boolean = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
}
