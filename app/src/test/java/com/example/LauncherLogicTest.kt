package com.example

import com.example.data.AppInfo
import com.example.data.AppsRepository
import com.example.data.EntryStatus
import com.example.data.PinResult
import com.example.data.PinnedAppsRepository
import com.example.data.TimetableParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class LauncherLogicTest {

  @Test
  fun `filterAndRankApps ranks startsWith before contains and caps at 8`() {
    val apps =
      listOf(
        AppInfo("App Store", "com.store"),
        AppInfo("Calculator", "com.calc"),
        AppInfo("Maps", "com.maps"),
        AppInfo("Messages", "com.msg"),
        AppInfo("Music", "com.music"),
        AppInfo("My Files", "com.files"),
        AppInfo("Memos", "com.memos"),
        AppInfo("Meet", "com.meet"),
        AppInfo("Mail", "com.mail"),
        AppInfo("Camera", "com.cam"),
        AppInfo("Grammar", "com.grammar"),
        AppInfo("Alarm", "com.alarm"),
      )

    val result = AppsRepository.filterAndRankApps(apps, "ma", limit = 8)
    // Starts with "ma": Maps, Mail -> then contains "ma": Grammar
    assertEquals(listOf("Maps", "Mail", "Grammar"), result.map { it.label })

    val emptyResult = AppsRepository.filterAndRankApps(apps, "   ")
    assertTrue(emptyResult.isEmpty())

    val capped = AppsRepository.filterAndRankApps(apps, "m", limit = 8)
    assertEquals(8, capped.size)
  }

  @Test
  fun `timetable parser sorts by time and marks active range vs past vs upcoming`() {
    val raw =
      """
      14:00 Lab
      08:00-09:00 English
      09:30-11:00 Maths
      12:00 Physics
      """.trimIndent()

    val entries = TimetableParser.parseAndResolve(raw, LocalTime.of(10, 15))
    assertEquals(listOf("English", "Maths", "Physics", "Lab"), entries.map { it.subject })
    assertEquals(EntryStatus.PAST, entries[0].status)
    assertEquals(EntryStatus.CURRENT_OR_NEXT, entries[1].status)
    assertEquals(EntryStatus.UPCOMING, entries[2].status)
    assertEquals(EntryStatus.UPCOMING, entries[3].status)
  }

  @Test
  fun `timetable parser highlights next upcoming when nothing is inside a slot`() {
    val raw =
      """
      08:00 Breakfast
      10:00-11:00 Lecture
      13:00 Study
      """.trimIndent()

    val entries = TimetableParser.parseAndResolve(raw, LocalTime.of(9, 10))
    assertEquals(EntryStatus.PAST, entries[0].status)
    assertEquals(EntryStatus.CURRENT_OR_NEXT, entries[1].status)
    assertEquals(EntryStatus.UPCOMING, entries[2].status)
  }

  @Test
  fun `web address is opened directly and everything else is searched`() {
    assertEquals("https://example.com", AppsRepository.webAddressFor("example.com"))
    assertEquals("https://github.com/a/b", AppsRepository.webAddressFor("github.com/a/b"))
    assertEquals("http://x.org/p", AppsRepository.webAddressFor("http://x.org/p"))
    assertEquals(
      "https://www.google.com/search?q=cricket+score",
      AppsRepository.webAddressFor("  cricket score "),
    )
    assertEquals("https://www.google.com/search?q=1.5", AppsRepository.webAddressFor("1.5"))
  }

  @Test
  fun `pinning keeps order caps at four and unpins on second tap`() {
    var pins = emptyList<String>()
    for (pkg in listOf("a", "b", "c", "d")) {
      val (next, result) = PinnedAppsRepository.toggled(pins, pkg)
      assertEquals(PinResult.Pinned, result)
      pins = next
    }
    assertEquals(listOf("a", "b", "c", "d"), pins)

    val (full, fullResult) = PinnedAppsRepository.toggled(pins, "e")
    assertEquals(PinResult.Full, fullResult)
    assertEquals(pins, full)

    val (fewer, removed) = PinnedAppsRepository.toggled(pins, "b")
    assertEquals(PinResult.Unpinned, removed)
    assertEquals(listOf("a", "c", "d"), fewer)

    assertEquals(listOf("a", "b"), PinnedAppsRepository.parse("a, b,,a"))
  }
}
