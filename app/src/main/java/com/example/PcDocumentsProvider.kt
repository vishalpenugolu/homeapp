package com.example

import android.database.Cursor
import android.database.MatrixCursor
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.example.data.PcClient
import com.example.data.PcEntry
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.runBlocking

/**
 * Shows the PC's media folder as "My PC" in the phone's file manager and in the pickers other
 * apps open, like a cloud drive. Document ids are the path inside the PC folder, and "root" is the
 * top folder.
 */
class PcDocumentsProvider : DocumentsProvider() {
  private val folderCache = HashMap<String, Pair<Long, List<PcEntry>>>()
  private val writer by lazy { Handler(HandlerThread("pc-upload").apply { start() }.looper) }

  private fun cacheDir(): File = File(context!!.cacheDir, "pcdocs").apply { mkdirs() }

  /** The listing of a folder, kept for a few seconds so browsing is quick. */
  @Synchronized
  private fun list(folder: String, fresh: Boolean = false): List<PcEntry>? {
    val hit = folderCache[folder]
    if (!fresh && hit != null && System.currentTimeMillis() - hit.first < 5_000) return hit.second
    val found = runBlocking { PcClient.list(if (folder == ROOT) "" else folder) } ?: return null
    folderCache[folder] = System.currentTimeMillis() to found
    return found
  }

  private fun forget(folder: String) {
    synchronized(this) { folderCache.remove(folder) }
  }

  private fun parentOf(id: String) = if ("/" in id) id.substringBeforeLast('/') else ROOT

  private fun nameOf(id: String) = id.substringAfterLast('/')

  private fun childId(parent: String, name: String) = if (parent == ROOT) name else "$parent/$name"

  private fun mimeOf(entry: PcEntry): String {
    if (entry.isFolder) return Document.MIME_TYPE_DIR
    val extension = entry.name.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
  }

  private fun addEntry(cursor: MatrixCursor, parent: String, entry: PcEntry) {
    var flags = Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
    flags =
      flags or if (entry.isFolder) Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE
    cursor.newRow().apply {
      add(Document.COLUMN_DOCUMENT_ID, childId(parent, entry.name))
      add(Document.COLUMN_DISPLAY_NAME, entry.name)
      add(Document.COLUMN_MIME_TYPE, mimeOf(entry))
      add(Document.COLUMN_FLAGS, flags)
      add(Document.COLUMN_SIZE, entry.size)
      add(Document.COLUMN_LAST_MODIFIED, entry.modified)
    }
  }

  private fun addRoot(cursor: MatrixCursor) {
    cursor.newRow().apply {
      add(Document.COLUMN_DOCUMENT_ID, ROOT)
      add(Document.COLUMN_DISPLAY_NAME, "My PC")
      add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
      add(Document.COLUMN_FLAGS, Document.FLAG_DIR_SUPPORTS_CREATE)
      add(Document.COLUMN_SIZE, 0L)
    }
  }

  override fun onCreate(): Boolean = true

  override fun queryRoots(projection: Array<out String>?): Cursor {
    val cursor = MatrixCursor(projection ?: DEFAULT_ROOT_COLUMNS)
    cursor.newRow().apply {
      add(Root.COLUMN_ROOT_ID, "pc")
      add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD)
      add(Root.COLUMN_TITLE, "My PC")
      add(Root.COLUMN_SUMMARY, "Needs Tailscale")
      add(Root.COLUMN_DOCUMENT_ID, ROOT)
      add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
    }
    return cursor
  }

  override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
    val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_COLUMNS)
    if (documentId == ROOT) {
      addRoot(cursor)
      return cursor
    }
    val parent = parentOf(documentId)
    val entry = list(parent)?.firstOrNull { it.name == nameOf(documentId) }
      ?: list(parent, fresh = true)?.firstOrNull { it.name == nameOf(documentId) }
      ?: throw FileNotFoundException(documentId)
    addEntry(cursor, parent, entry)
    return cursor
  }

  override fun queryChildDocuments(
    parentDocumentId: String,
    projection: Array<out String>?,
    sortOrder: String?,
  ): Cursor {
    val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_COLUMNS)
    val entries = list(parentDocumentId, fresh = true)
    if (entries == null) {
      cursor.extras =
        Bundle().apply {
          putString(android.provider.DocumentsContract.EXTRA_ERROR, "The PC cannot be reached. Is Tailscale on?")
        }
      return cursor
    }
    entries.forEach { addEntry(cursor, parentDocumentId, it) }
    return cursor
  }

  override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
    parentDocumentId == ROOT || documentId.startsWith("$parentDocumentId/")

  override fun openDocument(
    documentId: String,
    mode: String,
    signal: CancellationSignal?,
  ): ParcelFileDescriptor {
    val parent = parentOf(documentId)
    val name = nameOf(documentId)
    val local = File(cacheDir(), documentId.hashCode().toString() + "_" + name)
    if (mode.contains('w')) {
      // Changes are written to a copy here and sent to the PC when the file is closed.
      val keep = mode.contains('a')
      if (!keep) local.delete()
      if (keep && !local.exists()) runBlocking { PcClient.download(documentId, local) }
      return ParcelFileDescriptor.open(local, ParcelFileDescriptor.parseMode(mode), writer) { error ->
        if (error == null) {
          val sent = runBlocking { PcClient.uploadFile(if (parent == ROOT) "" else parent, name, local) }
          if (sent) forget(parent)
        }
      }
    }
    val entry =
      list(parent)?.firstOrNull { it.name == name } ?: throw FileNotFoundException(documentId)
    val fresh = local.exists() && local.length() == entry.size && local.lastModified() == entry.modified
    if (!fresh) {
      if (!runBlocking { PcClient.download(documentId, local) }) {
        throw FileNotFoundException("The PC cannot be reached")
      }
      local.setLastModified(entry.modified)
    }
    return ParcelFileDescriptor.open(local, ParcelFileDescriptor.MODE_READ_ONLY)
  }

  override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
    val name = displayName.replace("/", "_").trim().ifEmpty { "new file" }
    val folder = if (parentDocumentId == ROOT) "" else parentDocumentId
    if (mimeType == Document.MIME_TYPE_DIR) {
      if (!runBlocking { PcClient.change("mkdir", folder, name) }) throw FileNotFoundException("Could not create the folder")
    } else {
      val empty = File.createTempFile("new", null, cacheDir())
      val sent = runBlocking { PcClient.uploadFile(folder, name, empty) }
      empty.delete()
      if (!sent) throw FileNotFoundException("Could not create the file")
    }
    forget(parentDocumentId)
    return childId(parentDocumentId, name)
  }

  override fun deleteDocument(documentId: String) {
    if (!runBlocking { PcClient.change("delete", documentId) }) throw FileNotFoundException(documentId)
    forget(parentOf(documentId))
  }

  override fun renameDocument(documentId: String, displayName: String): String? {
    if (!runBlocking { PcClient.change("rename", documentId, displayName) }) {
      throw FileNotFoundException(documentId)
    }
    forget(parentOf(documentId))
    return childId(parentOf(documentId), displayName)
  }

  companion object {
    private const val ROOT = "root"
    private val DEFAULT_ROOT_COLUMNS =
      arrayOf(
        Root.COLUMN_ROOT_ID,
        Root.COLUMN_FLAGS,
        Root.COLUMN_TITLE,
        Root.COLUMN_SUMMARY,
        Root.COLUMN_DOCUMENT_ID,
        Root.COLUMN_ICON,
      )
    private val DEFAULT_DOCUMENT_COLUMNS =
      arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_FLAGS,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
      )
  }
}
