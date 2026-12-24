package com.example.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The ten shapes the four screens can be laid out in. Each entry gives (row, column) for slots 1 to 4. */
val LayoutNames = listOf("Row", "Column", "2 x 2", "T up", "T down", "L", "L flipped", "Stairs", "Spine left", "Spine right")
val LayoutCells: List<List<Pair<Int, Int>>> =
  listOf(
    listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
    listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
    listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
    listOf(1 to 0, 1 to 1, 1 to 2, 0 to 1),
    listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1),
    listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
    listOf(0 to 1, 1 to 1, 2 to 1, 2 to 0),
    listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2),
    listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1),
    listOf(0 to 1, 1 to 1, 2 to 1, 1 to 0),
  )

/** Where the screens sit and which one is showing: moves in any direction that has a neighbour. */
class GridNavState(initialSlot: Int, cells: List<Pair<Int, Int>>) {
  var cells by mutableStateOf(cells)
  var w = 1f
  var h = 1f
  var posR by mutableFloatStateOf(cells[initialSlot].first.toFloat())
  var posC by mutableFloatStateOf(cells[initialSlot].second.toFloat())
  var settledPage by mutableIntStateOf(initialSlot)
  var axis = -1
  var touching = false
  var scope: CoroutineScope? = null
  private var fromR = 0
  private var fromC = 0
  private var job: Job? = null

  val currentPage: Int
    get() {
      var best = 0
      var bestD = Float.MAX_VALUE
      cells.forEachIndexed { i, (r, c) ->
        val d = (r - posR) * (r - posR) + (c - posC) * (c - posC)
        if (d < bestD) { bestD = d; best = i }
      }
      return best
    }

  private fun slotAt(r: Int, c: Int): Int? = cells.indexOfFirst { it.first == r && it.second == c }.takeIf { it >= 0 }

  fun canMove(axis: Int, dir: Int): Boolean {
    val (r, c) = cells[currentPage]
    return if (axis == 0) slotAt(r, c + dir) != null else slotAt(r + dir, c) != null
  }

  fun beginDrag(a: Int) {
    job?.cancel()
    axis = a
    val (r, c) = cells[currentPage]
    fromR = r
    fromC = c
  }

  fun dragBy(px: Float) {
    if (axis == 0) {
      val lo = if (slotAt(fromR, fromC - 1) != null) fromC - 1 else fromC
      val hi = if (slotAt(fromR, fromC + 1) != null) fromC + 1 else fromC
      posC = (posC - px / w).coerceIn(lo.toFloat(), hi.toFloat())
      posR = fromR.toFloat()
    } else if (axis == 1) {
      val lo = if (slotAt(fromR - 1, fromC) != null) fromR - 1 else fromR
      val hi = if (slotAt(fromR + 1, fromC) != null) fromR + 1 else fromR
      posR = (posR - px / h).coerceIn(lo.toFloat(), hi.toFloat())
      posC = fromC.toFloat()
    }
  }

  fun endDrag(vx: Float, vy: Float) {
    if (axis == -1) return
    val a = axis
    axis = -1
    val from = slotAt(fromR, fromC) ?: currentPage
    val frac = if (a == 0) posC - fromC else posR - fromR
    val vel = if (a == 0) vx else vy
    var dir = 0
    if (abs(frac) > 0.2f) dir = if (frac > 0) 1 else -1
    else if (abs(vel) > 700f) dir = if (vel < 0) 1 else -1
    val target = (if (a == 0) slotAt(fromR, fromC + dir) else slotAt(fromR + dir, fromC)) ?: from
    job?.cancel()
    job = scope?.launch { glideTo(target) }
  }

  private suspend fun glideTo(slot: Int) {
    val (r, c) = cells[slot]
    coroutineScope {
      launch { animate(posC, c.toFloat(), animationSpec = spring(stiffness = 420f, dampingRatio = 0.85f)) { v, _ -> posC = v } }
      launch { animate(posR, r.toFloat(), animationSpec = spring(stiffness = 420f, dampingRatio = 0.85f)) { v, _ -> posR = v } }
    }
    settledPage = slot
  }

  suspend fun animateScrollToPage(slot: Int) {
    job?.cancel()
    glideTo(slot)
  }

  fun scrollToPage(slot: Int) {
    job?.cancel()
    axis = -1
    val (r, c) = cells[slot]
    posR = r.toFloat()
    posC = c.toFloat()
    settledPage = slot
  }
}

/** Like a pager, but the screens can sit in a grid and be swiped to in two directions. */
@Composable
fun GridPager(state: GridNavState, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
  val scope = rememberCoroutineScope()
  state.scope = scope
  val connection =
    remember(state) {
      object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
          if (state.axis == -1) return Offset.Zero
          return if (state.axis == 0) {
            state.dragBy(available.x)
            Offset(available.x, 0f)
          } else {
            state.dragBy(available.y)
            Offset(0f, available.y)
          }
        }

        // What a list could not scroll any more (it is at its end) moves the grid instead.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
          if (!state.touching) return Offset.Zero
          if (state.axis == -1) {
            val a = if (abs(available.x) > abs(available.y)) 0 else 1
            val d = if (a == 0) available.x else available.y
            if (d == 0f || !state.canMove(a, -d.sign.toInt())) return Offset.Zero
            state.beginDrag(a)
          }
          return if (state.axis == 0) {
            state.dragBy(available.x)
            Offset(available.x, 0f)
          } else {
            state.dragBy(available.y)
            Offset(0f, available.y)
          }
        }
      }
    }
  Box(
    modifier
      .clipToBounds()
      .onSizeChanged {
        state.w = it.width.toFloat().coerceAtLeast(1f)
        state.h = it.height.toFloat().coerceAtLeast(1f)
      }
      .nestedScroll(connection)
      // Watches every touch without taking it, to know the finger's speed when it lifts.
      .pointerInput(state) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          state.touching = true
          val tracker = VelocityTracker()
          tracker.addPosition(down.uptimeMillis, down.position)
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            if (!change.pressed) break
          }
          state.touching = false
          val v = tracker.calculateVelocity()
          state.endDrag(v.x, v.y)
        }
      }
      // Drags that nothing inside took: swipe between screens.
      .pointerInput(state) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          var total = Offset.Zero
          var locked = false
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
            if (change.isConsumed) {
              if (!locked) break
              continue
            }
            val d = change.positionChange()
            if (!locked) {
              total += d
              if (total.getDistance() > viewConfiguration.touchSlop) {
                val a = if (abs(total.x) > abs(total.y)) 0 else 1
                val along = if (a == 0) total.x else total.y
                if (!state.canMove(a, -along.sign.toInt())) break
                state.beginDrag(a)
                locked = true
                change.consume()
                state.dragBy(along)
              }
            } else {
              change.consume()
              state.dragBy(if (state.axis == 0) d.x else d.y)
            }
          }
        }
      },
  ) {
    state.cells.forEachIndexed { slot, (r, c) ->
      Box(
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            translationX = (c - state.posC) * state.w
            translationY = (r - state.posR) * state.h
          },
      ) {
        content(slot)
      }
    }
  }
}
