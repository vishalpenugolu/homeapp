package com.example.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Asks Gemini straight from the phone, with Google search switched on for fresh facts. */
object GeminiClient {
  data class Turn(val fromUser: Boolean, val text: String)

  private class Reply(val code: Int, val body: String)

  /** Only the characters a key can contain: pasted text often carries spaces, new lines or hidden marks. */
  private fun cleanKey(key: String) = key.filter { it.code in 33..126 }

  private fun errorMessage(body: String): String =
    try {
      JSONObject(body).getJSONObject("error").optString("message")
    } catch (_: Exception) {
      ""
    }

  private fun call(key: String, model: String, history: List<Turn>, withSearch: Boolean, webContext: String? = null): Reply {
    val contents = JSONArray()
    for (t in history) {
      contents.put(
        JSONObject()
          .put("role", if (t.fromUser) "user" else "model")
          .put("parts", JSONArray().put(JSONObject().put("text", t.text))),
      )
    }
    val body =
      JSONObject()
        .put("contents", contents)
        .put(
          "systemInstruction",
          JSONObject()
            .put(
              "parts",
              JSONArray()
                .put(
                  JSONObject()
                    .put(
                      "text",
                      "You answer on a phone home screen. Be short and clear: at most 4 sentences unless asked for more. Plain text only, no markdown. " +
                        "The current date and time is " + java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm (zzzz)")) + ". " +
                        "For anything that changes (news, prices, scores, weather, who holds a role) use live information, never memory. If live data is given below, state its numbers directly and never tell the person to check another app." +
                        (if (webContext.isNullOrBlank()) "" else " Live data fetched just now, use it and say which source: " + webContext),
                    ),
                ),
            ),
        )
    if (withSearch) body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
    val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
    conn.requestMethod = "POST"
    conn.connectTimeout = 15000
    conn.readTimeout = 45000
    conn.doOutput = true
    conn.setRequestProperty("Content-Type", "application/json")
    conn.setRequestProperty("x-goog-api-key", key)
    conn.outputStream.use { it.write(body.toString().toByteArray()) }
    val code = conn.responseCode
    val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
    return Reply(code, text)
  }

  /** Returns the answer, or a short plain message saying what went wrong, with Gemini's own words. */
  suspend fun ask(rawKey: String, rawModel: String, history: List<Turn>): String =
    withContext(Dispatchers.IO) {
      val key = cleanKey(rawKey)
      if (key.isEmpty()) return@withContext "Add your Gemini key first: long-press the :: button, then Search and AI."
      val first = rawModel.trim().removePrefix("models/").ifEmpty { "gemini-2.5-flash" }
      // If the chosen model is busy, out of free quota or unknown, quietly try the usual ones.
      val models = listOf(first, "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash").distinct()
      try {
        var reply: Reply? = null
        var live: String? = null
        // Facts that can be fetched exactly (scores, weather, rates) are handed over for every attempt.
        val lastQuestion = history.lastOrNull { it.fromUser }?.text.orEmpty()
        val liveData = LiveData.build(lastQuestion)
        var firstFailure: Reply? = null
        for (model in models) {
          var r = call(key, model, history, withSearch = true, webContext = liveData.ifBlank { null })
          // Web search can be unavailable on the free plan or on some models: ask without it.
          if (r.code in listOf(400, 403, 429, 503) && !errorMessage(r.body).contains("API key", ignoreCase = true)) {
            // Gemini web search is not available on this key: fetch live results on the phone and hand them over.
            if (live == null) live = WebSnippets.fetch(lastQuestion)
            r = call(key, model, history, withSearch = false, webContext = (liveData + " " + live).trim())
          }
          if (r.code in 200..299) {
            reply = r
            break
          }
          if (firstFailure == null) firstFailure = r
          if (r.code !in listOf(404, 429, 500, 503, 400)) break
          if (r.code == 400 && errorMessage(r.body).contains("API key", ignoreCase = true)) break
        }
        val model = first
        val failed = reply ?: firstFailure!!
        reply = reply ?: failed
        if (reply.code !in 200..299) {
          val why = errorMessage(reply.body).take(200)
          return@withContext when (reply.code) {
            429 -> "Gemini says the free limit is used up for now (${why.take(120)}). Try again in a minute."
            404 -> "Gemini does not know the model \"$model\". Change it in settings, for example gemini-2.5-flash."
            400, 401, 403 -> {
              val shape = " (the key I sent has ${key.length} characters and starts with \"${key.take(4)}\")"
              "Gemini says: $why".trim() + if (why.contains("key", ignoreCase = true)) shape else ""
            }
            else -> "Gemini error ${reply.code}. $why".trim()
          }
        }
        val parts = JSONObject(reply.body).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val out = StringBuilder()
        for (i in 0 until parts.length()) out.append(parts.getJSONObject(i).optString("text"))
        out.toString().trim().ifEmpty { "No answer came back. Try rephrasing." }
      } catch (_: java.io.IOException) {
        "Could not reach Gemini. Check your internet connection."
      } catch (_: Exception) {
        "Gemini answered, but the answer could not be read. Try again."
      }
    }
}

/** Live web results fetched on the phone, used when Gemini web search is not allowed on the key. */
object WebSnippets {
  fun fetch(query: String): String {
    if (query.isBlank()) return ""
    return try {
      val url = URL("https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(query, "UTF-8"))
      val conn = url.openConnection() as HttpURLConnection
      conn.connectTimeout = 8000
      conn.readTimeout = 10000
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
      val html = conn.inputStream.bufferedReader().use { it.readText() }
      val titles = Regex("""class="result__a"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL).findAll(html).map { clean(it.groupValues[1]) }.toList()
      val snippets = Regex("""class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL).findAll(html).map { clean(it.groupValues[1]) }.toList()
      titles.zip(snippets).take(6).joinToString(" | ") { (t, s) -> "$t: $s" }
    } catch (_: Exception) {
      ""
    }
  }

  private fun clean(s: String) =
    s.replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()
}
