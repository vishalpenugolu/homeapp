package com.example.ui

import com.example.ui.theme.themedBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TimetableParser
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/** The whole week, day by day, opened from the timetable card on the home screen. */
@Composable
fun TimetableWeekScreen(
  today: DayOfWeek,
  timetableByDay: Map<DayOfWeek, String>,
  onEditDay: (DayOfWeek) -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)

  // Sunday only appears when something was written for it.
  val days =
    DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY || timetableByDay[it].orEmpty().isNotBlank() }
  val listState =
    rememberLazyListState(initialFirstVisibleItemIndex = days.indexOf(today).coerceAtLeast(0))

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp).padding(horizontal = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.back_button_label),
          color = TextSecondary,
          fontSize = 16.sp,
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onClose)
              .padding(end = 14.dp, top = 10.dp, bottom = 10.dp),
        )
        Text(
          text = stringResource(R.string.weekly_timetable_title),
          color = TextPrimary,
          fontSize = 22.sp,
          fontWeight = FontWeight.Medium,
        )
      }
      LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(days, key = { it.name }) { day ->
          DaySection(
            day = day,
            isToday = day == today,
            raw = timetableByDay[day].orEmpty(),
            onEdit = { onEditDay(day) },
          )
        }
      }
    }
  }
}

@Composable
private fun DaySection(day: DayOfWeek, isToday: Boolean, raw: String, onEdit: () -> Unit) {
  val entries = TimetableParser.parseAndResolve(raw, LocalTime.MIN)
  val notes = TimetableParser.notes(raw)
  Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = day.getDisplayName(TextStyle.FULL, Locale.getDefault()) + if (isToday) "  ·  Today" else "",
        color = if (isToday) TextPrimary else TextSecondary,
        fontSize = 17.sp,
        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = stringResource(R.string.edit),
        color = TextDimmed,
        fontSize = 14.sp,
        modifier =
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onEdit)
            .padding(horizontal = 10.dp, vertical = 8.dp),
      )
    }
    if (entries.isEmpty()) {
      Text(text = "No classes", color = TextDimmed, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    }
    entries.forEach { entry ->
      Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        Text(
          text = entry.timeDisplay,
          color = TextSecondary,
          fontSize = 14.sp,
          maxLines = 1,
          modifier = Modifier.width(100.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(text = entry.subject, color = TextPrimary, fontSize = 16.sp)
          if (entry.location.isNotEmpty()) {
            Text(text = entry.location, color = TextSecondary, fontSize = 13.sp)
          }
        }
      }
    }
    notes.forEach { note ->
      Text(text = "Note · $note", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(SubtleOutline))
  }
}
