package com.example.ui

import com.example.ui.theme.themedBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary

/** Every PC function as a plain list of names, like the app list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PcListScreen(
  pc: PcController,
  pinned: List<String>,
  onOpen: (PcFunction) -> Unit,
  onTogglePin: (PcFunction) -> Unit,
  onBack: () -> Unit,
  backEnabled: Boolean,
) {
  BackHandler(enabled = backEnabled, onBack = onBack)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
      val listState = androidx.compose.foundation.lazy.rememberLazyListState()
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().zoomOnFastScroll(listState),
        state = listState,
        contentPadding = PaddingValues(bottom = 8.dp),
      ) {
        item(key = "pin_hint") {
          Text(
            text = "Long-press to pin to PC home (up to 4)",
            color = TextDimmed,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
          )
        }
        val grouped = PC_FUNCTIONS.withIndex().map { (i, f) -> f to (i == 0 || PC_FUNCTIONS[i - 1].group != f.group) }
        items(items = grouped, key = { it.first.id }) { (function, firstOfGroup) ->
          if (firstOfGroup) {
            Text(
              text = function.group.uppercase(),
              color = TextDimmed,
              fontSize = 12.sp,
              letterSpacing = 1.2.sp,
              modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp),
            )
          }
          var menuOpen by remember { mutableStateOf(false) }
          val isPinned = function.id in pinned
          Box {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .combinedClickable(
                    onClick = { onOpen(function) },
                    onLongClick = { menuOpen = true },
                  )
                  .padding(horizontal = 20.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = function.label,
                color = TextPrimary,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f),
              )
              if (isPinned) Text(text = "Pinned", color = TextDimmed, fontSize = 12.sp)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
              DropdownMenuItem(
                text = { Text(if (isPinned) "Unpin from PC home" else "Pin to PC home") },
                onClick = {
                  menuOpen = false
                  onTogglePin(function)
                },
              )
            }
          }
        }
      }
      PcStatusBar(pc, Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
  }
}
