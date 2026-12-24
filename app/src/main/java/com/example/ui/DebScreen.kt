package com.example.ui

import com.example.ui.theme.themedBackground
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.PcClient
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * One PC function shown full screen over the launcher pages. [screen] is a screen name on the
 * PC's page, or "terminal" for the full-screen terminal.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun PcFunctionScreen(screen: String, pc: PcController, onClose: () -> Unit) {
  val startUrl = if (screen == "terminal") PcClient.TERMINAL_URL else PcClient.PAGE_URL
  var webView by remember { mutableStateOf<WebView?>(null) }
  val token = remember { Any() }
  var failed by remember { mutableStateOf(false) }
  var ready by remember { mutableStateOf(false) }
  var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  val filePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      val uris = mutableListOf<Uri>()
      if (result.resultCode == Activity.RESULT_OK && data != null) {
        val clip = data.clipData
        if (clip != null) {
          for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        } else {
          data.data?.let { uris.add(it) }
        }
      }
      fileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
      fileCallback = null
    }

  val appContext = LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  var pendingDownload by remember { mutableStateOf<Pair<String, String>?>(null) }
  val treePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
      val job = pendingDownload
      pendingDownload = null
      if (tree != null && job != null) {
        try {
          appContext.contentResolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        } catch (_: Exception) {
        }
        android.widget.Toast.makeText(appContext, "Downloading " + job.second, android.widget.Toast.LENGTH_SHORT).show()
        scope.launch {
          val ok = downloadToTree(appContext, job.first, job.second, tree)
          android.widget.Toast.makeText(
            appContext,
            if (ok) "Saved " + job.second else "Download failed",
            android.widget.Toast.LENGTH_SHORT,
          ).show()
        }
      }
    }

  val speak =
    rememberVoiceInput(LocalContext.current) { words ->
      webView?.evaluateJavascript("send(${JSONObject.quote(words)})", null)
    }

  BackHandler {
    val view = webView
    if (!failed && view != null && view.canGoBack()) view.goBack() else onClose()
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        // Touches stop here and do not reach the launcher pages underneath.
        .pointerInput(Unit) { detectTapGestures {} }
        .windowInsetsPadding(WindowInsets.safeDrawing),
  ) {
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
          val shared = if (screen == "terminal") TerminalCache.view else null
          if (screen == "terminal") TerminalCache.owner = token
          if (shared != null) {
            // Full screen takes over the same terminal as the home screen, so nothing is lost.
            (shared.parent as? ViewGroup)?.removeView(shared)
            (shared.context as? android.content.MutableContextWrapper)?.baseContext = context
            webView = shared
            ready = true
            shared
          } else
          WebView(if (screen == "terminal") android.content.MutableContextWrapper(context) else context).apply {
          layoutParams =
            ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
          // Pages let the launcher's wallpaper show through; the terminal stays solid black.
          setBackgroundColor(if (screen == "terminal") android.graphics.Color.BLACK else android.graphics.Color.TRANSPARENT)
          settings.javaScriptEnabled = true
          // Songs played on this phone from the PC page start and continue by themselves.
          settings.mediaPlaybackRequiresUserGesture = false
          settings.domStorageEnabled = true

          addJavascriptInterface(
            object {
              @JavascriptInterface
              fun close() {
                post { onClose() }
              }

              /** The page asks to save a file from the PC; the person picks the folder on the phone. */
              @JavascriptInterface
              fun download(url: String, name: String) {
                post {
                  pendingDownload = Pair(url, name)
                  treePicker.launch(null)
                }
              }

              @JavascriptInterface
              fun listen() {
                post { speak() }
              }
            },
            "Deb",
          )

          webViewClient =
            object : WebViewClient() {
              override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                failed = false
                ready = false
              }

              override fun onPageFinished(view: WebView, url: String) {
                val address = Uri.parse(url)
                if (address.host == PcClient.HOST && address.port == -1) {
                  val script = context.assets.open("deb.js").bufferedReader().use { it.readText() }
                  view.evaluateJavascript(script, null)
                  view.evaluateJavascript(PcTheme.pageJs(), null)
                  val open =
                    try {
                      when {
                        screen.startsWith("view:") ->
                          "open_('files');viewPath(" + JSONObject.quote(screen.removePrefix("view:")) + ")"
                        screen.startsWith("phone:") -> {
                          val j = JSONObject(screen.removePrefix("phone:"))
                          "open_('music');M.out='phone';lpStart(" + j.getJSONArray("ids") + ",0," + j.optBoolean("shuffle") + ")"
                        }
                        screen.startsWith("find:") -> {
                          val j = JSONObject(screen.removePrefix("find:"))
                          "open_('files');\$('xgq').value=" + JSONObject.quote(j.optString("q")) +
                            ";\$('xgk').value=" + JSONObject.quote(j.optString("kind")) + ";xGlobal()"
                        }
                        else -> "open_('$screen')"
                      }
                    } catch (_: Exception) {
                      "open_('files')"
                    }
                  view.evaluateJavascript(open) { ready = true }
                } else {
                  if (address.port == 8443) view.evaluateJavascript(PcClient.TERMINAL_RESIZE_JS, null)
                  view.evaluateJavascript(PcClient.TERMINAL_RECONNECT_JS, null)
                  view.evaluateJavascript(PcTheme.terminalJs(), null)
                  ready = true
                }
              }

              override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
              ) {
                if (request.isForMainFrame) failed = true
              }

              // Tailscale is up but the PC's control server is not answering.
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
              ): Boolean {
                // Only the PC opens inside the launcher.
                if (request.url.host == PcClient.HOST) return false
                try {
                  context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (_: ActivityNotFoundException) {
                }
                return true
              }
            }

          // The default client also shows the page's confirm and prompt boxes.
          webChromeClient =
            object : WebChromeClient() {
              override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: WebChromeClient.FileChooserParams,
              ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = params.createIntent()
                if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                  intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                return try {
                  filePicker.launch(intent)
                  true
                } catch (_: ActivityNotFoundException) {
                  fileCallback = null
                  false
                }
              }
            }

          setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            downloadFromPc(context, url, URLUtil.guessFileName(url, contentDisposition, mimeType))
          }

          loadUrl(startUrl)
          webView = this
          if (screen == "terminal") TerminalCache.view = this
          }
        },
        update = { view ->
          // The page and the terminal follow the launcher's theme as soon as it changes.
          view.evaluateJavascript(PcTheme.pageJs(), null)
          view.evaluateJavascript(PcTheme.terminalJs(), null)
        },
        onRelease = { view ->
          webView = null
          if (screen == "terminal") {
            if (TerminalCache.owner === token) (view.parent as? ViewGroup)?.removeView(view)
          } else view.destroy()
        },
      )

      // Covers the page until the wanted screen is showing, or if the PC cannot be reached.
      if (failed || !ready) {
        Column(
          modifier = Modifier.fillMaxSize().themedBackground().padding(24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (failed) {
            Text(text = "PC not reachable", color = TextPrimary, fontSize = 22.sp)
            Text(text = "Check the PC and Tailscale.", color = TextSecondary, fontSize = 15.sp)
            BarButton("Retry") {
              failed = false
              webView?.loadUrl(startUrl)
            }
          } else {
            Text(text = "Opening…", color = TextSecondary, fontSize = 16.sp)
          }
          BarButton("‹ Back", onClose)
        }
      }
    }
    PcStatusBar(pc, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
  }
}
