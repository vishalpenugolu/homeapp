package com.example

import androidx.compose.animation.togetherWith
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import com.example.ui.theme.themedBackground
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.AppInfo
import com.example.data.PinResult
import com.example.data.PinnedAppsRepository
import com.example.ui.AllAppsScreen
import com.example.ui.PC_FUNCTIONS
import com.example.ui.PcController
import com.example.ui.PcFunction
import com.example.ui.FolderSyncScreen
import com.example.ui.PcFunctionScreen
import com.example.ui.PcHomeScreen
import com.example.ui.PcListScreen
import com.example.ui.HomeScreen
import com.example.ui.QrScannerScreen
import com.example.ui.TimetableEditorScreen
import com.example.ui.TimetableWeekScreen
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SimpleLauncherTheme
import kotlinx.coroutines.delay
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

// Pages from left to right.
private const val PC_LIST_PAGE = 0
private const val PC_HOME_PAGE = 1
private const val HOME_PAGE = 2
private const val APPS_PAGE = 3
private const val PAGE_COUNT = 4

class MainActivity : ComponentActivity() {
  private val viewModel: LauncherViewModel by viewModels()
  private var homePresses by mutableIntStateOf(0)

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    // Some phones leave out the HOME category, so any "main" request counts as the Home button.
    if (intent.action == Intent.ACTION_MAIN) {
      currentFocus?.clearFocus()
      val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
      keyboard.hideSoftInputFromWindow(window.decorView.windowToken, 0)
      viewModel.navigateHome()
      homePresses++
      com.example.data.HomeEvents.homeTick++
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      // See-through bars, so the wallpaper runs under the clock and the buttons.
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )

    com.example.data.HomeSettings.init(this)
    askForNotifications()
    if (com.example.data.FolderSync.roots(this).isNotEmpty()) com.example.data.FolderSync.schedule(this)

    setContent {
      SimpleLauncherTheme {
        val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
        val currentDateTime by viewModel.currentDateTime.collectAsStateWithLifecycle()
        val todayEntries by viewModel.todayEntries.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
        val pinnedApps by viewModel.pinnedApps.collectAsStateWithLifecycle()
        val pinnedPackages = pinnedApps.map { it.packageName }.toSet()
        val allApps by viewModel.allApps.collectAsStateWithLifecycle()
        val selectedEditorDay by viewModel.selectedEditorDay.collectAsStateWithLifecycle()
        val timetableByDay by viewModel.timetableByDay.collectAsStateWithLifecycle()
        val todayNotes by viewModel.todayNotes.collectAsStateWithLifecycle()
        val tomorrowFirst by viewModel.tomorrowFirst.collectAsStateWithLifecycle()

        val onTogglePin: (AppInfo) -> Unit = { app ->
          val message =
            when (viewModel.togglePin(app)) {
              PinResult.Pinned -> R.string.pinned_toast
              PinResult.Unpinned -> R.string.unpinned_toast
              PinResult.Full -> R.string.pins_full
            }
          Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }

        // Kept here so the page and PC state survive other screens being opened.
        // Which screen sits in which swipe position can be changed in the home settings.
        val order = com.example.data.HomeSettings.pageOrder
        val pageOf: (Int) -> Int = { id -> order.indexOf(id).coerceAtLeast(0) }
        val preset = com.example.data.HomeSettings.layoutPreset
        val cells = com.example.ui.LayoutCells[preset.coerceIn(0, 9)]
        val pagerState = remember { com.example.ui.GridNavState(pageOf(HOME_PAGE), cells) }
        pagerState.cells = cells
        // The bars follow the light or dark look.
        val lightLook = com.example.ui.theme.ThemeState.isLight
        val phoneDark = androidx.compose.foundation.isSystemInDarkTheme()
        SideEffect { com.example.ui.theme.ThemeState.systemDark = phoneDark }
        LaunchedEffect(lightLook) {
          this@MainActivity.enableEdgeToEdge(
            statusBarStyle =
              if (lightLook) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle =
              if (lightLook) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT),
          )
        }
        // After a swap, Home may be in a new place: go to it.
        LaunchedEffect(order, preset) { pagerState.scrollToPage(pageOf(HOME_PAGE)) }
        val scope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current
        // A light tick each time a page settles.
        val haptic = com.example.ui.rememberHaptic()
        LaunchedEffect(pagerState) {
          snapshotFlow { pagerState.settledPage }.drop(1).collect {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
          }
        }
        val goHome: () -> Unit = { scope.launch { pagerState.animateScrollToPage(pageOf(HOME_PAGE)) } }
        val pc = remember { PcController(scope) }
        val pcPins = remember { PinnedAppsRepository(applicationContext, "pc_pins") }
        val pinnedFunctionIds by pcPins.pinned.collectAsStateWithLifecycle()
        var pcScreen by rememberSaveable { mutableStateOf<String?>(null) }
        // Home presses already dealt with.
        var handledPresses by remember { mutableIntStateOf(homePresses) }

        // The PC can ask for a screen, for example to show a file that was asked for by voice.
        LaunchedEffect(pc.openRequest) {
          pc.openRequest?.let {
            pcScreen = it
            pc.openRequest = null
          }
        }

        // The phone's Home button always returns to the main home screen.
        LaunchedEffect(homePresses) {
          if (homePresses != handledPresses) {
            handledPresses = homePresses
            pcScreen = null
            focusManager.clearFocus()
            pagerState.scrollToPage(pageOf(HOME_PAGE))
          }
        }

        androidx.compose.animation.AnimatedContent(
          targetState = currentScreen,
          transitionSpec = {
            val opening = targetState != LauncherScreen.Home
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240, delayMillis = 60)) +
              androidx.compose.animation.scaleIn(
                initialScale = if (opening) 0.95f else 1.04f,
                animationSpec = androidx.compose.animation.core.tween(280),
              ))
              .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)))
          },
          label = "screen",
        ) { screen ->
        when (screen) {
          LauncherScreen.Home -> {
            // Connect the terminal only after the PC pages have been opened once.
            var pcVisited by remember { mutableStateOf(false) }
            LaunchedEffect(pagerState.settledPage) {
              if (order[pagerState.settledPage] <= PC_HOME_PAGE) pcVisited = true
            }

            // Ask the PC what it is doing, only while a PC page is showing.
            val pcShowing = pcScreen != null || order[pagerState.currentPage] <= PC_HOME_PAGE
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(pcShowing, lifecycle) {
              if (pcShowing) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                  while (true) {
                    pc.refresh()
                    delay(3_000)
                  }
                }
              }
            }

            val openFunction: (PcFunction) -> Unit = { function ->
              if (function.id == "pcdrive") {
                openPcDrive()
              } else if (function.id == "score") {
                pc.send("cricket score")
                scope.launch { pagerState.animateScrollToPage(pageOf(PC_HOME_PAGE)) }
              } else {
                focusManager.clearFocus()
                pcScreen = function.id
              }
            }
            val togglePcPin: (PcFunction) -> Unit = { function ->
              val message =
                when (pcPins.toggle(function.id)) {
                  PinResult.Pinned -> "Pinned to PC home"
                  PinResult.Unpinned -> "Unpinned"
                  PinResult.Full -> "You can pin up to 4. Unpin one first."
                }
              Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
            }
            val onPage: (Int) -> Boolean = { order[pagerState.currentPage] == it && pcScreen == null }

            Box(Modifier.fillMaxSize().themedBackground()) {
              com.example.ui.GridPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
              ) { page ->
                when (order[page]) {
                  PC_LIST_PAGE ->
                    PcListScreen(
                      pc = pc,
                      pinned = pinnedFunctionIds,
                      onOpen = openFunction,
                      onTogglePin = togglePcPin,
                      onBack = { scope.launch { pagerState.animateScrollToPage(pageOf(PC_HOME_PAGE)) } },
                      backEnabled = onPage(PC_LIST_PAGE),
                    )

                  PC_HOME_PAGE ->
                    PcHomeScreen(
                      currentDateTime = currentDateTime,
                      pc = pc,
                      pinned =
                        pinnedFunctionIds.mapNotNull { id -> PC_FUNCTIONS.find { it.id == id } },
                      onOpen = openFunction,
                      onUnpin = togglePcPin,
                      onFullTerminal = { pcScreen = "terminal" },
                      onBack = goHome,
                      active = onPage(PC_HOME_PAGE),
                      loadTerminal = pcVisited,
                    )

                  HOME_PAGE ->
                    HomeScreen(
                      currentDateTime = currentDateTime,
                      todayEntries = todayEntries,
                      searchQuery = searchQuery,
                      suggestions = suggestions,
                      pinnedApps = pinnedApps,
                      onOpenTimetable = { viewModel.navigateTo(LauncherScreen.TimetableWeek) },
                      todayNotes = todayNotes,
                      tomorrowFirst = tomorrowFirst,
                      onOpenAllApps = { viewModel.navigateTo(LauncherScreen.AllApps) },
                      onOpenQrScanner = { viewModel.navigateTo(LauncherScreen.QrScanner) },
                      onLaunchApp = { app -> viewModel.launchApp(app) },
                      onMovePinned = { pkg, delta -> viewModel.movePinned(pkg, delta) },
                      onUnpinApp = { app ->
                        viewModel.unpinApp(app)
                        Toast.makeText(this@MainActivity, R.string.unpinned_toast, Toast.LENGTH_SHORT).show()
                      },
                      onSearchQueryChange = { text -> viewModel.onSearchQueryChange(text) },
                      onSearchSubmit = {
                        if (!viewModel.submitWebSearch()) {
                          Toast.makeText(this@MainActivity, R.string.cannot_open_link, Toast.LENGTH_SHORT).show()
                        }
                      },
                      backEnabled = order[pagerState.currentPage] == HOME_PAGE && pcScreen == null,
                    )

                  else ->
                    AllAppsScreen(
                      apps = allApps,
                      onLaunchApp = { app ->
                        if (viewModel.launchApp(app)) {
                          scope.launch { pagerState.scrollToPage(pageOf(HOME_PAGE)) }
                        }
                      },
                      onBack = goHome,
                      showHeader = false,
                      backEnabled = onPage(APPS_PAGE),
                      pinnedPackages = pinnedPackages,
                      onTogglePin = onTogglePin,
                    )
                }
              }

              pcScreen?.let { screen ->
                key(screen) {
                  if (screen == "sync") {
                    FolderSyncScreen(onClose = { pcScreen = null })
                  } else {
                    PcFunctionScreen(screen = screen, pc = pc, onClose = { pcScreen = null })
                  }
                }
              }
            }
          }

          LauncherScreen.AllApps -> {
            AllAppsScreen(
              apps = allApps,
              onLaunchApp = { app ->
                if (viewModel.launchApp(app)) {
                  viewModel.navigateHome()
                }
              },
              onBack = { viewModel.navigateHome() },
              pinnedPackages = pinnedPackages,
              onTogglePin = onTogglePin,
            )
          }

          LauncherScreen.TimetableWeek -> {
            TimetableWeekScreen(
              today = currentDateTime.dayOfWeek,
              timetableByDay = timetableByDay,
              onEditDay = { day -> viewModel.editDay(day) },
              onClose = { viewModel.navigateHome() },
            )
          }

          LauncherScreen.TimetableEditor -> {
            TimetableEditorScreen(
              selectedDay = selectedEditorDay,
              timetableByDay = timetableByDay,
              onSelectDay = { day -> viewModel.selectEditorDay(day) },
              onUpdateDayText = { day, text -> viewModel.updateDayTimetable(day, text) },
              onCopyToWeekdays = { viewModel.copySelectedDayToWeekdays() },
              onImportSaved = { days -> viewModel.saveImported(days) },
              onDone = { viewModel.navigateTo(LauncherScreen.TimetableWeek) },
            )
          }

          LauncherScreen.QrScanner -> {
            QrScannerScreen(
              onClose = { viewModel.navigateHome() },
            )
          }
        }
        }
      }
    }
  }

  /** Opens the phone's file manager on "My PC", or explains where to find it. */
  private fun openPcDrive() {
    val root =
      android.provider.DocumentsContract.buildRootUri("$packageName.pcdocs", "pc")
    try {
      startActivity(
        Intent(Intent.ACTION_VIEW)
          .setDataAndType(root, android.provider.DocumentsContract.Root.MIME_TYPE_ITEM)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    } catch (_: Exception) {
      Toast.makeText(this, "Open your Files app and choose My PC from its side menu", Toast.LENGTH_LONG).show()
    }
  }

  /** Class reminders need permission to show notifications. Asked once. */
  private fun askForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val prefs = getSharedPreferences("launcher_misc", Context.MODE_PRIVATE)
    val granted =
      checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    if (granted || prefs.getBoolean("asked_notifications", false)) return
    prefs.edit().putBoolean("asked_notifications", true).apply()
    registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
      .launch(Manifest.permission.POST_NOTIFICATIONS)
  }

  override fun onResume() {
    super.onResume()
    if (com.example.data.FolderSync.roots(this).isNotEmpty()) {
      lifecycleScope.launch { com.example.data.FolderSync.syncAll(applicationContext) }
    }
    viewModel.onResume()
  }
}
