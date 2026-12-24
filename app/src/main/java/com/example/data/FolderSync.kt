package com.example.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONObject

/** A phone folder that is copied to the PC, one way. Nothing is ever deleted on the PC. */
data class SyncRoot(val uri: String, val name: String)

object FolderSync {
  private const val PREFS = "foldersync"
  private val lock = Mutex()

  /** What the PC calls this phone. */
  val device: String
    get() = "Phone-" + Build.MODEL.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')

  fun roots(context: Context): List<SyncRoot> {
    val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("roots", "[]") ?: "[]"
    val array = JSONArray(text)
    return List(array.length()) {
      val item = array.getJSONObject(it)
      SyncRoot(item.getString("uri"), item.getString("name"))
    }
  }

  private fun save(context: Context, list: List<SyncRoot>) {
    val array = JSONArray()
    list.forEach { array.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("roots", array.toString()).apply()
  }

  fun add(context: Context, tree: Uri) {
    context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val id = DocumentsContract.getTreeDocumentId(tree)
    var name = id.substringAfterLast(':').substringAfterLast('/').ifBlank { "Phone" }
    name = name.replace(Regex("[^A-Za-z0-9 ._-]+"), "_")
    val list = roots(context).filter { it.uri != tree.toString() }
    // Two folders with the same name get a number so they do not share one place on the PC.
    var unique = name
    var n = 2
    while (list.any { it.name == unique }) unique = "$name-" + n++
    save(context, list + SyncRoot(tree.toString(), unique))
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!prefs.contains("added")) prefs.edit().putLong("added", System.currentTimeMillis()).apply()
    schedule(context)
  }

  fun remove(context: Context, root: SyncRoot) {
    save(context, roots(context).filter { it.uri != root.uri })
  }

  /** Makes the phone try again about every 15 minutes while it has a network. */
  fun schedule(context: Context) {
    val request =
      PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context)
      .enqueueUniquePeriodicWork("foldersync", ExistingPeriodicWorkPolicy.UPDATE, request)
  }

  private class Item(val uri: Uri, val path: String, val size: Long, val modified: Long)

  private fun walk(context: Context, tree: Uri, docId: String, prefix: String, out: MutableList<Item>) {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
    val columns =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
      )
    val folders = ArrayList<Pair<String, String>>()
    context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val name = cursor.getString(1) ?: continue
        if (name.startsWith(".")) continue
        if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
          folders.add(Pair(id, prefix + name + "/"))
        } else {
          val size = if (cursor.isNull(3)) -1L else cursor.getLong(3)
          val modified = if (cursor.isNull(4)) 0L else cursor.getLong(4) / 1000
          out.add(Item(DocumentsContract.buildDocumentUriUsingTree(tree, id), prefix + name, size, modified))
        }
      }
    }
    folders.forEach { walk(context, tree, it.first, it.second, out) }
  }

  /**
   * Copies new and changed files of every chosen folder to the PC. Returns a short summary, or
   * null when another sync is already running.
   */
  suspend fun syncAll(context: Context, onStatus: (String) -> Unit = {}): String? {
    if (!lock.tryLock()) return null
    try {
      val list = roots(context)
      if (list.isEmpty()) return "No folders chosen yet"
      if (PcClient.syncPaused(device) == true) return "Sync is paused. Tap Resume to continue."
      var sent = 0
      var failed = 0
      for (root in list) {
        val tree = Uri.parse(root.uri)
        onStatus("Checking " + root.name + "…")
        val have = PcClient.syncIndex(device, root.name) ?: return "The PC cannot be reached. Is Tailscale on?"
        val items = ArrayList<Item>()
        try {
          walk(context, tree, DocumentsContract.getTreeDocumentId(tree), "", items)
        } catch (_: Exception) {
          failed++
          continue
        }
        for (item in items) {
          val old = have[item.path]
          val same = old != null && old.first == item.size && (item.modified == 0L || Math.abs(old.second - item.modified) < 3)
          if (same || item.size < 0) continue
          onStatus("Sending " + item.path)
          if (PcClient.syncPut(context, item.uri, device, root.name, item.path, item.size, item.modified)) sent++ else failed++
        }
      }
      if (failed == 0) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
          .putLong("last", System.currentTimeMillis()).apply()
      }
      return "Sent $sent file" + (if (sent == 1) "" else "s") + (if (failed > 0) ", $failed failed" else "")
    } finally {
      lock.unlock()
    }
  }

  /** Tells the person when nothing has synced for two days. At most one warning a day. */
  fun warnIfStale(context: Context) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (roots(context).isEmpty()) return
    val now = System.currentTimeMillis()
    val since = maxOf(prefs.getLong("last", 0L), prefs.getLong("added", now))
    val day = 24 * 3600 * 1000L
    if (now - since < 2 * day || now - prefs.getLong("warned", 0L) < day) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(
      NotificationChannel("syncwarn", "Sync warnings", NotificationManager.IMPORTANCE_DEFAULT)
    )
    val note =
      Notification.Builder(context, "syncwarn")
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("Folder sync")
        .setContentText("Nothing has reached the PC for " + ((now - since) / day) + " days. Is the PC on?")
        .setAutoCancel(true)
        .build()
    manager.notify(4711, note)
    prefs.edit().putLong("warned", now).apply()
  }

  fun lastSync(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last", 0L)
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    FolderSync.syncAll(applicationContext)
    FolderSync.warnIfStale(applicationContext)
    return Result.success()
  }
}
