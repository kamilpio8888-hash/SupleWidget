package pl.suplewidget.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class SupplementWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        AlarmScheduler.scheduleAll(context)
        for (appWidgetId in appWidgetIds) {
            WidgetUpdater.updateFullWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdater.updateFullWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            WidgetUpdater.ACTION_TAP_SLOT -> {
                val supId = intent.getStringExtra(WidgetUpdater.EXTRA_SUPPLEMENT_ID) ?: return
                val outcome = WidgetUpdater.handleSlotTap(context, supId)
                if (outcome.didCheckIn && WidgetUpdater.shouldPlayNewYearWidgetCelebration(context)) {
                    WidgetUpdater.playNewYearWidgetCelebration(context, goAsync(), outcome.completedFullDay)
                }
            }
            WidgetUpdater.ACTION_CHECK_GROUP -> {
                val blockKey = intent.getStringExtra(WidgetUpdater.EXTRA_TIME_BLOCK) ?: return
                val outcome = WidgetUpdater.handleGroupTap(context, blockKey)
                if (outcome.didCheckIn && WidgetUpdater.shouldPlayNewYearWidgetCelebration(context)) {
                    WidgetUpdater.playNewYearWidgetCelebration(context, goAsync(), outcome.completedFullDay)
                }
            }
            WidgetUpdater.ACTION_ADD_WATER -> {
                WidgetUpdater.handleWaterTap(context)
            }
            WidgetUpdater.ACTION_UNDO_LAST -> {
                WidgetUpdater.handleUndoTap(context)
            }
        }
    }
}
