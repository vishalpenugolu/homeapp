package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A file or folder on the PC. [path] is relative to the PC's files folder. */
/** One item in a folder on the PC. [modified] is in milliseconds. */
data class PcEntry(val name: String, val isFolder: Boolean, val size: Long, val modified: Long, val path: String = "")

/** A folder on the PC: [path] and [parent] are PC paths ("@roots" is the list of places, null parent = top). */
data class PcListing(val path: String, val parent: String?, val entries: List<PcEntry>)

data class PcFile(val name: String, val path: String, val isFolder: Boolean)

/** The song the PC is playing. [volume] is 0 to 100. */
data class PcPlayer(val title: String, val paused: Boolean, val volume: Int)

/** Everything the PC reports in one check. */
data class PcStatus(val tasks: List<String>, val player: PcPlayer?)

/** Talks to the PC's control server (reachable only with Tailscale on). */
object PcClient {
  const val HOST = "debassist.tail5a36ae.ts.net"
  const val PAGE_URL = "https://$HOST/"
  const val TERMINAL_URL = "https://$HOST:8443/"

  /** Makes the terminal refit once after a resize settles instead of on every pixel of the keyboard animation. */
  /** After the phone app was in the background the terminal's connection is dropped: reconnect by itself. */
  const val TERMINAL_RECONNECT_JS =
    "(function(){if(window.__rc)return;window.__rc=1;function go(){setTimeout(function(){" +
      "if(/Reconnect/i.test(document.body.innerText||'')){var t=document.querySelector('.xterm-helper-textarea')||document;" +
      "['keydown','keyup'].forEach(function(n){t.dispatchEvent(new KeyboardEvent(n,{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}))})}},600)}" +
      "document.addEventListener('visibilitychange',function(){if(!document.hidden)go()});window.addEventListener('focus',go);window.addEventListener('pageshow',go)})()"

  const val TERMINAL_RESIZE_JS =
    "(function(){if(window.__dr)return;window.__dr=1;var t;" +
      "window.addEventListener('resize',function(e){if(e.__re)return;e.stopImmediatePropagation();" +
      "clearTimeout(t);t=setTimeout(function(){var v=new Event('resize');v.__re=1;window.dispatchEvent(v)},200)},true)})()"

  /** What the PC is doing now, or null if it cannot be reached. */
  suspend fun status(): PcStatus? {
    val json = request("task") ?: return null
    val array = json.optJSONArray("tasks")
    val tasks = if (array == null) emptyList() else List(array.length()) { array.getString(it) }
    val now = json.optJSONObject("player")
    val player =
      now?.let { PcPlayer(it.optString("title"), it.optBoolean("paused"), it.optInt("volume", 80)) }
    return PcStatus(tasks, player)
  }

  /**
   * Sends a photo of a timetable to the PC to be read. Returns the lines for each day, or a short
   * reason in the second part when it did not work.
   */
  suspend fun timetableFromPhoto(
    context: Context,
    uri: Uri,
  ): Pair<Map<DayOfWeek, String>?, String?> = TimetableReader.read(context, uri)

  /** The photo scaled down to about 1800 pixels and turned upright, as JPEG bytes. */
  internal fun smallJpeg(context: Context, uri: Uri): ByteArray? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1800) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    var bitmap =
      resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val turn =
      try {
        resolver.openInputStream(uri)?.use {
          when (
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
          ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      } catch (_: Exception) {
        0f
      }
    if (turn != 0f) {
      val matrix = Matrix().apply { postRotate(turn) }
      bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
    return out.toByteArray()
  }

  /** The files and folders inside [dir] (empty for the top folder), or null if unreachable. */
  suspend fun list(dir: String): List<PcEntry>? = browse(dir)?.entries

  /** Like [list] but also says where the folder really is and what its parent is. */
  suspend fun browse(dir: String): PcListing? {
    val json = request("x/ls?path=" + URLEncoder.encode(dir, "UTF-8")) ?: return null
    val array = json.optJSONArray("items") ?: return null
    val entries =
      List(array.length()) {
        val item = array.getJSONObject(it)
        PcEntry(
          item.getString("name"),
          item.optBoolean("folder"),
          item.optLong("size"),
          item.optLong("mtime"),
          item.optString("path"),
        )
      }
    val parent = if (json.isNull("parent")) null else json.optString("parent")
    return PcListing(json.optString("path", dir), parent, entries)
  }

  /** Folder and file changes: action is "mkdir", "delete" or "rename". */
  suspend fun change(action: String, path: String, to: String = ""): Boolean =
    when (action) {
      "mkdir" -> request("x/mkdir", JSONObject().put("path", path).put("name", to))
      "rename" -> request("x/rename", JSONObject().put("path", path).put("to", to))
      else -> request("x/delete", JSONObject().put("paths", org.json.JSONArray().put(path)))
    } != null

  /** Where the PC puts a synced folder, or null if it cannot be reached. */
  suspend fun syncDest(device: String, folder: String): String? =
    request("sync_dest?device=" + URLEncoder.encode(device, "UTF-8") + "&folder=" + URLEncoder.encode(folder, "UTF-8"))
      ?.optString("dest")

  /** True when syncing is paused for this device (from the phone, the PC page or the laptop window). */
  suspend fun syncPaused(device: String): Boolean? =
    request("sync_pause?device=" + URLEncoder.encode(device, "UTF-8"))?.optBoolean("paused")

  suspend fun setSyncPaused(device: String, paused: Boolean): Boolean =
    request("sync_pause", JSONObject().put("device", device).put("paused", paused)) != null

  /** Changes where a synced folder lives on the PC; the PC moves the files already there. */
  suspend fun setSyncDest(device: String, folder: String, dest: String): String? =
    request("sync_dest", JSONObject().put("device", device).put("folder", folder).put("dest", dest))
      ?.optString("reply")

  /** The address that downloads a file from the PC. */
  fun downloadUrl(path: String): String = PAGE_URL + "x/dl?path=" + URLEncoder.encode(path, "UTF-8")

  private fun encodePath(path: String): String =
    path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

  /** Copies a file from the PC into [target]. */
  suspend fun download(path: String, target: File): Boolean =
    withContext(Dispatchers.IO) {
      val partial = File(target.path + ".part")
      try {
        val connection =
          URL(downloadUrl(path)).openConnection() as HttpURLConnection
        try {
          connection.connectTimeout = 8_000
          connection.readTimeout = 60_000
          if (connection.responseCode != 200) return@withContext false
          connection.inputStream.use { input -> partial.outputStream().use { input.copyTo(it) } }
          partial.renameTo(target)
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        partial.delete()
        false
      }
    }

  /** Sends [file] to the PC folder [dir], replacing a file with the same name. */
  suspend fun uploadFile(dir: String, name: String, file: File): Boolean =
    withContext(Dispatchers.IO) {
      try {
        val query =
          "upload_raw?overwrite=1&dir=" + URLEncoder.encode(dir, "UTF-8") + "&name=" +
            URLEncoder.encode(name, "UTF-8")
        val connection = URL(PAGE_URL + query).openConnection() as HttpURLConnection
        try {
          connection.connectTimeout = 8_000
          connection.readTimeout = 60_000
          connection.requestMethod = "POST"
          connection.doOutput = true
          connection.setFixedLengthStreamingMode(file.length())
          connection.setRequestProperty("Content-Type", "application/octet-stream")
          connection.setRequestProperty("X-App", "1")
          file.inputStream().use { input -> connection.outputStream.use { input.copyTo(it) } }
          connection.responseCode == 200
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        false
      }
    }

  /** Keeps a copy of the launcher backup on the PC. */
  suspend fun saveBackup(json: String): Boolean = request("phone/backup", JSONObject(json)) != null

  /** The backup kept on the PC, or null when there is none or the PC cannot be reached. */
  suspend fun loadBackup(): String? = request("phone/backup")?.toString()

  /** Picture search done by the PC (its internet is more reliable than the phone's). */
  suspend fun wallSearch(query: String): List<WallpaperStore.Hit> {
    val enc = java.net.URLEncoder.encode(query, "UTF-8")
    val arr = request("wall/search?q=$enc", null, 40_000)?.optJSONArray("results") ?: return emptyList()
    return List(arr.length()) {
      val o = arr.getJSONObject(it)
      WallpaperStore.Hit(o.optString("title"), PAGE_URL + o.optString("thumb"), PAGE_URL + o.optString("full"))
    }
  }

  /** Asks the PC to play a shared YouTube link. */
  suspend fun playLink(url: String): String? =
    request("play_link", JSONObject().put("url", url))?.optString("reply")

  /**
   * Sends one file from the phone to the PC's "From phone" folder. Returns null when it worked,
   * otherwise a short reason.
   */
  suspend fun upload(
    context: Context,
    uri: Uri,
    dir: String = "From phone",
    onProgress: (Float) -> Unit,
  ): String? =
    withContext(Dispatchers.IO) {
      var temp: File? = null
      try {
        var name = "shared file"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameColumn >= 0 && !cursor.isNull(nameColumn)) name = cursor.getString(nameColumn)
            if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) size = cursor.getLong(sizeColumn)
          }
        }
        var source: () -> java.io.InputStream? = { context.contentResolver.openInputStream(uri) }
        if (size < 0) {
          // The size is unknown, so copy to a temporary file first to learn it.
          val copy = File.createTempFile("share", null, context.cacheDir)
          temp = copy
          source().use { input ->
            if (input == null) return@withContext "Could not read the file"
            copy.outputStream().use { input.copyTo(it) }
          }
          size = copy.length()
          source = { copy.inputStream() }
        }
        val query =
          "upload_raw?name=" + URLEncoder.encode(name, "UTF-8") + "&dir=" + URLEncoder.encode(dir, "UTF-8")
        val connection = URL(PAGE_URL + query).openConnection() as HttpURLConnection
        try {
          connection.connectTimeout = 8_000
          connection.readTimeout = 60_000
          connection.requestMethod = "POST"
          connection.doOutput = true
          connection.setFixedLengthStreamingMode(size)
          connection.setRequestProperty("Content-Type", "application/octet-stream")
          connection.setRequestProperty("X-App", "1")
          val input = source() ?: return@withContext "Could not read the file"
          input.use { stream ->
            connection.outputStream.use { out ->
              val buffer = ByteArray(64 * 1024)
              var sent = 0L
              while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                sent += count
                if (size > 0) onProgress(sent.toFloat() / size)
              }
            }
          }
          if (connection.responseCode == 200) null else "The PC refused the file"
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        "Could not reach the PC. Is Tailscale on?"
      } finally {
        temp?.delete()
      }
    }

  /** What the PC already holds for a synced folder: relative path to (size, modified seconds). */
  suspend fun syncIndex(device: String, folder: String): Map<String, Pair<Long, Long>>? {
    val files =
      request(
          "sync_index?device=" + URLEncoder.encode(device, "UTF-8") + "&folder=" + URLEncoder.encode(folder, "UTF-8"),
          readTimeoutMs = 60_000,
        )
        ?.optJSONObject("files") ?: return null
    val found = HashMap<String, Pair<Long, Long>>()
    for (key in files.keys()) {
      val pair = files.getJSONArray(key)
      found[key] = Pair(pair.getLong(0), pair.getLong(1))
    }
    return found
  }

  /** Sends one file of a synced folder to the PC, keeping its subfolder. True when it worked. */
  suspend fun syncPut(
    context: Context,
    uri: Uri,
    device: String,
    folder: String,
    path: String,
    size: Long,
    modifiedSeconds: Long,
  ): Boolean =
    withContext(Dispatchers.IO) {
      try {
        val query =
          "sync_put?device=" + URLEncoder.encode(device, "UTF-8") + "&folder=" + URLEncoder.encode(folder, "UTF-8") +
            "&path=" + URLEncoder.encode(path, "UTF-8") + "&mtime=" + modifiedSeconds
        val connection = URL(PAGE_URL + query).openConnection() as HttpURLConnection
        try {
          connection.connectTimeout = 8_000
          connection.readTimeout = 120_000
          connection.requestMethod = "POST"
          connection.doOutput = true
          connection.setFixedLengthStreamingMode(size)
          connection.setRequestProperty("Content-Type", "application/octet-stream")
          connection.setRequestProperty("X-App", "1")
          val input = context.contentResolver.openInputStream(uri) ?: return@withContext false
          input.use { stream -> connection.outputStream.use { out -> stream.copyTo(out, 64 * 1024) } }
          connection.responseCode == 200
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        false
      }
    }

  /** Sends a command to the assistant and returns its reply, or null on failure. */
  suspend fun command(text: String): String? =
    request("cmd", JSONObject().put("text", text), readTimeoutMs = 120_000)?.optString("reply")

  /** What the PC answered, and what it wants the phone to show or play next. */
  data class PcAnswer(
    val reply: String,
    val openPath: String? = null,
    val phoneIds: List<String> = emptyList(),
    val phoneShuffle: Boolean = false,
    val findQuery: String? = null,
    val findKind: String = "",
  )

  suspend fun commandFull(text: String): PcAnswer? {
    val json = request("cmd", JSONObject().put("text", text), readTimeoutMs = 120_000) ?: return null
    val ids = json.optJSONObject("phone")?.optJSONArray("ids")
    val find = json.optJSONObject("find")
    return PcAnswer(
      reply = json.optString("reply"),
      openPath = json.optJSONObject("open")?.optString("path"),
      phoneIds = if (ids == null) emptyList() else List(ids.length()) { ids.getString(it) },
      phoneShuffle = json.optJSONObject("phone")?.optBoolean("shuffle") ?: false,
      findQuery = find?.optString("q"),
      findKind = find?.optString("kind") ?: "",
    )
  }

  /** Files whose names match, or null if the PC could not answer. */
  suspend fun search(query: String): List<PcFile>? {
    // Searches every folder the PC lets you browse, not only the media folder.
    val array =
      request("x/search?q=" + URLEncoder.encode(query, "UTF-8"))?.optJSONArray("items") ?: return null
    return List(minOf(array.length(), 40)) {
      val item = array.getJSONObject(it)
      PcFile(item.getString("name"), item.getString("path"), item.optBoolean("folder"))
    }
  }

  /** [action] is "play" or "delete". */
  suspend fun fileAction(path: String, action: String): String? =
    request("file", JSONObject().put("name", path).put("action", action))?.optString("reply")

  private suspend fun request(
    path: String,
    body: JSONObject? = null,
    readTimeoutMs: Int = 10_000,
  ): JSONObject? =
    withContext(Dispatchers.IO) {
      try {
        val connection = URL(PAGE_URL + path).openConnection() as HttpURLConnection
        try {
          connection.connectTimeout = 6_000
          connection.readTimeout = readTimeoutMs
          if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            // The PC rejects requests without this, so other websites cannot control it.
            connection.setRequestProperty("X-App", "1")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
          }
          if (connection.responseCode != 200) {
            null
          } else {
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
          }
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        null
      }
    }
}
