package com.example.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkKey
import com.example.ui.theme.DarkKeyPressed
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThemeAccent
import com.example.ui.theme.ThemeState
import com.example.ui.theme.accentFor
import com.example.ui.theme.AppThemes
import com.example.ui.theme.solid
import com.example.ui.theme.wallpaperEnd
import com.example.ui.theme.wallpaperStart

/** Colours for the PC's web pages and its terminal, taken from the launcher's current theme. */
object PcTheme {
  private fun hex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)

  private fun rgba(c: Color): String = "rgba(${(c.red * 255).toInt()},${(c.green * 255).toInt()},${(c.blue * 255).toInt()},${"%.2f".format(java.util.Locale.US, c.alpha)})"

  /** Reading the theme here means a theme change re-runs whatever calls this. */
  fun pageJs(): String {
    val light = ThemeState.isLight
    val t = AppThemes[ThemeState.index.coerceIn(0, AppThemes.lastIndex)]
    val bg1 = hex(t.wallpaperStart(light))
    val bg2 = hex(t.wallpaperEnd(light))
    val accent = hex(ThemeAccent)
    val css =
      ":root{--bg:transparent;--card:${rgba(DarkCard)};--solid:${hex(DarkCard.solid())};--key:${rgba(DarkKey)};--press:${hex(DarkKeyPressed.solid())};" +
        "--line:${rgba(SubtleOutline)};--text:${hex(TextPrimary)};--dim:${hex(TextSecondary)};--faint:${hex(TextDimmed)};" +
        "--accent:$accent;--on:${hex(PureBlack)}}" +
        "html,body{background:transparent!important;color:${hex(TextPrimary)}!important}" +
        "input,select{background:${rgba(DarkKey)}!important;color:${hex(TextPrimary)}!important}" +
        ".card,.xr{background:${rgba(DarkCard)}!important}#drawer,#pkbox,#dlbox{background:${hex(DarkCard.solid())}!important}" +
        ".xr.sel,.pl.on{background:${rgba(DarkKeyPressed)}!important}" +
        "small,#free,#where{color:${hex(TextSecondary)}!important}"
    return "(function(){var s=document.getElementById('apptheme');if(!s){s=document.createElement('style');s.id='apptheme';" +
      "document.head.appendChild(s)}s.textContent='" + css.replace("'", "") + "'})()"
  }

  /** The terminal (ttyd) page: its background, text and cursor. */
  fun terminalJs(): String {
    val th =
      "{background:'${hex(PureBlack)}',foreground:'${hex(TextPrimary)}',cursor:'${hex(ThemeAccent)}'," +
        "selectionBackground:'${hex(ThemeAccent)}55'}"
    return "(function(){try{document.body.style.background='${hex(PureBlack)}';var t=window.term;if(t){" +
      "if(t.options){t.options.theme=$th}else if(t.setOption){t.setOption('theme',$th)}}}catch(e){}})()"
  }
}
