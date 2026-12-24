package pl.suplewidget.app

import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

enum class IngredientTag(val displayName: String) {
    IRON("Żelazo"),
    ZINC("Cynk"),
    CALCIUM("Wapń"),
    MAGNESIUM("Magnez"),
    COPPER("Miedź"),
    VIT_D("Witamina D3"),
    VIT_K("Witamina K2"),
    VIT_C("Witamina C"),
    VIT_B("Witaminy B"),
    MULTIVITAMIN("Multiwitamina"),
    OMEGA3("Omega-3"),
    CREATINE("Kreatyna"),
    CAFFEINE("Kofeina / Pobudzające"),
    ASHWAGANDHA("Ashwagandha"),
    MELATONIN("Melatonina"),
    COLLAGEN("Kolagen"),
    PROBIOTIC("Probiotyk"),
    PROTEIN("Białko"),
    ELECTROLYTES("Elektrolity"),
    CURCUMIN("Kurkumina"),
    SELENIUM("Selen")
}

enum class InteractionSeverity {
    CONFLICT,
    TIMING_TIP,
    SYNERGY
}

data class InteractionFinding(
    val severity: InteractionSeverity,
    val title: String,
    val description: String,
    val block: TimeOfDayBlock? = null,
    val primaryItemId: String? = null,
    val secondaryItemId: String? = null,
    val suggestedMoveBlock: TimeOfDayBlock? = null
)

enum class TrackedNutrient(
    val displayName: String,
    val unit: String,
    val dailyLimit: Double,
    val limitNote: String
) {
    VIT_D("Witamina D3", "IU", 4000.0, "Górny bezpieczny limit dla dorosłych (EFSA): 4000 IU / dzień."),
    ZINC("Cynk", "mg", 25.0, "Górny limit EFSA: 25 mg / dzień. Nadmiar może obniżać poziom miedzi."),
    VIT_B6("Witamina B6", "mg", 12.0, "Zaktualizowany limit EFSA: 12 mg / dzień przy długotrwałym stosowaniu."),
    MAGNESIUM("Magnez (supl.)", "mg", 350.0, "Wysoka dawka magnezu z suplementów (>350 mg/d) może działać przeczyszczająco."),
    IRON("Żelazo", "mg", 45.0, "Nie przekraczaj 45 mg / dzień bez zaleceń lekarza i badań krwi."),
    SELENIUM("Selen", "µg", 255.0, "Górny limit EFSA: 255 µg / dzień."),
    VIT_C("Witamina C", "mg", 2000.0, "Powyżej 2000 mg / dzień rośnie ryzyko podrażnienia żołądka."),
    CAFFEINE("Kofeina", "mg", 400.0, "Bezpieczny limit dzienny EFSA dla dorosłych: 400 mg (ok. 4 filiżanki kawy)."),
    CALCIUM("Wapń", "mg", 2500.0, "Górny limit dzienny: 2500 mg (łącznie z dietą)."),
    VIT_A("Witamina A", "µg", 3000.0, "Górny limit EFSA: 3000 µg (RE) / dzień.")
}

data class NutrientSourceEntry(
    val sourceLabel: String,
    val amount: Double?
)

data class IngredientOverlapSummary(
    val nutrient: TrackedNutrient,
    val totalAmount: Double,
    val hasParsedAmount: Boolean,
    val sources: List<NutrientSourceEntry>
) {
    val isDuplicated: Boolean get() = sources.size >= 2
    val isOverLimit: Boolean get() = hasParsedAmount && totalAmount > nutrient.dailyLimit
    val isNearLimit: Boolean get() = hasParsedAmount && !isOverLimit && totalAmount >= nutrient.dailyLimit * 0.85

    fun formattedTotal(): String {
        val rounded = if (totalAmount >= 100.0 || totalAmount % 1.0 == 0.0) {
            totalAmount.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", totalAmount)
        }
        return "$rounded ${nutrient.unit}"
    }

    fun formattedLimit(): String {
        val lim = nutrient.dailyLimit.toInt()
        return "$lim ${nutrient.unit}"
    }

    fun limitPercent(): Int {
        if (!hasParsedAmount || nutrient.dailyLimit <= 0.0) return 0
        return ((totalAmount / nutrient.dailyLimit) * 100.0).toInt().coerceIn(0, 200)
    }
}

data class StackInteractionReport(
    val conflicts: List<InteractionFinding>,
    val synergies: List<InteractionFinding>,
    val tips: List<InteractionFinding>,
    val detectedByItem: Map<String, Set<IngredientTag>>,
    val overlaps: List<IngredientOverlapSummary> = emptyList()
) {
    val hasConflicts: Boolean get() = conflicts.isNotEmpty()
    val limitWarnings: List<IngredientOverlapSummary> get() = overlaps.filter { it.isOverLimit }
    val duplicatedNutrients: List<IngredientOverlapSummary> get() = overlaps.filter { it.isDuplicated }
    val hasLimitWarnings: Boolean get() = limitWarnings.isNotEmpty()
    val totalInsights: Int get() = conflicts.size + synergies.size + tips.size + limitWarnings.size
}

object SupplementInteractionEngine {

    fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val noDiacritics = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noDiacritics
            .replace('ł', 'l')
            .replace('Ł', 'l')
            .lowercase(Locale.ROOT)
    }

    fun detectTags(item: SupplementItem): Set<IngredientTag> {
        val bundleText = item.bundledItems.joinToString(" ") {
            "${it.name} ${it.doseHint} ${it.ingredientsNote}"
        }
        return detectTagsFromText("${item.name} ${item.hints} ${item.ingredientsNote} $bundleText")
    }

    fun detectTagsForSubItem(sub: BundledSupplement): Set<IngredientTag> {
        return detectTagsFromText("${sub.name} ${sub.doseHint} ${sub.ingredientsNote}")
    }

    fun detectTagsFromText(rawText: String): Set<IngredientTag> {
        val n = normalizeText(rawText)
        val tags = mutableSetOf<IngredientTag>()

        fun hasWord(vararg tokens: String): Boolean {
            return tokens.any { token ->
                Regex("(^|[^a-z0-9])$token($|[^a-z0-9])").containsMatchIn(n)
            }
        }

        if (n.contains("zelaz") || n.contains("iron") || n.contains("ferr") || hasWord("fe")) {
            tags.add(IngredientTag.IRON)
        }
        if (n.contains("cynk") || n.contains("zinc") || n.contains("zmb") || n.contains("zma") || hasWord("zn")) {
            tags.add(IngredientTag.ZINC)
        }
        if (n.contains("wapn") || n.contains("calcium") || n.contains("ca+")) {
            tags.add(IngredientTag.CALCIUM)
        }
        if (n.contains("magnez") || n.contains("magnesium") || n.contains("zmb") || n.contains("zma") || hasWord("mg")) {
            tags.add(IngredientTag.MAGNESIUM)
        }
        if (n.contains("miedz") || n.contains("copper")) {
            tags.add(IngredientTag.COPPER)
        }
        if (n.contains("witamina d") || n.contains("wit d") || n.contains("wit. d") || n.contains("vitamin d") || hasWord("d3", "adek")) {
            tags.add(IngredientTag.VIT_D)
        }
        if (n.contains("witamina k") || n.contains("wit k") || hasWord("k2", "mk7", "mk-7", "adek")) {
            tags.add(IngredientTag.VIT_K)
        }
        if (n.contains("witamina c") || n.contains("wit c") || n.contains("wit. c") || n.contains("vitamin c") || n.contains("askorbin")) {
            tags.add(IngredientTag.VIT_C)
        }
        if (n.contains("witamina b") || n.contains("witaminy b") || n.contains("b-complex") || n.contains("b complex") || hasWord("b6", "b12")) {
            tags.add(IngredientTag.VIT_B)
        }
        if (n.contains("multiwit") || n.contains("multivit") || n.contains("witaminy") || n.contains("vita-min") || n.contains("complex wit")) {
            tags.add(IngredientTag.MULTIVITAMIN)
        }
        if (n.contains("omega") || n.contains("tran") || n.contains("olej rybi") || n.contains("fish oil") || hasWord("epa", "dha")) {
            tags.add(IngredientTag.OMEGA3)
        }
        if (n.contains("kreatyn") || n.contains("creatin") || n.contains("monohydrat") || n.contains("jablczan")) {
            tags.add(IngredientTag.CREATINE)
        }
        if (n.contains("kofein") || n.contains("caffein") || n.contains("przedtrening") || n.contains("pre-workout") || n.contains("preworkout") || n.contains("guarana") || n.contains("kawa")) {
            tags.add(IngredientTag.CAFFEINE)
        }
        if (n.contains("ashwagand") || n.contains("witania")) {
            tags.add(IngredientTag.ASHWAGANDHA)
        }
        if (n.contains("melatonin")) {
            tags.add(IngredientTag.MELATONIN)
        }
        if (n.contains("kolagen") || n.contains("collagen")) {
            tags.add(IngredientTag.COLLAGEN)
        }
        if (n.contains("probiot") || n.contains("lactobac") || n.contains("bifidobac")) {
            tags.add(IngredientTag.PROBIOTIC)
        }
        if (n.contains("bialk") || n.contains("whey") || n.contains("protein") || hasWord("wpc", "wpi")) {
            tags.add(IngredientTag.PROTEIN)
        }
        if (n.contains("elektrolit") || n.contains("izoton")) {
            tags.add(IngredientTag.ELECTROLYTES)
        }
        if (n.contains("kurkum") || n.contains("curcum")) {
            tags.add(IngredientTag.CURCUMIN)
        }
        if (n.contains("selen")) {
            tags.add(IngredientTag.SELENIUM)
        }

        return tags
    }

    fun analyzeStack(allItems: List<SupplementItem>, date: LocalDate = LocalDate.now()): StackInteractionReport {
        val items = allItems.filter { it.isCycleOn(date) }
        val tagMap = allItems.associate { it.id to detectTags(it) }
        val conflicts = mutableListOf<InteractionFinding>()
        val synergies = mutableListOf<InteractionFinding>()
        val tips = mutableListOf<InteractionFinding>()
        val seenKeys = mutableSetOf<String>()

        fun addUnique(list: MutableList<InteractionFinding>, key: String, finding: InteractionFinding) {
            if (seenKeys.add(key)) list.add(finding)
        }

        // 0. Analiza par WEWNATRZ tego samego zestawu (zawsze brane w jednej chwili!)
        items.forEach { parent ->
            val subs = parent.bundledItems
            if (subs.size >= 2) {
                val subTagMap = subs.associate { it.id to detectTagsForSubItem(it) }
                val primaryBlock = parent.orderedTimeBlocks().firstOrNull()

                for (i in subs.indices) {
                    for (j in i + 1 until subs.size) {
                        val sa = subs[i]
                        val sb = subs[j]
                        val tA = subTagMap[sa.id].orEmpty()
                        val tB = subTagMap[sb.id].orEmpty()
                        if (tA.isEmpty() || tB.isEmpty()) continue

                        fun matchSub(x: IngredientTag, y: IngredientTag): Pair<BundledSupplement, BundledSupplement>? {
                            return when {
                                tA.contains(x) && tB.contains(y) -> Pair(sa, sb)
                                tA.contains(y) && tB.contains(x) -> Pair(sb, sa)
                                else -> null
                            }
                        }

                        fun addIntraConflict(code: String, pair: Pair<BundledSupplement, BundledSupplement>, reason: String) {
                            addUnique(
                                conflicts,
                                "intra_${code}_${parent.id}_${sa.id}_${sb.id}",
                                InteractionFinding(
                                    severity = InteractionSeverity.CONFLICT,
                                    title = "W zestawie „${parent.name}”: ${pair.first.name} + ${pair.second.name}",
                                    description = "$reason Oba są podpięte pod jeden kafelek — lepiej przenieść jeden z nich do osobnego kafelka na inną porę dnia.",
                                    block = primaryBlock,
                                    primaryItemId = parent.id
                                )
                            )
                        }

                        fun addIntraSynergy(code: String, pair: Pair<BundledSupplement, BundledSupplement>, reason: String) {
                            addUnique(
                                synergies,
                                "intra_syn_${code}_${parent.id}_${sa.id}_${sb.id}",
                                InteractionFinding(
                                    severity = InteractionSeverity.SYNERGY,
                                    title = "Świetny zestaw „${parent.name}”: ${pair.first.name} + ${pair.second.name}",
                                    description = reason,
                                    block = primaryBlock,
                                    primaryItemId = parent.id
                                )
                            )
                        }

                        matchSub(IngredientTag.IRON, IngredientTag.ZINC)?.let {
                            addIntraConflict("fe_zn", it, "Żelazo i cynk konkurują o wchłanianie w jelicie.")
                        }
                        matchSub(IngredientTag.IRON, IngredientTag.CALCIUM)?.let {
                            addIntraConflict("fe_ca", it, "Wapń silnie ogranicza przyswajanie żelaza.")
                        }
                        matchSub(IngredientTag.IRON, IngredientTag.MAGNESIUM)?.let {
                            addIntraConflict("fe_mg", it, "Magnez może obniżać wchłanianie żelaza w jednej porcji.")
                        }
                        matchSub(IngredientTag.ZINC, IngredientTag.CALCIUM)?.let {
                            addIntraConflict("zn_ca", it, "Duże dawki wapnia utrudniają przyswajanie cynku.")
                        }
                        matchSub(IngredientTag.MAGNESIUM, IngredientTag.CALCIUM)?.let {
                            addIntraConflict("mg_ca", it, "Magnez i wapń w większych dawkach konkurują o wchłanianie.")
                        }
                        matchSub(IngredientTag.ZINC, IngredientTag.COPPER)?.let {
                            addIntraConflict("zn_cu", it, "Cynk ogranicza wchłanianie miedzi (warto zachować min. 2 godz. odstępu).")
                        }
                        matchSub(IngredientTag.CAFFEINE, IngredientTag.IRON)?.let {
                            addIntraConflict("caf_fe", it, "Kofeina mocno obniża wchłanianie żelaza.")
                        }
                        matchSub(IngredientTag.CAFFEINE, IngredientTag.MELATONIN)?.let {
                            addIntraConflict("caf_mel", it, "Kofeina i melatonina działają dokładnie przeciwstawnie.")
                        }
                        matchSub(IngredientTag.CAFFEINE, IngredientTag.ASHWAGANDHA)?.let {
                            addIntraConflict("caf_ash", it, "Pobudzającą kofeinę lepiej oddzielić od wyciszającej ashwagandhy.")
                        }

                        matchSub(IngredientTag.VIT_D, IngredientTag.OMEGA3)?.let {
                            addIntraSynergy("d_om", it, "Tłuszcze z Omega-3 poprawiają wchłanianie witaminy D3 — idealne połączenie w jednym pakiecie!")
                        }
                        matchSub(IngredientTag.MULTIVITAMIN, IngredientTag.OMEGA3)?.let {
                            addIntraSynergy("mv_om", it, "Kwasy Omega-3 wspierają wchłanianie witamin A, D, E i K w tym zestawie.")
                        }
                        matchSub(IngredientTag.VIT_D, IngredientTag.VIT_K)?.let {
                            addIntraSynergy("d_k", it, "Witamina K2 wspiera prawidłową gospodarkę wapniową przy witaminie D3.")
                        }
                        matchSub(IngredientTag.VIT_D, IngredientTag.MAGNESIUM)?.let {
                            addIntraSynergy("d_mg", it, "Magnez wspomaga aktywację witaminy D w organizmie.")
                        }
                        matchSub(IngredientTag.IRON, IngredientTag.VIT_C)?.let {
                            addIntraSynergy("fe_c", it, "Witamina C kilkukrotnie zwiększa przyswajanie żelaza — świetna para w jednym zestawie!")
                        }
                        matchSub(IngredientTag.MAGNESIUM, IngredientTag.VIT_B)?.let {
                            addIntraSynergy("mg_b", it, "Witamina B6 ułatwia wchłanianie i transport magnezu.")
                        }
                        matchSub(IngredientTag.COLLAGEN, IngredientTag.VIT_C)?.let {
                            addIntraSynergy("col_c", it, "Witamina C jest niezbędna do prawidłowej syntezy kolagenu.")
                        }
                        matchSub(IngredientTag.CREATINE, IngredientTag.PROTEIN)?.let {
                            addIntraSynergy("cre_pr", it, "Białko świetnie wspiera przyjmowanie kreatyny w jednym zestawie potreningowym.")
                        }
                    }
                }
            }
        }

        // 1. Analiza par suplementow
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                val a = items[i]
                val b = items[j]
                val tagsA = tagMap[a.id].orEmpty()
                val tagsB = tagMap[b.id].orEmpty()
                if (tagsA.isEmpty() || tagsB.isEmpty()) continue

                val sharedBlocks = a.orderedTimeBlocks().intersect(b.orderedTimeBlocks().toSet())

                fun matchesPair(t1: IngredientTag, t2: IngredientTag): Pair<SupplementItem, SupplementItem>? {
                    return when {
                        tagsA.contains(t1) && tagsB.contains(t2) -> Pair(a, b)
                        tagsA.contains(t2) && tagsB.contains(t1) -> Pair(b, a)
                        else -> null
                    }
                }

                // --- KONFLIKTY W TEJ SAMEJ PORZE DNIA ---
                if (sharedBlocks.isNotEmpty()) {
                    val block = sharedBlocks.first()

                    matchesPair(IngredientTag.IRON, IngredientTag.ZINC)?.let { (ironItem, zincItem) ->
                        val alt = pickAlternativeBlock(zincItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_iron_zinc_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${ironItem.name} + ${zincItem.name} (${block.emoji} ${block.label})",
                                description = "Żelazo i cynk konkurują o te same transportery w jelicie. Rozdziel je o min. 2–3 godz. (np. przenieś ${zincItem.name} na ${alt.emoji} ${alt.label}).",
                                block = block,
                                primaryItemId = ironItem.id,
                                secondaryItemId = zincItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.IRON, IngredientTag.CALCIUM)?.let { (ironItem, caItem) ->
                        val alt = pickAlternativeBlock(caItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_iron_ca_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${ironItem.name} + ${caItem.name} (${block.emoji} ${block.label})",
                                description = "Wapń silnie ogranicza wchłanianie żelaza. Weź je w osobnych porach dnia (np. ${caItem.name} na ${alt.emoji} ${alt.label}).",
                                block = block,
                                primaryItemId = ironItem.id,
                                secondaryItemId = caItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.IRON, IngredientTag.MAGNESIUM)?.let { (ironItem, mgItem) ->
                        val alt = pickAlternativeBlock(mgItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_iron_mg_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${ironItem.name} + ${mgItem.name} (${block.emoji} ${block.label})",
                                description = "Magnez może obniżać przyswajanie żelaza w jednej porcji. Lepiej brać ${ironItem.name} rano, a ${mgItem.name} przenieść na ${alt.emoji} ${alt.label}.",
                                block = block,
                                primaryItemId = ironItem.id,
                                secondaryItemId = mgItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.ZINC, IngredientTag.CALCIUM)?.let { (znItem, caItem) ->
                        val alt = pickAlternativeBlock(znItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_zn_ca_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${znItem.name} + ${caItem.name} (${block.emoji} ${block.label})",
                                description = "Duże dawki wapnia utrudniają wchłanianie cynku. Rozdziel je na różne pory dnia.",
                                block = block,
                                primaryItemId = caItem.id,
                                secondaryItemId = znItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.MAGNESIUM, IngredientTag.CALCIUM)?.let { (mgItem, caItem) ->
                        val alt = pickAlternativeBlock(mgItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_mg_ca_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${mgItem.name} + ${caItem.name} (${block.emoji} ${block.label})",
                                description = "Magnez i wapń w większych dawkach konkurują o wchłanianie. Najlepiej rozdzielić (np. ${mgItem.name} przenieść na ${alt.emoji} ${alt.label}).",
                                block = block,
                                primaryItemId = caItem.id,
                                secondaryItemId = mgItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.ZINC, IngredientTag.COPPER)?.let { (znItem, cuItem) ->
                        val alt = pickAlternativeBlock(cuItem, block, preferred = TimeOfDayBlock.MORNING)
                        addUnique(
                            conflicts,
                            "conf_zn_cu_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${znItem.name} + ${cuItem.name} (${block.emoji} ${block.label})",
                                description = "Cynk ogranicza przyswajanie miedzi. Zachowaj min. 2 godziny odstępu między dawkami.",
                                block = block,
                                primaryItemId = znItem.id,
                                secondaryItemId = cuItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.CAFFEINE, IngredientTag.IRON)?.let { (cafItem, ironItem) ->
                        val alt = pickAlternativeBlock(ironItem, block, preferred = TimeOfDayBlock.POST_WORKOUT)
                        addUnique(
                            conflicts,
                            "conf_caf_iron_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${cafItem.name} + ${ironItem.name} (${block.emoji} ${block.label})",
                                description = "Kofeina mocno obniża wchłanianie żelaza — zachowaj co najmniej 1–2 godz. odstępu.",
                                block = block,
                                primaryItemId = cafItem.id,
                                secondaryItemId = ironItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.CAFFEINE, IngredientTag.MELATONIN)?.let { (cafItem, melItem) ->
                        val alt = pickAlternativeBlock(melItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_caf_mel_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${cafItem.name} + ${melItem.name} (${block.emoji} ${block.label})",
                                description = "Sprzeczne działanie: pobudzająca kofeina znosi uspokajający efekt melatoniny.",
                                block = block,
                                primaryItemId = cafItem.id,
                                secondaryItemId = melItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }

                    matchesPair(IngredientTag.CAFFEINE, IngredientTag.ASHWAGANDHA)?.let { (cafItem, ashItem) ->
                        val alt = pickAlternativeBlock(ashItem, block, preferred = TimeOfDayBlock.EVENING)
                        addUnique(
                            conflicts,
                            "conf_caf_ash_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.CONFLICT,
                                title = "${cafItem.name} + ${ashItem.name} (${block.emoji} ${block.label})",
                                description = "Lepiej rozdzielić pobudzenie i wyciszenie: przenieś ${ashItem.name} na ${alt.emoji} ${alt.label}.",
                                block = block,
                                primaryItemId = cafItem.id,
                                secondaryItemId = ashItem.id,
                                suggestedMoveBlock = alt
                            )
                        )
                    }
                }

                // --- SYNERGIE (SWIETNE POLACZENIA) ---
                matchesPair(IngredientTag.VIT_D, IngredientTag.OMEGA3)?.let { (dItem, omItem) ->
                    if (sharedBlocks.isNotEmpty()) {
                        addUnique(
                            synergies,
                            "syn_d_omega_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.SYNERGY,
                                title = "Świetna para: ${dItem.name} + ${omItem.name}",
                                description = "Kwasy tłuszczowe Omega-3 wyraźnie poprawiają wchłanianie rozpuszczalnej w tłuszczach witaminy D3.",
                                block = sharedBlocks.first()
                            )
                        )
                    } else {
                        addUnique(
                            synergies,
                            "syn_d_omega_tip_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.SYNERGY,
                                title = "Warto połączyć: ${dItem.name} + ${omItem.name}",
                                description = "Ustaw je w tej samej porze dnia — tłuszcz z ${omItem.name} zwiększy przyswajanie witaminy D3."
                            )
                        )
                    }
                }

                matchesPair(IngredientTag.MULTIVITAMIN, IngredientTag.OMEGA3)?.let { (vitItem, omItem) ->
                    if (sharedBlocks.isNotEmpty()) {
                        addUnique(
                            synergies,
                            "syn_mv_omega_${a.id}_${b.id}",
                            InteractionFinding(
                                severity = InteractionSeverity.SYNERGY,
                                title = "Dobre połączenie: ${vitItem.name} + ${omItem.name}",
                                description = "Tłuszcze z Omega-3 wspierają wchłanianie witamin A, D, E i K zawartych w ${vitItem.name}.",
                                block = sharedBlocks.first()
                            )
                        )
                    }
                }

                matchesPair(IngredientTag.VIT_D, IngredientTag.VIT_K)?.let { (dItem, kItem) ->
                    addUnique(
                        synergies,
                        "syn_d_k_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Synergia: ${dItem.name} + ${kItem.name}",
                            description = "Witamina K2 wspomaga prawidłowe wykorzystanie wapnia przy suplementacji witaminy D3."
                        )
                    )
                }

                matchesPair(IngredientTag.VIT_D, IngredientTag.MAGNESIUM)?.let { (dItem, mgItem) ->
                    addUnique(
                        synergies,
                        "syn_d_mg_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Wsparcie wchłaniania: ${dItem.name} + ${mgItem.name}",
                            description = "Magnez jest niezbędny do aktywacji witaminy D w organizmie — oba suplementy dobrze uzupełniają się w ciągu dnia."
                        )
                    )
                }

                matchesPair(IngredientTag.IRON, IngredientTag.VIT_C)?.let { (ironItem, cItem) ->
                    val desc = if (sharedBlocks.isNotEmpty()) {
                        "Witamina C kilkukrotnie zwiększa wchłanianie żelaza — świetnie, że bierzesz je w tej samej porze!"
                    } else {
                        "Rozważ branie ${ironItem.name} i ${cItem.name} w tej samej porze — witamina C mocno zwiększa przyswajanie żelaza."
                    }
                    addUnique(
                        synergies,
                        "syn_iron_c_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Synergia: ${ironItem.name} + ${cItem.name}",
                            description = desc,
                            block = sharedBlocks.firstOrNull()
                        )
                    )
                }

                matchesPair(IngredientTag.MAGNESIUM, IngredientTag.VIT_B)?.let { (mgItem, bItem) ->
                    addUnique(
                        synergies,
                        "syn_mg_b_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Synergia: ${mgItem.name} + ${bItem.name}",
                            description = "Witamina B6 ułatwia transport magnezu do komórek i wzmacnia jego działanie."
                        )
                    )
                }

                matchesPair(IngredientTag.COLLAGEN, IngredientTag.VIT_C)?.let { (colItem, cItem) ->
                    addUnique(
                        synergies,
                        "syn_col_c_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Synergia: ${colItem.name} + ${cItem.name}",
                            description = "Witamina C jest niezbędna do prawidłowej syntezy kolagenu w organizmie."
                        )
                    )
                }

                matchesPair(IngredientTag.CREATINE, IngredientTag.PROTEIN)?.let { (creItem, protItem) ->
                    addUnique(
                        synergies,
                        "syn_cre_prot_${a.id}_${b.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.SYNERGY,
                            title = "Dobry zestaw potreningowy: ${creItem.name} + ${protItem.name}",
                            description = "Przyjmowanie kreatyny razem z posiłkiem białkowo-węglowodanowym wspiera jej transport do mięśni."
                        )
                    )
                }
            }
        }

        // 2. Wskazowki pory dnia i wchlaniania dla pojedynczych suplementow
        items.forEach { item ->
            val tags = tagMap[item.id].orEmpty()
            val blocks = item.orderedTimeBlocks()

            if ((tags.contains(IngredientTag.VIT_D) || tags.contains(IngredientTag.VIT_B) || tags.contains(IngredientTag.MULTIVITAMIN)) &&
                blocks.size == 1 && blocks.first() == TimeOfDayBlock.EVENING
            ) {
                addUnique(
                    tips,
                    "tip_evening_vit_${item.id}",
                    InteractionFinding(
                        severity = InteractionSeverity.TIMING_TIP,
                        title = "${item.name}: lepiej rano niż wieczorem",
                        description = "Witaminy D i z grupy B brane późnym wieczorem mogą lekko utrudniać zasypianie — najlepiej przenieść je na ☀️ Rano do śniadania.",
                        block = TimeOfDayBlock.EVENING,
                        primaryItemId = item.id,
                        suggestedMoveBlock = TimeOfDayBlock.MORNING
                    )
                )
            }

            if (tags.contains(IngredientTag.MELATONIN) && blocks.contains(TimeOfDayBlock.MORNING)) {
                addUnique(
                    tips,
                    "tip_morning_mel_${item.id}",
                    InteractionFinding(
                        severity = InteractionSeverity.TIMING_TIP,
                        title = "${item.name}: przenieś na wieczór",
                        description = "Melatonina wywołuje senność — ustaw ją w porze 🌙 Wieczór (ok. 30–60 min przed snem).",
                        block = TimeOfDayBlock.MORNING,
                        primaryItemId = item.id,
                        suggestedMoveBlock = TimeOfDayBlock.EVENING
                    )
                )
            }

            if (tags.contains(IngredientTag.CAFFEINE) && blocks.contains(TimeOfDayBlock.EVENING)) {
                addUnique(
                    tips,
                    "tip_evening_caf_${item.id}",
                    InteractionFinding(
                        severity = InteractionSeverity.TIMING_TIP,
                        title = "${item.name}: ostrożnie wieczorem",
                        description = "Kofeina utrzymuje się w organizmie 6–8 godzin i może pogarszać jakość głębokiego snu.",
                        block = TimeOfDayBlock.EVENING
                    )
                )
            }

            if (tags.contains(IngredientTag.CREATINE)) {
                addUnique(
                    tips,
                    "tip_creatine_water_${item.id}",
                    InteractionFinding(
                        severity = InteractionSeverity.TIMING_TIP,
                        title = "${item.name}: pamiętaj o wodzie",
                        description = "Kreatyna wiąże wodę w mięśniach — popijaj ją dużą szklanką wody i dbaj o nawodnienie w ciągu dnia."
                    )
                )
            }

            if (tags.contains(IngredientTag.VIT_D) || tags.contains(IngredientTag.MULTIVITAMIN)) {
                val hasOmegaInSameBlock = items.any { other ->
                    other.id != item.id &&
                        tagMap[other.id].orEmpty().contains(IngredientTag.OMEGA3) &&
                        other.orderedTimeBlocks().any { blocks.contains(it) }
                }
                if (!hasOmegaInSameBlock) {
                    addUnique(
                        tips,
                        "tip_fat_soluble_${item.id}",
                        InteractionFinding(
                            severity = InteractionSeverity.TIMING_TIP,
                            title = "${item.name}: bierz do posiłku z tłuszczem",
                            description = "Witaminy A, D, E i K wchłaniają się znacznie lepiej w towarzystwie posiłku (np. jajek, oliwy, orzechów lub Omega-3)."
                        )
                    )
                }
            }
        }

        val overlaps = analyzeIngredientOverlaps(items)

        return StackInteractionReport(
            conflicts = conflicts,
            synergies = synergies,
            tips = tips,
            detectedByItem = tagMap,
            overlaps = overlaps
        )
    }

    fun analyzeIngredientOverlaps(activeItems: List<SupplementItem>): List<IngredientOverlapSummary> {
        val accum = linkedMapOf<TrackedNutrient, MutableList<NutrientSourceEntry>>()

        fun addSource(nutrient: TrackedNutrient, label: String, amount: Double?) {
            val list = accum.getOrPut(nutrient) { mutableListOf() }
            list.add(NutrientSourceEntry(label, amount))
        }

        activeItems.forEach { item ->
            val dailyMult = item.targetPerDay.coerceAtLeast(1).toDouble()
            if (item.hasBundle()) {
                item.bundledItems.forEach { sub ->
                    val rawText = "${sub.name} ${sub.doseHint} ${sub.ingredientsNote}"
                    val label = "${sub.name} (${item.displayWidgetName()})"
                    extractNutrientsFromText(rawText, dailyMult).forEach { (nut, amt) ->
                        addSource(nut, label, amt)
                    }
                }
            } else {
                val rawText = "${item.name} ${item.hints} ${item.ingredientsNote}"
                extractNutrientsFromText(rawText, dailyMult).forEach { (nut, amt) ->
                    addSource(nut, item.displayWidgetName(), amt)
                }
            }
        }

        return accum.entries.mapNotNull { (nut, entries) ->
            val parsedAmounts = entries.mapNotNull { it.amount }
            val hasAmt = parsedAmounts.isNotEmpty()
            val total = parsedAmounts.sum()
            if (entries.size >= 2 || hasAmt) {
                IngredientOverlapSummary(
                    nutrient = nut,
                    totalAmount = total,
                    hasParsedAmount = hasAmt,
                    sources = entries
                )
            } else {
                null
            }
        }.sortedWith(
            compareByDescending<IngredientOverlapSummary> { it.isOverLimit }
                .thenByDescending { it.isNearLimit }
                .thenByDescending { it.isDuplicated }
                .thenByDescending { it.limitPercent() }
        )
    }

    private fun extractNutrientsFromText(rawText: String, dailyMultiplier: Double): Map<TrackedNutrient, Double?> {
        val n = normalizeText(rawText)
        val result = linkedMapOf<TrackedNutrient, Double?>()

        fun hasWord(vararg tokens: String): Boolean {
            return tokens.any { tok ->
                Regex("(^|[^a-z0-9])$tok($|[^a-z0-9])").containsMatchIn(n)
            }
        }

        fun parseNumber(numStr: String): Double? {
            return numStr.replace(',', '.').toDoubleOrNull()
        }

        fun findDoseNearKeyword(keywordRegex: String, unitRegex: String): Pair<Double, String>? {
            val forward = Regex("(?:$keywordRegex)[^0-9]{0,22}(\\d+(?:[.,]\\d+)?)\\s*($unitRegex)(?![a-z])")
            forward.find(n)?.let { m ->
                val v = parseNumber(m.groupValues[1])
                if (v != null && v > 0.0) return Pair(v, m.groupValues[2])
            }
            val backward = Regex("(\\d+(?:[.,]\\d+)?)\\s*($unitRegex)(?![a-z])[^a-z0-9]{0,12}(?:$keywordRegex)")
            backward.find(n)?.let { m ->
                val v = parseNumber(m.groupValues[1])
                if (v != null && v > 0.0) return Pair(v, m.groupValues[2])
            }
            return null
        }

        fun findAnyUnit(unitRegex: String): Pair<Double, String>? {
            val rx = Regex("(\\d+(?:[.,]\\d+)?)\\s*($unitRegex)(?![a-z])")
            rx.find(n)?.let { m ->
                val v = parseNumber(m.groupValues[1])
                if (v != null && v > 0.0) return Pair(v, m.groupValues[2])
            }
            return null
        }

        val isMulti = n.contains("multiwit") || n.contains("multivit") || n.contains("vita-min") || n.contains("complex wit")

        val hasVitD = n.contains("witamina d") || n.contains("wit d") || n.contains("wit. d") ||
            n.contains("vitamin d") || hasWord("d3", "adek")
        if (hasVitD) {
            val matched = findDoseNearKeyword("witamina d3?|wit\\.? d3?|vitamin d3?|d3", "iu|ui|j\\.?m\\.?|mcg|ug|µg")
                ?: (if (!isMulti) findAnyUnit("iu|ui|j\\.?m\\.?") else null)
            val iuAmount = matched?.let { (v, u) ->
                if (u.contains("g")) v * 40.0 else v
            }
            result[TrackedNutrient.VIT_D] = iuAmount?.times(dailyMultiplier)
        }

        val hasZinc = n.contains("cynk") || n.contains("zinc") || n.contains("zmb") || n.contains("zma") || hasWord("zn")
        if (hasZinc) {
            val matched = findDoseNearKeyword("cynk|zinc|zn", "mg")
                ?: (if (!isMulti && !n.contains("magnez") && !n.contains("zmb") && !n.contains("zma")) findAnyUnit("mg") else null)
            result[TrackedNutrient.ZINC] = matched?.first?.times(dailyMultiplier)
        }

        val hasB6 = hasWord("b6") || n.contains("pirydoksyn") || n.contains("p-5-p") || n.contains("p5p") || n.contains("zmb") || n.contains("zma")
        if (hasB6) {
            val matched = findDoseNearKeyword("witamina b6|wit\\.? b6|b6|p-5-p|p5p|pirydoksyn\\w*", "mg")
            result[TrackedNutrient.VIT_B6] = matched?.first?.times(dailyMultiplier)
        }

        val hasMag = n.contains("magnez") || n.contains("magnesium") || n.contains("zmb") || n.contains("zma")
        if (hasMag) {
            val matched = findDoseNearKeyword("magnez\\w*|magnesium", "mg")
                ?: (if (!isMulti && !n.contains("cynk") && !n.contains("b6") && !n.contains("zmb") && !n.contains("zma")) findAnyUnit("mg") else null)
            result[TrackedNutrient.MAGNESIUM] = matched?.first?.times(dailyMultiplier)
        }

        val hasIron = n.contains("zelaz") || n.contains("iron") || n.contains("ferr") || hasWord("fe")
        if (hasIron) {
            val matched = findDoseNearKeyword("zelaz\\w*|iron|fe", "mg")
                ?: (if (!isMulti) findAnyUnit("mg") else null)
            result[TrackedNutrient.IRON] = matched?.first?.times(dailyMultiplier)
        }

        val hasSelenium = n.contains("selen") || hasWord("se")
        if (hasSelenium) {
            val matched = findDoseNearKeyword("selen\\w*|se", "mcg|ug|µg")
                ?: (if (!isMulti) findAnyUnit("mcg|ug|µg") else null)
            result[TrackedNutrient.SELENIUM] = matched?.first?.times(dailyMultiplier)
        }

        val hasVitC = n.contains("witamina c") || n.contains("wit c") || n.contains("wit. c") ||
            n.contains("vitamin c") || n.contains("askorbin")
        if (hasVitC) {
            val matched = findDoseNearKeyword("witamina c|wit\\.? c|vitamin c|askorbin\\w*", "mg|g")
                ?: (if (!isMulti) findAnyUnit("mg") else null)
            val mgAmt = matched?.let { (v, u) -> if (u == "g") v * 1000.0 else v }
            result[TrackedNutrient.VIT_C] = mgAmt?.times(dailyMultiplier)
        }

        val hasCaf = n.contains("kofein") || n.contains("caffein") || n.contains("guarana") || n.contains("przedtrening") || n.contains("pre-workout")
        if (hasCaf) {
            val matched = findDoseNearKeyword("kofein\\w*|caffein\\w*", "mg")
                ?: (if (n.contains("kofein") || n.contains("caffein")) findAnyUnit("mg") else null)
            result[TrackedNutrient.CAFFEINE] = matched?.first?.times(dailyMultiplier)
        }

        val hasCalcium = n.contains("wapn") || n.contains("calcium")
        if (hasCalcium) {
            val matched = findDoseNearKeyword("wapn\\w*|calcium", "mg")
                ?: (if (!isMulti) findAnyUnit("mg") else null)
            result[TrackedNutrient.CALCIUM] = matched?.first?.times(dailyMultiplier)
        }

        val hasVitA = n.contains("witamina a") || n.contains("wit a") || n.contains("wit. a") ||
            n.contains("vitamin a") || n.contains("retinol") || hasWord("adek")
        if (hasVitA) {
            val matched = findDoseNearKeyword("witamina a|wit\\.? a|vitamin a|retinol", "mcg|ug|µg|iu")
            val mcgAmt = matched?.let { (v, u) -> if (u == "iu") v * 0.3 else v }
            result[TrackedNutrient.VIT_A] = mcgAmt?.times(dailyMultiplier)
        }

        return result
    }

    private fun pickAlternativeBlock(
        item: SupplementItem,
        conflictBlock: TimeOfDayBlock,
        preferred: TimeOfDayBlock
    ): TimeOfDayBlock {
        if (preferred != conflictBlock) return preferred
        return TimeOfDayBlock.entries.firstOrNull { it != conflictBlock && !item.orderedTimeBlocks().contains(it) }
            ?: TimeOfDayBlock.entries.first { it != conflictBlock }
    }
}
