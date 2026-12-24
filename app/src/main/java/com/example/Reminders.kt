package com.example

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.data.TimetableParser
import com.example.data.TimetableRepository
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** A reminder that is due [at], ten minutes before a class. */
data class ClassReminder(val at: LocalDateTime, val subject: String, val place: String, val time: String)

object ReminderScheduler {
  const val LEAD_MINUTES = 10L
  const val ACTION_REMIND = "com.example.CLASS_REMINDER"
  private const val CHANNEL = "class_reminders"

  /** The next reminder after [now], looking a week ahead. */
  fun next(byDay: Map<DayOfWeek, String>, now: LocalDateTime): ClassReminder? {
    for (offset in 0L..7L) {
      val date = now.toLocalDate().plusDays(offset)
      val entries = TimetableParser.parseAndResolve(byDay[date.dayOfWeek].orEmpty(), LocalTime.MIN)
      for (entry in entries) {
        val start = entry.startTime ?: continue
        val at = date.atTime(start).minusMinutes(LEAD_MINUTES)
        if (at.isAfter(now)) {
          return ClassReminder(at, entry.subject, entry.location, entry.timeDisplay.substringBefore("-"))
        }
      }
    }
    return null
  }

  /** Sets one alarm for the next reminder. Each reminder sets the one after it. */
  fun schedule(context: Context, byDay: Map<DayOfWeek, String>) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ClassReminderReceiver::class.java).setAction(ACTION_REMIND)
    ClassSilence.schedule(context, byDay)
    val reminder = next(byDay, LocalDateTime.now())
    if (reminder == null) {
      val none = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_IMMUTABLE)
      manager.cancel(none)
      return
    }
    intent.putExtra("subject", reminder.subject).putExtra("place", reminder.place).putExtra("time", reminder.time)
    val pending =
      PendingIntent.getBroadcast(
        context,
        1,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val millis = reminder.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    try {
      manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    } catch (_: SecurityException) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }
  }

  fun notify(context: Context, subject: String, place: String, time: String) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Class reminders", NotificationManager.IMPORTANCE_HIGH)
      )
    }
    val open =
      PendingIntent.getActivity(
        context,
        2,
        Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN),
        PendingIntent.FLAG_IMMUTABLE,
      )
    val text = listOf("at $time", place).filter { it.isNotEmpty() && it != "at " }.joinToString(" · ")
    val notification =
      NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("$subject in $LEAD_MINUTES min")
        .setContentText(text)
        .setContentIntent(open)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .build()
    try {
      manager.notify((System.currentTimeMillis() % 100000).toInt(), notification)
    } catch (_: SecurityException) {
      // Notifications are switched off for this app.
    }
  }
}

/** Alarms for tasks that were given a time. */
object TaskReminders {
  const val ACTION = "com.example.TASK_REMINDER"
  private const val CHANNEL = "task_reminders"

  private fun pending(context: Context, id: Long, text: String?, flags: Int): PendingIntent? {
    val intent = Intent(context, TaskReminderReceiver::class.java).setAction(ACTION)
    intent.data = android.net.Uri.parse("task://$id")
    if (text != null) intent.putExtra("text", text)
    return PendingIntent.getBroadcast(context, (id % 1_000_000_000L).toInt(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
  }

  fun schedule(context: Context, task: com.example.data.HomeSettings.TaskItem) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pending = pending(context, task.id, task.text, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
    try {
      manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.remindAt, pending)
    } catch (_: SecurityException) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.remindAt, pending)
    }
  }

  fun cancel(context: Context, id: Long) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    pending(context, id, null, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it) }
  }

  fun notify(context: Context, text: String) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_HIGH))
    }
    val open =
      PendingIntent.getActivity(context, 3, Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN), PendingIntent.FLAG_IMMUTABLE)
    val notification =
      NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("Task")
        .setContentText(text)
        .setContentIntent(open)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .build()
    try {
      manager.notify((System.currentTimeMillis() % 100000).toInt() + 100000, notification)
    } catch (_: SecurityException) {
    }
  }
}

class TaskReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == TaskReminders.ACTION) TaskReminders.notify(context, intent.getStringExtra("text").orEmpty())
  }
}

/** Shows the reminder, then sets the next one. Also runs after the phone restarts. */
class ClassReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == ReminderScheduler.ACTION_REMIND) {
      ReminderScheduler.notify(
        context,
        intent.getStringExtra("subject").orEmpty(),
        intent.getStringExtra("place").orEmpty(),
        intent.getStringExtra("time").orEmpty(),
      )
    }
    ReminderScheduler.schedule(context, TimetableRepository(context).timetableByDay.value)
    // After a restart the task alarms are gone too: set them again.
    com.example.data.HomeSettings.init(context)
    com.example.data.HomeSettings.rescheduleTaskReminders(context)
  }
}

/**
 * Quiets the phone while a class is on and puts it back afterwards, using Do Not Disturb.
 * It needs the "Do Not Disturb access" permission, which the person gives once in system settings.
 */
object ClassSilence {
  const val ACTION = "com.example.CLASS_SILENCE"
  private const val PREFS = "home_look"

  /** 0 off, 1 alarms only, 2 priority only. */
  fun mode(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("silenceMode", 0)

  fun hasAccess(context: Context): Boolean =
    (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted

  private data class Span(val start: LocalDateTime, val end: LocalDateTime)

  private fun spans(byDay: Map<DayOfWeek, String>, now: LocalDateTime): List<Span> {
    val out = ArrayList<Span>()
    for (offset in -1L..7L) {
      val date = now.toLocalDate().plusDays(offset)
      for (entry in TimetableParser.parseAndResolve(byDay[date.dayOfWeek].orEmpty(), LocalTime.MIN)) {
        val s = entry.startTime ?: continue
        val e = entry.endTime ?: s.plusMinutes(50)
        // The phone goes quiet one minute before the class starts.
        out.add(Span(date.atTime(s).minusMinutes(1), date.atTime(if (e.isAfter(s)) e else s.plusMinutes(50))))
      }
    }
    return out.sortedBy { it.start }
  }

  /** Sets the phone to match "in a class now or not", and the alarm for the next change. */
  fun schedule(context: Context, byDay: Map<DayOfWeek, String>) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ClassSilenceReceiver::class.java).setAction(ACTION)
    val pending = PendingIntent.getBroadcast(context, 3, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    if (mode(context) == 0 || !hasAccess(context)) {
      manager.cancel(pending)
      if (mode(context) == 0) restore(context)
      return
    }
    val now = LocalDateTime.now()
    // Classes less than 10 minutes apart count as one block: no flicker between them.
    val merged = ArrayList<Span>()
    for (sp in spans(byDay, now)) {
      val last = merged.lastOrNull()
      if (last != null && !sp.start.isAfter(last.end.plusMinutes(10))) merged[merged.lastIndex] = Span(last.start, if (sp.end.isAfter(last.end)) sp.end else last.end)
      else merged.add(sp)
    }
    val inClass = merged.any { !now.isBefore(it.start) && now.isBefore(it.end) }
    if (inClass) apply(context) else restore(context)
    val next = merged.flatMap { listOf(it.start, it.end) }.filter { it.isAfter(now) }.minOrNull() ?: return
    val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    try {
      manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    } catch (_: SecurityException) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }
  }

  private fun apply(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!hasAccess(context)) return
    val wanted = if (mode(context) == 1) NotificationManager.INTERRUPTION_FILTER_ALARMS else NotificationManager.INTERRUPTION_FILTER_PRIORITY
    if (!prefs.getBoolean("silenceOurs", false)) {
      // Remember what it was, once, so it can be put back.
      prefs.edit().putInt("silencePrev", nm.currentInterruptionFilter).putBoolean("silenceOurs", true).apply()
    }
    if (nm.currentInterruptionFilter != wanted) nm.setInterruptionFilter(wanted)
  }

  fun restore(context: Context) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!prefs.getBoolean("silenceOurs", false)) return
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (hasAccess(context)) {
      val before = prefs.getInt("silencePrev", NotificationManager.INTERRUPTION_FILTER_ALL)
      nm.setInterruptionFilter(if (before == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else before)
    }
    prefs.edit().putBoolean("silenceOurs", false).apply()
  }
}

class ClassSilenceReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    ClassSilence.schedule(context, TimetableRepository(context).timetableByDay.value)
  }
}
