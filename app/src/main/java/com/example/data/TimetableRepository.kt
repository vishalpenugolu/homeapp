package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class EntryStatus {
  PAST,
  CURRENT_OR_NEXT,
  UPCOMING,
}

data class TimetableEntryUi(
  val id: String,
  val timeDisplay: String,
  val subject: String,
  val startTime: LocalTime?,
  val endTime: LocalTime?,
  val status: EntryStatus,
  /** The room or place, from "Maths @ LH-3". Empty when none was given. */
  val location: String = "",
)

object TimetableParser {
  private val rangeRegex = Regex("""^\s*(\d{1,2}[:.]\d{2})\s*[-–—]\s*(\d{1,2}[:.]\d{2})\s+(.+?)\s*$""")
  private val singleRegex = Regex("""^\s*(\d{1,2}[:.]\d{2})\s+(.+?)\s*$""")
  private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
  private val locationRegex = Regex("""^(.*?)\s+@\s*(.+)$""")

  private fun isNote(line: String): Boolean =
    line.startsWith("#") || line.lowercase(Locale.ROOT).startsWith("note:")

  /** The day's notes: lines starting with "#" or "Note:". */
  fun notes(rawText: String): List<String> =
    rawText
      .lineSequence()
      .map { it.trim() }
      .filter { isNote(it) }
      .map { line -> (if (line.startsWith("#")) line.substring(1) else line.substring(5)).trim() }
      .filter { it.isNotEmpty() }
      .toList()

  /** Splits "Maths @ LH-3" into the subject and the place. */
  private fun splitLocation(text: String): Pair<String, String> {
    val match = locationRegex.matchEntire(text.trim()) ?: return text.trim() to ""
    return match.groupValues[1].trim() to match.groupValues[2].trim()
  }

  private data class ParsedLine(
    val originalIndex: Int,
    val timeDisplay: String,
    val subject: String,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val location: String = "",
  )

  fun parseAndResolve(rawText: String, now: LocalTime): List<TimetableEntryUi> {
    if (rawText.isBlank()) return emptyList()

    val parsed =
      rawText
        .lineSequence()
        .mapIndexedNotNull { index, rawLine ->
          val line = rawLine.trim()
          if (line.isEmpty() || isNote(line)) return@mapIndexedNotNull null

          val rangeMatch = rangeRegex.matchEntire(line)
          if (rangeMatch != null) {
            val start = parseTimeToken(rangeMatch.groupValues[1])
            val end = parseTimeToken(rangeMatch.groupValues[2])
            val (subject, place) = splitLocation(rangeMatch.groupValues[3])
            if (start != null && end != null && subject.isNotEmpty()) {
              return@mapIndexedNotNull ParsedLine(
                originalIndex = index,
                timeDisplay = "${start.format(timeFormatter)}-${end.format(timeFormatter)}",
                subject = subject,
                startTime = start,
                endTime = end,
                location = place,
              )
            }
          }

          val singleMatch = singleRegex.matchEntire(line)
          if (singleMatch != null) {
            val start = parseTimeToken(singleMatch.groupValues[1])
            val (subject, place) = splitLocation(singleMatch.groupValues[2])
            if (start != null && subject.isNotEmpty()) {
              return@mapIndexedNotNull ParsedLine(
                originalIndex = index,
                timeDisplay = start.format(timeFormatter),
                subject = subject,
                startTime = start,
                endTime = null,
                location = place,
              )
            }
          }

          ParsedLine(
            originalIndex = index,
            timeDisplay = "",
            subject = line,
            startTime = null,
            endTime = null,
          )
        }
        .sortedWith(
          compareBy<ParsedLine> { it.startTime ?: LocalTime.MAX }
            .thenBy { it.originalIndex }
        )
        .toList()

    if (parsed.isEmpty()) return emptyList()

    val nowMinutes = now.hour * 60 + now.minute

    val activeIndices =
      parsed.indices.filter { idx ->
        val item = parsed[idx]
        val start = item.startTime ?: return@filter false
        val end = item.endTime
        if (end != null && end.isAfter(start)) {
          !now.isBefore(start) && now.isBefore(end)
        } else {
          start.hour * 60 + start.minute == nowMinutes
        }
      }.toSet()

    val nextUpcomingIndex: Int? =
      if (activeIndices.isEmpty()) {
        parsed.indexOfFirst { item ->
          val start = item.startTime ?: return@indexOfFirst false
          now.isBefore(start)
        }.takeIf { it >= 0 }
      } else {
        null
      }

    return parsed.mapIndexed { idx, item ->
      val start = item.startTime
      val end = item.endTime
      val status =
        when {
          idx in activeIndices || idx == nextUpcomingIndex -> EntryStatus.CURRENT_OR_NEXT
          end != null && start != null && end.isAfter(start) && !now.isBefore(end) -> EntryStatus.PAST
          end == null && start != null && (start.hour * 60 + start.minute) < nowMinutes -> EntryStatus.PAST
          else -> EntryStatus.UPCOMING
        }
      TimetableEntryUi(
        id = "${item.originalIndex}_${item.timeDisplay}_${item.subject}_${item.location}",
        timeDisplay = item.timeDisplay,
        subject = item.subject,
        startTime = start,
        endTime = end,
        status = status,
        location = item.location,
      )
    }
  }

  private fun parseTimeToken(token: String): LocalTime? {
    val parts = token.replace('.', ':').split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return LocalTime.of(hour, minute)
  }
}

class TimetableRepository(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _timetableByDay = MutableStateFlow(loadAllDays())
  val timetableByDay: StateFlow<Map<DayOfWeek, String>> = _timetableByDay.asStateFlow()

  private fun loadAllDays(): Map<DayOfWeek, String> =
    DayOfWeek.entries.associateWith { day ->
      prefs.getString(keyForDay(day), "") ?: ""
    }

  fun updateDay(day: DayOfWeek, rawText: String) {
    prefs.edit().putString(keyForDay(day), rawText).apply()
    val updated = _timetableByDay.value.toMutableMap()
    updated[day] = rawText
    _timetableByDay.value = updated
  }

  /** Replaces the text of several days at once, leaving the other days alone. */
  fun updateDays(texts: Map<DayOfWeek, String>) {
    val editor = prefs.edit()
    val updated = _timetableByDay.value.toMutableMap()
    for ((day, text) in texts) {
      editor.putString(keyForDay(day), text)
      updated[day] = text
    }
    editor.apply()
    _timetableByDay.value = updated
  }

  fun copyDayToWeekdays(sourceDay: DayOfWeek) {
    val textToCopy = _timetableByDay.value[sourceDay].orEmpty()
    val weekdays =
      listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
      )
    val editor = prefs.edit()
    val updated = _timetableByDay.value.toMutableMap()
    for (day in weekdays) {
      editor.putString(keyForDay(day), textToCopy)
      updated[day] = textToCopy
    }
    editor.apply()
    _timetableByDay.value = updated
  }

  companion object {
    private const val PREFS_NAME = "simple_launcher_timetable"

    private fun keyForDay(day: DayOfWeek): String = "day_${day.name}"
  }
}
