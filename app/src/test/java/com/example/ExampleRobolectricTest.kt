package com.example

import android.content.Context
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppInfo
import com.example.data.AppsRepository
import com.example.data.TimetableParser
import com.example.data.TimetableRepository
import com.example.ui.HomeScreen
import com.example.ui.TimetableEditorScreen
import com.example.ui.theme.SimpleLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Simple Launcher", appName)
  }

  private val sampleApps =
    listOf(
      AppInfo("Calculator", "com.android.calculator2"),
      AppInfo("Calendar", "com.android.calendar"),
      AppInfo("Camera", "com.android.camera2"),
      AppInfo("Clock", "com.android.deskclock"),
    )

  @Test
  fun `home screen shows clock timetable pinned apps and app suggestions while typing`() {
    val dateTime = LocalDateTime.of(2026, 11, 29, 9, 30)
    val entries =
      TimetableParser.parseAndResolve(
        rawText = "09:00-10:00 Maths\n10:30 Physics",
        now = LocalTime.of(9, 30),
      )

    composeTestRule.setContent {
      val queryState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
      val suggestions = AppsRepository.filterAndRankApps(sampleApps, queryState.value, limit = 8)
      SimpleLauncherTheme {
        HomeScreen(
          currentDateTime = dateTime,
          todayEntries = entries,
          searchQuery = queryState.value,
          suggestions = suggestions,
          pinnedApps = listOf(sampleApps[0], sampleApps[3]),
          onEditTimetable = {},
          onOpenAllApps = {},
          onOpenQrScanner = {},
          onLaunchApp = {},
          onUnpinApp = {},
          onSearchQueryChange = { queryState.value = it },
          onSearchSubmit = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("clock_text").assertTextEquals("09:30")
    composeTestRule.onNodeWithTag("date_text").assertIsDisplayed()
    composeTestRule.onNodeWithText("Maths").assertIsDisplayed()
    composeTestRule.onNodeWithText("Physics").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pinned_com.android.calculator2").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pinned_com.android.deskclock").assertIsDisplayed()

    composeTestRule.onNodeWithTag("search_input").performTextInput("cam")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("suggestion_chip_com.android.camera2").assertIsDisplayed()
  }

  @Test
  fun `home screen with nothing pinned and no timetable stays compact`() {
    composeTestRule.setContent {
      SimpleLauncherTheme {
        HomeScreen(
          currentDateTime = LocalDateTime.of(2026, 11, 29, 9, 30),
          todayEntries = emptyList(),
          searchQuery = "",
          suggestions = emptyList(),
          pinnedApps = emptyList(),
          onEditTimetable = {},
          onOpenAllApps = {},
          onOpenQrScanner = {},
          onLaunchApp = {},
          onUnpinApp = {},
          onSearchQueryChange = {},
          onSearchSubmit = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pinned_row").assertDoesNotExist()
    composeTestRule.onNodeWithTag("empty_timetable_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()
  }

  @Test
  fun `timetable editor persists entries per weekday and copies to Mon-Fri`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = TimetableRepository(context)

    composeTestRule.setContent {
      val dayState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(DayOfWeek.MONDAY) }
      val mapState =
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(repo.timetableByDay.value) }
      SimpleLauncherTheme {
        TimetableEditorScreen(
          selectedDay = dayState.value,
          timetableByDay = mapState.value,
          onSelectDay = { dayState.value = it },
          onUpdateDayText = { day, text ->
            repo.updateDay(day, text)
            mapState.value = repo.timetableByDay.value
          },
          onCopyToWeekdays = {
            repo.copyDayToWeekdays(dayState.value)
            mapState.value = repo.timetableByDay.value
          },
          onDone = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("timetable_input").performTextInput("09:00 Maths")
    composeTestRule.waitForIdle()
    assertEquals("09:00 Maths", repo.timetableByDay.value[DayOfWeek.MONDAY])

    composeTestRule.onNodeWithTag("copy_weekdays_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("09:00 Maths", repo.timetableByDay.value[DayOfWeek.WEDNESDAY])
    assertEquals("09:00 Maths", repo.timetableByDay.value[DayOfWeek.FRIDAY])
  }
}
