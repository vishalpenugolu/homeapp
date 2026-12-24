package com.example.ui.theme

import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * One look for the whole launcher: a wallpaper (solid or gradient) and an accent, in a dark and a
 * light version.
 */
data class AppThemeDef(
  val name: String,
  val start: Color,
  val end: Color,
  val accent: Color,
  val lightStart: Color,
  val lightEnd: Color,
  val lightAccent: Color,
)

private fun t(
  name: String,
  s: Long, e: Long, a: Long,
  ls: Long, le: Long, la: Long,
) = AppThemeDef(name, Color(s), Color(e), Color(a), Color(ls), Color(le), Color(la))

val AppThemes =
  listOf(
    t("Midnight", 0xFF000000, 0xFF000000, 0xFFE6E6EA, 0xFFF6F6F7, 0xFFF6F6F7, 0xFF2A2D34),
    t("Charcoal", 0xFF121214, 0xFF121214, 0xFFD2C9B4, 0xFFF3F1EC, 0xFFF3F1EC, 0xFF6B5E43),
    t("Graphite", 0xFF1B1D22, 0xFF1B1D22, 0xFFA5BDDB, 0xFFEEF0F4, 0xFFEEF0F4, 0xFF3B5B87),
    t("Slate", 0xFF1C2430, 0xFF1C2430, 0xFF8FB7E0, 0xFFEAF0F7, 0xFFEAF0F7, 0xFF2F5F97),
    t("Ink", 0xFF0D1B2A, 0xFF0D1B2A, 0xFF7FC4D8, 0xFFE6F1F6, 0xFFE6F1F6, 0xFF17607A),
    t("Forest", 0xFF0F1F1A, 0xFF0F1F1A, 0xFF93D3AB, 0xFFE8F3EC, 0xFFE8F3EC, 0xFF2E6B47),
    t("Plum", 0xFF1E1426, 0xFF1E1426, 0xFFCFA8E6, 0xFFF2EAF6, 0xFFF2EAF6, 0xFF6E3F8A),
    t("Dusk", 0xFF141E30, 0xFF243B55, 0xFF9EC1F0, 0xFFE8EEF8, 0xFFD5E1F2, 0xFF31568C),
    t("Aurora", 0xFF0F2027, 0xFF2C5364, 0xFF8FD8D0, 0xFFE4F3F2, 0xFFCDE7E6, 0xFF1D6B6B),
    t("Ocean", 0xFF06141F, 0xFF0F3A4D, 0xFF7CC6E8, 0xFFE3F0F7, 0xFFC9E3EF, 0xFF14607F),
    t("Ember", 0xFF1A0F0F, 0xFF3A1F1C, 0xFFF0B38E, 0xFFF8EDE6, 0xFFF1D9CC, 0xFF9A4A22),
    t("Orchid", 0xFF150F1F, 0xFF3A2450, 0xFFD2A9F0, 0xFFF1E9F8, 0xFFE2D2F0, 0xFF7A3FA8),
    t("Moss", 0xFF0B1410, 0xFF24402F, 0xFFA6D98E, 0xFFEAF3E4, 0xFFD6E8CB, 0xFF3D6B1F),
    t("Twilight", 0xFF0B0B12, 0xFF2A2650, 0xFFB7B0F2, 0xFFECEAF8, 0xFFDAD6F0, 0xFF4B44A6),
  )

/** The chosen theme and whether it is shown dark or light. Everything below reads it. */
object ThemeState {
  var index by mutableIntStateOf(0)

  /** 0 = dark, 1 = light, 2 = follow the phone. */
  var mode by mutableIntStateOf(0)
  /** 0 plain, 1 aurora, 2 waves, 3 rings, 4 dots, 5 contours */
  var wallpaper by mutableIntStateOf(1)

  /** How solid the cards and buttons are, 0 (clear glass) to 100 (solid). */
  var tileOpacity by mutableIntStateOf(100)

  /** Kept up to date from the phone's own setting, for the "follow the phone" mode. */
  var systemDark by mutableStateOf(true)

  /** Screens that sit on top of a camera picture stay dark whatever the mode. */
  var forceDark by mutableIntStateOf(0)

  val isLight: Boolean
    get() = forceDark == 0 && (mode == 1 || (mode == 2 && !systemDark))
}

private val current: AppThemeDef
  get() = AppThemes[ThemeState.index.coerceIn(0, AppThemes.lastIndex)]

private val wallStart: Color get() = if (ThemeState.isLight) current.lightStart else current.start
private val wallEnd: Color get() = if (ThemeState.isLight) current.lightEnd else current.end
private val accentNow: Color get() = if (ThemeState.isLight) current.lightAccent else current.accent
private val base: Color get() = lerp(wallStart, wallEnd, 0.5f)
private val ink: Color get() = if (ThemeState.isLight) Color.Black else Color.White

/** The colours of a theme in the mode that is showing, for the theme picker. */
fun AppThemeDef.wallpaperStart(light: Boolean) = if (light) lightStart else start
fun AppThemeDef.wallpaperEnd(light: Boolean) = if (light) lightEnd else end
fun AppThemeDef.accentFor(light: Boolean) = if (light) lightAccent else accent

val PureBlack: Color get() = wallStart
private val white = Color.White

/**
 * Cards and buttons. Solid at 100, and clearer glass as the slider goes down: the colour stays a
 * little lighter than the wallpaper so the edges still read.
 */
private fun tile(darkK: Float, lightWhite: Float): Color {
  val a = ThemeState.tileOpacity.coerceIn(0, 100) / 100f
  val solid = if (ThemeState.isLight) lerp(white, base, lightWhite) else lerp(base, ink, darkK)
  if (a >= 0.999f) return solid
  // Glass: lighter than the wallpaper behind it, never a dark patch.
  val glass = lerp(solid, Color.White, if (ThemeState.isLight) 0f else (1f - a) * 0.6f)
  return glass.copy(alpha = a.coerceAtLeast(0.05f))
}

/** The same colours with no see-through: for sheets, menus and dialogs that must stay readable. */
fun Color.solid(): Color = copy(alpha = 1f)

val DarkCard: Color get() = tile(0.07f, 0.12f)
val DarkSurfaceElevated: Color get() = tile(0.12f, 0.0f)
val DarkKey: Color get() = tile(0.10f, 0.30f)
val DarkKeyPressed: Color get() = tile(0.17f, 0.48f)
val SubtleOutline: Color
  get() =
    if (ThemeState.isLight) lerp(Color.Black, accentNow, 0.35f).copy(alpha = 0.14f)
    else lerp(ink, accentNow, 0.25f).copy(alpha = 0.17f + (1f - ThemeState.tileOpacity / 100f) * 0.10f)

val ThemeAccent: Color get() = accentNow

/** The colour opposite the accent on the colour wheel: used for contacts, so they stand apart from apps. */
val ThemeComplement: Color
  get() {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accentNow.toArgb(), hsv)
    hsv[0] = (hsv[0] + 180f) % 360f
    hsv[1] = hsv[1].coerceIn(0.35f, 0.85f)
    hsv[2] = if (ThemeState.isLight) hsv[2].coerceIn(0.45f, 0.75f) else hsv[2].coerceIn(0.75f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
  }

/** Translucent surfaces: they let the wallpaper show through, so cards look the same on every theme. */
val GlassCard: Color get() = DarkCard
val GlassElevated: Color get() = DarkSurfaceElevated

val TextPrimary: Color get() = if (ThemeState.isLight) Color(0xFF0F1115) else Color(0xFFFFFFFF)
private val photoOn: Boolean get() = com.example.data.WallpaperStore.useImage && com.example.data.WallpaperStore.image != null

// Over a photo the quiet text is brighter (or darker in light mode) so it stays readable.
val TextSecondary: Color
  get() =
    if (ThemeState.isLight) lerp(Color(0xFF4A4E58), accentNow, 0.12f)
    else if (photoOn) Color(0xFFDADCE2)
    else lerp(Color(0xFF9A9AA2), accentNow, 0.3f)
val TextDimmed: Color
  get() =
    if (ThemeState.isLight) lerp(Color(0xFF7C818C), accentNow, 0.1f)
    else if (photoOn) Color(0xFFB4B8C2)
    else lerp(Color(0xFF5A5A62), accentNow, 0.2f)

/** The wallpaper: a plain colour, or a soft gradient. */
fun Modifier.themedBackground(): Modifier =
  (if (wallStart == wallEnd) background(wallStart)
  else background(Brush.linearGradient(listOf(wallStart, wallEnd))))
    .drawBehind {
      val photo = com.example.data.WallpaperStore.image
      if (com.example.data.WallpaperStore.useImage && photo != null) {
        val scale = maxOf(size.width / photo.width, size.height / photo.height)
        val srcW = (size.width / scale).toInt().coerceIn(1, photo.width)
        val srcH = (size.height / scale).toInt().coerceIn(1, photo.height)
        drawImage(
          photo,
          srcOffset = androidx.compose.ui.unit.IntOffset((photo.width - srcW) / 2, (photo.height - srcH) / 2),
          srcSize = androidx.compose.ui.unit.IntSize(srcW, srcH),
          dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
        )
        val dimAlpha = (if (ThemeState.isLight) maxOf(com.example.data.WallpaperStore.dim, 40) else com.example.data.WallpaperStore.dim) / 100f
        drawRect(wallStart.copy(alpha = dimAlpha))
        // A soft shade from top to bottom keeps text readable over busy pictures.
        if (!ThemeState.isLight) drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.34f))))
      } else drawWallpaperPattern(ThemeState.wallpaper, wallStart, wallEnd, accentNow, ThemeState.isLight)
    }

/** A small sample of one preset in the current theme, for the wallpaper picker. */
fun Modifier.wallpaperSample(style: Int): Modifier =
  background(Brush.linearGradient(listOf(wallStart, wallEnd))).drawBehind { drawWallpaperPattern(style, wallStart, wallEnd, accentNow, ThemeState.isLight) }

val WallpaperNames = listOf("Plain", "Aurora", "Waves", "Rings", "Dots", "Contours", "Mesh", "Spotlight", "Stripes", "Horizon", "Stars", "Bubbles", "Haze", "Dawn", "Glow", "Duo", "Corner", "Veil")

/**
 * Quiet patterns in the theme's own colours. They keep the top (clock) calm and put the detail low
 * and to the sides, away from the text.
 */
private fun wallStartFor(c: Color) = c

private fun DrawScope.drawWallpaperPattern(style: Int, start: Color, end: Color, accent: Color, light: Boolean) {
  val w = size.width
  val h = size.height
  if (w <= 0f || h <= 0f) return
  val ink = if (light) Color.Black else Color.White
  val strong = if (light) 0.5f else 1f
  when (style) {
    1 -> {
      drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.30f * strong), Color.Transparent), center = Offset(w * 0.95f, h * 0.08f), radius = w * 0.95f))
      drawRect(Brush.radialGradient(listOf(lerp(accent, ink, 0.35f).copy(alpha = 0.22f * strong), Color.Transparent), center = Offset(w * 0.05f, h * 0.62f), radius = w * 1.0f))
      drawRect(Brush.radialGradient(listOf(lerp(end, accent, 0.6f).copy(alpha = 0.30f * strong), Color.Transparent), center = Offset(w * 0.7f, h * 1.02f), radius = w * 0.9f))
    }
    2 -> {
      val layers = listOf(Triple(0.64f, 0.050f, 0.07f), Triple(0.74f, 0.045f, 0.10f), Triple(0.84f, 0.040f, 0.15f))
      layers.forEachIndexed { i, (top, amp, a) ->
        val path = Path()
        path.moveTo(0f, h)
        var x = 0f
        while (x <= w + 8f) {
          val y = h * top + h * amp * kotlin.math.sin((x / w) * 2f * Math.PI.toFloat() * (1.1f + i * 0.35f) + i * 1.7f)
          if (x == 0f) path.lineTo(0f, y) else path.lineTo(x, y)
          x += 8f
        }
        path.lineTo(w, h)
        path.close()
        drawPath(path, lerp(accent, ink, 0.15f * i).copy(alpha = a * strong * 1.3f))
      }
    }
    3 -> {
      val c = Offset(w * 0.92f, h * 0.80f)
      for (i in 1..9) {
        drawCircle(accent.copy(alpha = (0.20f - i * 0.016f).coerceAtLeast(0.03f) * strong), radius = w * 0.17f * i, center = c, style = Stroke(width = 1.4f))
      }
      drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f * strong), Color.Transparent), center = c, radius = w * 0.6f), radius = w * 0.6f, center = c)
    }
    4 -> {
      val gap = 26.dp.toPx()
      var y = gap
      while (y < h) {
        var x = gap
        // The dots fade out toward the top so the clock stays clean.
        val fade = ((y / h) - 0.25f).coerceIn(0f, 1f)
        while (x < w) {
          drawCircle(ink.copy(alpha = 0.16f * fade * (if (light) 0.8f else 1f)), radius = 1.5f, center = Offset(x, y))
          x += gap
        }
        y += gap
      }
      drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.24f * strong), Color.Transparent), center = Offset(w * 0.5f, h * 1.05f), radius = w * 0.95f))
    }
    6 -> {
      val tints = listOf(accent, lerp(accent, Color(0xFFFF7AA8), 0.45f), lerp(accent, Color(0xFF6AA7FF), 0.5f), lerp(end, accent, 0.5f))
      val spots = listOf(Offset(0.1f, 0.12f), Offset(0.95f, 0.30f), Offset(0.15f, 0.78f), Offset(0.85f, 0.95f))
      spots.forEachIndexed { i, p ->
        drawRect(Brush.radialGradient(listOf(tints[i].copy(alpha = 0.28f * strong), Color.Transparent), center = Offset(w * p.x, h * p.y), radius = w * 0.75f))
      }
    }
    7 -> {
      drawRect(Brush.radialGradient(listOf(lerp(accent, ink, 0.4f).copy(alpha = 0.26f * strong), Color.Transparent), center = Offset(w * 0.5f, -h * 0.05f), radius = h * 0.75f))
      drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (light) 0.07f else 0.35f)), center = Offset(w * 0.5f, h * 0.45f), radius = h * 0.85f))
    }
    8 -> {
      val gap = 22.dp.toPx()
      var x = -h
      while (x < w) {
        drawLine(accent.copy(alpha = 0.10f * strong), Offset(x, h), Offset(x + h * 0.6f, 0f), strokeWidth = 1.2f)
        x += gap
      }
      drawRect(Brush.verticalGradient(listOf(wallStartFor(start), Color.Transparent), startY = 0f, endY = h * 0.45f))
    }
    9 -> {
      val c = Offset(w * 0.5f, h * 0.93f)
      drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.38f * strong), Color.Transparent), center = c, radius = w * 0.9f), radius = w * 0.9f, center = c)
      drawCircle(accent.copy(alpha = 0.16f * strong), radius = w * 0.26f, center = c)
      for (i in 0 until 7) {
        val y = h * (0.80f + i * 0.03f)
        drawLine(start.copy(alpha = 0.55f), Offset(0f, y), Offset(w, y), strokeWidth = 1.5f + i * 0.9f)
      }
    }
    10 -> {
      var seed = 7L
      fun next(): Float { seed = (seed * 1103515245L + 12345L) and 0x7fffffffL; return (seed % 10000L) / 10000f }
      for (i in 0 until 90) {
        val x = next() * w
        val y = next() * h
        val r = 0.6f + next() * 1.8f
        val a = (0.10f + next() * 0.45f) * (if (light) 0.6f else 1f)
        drawCircle((if (next() > 0.8f) accent else ink).copy(alpha = a), radius = r, center = Offset(x, y))
      }
    }
    11 -> {
      val spec = listOf(Triple(0.85f, 0.18f, 0.22f), Triple(0.10f, 0.45f, 0.16f), Triple(0.70f, 0.72f, 0.28f), Triple(0.20f, 0.92f, 0.20f), Triple(0.95f, 0.50f, 0.10f))
      spec.forEachIndexed { i, (px, py, rr) ->
        val cc = Offset(w * px, h * py)
        drawCircle(Brush.radialGradient(listOf(lerp(accent, ink, 0.2f * i / 4f).copy(alpha = 0.30f * strong), accent.copy(alpha = 0.04f * strong)), center = cc, radius = w * rr), radius = w * rr, center = cc)
      }
    }
    12 -> {
      // Haze: one soft wash of the accent across the whole screen, no shapes.
      drawRect(accent.copy(alpha = 0.16f * strong))
      drawRect(Brush.verticalGradient(listOf(Color.Transparent, end.copy(alpha = 0.5f))))
    }
    13 -> {
      // Dawn: light rising from the bottom edge.
      drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.34f * strong)), startY = h * 0.35f, endY = h))
    }
    14 -> {
      // Glow: a wide soft light behind the middle of the screen.
      drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.30f * strong), Color.Transparent), center = Offset(w * 0.5f, h * 0.42f), radius = h * 0.62f))
    }
    15 -> {
      // Duo: two colours meeting on a diagonal.
      drawRect(Brush.linearGradient(listOf(lerp(start, accent, 0.30f), lerp(end, accent, 0.05f), lerp(end, ink, 0.05f)), start = Offset(0f, 0f), end = Offset(w, h)))
    }
    16 -> {
      // Corner: light spilling in from the top corner.
      drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.42f * strong), Color.Transparent), center = Offset(w, 0f), radius = h * 0.75f))
    }
    17 -> {
      // Veil: a soft band of colour across the lower half.
      drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.20f * strong), Color.Transparent), startY = h * 0.30f, endY = h * 0.95f))
    }
    5 -> {
      for (i in 0 until 13) {
        val path = Path()
        val base = h * (0.30f + i * 0.055f)
        var x = 0f
        while (x <= w + 8f) {
          val y = base + h * 0.05f * kotlin.math.sin((x / w) * 5.2f + i * 0.42f) + h * 0.025f * kotlin.math.sin((x / w) * 11f - i * 0.3f)
          if (x == 0f) path.moveTo(0f, y) else path.lineTo(x, y)
          x += 8f
        }
        drawPath(path, accent.copy(alpha = (0.05f + i * 0.012f) * strong), style = Stroke(width = 1.4f))
      }
    }
  }
}
