package pl.suplewidget.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val repo = SupplementRepository(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                AlarmScheduler.scheduleAll(context)
                WidgetUpdater.updateAll(context)
            }

            ACTION_MIDNIGHT_RESET -> {
                WidgetUpdater.updateAll(context)
                AlarmScheduler.scheduleAll(context)
            }

            ACTION_WEEKLY_SUMMARY -> {
                val settings = repo.getSettings()
                if (settings.weeklySummaryEnabled) {
                    NotificationHelper.showWeeklySummary(context)
                    AlarmScheduler.scheduleWeeklySummary(context)
                }
            }

            ACTION_DUE_REFRESH -> {
                WidgetUpdater.updateAll(context)
                AlarmScheduler.scheduleNextDueVisualRefresh(context, repo)
            }

            ACTION_WIDGET_TRANSIENT_CLEAR -> {
                repo.pruneExpiredWidgetTransientState()
                WidgetUpdater.updateAll(context)
                AlarmScheduler.scheduleNextWidgetTransientClear(context, repo)
            }

            ACTION_REMINDER -> {
                val supId = intent.getStringExtra(EXTRA_SUPPLEMENT_ID) ?: return
                val doseIndex = intent.getIntExtra(EXTRA_DOSE_INDEX, 0)
                val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)
                val isLearned = intent.getBooleanExtra(EXTRA_IS_LEARNED, false)
                val habitTimeLabel = intent.getStringExtra(EXTRA_HABIT_TIME)

                val item = repo.getSupplementById(supId)
                val settings = repo.getSettings()
                val today = LocalDate.now()

                if (item != null && settings.notificationsEnabled && item.isActiveOn(today)) {
                    val takenCount = repo.getCount(item.id, today)
                    if (takenCount <= doseIndex && takenCount < item.targetPerDay) {
                        NotificationHelper.showReminder(
                            context = context,
                            item = item,
                            doseIndex = doseIndex,
                            isLearned = isLearned,
                            habitTimeLabel = habitTimeLabel
                        )
                    }
                }

                if (settings.visualDueHighlightEnabled) {
                    WidgetUpdater.updateAll(context)
                }

                if (!isSnooze && item != null && settings.notificationsEnabled) {
                    AlarmScheduler.scheduleForSupplement(context, item, repo)
                }
            }

            ACTION_MARK_TAKEN -> {
                val supId = intent.getStringExtra(EXTRA_SUPPLEMENT_ID) ?: return
                val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
                repo.incrementDoseIfIncomplete(supId)
                HapticHelper.triggerClick(context)
                if (notifId >= 0) {
                    NotificationHelper.cancelById(context, notifId)
                } else {
                    NotificationHelper.cancelAllForSupplement(context, supId)
                }
                AlarmScheduler.scheduleAll(context)
                WidgetUpdater.updateAll(context)
            }

            ACTION_SNOOZE_30M -> {
                val supId = intent.getStringExtra(EXTRA_SUPPLEMENT_ID) ?: return
                val doseIndex = intent.getIntExtra(EXTRA_DOSE_INDEX, 0)
                val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
                val isLearned = intent.getBooleanExtra(EXTRA_IS_LEARNED, false)
                val habitTimeLabel = intent.getStringExtra(EXTRA_HABIT_TIME)
                if (notifId >= 0) {
                    NotificationHelper.cancelById(context, notifId)
                }
                AlarmScheduler.scheduleSnooze30Min(
                    context = context,
                    supplementId = supId,
                    doseIndex = doseIndex,
                    isLearned = isLearned,
                    habitTimeLabel = habitTimeLabel
                )
            }
        }
    }

    companion object {
        const val ACTION_REMINDER = "pl.suplewidget.app.ACTION_REMINDER"
        const val ACTION_MIDNIGHT_RESET = "pl.suplewidget.app.ACTION_MIDNIGHT_RESET"
        const val ACTION_MARK_TAKEN = "pl.suplewidget.app.ACTION_MARK_TAKEN"
        const val ACTION_SNOOZE_30M = "pl.suplewidget.app.ACTION_SNOOZE_30M"
        const val ACTION_WEEKLY_SUMMARY = "pl.suplewidget.app.ACTION_WEEKLY_SUMMARY"
        const val ACTION_DUE_REFRESH = "pl.suplewidget.app.ACTION_DUE_REFRESH"
        const val ACTION_WIDGET_TRANSIENT_CLEAR = "pl.suplewidget.app.ACTION_WIDGET_TRANSIENT_CLEAR"

        const val EXTRA_SUPPLEMENT_ID = "extra_supplement_id"
        const val EXTRA_DOSE_INDEX = "extra_dose_index"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_LEARNED = "extra_is_learned"
        const val EXTRA_HABIT_TIME = "extra_habit_time"
    }
}
