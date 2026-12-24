package com.example.ui

import com.example.ui.theme.solid
import com.example.ui.theme.GlassElevated
import com.example.ui.theme.GlassCard
import com.example.ui.theme.themedBackground
import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.net.Uri
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.PcClient
import com.example.data.PcFile
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The PC's home screen: clock, terminal, pinned functions, voice assistant and one search bar
 * that finds files on the PC and also sends commands to the assistant.
 */
@Composable
fun PcHomeScreen(
  currentDateTime: LocalDateTime,
  pc: PcController,
  pinned: List<PcFunction>,
  onOpen: (PcFunction) -> Unit,
  onUnpin: (PcFunction) -> Unit,
  onFullTerminal: () -> Unit,
  onBack: () -> Unit,
  active: Boolean,
  loadTerminal: Boolean,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val scope = rememberCoroutineScope()

  var typed by remember { mutableStateOf("") }
  var results by remember { mutableStateOf(emptyList<PcFile>()) }
  var searchNote by remember { mutableStateOf<String?>(null) }
  var chosen by remember { mutableStateOf<PcFile?>(null) }
  var confirmDelete by remember { mutableStateOf(false) }

  // Where uploads go on the PC is remembered between visits.
  val prefs = remember { context.getSharedPreferences("launcher_misc", Context.MODE_PRIVATE) }
  var uploadDir by remember { mutableStateOf(prefs.getString("pc_upload_dir", "From phone") ?: "From phone") }
  var showUploadPicker by remember { mutableStateOf(false) }
  var showBrowser by remember { mutableStateOf(false) }
  // A file from the PC waits here while the person picks which phone folder it is saved in.
  var pendingDl by remember { mutableStateOf<Pair<String, String>?>(null) }
  val dlTree =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
      val job = pendingDl
      pendingDl = null
      if (tree != null && job != null) {
        try {
          context.contentResolver.takePersistableUriPermission(
            tree,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        } catch (_: Exception) {
        }
        scope.launch {
          val ok = downloadToTree(context, job.first, job.second, tree)
          pc.reply = if (ok) "Saved " + job.second else "Download failed"
        }
      }
    }
  val pickFiles =
    rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
      if (uris.isNotEmpty()) {
        val target = uploadDir
        scope.launch {
          var problem: String? = null
          var sent = 0
          for ((index, uri) in uris.withIndex()) {
            pc.reply = "Sending file ${index + 1} of ${uris.size}…"
            problem = PcClient.upload(context, uri, target) {}
            if (problem != null) break
            sent++
          }
          pc.reply = problem ?: ("Sent $sent file" + (if (sent == 1) "" else "s") + " to /$target on the PC")
        }
      }
    }

  // Search shortly after typing stops.
  LaunchedEffect(typed) {
    searchNote = null
    if (typed.isBlank()) {
      results = emptyList()
    } else {
      delay(350)
      val found = PcClient.search(typed.trim())
      results = found ?: emptyList()
      searchNote =
        when {
          found == null -> "File search is not answering"
          found.isEmpty() -> "No matching files. Press search to ask the assistant."
          else -> null
        }
    }
  }

  LaunchedEffect(active) { if (!active) focusManager.clearFocus() }

  if (showUploadPicker) {
    PcBrowserDialog(
      foldersOnly = true,
      startDir = uploadDir,
      title = "Upload to which PC folder?",
      chooseLabel = "Upload here",
      onChooseFolder = { dir ->
        uploadDir = dir
        prefs.edit().putString("pc_upload_dir", dir).apply()
        showUploadPicker = false
        pickFiles.launch("*/*")
      },
      onDismiss = { showUploadPicker = false },
    )
  }
  if (showBrowser) {
    PcBrowserDialog(
      foldersOnly = false,
      startDir = "@roots",
      onChooseFolder = {},
      onDismiss = { showBrowser = false },
      title = "Download from the PC (then choose where on the phone)",
      onChooseFile = { path, name ->
        showBrowser = false
        pendingDl = Pair(PcClient.downloadUrl(path), name)
        dlTree.launch(null)
      },
    )
  }

  BackHandler(enabled = active) {
    when {
      typed.isNotEmpty() -> {
        typed = ""
        focusManager.clearFocus()
      }
      pc.reply != null -> pc.reply = null
      else -> onBack()
    }
  }

  fun ask(text: String) {
    typed = ""
    focusManager.clearFocus()
    pc.send(text)
  }

  val speak =
    rememberVoiceInput(context) { words -> pc.send(words) }

  val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
  val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    // With the keyboard open there is less room, so the extras step aside for the terminal.
    val isCompact = maxHeight < 520.dp

    Column(
      modifier =
        Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
      if (!isCompact) {
        Text(
          text = currentDateTime.format(timeFormatter),
          color = TextPrimary,
          fontSize = 56.sp,
          fontWeight = FontWeight.Light,
          lineHeight = 60.sp,
        )
        Text(
          text = currentDateTime.format(dateFormatter) + "  ·  PC",
          color = TextSecondary,
          fontSize = 18.sp,
          modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
      }

      TerminalBox(
        load = loadTerminal,
        active = active,
        online = pc.online,
        onFullScreen = onFullTerminal,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )

      Spacer(Modifier.height(8.dp))

      val reply = pc.reply
      if (reply != null) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(GlassCard)
              .padding(start = 14.dp, end = 4.dp, top = 10.dp),
        ) {
          Text(
            text = reply,
            color = TextPrimary,
            fontSize = 15.sp,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(max = if (isCompact) 60.dp else 120.dp)
                .verticalScroll(rememberScrollState())
                .padding(end = 10.dp),
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            BarButton("Stop voice") { pc.send("quiet") }
            BarButton("Close") { pc.reply = null }
          }
        }
        Spacer(Modifier.height(8.dp))
      }

      if (typed.isNotBlank() && (results.isNotEmpty() || searchNote != null)) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = if (isCompact) 130.dp else 200.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(GlassCard)
              .verticalScroll(rememberScrollState()),
        ) {
          searchNote?.let {
            Text(text = it, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
          }
          results.forEach { file ->
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable {
                    focusManager.clearFocus()
                    chosen = file
                    confirmDelete = false
                  }
                  .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Text(
                text = if (file.isFolder) file.name + "/" else file.name,
                color = TextPrimary,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = file.path,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        Spacer(Modifier.height(8.dp))
      }

      if (!isCompact) {
        if (pinned.isNotEmpty()) {
          PinnedFunctions(pinned, onOpen, onUnpin)
          Spacer(Modifier.height(10.dp))
        }
        if (pc.player != null) {
          NowPlayingCard(pc)
          Spacer(Modifier.height(10.dp))
        }
        TileButton(
          onClick = {
            pc.send("quiet")
            speak()
          },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, SubtleOutline),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Text(text = "Assistant  ·  tap to speak", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TileButton(
            onClick = { showUploadPicker = true },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SubtleOutline),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(text = "Upload file", fontSize = 15.sp, fontWeight = FontWeight.Medium)
          }
          TileButton(
            onClick = { showBrowser = true },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SubtleOutline),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(text = "Download file", fontSize = 15.sp, fontWeight = FontWeight.Medium)
          }
        }
        Spacer(Modifier.height(10.dp))
      }

      val shape = RoundedCornerShape(12.dp)
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(GlassCard)
            .border(1.dp, SubtleOutline, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          BasicTextField(
            value = typed,
            onValueChange = { typed = it },
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(TextPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (typed.isNotBlank()) ask(typed) }),
            modifier = Modifier.fillMaxWidth(),
          )
          if (typed.isEmpty()) {
            Text(
              text = "Search PC files or ask anything",
              color = TextSecondary,
              fontSize = 16.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (typed.isNotBlank()) BarButton("Ask") { ask(typed) }
      }

      Spacer(Modifier.height(8.dp))
      PcStatusBar(pc)
    }
  }

  val file = chosen
  if (file != null) {
    AlertDialog(
      onDismissRequest = { chosen = null },
      containerColor = DarkSurfaceElevated.solid(),
      title = { Text(text = file.name, color = TextPrimary, fontSize = 17.sp) },
      text = {
        Column {
          if (file.isFolder) {
            DialogAction("Open the Files screen") {
              chosen = null
              onOpen(PcFunction("files", "Files and upload"))
            }
          } else if (confirmDelete) {
            Text(text = "Delete this file from the PC?", color = TextSecondary, fontSize = 15.sp)
            DialogAction("Yes, delete") {
              chosen = null
              scope.launch {
                val done = PcClient.fileAction(file.path, "delete") != null
                if (done) results = results.filter { it.path != file.path }
                Toast.makeText(context, if (done) "Deleted" else "Could not delete", Toast.LENGTH_SHORT)
                  .show()
              }
            }
          } else {
            DialogAction("Open here (view)") {
              chosen = null
              pc.openRequest = "view:" + file.path
            }
            DialogAction("Play on PC") {
              chosen = null
              scope.launch {
                pc.reply = PcClient.fileAction(file.path, "play") ?: "Could not play it"
                pc.refresh()
              }
            }
            DialogAction("Download to phone") {
              chosen = null
              pendingDl = Pair(PcClient.downloadUrl(file.path), file.name)
              dlTree.launch(null)
            }
            DialogAction("Delete") { confirmDelete = true }
          }
        }
      },
      confirmButton = { BarButton("Cancel") { chosen = null } },
    )
  }
}

@Composable
private fun DialogAction(label: String, onClick: () -> Unit) {
  Text(
    text = label,
    color = TextPrimary,
    fontSize = 16.sp,
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedFunctions(
  pinned: List<PcFunction>,
  onOpen: (PcFunction) -> Unit,
  onUnpin: (PcFunction) -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    pinned.forEach { function ->
      key(function.id) {
        var menuOpen by remember { mutableStateOf(false) }
        Box(modifier = Modifier.weight(1f)) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(GlassElevated)
                .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
                .combinedClickable(
                  onClick = { onOpen(function) },
                  onLongClick = { menuOpen = true },
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = function.label,
              color = TextPrimary,
              fontSize = 14.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
              text = { Text("Unpin from PC home") },
              onClick = {
                menuOpen = false
                onUnpin(function)
              },
            )
          }
        }
      }
    }
  }
}

/** The PC's terminal in a box. It connects only after the PC page has been opened once. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TerminalBox(
  load: Boolean,
  active: Boolean,
  online: Boolean?,
  onFullScreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var webView by remember { mutableStateOf<WebView?>(null) }
  var failed by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(16.dp)
  val token = remember { Any() }

  fun retry() {
    failed = false
    webView?.loadUrl(PcClient.TERMINAL_URL)
  }

  // Reconnect by itself when the PC comes back.
  LaunchedEffect(online) { if (online == true && failed) retry() }

  // Close the terminal's keyboard when another page is swiped in.
  LaunchedEffect(active) {
    val view = webView
    if (!active && view != null && view.hasFocus()) {
      view.clearFocus()
      val keyboard =
        view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
      keyboard.hideSoftInputFromWindow(view.windowToken, 0)
    }
  }

  Column(
    modifier = modifier.clip(shape).background(GlassCard).border(1.dp, SubtleOutline, shape),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Terminal", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
      if (failed) BarButton("Retry") { retry() }
      BarButton("Full screen", onFullScreen)
    }
    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
      if (load) {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { context ->
            val cached = TerminalCache.view
            TerminalCache.owner = token
            if (cached != null) {
              (cached.parent as? ViewGroup)?.removeView(cached)
              (cached.context as? MutableContextWrapper)?.baseContext = context
              webView = cached
              cached
            } else
            WebView(MutableContextWrapper(context)).apply {
              layoutParams =
                ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
              setBackgroundColor(android.graphics.Color.BLACK)
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              webViewClient =
                object : WebViewClient() {
                  override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(PcClient.TERMINAL_RESIZE_JS, null)
                    view.evaluateJavascript(PcClient.TERMINAL_RECONNECT_JS, null)
                    view.evaluateJavascript(PcTheme.terminalJs(), null)
                  }

                  override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                  ) {
                    if (request.isForMainFrame) failed = true
                  }

                  override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse,
                  ) {
                    if (request.isForMainFrame) failed = true
                  }

                  override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                  ): Boolean = request.url.host != PcClient.HOST
                }
              loadUrl(PcClient.TERMINAL_URL)
              webView = this
              TerminalCache.view = this
            }
          },
          update = { view -> view.evaluateJavascript(PcTheme.terminalJs(), null) },
          onRelease = { view ->
            // Keep the session alive so coming back does not reload the terminal.
            webView = null
            if (TerminalCache.owner === token) (view.parent as? ViewGroup)?.removeView(view)
          },
        )
      }
      if (failed) {
        Box(
          modifier = Modifier.fillMaxSize().background(DarkCard),
          contentAlignment = Alignment.Center,
        ) {
          Text(text = "Terminal not reachable", color = TextSecondary, fontSize = 15.sp)
        }
      }
    }
  }
}
