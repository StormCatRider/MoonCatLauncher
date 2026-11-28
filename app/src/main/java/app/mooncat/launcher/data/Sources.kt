package app.mooncat.launcher.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.DocumentsContract
import app.mooncat.launcher.core.FileWalk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContactHit(val name: String, val uri: Uri)

/** Reads contact names only, and only after the user enabled it and granted access. */
class ContactsSource(private val context: Context) {

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun search(query: String, limit: Int = 8): List<ContactHit> {
        if (query.isBlank() || !hasPermission()) return emptyList()
        return withContext(Dispatchers.IO) {
            val out = ArrayList<ContactHit>()
            val projection = arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            )
            val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            runCatching {
                context.contentResolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    projection,
                    "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ? ESCAPE '\\'",
                    arrayOf("%$escaped%"),
                    "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC",
                )?.use { c ->
                    while (c.moveToNext() && out.size < limit) {
                        val id = c.getLong(0)
                        val lookup = c.getString(1) ?: continue
                        val name = c.getString(2) ?: continue
                        out.add(ContactHit(name, ContactsContract.Contacts.getLookupUri(id, lookup)))
                    }
                }
            }
            out
        }
    }
}

data class FileHit(val uri: Uri, val name: String, val rootUri: String)

/**
 * Indexes file names (never contents) in folders the user picked with the system folder
 * picker. The index lives in memory only. No storage permission is needed.
 */
class FileIndex(private val context: Context, private val scope: CoroutineScope) {

    private val _hits = MutableStateFlow<List<FileHit>>(emptyList())
    val hits: StateFlow<List<FileHit>> = _hits

    private val _indexing = MutableStateFlow(false)
    val indexing: StateFlow<Boolean> = _indexing

    /** Folder roots that still have a persisted grant (e.g. not restored from another phone). */
    fun usableRoots(roots: List<String>): List<String> {
        val granted = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        return roots.filter { it in granted }
    }

    fun rebuild(roots: List<String>) {
        scope.launch {
            _indexing.value = true
            val all = withContext(Dispatchers.IO) {
                usableRoots(roots).flatMap { root -> indexRoot(Uri.parse(root)) }
            }
            _hits.value = all.take(FileWalk.MAX_FILES)
            _indexing.value = false
        }
    }

    fun clear() { _hits.value = emptyList() }

    private fun indexRoot(tree: Uri): List<FileHit> {
        val rootDoc = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return emptyList()
        val root = Node(tree, rootDoc, "", true)
        return FileWalk.collect(root).map { FileHit(DocumentsContract.buildDocumentUriUsingTree(tree, it.key), it.name, tree.toString()) }
    }

    private inner class Node(val tree: Uri, override val key: String, override val name: String, override val isDirectory: Boolean) : FileWalk.Node {
        override fun children(): List<FileWalk.Node>? {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, key)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            return runCatching {
                context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                    val list = ArrayList<FileWalk.Node>()
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val dir = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                        list.add(Node(tree, id, name, dir))
                    }
                    list
                }
            }.getOrNull()
        }
    }

    /** Takes the long-lived read grant for a picked folder. */
    fun persist(uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.isSuccess

    /** Releases the grant when a folder is removed. */
    fun release(uri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun displayName(root: String): String {
        val uri = Uri.parse(root)
        val doc = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return root
        return doc.substringAfterLast(':').ifEmpty { doc }
    }
}
