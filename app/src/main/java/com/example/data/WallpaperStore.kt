package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** The picture used as the wallpaper (from the gallery or the web), and how much it is dimmed. */
object WallpaperStore {
  var image by mutableStateOf<ImageBitmap?>(null)
  var useImage by mutableStateOf(false)
  var dim by mutableIntStateOf(35)

  private const val PREFS = "home_look"
  private fun file(context: Context) = File(context.filesDir, "wallpaper.jpg")

  fun init(context: Context) {
    val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    dim = p.getInt("wallDim", 35).coerceIn(0, 85)
    val f = file(context)
    image = if (f.exists()) decode(f) else null
    useImage = p.getBoolean("wallUseImage", false) && image != null
  }

  fun saveFlags(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("wallDim", dim).putBoolean("wallUseImage", useImage).apply()
  }

  private fun decode(f: File): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
    return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
  }

  private fun store(context: Context, bmp: Bitmap): Boolean =
    try {
      val scale = minOf(1f, 2000f / maxOf(bmp.width, bmp.height))
      val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
      file(context).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
      image = out.asImageBitmap()
      useImage = true
      saveFlags(context)
      true
    } catch (_: Exception) {
      false
    }

  fun setFromUri(context: Context, uri: Uri): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return false
    return store(context, bmp)
  }

  fun clear(context: Context) {
    file(context).delete()
    image = null
    useImage = false
    saveFlags(context)
  }

  // ---- Web search on Wikimedia Commons (free, no key). ----
  data class Hit(val title: String, val thumb: String, val full: String? = null)

  /** Why the last request failed, shown to the person when nothing is found. */
  @Volatile var lastError: String = ""

  private fun get(url: String): ByteArray? =
    try {
      val c = URL(url).openConnection() as HttpURLConnection
      c.connectTimeout = 10000
      c.readTimeout = 25000
      c.instanceFollowRedirects = true
      c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) HomeLauncher/1.0 (personal launcher wallpaper search; contact: vishalpenugolu@users.noreply.github.com)")
      if (c.responseCode in 200..299) c.inputStream.use { it.readBytes() } else {
        lastError = "${URL(url).host}: HTTP ${c.responseCode}"
        null
      }
    } catch (e: Exception) {
      lastError = "${runCatching { URL(url).host }.getOrDefault("?")}: ${e.javaClass.simpleName}"
      null
    }

  /** Tall, large pictures first from Openverse (many free sources), then Wikimedia Commons as a back-up. */
  fun search(query: String): List<Hit> {
    val out = ArrayList<Hit>()
    val enc = java.net.URLEncoder.encode(query, "UTF-8")
    try {
      val body = get("https://api.openverse.org/v1/images/?q=$enc&page_size=24&aspect_ratio=tall&size=large")
        ?: get("https://api.openverse.org/v1/images/?q=$enc&page_size=24")
      val arr = body?.let { JSONObject(String(it)).optJSONArray("results") }
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val thumb = o.optString("thumbnail").ifEmpty { o.optString("url") }
          if (thumb.isNotEmpty()) out.add(Hit(o.optString("title"), thumb, o.optString("url").ifEmpty { null }))
        }
      }
    } catch (_: Exception) {}
    if (out.isEmpty()) {
      try {
        val q = java.net.URLEncoder.encode("$query filetype:bitmap", "UTF-8")
        val body =
          get("https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=30&gsrsearch=$q&prop=imageinfo&iiprop=url%7Csize&iiurlwidth=360")
        val pages = body?.let { JSONObject(String(it)).optJSONObject("query")?.optJSONObject("pages") }
        if (pages != null) {
          for (k in pages.keys()) {
            val p = pages.getJSONObject(k)
            val info = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            if (info.optInt("width") < 600) continue
            val thumb = info.optString("thumburl")
            if (thumb.isNotEmpty()) out.add(Hit(p.optString("title"), thumb, null))
          }
        }
      } catch (_: Exception) {}
    }
    if (out.isEmpty()) {
      // Last resort: keyword photo service (no key). Every number gives a different picture.
      val k = java.net.URLEncoder.encode(query.trim().replace(" ", ","), "UTF-8")
      for (i in 1..12) out.add(Hit("$query $i", "https://loremflickr.com/300/420/$k?lock=$i", "https://loremflickr.com/1080/1920/$k?lock=$i"))
    }
    return out
  }

  private fun decodeSampled(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2600) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
  }

  fun thumbnail(url: String): ImageBitmap? = get(url)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }

  /** Downloads a larger copy of the chosen picture and uses it as the wallpaper. */
  fun setFromWeb(context: Context, hit: Hit): Boolean {
    hit.full?.let { url ->
      val bytes = get(url)
      val bmp = bytes?.let { decodeSampled(it) }
      if (bmp != null) return store(context, bmp)
    }
    // Wikimedia: ask for a 1600 px copy by title; otherwise use the preview itself.
    if (hit.title.startsWith("File:")) {
      val t = java.net.URLEncoder.encode(hit.title, "UTF-8")
      val body = get("https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=imageinfo&iiprop=url&iiurlwidth=1600&titles=$t")
      val pages = body?.let { JSONObject(String(it)).optJSONObject("query")?.optJSONObject("pages") }
      val url = pages?.keys()?.asSequence()?.mapNotNull { pages.getJSONObject(it).optJSONArray("imageinfo")?.optJSONObject(0)?.optString("thumburl") }?.firstOrNull { it.isNotEmpty() }
      if (url != null) get(url)?.let { b -> decodeSampled(b)?.let { return store(context, it) } }
    }
    val bytes = get(hit.thumb) ?: return false
    return decodeSampled(bytes)?.let { store(context, it) } ?: false
  }
}
