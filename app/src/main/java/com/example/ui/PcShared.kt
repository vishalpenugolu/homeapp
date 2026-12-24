package com.example.ui

import com.example.ui.theme.GlassElevated
import com.example.ui.theme.GlassCard
import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PcClient
import com.example.data.PcPlayer
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One entry in the PC's list of functions. [id] is the screen name on the PC's page. */
data class PcFunction(val id: String, val label: String, val group: String = "")

val PC_FUNCTIONS =
  listOf(
    PcFunction("ai", "Assistant and files", "Ask and find"),
    PcFunction("today", "Today and cricket", "Ask and find"),
    PcFunction("music", "Music", "Media"),
    PcFunction("cam", "Camera", "Media"),
    PcFunction("clock", "Clock and timer", "Tools"),
    PcFunction("exp", "Expenses", "Tools"),
    PcFunction("remind", "Reminders", "Tools"),
    PcFunction("files", "Files", "PC"),
    PcFunction("pcdrive", "PC in file manager", "PC"),
    PcFunction("sync", "Folder sync", "PC"),
    PcFunction("pc", "PC, CD and power", "PC"),
    PcFunction("terminal", "Terminal", "PC"),
    PcFunction("settings", "PC settings", "PC"),
  )

private val quickCommands = setOf("quiet", "pause", "resume", "next", "stop")

/** What the PC pages know about the PC, shared so every page shows the same thing. */
class PcController(private val scope: CoroutineScope) {
  /** Null until the first check has finished. */
  var online by mutableStateOf<Boolean?>(null)
    private set

  var tasks by mutableStateOf(emptyList<String>())
    private set

  var working by mutableStateOf<String?>(null)
    private set

  /** The song playing on the PC, or null when nothing is. */
  var player by mutableStateOf<PcPlayer?>(null)
    private set

  var reply by mutableStateOf<String?>(null)

  /** A screen the PC asked to show, such as "view:<path>" to open a file; the launcher opens it. */
  var openRequest by mutableStateOf<String?>(null)

  suspend fun refresh() {
    val latest = PcClient.status()
    online = latest != null
    tasks = latest?.tasks ?: emptyList()
    player = latest?.player
  }

  fun send(text: String) {
    if (text.isBlank()) return
    val quick = text in quickCommands || text.startsWith("volume ")
    scope.launch {
      if (!quick) {
        working = text
        reply = "Working…"
      }
      val full = PcClient.commandFull(text)
      val answer = full?.reply
      if (!quick) {
        reply = answer ?: "No answer from the PC"
        working = null
      }
      if (full != null) {
        when {
          full.openPath != null -> openRequest = "view:" + full.openPath
          full.phoneIds.isNotEmpty() ->
            openRequest =
              "phone:" + org.json.JSONObject().put("ids", org.json.JSONArray(full.phoneIds)).put("shuffle", full.phoneShuffle)
          full.findQuery != null ->
            openRequest = "find:" + org.json.JSONObject().put("q", full.findQuery).put("kind", full.findKind)
        }
      }
      refresh()
    }
  }
}

/** What is playing on the PC, with pause, next and a volume slider. */
@Composable
fun NowPlayingCard(pc: PcController, modifier: Modifier = Modifier) {
  val song = pc.player ?: return
  var dragging by remember { mutableStateOf<Float?>(null) }
  val shape = RoundedCornerShape(16.dp)
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(GlassCard)
        .border(1.dp, SubtleOutline, shape)
        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 2.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = song.title,
          color = TextPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (song.paused) "Paused on the PC" else "Playing on the PC",
          color = TextSecondary,
          fontSize = 12.sp,
        )
      }
      BarButton(if (song.paused) "Play" else "Pause") { pc.send(if (song.paused) "resume" else "pause") }
      BarButton("Next") { pc.send("next") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Vol", color = TextSecondary, fontSize = 12.sp)
      Slider(
        value = dragging ?: song.volume.toFloat(),
        onValueChange = { dragging = it },
        onValueChangeFinished = {
          dragging?.let { pc.send("volume " + it.toInt()) }
          dragging = null
        },
        valueRange = 0f..100f,
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      )
      Text(
        text = (dragging?.toInt() ?: song.volume).toString(),
        color = TextSecondary,
        fontSize = 12.sp,
        modifier = Modifier.width(28.dp),
      )
    }
  }
}

/** The task bar: PC online or offline, what it is doing, and music buttons. */
@Composable
fun PcStatusBar(pc: PcController, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(16.dp)
  val busy = pc.working
  val all = if (busy != null) listOf("Working on: $busy") + pc.tasks else pc.tasks
  val dot =
    when (pc.online) {
      true -> Color(0xFF4CD964)
      false -> Color(0xFFFF5A52)
      null -> TextDimmed
    }
  val state =
    when (pc.online) {
      true -> "PC online"
      false -> "PC offline"
      null -> "Checking…"
    }
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(GlassElevated)
        .border(1.dp, SubtleOutline, shape)
        .heightIn(min = 54.dp)
        .padding(start = 14.dp, end = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
      Text(
        text =
          all.firstOrNull()
            ?: if (pc.online == false) "Check the PC and Tailscale" else "No task running",
        color = TextPrimary,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = if (all.size > 1) "$state · ${all.size - 1} more" else state,
        color = TextSecondary,
        fontSize = 12.sp,
        maxLines = 1,
      )
    }
    if (pc.tasks.any { it.startsWith("Playing: ") }) {
      BarButton("Pause") { pc.send("pause") }
      BarButton("Next") { pc.send("next") }
    } else if (pc.tasks.any { it.startsWith("Paused: ") }) {
      BarButton("Play") { pc.send("resume") }
      BarButton("Stop") { pc.send("stop") }
    }
  }
}

@Composable
fun BarButton(label: String, onClick: () -> Unit) {
  Text(
    text = label,
    color = TextPrimary,
    fontSize = 14.sp,
    fontWeight = FontWeight.Medium,
    modifier =
      Modifier
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 12.dp),
  )
}

/** Returns a function that opens Android's voice input and passes on what was said. */
@Composable
fun rememberVoiceInput(context: Context, onWords: (String) -> Unit): () -> Unit {
  val handler by rememberUpdatedState(onWords)
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val words =
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
      if (result.resultCode == Activity.RESULT_OK && words != null) handler(words)
    }
  return {
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(
          RecognizerIntent.EXTRA_LANGUAGE_MODEL,
          RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
        )
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
    try {
      launcher.launch(intent)
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, "Voice input is not available", Toast.LENGTH_SHORT).show()
    }
  }
}

/** Saves a file from the PC into the phone's Downloads folder. */
fun downloadFromPc(context: Context, url: String, name: String) {
  try {
    val request =
      DownloadManager.Request(Uri.parse(url))
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    manager.enqueue(request)
    Toast.makeText(context, "Downloading $name", Toast.LENGTH_SHORT).show()
  } catch (_: Exception) {
    Toast.makeText(context, "Download failed", Toast.LENGTH_SHORT).show()
  }
}


/** Saves a file from the PC into a folder the person chose ([tree] from the folder picker). */
suspend fun downloadToTree(context: Context, url: String, name: String, tree: Uri): Boolean =
  kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    try {
      val resolver = context.contentResolver
      val parent =
        android.provider.DocumentsContract.buildDocumentUriUsingTree(
          tree,
          android.provider.DocumentsContract.getTreeDocumentId(tree),
        )
      val mime = android.webkit.MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
      val target = android.provider.DocumentsContract.createDocument(resolver, parent, mime, name) ?: return@withContext false
      val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
      try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 60_000
        if (connection.responseCode != 200) return@withContext false
        connection.inputStream.use { input ->
          resolver.openOutputStream(target)?.use { input.copyTo(it) } ?: return@withContext false
        }
        true
      } finally {
        connection.disconnect()
      }
    } catch (_: Exception) {
      false
    }
  }
