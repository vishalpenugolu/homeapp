package com.example.ui

import androidx.compose.foundation.layout.ime
import com.example.ui.theme.ThemeComplement
import androidx.compose.ui.focus.focusRequester
import com.example.ui.theme.solid
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import com.example.ui.theme.GlassElevated
import com.example.ui.theme.GlassCard
import com.example.ui.theme.ThemeAccent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import com.example.data.HomeSettings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import com.example.ui.theme.themedBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppInfo
import com.example.data.EntryStatus
import com.example.data.TimetableEntryUi
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkKey
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
  currentDateTime: LocalDateTime,
  todayEntries: List<TimetableEntryUi>,
  searchQuery: String,
  suggestions: List<AppInfo>,
  pinnedApps: List<AppInfo>,
  onEditTimetable: () -> Unit = {},
  onOpenTimetable: () -> Unit = onEditTimetable,
  todayNotes: List<String> = emptyList(),
  tomorrowFirst: String? = null,
  onOpenAllApps: () -> Unit,
  onOpenQrScanner: () -> Unit,
  onLaunchApp: (AppInfo) -> Unit,
  onUnpinApp: (AppInfo) -> Unit,
  onMovePinned: (String, Int) -> Unit = { _, _ -> },
  onSearchQueryChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  backEnabled: Boolean = true,
) {
  val focusManager = LocalFocusManager.current

  // Back never leaves the home screen. If the keyboard is open it only closes the keyboard.
  BackHandler(enabled = backEnabled) { focusManager.clearFocus() }

  // Close the keyboard when another page is swiped in.
  LaunchedEffect(backEnabled) { if (!backEnabled) focusManager.clearFocus() }

  // The text lives here so typing never waits for the view model. The view model copy is only
  // used for app suggestions, and clears this one after an app or the browser has been opened.
  var typed by remember { mutableStateOf(searchQuery) }
  LaunchedEffect(searchQuery) { if (searchQuery.isEmpty() && typed.isNotEmpty()) typed = "" }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var arranging by remember { mutableStateOf(false) }
  var searchFocused by remember { mutableStateOf(false) }
  // With the search bar hidden, a pull down brings it in; it leaves again once it has been used.
  var searchShown by remember { mutableStateOf(false) }
  var hadFocus by remember { mutableStateOf(false) }
  val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
  // Closing the keyboard (back gesture or button) leaves the field focused, so let go of the focus
  // too: the tiles then come back instead of staying hidden.
  val imeOpen = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
  var imeSeen by remember { mutableStateOf(false) }
  LaunchedEffect(imeOpen) {
    if (imeOpen) imeSeen = true
    else if (imeSeen) {
      imeSeen = false
      focusManager.clearFocus()
    }
  }

  // People from the phone's contacts. Asked for permission once, the first time a name is typed.
  var contactHits by remember { mutableStateOf<List<com.example.data.ContactsSearch.Hit>>(emptyList()) }
  var contactCard by remember { mutableStateOf<com.example.data.ContactsSearch.Hit?>(null) }
  // People only show up after typing "call", for example "call ravi" or "call 98765 43210".
  val callQuery = typed.trim().let { if (it.startsWith("call ", ignoreCase = true)) it.substring(5).trim() else null }
  val typedNumber = callQuery?.takeIf { Regex("""^\+?[0-9 ()-]{6,15}$""").matches(it) }
  val contactsGranted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED
  var granted by remember { mutableStateOf(contactsGranted) }
  val askContacts =
    androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(callQuery, granted) {
    if (callQuery == null || callQuery.length < 2 || typedNumber != null) {
      contactHits = emptyList()
    } else if (!granted) {
      val prefs = context.getSharedPreferences("home_look", android.content.Context.MODE_PRIVATE)
      if (!prefs.getBoolean("contactsAsked", false)) {
        prefs.edit().putBoolean("contactsAsked", true).apply()
        askContacts.launch(android.Manifest.permission.READ_CONTACTS)
      }
    } else {
      kotlinx.coroutines.delay(150)
      contactHits = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.data.ContactsSearch.search(context, callQuery) }
    }
  }
  val searchVisible = !HomeSettings.searchHidden || searchShown || typed.isNotEmpty() || AiChat.turns.isNotEmpty()
  LaunchedEffect(searchShown) {
    if (searchShown) {
      kotlinx.coroutines.delay(120)
      try { searchFocus.requestFocus() } catch (_: Exception) {}
    }
  }
  LaunchedEffect(searchFocused) {
    if (searchFocused) hadFocus = true
    else if (hadFocus) {
      hadFocus = false
      if (typed.isEmpty() && AiChat.turns.isEmpty()) searchShown = false
    }
  }
  val haptic = rememberHaptic()
  var showSettings by remember { mutableStateOf(false) }
  var showPhoto by remember { mutableStateOf(false) }
  // The Home button closes whatever is open on this screen.
  LaunchedEffect(com.example.data.HomeEvents.homeTick) {
    if (com.example.data.HomeEvents.homeTick > 0) {
      showSettings = false
      showPhoto = false
      arranging = false
    }
  }
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) {
        val ok = HomeSettings.setPhoto(context, uri)
        Toast.makeText(context, if (ok) "Photo saved. Tap :: to open it." else "Could not use that picture.", Toast.LENGTH_SHORT).show()
      }
    }

  // The answer goes away by itself once there was time to read it: longer answers stay longer. It
  // stays while the search bar is in use or the card is being touched.
  LaunchedEffect(AiChat.turns.size, AiChat.loading, searchFocused, AiChat.touches) {
    if (AiChat.turns.isNotEmpty() && !AiChat.loading && !searchFocused) {
      val length = AiChat.turns.last().text.length
      delay((11000L + length * 60L).coerceIn(16000L, 80000L))
      AiChat.clear()
    }
  }

  fun askGoogle() {
    if (typed.isNotBlank()) {
      focusManager.clearFocus()
      onSearchSubmit()
    }
  }

  fun askAi() {
    val q = typed.trim()
    if (q.isNotEmpty()) {
      focusManager.clearFocus()
      AiChat.send(scope, q)
      typed = ""
      onSearchQueryChange("")
    }
  }

  val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
  val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }

  val timeText = currentDateTime.format(timeFormatter)
  val dateText = currentDateTime.format(dateFormatter)

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .onSwipeDown(
          enabled = !arranging && !searchFocused,
          topLimit = if (HomeSettings.searchHidden && !searchShown) 0.18f else 0.55f,
          onBelow = if (HomeSettings.searchHidden && !searchShown) ({ searchShown = true }) else null,
        ) { expandNotifications(context) }
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    // Only sizes change with the height. The layout itself never changes, so the keyboard
    // opening cannot rebuild the search field and close itself.
    val isCompact = maxHeight < 520.dp
    val clockFontSize = if (isCompact) 42.sp else 56.sp
    val clockLineHeight = if (isCompact) 46.sp else 60.sp
    val sectionGap = if (isCompact) 8.dp else 10.dp

    Column(
      modifier =
        Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      // Top area: clock, date and the timetable. It takes the space left over and scrolls only
      // if it does not fit, so the buttons and the search bar below always stay on screen.
      Column(
        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
      ) {
        // The clock is placed on its own layer so it can be moved. Keep room for it at the top.
        if (HomeSettings.clockY < 0.12f) {
          Spacer(
            modifier =
              Modifier.height(
                when (HomeSettings.clockSize) { 0 -> 62.dp; 1 -> 86.dp; 2 -> 108.dp; else -> 136.dp } +
                  (if (HomeSettings.clockFormat == 2) (-22).dp else 0.dp) + sectionGap,
              ),
          )
        }

        AnimatedVisibility(
          visible = !(AiChat.turns.isNotEmpty() || AiChat.loading),
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically(),
        ) {
          TimetableCard(
            entries = todayEntries,
            now = currentDateTime.toLocalTime(),
            notes = todayNotes,
            tomorrowFirst = tomorrowFirst,
            compactOnly = searchFocused,
            date = currentDateTime.toLocalDate(),
            onOpen = onOpenTimetable,
          )
        }
      }

      Spacer(modifier = Modifier.height(sectionGap))

      AnimatedVisibility(
        visible = AiChat.turns.isNotEmpty() || AiChat.loading,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        Column {
          AiCard()
          Spacer(modifier = Modifier.height(sectionGap))
        }
      }

      // While the search bar is being used (keyboard open) the tiles fade away to make room.
      androidx.compose.animation.AnimatedVisibility(
        visible = !searchFocused,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260, delayMillis = 60)) +
          androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(320)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
          androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(240)),
      ) {
      Column {
      // Pinned apps. Nothing is drawn when no app is pinned.
      if (pinnedApps.isNotEmpty()) {
        PinnedRow(
          apps = pinnedApps,
          onLaunch = { app ->
            focusManager.clearFocus()
            onLaunchApp(app)
          },
          onUnpin = onUnpinApp,
        )
        Spacer(modifier = Modifier.height(sectionGap))
      }

      // "Apps" and "QR Scan"
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = onOpenAllApps,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, SubtleOutline),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = GlassCard, contentColor = TextPrimary),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("apps_button"),
        ) {
          Text(
            text = stringResource(R.string.apps),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
          )
        }

        PayButton(modifier = Modifier.weight(1f))
      }

      Spacer(modifier = Modifier.height(sectionGap))
      }
      }

      // Matching apps and people appear here only while something is typed.
      if (suggestions.isNotEmpty() || contactHits.isNotEmpty() || typedNumber != null) {
        LazyRow(
          modifier = Modifier.fillMaxWidth().height(44.dp).testTag("suggestion_strip"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          items(items = suggestions, key = { "app_" + it.packageName }) { app ->
            val tint = ThemeAccent
            Box(
              modifier =
                Modifier
                  .height(38.dp)
                  .clip(RoundedCornerShape(19.dp))
                  .background(tint.copy(alpha = 0.16f))
                  .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(19.dp))
                  .clickable {
                    focusManager.clearFocus()
                    onLaunchApp(app)
                  }
                  .padding(horizontal = 16.dp)
                  .testTag("suggestion_chip_${app.packageName}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(text = app.label, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          items(items = contactHits, key = { "contact_" + it.id }) { hit ->
            ContactChip(hit.name) { contactCard = hit }
          }
          if (typedNumber != null) {
            item(key = "typed_number") {
              ContactChip(typedNumber) {
                contactCard = com.example.data.ContactsSearch.Hit(-1, typedNumber, listOf(typedNumber), null, null, null)
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }

      // Search the web (or type an address). Apps that match are offered above.
      androidx.compose.animation.AnimatedVisibility(
        visible = searchVisible,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(),
      ) {
      SearchBar(
        focusRequester = searchFocus,
        text = typed,
        onTextChange = {
          typed = it
          onSearchQueryChange(it)
        },
        buttonAsAi = HomeSettings.buttonAsAi,
        onFocus = { searchFocused = it },
        hint = if (AiChat.turns.isNotEmpty()) "Ask a follow-up" else stringResource(R.string.search_hint),
        onButton = { if (HomeSettings.buttonAsAi) askAi() else askGoogle() },
        onKeyboard = { if (HomeSettings.buttonAsAi) askGoogle() else askAi() },
        onFlip = {
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          HomeSettings.buttonAsAi = !HomeSettings.buttonAsAi
          HomeSettings.save()
          Toast.makeText(
              context,
              if (HomeSettings.buttonAsAi) "Button: AI. Keyboard search key: Google" else "Button: Google. Keyboard search key: AI",
              Toast.LENGTH_SHORT,
            )
            .show()
        },
      )
      }
    }

    // The clock and the :: button sit on their own layer so they can be moved.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
      val areaW = constraints.maxWidth
      val areaH = constraints.maxHeight
      PlacedBlock(
        fx = HomeSettings.clockX,
        fy = HomeSettings.clockY,
        areaW = areaW,
        areaH = areaH,
        arranging = arranging,
        locked = HomeSettings.locked,
        onMove = { x, y ->
          HomeSettings.clockX = x
          HomeSettings.clockY = y
        },
        onMoveEnd = { HomeSettings.save() },
      ) {
        ClockBlock(now = currentDateTime, compact = isCompact)
      }
      PlacedBlock(
        fx = HomeSettings.buttonX,
        fy = HomeSettings.buttonY,
        areaW = areaW,
        areaH = areaH,
        arranging = arranging,
        locked = HomeSettings.locked,
        onMove = { x, y ->
          HomeSettings.buttonX = x
          HomeSettings.buttonY = y
        },
        onMoveEnd = { HomeSettings.save() },
      ) {
        ColonButton(
          arranging = arranging,
          onTap = {
            focusManager.clearFocus()
            if (HomeSettings.photo != null) showPhoto = true
            else {
              Toast.makeText(context, "Pick a photo to open from here", Toast.LENGTH_SHORT).show()
              photoPicker.launch("image/*")
            }
          },
          onLong = {
            focusManager.clearFocus()
            showSettings = true
          },
        )
      }
      if (arranging) {
        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
          Text("Drag the clock and ::", color = TextSecondary, fontSize = 13.sp)
          Spacer(modifier = Modifier.height(8.dp))
          Button(
            onClick = {
              arranging = false
              HomeSettings.save()
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ThemeAccent, contentColor = PureBlack),
          ) { Text("Done") }
        }
      }
    }

    contactCard?.let { hit -> ContactCard(hit) { contactCard = null } }

    if (showSettings) {
      HomeSettingsSheet(
        onDismiss = { showSettings = false },
        onArrange = {
          showSettings = false
          arranging = true
        },
        onPickPhoto = { photoPicker.launch("image/*") },
        pinned = pinnedApps,
        onMovePinned = onMovePinned,
        onUnpinApp = onUnpinApp,
      )
    }
    if (showPhoto) PhotoViewer(onClose = { showPhoto = false })
  }
}

@Composable
private fun TimetableCard(
  entries: List<TimetableEntryUi>,
  now: LocalTime,
  notes: List<String>,
  tomorrowFirst: String?,
  compactOnly: Boolean,
  date: java.time.LocalDate,
  onOpen: () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  var expanded by rememberSaveable { mutableStateOf(false) }
  val haptic = rememberHaptic()

  // A class without an end time counts as running for its first hour.
  fun endOf(entry: TimetableEntryUi): LocalTime? =
    entry.endTime ?: entry.startTime?.plusMinutes(60)

  val timed = entries.filter { it.startTime != null }
  val current =
    timed.firstOrNull { e ->
      val end = endOf(e)
      end != null && e.startTime != null && !now.isBefore(e.startTime) && now.isBefore(end) && end.isAfter(e.startTime)
    }
  val upcoming = timed.filter { it.startTime!!.isAfter(now) }
  val hero = current ?: upcoming.firstOrNull()
  val later = upcoming.filter { it !== hero } + entries.filter { it.startTime == null }
  val context = LocalContext.current
  val myTasks = HomeSettings.tasksFor(date)
  var adding by rememberSaveable { mutableStateOf(false) }
  val pendingTasks =
    notes.count { !HomeSettings.isTaskDone(HomeSettings.taskKey(date, it)) } + myTasks.count { !it.done }
  // Nothing left to show: shrink to one slim line.
  val slim = hero == null && pendingTasks == 0 && !expanded && !adding

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(GlassCard)
        .border(1.dp, SubtleOutline, shape)
        .clickable(onClick = onOpen)
        .animateContentSize()
        .padding(horizontal = 16.dp, vertical = if (slim) 9.dp else 13.dp)
        .testTag("todays_timetable_card"),
  ) {
    if (hero != null) {
      val isNow = hero === current
      val end = endOf(hero)
      Text(
        text = if (isNow) "NOW" else "NEXT",
        color = TextSecondary,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
      )
      Text(
        text = hero.subject,
        color = TextPrimary,
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 1.dp),
      )
      val range = if (hero.timeDisplay.isNotEmpty()) hero.timeDisplay else ""
      val status =
        if (isNow) {
          if (hero.endTime != null && end != null) "${durationText(Duration.between(now, end))} left" else "started"
        } else {
          "in ${durationText(Duration.between(now, hero.startTime!!))}"
        }
      Text(
        text =
          buildAnnotatedString {
            if (range.isNotEmpty()) append("$range · ")
            withStyle(SpanStyle(color = ThemeAccent, fontWeight = FontWeight.SemiBold)) { append(status) }
            if (hero.location.isNotEmpty()) append(" · ${hero.location}")
          },
        color = TextSecondary,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp),
      )
      if (isNow && hero.endTime != null && hero.startTime != null) {
        val total = Duration.between(hero.startTime, hero.endTime).seconds.coerceAtLeast(1).toFloat()
        val done = Duration.between(hero.startTime, now).seconds.toFloat()
        Box(modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(DarkKey)) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth((done / total).coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(ThemeAccent),
          )
        }
      }
    } else if (slim) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).testTag("empty_timetable_text")) {
          Text(
            text = if (entries.isEmpty()) "Nothing on today" else "All done for today",
            color = TextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
          )
          if (tomorrowFirst != null) {
            Text(
              text = "Tomorrow · $tomorrowFirst",
              color = TextPrimary,
              fontSize = 13.sp,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(top = 1.dp),
            )
          }
        }
        Text(
          "+",
          color = ThemeAccent,
          fontSize = 18.sp,
          modifier = Modifier.clip(CircleShape).clickable { expanded = true }.padding(horizontal = 10.dp),
        )
      }
    } else if (entries.isEmpty()) {
      Text(
        text = stringResource(R.string.empty_timetable_hint),
        color = TextSecondary,
        fontSize = 15.sp,
        modifier = Modifier.testTag("empty_timetable_text"),
      )
    } else {
      Text(text = "No more classes today", color = TextPrimary, fontSize = 18.sp)
      if (tomorrowFirst != null) {
        Text(text = "Tomorrow · $tomorrowFirst", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
      }
    }

    // With the keyboard open only the present card is shown.
    if (!compactOnly && !slim) {
      val pieces = mutableListOf<String>()
      if (later.isNotEmpty()) {
        var line = "Later: " + later.take(2).joinToString(" · ") { e -> (e.startTime?.format(clockFormat)?.plus(" ") ?: "") + e.subject }
        if (later.size > 2) line += " · +${later.size - 2}"
        pieces += line
      }
      if (notes.isNotEmpty() || myTasks.isNotEmpty()) pieces += if (pendingTasks > 0) "$pendingTasks task${if (pendingTasks == 1) "" else "s"}" else "tasks done"
      if (pieces.isEmpty()) pieces += "Add a task"
      val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = pieces.joinToString(" · ").ifEmpty { "Full day" },
          color = TextSecondary,
          fontSize = 12.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Text("▾", color = ThemeAccent, fontSize = 14.sp, modifier = Modifier.graphicsLayer { rotationZ = turn })
      }
      AnimatedVisibility(visible = expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column(modifier = Modifier.padding(top = 4.dp)) {
          entries.forEach { e ->
            key(e.id) {
              val end = endOf(e)
              val past = end != null && !now.isBefore(end)
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).alpha(if (past) 0.4f else 1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(9.dp)
                      .clip(CircleShape)
                      .background(if (e === current) ThemeAccent else if (e === hero) Color.Transparent else DarkKey)
                      .then(if (e === hero && e !== current) Modifier.border(2.dp, ThemeAccent, CircleShape) else Modifier),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                  text = e.startTime?.format(clockFormat) ?: "",
                  color = TextSecondary,
                  fontSize = 13.sp,
                  modifier = Modifier.width(46.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(e.subject, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  if (e.location.isNotEmpty()) Text(e.location, color = TextSecondary, fontSize = 12.sp)
                }
              }
            }
          }
          Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("TASKS", color = TextSecondary, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            Text(
              text = if (adding) "Close" else "+ Add",
              color = ThemeAccent,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { adding = !adding }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          if (adding) {
            TaskAdder(
              date = date,
              onAdd = { text, due, remindAt ->
                HomeSettings.addTask(context, text, due, remindAt)
                adding = false
              },
            )
          }
          myTasks.forEach { task ->
            key(task.id) {
              TaskRow(
                text = task.text,
                done = task.done,
                onToggle = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  HomeSettings.toggleTaskItem(context, task.id)
                },
                onDelete = { HomeSettings.deleteTask(context, task.id) },
                note = if (task.remindAt > 0 && !task.done) java.time.Instant.ofEpochMilli(task.remindAt).atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(clockFormat) else "",
              )
            }
          }
          notes.forEach { note ->
            val taskKey = HomeSettings.taskKey(date, note)
            TaskRow(
              text = note,
              done = HomeSettings.isTaskDone(taskKey),
              onToggle = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                HomeSettings.toggleTask(taskKey)
              },
              onDelete = null,
              note = "",
            )
          }
        }
      }
    }
  }
}

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

private fun durationText(duration: Duration): String {
  val minutes = duration.toMinutes().coerceAtLeast(0)
  return when {
    minutes >= 60 && minutes % 60 == 0L -> "${minutes / 60} h"
    minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
    else -> "$minutes min"
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedRow(
  apps: List<AppInfo>,
  onLaunch: (AppInfo) -> Unit,
  onUnpin: (AppInfo) -> Unit,
) {
  // Two tiles to a line, like the Apps and Pay buttons, so longer names have room.
  Column(
    modifier = Modifier.fillMaxWidth().testTag("pinned_row"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
   apps.chunked(2).forEach { pair ->
   Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
   ) {
    pair.forEach { app ->
      key(app.packageName) {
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
                  onClick = { onLaunch(app) },
                  onLongClick = { menuOpen = true },
                )
                .padding(horizontal = 6.dp)
                .testTag("pinned_${app.packageName}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = app.label,
              color = TextPrimary,
              fontSize = 14.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.unpin_from_home)) },
              onClick = {
                menuOpen = false
                onUnpin(app)
              },
            )
          }
        }
      }
    }
    if (pair.size == 1) Spacer(Modifier.weight(1f))
   }
   }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchBar(
  focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
  text: String,
  onTextChange: (String) -> Unit,
  buttonAsAi: Boolean,
  onFocus: (Boolean) -> Unit,
  hint: String,
  onButton: () -> Unit,
  onKeyboard: () -> Unit,
  onFlip: () -> Unit,
) {
  val shape = RoundedCornerShape(12.dp)
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(shape)
        .background(GlassCard)
        .border(1.dp, SubtleOutline, shape)
        .padding(start = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
      BasicTextField(
        value = text,
        onValueChange = onTextChange,
        singleLine = true,
        textStyle = TextStyle(color = TextPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(TextPrimary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onKeyboard() }),
        modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier).onFocusChanged { onFocus(it.isFocused) }.testTag("search_input"),
      )
      if (text.isEmpty()) {
        Text(
          text = hint,
          color = TextSecondary,
          fontSize = 16.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    // Tap does what the symbol shows. Hold to swap with the keyboard's search key.
    Box(
      modifier =
        Modifier
          .combinedClickable(onClick = onButton, onLongClick = onFlip)
          .padding(horizontal = 14.dp, vertical = 13.dp)
          .testTag("search_submit"),
      contentAlignment = Alignment.Center,
    ) {
      SearchGlyph(ai = buttonAsAi, color = if (text.isNotEmpty()) ThemeAccent else TextSecondary)
    }
  }
}

@Composable
private fun TimetableEntryRow(entry: TimetableEntryUi) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    verticalAlignment = Alignment.Top,
  ) {
    if (entry.timeDisplay.isNotEmpty()) {
      Text(
        text = entry.timeDisplay,
        color = TextSecondary,
        fontSize = 14.sp,
        maxLines = 1,
        modifier = Modifier.width(108.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = entry.subject,
      color = TextPrimary.copy(alpha = 0.86f),
      fontSize = 15.sp,
      modifier = Modifier.weight(1f),
    )
    if (entry.location.isNotEmpty()) {
      Text(text = entry.location, color = TextSecondary, fontSize = 13.sp, maxLines = 1)
    }
  }
}

@Composable
private fun TaskRow(text: String, done: Boolean, onToggle: () -> Unit, onDelete: (() -> Unit)?, note: String) {
  Row(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier
          .size(24.dp)
          .clip(RoundedCornerShape(7.dp))
          .background(if (done) ThemeAccent else Color.Transparent)
          .border(2.dp, ThemeAccent, RoundedCornerShape(7.dp)),
      contentAlignment = Alignment.Center,
    ) {
      if (done) Text("✓", color = PureBlack, fontSize = 15.sp, fontWeight = FontWeight.Black)
    }
    Spacer(Modifier.width(12.dp))
    Text(
      text = text,
      color = if (done) TextSecondary else TextPrimary,
      fontSize = 14.5.sp,
      textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
      modifier = Modifier.weight(1f),
    )
    if (note.isNotEmpty()) Text(note, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
    if (onDelete != null) {
      Text(
        "✕",
        color = TextDimmed,
        fontSize = 14.sp,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onDelete).padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }
  }
}

@Composable
private fun SmallChip(label: String, on: Boolean, onClick: () -> Unit) {
  Text(
    text = label,
    color = if (on) PureBlack else TextPrimary,
    fontSize = 12.5.sp,
    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
    modifier =
      Modifier
        .clip(RoundedCornerShape(9.dp))
        .background(if (on) ThemeAccent else GlassElevated)
        .clickable(onClick = onClick)
        .padding(horizontal = 11.dp, vertical = 6.dp),
  )
}

/** Type a task, pick the day, and optionally a time to be reminded. */
@Composable
private fun TaskAdder(date: java.time.LocalDate, onAdd: (String, String, Long) -> Unit) {
  val context = LocalContext.current
  var text by remember { mutableStateOf("") }
  var day by remember { mutableIntStateOf(0) } // 0 today, 1 tomorrow, 2 any day
  var remindLabel by remember { mutableStateOf("") }
  var remindTime by remember { mutableStateOf<java.time.LocalTime?>(null) }
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicTextField(
      value = text,
      onValueChange = { text = it },
      singleLine = true,
      textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
      cursorBrush = SolidColor(ThemeAccent),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(GlassElevated).padding(horizontal = 12.dp, vertical = 11.dp),
      decorationBox = { inner ->
        if (text.isEmpty()) Text("New task", color = TextSecondary, fontSize = 15.sp)
        inner()
      },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
      SmallChip("Today", day == 0) { day = 0 }
      SmallChip("Tomorrow", day == 1) { day = 1 }
      SmallChip("Any day", day == 2) { day = 2 }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      SmallChip(if (remindLabel.isEmpty()) "Remind me" else "Remind $remindLabel", remindLabel.isNotEmpty()) {
        val now = java.time.LocalTime.now()
        android.app.TimePickerDialog(
            context,
            { _, h, m ->
              remindTime = java.time.LocalTime.of(h, m)
              remindLabel = "%02d:%02d".format(h, m)
            },
            now.hour,
            now.minute,
            true,
          )
          .show()
      }
      if (remindLabel.isNotEmpty()) {
        Text("✕", color = TextDimmed, fontSize = 13.sp, modifier = Modifier.clickable { remindTime = null; remindLabel = "" }.padding(4.dp))
      }
      Spacer(Modifier.weight(1f))
      Text(
        "Add",
        color = PureBlack,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier =
          Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ThemeAccent)
            .clickable {
              val due = when (day) { 0 -> date.toString(); 1 -> date.plusDays(1).toString(); else -> "" }
              var remindAt = 0L
              remindTime?.let { t ->
                var dt = (if (day == 1) date.plusDays(1) else date).atTime(t)
                if (dt.isBefore(java.time.LocalDateTime.now())) dt = dt.plusDays(1)
                remindAt = dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
              }
              onAdd(text, due, remindAt)
            }
            .padding(horizontal = 18.dp, vertical = 8.dp),
      )
    }
  }
}


/** Opens the chosen payment app. Long-press to choose which app that is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PayButton(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val haptic = rememberHaptic()
  var choosing by remember { mutableStateOf(false) }
  val apps = remember(choosing) { if (choosing) paymentApps(context) else emptyList() }
  val shape = RoundedCornerShape(12.dp)

  fun open(pkg: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
    if (intent != null) context.startActivity(intent)
    else Toast.makeText(context, "That payment app is not installed any more. Long-press Pay to choose another.", Toast.LENGTH_LONG).show()
  }

  Box(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(shape)
        .background(GlassCard)
        .border(1.dp, SubtleOutline, shape)
        .combinedClickable(
          onClick = { if (HomeSettings.payApp.isEmpty()) choosing = true else open(HomeSettings.payApp) },
          onLongClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            choosing = true
          },
        )
        .testTag("pay_button"),
    contentAlignment = Alignment.Center,
  ) {
    Text("Pay", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
  }

  if (choosing) {
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { choosing = false },
      containerColor = DarkCard.solid(),
      title = { Text("Payment app", color = TextPrimary) },
      text = {
        if (apps.isEmpty()) {
          Text("No payment app was found on this phone.", color = TextSecondary)
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pay opens this app. Long-press Pay to change it.", color = TextSecondary, fontSize = 12.sp)
            apps.forEach { (label, pkg) ->
              val on = HomeSettings.payApp == pkg
              Text(
                if (on) "$label  ✓" else label,
                color = if (on) ThemeAccent else TextPrimary,
                fontSize = 16.sp,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      HomeSettings.payApp = pkg
                      HomeSettings.save()
                      choosing = false
                    }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
              )
            }
          }
        }
      },
      confirmButton = { androidx.compose.material3.TextButton(onClick = { choosing = false }) { Text("Close", color = ThemeAccent) } },
    )
  }
}

/** Installed apps that can take a UPI payment, as (name, package). */
private fun paymentApps(context: android.content.Context): List<Pair<String, String>> {
  val pm = context.packageManager
  val probe = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("upi://pay?pa=test@upi&pn=Test"))
  return pm.queryIntentActivities(probe, 0)
    .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
    .distinctBy { it.second }
    .sortedBy { it.first.lowercase() }
}


/** A person in the suggestion strip, in the same colour as apps. */
@Composable
private fun ContactChip(name: String, onClick: () -> Unit) {
  val tint = ThemeAccent
  Row(
    modifier =
      Modifier
        .height(38.dp)
        .clip(RoundedCornerShape(19.dp))
        .background(tint.copy(alpha = 0.16f))
        .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(19.dp))
        .clickable(onClick = onClick)
        .padding(start = 5.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
      Text(name.trim().firstOrNull()?.uppercase() ?: "#", color = PureBlack, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Text(name, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 160.dp))
  }
}

/** What to do with a person: normal call, WhatsApp call or video, message. */
@Composable
private fun ContactCard(hit: com.example.data.ContactsSearch.Hit, onClose: () -> Unit) {
  val context = LocalContext.current
  val tint = ThemeAccent

  fun launch(intent: android.content.Intent) {
    try {
      context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
      Toast.makeText(context, "That app could not be opened", Toast.LENGTH_SHORT).show()
    }
    onClose()
  }
  fun wa(a: com.example.data.ContactsSearch.WaAction) =
    launch(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(a.dataUri, a.mime).setPackage(a.pkg))

  @Composable
  fun Row2(label: String, hint: String = "", color: Color = tint, onClick: () -> Unit) {
    Row(
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.14f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(Modifier.size(10.dp).clip(CircleShape).background(color))
      Text(label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp).weight(1f))
      if (hint.isNotEmpty()) Text(hint, color = TextSecondary, fontSize = 12.sp)
    }
  }

  androidx.compose.material3.AlertDialog(
    onDismissRequest = onClose,
    containerColor = DarkCard.solid(),
    title = { Text(hit.name, color = TextPrimary, fontWeight = FontWeight.SemiBold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        hit.numbers.take(3).forEach { number ->
          Row2("Call", number) { launch(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(number)))) }
        }
        hit.waCall?.let { Row2("WhatsApp call", "voice", ThemeAccent) { wa(it) } }
        hit.waVideo?.let { Row2("WhatsApp video call", "", ThemeAccent) { wa(it) } }
        hit.waChat?.let { Row2("WhatsApp message", "", ThemeAccent) { wa(it) } }
        if (hit.waChat == null && hit.waCall == null && hit.numbers.isNotEmpty()) {
          val digits = hit.numbers.first().filter { it.isDigit() }
          val full = if (digits.length == 10) "91$digits" else digits
          Row2("Open WhatsApp chat", "", ThemeAccent) { launch(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/$full"))) }
        }
        if (hit.numbers.isNotEmpty()) {
          Row2("Text message", "SMS") { launch(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(hit.numbers.first())))) }
        }
      }
    },
    confirmButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("Close", color = ThemeAccent) } },
  )
}
