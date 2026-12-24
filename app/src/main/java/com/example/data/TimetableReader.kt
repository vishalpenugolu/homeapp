package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Reads a timetable photo on the phone, with no PC involved. With a Gemini key it asks Gemini to
 * read the picture (best for grids); without one, or if that fails, it reads the text on the phone
 * itself and picks out lines like "09:00-10:00 Maths".
 */
object TimetableReader {
  private val TIME_LINE = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*[-–—to]+\s*(\d{1,2})[:.](\d{2})\s*(.*)$""")

  suspend fun read(context: Context, uri: Uri): Pair<Map<DayOfWeek, String>?, String?> =
    withContext(Dispatchers.IO) {
      val jpeg = PcClient.smallJpeg(context, uri) ?: return@withContext null to "Could not read that photo"
      var note: String? = null
      val key = HomeSettings.geminiKey.filter { it.code in 33..126 }
      if (key.isNotEmpty()) {
        val (days, problem) = viaGemini(key, HomeSettings.geminiModel, jpeg)
        if (days != null) return@withContext days to null
        note = problem
      }
      val (days, problem) = onDevice(jpeg)
      if (days != null) days to null else null to (problem ?: note ?: "No classes found")
    }

  private fun viaGemini(key: String, rawModel: String, jpeg: ByteArray): Pair<Map<DayOfWeek, String>?, String?> {
    val prompt =
      "This is a photo of a weekly class timetable. Return only JSON shaped like " +
        "{\"MONDAY\":[\"09:00-10:00 Subject @ Room\"],\"TUESDAY\":[...]} using the 24 hour clock. " +
        "Use only the days that have classes. Leave out @ Room when no room is shown. " +
        "Keep subject names short as written."
    val models = listOf(rawModel.trim().removePrefix("models/").ifEmpty { "gemini-2.5-flash" }, "gemini-2.5-flash", "gemini-2.5-flash-lite").distinct()
    var problem: String? = null
    for (model in models) {
      try {
        val body =
          JSONObject()
            .put(
              "contents",
              JSONArray()
                .put(
                  JSONObject()
                    .put(
                      "parts",
                      JSONArray()
                        .put(JSONObject().put("text", prompt))
                        .put(
                          JSONObject()
                            .put(
                              "inline_data",
                              JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP)),
                            ),
                        ),
                    ),
                ),
            )
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 90000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-goog-api-key", key)
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
          problem = "Gemini could not read it (error $code)"
          continue
        }
        val parts = JSONObject(text).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        val json = JSONObject(sb.toString().trim().removePrefix("```json").removeSuffix("```").trim())
        val out = LinkedHashMap<DayOfWeek, String>()
        for (day in DayOfWeek.entries) {
          val arr = json.optJSONArray(day.name) ?: continue
          val lines = (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() }
          if (lines.isNotEmpty()) out[day] = lines.joinToString("\n")
        }
        if (out.isNotEmpty()) return out to null
        problem = "Gemini found no classes"
      } catch (_: Exception) {
        problem = "Could not reach Gemini"
      }
    }
    return null to problem
  }

  private suspend fun onDevice(jpeg: ByteArray): Pair<Map<DayOfWeek, String>?, String?> {
    val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null to "Could not read that photo"
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val lines =
      try {
        suspendCancellableCoroutine<List<String>> { cont ->
          recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { r -> cont.resume(r.textBlocks.flatMap { b -> b.lines.map { it.text } }) }
            .addOnFailureListener { cont.resume(emptyList()) }
        }
      } finally {
        recognizer.close()
      }
    if (lines.isEmpty()) return null to "No text found in the photo"
    val out = LinkedHashMap<DayOfWeek, MutableList<String>>()
    var day: DayOfWeek? = null
    for (raw in lines) {
      val line = raw.trim()
      val named = DayOfWeek.entries.firstOrNull { d ->
        val n = d.name.lowercase()
        line.lowercase().let { it == n || it == n.take(3) || it.startsWith(n) || it.startsWith(n.take(3) + " ") || it.startsWith(n.take(3) + ".") }
      }
      if (named != null) { day = named; continue }
      val m = TIME_LINE.find(line) ?: continue
      val d = day ?: continue
      val rest = m.groupValues[5].trim()
      if (rest.isEmpty()) continue
      fun t(h: String, mi: String) = "%02d:%s".format(h.toInt(), mi)
      out.getOrPut(d) { mutableListOf() }.add("${t(m.groupValues[1], m.groupValues[2])}-${t(m.groupValues[3], m.groupValues[4])} $rest")
    }
    if (out.isEmpty()) return null to "Could not find classes by text. Add a Gemini key in settings for grid timetables, or use Add class."
    return out.mapValues { it.value.joinToString("\n") } to null
  }
}
