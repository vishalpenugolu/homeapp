package com.example.ui

import com.example.ui.theme.themedBackground
import com.example.ui.theme.ThemeAccent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.PcClient
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DarkCard
import com.example.ui.theme.solid
import com.example.ui.theme.DarkKey
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TimetableEditorScreen(
  selectedDay: DayOfWeek,
  timetableByDay: Map<DayOfWeek, String>,
  onSelectDay: (DayOfWeek) -> Unit,
  onUpdateDayText: (DayOfWeek, String) -> Unit,
  onCopyToWeekdays: () -> Unit,
  onImportSaved: (Map<DayOfWeek, String>) -> Unit,
  onDone: () -> Unit,
) {
  BackHandler(onBack = onDone)

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var reading by remember { mutableStateOf(false) }
  var importNote by remember { mutableStateOf<String?>(null) }
  var draft by remember { mutableStateOf<Map<DayOfWeek, String>?>(null) }
  val pickPhoto =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) {
        reading = true
        importNote = null
        scope.launch {
          val (days, problem) = PcClient.timetableFromPhoto(context, uri)
          reading = false
          if (days != null) draft = days else importNote = problem
        }
      }
    }

  var showCopiedFeedback by remember { mutableStateOf(false) }

  LaunchedEffect(showCopiedFeedback) {
    if (showCopiedFeedback) {
      delay(2_000L)
      showCopiedFeedback = false
    }
  }

  val currentText = timetableByDay[selectedDay].orEmpty()
  var addingClass by remember { mutableStateOf(false) }

  // Undo and redo for the whole week. A snapshot is kept before each change; typing is grouped.
  val undoStack = remember { mutableStateListOf<Map<DayOfWeek, String>>() }
  val redoStack = remember { mutableStateListOf<Map<DayOfWeek, String>>() }
  var lastTyped by remember { mutableStateOf(0L) }
  fun snapshot() {
    undoStack.add(timetableByDay.toMap())
    if (undoStack.size > 60) undoStack.removeAt(0)
    redoStack.clear()
  }
  fun restore(target: Map<DayOfWeek, String>) {
    DayOfWeek.entries.forEach { d ->
      if (timetableByDay[d].orEmpty() != target[d].orEmpty()) onUpdateDayText(d, target[d].orEmpty())
    }
  }
  var confirmClear by remember { mutableStateOf<String?>(null) }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
      Text(
        text = stringResource(R.string.weekly_timetable_title),
        color = TextPrimary,
        fontSize = 22.sp,
        fontWeight = FontWeight.Medium,
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Row of 7 day selectors (Mon..Sun)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        DayOfWeek.entries.forEach { day ->
          val isSelected = day == selectedDay
          val shortName = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
          Box(
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) TextPrimary else DarkKey)
                .clickable(role = Role.Tab) { onSelectDay(day) }
                .testTag("day_tab_${day.name}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = shortName,
              color = if (isSelected) PureBlack else TextSecondary,
              fontSize = 13.sp,
              fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
              maxLines = 1,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = stringResource(R.string.timetable_format_hint),
        color = TextSecondary,
        fontSize = 13.sp,
      )

      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
        value = currentText,
        onValueChange = {
          val now = System.currentTimeMillis()
          if (now - lastTyped > 1500) snapshot()
          lastTyped = now
          onUpdateDayText(selectedDay, it)
        },
        placeholder = {
          Text(
            text = stringResource(R.string.timetable_placeholder),
            color = TextSecondary.copy(alpha = 0.7f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
          )
        },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = DarkCard,
            unfocusedContainerColor = DarkCard,
            focusedBorderColor = TextSecondary,
            unfocusedBorderColor = SubtleOutline,
            cursorColor = TextPrimary,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .height(150.dp)
            .testTag("timetable_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val canUndo = undoStack.isNotEmpty()
        val canRedo = redoStack.isNotEmpty()
        listOf(
          Triple("Undo", canUndo) {
            redoStack.add(timetableByDay.toMap())
            restore(undoStack.removeAt(undoStack.lastIndex))
          },
          Triple("Redo", canRedo) {
            undoStack.add(timetableByDay.toMap())
            restore(redoStack.removeAt(redoStack.lastIndex))
          },
          Triple("Clear day", currentText.isNotEmpty()) { confirmClear = "day" },
          Triple("Clear all", timetableByDay.values.any { it.isNotEmpty() }) { confirmClear = "all" },
        ).forEach { (label, enabled, action) ->
          Text(
            label,
            color = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.4f),
            fontSize = 13.sp,
            maxLines = 1,
            modifier =
              Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(DarkKey)
                .clickable(enabled = enabled, onClick = action)
                .padding(vertical = 10.dp)
                .wrapContentWidth(Alignment.CenterHorizontally),
          )
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      Button(
        onClick = { addingClass = true },
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = DarkKey, contentColor = TextPrimary),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp),
      ) {
        Text("+ Add a class", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TextButton(
          onClick = { pickPhoto.launch("image/*") },
          enabled = !reading,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(
            text = if (reading) "Reading the photo…" else "Import from photo",
            color = TextSecondary,
            fontSize = 14.sp,
          )
        }

        TextButton(
          onClick = {
            snapshot()
            onCopyToWeekdays()
            showCopiedFeedback = true
          },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("copy_weekdays_button"),
        ) {
          Text(
            text = stringResource(R.string.copy_to_weekdays),
            color = TextSecondary,
            fontSize = 14.sp,
          )
        }

        if (showCopiedFeedback) {
          Text(
            text = stringResource(R.string.copied_to_weekdays_feedback),
            color = TextPrimary,
            fontSize = 13.sp,
          )
        }
      }

      importNote?.let {
        Text(text = it, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
      }

      Button(
        onClick = onDone,
        shape = RoundedCornerShape(12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = ThemeAccent,
            contentColor = PureBlack,
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("timetable_done_button"),
      ) {
        Text(
          text = stringResource(R.string.done),
          fontSize = 16.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    if (addingClass) {
      AddClassDialog(
        selectedDay = selectedDay,
        timetableByDay = timetableByDay,
        onAdd = { days, line ->
          snapshot()
          days.forEach { d -> onUpdateDayText(d, insertClassLine(timetableByDay[d].orEmpty(), line)) }
          addingClass = false
        },
        onCancel = { addingClass = false },
      )
    }

    confirmClear?.let { what ->
      androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmClear = null },
        containerColor = DarkCard.solid(),
        title = { Text(if (what == "day") "Clear this day?" else "Clear the whole week?", color = TextPrimary) },
        text = { Text("You can undo this straight after.", color = TextSecondary) },
        confirmButton = {
          TextButton(
            onClick = {
              snapshot()
              if (what == "day") onUpdateDayText(selectedDay, "")
              else DayOfWeek.entries.forEach { onUpdateDayText(it, "") }
              confirmClear = null
            },
          ) { Text("Clear", color = ThemeAccent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = null }) { Text("Cancel", color = TextSecondary) } },
      )
    }

    draft?.let { found ->
      TimetableImportReview(
        imported = found,
        onSave = {
          snapshot()
          onImportSaved(it)
          draft = null
        },
        onDiscard = { draft = null },
      )
    }
  }
}

private val CLASS_LINE = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*[-–—]\s*(\d{1,2})[:.](\d{2})\s+(.+?)\s*$""")

private fun startMinutes(line: String): Int? =
  CLASS_LINE.find(line)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

/** Puts the new class among the timed lines in time order; notes and other lines stay after them. */
private fun insertClassLine(text: String, line: String): String {
  val lines = text.lines().filter { it.isNotBlank() }
  val timed = lines.filter { startMinutes(it) != null }.toMutableList()
  val others = lines.filter { startMinutes(it) == null }
  timed.add(line)
  val sorted = timed.sortedBy { startMinutes(it) ?: 0 }
  return (sorted + others).joinToString("\n")
}

private fun pickTime(context: android.content.Context, minutes: Int, onPicked: (Int) -> Unit) {
  android.app.TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, minutes / 60, minutes % 60, true).show()
}

private fun clock(minutes: Int) = "%02d:%02d".format((minutes / 60) % 24, minutes % 60)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddClassDialog(
  selectedDay: DayOfWeek,
  timetableByDay: Map<DayOfWeek, String>,
  onAdd: (List<DayOfWeek>, String) -> Unit,
  onCancel: () -> Unit,
) {
  val context = LocalContext.current
  val existing = timetableByDay[selectedDay].orEmpty().lines().mapNotNull { startMinutes(it) }
  val lastEnd =
    timetableByDay[selectedDay].orEmpty().lines().mapNotNull { l ->
      CLASS_LINE.find(l)?.let { it.groupValues[3].toInt() * 60 + it.groupValues[4].toInt() }
    }.maxOrNull()
  var start by remember { mutableStateOf(lastEnd ?: if (existing.isEmpty()) 9 * 60 else 9 * 60) }
  var end by remember { mutableStateOf(start + 60) }
  var subject by remember { mutableStateOf("") }
  var place by remember { mutableStateOf("") }
  var days by remember { mutableStateOf(setOf(selectedDay)) }

  // Subjects and places already used anywhere in the week, to tap instead of typing.
  val used = timetableByDay.values.flatMap { it.lines() }.mapNotNull { CLASS_LINE.find(it)?.groupValues?.get(5) }
  val subjects = used.map { it.substringBefore("@").trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(8)
  val places = used.filter { it.contains("@") }.map { it.substringAfter("@").trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(6)

  androidx.compose.material3.AlertDialog(
    onDismissRequest = onCancel,
    containerColor = DarkCard.solid(),
    title = { Text("Add a class", color = TextPrimary) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          listOf("Starts" to start, "Ends" to end).forEachIndexed { i, (label, value) ->
            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .background(DarkKey)
                  .clickable {
                    pickTime(context, value) { m ->
                      if (i == 0) {
                        val length = (end - start).coerceAtLeast(30)
                        start = m
                        end = m + length
                      } else end = m
                    }
                  }
                  .padding(12.dp),
            ) {
              Text(label, color = TextSecondary, fontSize = 12.sp)
              Text(clock(value), color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("Subject") },
          singleLine = true,
          colors = fieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
        if (subjects.isNotEmpty()) {
          androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            subjects.forEach { Chip(it, subject == it) { subject = it } }
          }
        }
        OutlinedTextField(
          value = place,
          onValueChange = { place = it },
          label = { Text("Room or place (optional)") },
          singleLine = true,
          colors = fieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
        if (places.isNotEmpty()) {
          androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            places.forEach { Chip(it, place == it) { place = it } }
          }
        }
        Text("On these days", color = TextSecondary, fontSize = 12.sp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          DayOfWeek.entries.forEach { d ->
            Chip(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), d in days) {
              days = if (d in days) (if (days.size > 1) days - d else days) else days + d
            }
          }
        }
        if (end <= start) Text("The end time must be after the start.", color = TextSecondary, fontSize = 12.sp)
      }
    },
    confirmButton = {
      TextButton(
        enabled = subject.isNotBlank() && end > start,
        onClick = {
          val line = "${clock(start)}-${clock(end)} ${subject.trim()}" + if (place.isBlank()) "" else " @ ${place.trim()}"
          onAdd(DayOfWeek.entries.filter { it in days }, line)
        },
      ) { Text("Add", color = ThemeAccent, fontWeight = FontWeight.SemiBold) }
    },
    dismissButton = { TextButton(onClick = onCancel) { Text("Cancel", color = TextSecondary) } },
  )
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
  Box(
    modifier =
      Modifier
        .clip(RoundedCornerShape(50))
        .background(if (on) ThemeAccent else DarkKey)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp),
  ) {
    Text(text, color = if (on) PureBlack else TextPrimary, fontSize = 13.sp, maxLines = 1)
  }
}

@Composable
private fun fieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = ThemeAccent,
    unfocusedBorderColor = SubtleOutline,
    focusedLabelColor = ThemeAccent,
    unfocusedLabelColor = TextSecondary,
    cursorColor = ThemeAccent,
  )
