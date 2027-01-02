package pl.suplewidget.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class SupplementRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    init {
        migrateLearningProfilesIfNeeded()
    }

    fun getSupplements(): List<SupplementItem> {
        val raw = prefs.getString(KEY_SUPPLEMENTS_JSON, null)
        if (raw == null) {
            if (hasLegacyV1Data()) {
                val defaults = createMigratedDefaults()
                saveSupplements(defaults)
                return defaults
            }
            return emptyList()
        }
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SupplementItem>()
            for (i in 0 until arr.length()) {
                list.add(parseSupplement(arr.getJSONObject(i)))
            }
            list.take(MAX_SUPPLEMENTS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun hasLegacyV1Data(): Boolean {
        return prefs.contains("hint_vitamins") ||
            prefs.contains("hint_creatine") ||
            prefs.contains("target_vitamins") ||
            prefs.contains("target_creatine") ||
            prefs.all.keys.any {
                it.startsWith("dose_") || it.startsWith("vitamins_taken_") || it.startsWith("creatine_taken_")
            }
    }

    fun applyStarterTemplate(template: StarterTemplate): List<SupplementItem> {
        val stamp = System.currentTimeMillis()
        val seeded = template.items.mapIndexed { idx, tpl ->
            tpl.copy(id = "${tpl.id}_${stamp}_$idx")
        }.take(MAX_SUPPLEMENTS)
        saveSupplements(seeded)
        return seeded
    }

    fun getSupplementById(id: String): SupplementItem? {
        return getSupplements().firstOrNull { it.id == id }
    }

    fun getActiveSupplements(date: LocalDate = LocalDate.now()): List<SupplementItem> {
        return getSupplements().filter { it.isActiveOn(date) }
    }

    /**
     * Pierwsze 4 kafelki (nad linia podzialu w aplikacji) trafiaja na widget na pulpicie.
     */
    fun getWidgetSupplements(date: LocalDate = LocalDate.now()): List<SupplementItem> {
        val topActive = getSupplements().take(WIDGET_MAX_SLOTS).filter { it.isActiveOn(date) }
        return if (topActive.isNotEmpty()) topActive else getActiveSupplements(date).take(WIDGET_MAX_SLOTS)
    }

    fun saveSupplements(items: List<SupplementItem>) {
        val safeItems = items.take(MAX_SUPPLEMENTS)
        val arr = JSONArray()
        safeItems.forEach { arr.put(serializeSupplement(it)) }
        prefs.edit().putString(KEY_SUPPLEMENTS_JSON, arr.toString()).apply()
    }

    fun upsertSupplement(item: SupplementItem) {
        val current = getSupplements().toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            current[idx] = item
        } else if (current.size < MAX_SUPPLEMENTS) {
            current.add(item)
        }
        saveSupplements(current)
        if (item.barcode.isNotBlank()) {
            saveBarcodeToLocalCache(item)
        }
        item.bundledItems.forEach { sub ->
            if (sub.barcode.isNotBlank()) {
                saveBundledBarcodeToLocalCache(sub, item.orderedTimeBlocks())
            }
        }
    }

    private fun saveBundledBarcodeToLocalCache(sub: BundledSupplement, blocks: List<TimeOfDayBlock>) {
        val code = BarcodeProductLookup.normalizeBarcode(sub.barcode)
        if (code.length < 6) return
        val cacheRoot = try {
            JSONObject(prefs.getString(KEY_BARCODE_CACHE, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val blocksArr = JSONArray()
        blocks.forEach { blocksArr.put(it.key) }
        val entry = JSONObject().apply {
            put("name", sub.name)
            put("icon", BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit))
            put("hints", sub.doseHint)
            put("unitsPerIntake", sub.effectiveUnitsPerIntake())
            put("timeBlocks", blocksArr)
            put("stockCapacity", sub.stockCapacity)
            put("stockUnit", sub.stockUnit)
            put("ingredientsNote", sub.ingredientsNote)
        }
        cacheRoot.put(code, entry)
        prefs.edit().putString(KEY_BARCODE_CACHE, cacheRoot.toString()).apply()
    }

    fun saveBarcodeToLocalCache(item: SupplementItem) {
        val code = BarcodeProductLookup.normalizeBarcode(item.barcode)
        if (code.length < 6) return
        val cacheRoot = try {
            JSONObject(prefs.getString(KEY_BARCODE_CACHE, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val blocksArr = JSONArray()
        item.orderedTimeBlocks().forEach { blocksArr.put(it.key) }
        val entry = JSONObject().apply {
            put("name", item.name)
            put("icon", item.icon)
            put("hints", item.hints)
            put("timeBlocks", blocksArr)
            put("stockCapacity", item.stockCapacity)
            put("stockUnit", item.stockUnit)
            put("ingredientsNote", item.ingredientsNote)
        }
        cacheRoot.put(code, entry)
        prefs.edit().putString(KEY_BARCODE_CACHE, cacheRoot.toString()).apply()
    }

    fun findCachedBarcode(rawCode: String): ScannedSupplementDraft? {
        val code = BarcodeProductLookup.normalizeBarcode(rawCode)
        if (code.length < 6) return null

        // 1. Sprawdz aktualnie zapisane suplementy
        val existing = getSupplements().firstOrNull {
            it.barcode.isNotBlank() && BarcodeProductLookup.normalizeBarcode(it.barcode) == code
        }
        if (existing != null) {
            return ScannedSupplementDraft(
                barcode = code,
                displayName = existing.name,
                brand = "",
                icon = existing.icon,
                suggestedHint = existing.hints,
                suggestedTimeBlocks = existing.orderedTimeBlocks().toSet(),
                stockCapacity = if (existing.stockEnabled) existing.stockCapacity else null,
                stockUnit = existing.stockUnit,
                ingredientsNote = existing.ingredientsNote,
                sourceName = "Twoja pamięć kodów"
            )
        }

        // 1b. Sprawdz podpiete suplementy wewnatrz zestawow
        for (parent in getSupplements()) {
            val sub = parent.bundledItems.firstOrNull {
                it.barcode.isNotBlank() && BarcodeProductLookup.normalizeBarcode(it.barcode) == code
            }
            if (sub != null) {
                return ScannedSupplementDraft(
                    barcode = code,
                    displayName = sub.name,
                    brand = "",
                    icon = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit),
                    suggestedHint = sub.doseHint,
                    suggestedTimeBlocks = parent.orderedTimeBlocks().toSet(),
                    stockCapacity = if (sub.stockEnabled) sub.stockCapacity else null,
                    stockUnit = sub.stockUnit,
                    ingredientsNote = sub.ingredientsNote,
                    sourceName = "Twoja pamięć kodów",
                    recommendedDose = sub.displayDose(),
                    unitsPerIntake = sub.effectiveUnitsPerIntake(),
                    doseConfirmedFromSource = sub.doseHint.isNotBlank(),
                    doseNote = "Z Twojej zapisanej pamięci kodów"
                )
            }
        }

        // 2. Sprawdz trwala lokalna pamiec kodow
        return try {
            val cacheRoot = JSONObject(prefs.getString(KEY_BARCODE_CACHE, "{}") ?: "{}")
            val entry = cacheRoot.optJSONObject(code) ?: return null
            val blocksSet = mutableSetOf<TimeOfDayBlock>()
            val blocksArr = entry.optJSONArray("timeBlocks")
            if (blocksArr != null) {
                for (i in 0 until blocksArr.length()) {
                    TimeOfDayBlock.fromKey(blocksArr.optString(i))?.let { blocksSet.add(it) }
                }
            }
            if (blocksSet.isEmpty()) blocksSet.add(TimeOfDayBlock.MORNING)
            val cap = entry.optInt("stockCapacity", 0)
            ScannedSupplementDraft(
                barcode = code,
                displayName = entry.optString("name", "Suplement"),
                brand = "",
                icon = entry.optString("icon", "💊"),
                suggestedHint = entry.optString("hints", ""),
                suggestedTimeBlocks = blocksSet,
                stockCapacity = if (cap > 0) cap else null,
                stockUnit = entry.optString("stockUnit", "porcji"),
                ingredientsNote = entry.optString("ingredientsNote", ""),
                sourceName = "Twoja pamięć kodów",
                recommendedDose = entry.optString("hints", ""),
                unitsPerIntake = entry.optInt("unitsPerIntake", 1).coerceIn(1, 20),
                doseConfirmedFromSource = entry.optString("hints", "").isNotBlank(),
                doseNote = "Z Twojej zapisanej pamięci kodów"
            )
        } catch (_: Exception) {
            null
        }
    }

    fun moveSupplementToIndex(id: String, targetIndex: Int): Boolean {
        val current = getSupplements().toMutableList()
        val fromIdx = current.indexOfFirst { it.id == id }
        if (fromIdx < 0) return false
        val safeTarget = targetIndex.coerceIn(0, current.lastIndex)
        if (fromIdx == safeTarget) return false
        val moved = current.removeAt(fromIdx)
        current.add(safeTarget, moved)
        saveSupplements(current)
        return true
    }

    fun refillStock(supplementId: String, bundledId: String?, addToCurrent: Boolean): Boolean {
        val item = getSupplementById(supplementId) ?: return false
        if (bundledId == null) {
            if (!item.stockEnabled) return false
            val packSize = item.stockCapacity.coerceAtLeast(1)
            val newRem = if (addToCurrent) item.stockRemaining + packSize else packSize
            upsertSupplement(item.copy(stockRemaining = newRem))
            return true
        } else {
            var changed = false
            val updatedBundled = item.bundledItems.map { sub ->
                if (sub.id == bundledId && sub.stockEnabled) {
                    changed = true
                    val packSize = sub.stockCapacity.coerceAtLeast(1)
                    val newRem = if (addToCurrent) sub.stockRemaining + packSize else packSize
                    sub.copy(stockRemaining = newRem)
                } else {
                    sub
                }
            }
            if (changed) {
                upsertSupplement(item.copy(bundledItems = updatedBundled))
            }
            return changed
        }
    }

    fun deleteSupplement(id: String): Boolean {
        val current = getSupplements().toMutableList()
        if (current.isEmpty()) return false
        val removed = current.removeAll { it.id == id }
        if (removed) {
            saveSupplements(current)
            clearLearnedTimes(id)
            if (getActivePendingResetSupplementId() == id) {
                clearPendingWidgetReset()
            }
            val activeUndo = getActiveWidgetUndoSnapshot()
            if (activeUndo != null && activeUndo.items.any { it.supplementId == id }) {
                clearWidgetUndoSnapshot()
            }
        }
        return removed
    }

    private fun createMigratedDefaults(): List<SupplementItem> {
        val legacyVitHint = prefs.getString("hint_vitamins", "Rano • 1 porcja") ?: "Rano • 1 porcja"
        val legacyCreHint = prefs.getString("hint_creatine", "Później • 5 g dziennie") ?: "Później • 5 g dziennie"
        val legacyVitTarget = prefs.getInt("target_vitamins", 1).coerceIn(MIN_TARGET, MAX_TARGET)
        val legacyCreTarget = prefs.getInt("target_creatine", 1).coerceIn(MIN_TARGET, MAX_TARGET)

        return listOf(
            SupplementItem(
                id = ID_VITAMINS,
                name = "Witaminy",
                icon = "💊",
                targetPerDay = legacyVitTarget,
                hints = legacyVitHint,
                reminderTimes = "08:30",
                activeDays = setOf(1, 2, 3, 4, 5, 6, 7),
                timeBlocks = if (legacyVitTarget >= 2) {
                    setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
                } else {
                    setOf(TimeOfDayBlock.MORNING)
                },
                stockEnabled = true,
                stockRemaining = 60,
                stockCapacity = 60,
                stockUnit = "szt.",
                lowStockDays = 7
            ),
            SupplementItem(
                id = ID_CREATINE,
                name = "Kreatyna",
                icon = "⚡",
                targetPerDay = legacyCreTarget,
                hints = legacyCreHint,
                reminderTimes = "17:00",
                activeDays = setOf(1, 2, 3, 4, 5, 6, 7),
                timeBlocks = setOf(TimeOfDayBlock.POST_WORKOUT),
                stockEnabled = true,
                stockRemaining = 60,
                stockCapacity = 60,
                stockUnit = "porcji",
                lowStockDays = 7
            )
        )
    }

    fun getCount(supplementId: String, date: LocalDate = LocalDate.now()): Int {
        val key = doseKey(supplementId, date)
        if (prefs.contains(key)) {
            return prefs.getInt(key, 0).coerceAtLeast(0)
        }
        val dateStr = date.format(dateFormatter)
        return when (supplementId) {
            ID_VITAMINS -> {
                if (prefs.contains("vit_cnt_$dateStr")) prefs.getInt("vit_cnt_$dateStr", 0)
                else if (prefs.getBoolean("vit_$dateStr", false)) 1 else 0
            }
            ID_CREATINE -> {
                if (prefs.contains("cre_cnt_$dateStr")) prefs.getInt("cre_cnt_$dateStr", 0)
                else if (prefs.getBoolean("cre_$dateStr", false)) 1 else 0
            }
            else -> 0
        }
    }

    fun getTargetForDate(item: SupplementItem, date: LocalDate = LocalDate.now()): Int {
        if (date == LocalDate.now()) return item.targetPerDay.coerceIn(MIN_TARGET, MAX_TARGET)
        val key = targetKey(item.id, date)
        return if (prefs.contains(key)) {
            prefs.getInt(key, item.targetPerDay).coerceIn(MIN_TARGET, MAX_TARGET)
        } else {
            item.targetPerDay.coerceIn(MIN_TARGET, MAX_TARGET)
        }
    }

    fun setCount(
        supplementId: String,
        newCount: Int,
        date: LocalDate = LocalDate.now(),
        adjustStock: Boolean = true,
        recordLearningTime: Boolean = true,
        intakeTime: LocalTime = LocalTime.now()
    ): Int {
        val item = getSupplementById(supplementId) ?: return 0
        val target = getTargetForDate(item, date)
        val oldCount = getCount(supplementId, date)
        val clamped = newCount.coerceIn(0, target)
        val delta = clamped - oldCount

        val editor = prefs.edit()
            .putInt(doseKey(supplementId, date), clamped)
            .putInt(targetKey(supplementId, date), target)

        if (date == LocalDate.now() && clamped > oldCount) {
            val hhmm = String.format("%02d:%02d", intakeTime.hour, intakeTime.minute)
            for (doseIdx in oldCount until clamped) {
                editor.putString(doseTimeKey(supplementId, date, doseIdx), hhmm)
            }
        } else if (clamped < oldCount) {
            for (doseIdx in clamped until maxOf(oldCount, target)) {
                editor.remove(doseTimeKey(supplementId, date, doseIdx))
            }
        }
        editor.apply()

        // Nauka godzin: zapisujemy realne dzisiejsze odhaczenia w gore osobno dla kazdego doseIndex
        // i od razu kasujemy dzisiejsza probke przy cofnieciu dawki w dol.
        if (date == LocalDate.now()) {
            if (recordLearningTime && clamped > oldCount) {
                for (doseIdx in oldCount until clamped) {
                    recordIntakeTimeSample(supplementId, doseIdx, date, intakeTime)
                }
            } else if (clamped < oldCount) {
                for (doseIdx in clamped until maxOf(oldCount, target)) {
                    removeIntakeTimeSample(supplementId, doseIdx, date)
                }
            }
        }

        val hadExplicitBundleState = item.hasBundle() && prefs.contains(bundleSubKey(supplementId, date))
        val prevBundleStatuses = if (hadExplicitBundleState) getBundledSubStatuses(item, date) else emptyMap()

        if (adjustStock && delta != 0) {
            val hasParentStock = item.stockEnabled
            val hasBundleStock = item.bundledItems.any { it.stockEnabled }
            if (hasParentStock || hasBundleStock) {
                val updatedParentStock = if (hasParentStock) {
                    (item.stockRemaining - delta).coerceAtLeast(0)
                } else {
                    item.stockRemaining
                }
                val updatedBundled = if (hasBundleStock) {
                    item.bundledItems.map { sub ->
                        if (sub.stockEnabled) {
                            val subStatus = prevBundleStatuses[sub.id]
                            val effectiveDelta = when {
                                !hadExplicitBundleState -> delta
                                delta > 0 && subStatus == BundledSubStatus.PENDING -> delta
                                delta > 0 -> 0 // juz TAKEN lub SKIPPED — nie odejmuj ponownie
                                delta < 0 && subStatus == BundledSubStatus.TAKEN -> delta
                                delta < 0 -> 0 // bylo PENDING lub SKIPPED — nie dodawaj nadmiarowo
                                else -> 0
                            }
                            val stepDelta = effectiveDelta * sub.effectiveUnitsPerIntake()
                            sub.copy(stockRemaining = (sub.stockRemaining - stepDelta).coerceAtLeast(0))
                        } else {
                            sub
                        }
                    }
                } else {
                    item.bundledItems
                }
                upsertSupplement(
                    item.copy(
                        stockRemaining = updatedParentStock,
                        bundledItems = updatedBundled
                    )
                )
            }
        }

        if (adjustStock && item.hasBundle() && delta != 0) {
            if (clamped == 0) {
                clearBundledSubStatuses(supplementId, date)
            } else if (hadExplicitBundleState && delta > 0) {
                val promoted = item.bundledItems.associate { sub ->
                    val cur = prevBundleStatuses[sub.id] ?: BundledSubStatus.PENDING
                    sub.id to if (cur == BundledSubStatus.SKIPPED) BundledSubStatus.SKIPPED else BundledSubStatus.TAKEN
                }
                if (promoted.values.any { it == BundledSubStatus.SKIPPED }) {
                    saveBundledSubStatuses(supplementId, date, promoted)
                } else {
                    clearBundledSubStatuses(supplementId, date)
                }
            }
        }

        return clamped
    }

    fun getBundledSubStatuses(
        item: SupplementItem,
        date: LocalDate = LocalDate.now()
    ): Map<String, BundledSubStatus> {
        if (!item.hasBundle()) return emptyMap()
        val raw = prefs.getString(bundleSubKey(item.id, date), null)
        if (raw.isNullOrBlank()) {
            val isParentDone = getCount(item.id, date) >= getTargetForDate(item, date)
            val fallback = if (isParentDone) BundledSubStatus.TAKEN else BundledSubStatus.PENDING
            return item.bundledItems.associate { it.id to fallback }
        }
        return try {
            val obj = JSONObject(raw)
            val takenSet = mutableSetOf<String>()
            val skippedSet = mutableSetOf<String>()
            val tArr = obj.optJSONArray("taken")
            if (tArr != null) {
                for (i in 0 until tArr.length()) takenSet.add(tArr.optString(i))
            }
            val sArr = obj.optJSONArray("skipped")
            if (sArr != null) {
                for (i in 0 until sArr.length()) skippedSet.add(sArr.optString(i))
            }
            item.bundledItems.associate { sub ->
                val st = when {
                    skippedSet.contains(sub.id) -> BundledSubStatus.SKIPPED
                    takenSet.contains(sub.id) -> BundledSubStatus.TAKEN
                    else -> BundledSubStatus.PENDING
                }
                sub.id to st
            }
        } catch (_: Exception) {
            item.bundledItems.associate { it.id to BundledSubStatus.PENDING }
        }
    }

    fun setBundledSubStatus(
        supplementId: String,
        subId: String,
        newStatus: BundledSubStatus,
        date: LocalDate = LocalDate.now(),
        adjustStock: Boolean = true
    ): Boolean {
        val item = getSupplementById(supplementId) ?: return false
        val sub = item.bundledItems.firstOrNull { it.id == subId } ?: return false
        val statuses = getBundledSubStatuses(item, date).toMutableMap()
        val oldStatus = statuses[subId] ?: BundledSubStatus.PENDING
        if (oldStatus == newStatus) return false

        statuses[subId] = newStatus

        // Korekta zapasu wylacznie dla tej pojedynczej pozycji w zestawie
        if (adjustStock && sub.stockEnabled) {
            val wasTaken = oldStatus == BundledSubStatus.TAKEN
            val nowTaken = newStatus == BundledSubStatus.TAKEN
            if (wasTaken != nowTaken) {
                val units = sub.effectiveUnitsPerIntake()
                val updatedSubs = item.bundledItems.map { candidate ->
                    if (candidate.id == subId) {
                        val nextRem = if (nowTaken) {
                            (candidate.stockRemaining - units).coerceAtLeast(0)
                        } else {
                            candidate.stockRemaining + units
                        }
                        candidate.copy(stockRemaining = nextRem)
                    } else {
                        candidate
                    }
                }
                upsertSupplement(item.copy(bundledItems = updatedSubs))
            }
        }

        val allPending = statuses.values.all { it == BundledSubStatus.PENDING }
        val allTaken = statuses.values.all { it == BundledSubStatus.TAKEN }
        val allResolved = statuses.values.all { it == BundledSubStatus.TAKEN || it == BundledSubStatus.SKIPPED }
        val anyTaken = statuses.values.any { it == BundledSubStatus.TAKEN }

        if (allPending) {
            clearBundledSubStatuses(supplementId, date)
        } else {
            saveBundledSubStatuses(supplementId, date, statuses)
        }

        val target = getTargetForDate(item, date)
        val oldCount = getCount(supplementId, date)
        if (allResolved && anyTaken && oldCount < target) {
            setCount(
                supplementId = supplementId,
                newCount = target,
                date = date,
                adjustStock = false,
                recordLearningTime = (date == LocalDate.now() && (target - oldCount) == 1)
            )
            if (allTaken) {
                clearBundledSubStatuses(supplementId, date)
            }
        } else if ((!allResolved || !anyTaken) && oldCount >= target) {
            setCount(
                supplementId = supplementId,
                newCount = 0,
                date = date,
                adjustStock = false,
                recordLearningTime = false
            )
        }
        return true
    }

    private fun saveBundledSubStatuses(
        supplementId: String,
        date: LocalDate,
        statuses: Map<String, BundledSubStatus>
    ) {
        val takenArr = JSONArray()
        val skippedArr = JSONArray()
        statuses.forEach { (id, st) ->
            when (st) {
                BundledSubStatus.TAKEN -> takenArr.put(id)
                BundledSubStatus.SKIPPED -> skippedArr.put(id)
                BundledSubStatus.PENDING -> Unit
            }
        }
        val obj = JSONObject().apply {
            put("taken", takenArr)
            put("skipped", skippedArr)
        }
        prefs.edit().putString(bundleSubKey(supplementId, date), obj.toString()).apply()
    }

    private fun clearBundledSubStatuses(supplementId: String, date: LocalDate) {
        prefs.edit().remove(bundleSubKey(supplementId, date)).apply()
    }

    fun cycleDose(supplementId: String, date: LocalDate = LocalDate.now()): Int {
        val item = getSupplementById(supplementId) ?: return 0
        val target = getTargetForDate(item, date)
        val current = getCount(supplementId, date)
        val next = if (current >= target) 0 else current + 1
        return setCount(supplementId, next, date, adjustStock = true, recordLearningTime = true)
    }

    fun incrementDoseIfIncomplete(supplementId: String, date: LocalDate = LocalDate.now()): Int {
        val item = getSupplementById(supplementId) ?: return 0
        val target = getTargetForDate(item, date)
        val current = getCount(supplementId, date)
        return if (current < target) {
            setCount(supplementId, current + 1, date, adjustStock = true, recordLearningTime = true)
        } else {
            current
        }
    }

    // =========================================================================
    // AUTOMATYCZNE UCZENIE GODZIN PER DOSE_INDEX (odporna mediana +/-3h, max 14 probek)
    // =========================================================================

    private fun isWeekend(date: LocalDate): Boolean {
        return date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    }

    private fun bucketFor(date: LocalDate): String = if (isWeekend(date)) BUCKET_WEEKEND else BUCKET_WEEKDAY

    private fun learnKey(supplementId: String, doseIndex: Int, bucket: String): String {
        return "${KEY_LEARN_PREFIX}${supplementId}_${doseIndex}_$bucket"
    }

    /**
     * Jednorazowa migracja (v9.1):
     * - wykrywa stare klucze learn_* bez rozrozniania numeru dawki lub znieksztalcone probki
     *   wielodawkowe (np. rozrzut > 6h albo zduplikowane identyczne godziny na roznych doseIndex tego samego dnia),
     * - przelicza czyste profile per (supplementId, doseIndex, bucket) z realnych logow dtime_*,
     *   grupujac po dacie i sortujac chronologicznie po kolejnosci dawki w dniu,
     * - jesli brak czystych logow dla znieksztalconego klucza, bezpiecznie go czysci.
     */
    internal fun migrateLearningProfilesIfNeeded() {
        if (prefs.getBoolean(KEY_LEARN_MIGRATED_V2, false)) return

        val allKeys = prefs.all.keys.toList()
        val existingLearnKeys = allKeys.filter { it.startsWith(KEY_LEARN_PREFIX) }
        val existingDtimeKeys = allKeys.filter { it.startsWith("dtime_") }

        if (existingLearnKeys.isEmpty() && existingDtimeKeys.isEmpty()) {
            prefs.edit().putBoolean(KEY_LEARN_MIGRATED_V2, true).apply()
            return
        }

        val indexedKeyRegex = Regex("^${KEY_LEARN_PREFIX}(.+)_(\\d+)_(wd|we)$")
        val legacyNonIndexedKeys = existingLearnKeys.filter { !indexedKeyRegex.matches(it) }

        // Zbierz realne logi dtime_<id>_<yyyy-MM-dd>_<doseIdx> pogrupowane po (id, data)
        val dtimeRegex = Regex("^dtime_(.+)_(\\d{4}-\\d{2}-\\d{2})_(\\d+)$")
        val logsBySupAndDate = mutableMapOf<Pair<String, LocalDate>, MutableList<Pair<Int, Int>>>()
        existingDtimeKeys.forEach { key ->
            val m = dtimeRegex.matchEntire(key) ?: return@forEach
            val supId = m.groupValues[1]
            val parsedDate = try {
                LocalDate.parse(m.groupValues[2], dateFormatter)
            } catch (_: Exception) {
                return@forEach
            }
            val rawIdx = m.groupValues[3].toIntOrNull() ?: return@forEach
            val hhmm = prefs.getString(key, null) ?: return@forEach
            val parts = hhmm.split(":")
            if (parts.size != 2) return@forEach
            val h = parts[0].toIntOrNull() ?: return@forEach
            val min = parts[1].toIntOrNull() ?: return@forEach
            if (h !in 0..23 || min !in 0..59) return@forEach
            logsBySupAndDate.getOrPut(Pair(supId, parsedDate)) { mutableListOf() }
                .add(Pair(rawIdx, h * 60 + min))
        }

        // Wykryj znieksztalcone klucze wielodawkowe (duzy rozrzut > 6h lub skopiowane identyczne czasy miedzy dawkami)
        val pollutedSupIds = mutableSetOf<String>()
        legacyNonIndexedKeys.forEach { key ->
            val stripped = key.removePrefix(KEY_LEARN_PREFIX)
                .removeSuffix("_$BUCKET_WEEKDAY")
                .removeSuffix("_$BUCKET_WEEKEND")
            if (stripped.isNotBlank()) pollutedSupIds.add(stripped)
        }

        val indexedBySup = mutableMapOf<String, MutableList<Pair<Int, String>>>()
        existingLearnKeys.forEach { key ->
            val m = indexedKeyRegex.matchEntire(key) ?: return@forEach
            val supId = m.groupValues[1]
            val doseIdx = m.groupValues[2].toIntOrNull() ?: return@forEach
            val bucket = m.groupValues[3]
            indexedBySup.getOrPut(supId) { mutableListOf() }.add(Pair(doseIdx, bucket))
        }

        indexedBySup.forEach { (supId, entries) ->
            val doseIndices = entries.map { it.first }.distinct()
            entries.forEach { (doseIdx, bucket) ->
                val samples = readLearnedSamples(supId, doseIdx, bucket).map { it.second }
                if (samples.size >= 2) {
                    val spread = (samples.maxOrNull() ?: 0) - (samples.minOrNull() ?: 0)
                    if (spread > MIGRATION_CORRUPT_SPREAD_MINUTES) {
                        pollutedSupIds.add(supId)
                    }
                }
            }
            // Jesli dla wielodawkowego suplementu tego samego dnia doseIndex=0 i doseIndex=1 maja identyczny czas
            if (doseIndices.size > 1) {
                for (bucket in listOf(BUCKET_WEEKDAY, BUCKET_WEEKEND)) {
                    val s0 = readLearnedSamples(supId, 0, bucket).toMap()
                    val s1 = readLearnedSamples(supId, 1, bucket).toMap()
                    val hasDuplicateSameDay = s0.any { (d, min0) -> s1[d] == min0 }
                    if (hasDuplicateSameDay) {
                        pollutedSupIds.add(supId)
                    }
                }
            }
        }

        val editor = prefs.edit()
        // Usun stare klucze bez doseIndex
        legacyNonIndexedKeys.forEach { editor.remove(it) }

        // Dla kazdego suplementu ze starym lub znieksztalconym profilem: wyczysc stare learn_* i odbuduj z dtime_*
        pollutedSupIds.forEach { supId ->
            val prefix = "${KEY_LEARN_PREFIX}${supId}_"
            existingLearnKeys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }

            val rebuilt = mutableMapOf<Pair<Int, String>, MutableList<Pair<String, Int>>>()
            logsBySupAndDate.entries
                .filter { it.key.first == supId }
                .sortedBy { it.key.second }
                .forEach dayLoop@{ (keyPair, dayEntries) ->
                    val date = keyPair.second
                    val dateStr = date.format(dateFormatter)
                    val bucket = bucketFor(date)
                    // Posortuj dawki w danym dniu chronologicznie; jesli wszystkie dawki maja identyczny czas
                    // (stary masowy klik wielodawkowy), pomin ten dzien, aby nie zanieczyszczac profili
                    val sortedMinutes = dayEntries.map { it.second }.sorted()
                    if (sortedMinutes.size > 1 && sortedMinutes.distinct().size == 1) {
                        return@dayLoop
                    }
                    sortedMinutes.forEachIndexed { orderedDoseIdx, minuteOfDay ->
                        rebuilt.getOrPut(Pair(orderedDoseIdx, bucket)) { mutableListOf() }
                            .add(Pair(dateStr, minuteOfDay))
                    }
                }

            rebuilt.forEach { (doseBucket, list) ->
                val trimmed = list.takeLast(MAX_LEARNING_SAMPLES)
                val arr = JSONArray()
                trimmed.forEach { (d, m) ->
                    arr.put(JSONObject().apply {
                        put("d", d)
                        put("m", m)
                    })
                }
                editor.putString(learnKey(supId, doseBucket.first, doseBucket.second), arr.toString())
            }
        }

        editor.putBoolean(KEY_LEARN_MIGRATED_V2, true)
        editor.apply()
    }

    private fun readLearnedSamples(supplementId: String, doseIndex: Int, bucket: String): MutableList<Pair<String, Int>> {
        val raw = prefs.getString(learnKey(supplementId, doseIndex, bucket), null) ?: return mutableListOf()
        val result = mutableListOf<Pair<String, Int>>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val d = obj.optString("d", "")
                val m = obj.optInt("m", -1)
                if (d.isNotBlank() && m in 0..1439) {
                    result.add(Pair(d, m))
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    internal fun recordIntakeSampleForDate(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate,
        time: LocalTime
    ) {
        recordIntakeTimeSample(supplementId, doseIndex, date, time)
    }

    private fun recordIntakeTimeSample(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate,
        time: LocalTime
    ) {
        val minuteOfDay = (time.hour * 60 + time.minute).coerceIn(0, 1439)
        setLearnedSampleMinute(supplementId, doseIndex, date, minuteOfDay)
    }

    private fun getLearnedSampleMinute(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate
    ): Int? {
        val bucket = bucketFor(date)
        val dateStr = date.format(dateFormatter)
        return readLearnedSamples(supplementId, doseIndex, bucket)
            .firstOrNull { it.first == dateStr }
            ?.second
    }

    private fun setLearnedSampleMinute(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate,
        minuteOfDay: Int
    ) {
        val bucket = bucketFor(date)
        val dateStr = date.format(dateFormatter)
        val safeMinute = minuteOfDay.coerceIn(0, 1439)

        val samples = readLearnedSamples(supplementId, doseIndex, bucket)
        samples.removeAll { it.first == dateStr }
        samples.add(Pair(dateStr, safeMinute))

        val trimmed = if (samples.size > MAX_LEARNING_SAMPLES) {
            samples.takeLast(MAX_LEARNING_SAMPLES)
        } else {
            samples
        }

        val arr = JSONArray()
        trimmed.forEach { (d, m) ->
            arr.put(JSONObject().apply {
                put("d", d)
                put("m", m)
            })
        }
        prefs.edit().putString(learnKey(supplementId, doseIndex, bucket), arr.toString()).apply()
    }

    private fun removeIntakeTimeSample(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate
    ) {
        val bucket = bucketFor(date)
        val dateStr = date.format(dateFormatter)
        val key = learnKey(supplementId, doseIndex, bucket)

        val samples = readLearnedSamples(supplementId, doseIndex, bucket)
        val removed = samples.removeAll { it.first == dateStr }
        if (!removed) return

        val editor = prefs.edit()
        if (samples.isEmpty()) {
            editor.remove(key)
        } else {
            val arr = JSONArray()
            samples.forEach { (d, m) ->
                arr.put(JSONObject().apply {
                    put("d", d)
                    put("m", m)
                })
            }
            editor.putString(key, arr.toString())
        }
        editor.apply()
    }

    /**
     * Wyznacza odporna na odchylenia typowa godzine danej dawki z maks. 14 ostatnich przyjec:
     * 1) Liczy wstepna mediane, chroniac przed usrednianiem dwoch odleglych klastrow (> 3h),
     * 2) Odrzuca pojedyncze skrajne odchylenia spoza okna +/- 3h od mediany,
     * 3) Zwraca mediane z pozostalych typowych probek.
     */
    internal fun computeRobustTypicalMinute(minutes: List<Int>): Int? {
        if (minutes.isEmpty()) return null
        val recent = if (minutes.size > MAX_LEARNING_SAMPLES) minutes.takeLast(MAX_LEARNING_SAMPLES) else minutes
        if (recent.size == 1) return recent[0]

        val sorted = recent.sorted()
        val mid = sorted.size / 2
        val anchor = if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            val low = sorted[mid - 1]
            val high = sorted[mid]
            if (high - low <= OUTLIER_WINDOW_MINUTES) {
                (low + high) / 2
            } else {
                // Rozdzial bimodalny (> 3h roznicy): nie usredniaj 10:30 i 18:15 w 14:22!
                // Wybierz bardziej zwarty klaster, a przy remisie ten zawierajacy najnowsza probke.
                val lowerCluster = sorted.take(mid)
                val upperCluster = sorted.drop(mid)
                val lowerSpread = lowerCluster.last() - lowerCluster.first()
                val upperSpread = upperCluster.last() - upperCluster.first()
                val latest = recent.last()
                val chosen = when {
                    lowerSpread < upperSpread -> lowerCluster
                    upperSpread < lowerSpread -> upperCluster
                    kotlin.math.abs(latest - lowerCluster.last()) <= kotlin.math.abs(latest - upperCluster.first()) -> lowerCluster
                    else -> upperCluster
                }
                chosen[chosen.size / 2]
            }
        }

        val inliers = sorted.filter { kotlin.math.abs(it - anchor) <= OUTLIER_WINDOW_MINUTES }
        val pool = if (inliers.isNotEmpty()) inliers else sorted
        val pMid = pool.size / 2
        return if (pool.size % 2 == 1) {
            pool[pMid]
        } else {
            (pool[pMid - 1] + pool[pMid]) / 2
        }
    }

    private fun minutesToLocalTime(totalMinutes: Int): LocalTime {
        val safe = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return LocalTime.of(safe / 60, safe % 60)
    }

    private fun addSafetyBuffer(habitMinutes: Int): LocalTime {
        // Nie zawijamy po polnocy (max 23:55), aby poznowieczorny nawyk nie przesunal sie na ranek
        val buffered = (habitMinutes + SMART_BUFFER_MINUTES).coerceAtMost(23 * 60 + 55)
        return minutesToLocalTime(buffered)
    }

    fun clearLearnedTimes(supplementId: String) {
        val prefix = "${KEY_LEARN_PREFIX}${supplementId}_"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    /**
     * Czysci wylacznie historie wyuczonych godzin przypomnien dla wszystkich suplementow,
     * nie ruszajac historii zaliczonych dni (dose_*, dtime_*), passy ani listy suplementow.
     */
    fun clearAllLearnedTimes(): Int {
        val keys = prefs.all.keys.filter { it.startsWith(KEY_LEARN_PREFIX) }
        if (keys.isEmpty()) return 0
        val editor = prefs.edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
        return keys.size
    }

    fun hasLearnedSamples(supplementId: String): Boolean {
        val prefix = "${KEY_LEARN_PREFIX}${supplementId}_"
        return prefs.all.keys.any { key ->
            if (!key.startsWith(prefix)) return@any false
            val raw = prefs.getString(key, null)
            !raw.isNullOrBlank() && raw != "[]"
        }
    }

    fun getDoseLearningStatuses(item: SupplementItem): List<DoseLearningStatus> {
        return (0 until item.targetPerDay.coerceIn(MIN_TARGET, MAX_TARGET)).map { doseIdx ->
            val wd = readLearnedSamples(item.id, doseIdx, BUCKET_WEEKDAY).map { it.second }
            val we = readLearnedSamples(item.id, doseIdx, BUCKET_WEEKEND).map { it.second }

            val wdMedian = if (wd.size >= MIN_WEEKDAY_SAMPLES) computeRobustTypicalMinute(wd) else null
            val weMedian = if (we.size >= MIN_WEEKEND_SAMPLES) computeRobustTypicalMinute(we) else null

            DoseLearningStatus(
                doseIndex = doseIdx,
                weekdayCount = wd.size,
                weekdayNeeded = MIN_WEEKDAY_SAMPLES,
                weekdayHabit = wdMedian?.let { minutesToLocalTime(it) },
                weekdayTrigger = wdMedian?.let { addSafetyBuffer(it) },
                weekendCount = we.size,
                weekendNeeded = MIN_WEEKEND_SAMPLES,
                weekendHabit = weMedian?.let { minutesToLocalTime(it) },
                weekendTrigger = weMedian?.let { addSafetyBuffer(it) }
            )
        }
    }

    fun getResolvedReminder(
        item: SupplementItem,
        doseIndex: Int,
        date: LocalDate = LocalDate.now()
    ): ResolvedReminder? {
        if (doseIndex < 0 || doseIndex >= item.targetPerDay) return null

        val manualList = item.parsedReminderTimes()
        val manualTime = manualList.getOrNull(doseIndex)?.let { LocalTime.of(it.first, it.second) }

        val settings = getSettings()
        if (!settings.smartRemindersEnabled) {
            return manualTime?.let {
                ResolvedReminder(
                    doseIndex = doseIndex,
                    habitTime = it,
                    triggerTime = it,
                    source = ReminderSource.MANUAL,
                    sampleCount = 0
                )
            }
        }

        val weekend = isWeekend(date)
        val wdSamples = readLearnedSamples(item.id, doseIndex, BUCKET_WEEKDAY)
        val weSamples = readLearnedSamples(item.id, doseIndex, BUCKET_WEEKEND)
        val wdMinutes = wdSamples.map { it.second }
        val weMinutes = weSamples.map { it.second }

        if (!weekend && wdMinutes.size >= MIN_WEEKDAY_SAMPLES) {
            val median = computeRobustTypicalMinute(wdMinutes)
            if (median != null) {
                return ResolvedReminder(
                    doseIndex = doseIndex,
                    habitTime = minutesToLocalTime(median),
                    triggerTime = addSafetyBuffer(median),
                    source = ReminderSource.LEARNED_WEEKDAY,
                    sampleCount = wdMinutes.size
                )
            }
        }

        if (weekend && weMinutes.size >= MIN_WEEKEND_SAMPLES) {
            val median = computeRobustTypicalMinute(weMinutes)
            if (median != null) {
                return ResolvedReminder(
                    doseIndex = doseIndex,
                    habitTime = minutesToLocalTime(median),
                    triggerTime = addSafetyBuffer(median),
                    source = ReminderSource.LEARNED_WEEKEND,
                    sampleCount = weMinutes.size
                )
            }
        }

        // Dopoki nie zebrano wystarczajacej liczby probek dla danego typu dnia:
        // najpierw szanujemy reczna godzine (jesli wpisana), a gdy jej brak — ogolna mediane dla TEGO samego doseIndex.
        if (manualTime != null) {
            return ResolvedReminder(
                doseIndex = doseIndex,
                habitTime = manualTime,
                triggerTime = manualTime,
                source = ReminderSource.MANUAL,
                sampleCount = 0
            )
        }

        val combined = (wdSamples + weSamples)
            .sortedBy { it.first }
            .takeLast(MAX_LEARNING_SAMPLES)
            .map { it.second }
        if (combined.size >= MIN_WEEKDAY_SAMPLES) {
            val median = computeRobustTypicalMinute(combined)
            if (median != null) {
                return ResolvedReminder(
                    doseIndex = doseIndex,
                    habitTime = minutesToLocalTime(median),
                    triggerTime = addSafetyBuffer(median),
                    source = ReminderSource.LEARNED_OVERALL,
                    sampleCount = combined.size
                )
            }
        }

        return null
    }

    fun getNextResolvedReminder(
        item: SupplementItem,
        currentCount: Int,
        date: LocalDate = LocalDate.now()
    ): ResolvedReminder? {
        if (currentCount >= item.targetPerDay) return null
        return getResolvedReminder(item, currentCount, date)
    }

    // =========================================================================
    // ODHACZANIE GRUPOWE (PORY DNIA)
    // =========================================================================

    fun getTimeBlockStatuses(date: LocalDate = LocalDate.now()): List<TimeBlockStatus> {
        val active = getActiveSupplements(date)
        return TimeOfDayBlock.entries.mapNotNull { block ->
            val itemsInBlock = active.filter { it.orderedTimeBlocks().contains(block) }
            if (itemsInBlock.isEmpty()) {
                null
            } else {
                var doneDoses = 0
                var totalDoses = 0
                itemsInBlock.forEach { item ->
                    val target = getTargetForDate(item, date)
                    val before = item.expectedCountBeforeBlock(block, target)
                    val after = item.expectedCountAfterBlock(block, target)
                    val blockRequired = (after - before).coerceAtLeast(1)
                    val current = getCount(item.id, date)
                    val blockTaken = (current - before).coerceIn(0, blockRequired)
                    doneDoses += blockTaken
                    totalDoses += blockRequired
                }
                TimeBlockStatus(
                    block = block,
                    items = itemsInBlock,
                    doneCount = doneDoses,
                    totalCount = totalDoses
                )
            }
        }
    }

    fun getNextPendingTimeBlock(date: LocalDate = LocalDate.now()): TimeBlockStatus? {
        return getTimeBlockStatuses(date).firstOrNull { !it.isCompleted }
    }

    fun checkInTimeBlock(block: TimeOfDayBlock, date: LocalDate = LocalDate.now()): List<String> {
        val active = getActiveSupplements(date)
        val updatedIds = mutableListOf<String>()
        active.filter { it.orderedTimeBlocks().contains(block) }.forEach { item ->
            val target = getTargetForDate(item, date)
            val current = getCount(item.id, date)
            val required = item.expectedCountAfterBlock(block, target)
            if (current < required) {
                setCount(item.id, required, date, adjustStock = true, recordLearningTime = true)
                updatedIds.add(item.id)
            }
        }
        return updatedIds
    }

    fun undoTimeBlock(block: TimeOfDayBlock, date: LocalDate = LocalDate.now()): List<String> {
        val active = getActiveSupplements(date)
        val updatedIds = mutableListOf<String>()
        active.filter { it.orderedTimeBlocks().contains(block) }.forEach { item ->
            val target = getTargetForDate(item, date)
            val current = getCount(item.id, date)
            val before = item.expectedCountBeforeBlock(block, target)
            if (current > before) {
                setCount(item.id, before, date, adjustStock = true, recordLearningTime = false)
                updatedIds.add(item.id)
            }
        }
        return updatedIds
    }

    fun getDueWindowStartTime(
        item: SupplementItem,
        doseIndex: Int,
        date: LocalDate = LocalDate.now()
    ): LocalTime? {
        if (!item.isActiveOn(date)) return null
        val target = getTargetForDate(item, date)
        if (doseIndex < 0 || doseIndex >= target) return null

        val resolved = getResolvedReminder(item, doseIndex, date)
        if (resolved != null) {
            return if (resolved.habitTime.isBefore(LocalTime.of(0, 15))) {
                LocalTime.MIDNIGHT
            } else {
                resolved.habitTime.minusMinutes(15)
            }
        }

        // Domyslnie: nie podswietlaj „na slepo” z samej pory dnia bez wpisanej lub wyuczonej godziny
        if (getSettings().visualDueOnlyKnownTimeEnabled) return null

        // Tryb opcjonalny (wylacznik w Ustawienia -> Tryb przypomnien): orientacyjny start wg pory dnia
        val orderedBlocks = item.orderedTimeBlocks()
        val matchedBlock = orderedBlocks.firstOrNull { block ->
            item.expectedCountAfterBlock(block, target) > doseIndex
        } ?: orderedBlocks.lastOrNull() ?: return null

        val sameBlockIndices = (0 until target).filter { idx ->
            val b = orderedBlocks.firstOrNull { bl -> item.expectedCountAfterBlock(bl, target) > idx }
                ?: orderedBlocks.last()
            b == matchedBlock
        }
        val posInBlock = sameBlockIndices.indexOf(doseIndex).coerceAtLeast(0)
        val countInBlock = sameBlockIndices.size.coerceAtLeast(1)

        val baseMinute = when (matchedBlock) {
            TimeOfDayBlock.MORNING -> 7 * 60
            TimeOfDayBlock.POST_WORKOUT -> 13 * 60
            TimeOfDayBlock.EVENING -> 19 * 60
        }

        // Gdy wiele dawek wypada w jednej porze dnia, rozsun je w czasie zamiast zapalac od razu razem
        val minute = when {
            countInBlock <= 1 -> baseMinute
            orderedBlocks.size == 1 -> {
                val endMinute = when (matchedBlock) {
                    TimeOfDayBlock.MORNING -> 19 * 60
                    TimeOfDayBlock.POST_WORKOUT -> 21 * 60
                    TimeOfDayBlock.EVENING -> 22 * 60
                }
                val step = ((endMinute - baseMinute) / (countInBlock - 1).coerceAtLeast(1)).coerceAtLeast(30)
                (baseMinute + posInBlock * step).coerceAtMost(22 * 60)
            }
            else -> (baseMinute + posInBlock * 120).coerceAtMost(22 * 60)
        }

        return LocalTime.of(minute / 60, minute % 60)
    }

    fun isDoseDueNow(
        item: SupplementItem,
        currentCount: Int,
        date: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now()
    ): Boolean {
        if (!item.isActiveOn(date)) return false
        if (currentCount >= getTargetForDate(item, date)) return false
        val windowStart = getDueWindowStartTime(item, currentCount, date) ?: return false
        return !now.isBefore(windowStart)
    }

    // =========================================================================
    // ZAMROZENIE PASSY (STREAK FREEZE: 2/MIESIAC + TRYB WYJAZDU)
    // =========================================================================

    fun getFrozenDateStrings(): Set<String> {
        return prefs.getStringSet(KEY_FROZEN_DATES, emptySet())?.toSet() ?: emptySet()
    }

    fun isDateFrozen(date: LocalDate): Boolean {
        val key = date.format(dateFormatter)
        if (getFrozenDateStrings().contains(key)) return true
        val travelStart = getTravelModeStartDate()
        if (travelStart != null && !date.isBefore(travelStart) && !date.isAfter(LocalDate.now())) {
            return true
        }
        return false
    }

    fun isExplicitlyFrozen(date: LocalDate): Boolean {
        return getFrozenDateStrings().contains(date.format(dateFormatter))
    }

    fun getUsedFreezesInMonth(month: YearMonth): Int {
        val prefix = String.format("%04d-%02d-", month.year, month.monthValue)
        return getFrozenDateStrings().count { it.startsWith(prefix) }
    }

    fun getRemainingFreezesThisMonth(today: LocalDate = LocalDate.now()): Int {
        val used = getUsedFreezesInMonth(YearMonth.from(today))
        return (MAX_MONTHLY_FREEZES - used).coerceAtLeast(0)
    }

    fun toggleFreezeForDate(date: LocalDate): Boolean {
        val key = date.format(dateFormatter)
        val current = getFrozenDateStrings().toMutableSet()
        return if (current.contains(key)) {
            current.remove(key)
            prefs.edit().putStringSet(KEY_FROZEN_DATES, current).apply()
            false
        } else {
            val remaining = (MAX_MONTHLY_FREEZES - getUsedFreezesInMonth(YearMonth.from(date))).coerceAtLeast(0)
            if (remaining <= 0) return false
            current.add(key)
            prefs.edit().putStringSet(KEY_FROZEN_DATES, current).apply()
            true
        }
    }

    fun isTravelModeEnabled(): Boolean = getTravelModeStartDate() != null

    fun getTravelModeStartDate(): LocalDate? {
        val raw = prefs.getString(KEY_TRAVEL_MODE_START, null) ?: return null
        return try {
            LocalDate.parse(raw, dateFormatter)
        } catch (_: Exception) {
            null
        }
    }

    fun setTravelMode(enabled: Boolean, today: LocalDate = LocalDate.now()) {
        val editor = prefs.edit()
        if (enabled) {
            editor.putString(KEY_TRAVEL_MODE_START, today.format(dateFormatter))
        } else {
            // Zachowaj dni spedzone w trybie wyjazdu jako zamrozone, zeby po wylaczeniu nie wyzerowalo passy
            val start = getTravelModeStartDate()
            if (start != null) {
                val frozen = getFrozenDateStrings().toMutableSet()
                var cur: LocalDate = start
                while (!cur.isAfter(today)) {
                    val active = getActiveSupplements(cur)
                    var completed = 0
                    var required = 0
                    active.forEach { item ->
                        val tgt = getTargetForDate(item, cur)
                        completed += getCount(item.id, cur).coerceAtMost(tgt)
                        required += tgt
                    }
                    if (required > 0 && completed < required) {
                        frozen.add(cur.format(dateFormatter))
                    }
                    cur = cur.plusDays(1)
                }
                editor.putStringSet(KEY_FROZEN_DATES, frozen)
            }
            editor.remove(KEY_TRAVEL_MODE_START)
        }
        editor.apply()
    }

    fun getDaySummary(date: LocalDate, today: LocalDate = LocalDate.now()): DaySummary {
        val active = getActiveSupplements(date)
        val frozen = !date.isAfter(today) && isDateFrozen(date)
        if (active.isEmpty()) {
            return DaySummary(
                date = date,
                dayShort = PolishDateLabels.dayShort(date.dayOfWeek),
                completedDoses = 0,
                requiredDoses = 0,
                isDayOff = true,
                isToday = date == today,
                isFuture = date.isAfter(today),
                isFrozen = frozen
            )
        }
        var completed = 0
        var required = 0
        active.forEach { item ->
            val tgt = getTargetForDate(item, date)
            val cnt = getCount(item.id, date).coerceAtMost(tgt)
            completed += cnt
            required += tgt
        }
        return DaySummary(
            date = date,
            dayShort = PolishDateLabels.dayShort(date.dayOfWeek),
            completedDoses = completed,
            requiredDoses = required,
            isDayOff = false,
            isToday = date == today,
            isFuture = date.isAfter(today),
            isFrozen = frozen && completed < required
        )
    }

    fun getCurrentStreak(today: LocalDate = LocalDate.now()): Int {
        val todaySummary = getDaySummary(today, today)
        var cursor = if (todaySummary.isFull || todaySummary.isDayOff || todaySummary.isFrozen) {
            today
        } else {
            today.minusDays(1)
        }
        var streak = 0

        for (i in 0 until 3650) {
            val summary = getDaySummary(cursor, today)
            if (summary.isDayOff || summary.isFrozen) {
                cursor = cursor.minusDays(1)
                continue
            }
            if (summary.isFull) {
                streak++
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        return streak
    }

    /**
     * Wyznacza najwczesniejsza date w zapisanej historii z jakakolwiek wzieta dawka
     * lub dniem zamrozonym (nie pozniejsza niz today). Gdy historia jest pusta, zwraca today.
     */
    fun getFirstActiveDate(today: LocalDate = LocalDate.now()): LocalDate {
        var earliest: LocalDate? = null

        fun considerDate(rawDate: String) {
            if (rawDate.length != 10) return
            val parsed = try {
                LocalDate.parse(rawDate, dateFormatter)
            } catch (_: Exception) {
                null
            } ?: return
            if (!parsed.isAfter(today)) {
                if (earliest == null || parsed.isBefore(earliest)) {
                    earliest = parsed
                }
            }
        }

        prefs.all.forEach { (key, value) ->
            when {
                key.startsWith("dose_") && key.length >= 16 && key[key.length - 11] == '_' -> {
                    if ((value as? Int ?: 0) > 0) {
                        considerDate(key.takeLast(10))
                    }
                }
                (key.startsWith("vit_cnt_") || key.startsWith("cre_cnt_")) && key.length == 18 -> {
                    if ((value as? Int ?: 0) > 0) {
                        considerDate(key.takeLast(10))
                    }
                }
                (key.startsWith("vit_") || key.startsWith("cre_")) && key.length == 14 -> {
                    if (value == true) {
                        considerDate(key.takeLast(10))
                    }
                }
            }
        }

        getFrozenDateStrings().forEach { considerDate(it.trim()) }
        getTravelModeStartDate()?.let { travelStart ->
            if (!travelStart.isAfter(today) && (earliest == null || travelStart.isBefore(earliest))) {
                earliest = travelStart
            }
        }

        return earliest ?: today
    }

    fun getBestStreak(today: LocalDate = LocalDate.now()): Int {
        val firstActive = getFirstActiveDate(today)
        var maxRun = 0
        var run = 0
        var cursor = firstActive
        while (!cursor.isAfter(today)) {
            val summary = getDaySummary(cursor, today)
            when {
                summary.isDayOff || summary.isFrozen -> {
                    // Dni wolne i zamrozone podtrzymuja serie bez sztucznego zwiekszania licznika
                }
                summary.isFull -> {
                    run++
                    if (run > maxRun) maxRun = run
                }
                else -> run = 0
            }
            cursor = cursor.plusDays(1)
        }
        val storedBest = prefs.getInt(KEY_BEST_STREAK, -1)
        if (storedBest != maxRun) {
            prefs.edit().putInt(KEY_BEST_STREAK, maxRun).apply()
        }
        return maxRun
    }

    fun getMonthlyRegularityPercent(month: YearMonth, today: LocalDate = LocalDate.now()): Int {
        val firstOfMonth = month.atDay(1)
        val lastOfMonth = month.atEndOfMonth()
        val firstActive = getFirstActiveDate(today)

        val rangeStart = if (firstActive.isAfter(firstOfMonth)) firstActive else firstOfMonth
        val rangeEnd = if (today.isBefore(lastOfMonth)) today else lastOfMonth
        if (rangeStart.isAfter(rangeEnd)) return 0

        var totalCompleted = 0
        var totalRequired = 0
        var cursor = rangeStart
        while (!cursor.isAfter(rangeEnd)) {
            val summary = getDaySummary(cursor, today)
            if (!summary.isDayOff && !summary.isFrozen && summary.requiredDoses > 0) {
                totalCompleted += summary.completedDoses
                totalRequired += summary.requiredDoses
            }
            cursor = cursor.plusDays(1)
        }
        if (totalRequired <= 0) return 100
        return ((totalCompleted * 100.0) / totalRequired).toInt().coerceIn(0, 100)
    }

    fun getLast7Days(today: LocalDate = LocalDate.now()): List<DaySummary> {
        return (6 downTo 0).map { offset ->
            getDaySummary(today.minusDays(offset.toLong()), today)
        }
    }

    fun getWeeklySummaryReport(today: LocalDate = LocalDate.now()): WeeklySummaryReport {
        val days = getLast7Days(today)
        val supplements = getSupplements()
        var totalCompleted = 0
        var totalRequired = 0
        var fullDays = 0
        var activeDays = 0
        var frozenDays = 0

        val missedBySupId = mutableMapOf<String, Int>()
        val nameBySupId = supplements.associate { it.id to it.displayWidgetName() }

        days.forEach { day ->
            if (day.isFrozen) {
                frozenDays++
                return@forEach
            }
            if (!day.isDayOff && day.requiredDoses > 0) {
                activeDays++
                totalCompleted += day.completedDoses
                totalRequired += day.requiredDoses
                if (day.isFull) fullDays++

                supplements.forEach { item ->
                    if (item.isActiveOn(day.date)) {
                        val target = getTargetForDate(item, day.date)
                        val taken = getCount(item.id, day.date).coerceAtMost(target)
                        val missed = (target - taken).coerceAtLeast(0)
                        if (missed > 0) {
                            missedBySupId[item.id] = (missedBySupId[item.id] ?: 0) + missed
                        }
                    }
                }
            }
        }

        val pct = if (totalRequired <= 0) {
            100
        } else {
            ((totalCompleted * 100.0) / totalRequired).toInt().coerceIn(0, 100)
        }

        val topMissed = missedBySupId.maxByOrNull { it.value }
        return WeeklySummaryReport(
            regularityPercent = pct,
            fullDaysCount = fullDays,
            activeDaysCount = activeDays,
            frozenDaysCount = frozenDays,
            currentStreak = getCurrentStreak(today),
            mostMissedName = topMissed?.let { nameBySupId[it.key] },
            mostMissedCount = topMissed?.value ?: 0,
            totalCompletedDoses = totalCompleted,
            totalRequiredDoses = totalRequired,
            avgWaterMl = getWeeklyWaterAverageMl(today)
        )
    }

    fun getMonthSummaries(month: YearMonth, today: LocalDate = LocalDate.now()): List<DaySummary> {
        val firstActive = getFirstActiveDate(today)
        return (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val summary = getDaySummary(date, today)
            if (!summary.isFuture && date.isBefore(firstActive)) {
                summary.copy(isBeforeHistoryStart = true)
            } else {
                summary
            }
        }
    }

    fun getWaterIntakeMl(date: LocalDate = LocalDate.now()): Int {
        return prefs.getInt(waterKey(date), 0).coerceIn(0, 15000)
    }

    fun setWaterIntakeMl(ml: Int, date: LocalDate = LocalDate.now()): Int {
        val safe = ml.coerceIn(0, 15000)
        prefs.edit().putInt(waterKey(date), safe).apply()
        return safe
    }

    fun addWaterMl(deltaMl: Int, date: LocalDate = LocalDate.now()): Int {
        val updated = (getWaterIntakeMl(date) + deltaMl).coerceIn(0, 15000)
        prefs.edit().putInt(waterKey(date), updated).apply()
        return updated
    }

    fun getWeeklyWaterAverageMl(today: LocalDate = LocalDate.now()): Int {
        val logged = (0L..6L).map { getWaterIntakeMl(today.minusDays(it)) }.filter { it > 0 }
        return if (logged.isEmpty()) 0 else logged.sum() / logged.size
    }

    private fun waterKey(date: LocalDate): String = "water_${date.format(dateFormatter)}"

    fun getSettings(): WidgetSettings {
        val storedTheme = AppThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.key))
        val legacyAuto = prefs.getBoolean(KEY_AUTO_SEASONAL_THEME, false)
        val seasonalMode = if (prefs.contains(KEY_SEASONAL_THEME_MODE)) {
            SeasonalThemeMode.fromKey(prefs.getString(KEY_SEASONAL_THEME_MODE, SeasonalThemeMode.AUTO.key))
        } else {
            // Migracja dotychczasowego wyboru uzytkownika (lub domyslnie AUTO przy czystej instalacji)
            when {
                legacyAuto -> SeasonalThemeMode.AUTO
                prefs.contains(KEY_THEME_MODE) -> when (storedTheme) {
                    AppThemeMode.WINTER -> SeasonalThemeMode.WINTER_FROST
                    AppThemeMode.NEW_YEAR -> SeasonalThemeMode.NEW_YEAR
                    else -> SeasonalThemeMode.CLASSIC
                }
                else -> SeasonalThemeMode.AUTO
            }
        }
        return WidgetSettings(
            themeMode = storedTheme,
            opacityPercent = prefs.getInt(KEY_OPACITY_PERCENT, 85).coerceIn(0, 100),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
            notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
            smartRemindersEnabled = prefs.getBoolean(KEY_SMART_REMINDERS_ENABLED, true),
            groupCheckInEnabled = prefs.getBoolean(KEY_GROUP_CHECKIN_ENABLED, true),
            interactionHintsEnabled = prefs.getBoolean(KEY_INTERACTION_HINTS_ENABLED, true),
            festiveAnimationsEnabled = prefs.getBoolean(KEY_FESTIVE_ANIMATIONS_ENABLED, true),
            widgetScaleMode = WidgetScaleMode.fromKey(prefs.getString(KEY_WIDGET_SCALE_MODE, WidgetScaleMode.AUTO.key)),
            autoSeasonalThemeEnabled = seasonalMode == SeasonalThemeMode.AUTO,
            seasonalThemeMode = seasonalMode,
            weeklySummaryEnabled = prefs.getBoolean(KEY_WEEKLY_SUMMARY_ENABLED, true),
            waterTrackerEnabled = prefs.getBoolean(KEY_WATER_TRACKER_ENABLED, true),
            waterDailyGoalMl = prefs.getInt(KEY_WATER_DAILY_GOAL_ML, 2500).coerceIn(1000, 5000),
            waterStepMl = prefs.getInt(KEY_WATER_STEP_ML, 250).coerceIn(100, 500),
            visualDueHighlightEnabled = prefs.getBoolean(KEY_VISUAL_DUE_HIGHLIGHT_ENABLED, true),
            visualDueOnlyKnownTimeEnabled = prefs.getBoolean(KEY_VISUAL_DUE_ONLY_KNOWN_TIME, true),
            experimentalLiquidGlassEnabled = prefs.getBoolean(KEY_EXPERIMENTAL_LIQUID_GLASS, false),
            widgetBorderless = prefs.getBoolean(KEY_WIDGET_BORDERLESS, true),
            widgetDynamicColorsEnabled = prefs.getBoolean(KEY_WIDGET_DYNAMIC_COLORS, false),
            widgetBottomBarMode = WidgetBottomBarMode.fromKey(
                prefs.getString(KEY_WIDGET_BOTTOM_BAR_MODE, WidgetBottomBarMode.LAST_7_DAYS.key)
            )
        )
    }

    fun saveSettings(settings: WidgetSettings) {
        val syncedAuto = settings.seasonalThemeMode == SeasonalThemeMode.AUTO
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.key)
            .putInt(KEY_OPACITY_PERCENT, settings.opacityPercent.coerceIn(0, 100))
            .putBoolean(KEY_HAPTICS_ENABLED, settings.hapticsEnabled)
            .putBoolean(KEY_NOTIFICATIONS_ENABLED, settings.notificationsEnabled)
            .putBoolean(KEY_SMART_REMINDERS_ENABLED, settings.smartRemindersEnabled)
            .putBoolean(KEY_GROUP_CHECKIN_ENABLED, settings.groupCheckInEnabled)
            .putBoolean(KEY_INTERACTION_HINTS_ENABLED, settings.interactionHintsEnabled)
            .putBoolean(KEY_FESTIVE_ANIMATIONS_ENABLED, settings.festiveAnimationsEnabled)
            .putString(KEY_WIDGET_SCALE_MODE, settings.widgetScaleMode.key)
            .putBoolean(KEY_AUTO_SEASONAL_THEME, syncedAuto)
            .putString(KEY_SEASONAL_THEME_MODE, settings.seasonalThemeMode.key)
            .putBoolean(KEY_WEEKLY_SUMMARY_ENABLED, settings.weeklySummaryEnabled)
            .putBoolean(KEY_WATER_TRACKER_ENABLED, settings.waterTrackerEnabled)
            .putInt(KEY_WATER_DAILY_GOAL_ML, settings.waterDailyGoalMl.coerceIn(1000, 5000))
            .putInt(KEY_WATER_STEP_ML, settings.waterStepMl.coerceIn(100, 500))
            .putBoolean(KEY_VISUAL_DUE_HIGHLIGHT_ENABLED, settings.visualDueHighlightEnabled)
            .putBoolean(KEY_VISUAL_DUE_ONLY_KNOWN_TIME, settings.visualDueOnlyKnownTimeEnabled)
            .putBoolean(KEY_EXPERIMENTAL_LIQUID_GLASS, settings.experimentalLiquidGlassEnabled)
            .putBoolean(KEY_WIDGET_BORDERLESS, settings.widgetBorderless)
            .putBoolean(KEY_WIDGET_DYNAMIC_COLORS, settings.widgetDynamicColorsEnabled)
            .putString(KEY_WIDGET_BOTTOM_BAR_MODE, settings.widgetBottomBarMode.key)
            .apply()
    }

    fun isWidgetPromptDismissed(): Boolean {
        return prefs.getBoolean(KEY_WIDGET_PROMPT_DISMISSED, false)
    }

    fun setWidgetPromptDismissed(dismissed: Boolean = true) {
        prefs.edit().putBoolean(KEY_WIDGET_PROMPT_DISMISSED, dismissed).apply()
    }

    fun wasNotificationPermissionPromptShown(): Boolean {
        return prefs.getBoolean(KEY_NOTIFICATION_PROMPT_SHOWN, false)
    }

    fun setNotificationPermissionPromptShown(shown: Boolean = true) {
        prefs.edit().putBoolean(KEY_NOTIFICATION_PROMPT_SHOWN, shown).apply()
    }

    fun exportToJson(): String {
        val root = JSONObject()
        root.put("version", 4)
        root.put("exportedAt", LocalDate.now().format(dateFormatter))

        val settings = getSettings()
        val settingsObj = JSONObject().apply {
            put("themeMode", settings.themeMode.key)
            put("opacityPercent", settings.opacityPercent)
            put("hapticsEnabled", settings.hapticsEnabled)
            put("notificationsEnabled", settings.notificationsEnabled)
            put("smartRemindersEnabled", settings.smartRemindersEnabled)
            put("groupCheckInEnabled", settings.groupCheckInEnabled)
            put("interactionHintsEnabled", settings.interactionHintsEnabled)
            put("festiveAnimationsEnabled", settings.festiveAnimationsEnabled)
            put("widgetScaleMode", settings.widgetScaleMode.key)
            put("autoSeasonalThemeEnabled", settings.autoSeasonalThemeEnabled)
            put("seasonalThemeMode", settings.seasonalThemeMode.key)
            put("weeklySummaryEnabled", settings.weeklySummaryEnabled)
            put("waterTrackerEnabled", settings.waterTrackerEnabled)
            put("waterDailyGoalMl", settings.waterDailyGoalMl)
            put("waterStepMl", settings.waterStepMl)
            put("visualDueHighlightEnabled", settings.visualDueHighlightEnabled)
            put("visualDueOnlyKnownTimeEnabled", settings.visualDueOnlyKnownTimeEnabled)
            put("experimentalLiquidGlassEnabled", settings.experimentalLiquidGlassEnabled)
            put("widgetBorderless", settings.widgetBorderless)
            put("widgetDynamicColorsEnabled", settings.widgetDynamicColorsEnabled)
            put("widgetBottomBarMode", settings.widgetBottomBarMode.key)
            put("bestStreak", getBestStreak())
        }
        root.put("settings", settingsObj)

        val supArr = JSONArray()
        getSupplements().forEach { supArr.put(serializeSupplement(it)) }
        root.put("supplements", supArr)

        val historyObj = JSONObject()
        val learnedObj = JSONObject()
        val doseMetaObj = JSONObject()
        prefs.all.forEach { (k, v) ->
            if ((k.startsWith("dose_") || k.startsWith("tgt_") || k.startsWith("water_")) && v is Int) {
                historyObj.put(k, v)
            } else if (k.startsWith(KEY_LEARN_PREFIX) && v is String) {
                learnedObj.put(k, v)
            } else if ((k.startsWith("dtime_") || k.startsWith("bsub_")) && v is String) {
                doseMetaObj.put(k, v)
            }
        }
        root.put("history", historyObj)
        root.put("learnedTimes", learnedObj)
        if (doseMetaObj.length() > 0) {
            root.put("doseMeta", doseMetaObj)
        }
        val rawBarcodeCache = prefs.getString(KEY_BARCODE_CACHE, null)
        if (!rawBarcodeCache.isNullOrBlank()) {
            try {
                root.put("barcodeCache", JSONObject(rawBarcodeCache))
            } catch (_: Exception) {
            }
        }
        val frozenArr = JSONArray()
        getFrozenDateStrings().sorted().forEach { frozenArr.put(it) }
        root.put("frozenDates", frozenArr)
        getTravelModeStartDate()?.let { root.put("travelModeStart", it.format(dateFormatter)) }
        return root.toString(2)
    }

    fun importFromJson(jsonString: String): Boolean {
        return try {
            val root = JSONObject(jsonString)
            val supArr = root.getJSONArray("supplements")
            val importedSupplements = mutableListOf<SupplementItem>()
            for (i in 0 until supArr.length()) {
                importedSupplements.add(parseSupplement(supArr.getJSONObject(i)))
            }
            if (importedSupplements.isEmpty()) return false

            val editor = prefs.edit()
            prefs.all.keys.filter {
                it.startsWith("dose_") || it.startsWith("tgt_") || it.startsWith("water_") || it.startsWith("dtime_") || it.startsWith("bsub_") || it.startsWith(KEY_LEARN_PREFIX)
            }.forEach { editor.remove(it) }
            editor.remove(KEY_WIDGET_PENDING_RESET)
            editor.remove(KEY_WIDGET_UNDO_SNAPSHOT)

            val supJsonArr = JSONArray()
            importedSupplements.take(MAX_SUPPLEMENTS).forEach { supJsonArr.put(serializeSupplement(it)) }
            editor.putString(KEY_SUPPLEMENTS_JSON, supJsonArr.toString())

            if (root.has("settings")) {
                val s = root.getJSONObject("settings")
                editor.putString(KEY_THEME_MODE, s.optString("themeMode", AppThemeMode.DARK.key))
                editor.putInt(KEY_OPACITY_PERCENT, s.optInt("opacityPercent", 85).coerceIn(0, 100))
                editor.putBoolean(KEY_HAPTICS_ENABLED, s.optBoolean("hapticsEnabled", true))
                editor.putBoolean(KEY_NOTIFICATIONS_ENABLED, s.optBoolean("notificationsEnabled", true))
                editor.putBoolean(KEY_SMART_REMINDERS_ENABLED, s.optBoolean("smartRemindersEnabled", true))
                editor.putBoolean(KEY_GROUP_CHECKIN_ENABLED, s.optBoolean("groupCheckInEnabled", true))
                editor.putBoolean(KEY_INTERACTION_HINTS_ENABLED, s.optBoolean("interactionHintsEnabled", true))
                editor.putBoolean(KEY_FESTIVE_ANIMATIONS_ENABLED, s.optBoolean("festiveAnimationsEnabled", true))
                editor.putString(KEY_WIDGET_SCALE_MODE, s.optString("widgetScaleMode", WidgetScaleMode.AUTO.key))
                val importedAuto = s.optBoolean("autoSeasonalThemeEnabled", false)
                editor.putBoolean(KEY_AUTO_SEASONAL_THEME, importedAuto)
                if (s.has("seasonalThemeMode")) {
                    editor.putString(
                        KEY_SEASONAL_THEME_MODE,
                        SeasonalThemeMode.fromKey(s.optString("seasonalThemeMode", SeasonalThemeMode.AUTO.key)).key
                    )
                } else {
                    editor.remove(KEY_SEASONAL_THEME_MODE)
                }
                editor.putBoolean(KEY_WEEKLY_SUMMARY_ENABLED, s.optBoolean("weeklySummaryEnabled", true))
                editor.putBoolean(KEY_WATER_TRACKER_ENABLED, s.optBoolean("waterTrackerEnabled", true))
                editor.putInt(KEY_WATER_DAILY_GOAL_ML, s.optInt("waterDailyGoalMl", 2500).coerceIn(1000, 5000))
                editor.putInt(KEY_WATER_STEP_ML, s.optInt("waterStepMl", 250).coerceIn(100, 500))
                editor.putBoolean(KEY_VISUAL_DUE_HIGHLIGHT_ENABLED, s.optBoolean("visualDueHighlightEnabled", true))
                editor.putBoolean(KEY_VISUAL_DUE_ONLY_KNOWN_TIME, s.optBoolean("visualDueOnlyKnownTimeEnabled", true))
                editor.putBoolean(KEY_EXPERIMENTAL_LIQUID_GLASS, s.optBoolean("experimentalLiquidGlassEnabled", false))
                editor.putBoolean(KEY_WIDGET_BORDERLESS, s.optBoolean("widgetBorderless", true))
                editor.putBoolean(KEY_WIDGET_DYNAMIC_COLORS, s.optBoolean("widgetDynamicColorsEnabled", false))
                editor.putString(
                    KEY_WIDGET_BOTTOM_BAR_MODE,
                    WidgetBottomBarMode.fromKey(s.optString("widgetBottomBarMode", WidgetBottomBarMode.LAST_7_DAYS.key)).key
                )
                editor.putInt(KEY_BEST_STREAK, s.optInt("bestStreak", 0))
            }

            if (root.has("history")) {
                val h = root.getJSONObject("history")
                val keys = h.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.startsWith("dose_") || key.startsWith("tgt_") || key.startsWith("water_")) {
                        editor.putInt(key, h.optInt(key, 0))
                    }
                }
            }

            if (root.has("learnedTimes")) {
                val lt = root.getJSONObject("learnedTimes")
                val keys = lt.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.startsWith(KEY_LEARN_PREFIX)) {
                        val value = lt.optString(key, "")
                        if (value.isNotBlank()) {
                            editor.putString(key, value)
                        }
                    }
                }
            }

            if (root.has("doseMeta")) {
                val dm = root.getJSONObject("doseMeta")
                val keys = dm.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.startsWith("dtime_") || key.startsWith("bsub_")) {
                        val value = dm.optString(key, "")
                        if (value.isNotBlank()) {
                            editor.putString(key, value)
                        }
                    }
                }
            }

            if (root.has("barcodeCache")) {
                val bc = root.optJSONObject("barcodeCache")
                if (bc != null) {
                    editor.putString(KEY_BARCODE_CACHE, bc.toString())
                }
            }

            val fArr = root.optJSONArray("frozenDates")
            if (fArr != null) {
                val fSet = mutableSetOf<String>()
                for (i in 0 until fArr.length()) {
                    val v = fArr.optString(i, "").trim()
                    if (v.isNotBlank()) fSet.add(v)
                }
                editor.putStringSet(KEY_FROZEN_DATES, fSet)
            }
            val tStart = root.optString("travelModeStart", "").trim()
            if (tStart.isNotBlank()) {
                editor.putString(KEY_TRAVEL_MODE_START, tStart)
            } else {
                editor.remove(KEY_TRAVEL_MODE_START)
            }

            editor.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun serializeSupplement(item: SupplementItem): JSONObject {
        val daysArr = JSONArray()
        item.activeDays.sorted().forEach { daysArr.put(it) }
        val blocksArr = JSONArray()
        item.orderedTimeBlocks().forEach { blocksArr.put(it.key) }
        val bundledArr = JSONArray()
        item.bundledItems.take(MAX_BUNDLED_ITEMS).forEach { sub ->
            bundledArr.put(JSONObject().apply {
                put("id", sub.id)
                put("name", sub.name)
                put("doseHint", sub.doseHint)
                put("unitsPerIntake", sub.effectiveUnitsPerIntake())
                put("stockEnabled", sub.stockEnabled)
                put("stockRemaining", sub.stockRemaining.coerceAtLeast(0))
                put("stockCapacity", maxOf(sub.stockCapacity, sub.stockRemaining, 1))
                put("stockUnit", sub.stockUnit.ifBlank { "kaps." })
                put("barcode", sub.barcode)
                put("ingredientsNote", sub.ingredientsNote)
            })
        }
        return JSONObject().apply {
            put("id", item.id)
            put("name", item.name)
            put("icon", item.icon)
            put("targetPerDay", item.targetPerDay.coerceIn(MIN_TARGET, MAX_TARGET))
            put("hints", item.hints)
            put("reminderTimes", item.reminderTimes)
            put("activeDays", daysArr)
            put("timeBlocks", blocksArr)
            put("stockEnabled", item.stockEnabled)
            put("stockRemaining", item.stockRemaining.coerceAtLeast(0))
            put("stockCapacity", maxOf(item.stockCapacity, item.stockRemaining, 1))
            put("stockUnit", item.stockUnit.ifBlank { "porcji" })
            put("lowStockDays", item.lowStockDays.coerceIn(1, 30))
            put("barcode", item.barcode)
            put("ingredientsNote", item.ingredientsNote)
            put("bundledItems", bundledArr)
            put("widgetShortName", item.widgetShortName)
            put("cycleMode", item.cycleMode.key)
            put("cycleOnWeeks", item.cycleOnWeeks.coerceIn(1, 52))
            put("cycleOffWeeks", item.cycleOffWeeks.coerceIn(1, 26))
            put("cycleStartDate", item.cycleStartDate)
            put("cycleSeasonStartMonth", item.cycleSeasonStartMonth.coerceIn(1, 12))
            put("cycleSeasonEndMonth", item.cycleSeasonEndMonth.coerceIn(1, 12))
        }
    }

    private fun parseSupplement(obj: JSONObject): SupplementItem {
        val daysSet = mutableSetOf<Int>()
        val daysArr = obj.optJSONArray("activeDays")
        if (daysArr != null && daysArr.length() > 0) {
            for (i in 0 until daysArr.length()) {
                val d = daysArr.optInt(i, -1)
                if (d in 1..7) daysSet.add(d)
            }
        }
        if (daysSet.isEmpty()) daysSet.addAll(1..7)

        val id = obj.optString("id", "sup_${System.currentTimeMillis()}")
        val name = obj.optString("name", "Suplement")
        val icon = obj.optString("icon", "💊")
        val target = obj.optInt("targetPerDay", 1).coerceIn(MIN_TARGET, MAX_TARGET)
        val hints = obj.optString("hints", "")
        val reminders = obj.optString("reminderTimes", "")

        val blocksSet = mutableSetOf<TimeOfDayBlock>()
        val blocksArr = obj.optJSONArray("timeBlocks")
        if (blocksArr != null && blocksArr.length() > 0) {
            for (i in 0 until blocksArr.length()) {
                TimeOfDayBlock.fromKey(blocksArr.optString(i))?.let { blocksSet.add(it) }
            }
        }
        if (blocksSet.isEmpty()) {
            blocksSet.addAll(
                SupplementItem.inferDefaultTimeBlocks(id, name, icon, target, hints, reminders)
            )
        }

        val stockRem = obj.optInt("stockRemaining", 60).coerceAtLeast(0)
        val stockCap = obj.optInt("stockCapacity", maxOf(stockRem, 60)).coerceAtLeast(maxOf(stockRem, 1))

        val bundledList = mutableListOf<BundledSupplement>()
        val bundledArr = obj.optJSONArray("bundledItems")
        if (bundledArr != null) {
            for (i in 0 until minOf(bundledArr.length(), MAX_BUNDLED_ITEMS)) {
                val bObj = bundledArr.optJSONObject(i) ?: continue
                val bName = bObj.optString("name", "").trim()
                if (bName.isBlank()) continue
                val bRem = bObj.optInt("stockRemaining", 60).coerceAtLeast(0)
                val bCap = bObj.optInt("stockCapacity", maxOf(bRem, 60)).coerceAtLeast(maxOf(bRem, 1))
                bundledList.add(
                    BundledSupplement(
                        id = bObj.optString("id", "sub_${System.currentTimeMillis()}_$i"),
                        name = bName,
                        doseHint = bObj.optString("doseHint", ""),
                        unitsPerIntake = bObj.optInt("unitsPerIntake", 1).coerceIn(1, 20),
                        stockEnabled = bObj.optBoolean("stockEnabled", false),
                        stockRemaining = bRem,
                        stockCapacity = bCap,
                        stockUnit = bObj.optString("stockUnit", "kaps.").ifBlank { "kaps." },
                        barcode = bObj.optString("barcode", ""),
                        ingredientsNote = bObj.optString("ingredientsNote", "")
                    )
                )
            }
        }

        return SupplementItem(
            id = id,
            name = name,
            icon = icon,
            targetPerDay = target,
            hints = hints,
            reminderTimes = reminders,
            activeDays = daysSet,
            timeBlocks = blocksSet,
            stockEnabled = obj.optBoolean("stockEnabled", false),
            stockRemaining = stockRem,
            stockCapacity = stockCap,
            stockUnit = obj.optString("stockUnit", "porcji").ifBlank { "porcji" },
            lowStockDays = obj.optInt("lowStockDays", 7).coerceIn(1, 30),
            barcode = obj.optString("barcode", ""),
            ingredientsNote = obj.optString("ingredientsNote", ""),
            bundledItems = bundledList,
            widgetShortName = obj.optString("widgetShortName", "").trim(),
            cycleMode = CycleMode.fromKey(obj.optString("cycleMode", CycleMode.NONE.key)),
            cycleOnWeeks = obj.optInt("cycleOnWeeks", 8).coerceIn(1, 52),
            cycleOffWeeks = obj.optInt("cycleOffWeeks", 2).coerceIn(1, 26),
            cycleStartDate = obj.optString("cycleStartDate", "").trim(),
            cycleSeasonStartMonth = obj.optInt("cycleSeasonStartMonth", 10).coerceIn(1, 12),
            cycleSeasonEndMonth = obj.optInt("cycleSeasonEndMonth", 4).coerceIn(1, 12)
        )
    }

    // =========================================================================
    // OCHRONA PRZED PRZYPADKOWYM RESETEM (OPCJA 2) I COFNIJ NA WIDGECIE (OPCJA 3)
    // =========================================================================

    fun armPendingWidgetReset(
        supplementId: String,
        date: LocalDate = LocalDate.now(),
        durationMs: Long = WIDGET_RESET_CONFIRM_MS
    ): Long {
        val expiresAt = System.currentTimeMillis() + durationMs
        val obj = JSONObject().apply {
            put("id", supplementId)
            put("date", date.format(dateFormatter))
            put("expiresAt", expiresAt)
        }
        prefs.edit().putString(KEY_WIDGET_PENDING_RESET, obj.toString()).apply()
        return expiresAt
    }

    fun getPendingWidgetResetExpiryMillis(date: LocalDate = LocalDate.now()): Long? {
        val raw = prefs.getString(KEY_WIDGET_PENDING_RESET, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val savedDate = obj.optString("date", "")
            val expiresAt = obj.optLong("expiresAt", 0L)
            if (savedDate == date.format(dateFormatter) && expiresAt > System.currentTimeMillis()) {
                expiresAt
            } else {
                prefs.edit().remove(KEY_WIDGET_PENDING_RESET).apply()
                null
            }
        } catch (_: Exception) {
            prefs.edit().remove(KEY_WIDGET_PENDING_RESET).apply()
            null
        }
    }

    fun getActivePendingResetSupplementId(date: LocalDate = LocalDate.now()): String? {
        val raw = prefs.getString(KEY_WIDGET_PENDING_RESET, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val supId = obj.optString("id", "").trim()
            val savedDate = obj.optString("date", "")
            val expiresAt = obj.optLong("expiresAt", 0L)
            if (supId.isNotBlank() && savedDate == date.format(dateFormatter) && expiresAt > System.currentTimeMillis()) {
                supId
            } else {
                prefs.edit().remove(KEY_WIDGET_PENDING_RESET).apply()
                null
            }
        } catch (_: Exception) {
            prefs.edit().remove(KEY_WIDGET_PENDING_RESET).apply()
            null
        }
    }

    fun clearPendingWidgetReset() {
        prefs.edit().remove(KEY_WIDGET_PENDING_RESET).apply()
    }

    fun captureItemUndoBeforeChange(
        supplementId: String,
        plannedAfterCount: Int,
        date: LocalDate = LocalDate.now()
    ): WidgetUndoItemSnapshot? {
        val item = getSupplementById(supplementId) ?: return null
        val target = getTargetForDate(item, date)
        val prevCount = getCount(supplementId, date)
        val afterCount = plannedAfterCount.coerceIn(0, target)
        val prevTimes = mutableMapOf<Int, String>()
        val prevSamples = mutableMapOf<Int, Int>()
        for (idx in 0 until prevCount) {
            getDoseTimeLabel(supplementId, idx, date)?.let { prevTimes[idx] = it }
            getLearnedSampleMinute(supplementId, idx, date)?.let { prevSamples[idx] = it }
        }
        val delta = afterCount - prevCount
        val prevParentStock = if (item.stockEnabled) item.stockRemaining else null
        val afterParentStock = if (item.stockEnabled) (item.stockRemaining - delta).coerceAtLeast(0) else null
        val prevBundledStocks = mutableMapOf<String, Int>()
        val afterBundledStocks = mutableMapOf<String, Int>()
        item.bundledItems.forEach { sub ->
            if (sub.stockEnabled) {
                prevBundledStocks[sub.id] = sub.stockRemaining
                val stepDelta = delta * sub.effectiveUnitsPerIntake()
                afterBundledStocks[sub.id] = (sub.stockRemaining - stepDelta).coerceAtLeast(0)
            }
        }
        return WidgetUndoItemSnapshot(
            supplementId = supplementId,
            prevCount = prevCount,
            afterCount = afterCount,
            prevTimeLabels = prevTimes,
            prevSampleMinutes = prevSamples,
            prevParentStock = prevParentStock,
            afterParentStock = afterParentStock,
            prevBundledStocks = prevBundledStocks,
            afterBundledStocks = afterBundledStocks
        )
    }

    fun saveWidgetUndoSnapshot(snapshot: WidgetUndoSnapshot) {
        val itemsArr = JSONArray()
        snapshot.items.forEach { itemSnap ->
            val timesObj = JSONObject()
            itemSnap.prevTimeLabels.forEach { (k, v) -> timesObj.put(k.toString(), v) }
            val samplesObj = JSONObject()
            itemSnap.prevSampleMinutes.forEach { (k, v) -> samplesObj.put(k.toString(), v) }
            val prevBStockObj = JSONObject()
            itemSnap.prevBundledStocks.forEach { (k, v) -> prevBStockObj.put(k, v) }
            val afterBStockObj = JSONObject()
            itemSnap.afterBundledStocks.forEach { (k, v) -> afterBStockObj.put(k, v) }

            itemsArr.put(JSONObject().apply {
                put("supplementId", itemSnap.supplementId)
                put("prevCount", itemSnap.prevCount)
                put("afterCount", itemSnap.afterCount)
                put("prevTimeLabels", timesObj)
                put("prevSampleMinutes", samplesObj)
                if (itemSnap.prevParentStock != null) put("prevParentStock", itemSnap.prevParentStock)
                if (itemSnap.afterParentStock != null) put("afterParentStock", itemSnap.afterParentStock)
                put("prevBundledStocks", prevBStockObj)
                put("afterBundledStocks", afterBStockObj)
            })
        }
        val root = JSONObject().apply {
            put("type", snapshot.type)
            put("dateStr", snapshot.dateStr)
            put("shortTitle", snapshot.shortTitle)
            put("expiresAtMillis", snapshot.expiresAtMillis)
            put("items", itemsArr)
            put("prevWaterMl", snapshot.prevWaterMl)
            put("afterWaterMl", snapshot.afterWaterMl)
        }
        prefs.edit().putString(KEY_WIDGET_UNDO_SNAPSHOT, root.toString()).apply()
    }

    fun getActiveWidgetUndoSnapshot(date: LocalDate = LocalDate.now()): WidgetUndoSnapshot? {
        val raw = prefs.getString(KEY_WIDGET_UNDO_SNAPSHOT, null) ?: return null
        return try {
            val root = JSONObject(raw)
            val dateStr = root.optString("dateStr", "")
            val expiresAt = root.optLong("expiresAtMillis", 0L)
            if (dateStr != date.format(dateFormatter) || expiresAt <= System.currentTimeMillis()) {
                prefs.edit().remove(KEY_WIDGET_UNDO_SNAPSHOT).apply()
                return null
            }
            val itemsList = mutableListOf<WidgetUndoItemSnapshot>()
            val itemsArr = root.optJSONArray("items")
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.optJSONObject(i) ?: continue
                    val supId = obj.optString("supplementId", "").trim()
                    if (supId.isBlank()) continue
                    val prevTimes = mutableMapOf<Int, String>()
                    obj.optJSONObject("prevTimeLabels")?.let { tObj ->
                        val keys = tObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val idx = k.toIntOrNull() ?: continue
                            val v = tObj.optString(k, "")
                            if (v.isNotBlank()) prevTimes[idx] = v
                        }
                    }
                    val prevSamples = mutableMapOf<Int, Int>()
                    obj.optJSONObject("prevSampleMinutes")?.let { sObj ->
                        val keys = sObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val idx = k.toIntOrNull() ?: continue
                            val v = sObj.optInt(k, -1)
                            if (v in 0..1439) prevSamples[idx] = v
                        }
                    }
                    val prevBStock = mutableMapOf<String, Int>()
                    obj.optJSONObject("prevBundledStocks")?.let { bObj ->
                        val keys = bObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            prevBStock[k] = bObj.optInt(k, 0)
                        }
                    }
                    val afterBStock = mutableMapOf<String, Int>()
                    obj.optJSONObject("afterBundledStocks")?.let { bObj ->
                        val keys = bObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            afterBStock[k] = bObj.optInt(k, 0)
                        }
                    }
                    itemsList.add(
                        WidgetUndoItemSnapshot(
                            supplementId = supId,
                            prevCount = obj.optInt("prevCount", 0),
                            afterCount = obj.optInt("afterCount", 0),
                            prevTimeLabels = prevTimes,
                            prevSampleMinutes = prevSamples,
                            prevParentStock = if (obj.has("prevParentStock")) obj.optInt("prevParentStock") else null,
                            afterParentStock = if (obj.has("afterParentStock")) obj.optInt("afterParentStock") else null,
                            prevBundledStocks = prevBStock,
                            afterBundledStocks = afterBStock
                        )
                    )
                }
            }
            WidgetUndoSnapshot(
                type = root.optString("type", "dose"),
                dateStr = dateStr,
                shortTitle = root.optString("shortTitle", "Cofnij"),
                expiresAtMillis = expiresAt,
                items = itemsList,
                prevWaterMl = root.optInt("prevWaterMl", 0),
                afterWaterMl = root.optInt("afterWaterMl", 0)
            )
        } catch (_: Exception) {
            prefs.edit().remove(KEY_WIDGET_UNDO_SNAPSHOT).apply()
            null
        }
    }

    fun clearWidgetUndoSnapshot() {
        prefs.edit().remove(KEY_WIDGET_UNDO_SNAPSHOT).apply()
    }

    fun pruneExpiredWidgetTransientState(date: LocalDate = LocalDate.now()) {
        getActivePendingResetSupplementId(date)
        getActiveWidgetUndoSnapshot(date)
    }

    fun getNextWidgetTransientExpiryMillis(date: LocalDate = LocalDate.now()): Long? {
        val resetExp = getPendingWidgetResetExpiryMillis(date)
        val undoExp = getActiveWidgetUndoSnapshot(date)?.expiresAtMillis
        return listOfNotNull(resetExp, undoExp).minOrNull()
    }

    fun applyWidgetUndo(date: LocalDate = LocalDate.now()): Boolean {
        val snap = getActiveWidgetUndoSnapshot(date) ?: return false
        clearWidgetUndoSnapshot()
        clearPendingWidgetReset()

        if (snap.type == "water") {
            setWaterIntakeMl(snap.prevWaterMl, date)
            return true
        }

        if (snap.items.isEmpty()) return false
        snap.items.forEach { entry ->
            val currentItem = getSupplementById(entry.supplementId) ?: return@forEach
            val target = getTargetForDate(currentItem, date)
            // Przywroc liczbe dawek bez dopisywania nowej probki uczenia (i bez nieprawidlowej korekty zapasu ponizej)
            setCount(
                supplementId = entry.supplementId,
                newCount = entry.prevCount,
                date = date,
                adjustStock = false,
                recordLearningTime = false
            )
            // Dokladne przywrocenie godzin na kafelku i probek uczenia
            val editor = prefs.edit()
            for (idx in 0 until maxOf(entry.prevCount, entry.afterCount, target)) {
                val restoredTime = entry.prevTimeLabels[idx]
                if (idx < entry.prevCount && restoredTime != null) {
                    editor.putString(doseTimeKey(entry.supplementId, date, idx), restoredTime)
                } else {
                    editor.remove(doseTimeKey(entry.supplementId, date, idx))
                }
            }
            editor.apply()

            for (idx in 0 until maxOf(entry.prevCount, entry.afterCount, target)) {
                val restoredMin = entry.prevSampleMinutes[idx]
                if (idx < entry.prevCount && restoredMin != null) {
                    setLearnedSampleMinute(entry.supplementId, idx, date, restoredMin)
                } else if (idx >= entry.prevCount) {
                    removeIntakeTimeSample(entry.supplementId, idx, date)
                }
            }

            // Dokladne przywrocenie zapasu (zabezpieczone sprawdzeniem CAS przed nadpisaniem recznej edycji)
            val freshItem = getSupplementById(entry.supplementId) ?: return@forEach
            var changedStock = false
            var newParentStock = freshItem.stockRemaining
            if (freshItem.stockEnabled && entry.prevParentStock != null && entry.afterParentStock != null) {
                if (freshItem.stockRemaining == entry.afterParentStock) {
                    newParentStock = entry.prevParentStock.coerceAtLeast(0)
                    changedStock = true
                }
            }
            val newBundled = freshItem.bundledItems.map { sub ->
                val prevS = entry.prevBundledStocks[sub.id]
                val afterS = entry.afterBundledStocks[sub.id]
                if (sub.stockEnabled && prevS != null && afterS != null && sub.stockRemaining == afterS) {
                    changedStock = true
                    sub.copy(stockRemaining = prevS.coerceAtLeast(0))
                } else {
                    sub
                }
            }
            if (changedStock) {
                upsertSupplement(freshItem.copy(stockRemaining = newParentStock, bundledItems = newBundled))
            }
        }
        return true
    }

    fun getDoseTimeLabel(
        supplementId: String,
        doseIndex: Int,
        date: LocalDate = LocalDate.now()
    ): String? {
        return prefs.getString(doseTimeKey(supplementId, date, doseIndex), null)
            ?.takeIf { it.isNotBlank() }
    }

    fun getLastDoseTimeLabel(
        supplementId: String,
        date: LocalDate = LocalDate.now()
    ): String? {
        val count = getCount(supplementId, date)
        if (count <= 0) return null
        for (idx in (count - 1) downTo 0) {
            val lbl = getDoseTimeLabel(supplementId, idx, date)
            if (lbl != null) return lbl
        }
        return null
    }

    fun getDoseTimeLabelsForDate(
        supplementId: String,
        date: LocalDate = LocalDate.now()
    ): List<String> {
        val count = getCount(supplementId, date)
        if (count <= 0) return emptyList()
        return (0 until count).mapNotNull { idx -> getDoseTimeLabel(supplementId, idx, date) }
    }

    private fun doseKey(id: String, date: LocalDate) = "dose_${id}_${date.format(dateFormatter)}"
    private fun targetKey(id: String, date: LocalDate) = "tgt_${id}_${date.format(dateFormatter)}"
    private fun doseTimeKey(id: String, date: LocalDate, doseIndex: Int) =
        "dtime_${id}_${date.format(dateFormatter)}_$doseIndex"
    private fun bundleSubKey(id: String, date: LocalDate) =
        "bsub_${id}_${date.format(dateFormatter)}"

    companion object {
        private const val PREFS_NAME = "suple_widget_prefs"
        private const val KEY_SUPPLEMENTS_JSON = "supplements_json_v3"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_OPACITY_PERCENT = "opacity_percent"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_SMART_REMINDERS_ENABLED = "smart_reminders_enabled"
        private const val KEY_GROUP_CHECKIN_ENABLED = "group_checkin_enabled"
        private const val KEY_INTERACTION_HINTS_ENABLED = "interaction_hints_enabled"
        private const val KEY_FESTIVE_ANIMATIONS_ENABLED = "festive_animations_enabled"
        private const val KEY_WIDGET_SCALE_MODE = "widget_scale_mode"
        private const val KEY_AUTO_SEASONAL_THEME = "auto_seasonal_theme"
        private const val KEY_SEASONAL_THEME_MODE = "seasonal_theme_mode_v1"
        private const val KEY_WEEKLY_SUMMARY_ENABLED = "weekly_summary_enabled"
        private const val KEY_WATER_TRACKER_ENABLED = "water_tracker_enabled"
        private const val KEY_WATER_DAILY_GOAL_ML = "water_daily_goal_ml"
        private const val KEY_WATER_STEP_ML = "water_step_ml"
        private const val KEY_VISUAL_DUE_HIGHLIGHT_ENABLED = "visual_due_highlight_enabled"
        private const val KEY_VISUAL_DUE_ONLY_KNOWN_TIME = "visual_due_only_known_time_enabled"
        private const val KEY_EXPERIMENTAL_LIQUID_GLASS = "experimental_liquid_glass_enabled"
        private const val KEY_WIDGET_BORDERLESS = "widget_borderless_v1"
        private const val KEY_WIDGET_DYNAMIC_COLORS = "widget_dynamic_colors_v1"
        private const val KEY_WIDGET_BOTTOM_BAR_MODE = "widget_bottom_bar_mode_v1"
        private const val KEY_WIDGET_PENDING_RESET = "widget_pending_reset_v1"
        private const val KEY_WIDGET_UNDO_SNAPSHOT = "widget_undo_snapshot_v1"
        private const val KEY_BARCODE_CACHE = "barcode_local_cache_v1"
        private const val KEY_FROZEN_DATES = "frozen_dates_v1"
        private const val KEY_TRAVEL_MODE_START = "travel_mode_start_v1"
        private const val KEY_BEST_STREAK = "best_streak"
        private const val KEY_LEARN_PREFIX = "learn_"
        private const val KEY_LEARN_MIGRATED_V2 = "learning_schema_v2_migrated"
        private const val KEY_WIDGET_PROMPT_DISMISSED = "onboarding_widget_prompt_dismissed_v1"
        private const val KEY_NOTIFICATION_PROMPT_SHOWN = "onboarding_notification_prompt_shown_v1"
        private const val BUCKET_WEEKDAY = "wd"
        private const val BUCKET_WEEKEND = "we"

        const val ID_VITAMINS = "vitamins"
        const val ID_CREATINE = "creatine"

        const val MIN_TARGET = 1
        const val MAX_TARGET = 6
        const val MAX_SUPPLEMENTS = 30
        const val WIDGET_MAX_SLOTS = 4
        const val MAX_MONTHLY_FREEZES = 2
        const val MAX_BUNDLED_ITEMS = 15

        const val MIN_WEEKDAY_SAMPLES = 5
        const val MIN_WEEKEND_SAMPLES = 3
        const val MAX_LEARNING_SAMPLES = 14
        const val OUTLIER_WINDOW_MINUTES = 180
        const val MIGRATION_CORRUPT_SPREAD_MINUTES = 360
        const val SMART_BUFFER_MINUTES = 15
        const val WIDGET_RESET_CONFIRM_MS = 4500L
        const val WIDGET_UNDO_WINDOW_MS = 10000L
    }
}
