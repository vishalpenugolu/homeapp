package com.example

import com.example.ui.theme.themedBackground
import com.example.ui.theme.ThemeAccent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import com.example.data.PcClient
import com.example.ui.PcBrowserDialog
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SimpleLauncherTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Appears as "Send to PC" in any app's Share menu. Files are uploaded to the PC's "From phone"
 * folder; a shared YouTube link is played on the PC's speakers.
 */
class ShareActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Uploads stop if the screen turns off, so keep it on while this is open.
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    val files = sharedFiles(intent)
    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
    setContent {
      SimpleLauncherTheme {
        ShareScreen(files = files, text = text, onClose = { finish() })
      }
    }
  }

  private fun sharedFiles(intent: Intent): List<Uri> {
    val found = ArrayList<Uri>()
    if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
      IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        ?.let { found.addAll(it) }
    } else {
      IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
        found.add(it)
      }
    }
    val clip = intent.clipData
    if (found.isEmpty() && clip != null) {
      for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { found.add(it) }
    }
    return found
  }
}

@Composable
private fun ShareScreen(files: List<Uri>, text: String?, onClose: () -> Unit) {
  val context = androidx.compose.ui.platform.LocalContext.current
  var message by remember { mutableStateOf("Connecting to the PC…") }
  var progress by remember { mutableFloatStateOf(0f) }
  var finished by remember { mutableStateOf(false) }
  var failed by remember { mutableStateOf(false) }
  val prefs = remember { context.getSharedPreferences("share", android.content.Context.MODE_PRIVATE) }
  var folder by remember { mutableStateOf(prefs.getString("dir", "From phone") ?: "From phone") }
  var started by remember { mutableStateOf(files.isEmpty()) }
  var picking by remember { mutableStateOf(false) }

  LaunchedEffect(started) {
    if (!started) return@LaunchedEffect
    if (files.isEmpty()) {
      val link = text?.let { Regex("https?://\\S+").find(it)?.value }
      val isVideo = link != null && Regex("(youtube\\.com|youtu\\.be)").containsMatchIn(link)
      if (text.isNullOrBlank()) {
        message = "There is nothing to send"
        failed = true
      } else if (!isVideo) {
        // Plain text or a web link: keep it as a note in the PC's folder.
        message = "Saving the text…"
        val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"))
        val file = java.io.File(context.cacheDir, "note.txt").apply { writeText(text) }
        val ok = PcClient.uploadFile(folder, "Shared text $stamp.txt", file)
        message = if (ok) "Saved as a text file on the PC (folder: /$folder)" else "Could not reach the PC. Is Tailscale on?"
        failed = !ok
      } else {
        message = "Sending the link…"
        val reply = PcClient.playLink(link!!)
        message = reply ?: "Could not reach the PC. Is Tailscale on?"
        failed = reply == null || !reply.startsWith("Playing")
      }
    } else {
      var sent = 0
      for ((index, uri) in files.withIndex()) {
        message = "Sending file ${index + 1} of ${files.size}…"
        progress = 0f
        val problem = PcClient.upload(context, uri, folder) { progress = it }
        if (problem != null) {
          message = problem
          failed = true
          break
        }
        sent++
      }
      if (!failed) {
        progress = 1f
        message = "Sent $sent file" + (if (sent == 1) "" else "s") + " to the PC (folder: /$folder)"
      }
    }
    finished = true
    if (!failed) {
      delay(1500)
      onClose()
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().themedBackground().padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text("Send to PC", color = TextPrimary, fontSize = 22.sp)
    Spacer(Modifier.height(20.dp))
    if (!started) {
      Text(
        "Send ${files.size} file" + (if (files.size == 1) "" else "s") + " to:",
        color = TextSecondary,
        fontSize = 15.sp,
      )
      Text("/$folder", color = TextPrimary, fontSize = 18.sp, textAlign = TextAlign.Center)
      Spacer(Modifier.height(16.dp))
      com.example.ui.TileButton(onClick = { picking = true }) { Text("Choose another folder", color = TextPrimary) }
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = {
          prefs.edit().putString("dir", folder).apply()
          started = true
        },
        colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
      ) {
        Text("Send")
      }
      Spacer(Modifier.height(10.dp))
      com.example.ui.TileButton(onClick = onClose) { Text("Cancel", color = TextSecondary) }
    }
    if (started && files.isNotEmpty() && !finished) {
      LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
      Spacer(Modifier.height(14.dp))
    }
    if (started) Text(message, color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
    if (started && !finished) {
      Spacer(Modifier.height(10.dp))
      Text("Keep this screen open until it finishes", color = TextSecondary, fontSize = 12.sp)
    }
    if (finished && failed) {
      Spacer(Modifier.height(20.dp))
      com.example.ui.TileButton(onClick = onClose) { Text("Close", color = TextPrimary) }
    }
  }

  if (picking) {
    PcBrowserDialog(
      foldersOnly = true,
      startDir = folder,
      onChooseFolder = {
        folder = it
        picking = false
      },
      onDismiss = { picking = false },
    )
  }
}
