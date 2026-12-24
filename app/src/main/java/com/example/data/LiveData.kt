package com.example.data

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/**
 * Real-time facts fetched straight from free public sources on the phone (sports scores, weather,
 * exchange rates, crypto prices), so the AI can state them instead of telling you to check an app.
 */
object LiveData {
  private val SPORT_WORDS = Regex("""\b(score|scores|live|vs|v|versus|result|results|match|won|win|fixture|playing|game|goal|goals|final)\b""")
  private val STOP = setOf("live", "score", "scores", "vs", "versus", "result", "results", "match", "the", "and", "who", "won", "win", "game", "today", "now", "what", "whats", "is", "in", "of", "for", "cup", "league", "final", "goal", "goals", "playing", "fixture", "super", "italy", "italian", "england", "english", "spain", "spanish", "germany", "german", "france", "french")

  // ESPN public scoreboards: (path, readable name)
  private val LEAGUES =
    listOf(
      "soccer/ita.super_cup" to "Italian Super Cup", "soccer/ita.1" to "Serie A", "soccer/ita.coppa_italia" to "Coppa Italia",
      "soccer/eng.1" to "Premier League", "soccer/eng.fa" to "FA Cup", "soccer/eng.league_cup" to "EFL Cup", "soccer/eng.2" to "Championship",
      "soccer/esp.1" to "La Liga", "soccer/esp.super_cup" to "Spanish Super Cup", "soccer/esp.copa_del_rey" to "Copa del Rey",
      "soccer/ger.1" to "Bundesliga", "soccer/fra.1" to "Ligue 1", "soccer/uefa.champions" to "Champions League",
      "soccer/uefa.europa" to "Europa League", "soccer/uefa.europa.conf" to "Conference League", "soccer/uefa.nations" to "Nations League",
      "soccer/fifa.world" to "World Cup", "soccer/fifa.cwc" to "Club World Cup", "soccer/usa.1" to "MLS", "soccer/ind.1" to "Indian Super League",
      "soccer/sau.1" to "Saudi Pro League", "soccer/ned.1" to "Eredivisie", "soccer/por.1" to "Primeira Liga",
      "basketball/nba" to "NBA", "football/nfl" to "NFL", "baseball/mlb" to "MLB", "hockey/nhl" to "NHL",
    )

  private fun get(url: String, timeout: Int = 6000): String? =
    try {
      val c = URL(url).openConnection() as HttpURLConnection
      c.connectTimeout = timeout
      c.readTimeout = timeout
      c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
      if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (_: Exception) {
      null
    }

  /** Live facts for this question, or an empty string when none apply. */
  suspend fun build(question: String): String {
    val q = question.lowercase().trim()
    if (q.isEmpty()) return ""
    val parts = ArrayList<String>()
    coroutineScope {
      val jobs = ArrayList<kotlinx.coroutines.Deferred<String>>()
      if (SPORT_WORDS.containsMatchIn(q)) jobs.add(async(kotlinx.coroutines.Dispatchers.IO) { sports(q) })
      if (Regex("""\b(weather|temperature|rain|forecast|humid)\b""").containsMatchIn(q)) jobs.add(async(kotlinx.coroutines.Dispatchers.IO) { weather(q) })
      if (Regex("""\b(bitcoin|btc|ethereum|eth|dogecoin|solana)\b""").containsMatchIn(q)) jobs.add(async(kotlinx.coroutines.Dispatchers.IO) { crypto(q) })
      if (Regex("""\b[a-z]{3}\s+(to|in)\s+[a-z]{3}\b""").containsMatchIn(q) || q.contains("exchange rate") || q.contains("dollar") && q.contains("rupee"))
        jobs.add(async(kotlinx.coroutines.Dispatchers.IO) { currency(q) })
      parts.addAll(jobs.awaitAll())
    }
    return parts.filter { it.isNotBlank() }.joinToString(" ")
  }

  private fun sports(q: String): String {
    val tokens = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in STOP }
    if (tokens.isEmpty()) return ""
    val fmt = DateTimeFormatter.ofPattern("yyyyMMdd")
    val today = LocalDate.now()
    val range = "${today.minusDays(1).format(fmt)}-${today.plusDays(1).format(fmt)}"
    val found = java.util.concurrent.ConcurrentLinkedQueue<String>()
    val threads =
      LEAGUES.map { (path, name) ->
        Thread {
          val body = get("https://site.api.espn.com/apis/site/v2/sports/$path/scoreboard?dates=$range") ?: return@Thread
          try {
            val events = JSONObject(body).optJSONArray("events") ?: return@Thread
            for (i in 0 until events.length()) {
              val ev = events.getJSONObject(i)
              val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
              val teams = comp.optJSONArray("competitors") ?: continue
              val names = (0 until teams.length()).map { teams.getJSONObject(it).optJSONObject("team")?.optString("displayName").orEmpty() }
              val joined = (names + ev.optString("name")).joinToString(" ").lowercase()
              if (tokens.none { joined.contains(it) }) continue
              val status = ev.optJSONObject("status")
              val type = status?.optJSONObject("type")
              val state = type?.optString("description").orEmpty()
              val detail = type?.optString("shortDetail").orEmpty()
              val clock = status?.optString("displayClock").orEmpty()
              val score = (0 until teams.length()).joinToString(" - ") { i2 ->
                val t = teams.getJSONObject(i2)
                (t.optJSONObject("team")?.optString("displayName").orEmpty()) + " " + t.optString("score", "")
              }
              found.add("[$name] $score, status: $state ${if (state.equals("In Progress", true) || state.contains("Half", true)) "(clock $clock)" else ""} $detail, kickoff ${ev.optString("date")}".replace("  ", " "))
            }
          } catch (_: Exception) {}
        }.also { it.start() }
      }
    threads.forEach { it.join(7000) }
    return if (found.isEmpty()) "" else "LIVE SCORES from ESPN just now (state these exactly): " + found.take(6).joinToString(" | ") + "."
  }

  private fun weather(q: String): String {
    val place = Regex("""\b(?:in|at|for)\s+([a-z .'-]{2,40})""").find(q)?.groupValues?.get(1)?.trim()
      ?.replace(Regex("""\b(today|now|tomorrow|right now|please|this week)\b.*"""), "")?.trim().orEmpty()
    if (place.isEmpty()) return ""
    val geo = get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + java.net.URLEncoder.encode(place, "UTF-8")) ?: return ""
    val hit = JSONObject(geo).optJSONArray("results")?.optJSONObject(0) ?: return ""
    val lat = hit.optDouble("latitude")
    val lon = hit.optDouble("longitude")
    val body =
      get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=3")
        ?: return ""
    val j = JSONObject(body)
    val cur = j.optJSONObject("current") ?: return ""
    val d = j.optJSONObject("daily")
    val days = d?.optJSONArray("time")
    val outlook =
      if (days == null) "" else (0 until days.length()).joinToString("; ") {
        "${days.getString(it)}: ${d.getJSONArray("temperature_2m_min").optDouble(it)}-${d.getJSONArray("temperature_2m_max").optDouble(it)}C, rain chance ${d.getJSONArray("precipitation_probability_max").optInt(it)}%"
      }
    return "LIVE WEATHER for ${hit.optString("name")} from Open-Meteo just now: ${cur.optDouble("temperature_2m")}C (feels ${cur.optDouble("apparent_temperature")}C), humidity ${cur.optInt("relative_humidity_2m")}%, wind ${cur.optDouble("wind_speed_10m")} km/h, rain now ${cur.optDouble("precipitation")} mm. Next days: $outlook."
  }

  private fun crypto(q: String): String {
    val ids = listOf("bitcoin" to listOf("bitcoin", "btc"), "ethereum" to listOf("ethereum", "eth"), "dogecoin" to listOf("dogecoin"), "solana" to listOf("solana"))
      .filter { (_, words) -> words.any { q.contains(it) } }.map { it.first }
    if (ids.isEmpty()) return ""
    val body = get("https://api.coingecko.com/api/v3/simple/price?vs_currencies=usd,inr&ids=" + ids.joinToString(",")) ?: return ""
    val j = JSONObject(body)
    return "LIVE CRYPTO PRICES from CoinGecko just now: " + ids.joinToString("; ") { id ->
      val o = j.optJSONObject(id)
      "$id = ${o?.optDouble("usd")} USD, ${o?.optDouble("inr")} INR"
    } + "."
  }

  private fun currency(q: String): String {
    val m = Regex("""\b([a-z]{3})\s+(?:to|in)\s+([a-z]{3})\b""").find(q)
    val from = (m?.groupValues?.get(1) ?: if (q.contains("dollar")) "usd" else "usd").uppercase()
    val to = (m?.groupValues?.get(2) ?: "inr").uppercase()
    val body = get("https://open.er-api.com/v6/latest/$from") ?: return ""
    val rate = JSONObject(body).optJSONObject("rates")?.optDouble(to) ?: return ""
    if (rate.isNaN() || rate == 0.0) return ""
    return "LIVE EXCHANGE RATE from open.er-api.com just now: 1 $from = $rate $to."
  }
}
