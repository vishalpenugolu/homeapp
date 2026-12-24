package com.example.ui

import com.example.ui.theme.solid
import com.example.ui.theme.ThemeAccent
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.PcClient
import com.example.data.PcEntry
import com.example.ui.theme.DarkCard
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private fun joinPath(folder: String, name: String) = if (folder.isEmpty()) name else "$folder/$name"

private fun sizeText(bytes: Long): String =
  when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes B"
  }

/**
 * Browses the PC's folders. With [foldersOnly] it chooses where to put files ("Upload here");
 * otherwise tapping a file downloads it to the phone.
 */
@Composable
fun PcBrowserDialog(
  foldersOnly: Boolean,
  startDir: String,
  onChooseFolder: (String) -> Unit,
  onDismiss: () -> Unit,
  title: String? = null,
  chooseLabel: String = "Choose this folder",
  onChooseFile: ((String, String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var dir by remember { mutableStateOf(startDir) }
  var entries by remember { mutableStateOf<List<PcEntry>?>(emptyList()) }
  var parent by remember { mutableStateOf<String?>(null) }
  var reload by remember { mutableIntStateOf(0) }
  var loading by remember { mutableStateOf(true) }
  var asking by remember { mutableStateOf(false) }

  LaunchedEffect(dir, reload) {
    loading = true
    val found = PcClient.browse(dir)
    // A folder that no longer exists falls back to the list of places.
    if (found == null && dir != "@roots" && PcClient.browse("@roots") != null) {
      dir = "@roots"
    } else {
      entries = found?.entries
      parent = found?.parent
      if (found != null && found.path != dir) dir = found.path
    }
    loading = false
  }

  Dialog(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(20.dp))
          .background(DarkCard)
          .padding(16.dp),
    ) {
      Text(
        text = title ?: (if (foldersOnly) "Choose a folder on the PC" else "Download from the PC"),
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = if (dir == "@roots") "Places on the PC" else dir.ifEmpty { "Media" },
        color = TextSecondary,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
      )
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())
      ) {
        if (dir != "@roots") {
          BrowserRow("‹ Up", null) { dir = parent ?: "@roots" }
          BrowserRow("Places", null) { dir = "@roots" }
        }
        val list = entries
        when {
          list == null ->
            Text("The PC cannot be reached. Is Tailscale on?", color = TextSecondary, fontSize = 14.sp,
              modifier = Modifier.padding(12.dp))
          loading && list.isEmpty() ->
            Text("Loading…", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
          else -> {
            val shown = if (foldersOnly) list.filter { it.isFolder } else list
            shown.forEach { entry ->
              BrowserRow(
                label = if (entry.isFolder) entry.name + "/" else entry.name,
                note = if (entry.isFolder) null else sizeText(entry.size),
              ) {
                val path = entry.path.ifEmpty { joinPath(dir, entry.name) }
                if (entry.isFolder) {
                  dir = path
                } else if (onChooseFile != null) {
                  onChooseFile(path, entry.name)
                } else {
                  downloadFromPc(context, PcClient.downloadUrl(path), entry.name)
                  onDismiss()
                }
              }
            }
            if (shown.isEmpty()) {
              Text(
                if (foldersOnly) "No folders here" else "This folder is empty",
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (foldersOnly) {
          if (dir != "@roots") TextButton(onClick = { asking = true }) { Text("New folder", color = TextSecondary) }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        if (foldersOnly) {
          Button(
            enabled = dir != "@roots",
            onClick = { onChooseFolder(dir) },
            colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
          ) {
            Text(chooseLabel)
          }
        }
      }
    }
  }

  if (asking) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { asking = false },
      containerColor = DarkCard.solid(),
      title = { Text("New folder", color = TextPrimary) },
      text = {
        BasicTextField(
          value = name,
          onValueChange = { name = it },
          singleLine = true,
          textStyle = TextStyle(color = TextPrimary, fontSize = 16.sp),
          cursorBrush = SolidColor(TextPrimary),
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            val clean = name.trim().replace("/", "")
            asking = false
            if (clean.isNotEmpty()) {
              scope.launch {
                if (PcClient.change("mkdir", dir, clean)) dir = joinPath(dir, clean) else reload++
              }
            }
          }
        ) {
          Text("Create", color = TextPrimary)
        }
      },
      dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel", color = TextSecondary) } },
    )
  }
}

@Composable
private fun BrowserRow(label: String, note: String?, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      color = TextPrimary,
      fontSize = 15.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (note != null) Text(text = note, color = TextSecondary, fontSize = 12.sp)
  }
}
