package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppInfo
import com.example.data.AppsRepository
import com.example.data.PinResult
import com.example.data.PinnedAppsRepository
import com.example.data.TimetableEntryUi
import com.example.data.TimetableParser
import com.example.data.TimetableRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime

enum class LauncherScreen {
  Home,
  AllApps,
  TimetableWeek,
  TimetableEditor,
  QrScanner,
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
  private val appsRepository = AppsRepository(application)
  private val timetableRepository = TimetableRepository(application)
  private val pinnedRepository = PinnedAppsRepository(application)

  private val _currentScreen = MutableStateFlow(LauncherScreen.Home)
  val currentScreen: StateFlow<LauncherScreen> = _currentScreen.asStateFlow()

  private val _currentDateTime = MutableStateFlow(LocalDateTime.now())
  val currentDateTime: StateFlow<LocalDateTime> = _currentDateTime.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())
  val allApps: StateFlow<List<AppInfo>> = _allApps.asStateFlow()

  private val _selectedEditorDay = MutableStateFlow(LocalDateTime.now().dayOfWeek)
  val selectedEditorDay: StateFlow<DayOfWeek> = _selectedEditorDay.asStateFlow()

  val timetableByDay: StateFlow<Map<DayOfWeek, String>> = timetableRepository.timetableByDay

  val suggestions: StateFlow<List<AppInfo>> =
    combine(_allApps, _searchQuery) { apps, query ->
      AppsRepository.filterAndRankApps(apps = apps, query = query, limit = 8)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  /** Pinned apps in the order they were pinned. Apps that were uninstalled are left out. */
  val pinnedApps: StateFlow<List<AppInfo>> =
    combine(_allApps, pinnedRepository.pinned) { apps, pins ->
      val byPackage = apps.associateBy { it.packageName }
      pins.mapNotNull { byPackage[it] }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  val todayEntries: StateFlow<List<TimetableEntryUi>> =
    combine(timetableRepository.timetableByDay, _currentDateTime) { byDay, dateTime ->
      val raw = byDay[dateTime.dayOfWeek].orEmpty()
      TimetableParser.parseAndResolve(rawText = raw, now = dateTime.toLocalTime())
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  /** Notes written for today ("# bring lab coat"). */
  val todayNotes: StateFlow<List<String>> =
    combine(timetableRepository.timetableByDay, _currentDateTime) { byDay, dateTime ->
      TimetableParser.notes(byDay[dateTime.dayOfWeek].orEmpty())
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  /** Tomorrow's first class, like "09:00 Maths", shown when today is finished. */
  val tomorrowFirst: StateFlow<String?> =
    combine(timetableRepository.timetableByDay, _currentDateTime) { byDay, dateTime ->
      val raw = byDay[dateTime.dayOfWeek.plus(1)].orEmpty()
      TimetableParser.parseAndResolve(raw, java.time.LocalTime.MIN).firstOrNull()?.let {
        (it.timeDisplay.substringBefore("-") + " " + it.subject).trim()
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = null,
    )

  init {
    refreshApps()
    startClockTicker()
  }

  private fun startClockTicker() {
    viewModelScope.launch {
      while (true) {
        delay(10_000L)
        // Only when the minute changes, so the screens are not redrawn for nothing.
        val now = LocalDateTime.now()
        if (now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES) != _currentDateTime.value.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)) {
          _currentDateTime.value = now
        }
      }
    }
  }

  fun onResume() {
    scheduleReminders()
    _currentDateTime.value = LocalDateTime.now()
    _searchQuery.value = ""
    refreshApps()
  }

  fun refreshApps() {
    viewModelScope.launch {
      val apps = appsRepository.loadLaunchableApps()
      _allApps.value = apps
      if (apps.isNotEmpty()) pinnedRepository.retainOnly(apps.map { it.packageName }.toSet())
    }
  }

  fun navigateTo(screen: LauncherScreen) {
    if (screen == LauncherScreen.TimetableEditor) {
      _selectedEditorDay.value = LocalDateTime.now().dayOfWeek
    }
    _currentScreen.value = screen
  }

  /** Opens the editor on one day, from the weekly timetable. */
  fun editDay(day: DayOfWeek) {
    _selectedEditorDay.value = day
    _currentScreen.value = LauncherScreen.TimetableEditor
  }

  fun navigateHome() {
    _currentScreen.value = LauncherScreen.Home
  }

  fun onSearchQueryChange(value: String) {
    _searchQuery.value = value
  }

  /** Searches the web (or opens the address) for what was typed. */
  fun submitWebSearch(): Boolean {
    val opened = appsRepository.openWeb(_searchQuery.value)
    if (opened) {
      _searchQuery.value = ""
    }
    return opened
  }

  fun togglePin(app: AppInfo): PinResult = pinnedRepository.toggle(app.packageName)

  fun movePinned(packageName: String, delta: Int) {
    pinnedRepository.move(packageName, delta)
  }

  fun unpinApp(app: AppInfo) {
    pinnedRepository.unpin(app.packageName)
  }

  fun launchApp(app: AppInfo): Boolean {
    val launched = appsRepository.launchApp(app.packageName)
    if (launched) {
      _searchQuery.value = ""
    }
    return launched
  }

  fun selectEditorDay(day: DayOfWeek) {
    _selectedEditorDay.value = day
  }

  fun updateDayTimetable(day: DayOfWeek, rawText: String) {
    timetableRepository.updateDay(day, rawText)
    scheduleReminders()
  }

  fun copySelectedDayToWeekdays() {
    timetableRepository.copyDayToWeekdays(_selectedEditorDay.value)
    scheduleReminders()
  }

  /** Saves a timetable read from a photo, for the days it contained. */
  fun saveImported(days: Map<DayOfWeek, String>) {
    timetableRepository.updateDays(days)
    scheduleReminders()
  }

  /** Sets the next "class in 10 minutes" notification. */
  fun scheduleReminders() {
    ReminderScheduler.schedule(getApplication(), timetableRepository.timetableByDay.value)
  }
}
