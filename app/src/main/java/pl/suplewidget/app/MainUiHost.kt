package pl.suplewidget.app

import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import java.time.LocalDate

data class StockDisplayEntry(
    val parentItem: SupplementItem,
    val bundledSubId: String?,
    val label: String,
    val icon: String,
    val remaining: Int,
    val capacity: Int,
    val unit: String,
    val isLow: Boolean,
    val percent: Int
)

/**
 * Kontrakt wywołań zwrotnych przekazywany z MainActivity do wydzielonych kontrolerów
 * zakładek i okien Bottom Sheet. Wszystkie launchery registerForActivityResult oraz
 * stan cyklu życia pozostają w MainActivity (brak referencji statycznych / singletonów).
 */
internal interface MainUiHost {
    val activity: AppCompatActivity
    val repo: SupplementRepository
    val latestAvailableUpdate: ReleaseUpdateInfo?

    fun refreshAll(rebuildSettingsTab: Boolean = true)
    fun refreshVersionBadge()
    fun applyAppFestiveAtmosphere()
    fun runThemeTransition(applyChange: () -> Unit)
    fun triggerFestiveCelebrationBurst()
    fun obsidianPanelBgRes(theme: AppThemeMode = repo.getSettings().effectiveThemeMode()): Int
    fun renderWaterTrackerCard(today: LocalDate)
    fun renderSettingsTab()
    fun populateLast7RingRow(container: LinearLayout, today: LocalDate)
    fun scrollToStockPanel()

    fun ensureNotificationPermissionIfNeeded()
    fun maybePromptNotificationPermissionAfterFirstSupplement()
    fun checkForUpdatesInteractive()
    fun openExternalUrl(url: String)
    fun startBarcodeScan(onScanned: (String) -> Unit)
    fun launchExportBackup(suggestedFilename: String, onSuccess: (() -> Unit)? = null)
    fun launchImportBackup()
    fun pinWidget(providerClass: Class<*>, label: String)

    fun showSupplementEditor(existing: SupplementItem?, anchorView: android.view.View? = null)
    fun showPinWidgetsSheet(anchorView: android.view.View? = null)
    fun showWaterSettingsSheet(anchorView: android.view.View? = null, onChanged: () -> Unit = {})
    fun showBackupSheet(anchorView: android.view.View? = null)
    fun showInteractionsDialog()
    fun showCyclesManagerSheet()
    fun showWeeklySummaryDialog()
    fun showDayDetailsSheet(date: LocalDate)
    fun showAboutAppSheet(anchorView: android.view.View? = null)
    fun showAppUpdateSheet(anchorView: android.view.View? = null, onChanged: () -> Unit)
    fun showUpdateAvailableDialog(info: ReleaseUpdateInfo)
    fun showResetLearnedTimesSheet()
    fun showBundleContentsDialog(item: SupplementItem, anchorView: android.view.View? = null)
    fun showQuickStockRefillDialog(entry: StockDisplayEntry)
    fun showStreakFreezeDialog()
    fun showThemePickerSheet(anchorView: android.view.View? = null, onChanged: () -> Unit)
    fun showWidgetScaleSheet(anchorView: android.view.View? = null, onChanged: () -> Unit)
    fun showReminderModeSheet(anchorView: android.view.View? = null, onChanged: () -> Unit)
}
