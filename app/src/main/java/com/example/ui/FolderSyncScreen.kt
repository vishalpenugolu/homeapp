package com.example.ui

import com.example.ui.theme.GlassCard
import com.example.ui.theme.themedBackground
import com.example.ui.theme.ThemeAccent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FolderSync
import com.example.data.SyncRoot
import com.example.ui.theme.DarkCard
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Choose phone folders to copy to the PC by themselves, keeping their subfolders. */
@Composable
fun FolderSyncScreen(onClose: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var roots by remember { mutableStateOf(FolderSync.roots(context)) }
  var status by remember { mutableStateOf("") }
  var running by remember { mutableStateOf(false) }
  var destFor by remember { mutableStateOf<SyncRoot?>(null) }
  var paused by remember { mutableStateOf<Boolean?>(null) }
  androidx.compose.runtime.LaunchedEffect(Unit) { paused = com.example.data.PcClient.syncPaused(FolderSync.device) }
  val dests = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
  androidx.compose.runtime.LaunchedEffect(roots) {
    roots.forEach { r -> com.example.data.PcClient.syncDest(FolderSync.device, r.name)?.let { dests[r.name] = it } }
  }

  val picker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
      if (tree != null) {
        FolderSync.add(context, tree)
        roots = FolderSync.roots(context)
      }
    }

  BackHandler(onBack = onClose)

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .pointerInput(Unit) { detectTapGestures {} }
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      TileButton(onClick = onClose) { Text("‹ Back", color = TextPrimary) }
      Text("Folder sync", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Text(
      "Chosen folders are copied to the PC by themselves whenever it can be reached, keeping subfolders, " +
        "into a PC folder you choose for each one (change it any time, the files already synced move with it). " +
        "Files on the PC are never deleted.",
      color = TextSecondary,
      fontSize = 14.sp,
    )
    Button(
      onClick = { picker.launch(null) },
      modifier = Modifier.fillMaxWidth(),
      colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
    ) {
      Text("Choose a folder to sync")
    }
    TileButton(
      enabled = paused != null,
      modifier = Modifier.fillMaxWidth(),
      onClick = {
        val now = paused != true
        scope.launch {
          if (com.example.data.PcClient.setSyncPaused(FolderSync.device, now)) paused = now
          status = if (paused == true) "Sync paused. Nothing is sent until you resume." else "Sync resumed"
        }
      },
    ) {
      Text(
        when (paused) {
          true -> "▶ Resume sync (paused)"
          false -> "⏸ Pause sync"
          null -> "Pause sync (PC not reached)"
        },
        color = TextPrimary,
      )
    }
    roots.forEach { root: SyncRoot ->
      Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(GlassCard).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(root.name, color = TextPrimary, fontSize = 16.sp)
          Text(
            "PC folder: " + (dests[root.name]?.ifEmpty { "Media" } ?: "…"),
            color = TextSecondary,
            fontSize = 12.sp,
          )
        }
        TextButton(onClick = { destFor = root }) { Text("PC folder", color = TextPrimary) }
        TextButton(
          onClick = {
            FolderSync.remove(context, root)
            roots = FolderSync.roots(context)
          }
        ) {
          Text("Stop", color = TextSecondary)
        }
      }
    }
    destFor?.let { root ->
      com.example.ui.PcBrowserDialog(
        foldersOnly = true,
        startDir = dests[root.name] ?: "@roots",
        title = "Where on the PC should \"" + root.name + "\" go?",
        chooseLabel = "Use this folder",
        onChooseFolder = { dir ->
          destFor = null
          scope.launch {
            val reply = com.example.data.PcClient.setSyncDest(FolderSync.device, root.name, dir)
            status = reply ?: "The PC cannot be reached. Is Tailscale on?"
            com.example.data.PcClient.syncDest(FolderSync.device, root.name)?.let { dests[root.name] = it }
          }
        },
        onDismiss = { destFor = null },
      )
    }
    if (roots.isEmpty()) Text("No folders chosen yet.", color = TextSecondary, fontSize = 14.sp)
    TileButton(
      enabled = roots.isNotEmpty() && !running,
      modifier = Modifier.fillMaxWidth(),
      onClick = {
        running = true
        scope.launch {
          val result = FolderSync.syncAll(context) { status = it }
          status = result ?: "A sync is already running"
          running = false
        }
      },
    ) {
      Text(if (running) "Syncing…" else "Sync now", color = TextPrimary)
    }
    if (status.isNotEmpty()) Text(status, color = TextSecondary, fontSize = 14.sp)
    val last = FolderSync.lastSync(context)
    if (last > 0) {
      Text(
        "Last finished: " + android.text.format.DateFormat.format("d MMM, HH:mm", last),
        color = TextSecondary,
        fontSize = 12.sp,
      )
    }
  }
}
