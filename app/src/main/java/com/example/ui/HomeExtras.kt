package com.example.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.withContext
import com.example.ui.theme.wallpaperSample
import com.example.data.PcClient
import com.example.data.Backup
import kotlinx.coroutines.flow.collectLatest
import com.example.ui.theme.GlassElevated
import com.example.ui.theme.GlassCard
import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.GeminiClient
import com.example.data.HomeSettings
import com.example.ui.theme.AppThemes
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkKey
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThemeAccent
import com.example.ui.theme.ThemeState
import com.example.ui.theme.accentFor
import com.example.ui.theme.solid
import com.example.ui.theme.wallpaperEnd
import com.example.ui.theme.wallpaperStart
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A fast fling makes a list pull back slightly (smaller and softer), then it eases back when the
 * scrolling slows. It only changes how the whole list is drawn, so it costs almost nothing.
 */
@Composable
fun Modifier.zoomOnFastScroll(state: androidx.compose.foundation.lazy.LazyListState): Modifier {
  val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
  val zoom = remember { androidx.compose.animation.core.Animatable(0f) }
  LaunchedEffect(state) {
    androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.collectLatest { moving ->
      if (moving) {
        // While the list moves, read its speed every frame and follow it right away.
        fun position(): Float {
          val size = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.toFloat() ?: rowPx
          return state.firstVisibleItemIndex * size + state.firstVisibleItemScrollOffset
        }
        var last = position()
        var lastTime = withFrameNanos { it }
        var speed = 0f
        while (true) {
          val now = withFrameNanos { it }
          val seconds = ((now - lastTime) / 1_000_000_000f).coerceAtLeast(0.001f)
          val pos = position()
          speed = speed * 0.6f + (kotlin.math.abs(pos - last) / seconds) * 0.4f
          last = pos
          lastTime = now
          val target = ((speed - 1500f) / 2800f).coerceIn(0f, 1f)
          zoom.snapTo(zoom.value + (target - zoom.value) * 0.35f)
        }
      } else {
        zoom.animateTo(0f, androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessLow))
      }
    }
  }
  return graphicsLayer {
    val z = zoom.value
    scaleX = 1f - 0.07f * z
    scaleY = scaleX
    alpha = 1f - 0.28f * z
  }
}

/** Opens the notification shade, the same as pulling down from the top of the screen. */
fun expandNotifications(context: android.content.Context) {
  try {
    val bar = context.getSystemService("statusbar") ?: return
    bar.javaClass.getMethod("expandNotificationsPanel").invoke(bar)
  } catch (_: Throwable) {
  }
}

/**
 * Notices a long downward swipe that starts in the upper part of the screen. It only watches, so
 * scrolling and the page swipe keep working as usual.
 */
fun Modifier.onSwipeDown(enabled: Boolean, topLimit: Float = 0.55f, onBelow: (() -> Unit)? = null, action: () -> Unit): Modifier =
  if (!enabled) this
  else
    composed {
      // Always use the latest settings and actions: the gesture block below is not restarted.
      val limit by androidx.compose.runtime.rememberUpdatedState(topLimit)
      val below by androidx.compose.runtime.rememberUpdatedState(onBelow)
      val top by androidx.compose.runtime.rememberUpdatedState(action)
      pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          val inTop = down.position.y <= size.height * limit
          if (!inTop && below == null) return@awaitEachGesture
          val need = if (inTop) 140.dp.toPx() else 70.dp.toPx()
          var last = down.position
          var total = 0f
          var fired = false
          while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: break
            if (!change.pressed) break
            total += change.position.y - last.y
            last = change.position
            if (!fired && total > need && kotlin.math.abs(change.position.x - down.position.x) < total * 0.6f) {
              fired = true
              if (inTop) top() else below?.invoke()
            }
          }
        }
      }
    }

/** The AI conversation shown on the home screen. The last three exchanges are kept. */
object AiChat {
  val turns: SnapshotStateList<GeminiClient.Turn> = mutableStateListOf()
  var loading by mutableStateOf(false)

  /** Counts touches on the card, so it is not taken away while someone is reading it. */
  var touches by mutableIntStateOf(0)

  fun clear() {
    turns.clear()
    loading = false
  }

  fun send(scope: CoroutineScope, question: String) {
    if (loading) return
    turns.add(GeminiClient.Turn(true, question))
    while (turns.size > 6) turns.removeAt(0)
    loading = true
    val history = turns.toList()
    scope.launch {
      val answer = GeminiClient.ask(HomeSettings.geminiKey, HomeSettings.geminiModel, history)
      turns.add(GeminiClient.Turn(false, answer))
      while (turns.size > 6) turns.removeAt(0)
      loading = false
    }
  }
}

@Composable
fun AiCard(modifier: Modifier = Modifier) {
  val scroll = rememberScrollState()
  LaunchedEffect(AiChat.turns.size, AiChat.loading) { scroll.animateScrollTo(scroll.maxValue) }
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(GlassCard)
        .border(1.dp, SubtleOutline, RoundedCornerShape(16.dp))
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .pointerInput(Unit) {
          awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            AiChat.touches++
          }
        },
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text("AI", color = ThemeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
      Text(
        "✕",
        color = TextSecondary,
        fontSize = 16.sp,
        modifier = Modifier.clickable { AiChat.clear() }.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
    Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(scroll)) {
      for (turn in AiChat.turns) {
        if (turn.fromUser) {
          Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            Text(
              turn.text,
              color = TextPrimary,
              fontSize = 13.sp,
              modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(GlassElevated).padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        } else {
          Text(turn.text, color = TextPrimary.copy(alpha = 0.92f), fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
        }
      }
      if (AiChat.loading) Text("…", color = TextSecondary, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
    }
  }
}

/** The symbol on the round search button: a magnifier for Google, three bars for AI. */
@Composable
fun SearchGlyph(ai: Boolean, color: Color, modifier: Modifier = Modifier) {
  androidx.compose.foundation.Canvas(modifier = modifier.size(22.dp)) {
    val w = 2.2.dp.toPx()
    if (ai) {
      for (i in 0..2) {
        val x = size.width * (0.2f + 0.3f * i)
        drawLine(color, Offset(x, size.height * 0.18f), Offset(x, size.height * 0.82f), strokeWidth = w + 0.4.dp.toPx(), cap = StrokeCap.Round)
      }
    } else {
      val r = size.width * 0.3f
      val c = Offset(size.width * 0.42f, size.height * 0.42f)
      drawCircle(color, radius = r, center = c, style = Stroke(width = w))
      drawLine(color, Offset(c.x + r * 0.72f, c.y + r * 0.72f), Offset(size.width * 0.9f, size.height * 0.9f), strokeWidth = w, cap = StrokeCap.Round)
    }
  }
}

/** Something that can be dragged around while arranging, and stays put otherwise. */
@Composable
fun PlacedBlock(
  fx: Float,
  fy: Float,
  areaW: Int,
  areaH: Int,
  arranging: Boolean,
  locked: Boolean,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  content: @Composable () -> Unit,
) {
  var size by remember { mutableStateOf(IntSize.Zero) }
  val maxX = (areaW - size.width).coerceAtLeast(1)
  val maxY = (areaH - size.height).coerceAtLeast(1)
  val curX by rememberUpdatedState(fx)
  val curY by rememberUpdatedState(fy)
  val move by rememberUpdatedState(onMove)
  val end by rememberUpdatedState(onMoveEnd)
  val outline = if (locked) Color(0xFFE8B86A) else ThemeAccent
  Box(
    modifier =
      Modifier
        .offset { IntOffset((fx.coerceIn(0f, 1f) * maxX).roundToInt(), (fy.coerceIn(0f, 1f) * maxY).roundToInt()) }
        .onSizeChanged { size = it }
        .then(
          if (arranging)
            Modifier.drawBehind {
              drawRoundRect(
                color = outline,
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
              )
            }
          else Modifier,
        )
        .then(
          if (arranging && !locked)
            Modifier.pointerInput(maxX, maxY) {
              detectDragGestures(onDragEnd = { end() }) { change, drag ->
                change.consume()
                val nx = (curX.coerceIn(0f, 1f) * maxX + drag.x).coerceIn(0f, maxX.toFloat()) / maxX
                val ny = (curY.coerceIn(0f, 1f) * maxY + drag.y).coerceIn(0f, maxY.toFloat()) / maxY
                move(nx, ny)
              }
            }
          else Modifier,
        ),
  ) {
    content()
  }
}

private val CLOCK_SIZES = listOf(40, 56, 72, 92)
private val CLOCK_COLORS = listOf(Color(0xFFFFFFFF), Color(0xFFCFE0FF), Color(0xFFCDEEDD), Color(0xFFF6D3DC), Color(0xFFF1DEB0))

@Composable
fun ClockBlock(now: LocalDateTime, compact: Boolean) {
  val s = HomeSettings
  val locale = Locale.getDefault()
  val timeText = now.format(DateTimeFormatter.ofPattern(if (s.clockFormat == 1) "h:mm a" else "HH:mm", locale))
  val dateText =
    now.format(
      DateTimeFormatter.ofPattern(
        when (s.dateStyle) {
          1 -> "EEE, d MMM"
          2 -> "d MMM"
          3 -> "dd/MM/yyyy"
          else -> "EEEE, d MMMM"
        },
        locale,
      ),
    )
  val family =
    when (s.clockFont) {
      2 -> FontFamily.Serif
      3 -> FontFamily.Monospace
      4 -> FontFamily(Typeface.create("sans-serif-rounded", Typeface.NORMAL))
      else -> FontFamily.SansSerif
    }
  val weight =
    when (s.clockFont) {
      1 -> FontWeight.Bold
      2 -> FontWeight.Normal
      0 -> FontWeight.Light
      else -> FontWeight.Light
    }
  val base = CLOCK_SIZES[s.clockSize.coerceIn(0, 3)] * (if (compact) 0.75f else 1f)
  val color = if (s.clockColor in CLOCK_COLORS.indices) CLOCK_COLORS[s.clockColor] else ThemeAccent
  val align = when (s.clockAlign) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start }
  val horiz = when (s.clockAlign) { 1 -> Alignment.CenterHorizontally; 2 -> Alignment.End; else -> Alignment.Start }
  Column(horizontalAlignment = horiz) {
    Text(
      text = timeText,
      color = color,
      fontFamily = family,
      fontWeight = weight,
      fontSize = base.sp,
      lineHeight = (base * 1.07f).sp,
      textAlign = align,
      modifier = Modifier.testTag("clock_text"),
    )
    if (s.clockFormat != 2) {
      Text(
        text = dateText,
        color = color.copy(alpha = 0.72f),
        fontSize = (base * 0.32f).coerceAtLeast(13f).sp,
        textAlign = align,
        modifier = Modifier.padding(top = 2.dp).testTag("date_text"),
      )
    }
  }
}

/** The small :: button. Tap opens the photo, long-press opens settings. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColonButton(arranging: Boolean, onTap: () -> Unit, onLong: () -> Unit) {
  Box(
    modifier =
      Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(GlassCard)
        .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
        .then(if (arranging) Modifier else Modifier.combinedClickable(onClick = onTap, onLongClick = onLong)),
    contentAlignment = Alignment.Center,
  ) {
    Text("::", color = ThemeAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
  }
}

/** The photo, full screen, in its own shape. Pinch to zoom, double-tap to reset, tap to close. */
@Composable
fun PhotoViewer(onClose: () -> Unit) {
  val file = HomeSettings.photo
  val bitmap = remember(HomeSettings.photoVersion) { file?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }
  Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Black)
          .pointerInput(Unit) {
            detectTapGestures(
              onTap = { onClose() },
              onDoubleTap = {
                if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
              },
            )
          }
          .pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
              scale = (scale * zoom).coerceIn(1f, 6f)
              offset = if (scale <= 1f) Offset.Zero else offset + pan
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = "Your photo",
          contentScale = ContentScale.Fit,
          modifier =
            Modifier
              .fillMaxSize()
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
        )
      } else {
        Text("No photo yet", color = TextSecondary)
      }
      Text(
        "✕",
        color = Color.White,
        fontSize = 20.sp,
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp)
            .clip(CircleShape)
            .background(Color(0x66000000))
            .clickable { onClose() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    options.forEachIndexed { i, name ->
      val on = i == selected
      Text(
        name,
        color = if (on) PureBlack else TextPrimary,
        fontSize = 13.sp,
        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
        modifier =
          Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) ThemeAccent else DarkSurfaceElevated)
            .clickable { onSelect(i) }
            .padding(horizontal = 12.dp, vertical = 7.dp),
      )
    }
  }
}

@Composable
private fun SectionTitle(text: String) {
  Text(text, color = ThemeAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
}

/** Opened by long-pressing the :: button. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeSettingsSheet(
  onDismiss: () -> Unit,
  onArrange: () -> Unit,
  onPickPhoto: () -> Unit,
  pinned: List<com.example.data.AppInfo> = emptyList(),
  onMovePinned: (String, Int) -> Unit = { _, _ -> },
  onUnpinApp: (com.example.data.AppInfo) -> Unit = {},
) {
  var arrangingPinned by remember { mutableStateOf(false) }
  val s = HomeSettings
  val haptic = rememberHaptic()
  var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(-1) }
  androidx.activity.compose.BackHandler(enabled = page != -1) { page = -1 }
  ModalBottomSheet(
    onDismissRequest = {
      s.save()
      onDismiss()
    },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = DarkCard.solid(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
      if (arrangingPinned) {
        ArrangePinnedDialog(pinned, onMovePinned, onUnpinApp) { arrangingPinned = false }
      }
      if (page == -1) {
        Text("Home settings", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        SettingsRow("Appearance", "${AppThemes[ThemeState.index.coerceIn(0, AppThemes.lastIndex)].name} · ${listOf("Dark", "Light", "Auto")[ThemeState.mode.coerceIn(0, 2)]} · ") { page = 0 }
        SettingsRow("Wallpaper", if (com.example.data.WallpaperStore.useImage) "Your photo, dimmed ${com.example.data.WallpaperStore.dim}%" else "${com.example.ui.theme.WallpaperNames[ThemeState.wallpaper.coerceIn(0, com.example.ui.theme.WallpaperNames.lastIndex)]} preset") { page = 6 }
        SettingsRow("Home screen", "Clock, date, :: button, photo and pinned apps") { page = 1 }
        SettingsRow("Screens and layout", "${com.example.ui.LayoutNames[s.layoutPreset.coerceIn(0, 9)]} layout, order of the four screens") { page = 2 }
        SettingsRow("Search and AI", "${if (s.buttonAsAi) "Round button is AI" else "Round button is Google"} · key ${if (s.geminiKey.isBlank()) "not set" else "saved"}") { page = 3 }
        SettingsRow("Classes", "Silence phone: ${listOf("off", "alarms only", "priority only")[s.silenceMode.coerceIn(0, 2)]}") { page = 4 }
        SettingsRow("Backup and restore", "Save and restore your setup") { page = 5 }
      } else {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
          Text("‹", color = ThemeAccent, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { page = -1 }.padding(horizontal = 12.dp, vertical = 2.dp))
          Text(listOf("Appearance", "Home screen", "Screens and layout", "Search and AI", "Classes", "Backup and restore", "Wallpaper")[page.coerceIn(0, 6)], color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        if (page == 0) {
        OptionRow("Mode", listOf("Dark", "Light", "Auto (follow phone)"), ThemeState.mode) {
          ThemeState.mode = it
          s.save()
        }
        Text(
          "Tile opacity: ${ThemeState.tileOpacity}%  (100 solid, lower is clearer glass)",
          color = TextSecondary,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 12.dp),
        )
        androidx.compose.material3.Slider(
          value = ThemeState.tileOpacity.toFloat(),
          onValueChange = { ThemeState.tileOpacity = it.toInt() },
          onValueChangeFinished = { s.save() },
          valueRange = 0f..100f,
          colors =
            androidx.compose.material3.SliderDefaults.colors(
              thumbColor = ThemeAccent,
              activeTrackColor = ThemeAccent,
              inactiveTrackColor = SubtleOutline,
            ),
        )
        Text(AppThemes[ThemeState.index.coerceIn(0, AppThemes.lastIndex)].name, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          AppThemes.forEachIndexed { i, t ->
            Box(
              modifier =
                Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(Brush.linearGradient(listOf(t.wallpaperStart(ThemeState.isLight), t.wallpaperEnd(ThemeState.isLight), t.accentFor(ThemeState.isLight).copy(alpha = 0.55f))))
                  .border(if (i == ThemeState.index) 2.dp else 1.dp, if (i == ThemeState.index) Color.White else SubtleOutline, CircleShape)
                  .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    ThemeState.index = i
                    s.save()
                  },
            )
          }
        }

        }
        if (page == 1) {
        OptionRow("Style", listOf("Light", "Bold", "Serif", "Mono", "Rounded"), s.clockFont) { s.clockFont = it; s.save() }
        OptionRow("Size", listOf("S", "M", "L", "XL"), s.clockSize) { s.clockSize = it; s.save() }
        OptionRow("Time", listOf("24 hour", "12 hour", "Time only"), s.clockFormat) { s.clockFormat = it; s.save() }
        OptionRow("Date", listOf("Monday, 21 December", "Mon, 21 Dec", "21 Dec", "21/12/2026"), s.dateStyle) { s.dateStyle = it; s.save() }
        OptionRow("Align", listOf("Left", "Centre", "Right"), s.clockAlign) { s.clockAlign = it; s.save() }
        OptionRow("Colour", listOf("White", "Soft blue", "Mint", "Rose", "Gold", "Theme accent"), s.clockColor) { s.clockColor = it; s.save() }
        Text(
          "Arrange pinned apps",
          color = TextPrimary,
          fontSize = 14.sp,
          modifier =
            Modifier
              .padding(top = 12.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(DarkSurfaceElevated)
              .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
              .clickable { arrangingPinned = true }
              .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        OptionRow("Search bar", listOf("Always shown", "Hidden until you pull down"), if (s.searchHidden) 1 else 0) { s.searchHidden = it == 1; s.save() }
        if (s.searchHidden) {
          Text(
            "Pull down on the home screen to bring the search bar in. A pull from the very top edge still opens notifications.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp),
          )
        }
        OptionRow("Haptics (vibration feedback)", listOf("Off", "Light", "Strong"), s.hapticLevel) {
          s.hapticLevel = it
          s.save()
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }

        OptionRow("Clock and :: button", listOf("Movable", "Fixed"), if (s.locked) 1 else 0) { s.locked = it == 1; s.save() }
        Button(
          onClick = onArrange,
          enabled = !s.locked,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
          modifier = Modifier.padding(top = 10.dp),
        ) { Text(if (s.locked) "Set to Movable to arrange" else "Arrange: drag the clock and ::") }

        Text("Tap :: on the home screen to open it full size.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
          Button(
            onClick = onPickPhoto,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
          ) { Text(if (s.photo != null) "Change photo" else "Choose photo") }
          if (s.photo != null) {
            TileButton(
              onClick = { s.removePhoto() },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SubtleOutline),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
            ) { Text("Remove") }
          }
        }

        }
        if (page == 2) {
        Text(
          "Pick a shape, then tap two boxes to swap which screen sits where. You swipe between neighbouring boxes, in any direction.",
          color = TextSecondary,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          com.example.ui.LayoutCells.forEachIndexed { i, cells ->
            val on = s.layoutPreset == i
            val rows = cells.maxOf { it.first } + 1
            val cols = cells.maxOf { it.second } + 1
            Column(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (on) ThemeAccent.copy(alpha = 0.25f) else DarkSurfaceElevated)
                  .border(1.dp, if (on) ThemeAccent else SubtleOutline, RoundedCornerShape(10.dp))
                  .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    s.layoutPreset = i
                    s.save()
                  }
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(30.dp), ) {
                for (r in 0 until rows) {
                  Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (c in 0 until cols) {
                      val used = cells.any { it.first == r && it.second == c }
                      Box(Modifier.size(width = 10.dp, height = 6.dp).clip(RoundedCornerShape(2.dp)).background(if (!used) Color.Transparent else if (on) ThemeAccent else TextSecondary))
                    }
                  }
                }
              }
              Text(com.example.ui.LayoutNames[i], color = if (on) ThemeAccent else TextSecondary, fontSize = 10.sp)
            }
          }
        }
        var picked by remember { mutableStateOf(-1) }
        val names = listOf("PC list", "PC", "Home", "Apps")
        val cells = com.example.ui.LayoutCells[s.layoutPreset.coerceIn(0, 9)]
        val rows = cells.maxOf { it.first } + 1
        val cols = cells.maxOf { it.second } + 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
          for (r in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              for (c in 0 until cols) {
                val slot = cells.indexOfFirst { it.first == r && it.second == c }
                if (slot < 0) {
                  Spacer(Modifier.weight(1f).height(54.dp))
                } else {
                  val id = s.pageOrder[slot]
                  val on = picked == slot
                  Column(
                    modifier =
                      Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) ThemeAccent else DarkSurfaceElevated)
                        .border(1.dp, if (on) ThemeAccent else SubtleOutline, RoundedCornerShape(12.dp))
                        .clickable {
                          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                          if (picked < 0) picked = slot
                          else {
                            if (picked != slot) {
                              val list = s.pageOrder.toMutableList()
                              java.util.Collections.swap(list, picked, slot)
                              s.pageOrder = list
                              s.save()
                            }
                            picked = -1
                          }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                  ) {
                    Text(names[id], color = if (on) PureBlack else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                  }
                }
              }
            }
          }
        }

        }
        if (page == 3) {
        OptionRow("Round search button", listOf("Google (magnifier)", "AI (|||)"), if (s.buttonAsAi) 1 else 0) { s.buttonAsAi = it == 1; s.save() }
        Text(
          "The keyboard's search key does the other one. Long-press the round button to flip them.",
          color = TextSecondary,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 6.dp),
        )
        OutlinedTextField(
          value = s.geminiKey,
          onValueChange = { s.geminiKey = it },
          label = { Text("Gemini API key") },
          supportingText = { Text("${s.geminiKey.filter { it.code in 33..126 }.length} characters") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
          modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var testResult by remember { mutableStateOf("") }
        var testing by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
          TileButton(
            onClick = {
              s.geminiKey = clipboard.getText()?.text.orEmpty().trim()
              s.save()
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SubtleOutline),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
          ) { Text("Paste (replace)") }
          Button(
            onClick = {
              s.save()
              testing = true
              testResult = "Testing…"
              scope.launch {
                val r = GeminiClient.ask(s.geminiKey, s.geminiModel, listOf(GeminiClient.Turn(true, "Reply with the single word OK.")))
                testResult = r
                testing = false
              }
            },
            enabled = !testing,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
          ) { Text("Test key") }
        }
        if (testResult.isNotEmpty()) Text(testResult, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(
          value = s.geminiModel,
          onValueChange = { s.geminiModel = it },
          label = { Text("Model") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Text("Paste (replace) clears the old text first, so a key pasted twice cannot end up joined. The key stays on this phone only.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (page == 4) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        OptionRow("Silence the phone during classes", listOf("Off", "Alarms only", "Priority only"), s.silenceMode) {
          s.silenceMode = it
          s.save()
          com.example.ReminderScheduler.schedule(ctx, com.example.data.TimetableRepository(ctx).timetableByDay.value)
        }
        Text(
          if (com.example.ClassSilence.hasAccess(ctx)) "Do Not Disturb access is allowed. The phone goes back to how it was when the class ends."
          else "Needs Do Not Disturb access, allowed once in system settings.",
          color = TextSecondary,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 6.dp),
        )
        if (!com.example.ClassSilence.hasAccess(ctx)) {
          Text(
            "Allow access",
            color = PureBlack,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier =
              Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ThemeAccent)
                .clickable { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .padding(horizontal = 14.dp, vertical = 9.dp),
          )
        }

        }
        if (page == 6) {
          WallpaperPage()
        }
        if (page == 5) {
        BackupSection()

        }
      }
      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}


/** Save and restore the launcher's settings to a file, or to the PC. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupSection() {
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  var note by remember { mutableStateOf("") }

  fun restart() {
    note = "Restored. Restarting…"
    scope.launch {
      kotlinx.coroutines.delay(600)
      val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
      intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
      if (intent != null) context.startActivity(intent)
      Runtime.getRuntime().exit(0)
    }
  }

  val save =
    androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        note =
          try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(Backup.export(context).toByteArray()) }
            "Saved to the file you chose"
          } catch (_: Exception) {
            "Could not save the file"
          }
      }
    }
  val load =
    androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val text = try { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } catch (_: Exception) { null }
        val problem = if (text == null) "Could not read the file" else Backup.import(context, text)
        if (problem == null) restart() else note = problem
      }
    }

  Text("Theme, layout, wallpaper, tasks, timetable and pins. The Gemini key stays on this phone only.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
    listOf(
      "Save to file" to { save.launch("home-backup.json") },
      "Restore from file" to { load.launch(arrayOf("*/*")) },
      "Save to PC" to {
        scope.launch {
          note = "Saving to the PC…"
          note = if (PcClient.saveBackup(Backup.export(context))) "Saved on the PC" else "Could not reach the PC. Is Tailscale on?"
        }
        Unit
      },
      "Restore from PC" to {
        scope.launch {
          note = "Fetching from the PC…"
          val text = PcClient.loadBackup()
          if (text == null) note = "No backup on the PC, or it could not be reached"
          else {
            val problem = Backup.import(context, text)
            if (problem == null) restart() else note = problem
          }
        }
        Unit
      },
    ).forEach { (label, action) ->
      Text(
        label,
        color = TextPrimary,
        fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(DarkSurfaceElevated).border(1.dp, SubtleOutline, RoundedCornerShape(10.dp)).clickable { action() }.padding(horizontal = 12.dp, vertical = 9.dp),
      )
    }
  }
  if (note.isNotEmpty()) Text(note, color = ThemeAccent, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}


/** One line of the settings menu: a title, a short summary and an arrow. */
@Composable
private fun SettingsRow(title: String, summary: String, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(DarkSurfaceElevated)
        .border(1.dp, SubtleOutline, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
      Text(summary, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
    Text("›", color = ThemeAccent, fontSize = 22.sp)
  }
}


/** The phone's haptics, scaled by the Haptics setting: off, light (as is) or strong. */
@Composable
fun rememberHaptic(): androidx.compose.ui.hapticfeedback.HapticFeedback {
  val base = LocalHapticFeedback.current
  return remember(base) {
    object : androidx.compose.ui.hapticfeedback.HapticFeedback {
      override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        when (HomeSettings.hapticLevel) {
          0 -> {}
          2 -> base.performHapticFeedback(HapticFeedbackType.LongPress)
          else -> base.performHapticFeedback(hapticFeedbackType)
        }
      }
    }
  }
}


/** Move pinned apps up or down, or unpin them. */
@Composable
private fun ArrangePinnedDialog(
  apps: List<com.example.data.AppInfo>,
  onMove: (String, Int) -> Unit,
  onUnpin: (com.example.data.AppInfo) -> Unit,
  onClose: () -> Unit,
) {
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onClose,
    containerColor = DarkCard.solid(),
    title = { Text("Pinned apps", color = TextPrimary) },
    text = {
      if (apps.isEmpty()) Text("Nothing is pinned yet. Long-press an app in the Apps list to pin it.", color = TextSecondary)
      else
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
          Text("Two apps sit on each line, in this order.", color = TextSecondary, fontSize = 12.sp)
          apps.forEachIndexed { i, app ->
            Row(
              modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DarkKey.solid()).padding(start = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("${i + 1}", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(end = 10.dp))
              Text(app.label, color = TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
              Text("▲", color = if (i > 0) ThemeAccent else TextSecondary.copy(alpha = 0.3f), fontSize = 16.sp, modifier = Modifier.clickable(enabled = i > 0) { onMove(app.packageName, -1) }.padding(10.dp))
              Text("▼", color = if (i < apps.lastIndex) ThemeAccent else TextSecondary.copy(alpha = 0.3f), fontSize = 16.sp, modifier = Modifier.clickable(enabled = i < apps.lastIndex) { onMove(app.packageName, 1) }.padding(10.dp))
              Text("✕", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.clickable { onUnpin(app) }.padding(10.dp))
            }
          }
        }
    },
    confirmButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("Done", color = ThemeAccent, fontWeight = FontWeight.SemiBold) } },
  )
}

private val COLOUR_PRESETS = listOf(0, 12, 13, 14, 15, 16, 17, 1, 6, 7)
private val PATTERN_PRESETS = listOf(2, 3, 4, 5, 8, 9, 10, 11)

/** Presets with previews, your own picture, and a web search for pictures. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WallpaperPage() {
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val store = com.example.data.WallpaperStore
  var note by remember { mutableStateOf("") }
  val pick =
    androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) note = if (store.setFromUri(context, uri)) "Wallpaper set" else "Could not use that picture"
    }

  @Composable
  fun Preset(style: Int) {
    val on = !store.useImage && ThemeState.wallpaper == style
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(88.dp).clickable {
      ThemeState.wallpaper = style
      store.useImage = false
      store.saveFlags(context)
      HomeSettings.save()
    }) {
      Box(
        Modifier
          .size(width = 88.dp, height = 132.dp)
          .clip(RoundedCornerShape(14.dp))
          .wallpaperSample(style)
          .border(if (on) 2.dp else 1.dp, if (on) ThemeAccent else SubtleOutline, RoundedCornerShape(14.dp)),
      )
      Text(com.example.ui.theme.WallpaperNames[style], color = if (on) ThemeAccent else TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
  }

  Text("Colour washes", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
  FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { COLOUR_PRESETS.forEach { Preset(it) } }
  Text("Patterns", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
  FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PATTERN_PRESETS.forEach { Preset(it) } }

  Text("Your own picture", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 22.dp))
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
    Button(onClick = { pick.launch("image/*") }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack)) {
      Text(if (store.image != null) "Change from gallery" else "Choose from gallery")
    }
    if (store.image != null) {
      TileButton(
        onClick = { store.useImage = !store.useImage; store.saveFlags(context) },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SubtleOutline),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
      ) { Text(if (store.useImage) "Use a preset" else "Use my picture") }
    }
  }
  if (store.image != null) {
    Text("Dim the picture: ${store.dim}%", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    androidx.compose.material3.Slider(
      value = store.dim.toFloat(),
      onValueChange = { store.dim = it.toInt() },
      onValueChangeFinished = { store.saveFlags(context) },
      valueRange = 0f..85f,
      colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = ThemeAccent, activeTrackColor = ThemeAccent, inactiveTrackColor = SubtleOutline),
    )
    Text("Remove my picture", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.clickable { store.clear(context) }.padding(vertical = 6.dp))
  }

  Text("Search the web", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 22.dp))
  var query by remember { mutableStateOf("") }
  var results by remember { mutableStateOf<List<com.example.data.WallpaperStore.Hit>>(emptyList()) }
  var searching by remember { mutableStateOf(false) }
  fun doSearch() {
    if (query.isBlank()) return
    searching = true
    note = ""
    scope.launch {
      val q = query.trim()
      var found = withContext(kotlinx.coroutines.Dispatchers.IO) { store.search(q) }
      if (found.isEmpty()) found = com.example.data.PcClient.wallSearch(q)
      results = found
      if (found.firstOrNull()?.thumb?.contains("loremflickr") == true) note = "Main picture sites did not answer (${store.lastError.ifEmpty { "no answer" }}), showing keyword photos instead. A VPN can cause this."
      searching = false
      if (results.isEmpty()) note = "No pictures found (${store.lastError.ifEmpty { "no answer" }}). Try a different word, or turn off the VPN."
    }
  }
  OutlinedTextField(
    value = query,
    onValueChange = { query = it },
    label = { Text("For example: mountains, galaxy, forest") },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { doSearch() }),
    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
  )
  Button(
    onClick = { doSearch() },
    enabled = !searching,
    shape = RoundedCornerShape(10.dp),
    colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
    modifier = Modifier.padding(top = 8.dp),
  ) { Text(if (searching) "Searching…" else "Search") }
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
    results.forEach { hit ->
      val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, hit.thumb) {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) { store.thumbnail(hit.thumb) }
      }
      Box(
        Modifier
          .size(width = 100.dp, height = 140.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(DarkKey.solid())
          .clickable {
            note = "Setting the wallpaper…"
            scope.launch {
              val ok = withContext(kotlinx.coroutines.Dispatchers.IO) { store.setFromWeb(context, hit) }
              note = if (ok) "Wallpaper set" else "Could not download that picture"
            }
          },
      ) {
        bmp?.let { androidx.compose.foundation.Image(it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
      }
    }
  }
  if (results.isNotEmpty()) Text("Pictures from Openverse and Wikimedia Commons, all freely licensed.", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
  if (note.isNotEmpty()) Text(note, color = ThemeAccent, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}
