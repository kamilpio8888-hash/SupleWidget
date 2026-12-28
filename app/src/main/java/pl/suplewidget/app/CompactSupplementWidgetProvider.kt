package pl.suplewidget.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class CompactSupplementWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        AlarmScheduler.scheduleAll(context)
        for (appWidgetId in appWidgetIds) {
            WidgetUpdater.updateCompactWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdater.updateCompactWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetUpdater.ACTION_TAP_SLOT) {
            val supId = intent.getStringExtra(WidgetUpdater.EXTRA_SUPPLEMENT_ID) ?: return
            val outcome = WidgetUpdater.handleSlotTap(context, supId)
            if (outcome.didCheckIn && WidgetUpdater.shouldPlayNewYearWidgetCelebration(context)) {
                WidgetUpdater.playNewYearWidgetCelebration(context, goAsync(), outcome.completedFullDay)
            }
        }
    }
}
