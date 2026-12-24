package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Saves the launcher's settings (theme, layout, tasks, timetable, pins) as one text file, and
 * puts them back after a reinstall. The Gemini key is left out so it never leaves the phone.
 */
object Backup {
  private const val VERSION = 1
  private val SKIP_PREFIX = listOf("androidx", "com.", "WebView", "foldersync", "share")
  private val NEVER = setOf("geminiKey")

  private fun names(context: Context): List<String> {
    val dir = File(context.applicationInfo.dataDir, "shared_prefs")
    return dir.listFiles()
      ?.map { it.name.removeSuffix(".xml") }
      ?.filter { n -> SKIP_PREFIX.none { n.startsWith(it) } }
      ?.sorted()
      .orEmpty()
  }

  fun export(context: Context): String {
    HomeSettings.save()
    val root = JSONObject().put("app", "home-launcher").put("version", VERSION)
    val all = JSONObject()
    for (name in names(context)) {
      val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
      val one = JSONObject()
      for ((key, value) in prefs.all) {
        if (key in NEVER || value == null) continue
        val entry = JSONObject()
        when (value) {
          is String -> entry.put("t", "s").put("v", value)
          is Int -> entry.put("t", "i").put("v", value)
          is Long -> entry.put("t", "l").put("v", value)
          is Float -> entry.put("t", "f").put("v", value.toDouble())
          is Boolean -> entry.put("t", "b").put("v", value)
          is Set<*> -> entry.put("t", "set").put("v", JSONArray(value.map { it.toString() }))
          else -> continue
        }
        one.put(key, entry)
      }
      all.put(name, one)
    }
    return root.put("prefs", all).toString()
  }

  /** Returns null when it worked, otherwise a short reason. */
  fun import(context: Context, text: String): String? {
    val root =
      try {
        JSONObject(text)
      } catch (_: Exception) {
        return "That file is not a launcher backup"
      }
    if (root.optString("app") != "home-launcher") return "That file is not a launcher backup"
    val all = root.optJSONObject("prefs") ?: return "The backup is empty"
    for (name in all.keys()) {
      if (SKIP_PREFIX.any { name.startsWith(it) }) continue
      val one = all.getJSONObject(name)
      val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
      // Replace what is there, but keep the Gemini key that lives on this phone.
      val keep = context.getSharedPreferences(name, Context.MODE_PRIVATE).all.filterKeys { it in NEVER }
      editor.clear()
      for ((k, v) in keep) if (v is String) editor.putString(k, v)
      for (key in one.keys()) {
        val e = one.getJSONObject(key)
        when (e.getString("t")) {
          "s" -> editor.putString(key, e.getString("v"))
          "i" -> editor.putInt(key, e.getInt("v"))
          "l" -> editor.putLong(key, e.getLong("v"))
          "f" -> editor.putFloat(key, e.getDouble("v").toFloat())
          "b" -> editor.putBoolean(key, e.getBoolean("v"))
          "set" -> {
            val a = e.getJSONArray("v")
            editor.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet())
          }
        }
      }
      editor.commit()
    }
    return null
  }
}
