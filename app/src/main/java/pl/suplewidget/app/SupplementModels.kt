package pl.suplewidget.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.LocalTime

enum class AppThemeMode(val key: String, val label: String) {
    DARK("dark", "Fluid Dark"),
    LIGHT("light", "Jasny"),
    MATERIAL_YOU("material_you", "Material You"),
    WINTER("winter", "Zimowy"),
    NEW_YEAR("new_year", "Nowy Rok"),
    CHRISTMAS("christmas", "Lampki");

    val isFestive: Boolean
        get() = this == WINTER || this == NEW_YEAR || this == CHRISTMAS

    companion object {
        fun fromKey(key: String?): AppThemeMode {
            return entries.firstOrNull { it.key == key } ?: DARK
        }
    }
}

enum class SeasonalThemeMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO(
        key = "auto",
        label = "Auto sezonowy",
        shortLabel = "Auto",
        description = "30.12–3.01: Nowy Rok • Zima (gru–lut): Mróz • Mar–Lis: Fluid Dark"
    ),
    NEW_YEAR(
        key = "new_year",
        label = "Nowy Rok (Fajerwerki)",
        shortLabel = "Nowy Rok",
        description = "Szampańsko-złota ramka, dyskretne fajerwerki i złote iskierki"
    ),
    WINTER_FROST(
        key = "winter_frost",
        label = "Zimowy mróz",
        shortLabel = "Zimowy mróz",
        description = "Nordycki szron na krawędziach, zorza polarna i śnieg bokeh"
    ),
    CLASSIC(
        key = "classic",
        label = "Fluid Dark",
        shortLabel = "Fluid Dark",
        description = "Czyste ciemne szkło bez śniegu i bez iskier"
    );

    /**
     * Wyznacza efektywny motyw sezonowy dla podanej daty (NEW_YEAR, WINTER_FROST lub CLASSIC).
     * W trybie AUTO:
     * - 30 grudnia – 3 stycznia -> NEW_YEAR
     * - pozostale dni grudnia, stycznia i lutego -> WINTER_FROST
     * - marzec – listopad -> CLASSIC
     */
    fun resolveSeasonalCategory(date: LocalDate = LocalDate.now()): SeasonalThemeMode {
        if (this != AUTO) return this
        val m = date.monthValue
        val d = date.dayOfMonth
        return when {
            (m == 12 && d >= 30) || (m == 1 && d <= 3) -> NEW_YEAR
            m == 12 || m == 1 || m == 2 -> WINTER_FROST
            else -> CLASSIC
        }
    }

    fun resolveAppTheme(
        date: LocalDate = LocalDate.now(),
        classicFallback: AppThemeMode = AppThemeMode.DARK
    ): AppThemeMode {
        return when (resolveSeasonalCategory(date)) {
            NEW_YEAR -> AppThemeMode.NEW_YEAR
            WINTER_FROST -> AppThemeMode.WINTER
            CLASSIC -> classicFallback
            AUTO -> classicFallback
        }
    }

    companion object {
        fun fromKey(key: String?): SeasonalThemeMode {
            return entries.firstOrNull { it.key == key } ?: AUTO
        }

        /**
         * Dynamiczny, jednoliniowy status trybu AUTO pokazujący obecny motyw i datę najbliższej zmiany.
         */
        fun formatAutoLiveStatus(date: LocalDate = LocalDate.now()): String {
            val m = date.monthValue
            val d = date.dayOfMonth
            return when {
                m == 12 && d < 30 -> "Teraz: Zimowy mróz • od 30.12: Nowy Rok"
                (m == 12 && d >= 30) || (m == 1 && d <= 3) -> "Teraz: Nowy Rok • od 04.01: Zimowy mróz"
                (m == 1 && d >= 4) || m == 2 -> "Teraz: Zimowy mróz • od 01.03: Fluid Dark"
                else -> "Teraz: Fluid Dark • od 01.12: Zimowy mróz"
            }
        }
    }
}

enum class WidgetScaleMode(val key: String, val label: String) {
    AUTO("auto", "Auto"),
    MEDIUM("medium", "Średni"),
    LARGE("large", "Duży");

    companion object {
        fun fromKey(key: String?): WidgetScaleMode {
            return entries.firstOrNull { it.key == key } ?: AUTO
        }
    }
}

enum class WidgetBottomBarMode(val key: String, val label: String) {
    LAST_7_DAYS("last_7_days", "Ostatnie 7 dni"),
    HYDRATION("hydration", "Nawodnienie (+250 ml)"),
    HIDDEN("hidden", "Ukryj (tryb kompaktowy)");

    companion object {
        fun fromKey(key: String?): WidgetBottomBarMode {
            if (key.isNullOrBlank()) return LAST_7_DAYS
            return entries.firstOrNull {
                it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            } ?: LAST_7_DAYS
        }
    }
}

enum class CycleMode(val key: String, val label: String) {
    NONE("none", "Brak"),
    WEEKS_ON_OFF("weeks", "ON / OFF"),
    SEASONAL("seasonal", "Sezon");

    companion object {
        fun fromKey(key: String?): CycleMode {
            return entries.firstOrNull { it.key == key } ?: NONE
        }
    }
}

data class CyclePhaseInfo(
    val isEnabled: Boolean,
    val isOnPhase: Boolean,
    val shortBadge: String,
    val detailText: String
)

enum class ReminderDeliveryMode(
    val key: String,
    val title: String,
    val shortBadge: String,
    val description: String
) {
    PUSH_AND_GLOW(
        key = "both",
        title = "🔔 Push + ✨ Podświetlenie kafelka",
        shortBadge = "Push + ✨",
        description = "Powiadomienie na pasku oraz płynący promień i pulsujące kółko „TERAZ” na widgecie i w aplikacji."
    ),
    GLOW_ONLY(
        key = "glow",
        title = "✨ Tylko podświetlenie kafelka",
        shortBadge = "Tylko ✨",
        description = "Bez powiadomień na pasku — gdy przychodzi pora, kafelek sam rozświetla krawędź i pokazuje „TERAZ”."
    ),
    PUSH_ONLY(
        key = "push",
        title = "🔔 Tylko powiadomienia push",
        shortBadge = "Tylko Push",
        description = "Klasyczne powiadomienia z przyciskami Wzięte / Za 30 min, bez świecącej obramówki na kafelku."
    ),
    OFF(
        key = "off",
        title = "🔕 Wyłączone",
        shortBadge = "Wył.",
        description = "Brak powiadomień push i brak wizualnego podświetlania kafelków."
    );

    val pushEnabled: Boolean get() = this == PUSH_AND_GLOW || this == PUSH_ONLY
    val glowEnabled: Boolean get() = this == PUSH_AND_GLOW || this == GLOW_ONLY
}

enum class AccentStyle(val key: String, val label: String) {
    EMERALD("emerald", "Szmaragd"),
    CYAN("cyan", "Cyjan"),
    AMBER("amber", "Złoto"),
    VIOLET("violet", "Indygo");

    companion object {
        fun fromKey(key: String?, fallbackIndex: Int = 0): AccentStyle {
            return entries.firstOrNull { it.key == key } ?: entries[fallbackIndex % entries.size]
        }
    }
}

enum class TimeOfDayBlock(
    val key: String,
    val label: String,
    val shortLabel: String,
    val emoji: String
) {
    MORNING("morning", "Rano", "Rano", "☀️"),
    POST_WORKOUT("post_workout", "Po treningu", "Po tren.", "💪"),
    EVENING("evening", "Wieczór", "Wieczór", "🌙");

    companion object {
        fun fromKey(key: String?): TimeOfDayBlock? {
            return entries.firstOrNull { it.key == key }
        }
    }
}

enum class ReminderSource {
    LEARNED_WEEKDAY,
    LEARNED_WEEKEND,
    LEARNED_OVERALL,
    MANUAL
}

data class ResolvedReminder(
    val doseIndex: Int,
    val habitTime: LocalTime,
    val triggerTime: LocalTime,
    val source: ReminderSource,
    val sampleCount: Int
) {
    val isLearned: Boolean get() = source != ReminderSource.MANUAL

    fun formattedHabitTime(): String = String.format("%02d:%02d", habitTime.hour, habitTime.minute)

    fun formattedTriggerTime(): String = String.format("%02d:%02d", triggerTime.hour, triggerTime.minute)
}

data class DoseLearningStatus(
    val doseIndex: Int,
    val weekdayCount: Int,
    val weekdayNeeded: Int,
    val weekdayHabit: LocalTime?,
    val weekdayTrigger: LocalTime?,
    val weekendCount: Int,
    val weekendNeeded: Int,
    val weekendHabit: LocalTime?,
    val weekendTrigger: LocalTime?
) {
    fun formatSummaryLine(showDosePrefix: Boolean): String {
        val prefix = if (showDosePrefix) "Dawka ${doseIndex + 1}: " else ""
        val wdText = if (weekdayHabit != null && weekdayTrigger != null) {
            "Pn–Pt ~${formatTime(weekdayHabit)} (alert ${formatTime(weekdayTrigger)})"
        } else {
            "Pn–Pt nauka $weekdayCount/$weekdayNeeded"
        }
        val weText = if (weekendHabit != null && weekendTrigger != null) {
            "So–Nd ~${formatTime(weekendHabit)} (alert ${formatTime(weekendTrigger)})"
        } else {
            "So–Nd nauka $weekendCount/$weekendNeeded"
        }
        return "$prefix$wdText • $weText"
    }

    private fun formatTime(t: LocalTime): String = String.format("%02d:%02d", t.hour, t.minute)
}

data class SupplementFormOption(
    val key: String,
    val label: String,
    val shortEmoji: String,
    val drawableRes: Int,
    val accent: AccentStyle
)

object SupplementIcons {
    const val FORM_TABLET = "tablet"
    const val FORM_CAPSULE = "capsule"
    const val FORM_POWDER = "powder"
    const val FORM_SOFTGEL = "softgel"
    const val FORM_DROPS = "drops"
    const val FORM_SACHET = "sachet"

    val FORM_OPTIONS = listOf(
        SupplementFormOption(FORM_TABLET, "Tabletka", "⚪", R.drawable.ic_form_tablet, AccentStyle.CYAN),
        SupplementFormOption(FORM_CAPSULE, "Kapsułka", "💊", R.drawable.ic_form_capsule, AccentStyle.EMERALD),
        SupplementFormOption(FORM_POWDER, "Proszek", "🥄", R.drawable.ic_form_powder, AccentStyle.CYAN),
        SupplementFormOption(FORM_SOFTGEL, "Żelowa", "🟡", R.drawable.ic_form_softgel, AccentStyle.AMBER),
        SupplementFormOption(FORM_DROPS, "Krople", "💧", R.drawable.ic_form_drops, AccentStyle.AMBER),
        SupplementFormOption(FORM_SACHET, "Saszetka", "📦", R.drawable.ic_form_sachet, AccentStyle.VIOLET)
    )

    fun normalizeKey(icon: String): String {
        return when (icon.trim().lowercase()) {
            FORM_TABLET, "tabletka", "tabl." -> FORM_TABLET
            FORM_CAPSULE, "kapsulka", "kapsułka", "kaps.", "💊" -> FORM_CAPSULE
            FORM_POWDER, "proszek", "⚡", "🥤" -> FORM_POWDER
            FORM_SOFTGEL, "zelowa", "żelowa", "🐟" -> FORM_SOFTGEL
            FORM_DROPS, "krople", "💧" -> FORM_DROPS
            FORM_SACHET, "saszetka", "🌙" -> FORM_SACHET
            else -> FORM_CAPSULE
        }
    }

    fun drawableForIcon(icon: String): Int {
        val norm = normalizeKey(icon)
        return FORM_OPTIONS.firstOrNull { it.key == norm }?.drawableRes ?: R.drawable.ic_form_capsule
    }

    fun accentForIcon(icon: String, index: Int): AccentStyle {
        val norm = normalizeKey(icon)
        return FORM_OPTIONS.firstOrNull { it.key == norm }?.accent
            ?: AccentStyle.entries[index % AccentStyle.entries.size]
    }

    fun shortEmojiForIcon(icon: String): String {
        val norm = normalizeKey(icon)
        return FORM_OPTIONS.firstOrNull { it.key == norm }?.shortEmoji ?: "💊"
    }
}

enum class BundledSubStatus {
    PENDING,
    TAKEN,
    SKIPPED
}

data class BundledSupplement(
    val id: String,
    val name: String,
    val doseHint: String = "",
    val unitsPerIntake: Int = 1,
    val stockEnabled: Boolean = false,
    val stockRemaining: Int = 60,
    val stockCapacity: Int = 60,
    val stockUnit: String = "kaps.",
    val barcode: String = "",
    val ingredientsNote: String = ""
) {
    fun effectiveUnitsPerIntake(): Int = unitsPerIntake.coerceIn(1, 20)

    fun displayDose(): String {
        val clean = doseHint.trim()
        if (clean.isNotBlank()) return clean
        val u = effectiveUnitsPerIntake()
        val unitClean = stockUnit.trim().ifBlank { "porcja" }
        if (unitClean.lowercase().startsWith("porcj")) {
            val form = when {
                u == 1 -> "porcja"
                u % 10 in 2..4 && u % 100 !in 12..14 -> "porcje"
                else -> "porcji"
            }
            return "$u $form"
        }
        return "$u $unitClean"
    }

    fun compactLabelWithDose(): String {
        val cleanDose = doseHint.trim()
        return if (cleanDose.isNotBlank()) {
            "$name ($cleanDose)"
        } else {
            name
        }
    }

    fun isLowStock(targetPerDay: Int, lowStockDays: Int): Boolean {
        if (!stockEnabled) return false
        val dailyNeed = targetPerDay.coerceAtLeast(1) * effectiveUnitsPerIntake()
        return stockRemaining <= dailyNeed * lowStockDays
    }

    fun stockPercent(): Int {
        val cap = maxOf(stockCapacity, stockRemaining, 1)
        return ((stockRemaining * 100.0) / cap).toInt().coerceIn(0, 100)
    }

    fun daysOfStockLeft(targetPerDay: Int): Int {
        val dailyNeed = targetPerDay.coerceAtLeast(1) * effectiveUnitsPerIntake()
        return stockRemaining / dailyNeed
    }
}

data class SupplementItem(
    val id: String,
    val name: String,
    val icon: String,
    val targetPerDay: Int = 1,
    val hints: String = "",
    val reminderTimes: String = "",
    val activeDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val timeBlocks: Set<TimeOfDayBlock> = setOf(TimeOfDayBlock.MORNING),
    val stockEnabled: Boolean = false,
    val stockRemaining: Int = 60,
    val stockCapacity: Int = 60,
    val stockUnit: String = "porcji",
    val lowStockDays: Int = 7,
    val barcode: String = "",
    val ingredientsNote: String = "",
    val bundledItems: List<BundledSupplement> = emptyList(),
    val widgetShortName: String = "",
    val cycleMode: CycleMode = CycleMode.NONE,
    val cycleOnWeeks: Int = 8,
    val cycleOffWeeks: Int = 2,
    val cycleStartDate: String = "",
    val cycleSeasonStartMonth: Int = 10,
    val cycleSeasonEndMonth: Int = 4
) {
    fun displayWidgetName(): String = widgetShortName.trim().ifBlank { name }

    fun hasBundle(): Boolean = bundledItems.isNotEmpty()

    fun isMultiItemBundle(): Boolean = bundledItems.size >= 2

    fun bundleNamesList(): String = bundledItems.joinToString(", ") { it.name }

    fun bundleDosePreview(omitMatchingTitle: String = ""): String {
        val normTitle = omitMatchingTitle.trim().lowercase()
        val parts = bundledItems.mapNotNull { sub ->
            val subNorm = sub.name.trim().lowercase()
            if (normTitle.isNotBlank() && (subNorm == normTitle || subNorm.startsWith("$normTitle "))) {
                val doseOnly = sub.doseHint.trim()
                if (doseOnly.isNotBlank()) {
                    doseOnly
                } else if (bundledItems.size == 1) {
                    sub.displayDose()
                } else {
                    null
                }
            } else {
                sub.compactLabelWithDose()
            }
        }
        return if (parts.isNotEmpty()) {
            parts.joinToString(", ")
        } else {
            bundledItems.joinToString(", ") { it.displayDose() }
        }
    }

    fun lowStockBundledItem(): BundledSupplement? {
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        return bundledItems
            .filter { it.isLowStock(dailyNeed, lowStockDays) }
            .minByOrNull { it.stockRemaining }
    }

    fun lowStockSummary(): String? {
        val lowSub = lowStockBundledItem()
        if (lowSub != null) {
            return "⚠ ${lowSub.name}: ${lowSub.stockRemaining} ${lowSub.stockUnit}"
        }
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        if (stockEnabled && stockRemaining <= dailyNeed * lowStockDays) {
            return "⚠ Zapas: $stockRemaining $stockUnit"
        }
        return null
    }

    fun lowStockBadgeText(): String? {
        val lowSub = lowStockBundledItem()
        if (lowSub != null) {
            return if (bundledItems.size <= 1) {
                "Kończy się (${lowSub.stockRemaining})"
            } else {
                "Kończy się: ${lowSub.name} (${lowSub.stockRemaining})"
            }
        }
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        if (stockEnabled && stockRemaining <= dailyNeed * lowStockDays) {
            return "Kończy się ($stockRemaining)"
        }
        return null
    }

    /**
     * Krótki, jednoliniowy wskaźnik najniższego krytycznego zapasu na kafelku widgetu
     * (np. „Zapas: 20 szt.”) — bez emoji i bez ucinanych długich nazw produktów.
     */
    fun compactWidgetLowStockLabel(): String? {
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        val candidates = mutableListOf<Pair<Int, String>>()
        if (stockEnabled && stockRemaining <= dailyNeed * lowStockDays) {
            val u = stockUnit.trim().lowercase()
            val shortU = if (u == "g" || u == "ml") u else "szt."
            candidates.add(stockRemaining.coerceAtLeast(0) to shortU)
        }
        bundledItems.forEach { sub ->
            if (sub.isLowStock(dailyNeed, lowStockDays)) {
                val u = sub.stockUnit.trim().lowercase()
                val shortU = if (u == "g" || u == "ml") u else "szt."
                candidates.add(sub.stockRemaining.coerceAtLeast(0) to shortU)
            }
        }
        val lowest = candidates.minByOrNull { it.first } ?: return null
        return "Zapas: ${lowest.first} ${lowest.second}"
    }
    fun cyclePhaseOn(date: LocalDate = LocalDate.now()): CyclePhaseInfo {
        return when (cycleMode) {
            CycleMode.NONE -> CyclePhaseInfo(
                isEnabled = false,
                isOnPhase = true,
                shortBadge = "",
                detailText = "Bez cyklu (aktywny stale)"
            )
            CycleMode.WEEKS_ON_OFF -> {
                val safeOn = cycleOnWeeks.coerceIn(1, 52)
                val safeOff = cycleOffWeeks.coerceIn(1, 26)
                val start = try {
                    if (cycleStartDate.isNotBlank()) LocalDate.parse(cycleStartDate) else date
                } catch (_: Exception) {
                    date
                }
                val diffDays = ChronoUnit.DAYS.between(start, date).toInt()
                if (diffDays < 0) {
                    CyclePhaseInfo(
                        isEnabled = true,
                        isOnPhase = true,
                        shortBadge = "🔄 Cykl od ${start.dayOfMonth}.${start.monthValue}",
                        detailText = "Cykl $safeOn tyg. ON / $safeOff tyg. OFF"
                    )
                } else {
                    val onDays = safeOn * 7
                    val offDays = safeOff * 7
                    val totalDays = onDays + offDays
                    val dayInCycle = diffDays % totalDays
                    if (dayInCycle < onDays) {
                        val weekNow = (dayInCycle / 7) + 1
                        val daysLeftOn = onDays - dayInCycle
                        CyclePhaseInfo(
                            isEnabled = true,
                            isOnPhase = true,
                            shortBadge = "🔄 Tydz. $weekNow/$safeOn ON",
                            detailText = "Faza brania: tydzień $weekNow z $safeOn (przerwa za ${PolishDateLabels.formatDays(daysLeftOn)})"
                        )
                    } else {
                        val daysLeftOff = totalDays - dayInCycle
                        CyclePhaseInfo(
                            isEnabled = true,
                            isOnPhase = false,
                            shortBadge = "⏸ Przerwa • za ${PolishDateLabels.formatDays(daysLeftOff)}",
                            detailText = "Przerwa w cyklu ($safeOn/$safeOff tyg.) • powrót za ${PolishDateLabels.formatDays(daysLeftOff)}"
                        )
                    }
                }
            }
            CycleMode.SEASONAL -> {
                val sM = cycleSeasonStartMonth.coerceIn(1, 12)
                val eM = cycleSeasonEndMonth.coerceIn(1, 12)
                val curM = date.monthValue
                val inSeason = if (sM <= eM) {
                    curM in sM..eM
                } else {
                    curM >= sM || curM <= eM
                }
                val sShort = PolishDateLabels.monthShort(sM)
                val eShort = PolishDateLabels.monthShort(eM)
                if (inSeason) {
                    CyclePhaseInfo(
                        isEnabled = true,
                        isOnPhase = true,
                        shortBadge = "📅 $sShort–$eShort",
                        detailText = "Aktywny sezonowo ($sShort–$eShort)"
                    )
                } else {
                    CyclePhaseInfo(
                        isEnabled = true,
                        isOnPhase = false,
                        shortBadge = "⏸ Poza sezonem • od $sShort",
                        detailText = "Poza sezonem ($sShort–$eShort) • nie przerywa passy"
                    )
                }
            }
        }
    }

    fun isCycleOn(date: LocalDate = LocalDate.now()): Boolean = cyclePhaseOn(date).isOnPhase

    fun isActiveOn(date: LocalDate): Boolean {
        return activeDays.contains(date.dayOfWeek.value) && isCycleOn(date)
    }

    fun orderedTimeBlocks(): List<TimeOfDayBlock> {
        val combined = mutableSetOf<TimeOfDayBlock>()
        combined.addAll(timeBlocks)

        if (bundledItems.isNotEmpty() || targetPerDay > 1) {
            combined.addAll(detectExplicitTimeBlocksInText(hints))
            bundledItems.forEach { sub ->
                combined.addAll(detectExplicitTimeBlocksInText(sub.doseHint))
                combined.addAll(detectExplicitTimeBlocksInText(sub.name))
            }
            val manualTimes = parsedReminderTimes()
            if (targetPerDay > 1 && combined.size < targetPerDay && manualTimes.size > 1) {
                manualTimes.forEach { (h, _) ->
                    when {
                        h < 12 -> combined.add(TimeOfDayBlock.MORNING)
                        h < 18 -> if (targetPerDay >= 3) {
                            combined.add(TimeOfDayBlock.POST_WORKOUT)
                        } else {
                            combined.add(TimeOfDayBlock.EVENING)
                        }
                        else -> combined.add(TimeOfDayBlock.EVENING)
                    }
                }
            }
        }

        val ordered = TimeOfDayBlock.entries.filter { combined.contains(it) }
        return if (ordered.isEmpty()) listOf(TimeOfDayBlock.MORNING) else ordered
    }

    /**
     * Ile dawek tego suplementu powinno byc zaliczonych po odhaczeniu danej pory dnia.
     */
    fun expectedCountAfterBlock(block: TimeOfDayBlock, target: Int = targetPerDay): Int {
        val ordered = orderedTimeBlocks()
        val idx = ordered.indexOf(block)
        if (idx < 0) return 0
        val safeTarget = target.coerceAtLeast(1)
        if (ordered.size == 1) return safeTarget
        val raw = (((idx + 1) * safeTarget) + (ordered.size - 1)) / ordered.size
        return raw.coerceIn(1, safeTarget)
    }

    fun expectedCountBeforeBlock(block: TimeOfDayBlock, target: Int = targetPerDay): Int {
        val ordered = orderedTimeBlocks()
        val idx = ordered.indexOf(block)
        if (idx <= 0) return 0
        return expectedCountAfterBlock(ordered[idx - 1], target)
    }

    fun isLowStock(): Boolean {
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        val selfLow = stockEnabled && stockRemaining <= dailyNeed * lowStockDays
        val subLow = bundledItems.any { it.isLowStock(dailyNeed, lowStockDays) }
        return selfLow || subLow
    }

    fun stockPercent(): Int {
        val cap = maxOf(stockCapacity, stockRemaining, 1)
        return ((stockRemaining * 100.0) / cap).toInt().coerceIn(0, 100)
    }

    fun daysOfStockLeft(): Int {
        val dailyNeed = targetPerDay.coerceAtLeast(1)
        return stockRemaining / dailyNeed
    }

    fun parsedReminderTimes(): List<Pair<Int, Int>> {
        if (reminderTimes.isBlank()) return emptyList()
        return reminderTimes.split(",")
            .map { it.trim() }
            .mapNotNull { token ->
                val parts = token.split(":")
                if (parts.size == 2) {
                    val h = parts[0].trim().toIntOrNull()
                    val m = parts[1].trim().toIntOrNull()
                    if (h != null && m != null && h in 0..23 && m in 0..59) {
                        Pair(h, m)
                    } else null
                } else null
            }
    }

    fun getDoseSubtitle(count: Int, target: Int = targetPerDay): String {
        if (bundledItems.isNotEmpty()) {
            val preview = bundleDosePreview(displayWidgetName())
            if (target <= 1) {
                return if (count >= 1) {
                    "Komplet (${bundledItems.size} skł.) ✓"
                } else {
                    preview
                }
            }
            if (count >= target) {
                return "Komplet $target/$target (${bundledItems.size} skł.) ✓"
            }
            return "Dawka ${count + 1}/$target • $preview"
        }

        val labels = hints.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (target <= 1) {
            return labels.firstOrNull() ?: if (count >= 1) "Zaliczone ✓" else "1 porcja"
        }
        if (count >= target) {
            return "Komplet $target/$target ✓"
        }
        return when {
            labels.size >= 2 && count < labels.size -> "Nast.: ${labels[count]}"
            labels.size >= 2 -> "Dawka ${count + 1}/$target • ${labels.last()}"
            labels.size == 1 -> "Dawka ${count + 1}/$target • ${labels[0]}"
            else -> "Dawka ${count + 1} z $target"
        }
    }

    /**
     * Zwarta druga linijka na kafelku widgetu: licznik dawek, porcja i pora dnia
     * (np. "0/1 • 5 g • Po treningu"), bez ucietych dlugich nazw marek/produktow.
     */
    fun getWidgetWorkingSubtitle(count: Int, target: Int = targetPerDay): String {
        val safeTarget = target.coerceAtLeast(1)
        val safeCount = count.coerceIn(0, safeTarget)
        val countPart = if (safeCount >= safeTarget) "$safeCount/$safeTarget ✓" else "$safeCount/$safeTarget"
        val blocks = orderedTimeBlocks()
        val blockIdx = if (safeCount >= safeTarget) blocks.lastIndex else safeCount.coerceAtMost(blocks.lastIndex)
        val block = blocks[blockIdx]

        val dosePart = extractConciseDosePortion(safeCount, safeTarget)
        val fullParts = listOfNotNull(countPart, dosePart, block.label)
        val fullText = fullParts.joinToString(" • ")
        if (fullText.length <= 28) return fullText

        return listOfNotNull(countPart, dosePart, block.shortLabel).joinToString(" • ")
    }

    private fun extractConciseDosePortion(count: Int, target: Int): String? {
        if (bundledItems.isNotEmpty()) {
            return if (bundledItems.size == 1) {
                val sub = bundledItems.first()
                val rawDose = sub.doseHint.trim()
                val explicitSub = extractExplicitDoseToken(rawDose)
                val explicitSubIsGenericPortion = explicitSub?.lowercase()?.contains("porcj") == true
                val explicitParent = extractExplicitDoseToken(hints)
                val explicitParentIsSpecific = explicitParent != null && !explicitParent.lowercase().contains("porcj")
                when {
                    explicitSub != null && !explicitSubIsGenericPortion -> explicitSub
                    explicitParentIsSpecific -> explicitParent
                    explicitSub != null -> explicitSub
                    else -> normalizeShortDoseLabel(rawDose)
                        ?: formatUnitsWithUnit(sub.effectiveUnitsPerIntake(), sub.stockUnit)
                }
            } else {
                "${bundledItems.size} skł."
            }
        }

        val rawHints = hints.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawHints.isEmpty()) return null

        val idx = count.coerceAtMost((target - 1).coerceAtLeast(0)).coerceAtMost(rawHints.lastIndex)
        val rawForDose = rawHints[idx]

        // 1. Preferuj konkretna dawke/gramature (np. "5 g", "2000 IU", "400 mg", "2 kaps.")
        extractExplicitDoseToken(rawForDose)?.let { return it }

        val timeWords = setOf(
            "rano", "śniadanie", "sniadanie", "do śniadania", "do sniadania",
            "po treningu", "po tren.", "po tren", "trening",
            "wieczór", "wieczor", "wieczorem", "na noc", "przed snem",
            "dziennie", "porcja"
        )
        val tokens = rawForDose.split("•", "|", "/")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !timeWords.contains(it.lowercase()) }
        val candidate = tokens.firstOrNull { it.any(Char::isDigit) && it.length <= 16 }
            ?: tokens.firstOrNull { it.length <= 14 }
            ?: return null
        return normalizeShortDoseLabel(candidate) ?: candidate
    }

    private fun extractExplicitDoseToken(raw: String): String? {
        if (raw.isBlank()) return null
        // Najpierw gramatura / moc / objetosc (np. "5 g", "2000 IU", "400 mg", "10 ml")
        val potencyRegex = Regex(
            """\b(\d+(?:[.,]\d+)?(?:\s*[-–]\s*\d+(?:[.,]\d+)?)?)\s*(mg|mcg|µg|ug|iu|j\.m\.|g|ml)\b""",
            RegexOption.IGNORE_CASE
        )
        potencyRegex.find(raw)?.let { m ->
            val num = m.groupValues[1].replace(" ", "")
            val unitRaw = m.groupValues[2]
            val unitNorm = when (unitRaw.lowercase()) {
                "iu" -> "IU"
                else -> unitRaw.lowercase()
            }
            return "$num $unitNorm"
        }

        // Nastepnie konkretne sztuki / kapsulki / tabletki / miarki
        val countUnitRegex = Regex(
            """\b(\d+(?:[.,]\d+)?(?:\s*[-–]\s*\d+(?:[.,]\d+)?)?)\s*(kaps\.?|kapsułk\w*|kapsulk\w*|tabl\.?|tabletk\w*|szt\.?|kropl\w*|miark\w*|sasz\.?|saszetk\w*)\b""",
            RegexOption.IGNORE_CASE
        )
        countUnitRegex.find(raw)?.let { m ->
            val num = m.groupValues[1].replace(" ", "")
            val u = m.groupValues[2].lowercase()
            val shortUnit = when {
                u.startsWith("kaps") -> "kaps."
                u.startsWith("tabl") -> "tabl."
                u.startsWith("szt") -> "szt."
                u.startsWith("sasz") -> "sasz."
                u.startsWith("miark") -> "miarka"
                u.startsWith("kropl") -> "kropl."
                else -> u
            }
            return "$num $shortUnit"
        }

        // Ostatecznie jawna liczba porcji (np. "1 porcja (dziennie)" -> "1 porcja")
        val portionRegex = Regex("""\b(\d+)\s*porcj\w*\b""", RegexOption.IGNORE_CASE)
        portionRegex.find(raw)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            return formatUnitsWithUnit(n, "porcja")
        }
        return null
    }

    private fun normalizeShortDoseLabel(raw: String): String? {
        val clean = raw.trim()
        if (clean.isBlank()) return null
        val portionMatch = Regex("""^(\d+)\s*porcj\w*$""", RegexOption.IGNORE_CASE).matchEntire(clean)
        if (portionMatch != null) {
            val n = portionMatch.groupValues[1].toIntOrNull() ?: 1
            return formatUnitsWithUnit(n, "porcja")
        }
        return clean.takeIf { it.length <= 14 }
    }

    private fun formatUnitsWithUnit(units: Int, unit: String): String {
        val n = units.coerceAtLeast(1)
        val u = unit.trim().ifBlank { "porcja" }
        val uLow = u.lowercase()
        if (uLow.startsWith("porcj")) {
            val form = when {
                n == 1 -> "porcja"
                n % 10 in 2..4 && n % 100 !in 12..14 -> "porcje"
                else -> "porcji"
            }
            return "$n $form"
        }
        return "$n $u"
    }

    fun getDoseLabelForIndex(doseIndex: Int): String {
        val labels = hints.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return when {
            doseIndex < labels.size -> labels[doseIndex]
            labels.isNotEmpty() -> labels.last()
            bundledItems.isNotEmpty() -> bundledItems.joinToString(" • ") { "${it.name}: ${it.displayDose()}" }
            targetPerDay > 1 -> "Dawka ${doseIndex + 1}/$targetPerDay"
            else -> "Dzienna porcja"
        }
    }

    companion object {
        private val MORNING_TEXT_REGEX = Regex("""(?i)\b(?:rano|porann\w*|śniad\w*|sniad\w*)\b""")
        private val POST_WORKOUT_TEXT_REGEX = Regex("""(?i)\b(?:po\s+trening\w*|po\s+tren\.?|przed\s+trening\w*|okołotrening\w*|okolotrening\w*)(?=\s|$|[•,/);-])""")
        private val EVENING_TEXT_REGEX = Regex("""(?i)\b(?:wiecz[oó]r\w*|na\s+noc|przed\s+snem|do\s+kolacji|kolacj\w*)\b""")

        /**
         * Wykrywa jawne wzmianki o porach dnia (Rano / Po treningu / Wieczór) w opisach składników
         * i dawek pakietu, używając bezpiecznych granic słów.
         */
        fun detectExplicitTimeBlocksInText(raw: String): Set<TimeOfDayBlock> {
            if (raw.isBlank()) return emptySet()
            val found = mutableSetOf<TimeOfDayBlock>()
            if (MORNING_TEXT_REGEX.containsMatchIn(raw)) {
                found.add(TimeOfDayBlock.MORNING)
            }
            if (POST_WORKOUT_TEXT_REGEX.containsMatchIn(raw)) {
                found.add(TimeOfDayBlock.POST_WORKOUT)
            }
            if (EVENING_TEXT_REGEX.containsMatchIn(raw)) {
                found.add(TimeOfDayBlock.EVENING)
            }
            return found
        }

        fun inferDefaultTimeBlocks(
            id: String,
            name: String,
            icon: String,
            targetPerDay: Int,
            hints: String,
            reminderTimes: String
        ): Set<TimeOfDayBlock> {
            val result = mutableSetOf<TimeOfDayBlock>()

            // 1. Z godzin przypomnien
            if (reminderTimes.isNotBlank()) {
                reminderTimes.split(",").map { it.trim() }.forEach { token ->
                    val h = token.split(":").firstOrNull()?.trim()?.toIntOrNull()
                    if (h != null && h in 0..23) {
                        when {
                            h < 12 -> result.add(TimeOfDayBlock.MORNING)
                            h < 19 -> result.add(TimeOfDayBlock.POST_WORKOUT)
                            else -> result.add(TimeOfDayBlock.EVENING)
                        }
                    }
                }
            }

            // 2. Z opisow / nazwy / ikony
            val combined = "$name $hints".lowercase()
            if (combined.contains("rano") || combined.contains("śniad") || combined.contains("sniad")) {
                result.add(TimeOfDayBlock.MORNING)
            }
            if (combined.contains("trening") || combined.contains("później") || combined.contains("pozniej") || id == "creatine" || combined.contains("kreatyn")) {
                if (result.isEmpty() || combined.contains("trening")) {
                    result.add(TimeOfDayBlock.POST_WORKOUT)
                }
            }
            if (combined.contains("wiecz") || combined.contains("noc") || combined.contains("snem") || icon.trim() == "🌙") {
                result.add(TimeOfDayBlock.EVENING)
            }

            if (result.isEmpty()) {
                result.add(
                    when {
                        icon.trim() == "🌙" -> TimeOfDayBlock.EVENING
                        icon.trim() == "⚡" -> TimeOfDayBlock.POST_WORKOUT
                        else -> TimeOfDayBlock.MORNING
                    }
                )
            }

            // Jesli suplement ma >= 2 dawki dziennie, a wykryto tylko 1 pore, rozdziel go naturalnie
            if (targetPerDay >= 2 && result.size == 1) {
                if (result.contains(TimeOfDayBlock.MORNING)) {
                    result.add(TimeOfDayBlock.EVENING)
                } else {
                    result.add(TimeOfDayBlock.MORNING)
                }
            }

            return result
        }
    }
}

data class TimeBlockStatus(
    val block: TimeOfDayBlock,
    val items: List<SupplementItem>,
    val doneCount: Int,
    val totalCount: Int
) {
    val isCompleted: Boolean get() = totalCount > 0 && doneCount >= totalCount
}

data class DaySummary(
    val date: LocalDate,
    val dayShort: String,
    val completedDoses: Int,
    val requiredDoses: Int,
    val isDayOff: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean,
    val isFrozen: Boolean = false,
    val isBeforeHistoryStart: Boolean = false
) {
    val isFull: Boolean get() = !isDayOff && requiredDoses > 0 && completedDoses >= requiredDoses
    val isPartial: Boolean get() = !isDayOff && !isFrozen && completedDoses > 0 && completedDoses < requiredDoses
}

data class WidgetUndoItemSnapshot(
    val supplementId: String,
    val prevCount: Int,
    val afterCount: Int,
    val prevTimeLabels: Map<Int, String> = emptyMap(),
    val prevSampleMinutes: Map<Int, Int> = emptyMap(),
    val prevParentStock: Int? = null,
    val afterParentStock: Int? = null,
    val prevBundledStocks: Map<String, Int> = emptyMap(),
    val afterBundledStocks: Map<String, Int> = emptyMap()
)

data class WidgetUndoSnapshot(
    val type: String,
    val dateStr: String,
    val shortTitle: String,
    val expiresAtMillis: Long,
    val items: List<WidgetUndoItemSnapshot> = emptyList(),
    val prevWaterMl: Int = 0,
    val afterWaterMl: Int = 0
)

data class WeeklySummaryReport(
    val regularityPercent: Int,
    val fullDaysCount: Int,
    val activeDaysCount: Int,
    val frozenDaysCount: Int,
    val currentStreak: Int,
    val mostMissedName: String?,
    val mostMissedCount: Int,
    val totalCompletedDoses: Int,
    val totalRequiredDoses: Int,
    val avgWaterMl: Int = 0
)

data class WidgetSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val opacityPercent: Int = 85,
    val hapticsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val smartRemindersEnabled: Boolean = true,
    val groupCheckInEnabled: Boolean = true,
    val interactionHintsEnabled: Boolean = true,
    val festiveAnimationsEnabled: Boolean = true,
    val widgetScaleMode: WidgetScaleMode = WidgetScaleMode.AUTO,
    val autoSeasonalThemeEnabled: Boolean = true,
    val seasonalThemeMode: SeasonalThemeMode = SeasonalThemeMode.AUTO,
    val weeklySummaryEnabled: Boolean = true,
    val waterTrackerEnabled: Boolean = true,
    val waterDailyGoalMl: Int = 2500,
    val waterStepMl: Int = 250,
    val visualDueHighlightEnabled: Boolean = true,
    val visualDueOnlyKnownTimeEnabled: Boolean = true,
    val experimentalLiquidGlassEnabled: Boolean = false,
    val widgetBorderless: Boolean = true,
    val widgetDynamicColorsEnabled: Boolean = false,
    val widgetBottomBarMode: WidgetBottomBarMode = WidgetBottomBarMode.LAST_7_DAYS
) {
    val reminderDeliveryMode: ReminderDeliveryMode
        get() = when {
            notificationsEnabled && visualDueHighlightEnabled -> ReminderDeliveryMode.PUSH_AND_GLOW
            !notificationsEnabled && visualDueHighlightEnabled -> ReminderDeliveryMode.GLOW_ONLY
            notificationsEnabled && !visualDueHighlightEnabled -> ReminderDeliveryMode.PUSH_ONLY
            else -> ReminderDeliveryMode.OFF
        }

    fun baseNonFestiveTheme(): AppThemeMode {
        return if (themeMode.isFestive) AppThemeMode.DARK else themeMode
    }

    fun effectiveThemeMode(date: LocalDate = LocalDate.now()): AppThemeMode {
        return when (seasonalThemeMode) {
            SeasonalThemeMode.AUTO -> seasonalThemeMode.resolveAppTheme(date, baseNonFestiveTheme())
            SeasonalThemeMode.NEW_YEAR -> AppThemeMode.NEW_YEAR
            SeasonalThemeMode.WINTER_FROST -> AppThemeMode.WINTER
            SeasonalThemeMode.CLASSIC -> {
                if (themeMode == AppThemeMode.CHRISTMAS) AppThemeMode.CHRISTMAS else baseNonFestiveTheme()
            }
        }
    }

    /**
     * Motyw kolorystyczny dla widgetów 4×2 i 4×1:
     * - na Androidzie 12+ (API 31+) przełącznik „Dopasuj do tapety (Material You)” włącza Dynamic Color,
     * - na starszych wersjach Androida bezpiecznie korzysta z wybranego motywu AppUiPalette.
     */
    fun effectiveWidgetThemeMode(
        date: LocalDate = LocalDate.now(),
        sdkInt: Int = android.os.Build.VERSION.SDK_INT
    ): AppThemeMode {
        val base = effectiveThemeMode(date)
        return if (sdkInt >= android.os.Build.VERSION_CODES.S) {
            if (widgetDynamicColorsEnabled || base == AppThemeMode.MATERIAL_YOU) {
                AppThemeMode.MATERIAL_YOU
            } else {
                base
            }
        } else {
            if (base == AppThemeMode.MATERIAL_YOU) AppThemeMode.DARK else base
        }
    }

    fun isWidgetDynamicColorChecked(
        date: LocalDate = LocalDate.now(),
        sdkInt: Int = android.os.Build.VERSION.SDK_INT
    ): Boolean {
        if (sdkInt < android.os.Build.VERSION_CODES.S) return false
        return widgetDynamicColorsEnabled || effectiveThemeMode(date) == AppThemeMode.MATERIAL_YOU
    }

    fun formatThemeEntrySummary(date: LocalDate = LocalDate.now()): String {
        val activeName = when (effectiveThemeMode(date)) {
            AppThemeMode.WINTER -> "Zimowy mróz"
            AppThemeMode.NEW_YEAR -> "Nowy Rok"
            AppThemeMode.CHRISTMAS -> "Lampki"
            AppThemeMode.DARK -> AppThemeMode.DARK.label
            AppThemeMode.LIGHT -> AppThemeMode.LIGHT.label
            AppThemeMode.MATERIAL_YOU -> AppThemeMode.MATERIAL_YOU.label
        }
        return if (seasonalThemeMode == SeasonalThemeMode.AUTO) {
            "Teraz: $activeName"
        } else {
            activeName
        }
    }

    fun withAutoSeasonalEnabled(enabled: Boolean, date: LocalDate = LocalDate.now()): WidgetSettings {
        if (enabled) {
            return copy(
                themeMode = baseNonFestiveTheme(),
                seasonalThemeMode = SeasonalThemeMode.AUTO,
                autoSeasonalThemeEnabled = true
            )
        }
        return withManualThemeSelection(effectiveThemeMode(date))
    }

    fun withManualThemeSelection(mode: AppThemeMode): WidgetSettings {
        val mappedSeasonal = when (mode) {
            AppThemeMode.NEW_YEAR -> SeasonalThemeMode.NEW_YEAR
            AppThemeMode.WINTER -> SeasonalThemeMode.WINTER_FROST
            else -> SeasonalThemeMode.CLASSIC
        }
        return copy(
            themeMode = mode,
            seasonalThemeMode = mappedSeasonal,
            autoSeasonalThemeEnabled = false
        )
    }

    fun seasonalPhaseDescription(date: LocalDate = LocalDate.now()): String {
        val active = effectiveThemeMode(date)
        return when (seasonalThemeMode) {
            SeasonalThemeMode.AUTO -> SeasonalThemeMode.formatAutoLiveStatus(date)
            SeasonalThemeMode.NEW_YEAR ->
                "Wybrano ręcznie: Nowy Rok (Fajerwerki) — szampańsko-złota ramka i płynne fajerwerki."
            SeasonalThemeMode.WINTER_FROST ->
                "Wybrano ręcznie: Zimowy mróz — nordycki szron i subtelna zorza polarna."
            SeasonalThemeMode.CLASSIC ->
                "Wybrano ręcznie: ${active.label} — czyste szkło bez automatycznych efektów sezonowych."
        }
    }
}

object PolishDateLabels {
    fun dayShort(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "Pn"
        DayOfWeek.TUESDAY -> "Wt"
        DayOfWeek.WEDNESDAY -> "Śr"
        DayOfWeek.THURSDAY -> "Cz"
        DayOfWeek.FRIDAY -> "Pt"
        DayOfWeek.SATURDAY -> "So"
        DayOfWeek.SUNDAY -> "Nd"
    }

    fun monthName(month: Int): String = when (month) {
        1 -> "Styczeń"
        2 -> "Luty"
        3 -> "Marzec"
        4 -> "Kwiecień"
        5 -> "Maj"
        6 -> "Czerwiec"
        7 -> "Lipiec"
        8 -> "Sierpień"
        9 -> "Wrzesień"
        10 -> "Październik"
        11 -> "Listopad"
        12 -> "Grudzień"
        else -> ""
    }

    fun monthShort(month: Int): String = when (month) {
        1 -> "Sty"
        2 -> "Lut"
        3 -> "Mar"
        4 -> "Kwi"
        5 -> "Maj"
        6 -> "Cze"
        7 -> "Lip"
        8 -> "Sie"
        9 -> "Wrz"
        10 -> "Paź"
        11 -> "Lis"
        12 -> "Gru"
        else -> ""
    }

    fun formatDays(days: Int): String = if (days == 1) "1 dzień" else "$days dni"
}

data class StarterTemplate(
    val id: String,
    val emoji: String,
    val title: String,
    val summary: String,
    val items: List<SupplementItem>
)

object StarterTemplates {
    val ALL: List<StarterTemplate> = listOf(
        StarterTemplate(
            id = "health_base",
            emoji = "🛡️",
            title = "Podstawa zdrowotna",
            summary = "Witamina D3 2000 IU (Rano) • Magnez (Wieczór) • Omega-3 (Do posiłku)",
            items = listOf(
                SupplementItem(
                    id = "tpl_d3",
                    name = "Witamina D3",
                    icon = SupplementIcons.FORM_SOFTGEL,
                    targetPerDay = 1,
                    hints = "2000 IU • Rano",
                    reminderTimes = "08:30",
                    timeBlocks = setOf(TimeOfDayBlock.MORNING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Witamina D3 2000 IU (50 mcg)"
                ),
                SupplementItem(
                    id = "tpl_magnesium",
                    name = "Magnez",
                    icon = SupplementIcons.FORM_CAPSULE,
                    targetPerDay = 1,
                    hints = "1 porcja • Wieczór",
                    reminderTimes = "21:00",
                    timeBlocks = setOf(TimeOfDayBlock.EVENING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Magnez 200 mg"
                ),
                SupplementItem(
                    id = "tpl_omega3",
                    name = "Omega-3",
                    icon = SupplementIcons.FORM_SOFTGEL,
                    targetPerDay = 1,
                    hints = "1 kaps. • Do posiłku",
                    reminderTimes = "13:00",
                    timeBlocks = setOf(TimeOfDayBlock.MORNING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Omega-3 EPA/DHA 1000 mg"
                )
            )
        ),
        StarterTemplate(
            id = "training_pack",
            emoji = "💪",
            title = "Zestaw treningowy",
            summary = "Kreatyna 5 g (Po treningu) • Witaminy (Rano) • Elektrolity/Magnez (Wieczór)",
            items = listOf(
                SupplementItem(
                    id = "tpl_creatine",
                    name = "Kreatyna",
                    icon = SupplementIcons.FORM_POWDER,
                    targetPerDay = 1,
                    hints = "5 g • Po treningu",
                    reminderTimes = "17:00",
                    timeBlocks = setOf(TimeOfDayBlock.POST_WORKOUT),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "porcji",
                    ingredientsNote = "Monohydrat kreatyny 5 g"
                ),
                SupplementItem(
                    id = "tpl_vitamins",
                    name = "Witaminy",
                    icon = SupplementIcons.FORM_CAPSULE,
                    targetPerDay = 1,
                    hints = "1 porcja • Rano",
                    reminderTimes = "08:30",
                    timeBlocks = setOf(TimeOfDayBlock.MORNING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Kompleks witamin i minerałów"
                ),
                SupplementItem(
                    id = "tpl_electrolytes",
                    name = "Elektrolity / Magnez",
                    icon = SupplementIcons.FORM_SACHET,
                    targetPerDay = 1,
                    hints = "1 porcja • Wieczór",
                    reminderTimes = "21:00",
                    timeBlocks = setOf(TimeOfDayBlock.EVENING),
                    stockEnabled = false,
                    stockRemaining = 30,
                    stockCapacity = 30,
                    stockUnit = "porcji",
                    ingredientsNote = "Elektrolity, magnez, potas"
                )
            )
        ),
        StarterTemplate(
            id = "sleep_recovery",
            emoji = "🌙",
            title = "Spokojny sen i regeneracja",
            summary = "Magnez (Wieczór) • Ashwagandha (Wieczór)",
            items = listOf(
                SupplementItem(
                    id = "tpl_sleep_magnesium",
                    name = "Magnez",
                    icon = SupplementIcons.FORM_CAPSULE,
                    targetPerDay = 1,
                    hints = "1 porcja • Wieczór",
                    reminderTimes = "21:00",
                    timeBlocks = setOf(TimeOfDayBlock.EVENING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Magnez 200 mg"
                ),
                SupplementItem(
                    id = "tpl_ashwagandha",
                    name = "Ashwagandha",
                    icon = SupplementIcons.FORM_CAPSULE,
                    targetPerDay = 1,
                    hints = "1 kaps. • Wieczór",
                    reminderTimes = "21:30",
                    timeBlocks = setOf(TimeOfDayBlock.EVENING),
                    stockEnabled = false,
                    stockRemaining = 60,
                    stockCapacity = 60,
                    stockUnit = "kaps.",
                    ingredientsNote = "Ashwagandha ekstrakt"
                )
            )
        )
    )
}

/**
 * Zwraca czysta nazwe produktu na liscie zapasow (bez dopisywania nazwy grupy w nawiasie,
 * aby pelne nazwy produktow nie byly niepotrzebnie ucinane).
 */
fun formatStockEntryLabel(itemName: String, groupName: String? = null): String {
    return itemName.trim()
}
