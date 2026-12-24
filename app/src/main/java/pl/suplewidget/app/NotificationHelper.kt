package pl.suplewidget.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationHelper {

    private const val CHANNEL_ID = "suple_reminders_v3"
    private const val CHANNEL_WEEKLY_ID = "suple_weekly_summary_v1"
    private const val WEEKLY_SUMMARY_NOTIF_ID = 99001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Przypomnienia o suplementach",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Inteligentne powiadomienia o witaminach i kreatynie z szybkimi akcjami"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(CHANNEL_WEEKLY_ID) == null) {
            val weeklyChannel = NotificationChannel(
                CHANNEL_WEEKLY_ID,
                "Niedzielne podsumowanie tygodnia",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Spokojny raport regularności z ostatnich 7 dni w każdą niedzielę o 19:00"
            }
            manager.createNotificationChannel(weeklyChannel)
        }
    }

    fun notificationIdFor(supplementId: String, doseIndex: Int): Int {
        return ((supplementId.hashCode() and 0x0FFF) * 10) + doseIndex + 1000
    }

    fun showReminder(
        context: Context,
        item: SupplementItem,
        doseIndex: Int,
        isLearned: Boolean = false,
        habitTimeLabel: String? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val notifId = notificationIdFor(item.id, doseIndex)
        val doseLabel = item.getDoseLabelForIndex(doseIndex)
        val stockNote = item.lowStockSummary()?.let { " • $it" } ?: ""

        val title = if (isLearned && !habitTimeLabel.isNullOrBlank()) {
            "${SupplementIcons.shortEmojiForIcon(item.icon)} ${item.name} — Twoja zwykła pora"
        } else {
            "${SupplementIcons.shortEmojiForIcon(item.icon)} Czas na: ${item.name}"
        }

        val contentText = if (isLearned && !habitTimeLabel.isNullOrBlank()) {
            if (item.targetPerDay > 1) {
                "Zwykle bierzesz ok. $habitTimeLabel • Dawka ${doseIndex + 1}/${item.targetPerDay}: $doseLabel$stockNote"
            } else {
                "Zwykle bierzesz ok. $habitTimeLabel — jeszcze nie odhaczone$stockNote"
            }
        } else {
            if (item.targetPerDay > 1) {
                "Dawka ${doseIndex + 1}/${item.targetPerDay}: $doseLabel$stockNote"
            } else {
                "$doseLabel$stockNote"
            }
        }

        val openAppIntent = Intent(context, MainActivity::class.java)
        val openAppPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takenIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MARK_TAKEN
            putExtra(ReminderReceiver.EXTRA_SUPPLEMENT_ID, item.id)
            putExtra(ReminderReceiver.EXTRA_DOSE_INDEX, doseIndex)
            putExtra(ReminderReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val takenPending = PendingIntent.getBroadcast(
            context,
            notifId + 10000,
            takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_SNOOZE_30M
            putExtra(ReminderReceiver.EXTRA_SUPPLEMENT_ID, item.id)
            putExtra(ReminderReceiver.EXTRA_DOSE_INDEX, doseIndex)
            putExtra(ReminderReceiver.EXTRA_NOTIF_ID, notifId)
            putExtra(ReminderReceiver.EXTRA_IS_LEARNED, isLearned)
            if (habitTimeLabel != null) {
                putExtra(ReminderReceiver.EXTRA_HABIT_TIME, habitTimeLabel)
            }
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 20000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_loop)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppPending)
            .addAction(0, "Wzięte ✓", takenPending)
            .addAction(0, "Za 30 min", snoozePending)

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelAllForSupplement(context: Context, supplementId: String) {
        val manager = NotificationManagerCompat.from(context)
        for (idx in 0 until SupplementRepository.MAX_TARGET) {
            manager.cancel(notificationIdFor(supplementId, idx))
        }
    }

    fun showWeeklySummary(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        ensureChannel(context)
        val repo = SupplementRepository(context)
        val report = repo.getWeeklySummaryReport()

        val title = "📊 Tydzień w SupleWidget: ${report.regularityPercent}%"
        val missedLine = if (report.mostMissedName != null && report.mostMissedCount > 0) {
            "Najczęściej uciekało: ${report.mostMissedName} (${report.mostMissedCount}×)"
        } else if (report.activeDaysCount == 0) {
            "Brak aktywnych dni w tym tygodniu."
        } else {
            "Komplet wszystkich suplementów — świetny tydzień! ✓"
        }
        val freezeNote = if (report.frozenDaysCount > 0) " • ❄️ ${report.frozenDaysCount} zamr." else ""
        val summaryLine = "Pełne dni: ${report.fullDaysCount}/${report.activeDaysCount}$freezeNote • Passa: ${PolishDateLabels.formatDays(report.currentStreak)}"
        val fullBody = "$summaryLine\n$missedLine"

        val openAppPending = PendingIntent.getActivity(
            context,
            WEEKLY_SUMMARY_NOTIF_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_WEEKLY_ID)
            .setSmallIcon(R.drawable.ic_notif_loop)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullBody))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppPending)

        return try {
            NotificationManagerCompat.from(context).notify(WEEKLY_SUMMARY_NOTIF_ID, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelById(context: Context, notifId: Int) {
        NotificationManagerCompat.from(context).cancel(notifId)
    }
}
