package com.example.ui

import com.example.ui.theme.themedBackground
import com.example.ui.theme.ThemeAccent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkKey
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/**
 * Shows the timetable read from a photo so it can be corrected. Nothing is kept until Save, and
 * only the days that were found are replaced.
 */
@Composable
fun TimetableImportReview(
  imported: Map<DayOfWeek, String>,
  onSave: (Map<DayOfWeek, String>) -> Unit,
  onDiscard: () -> Unit,
) {
  BackHandler(onBack = onDiscard)
  var texts by remember { mutableStateOf(imported) }
  var selected by remember { mutableStateOf(imported.keys.first()) }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
      Text("Check the timetable", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Fix anything that was read wrongly. Saving replaces only the days shown here.",
        color = TextSecondary,
        fontSize = 13.sp,
      )
      Spacer(Modifier.height(12.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
          val found = day in texts
          val isSelected = day == selected
          Box(
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) TextPrimary else DarkKey)
                .clickable(enabled = found) { selected = day },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
              color = if (isSelected) PureBlack else if (found) TextSecondary else TextSecondary.copy(alpha = 0.3f),
              fontSize = 13.sp,
              maxLines = 1,
            )
          }
        }
      }
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = texts[selected].orEmpty(),
        onValueChange = { texts = texts + (selected to it) },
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
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = { onSave(texts) },
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
      }
      TileButton(
        onClick = onDiscard,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text("Discard", color = TextSecondary, fontSize = 15.sp)
      }
    }
  }
}
