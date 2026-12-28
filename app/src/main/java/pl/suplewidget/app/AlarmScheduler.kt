package pl.suplewidget.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object AlarmScheduler {

    private const val MIDNIGHT_REQUEST_CODE = 900001
    private const val WEEKLY_SUMMARY_REQUEST_CODE = 900002
    private const val DUE_REFRESH_REQUEST_CODE = 900003
    private const val WIDGET_TRANSIENT_REQUEST_CODE = 900004

    fun scheduleAll(context: Context) {
        scheduleMidnightReset(context)

        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        val supplements = repo.getSupplements()

        if (settings.weeklySummaryEnabled) {
            scheduleWeeklySummary(context)
        } else {
            cancelWeeklySummary(context)
        }

        if (settings.visualDueHighlightEnabled) {
            scheduleNextDueVisualRefresh(context, repo)
        } else {
            cancelDueVisualRefresh(context)
        }

        scheduleNextWidgetTransientClear(context, repo)

        supplements.forEach { cancelSupplementReminders(context, it.id) }
        if (!settings.notificationsEnabled) return

        supplements.forEach { item ->
            scheduleForSupplement(context, item, repo)
        }
    }

    fun scheduleForSupplement(
        context: Context,
        item: SupplementItem,
        repo: SupplementRepository = SupplementRepository(context)
    ) {
        cancelSupplementReminders(context, item.id)
        if (!repo.getSettings().notificationsEnabled) return

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val takenToday = repo.getCount(item.id, today)

        for (doseIdx in 0 until item.targetPerDay.coerceIn(SupplementRepository.MIN_TARGET, SupplementRepository.MAX_TARGET)) {
            // 1. Sprobuj zaplanowac na dzis, jesli dawka nie jest jeszcze wzieta i pora dopiero przed nami
            if (item.isActiveOn(today) && takenToday <= doseIdx) {
                val todayResolved = repo.getResolvedReminder(item, doseIdx, today)
                if (todayResolved != null) {
                    val todayRun = LocalDateTime.of(today, todayResolved.triggerTime)
                    if (todayRun.isAfter(now)) {
                        scheduleReminderAt(
                            context = context,
                            supplementId = item.id,
                            doseIndex = doseIdx,
                            dateTime = todayRun,
                            isLearned = todayResolved.isLearned,
                            habitTimeLabel = todayResolved.formattedHabitTime()
                        )
                        continue
                    }
                }
            }

            // 2. W przeciwnym razie znajdz najblizszy aktywny dzien (uwzgledniajac osobne godziny Pn-Pt / So-Nd)
            for (dayOffset in 1L..7L) {
                val futureDate = today.plusDays(dayOffset)
                if (!item.isActiveOn(futureDate)) continue
                val resolved = repo.getResolvedReminder(item, doseIdx, futureDate)
                if (resolved != null) {
                    val nextRun = LocalDateTime.of(futureDate, resolved.triggerTime)
                    scheduleReminderAt(
                        context = context,
                        supplementId = item.id,
                        doseIndex = doseIdx,
                        dateTime = nextRun,
                        isLearned = resolved.isLearned,
                        habitTimeLabel = resolved.formattedHabitTime()
                    )
                    break
                }
            }
        }
    }

    fun scheduleMidnightReset(context: Context) {
        val tomorrowReset = LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(0, 0, 5))
        val triggerMillis = tomorrowReset.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MIDNIGHT_RESET
        }
        val pending = PendingIntent.getBroadcast(
            context,
            MIDNIGHT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun scheduleWeeklySummary(context: Context) {
        val now = LocalDateTime.now()
        var candidateDate = now.toLocalDate()
        while (candidateDate.dayOfWeek != DayOfWeek.SUNDAY) {
            candidateDate = candidateDate.plusDays(1)
        }
        var runAt = LocalDateTime.of(candidateDate, LocalTime.of(19, 0))
        if (!runAt.isAfter(now)) {
            runAt = runAt.plusWeeks(1)
        }
        val triggerMillis = runAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_WEEKLY_SUMMARY
        }
        val pending = PendingIntent.getBroadcast(
            context,
            WEEKLY_SUMMARY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun cancelWeeklySummary(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_WEEKLY_SUMMARY
        }
        val pending = PendingIntent.getBroadcast(
            context,
            WEEKLY_SUMMARY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    fun scheduleNextDueVisualRefresh(
        context: Context,
        repo: SupplementRepository = SupplementRepository(context)
    ) {
        cancelDueVisualRefresh(context)
        if (!repo.getSettings().visualDueHighlightEnabled) return

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val supplements = repo.getSupplements()
        var earliest: LocalDateTime? = null

        supplements.forEach { item ->
            val takenToday = repo.getCount(item.id, today)
            val targetToday = repo.getTargetForDate(item, today)
            if (item.isActiveOn(today) && takenToday < targetToday) {
                for (doseIdx in takenToday until targetToday) {
                    val startTime = repo.getDueWindowStartTime(item, doseIdx, today) ?: continue
                    val dt = LocalDateTime.of(today, startTime)
                    if (dt.isAfter(now) && (earliest == null || dt.isBefore(earliest))) {
                        earliest = dt
                    }
                }
            }
            val tomorrow = today.plusDays(1)
            if (item.isActiveOn(tomorrow)) {
                val startTime = repo.getDueWindowStartTime(item, 0, tomorrow)
                if (startTime != null) {
                    val dt = LocalDateTime.of(tomorrow, startTime)
                    if (earliest == null || dt.isBefore(earliest)) {
                        earliest = dt
                    }
                }
            }
        }

        val targetDt = earliest ?: return
        val triggerMillis = targetDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_DUE_REFRESH
        }
        val pending = PendingIntent.getBroadcast(
            context,
            DUE_REFRESH_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun cancelDueVisualRefresh(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_DUE_REFRESH
        }
        val pending = PendingIntent.getBroadcast(
            context,
            DUE_REFRESH_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    fun scheduleNextWidgetTransientClear(
        context: Context,
        repo: SupplementRepository = SupplementRepository(context)
    ) {
        cancelWidgetTransientClear(context)
        val nextExpiry = repo.getNextWidgetTransientExpiryMillis() ?: return
        val triggerMillis = maxOf(nextExpiry + 150L, System.currentTimeMillis() + 300L)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_WIDGET_TRANSIENT_CLEAR
        }
        val pending = PendingIntent.getBroadcast(
            context,
            WIDGET_TRANSIENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun cancelWidgetTransientClear(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_WIDGET_TRANSIENT_CLEAR
        }
        val pending = PendingIntent.getBroadcast(
            context,
            WIDGET_TRANSIENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    fun scheduleReminderAt(
        context: Context,
        supplementId: String,
        doseIndex: Int,
        dateTime: LocalDateTime,
        isLearned: Boolean = false,
        habitTimeLabel: String? = null
    ) {
        val triggerMillis = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val requestCode = reminderRequestCode(supplementId, doseIndex)

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_REMINDER
            putExtra(ReminderReceiver.EXTRA_SUPPLEMENT_ID, supplementId)
            putExtra(ReminderReceiver.EXTRA_DOSE_INDEX, doseIndex)
            putExtra(ReminderReceiver.EXTRA_IS_LEARNED, isLearned)
            if (habitTimeLabel != null) {
                putExtra(ReminderReceiver.EXTRA_HABIT_TIME, habitTimeLabel)
            }
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun scheduleSnooze30Min(
        context: Context,
        supplementId: String,
        doseIndex: Int,
        isLearned: Boolean = false,
        habitTimeLabel: String? = null
    ) {
        val triggerMillis = System.currentTimeMillis() + 30L * 60L * 1000L
        val requestCode = reminderRequestCode(supplementId, doseIndex) + 50000

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_REMINDER
            putExtra(ReminderReceiver.EXTRA_SUPPLEMENT_ID, supplementId)
            putExtra(ReminderReceiver.EXTRA_DOSE_INDEX, doseIndex)
            putExtra(ReminderReceiver.EXTRA_IS_SNOOZE, true)
            putExtra(ReminderReceiver.EXTRA_IS_LEARNED, isLearned)
            if (habitTimeLabel != null) {
                putExtra(ReminderReceiver.EXTRA_HABIT_TIME, habitTimeLabel)
            }
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafe(context, triggerMillis, pending)
    }

    fun cancelSupplementReminders(context: Context, supplementId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (idx in 0 until SupplementRepository.MAX_TARGET) {
            val baseCode = reminderRequestCode(supplementId, idx)
            for (reqCode in listOf(baseCode, baseCode + 50000)) {
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    action = ReminderReceiver.ACTION_REMINDER
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pending != null) {
                    alarmManager.cancel(pending)
                    pending.cancel()
                }
            }
        }
    }

    private fun reminderRequestCode(supplementId: String, doseIndex: Int): Int {
        return ((supplementId.hashCode() and 0x0FFF) * 10) + doseIndex + 2000
    }

    private fun scheduleAlarmSafe(context: Context, triggerAtMillis: Long, pending: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }
}
