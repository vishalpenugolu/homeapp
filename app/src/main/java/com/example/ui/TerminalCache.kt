package com.example.ui

import android.webkit.WebView

/** Keeps the terminal page alive so the box on the home screen and the full-screen terminal share one session. */
internal object TerminalCache {
  var view: WebView? = null

  /** Whichever screen took the terminal last. A screen that is leaving must not pull it away from the one arriving. */
  var owner: Any? = null
}
