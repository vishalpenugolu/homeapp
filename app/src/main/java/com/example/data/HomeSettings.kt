package com.example.data

import com.example.TaskReminders
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.theme.ThemeState
import java.io.File

/** The home screen's look and the AI key. Kept on the phone only. */
object HomeSettings {
  private var prefs: SharedPreferences? = null
  private var photoFile: File? = null

  var clockFont by mutableIntStateOf(0)
  var clockSize by mutableIntStateOf(1)
  var clockFormat by mutableIntStateOf(0) // 0 = 24 hour, 1 = 12 hour, 2 = time only
  var dateStyle by mutableIntStateOf(0)
  var clockAlign by mutableIntStateOf(0) // 0 left, 1 centre, 2 right
  var clockColor by mutableIntStateOf(0)
  var clockX by mutableFloatStateOf(0f)
  var clockY by mutableFloatStateOf(0f)
  var buttonX by mutableFloatStateOf(1f)
  var buttonY by mutableFloatStateOf(0f)
  var locked by mutableStateOf(false)
  var buttonAsAi by mutableStateOf(false) // false: the round button searches Google, the keyboard key asks AI
  var geminiKey by mutableStateOf("")
  var geminiModel by mutableStateOf("gemini-2.5-flash")
  var photoVersion by mutableIntStateOf(0)

  /** Which screen sits in each swipe position: 0 PC list, 1 PC, 2 Home, 3 Apps. */
  var pageOrder by mutableStateOf(listOf(0, 1, 2, 3))
  var layoutPreset by mutableStateOf(0)
  /** Package of the payment app the Pay button opens. */
  var payApp by mutableStateOf("")
  /** 0 off, 1 alarms only, 2 priority only: Do Not Disturb during classes. */
  var silenceMode by mutableStateOf(0)
  /** 0 off, 1 light, 2 strong. */
  var hapticLevel by mutableStateOf(1)
  /** The search bar stays hidden until the home screen is pulled down. */
  var searchHidden by mutableStateOf(false)

  /** A task the person added on the home screen. [due] is a date, or empty for "any day". */
  data class TaskItem(
    val id: Long,
    val text: String,
    val due: String,
    val done: Boolean,
    val doneOn: String,
    val remindAt: Long,
  )

  val tasks = mutableStateListOf<TaskItem>()

  /** The tasks to show today: due today or earlier (or any day), and not finished on an earlier day. */
  fun tasksFor(date: java.time.LocalDate): List<TaskItem> {
    val today = date.toString()
    return tasks.filter { (it.due.isEmpty() || it.due <= today) && (!it.done || it.doneOn == today) }
  }

  fun addTask(context: Context, text: String, due: String, remindAt: Long) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val task = TaskItem(System.currentTimeMillis(), clean, due, false, "", remindAt)
    tasks.add(task)
    saveTasks()
    if (remindAt > System.currentTimeMillis()) TaskReminders.schedule(context, task)
  }

  fun toggleTaskItem(context: Context, id: Long) {
    val i = tasks.indexOfFirst { it.id == id }
    if (i < 0) return
    val t = tasks[i]
    val nowDone = !t.done
    tasks[i] = t.copy(done = nowDone, doneOn = if (nowDone) java.time.LocalDate.now().toString() else "")
    if (nowDone) TaskReminders.cancel(context, id)
    saveTasks()
  }

  fun deleteTask(context: Context, id: Long) {
    tasks.removeAll { it.id == id }
    TaskReminders.cancel(context, id)
    saveTasks()
  }

  private fun saveTasks() {
    val array = org.json.JSONArray()
    tasks.forEach {
      array.put(
        org.json.JSONObject().put("id", it.id).put("text", it.text).put("due", it.due)
          .put("done", it.done).put("doneOn", it.doneOn).put("remindAt", it.remindAt),
      )
    }
    prefs?.edit()?.putString("tasks", array.toString())?.apply()
  }

  /** Sets the alarms again, for example after the phone restarted. */
  fun rescheduleTaskReminders(context: Context) {
    tasks.filter { !it.done && it.remindAt > System.currentTimeMillis() }.forEach { TaskReminders.schedule(context, it) }
  }

  /** Today's tasks that were ticked. A task is a note line in the day's timetable. */
  private val doneTasks = mutableStateMapOf<String, Boolean>()

  fun taskKey(date: java.time.LocalDate, text: String) = "$date|$text"

  fun isTaskDone(key: String) = doneTasks[key] == true

  fun toggleTask(key: String) {
    if (doneTasks[key] == true) doneTasks.remove(key) else doneTasks[key] = true
    prefs?.edit()?.putStringSet("tasksDone", doneTasks.keys.toSet())?.apply()
  }

  fun init(context: Context) {
    if (prefs != null) return
    val p = context.getSharedPreferences("home_look", Context.MODE_PRIVATE)
    prefs = p
    photoFile = File(context.filesDir, "home_photo.jpg")
    ThemeState.index = p.getInt("theme", 0)
    ThemeState.mode = p.getInt("themeMode", 0)
    ThemeState.wallpaper = p.getInt("wallpaper", 1)
    WallpaperStore.init(context)
    layoutPreset = p.getInt("layoutPreset", 0).coerceIn(0, 9)
    payApp = p.getString("payApp", "") ?: ""
    silenceMode = p.getInt("silenceMode", 0)
    hapticLevel = p.getInt("hapticLevel", 1)
    searchHidden = p.getBoolean("searchHidden", false)
    ThemeState.tileOpacity = p.getInt("tileOpacity", 100).coerceIn(0, 100)
    pageOrder =
      (p.getString("pageOrder", "0,1,2,3") ?: "0,1,2,3").split(",").mapNotNull { it.toIntOrNull() }
        .takeIf { it.sorted() == listOf(0, 1, 2, 3) } ?: listOf(0, 1, 2, 3)
    try {
      val array = org.json.JSONArray(p.getString("tasks", "[]"))
      val today = java.time.LocalDate.now().toString()
      for (i in 0 until array.length()) {
        val o = array.getJSONObject(i)
        val item = TaskItem(o.getLong("id"), o.getString("text"), o.optString("due"), o.optBoolean("done"), o.optString("doneOn"), o.optLong("remindAt"))
        // Tasks finished on an earlier day are dropped.
        if (!item.done || item.doneOn == today) tasks.add(item)
      }
    } catch (_: Exception) {
    }
    clockFont = p.getInt("clockFont", 0)
    clockSize = p.getInt("clockSize", 1)
    clockFormat = p.getInt("clockFormat", 0)
    dateStyle = p.getInt("dateStyle", 0)
    clockAlign = p.getInt("clockAlign", 0)
    clockColor = p.getInt("clockColor", 0)
    clockX = p.getFloat("clockX", 0f)
    clockY = p.getFloat("clockY", 0f)
    buttonX = p.getFloat("buttonX", 1f)
    buttonY = p.getFloat("buttonY", 0f)
    locked = p.getBoolean("locked", false)
    buttonAsAi = p.getBoolean("buttonAsAi", false)
    geminiKey = p.getString("geminiKey", "") ?: ""
    geminiModel = p.getString("geminiModel", "gemini-2.5-flash") ?: "gemini-2.5-flash"
    // Only today's ticks are kept, so every day starts with fresh tasks.
    val today = java.time.LocalDate.now().toString()
    p.getStringSet("tasksDone", emptySet())?.filter { it.startsWith("$today|") }?.forEach { doneTasks[it] = true }
  }

  fun save() {
    prefs?.edit()
      ?.putInt("theme", ThemeState.index)
      ?.putInt("themeMode", ThemeState.mode)
      ?.putInt("wallpaper", ThemeState.wallpaper)
      ?.putString("pageOrder", pageOrder.joinToString(","))
      ?.putInt("layoutPreset", layoutPreset)
      ?.putString("payApp", payApp)
      ?.putInt("silenceMode", silenceMode)
      ?.putInt("hapticLevel", hapticLevel)
      ?.putBoolean("searchHidden", searchHidden)
      ?.putInt("tileOpacity", ThemeState.tileOpacity)
      ?.putInt("clockFont", clockFont)
      ?.putInt("clockSize", clockSize)
      ?.putInt("clockFormat", clockFormat)
      ?.putInt("dateStyle", dateStyle)
      ?.putInt("clockAlign", clockAlign)
      ?.putInt("clockColor", clockColor)
      ?.putFloat("clockX", clockX)
      ?.putFloat("clockY", clockY)
      ?.putFloat("buttonX", buttonX)
      ?.putFloat("buttonY", buttonY)
      ?.putBoolean("locked", locked)
      ?.putBoolean("buttonAsAi", buttonAsAi)
      ?.putString("geminiKey", geminiKey.trim())
      ?.putString("geminiModel", geminiModel.trim().ifEmpty { "gemini-2.5-flash" })
      ?.apply()
  }

  val photo: File?
    get() = photoFile?.takeIf { photoVersion >= 0 && it.exists() }

  /** Copies the chosen picture into the app (smaller, upright), so it still opens if the original goes. */
  fun setPhoto(context: Context, uri: android.net.Uri): Boolean {
    val target = photoFile ?: return false
    return try {
      val resolver = context.contentResolver
      val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
      resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
      var sample = 1
      while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
      val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
      val bitmap =
        resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
          ?: return false
      val rotation =
        resolver.openInputStream(uri)?.use {
          when (
            android.media.ExifInterface(it)
              .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
          ) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      val upright =
        if (rotation == 0f) bitmap
        else
          android.graphics.Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height,
            android.graphics.Matrix().apply { postRotate(rotation) }, true,
          )
      target.outputStream().use { upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
      photoVersion++
      true
    } catch (_: Exception) {
      false
    }
  }

  fun removePhoto() {
    photoFile?.delete()
    photoVersion++
  }
}

/** Told when the Home button is pressed, so open sheets and viewers close. */
object HomeEvents {
  var homeTick by androidx.compose.runtime.mutableIntStateOf(0)
}
