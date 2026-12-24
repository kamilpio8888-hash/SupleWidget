package pl.suplewidget.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

data class RecommendedDoseInfo(
    val label: String,
    val unitsPerIntake: Int,
    val confirmedFromSource: Boolean,
    val note: String
)

data class ScannedSupplementDraft(
    val barcode: String,
    val displayName: String,
    val brand: String,
    val icon: String,
    val suggestedHint: String,
    val suggestedTimeBlocks: Set<TimeOfDayBlock>,
    val stockCapacity: Int?,
    val stockUnit: String,
    val ingredientsNote: String,
    val sourceName: String,
    val recommendedDose: String = "",
    val unitsPerIntake: Int = 1,
    val doseConfirmedFromSource: Boolean = false,
    val doseNote: String = ""
) {
    fun effectiveDoseLabel(): String {
        return recommendedDose.trim().ifBlank { suggestedHint.trim() }.ifBlank { "1 $stockUnit dziennie" }
    }
}

sealed class BarcodeLookupResult {
    data class Found(val draft: ScannedSupplementDraft) : BarcodeLookupResult()
    data class NotFound(
        val barcode: String,
        val checkedSourcesCount: Int
    ) : BarcodeLookupResult()
    data class Error(val barcode: String, val message: String) : BarcodeLookupResult()
}

object BarcodeProductLookup {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private const val OFF_FIELDS =
        "code,product_name,product_name_pl,product_name_en,generic_name_pl,generic_name,abbreviated_product_name,brands,quantity,serving_size,serving_quantity,categories_tags,ingredients_text_pl,ingredients_text"

    /**
     * Normalizuje zeskanowany kod:
     * - usuwa prefiksy GS1 (]d2, ]C1) i znaki sterujace
     * - wyciaga 13-cyfrowy EAN z aptecznych kodow 2D GS1 DataMatrix (01 + 14 cyfr GTIN + ...)
     * - zamienia 14-cyfrowy GTIN zaczynajacy sie od 0 na standardowy EAN-13
     */
    fun normalizeBarcode(raw: String): String {
        var cleaned = raw.trim()
            .replace("\u001D", "")
            .replace("\r", "")
            .replace("\n", "")
            .replace(" ", "")

        if (cleaned.startsWith("]d2", ignoreCase = true) ||
            cleaned.startsWith("]C1", ignoreCase = true) ||
            cleaned.startsWith("]e0", ignoreCase = true) ||
            cleaned.startsWith("]Q3", ignoreCase = true)
        ) {
            cleaned = cleaned.substring(3)
        }

        // GS1 DataMatrix / GS1-128 na opakowaniach aptecznych: (01) + 14-cyfrowy GTIN
        val gs1Match = Regex("^(?:\\(01\\)|01)(\\d{14})").find(cleaned)
        if (gs1Match != null) {
            val gtin14 = gs1Match.groupValues[1]
            return if (gtin14.startsWith("0")) gtin14.substring(1) else gtin14
        }

        val digitsOnly = cleaned.filter { it.isDigit() }
        if (digitsOnly.length == 14 && digitsOnly.startsWith("0")) {
            return digitsOnly.substring(1)
        }
        if (digitsOnly.length in 8..14) {
            return digitsOnly
        }
        return cleaned
    }

    fun lookupAsync(
        context: Context,
        rawBarcode: String,
        onResult: (BarcodeLookupResult) -> Unit
    ) {
        val appContext = context.applicationContext
        val barcode = normalizeBarcode(rawBarcode)
        if (barcode.isEmpty()) {
            onResult(BarcodeLookupResult.Error("", "Pusty kod kreskowy"))
            return
        }

        if (barcode.startsWith("http://", ignoreCase = true) || barcode.startsWith("https://", ignoreCase = true)) {
            onResult(
                BarcodeLookupResult.Error(
                    barcode,
                    "Zeskanowano kod QR z linkiem zamiast kodu kreskowego EAN z opakowania."
                )
            )
            return
        }

        // 1. Natychmiastowe sprawdzenie lokalnej pamieci wczesniej zapisanych kodow (dziala tez offline)
        val localCached = SupplementRepository(appContext).findCachedBarcode(barcode)
        if (localCached != null) {
            onResult(BarcodeLookupResult.Found(localCached))
            return
        }

        if (!isNetworkAvailable(appContext)) {
            onResult(
                BarcodeLookupResult.Error(
                    barcode,
                    "Brak połączenia z internetem (dane komórkowe lub Wi-Fi)"
                )
            )
            return
        }

        executor.execute {
            var networkFailures = 0
            var lastErrorMsg: String? = null
            var checkedSources = 0
            var found: ScannedSupplementDraft?

            fun trySource(block: () -> ScannedSupplementDraft?): ScannedSupplementDraft? {
                checkedSources++
                return try {
                    block()
                } catch (e: Exception) {
                    networkFailures++
                    lastErrorMsg = e.localizedMessage ?: e.javaClass.simpleName
                    null
                }
            }

            // 2. Open Food Facts (odzywki, bialko, kreatyna, popularne suplementy)
            found = trySource {
                fetchFromOpenFactsHost(
                    "https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
                    barcode,
                    "Open Food Facts"
                )
            }

            // 3. UPCitemdb (szeroka baza EAN e-commerce / apteki / suplementy PL i globalne)
            if (found == null) {
                found = trySource {
                    fetchFromUpcItemDb(barcode)
                }
            }

            // 4. Open Beauty Facts (nutrikosmetyki, biotyna, kolagen, wlosy/skora/paznokcie)
            if (found == null) {
                found = trySource {
                    fetchFromOpenFactsHost(
                        "https://world.openbeautyfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
                        barcode,
                        "Open Beauty Facts"
                    )
                }
            }

            // 5. Open Products Facts (pozostale produkty detaliczne)
            if (found == null) {
                found = trySource {
                    fetchFromOpenFactsHost(
                        "https://world.openproductsfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
                        barcode,
                        "Open Products Facts"
                    )
                }
            }

            val finalResult = when {
                found != null -> BarcodeLookupResult.Found(found)
                networkFailures == checkedSources && checkedSources > 0 -> {
                    val detail = lastErrorMsg ?: "brak odpowiedzi serwera"
                    BarcodeLookupResult.Error(
                        barcode,
                        "Błąd połączenia z bazami online: $detail"
                    )
                }
                else -> BarcodeLookupResult.NotFound(
                    barcode = barcode,
                    checkedSourcesCount = checkedSources
                )
            }

            mainHandler.post { onResult(finalResult) }
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun fetchFromOpenFactsHost(
        urlStr: String,
        barcode: String,
        sourceName: String
    ): ScannedSupplementDraft? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", "SupleWidget/6.8 (Android; supplement tracker)")
                setRequestProperty("Accept", "application/json")
            }

            val code = conn.responseCode
            if (code == 404) return null
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val root = JSONObject(body)
            if (root.optInt("status", 0) != 1) return null
            val product = root.optJSONObject("product") ?: return null

            val baseName = listOf(
                product.optString("product_name_pl", ""),
                product.optString("product_name", ""),
                product.optString("product_name_en", ""),
                product.optString("generic_name_pl", ""),
                product.optString("generic_name", ""),
                product.optString("abbreviated_product_name", "")
            ).map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()

            val brand = product.optString("brands", "").split(",").firstOrNull()?.trim().orEmpty()
            val quantity = product.optString("quantity", "").trim()
            val servingSize = product.optString("serving_size", "").trim()
            val servingQty = product.optDouble("serving_quantity", Double.NaN)
            val ingredientsPl = product.optString("ingredients_text_pl", "").trim()
            val ingredientsEn = product.optString("ingredients_text", "").trim()
            val ingredients = ingredientsPl.ifBlank { ingredientsEn }

            if (baseName.isBlank() && brand.isBlank()) return null

            return buildDraft(
                barcode = barcode,
                baseName = baseName,
                brand = brand,
                quantity = quantity,
                servingSize = servingSize,
                servingQty = servingQty,
                ingredients = ingredients,
                sourceName = sourceName
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchFromUpcItemDb(barcode: String): ScannedSupplementDraft? {
        val candidates = mutableListOf(barcode)
        if (barcode.length == 13 && barcode.startsWith("0")) {
            candidates.add(barcode.substring(1))
        }

        for (candidate in candidates) {
            var conn: HttpURLConnection? = null
            try {
                val urlStr = "https://api.upcitemdb.com/prod/trial/lookup?upc=$candidate"
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", "SupleWidget/6.8 (Android)")
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                // 400 / 404 / 429 traktujemy jako brak wyniku w tej bazie, bez przerywania reszty
                if (code == 400 || code == 404 || code == 429) continue
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }

                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                    it.readText()
                }
                val root = JSONObject(body)
                if (!root.optString("code", "").equals("OK", ignoreCase = true)) continue
                val items = root.optJSONArray("items") ?: continue
                if (items.length() == 0) continue

                val item = items.optJSONObject(0) ?: continue
                val title = item.optString("title", "").trim()
                val brand = item.optString("brand", "").trim()
                val size = item.optString("size", "").trim()
                val weight = item.optString("weight", "").trim()
                val description = item.optString("description", "").trim()

                if (title.isBlank() && brand.isBlank()) continue

                val quantity = listOf(size, weight).filter { it.isNotBlank() }.joinToString(" ")
                return buildDraft(
                    barcode = barcode,
                    baseName = title,
                    brand = brand,
                    quantity = quantity,
                    servingSize = "",
                    servingQty = Double.NaN,
                    ingredients = description.ifBlank { title },
                    sourceName = "UPCitemdb"
                )
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    private fun buildDraft(
        barcode: String,
        baseName: String,
        brand: String,
        quantity: String,
        servingSize: String,
        servingQty: Double,
        ingredients: String,
        sourceName: String
    ): ScannedSupplementDraft {
        val displayName = buildShortDisplayName(baseName, brand)
        val fullSearchText = "$baseName $brand $ingredients"

        val (capacity, unit) = parseStockFromMetadata(
            baseName = "$baseName $ingredients",
            quantity = quantity,
            servingSize = servingSize,
            servingQty = servingQty,
            fullText = fullSearchText
        )

        val icon = inferIcon("$fullSearchText $quantity $servingSize", unit)
        val timeBlocks = inferRecommendedTimeBlocks(fullSearchText)
        val doseInfo = extractRecommendedDose(
            baseName = baseName,
            servingSize = servingSize,
            servingQty = servingQty,
            unit = unit,
            snippetOrIngredients = ingredients,
            fullText = fullSearchText
        )
        val compactIngredients = buildCompactIngredientsNote(baseName, ingredients)

        return ScannedSupplementDraft(
            barcode = barcode,
            displayName = displayName,
            brand = brand,
            icon = icon,
            suggestedHint = doseInfo.label,
            suggestedTimeBlocks = timeBlocks,
            stockCapacity = capacity,
            stockUnit = unit,
            ingredientsNote = compactIngredients,
            sourceName = sourceName,
            recommendedDose = doseInfo.label,
            unitsPerIntake = doseInfo.unitsPerIntake,
            doseConfirmedFromSource = doseInfo.confirmedFromSource,
            doseNote = doseInfo.note
        )
    }

    fun buildShortDisplayName(baseName: String, brand: String): String {
        var clean = baseName
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\b\\d+\\s*(kaps\\w*|tabl\\w*|szt\\w*|caps\\w*|tabs\\w*|g|ml|kg)\\b", RegexOption.IGNORE_CASE), "")
            .trim(' ', '-', ',', '•', '|')

        if (clean.isBlank()) clean = brand
        if (clean.length > 28) {
            clean = clean.take(28).trimEnd()
        }
        return clean.ifBlank { "Suplement" }
    }

    fun parseStockFromMetadata(
        baseName: String,
        quantity: String,
        servingSize: String,
        servingQty: Double,
        fullText: String
    ): Pair<Int?, String> {
        val combined = "$quantity $baseName".lowercase(Locale.ROOT)

        // 1. Kapsulki / tabletki / pastylki / saszetki / sztuki
        val countRegex = Regex(
            "(\\d{1,4})\\s*(kapsuł\\w*|kapsul\\w*|kaps\\.?|caps\\w*|softgel\\w*|tabletk\\w*|tabl\\.?|tabs\\w*|pastyl\\w*|saszet\\w*|sasz\\.?|szt\\.?|pcs)"
        )
        val countMatch = countRegex.find(combined)
        if (countMatch != null) {
            val num = countMatch.groupValues[1].toIntOrNull()
            val rawUnit = countMatch.groupValues[2]
            if (num != null && num in 5..2000) {
                val unit = when {
                    rawUnit.startsWith("kaps") || rawUnit.startsWith("caps") || rawUnit.startsWith("soft") -> "kaps."
                    rawUnit.startsWith("tab") -> "tabl."
                    rawUnit.startsWith("sasz") -> "sasz."
                    else -> "szt."
                }
                return Pair(num, unit)
            }
        }

        // 2. Proszek / waga (g / kg) -> przeliczenie na porcje
        val weightRegex = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|g)\\b")
        val weightMatch = weightRegex.find(combined)
        if (weightMatch != null) {
            val rawVal = weightMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            val wUnit = weightMatch.groupValues[2]
            if (rawVal != null && rawVal > 0.0) {
                val grams = if (wUnit == "kg") rawVal * 1000.0 else rawVal
                val servingGrams = extractServingGrams(servingSize, servingQty, fullText)
                if (servingGrams != null && servingGrams > 0.0) {
                    val portions = (grams / servingGrams).toInt().coerceIn(5, 1000)
                    return Pair(portions, "porcji")
                }
            }
        }

        // 3. Plyn (ml / l)
        val liquidRegex = Regex("(\\d+(?:[.,]\\d+)?)\\s*(ml|l)\\b")
        val liquidMatch = liquidRegex.find(combined)
        if (liquidMatch != null) {
            val rawVal = liquidMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            val lUnit = liquidMatch.groupValues[2]
            if (rawVal != null && rawVal > 0.0) {
                val ml = if (lUnit == "l") rawVal * 1000.0 else rawVal
                val servingMl = if (!servingQty.isNaN() && servingQty > 0.0) servingQty else 15.0
                val portions = (ml / servingMl).toInt().coerceIn(5, 500)
                return Pair(portions, "porcji")
            }
        }

        return Pair(null, "porcji")
    }

    private fun extractServingGrams(
        servingSize: String,
        servingQty: Double,
        fullText: String
    ): Double? {
        if (!servingQty.isNaN() && servingQty in 0.5..100.0) {
            return servingQty
        }
        val m = Regex("(\\d+(?:[.,]\\d+)?)\\s*g\\b", RegexOption.IGNORE_CASE).find(servingSize)
        val parsed = m?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
        if (parsed != null && parsed in 0.5..100.0) return parsed

        val lower = fullText.lowercase(Locale.ROOT)
        return when {
            lower.contains("kreatyn") || lower.contains("creatin") -> 5.0
            lower.contains("białk") || lower.contains("bialk") || lower.contains("whey") || lower.contains("protein") -> 30.0
            lower.contains("kolagen") || lower.contains("collagen") -> 10.0
            lower.contains("elektrolit") || lower.contains("izoton") -> 10.0
            else -> 5.0
        }
    }

    fun inferIcon(text: String, unitHint: String = ""): String {
        val n = SupplementInteractionEngine.normalizeText("$text $unitHint")
        val u = SupplementInteractionEngine.normalizeText(unitHint)
        return when {
            // 1. Krople / plyny / aerozole
            n.contains("kropl") || n.contains("drop") || n.contains("pipet") || n.contains("plyn") || n.contains("syrop") || n.contains("spray") || u == "ml" ->
                SupplementIcons.FORM_DROPS

            // 2. Saszetki / shoty / elektrolity do rozpuszczenia
            u.startsWith("sasz") || n.contains("saszet") || n.contains("sachet") || n.contains("stick") || n.contains("elektrolit") || n.contains("izoton") ->
                SupplementIcons.FORM_SACHET

            // 3. Kapsulki zelowe / softgel / oleje / Omega-3 / tran
            n.contains("softgel") || n.contains("zelow") || n.contains("omega") || n.contains("tran") || n.contains("olej rybi") || n.contains("fish oil") || n.contains("epa") || n.contains("dha") || n.contains("w oleju") ->
                SupplementIcons.FORM_SOFTGEL

            // 4. Tabletki / pastylki / drazetki
            u.startsWith("tab") || n.contains("tabletk") || n.contains("tabl.") || n.contains("tablet") || n.contains("pastyl") || n.contains("drazet") || n.contains("musujac") ->
                SupplementIcons.FORM_TABLET

            // 5. Proszek / miarka / kreatyna / bialko / kolagen w proszku
            n.contains("proszek") || n.contains("proszku") || n.contains("powder") || n.contains("miark") || n.contains("scoop") ||
                n.contains("kreatyn") || n.contains("creatin") || n.contains("bialk") || n.contains("whey") || n.contains("protein") ||
                n.contains("gainer") || n.contains("bcaa") || n.contains("eaa") || n.contains("przedtrening") || n.contains("pre-workout") ||
                (n.contains("kolagen") && !n.contains("kaps") && !n.contains("tabl")) ->
                SupplementIcons.FORM_POWDER

            // 6. Kapsulki (domyslna forma dla witamin/mineralow w kapsulkach)
            u.startsWith("kaps") || n.contains("kaps") || n.contains("caps") ->
                SupplementIcons.FORM_CAPSULE

            else -> SupplementIcons.FORM_CAPSULE
        }
    }

    fun inferRecommendedTimeBlocks(text: String): Set<TimeOfDayBlock> {
        val n = SupplementInteractionEngine.normalizeText(text)
        return when {
            n.contains("melatonin") || n.contains("ashwagand") || n.contains("magnez") || n.contains("zmb") || n.contains("zma") ->
                setOf(TimeOfDayBlock.EVENING)
            n.contains("kreatyn") || n.contains("creatin") || n.contains("bialk") || n.contains("whey") || n.contains("elektrolit") ->
                setOf(TimeOfDayBlock.POST_WORKOUT)
            else ->
                setOf(TimeOfDayBlock.MORNING)
        }
    }

    fun buildSuggestedHint(
        servingSize: String,
        unit: String,
        blocks: Set<TimeOfDayBlock>
    ): String {
        val blockPrefix = blocks.firstOrNull()?.label ?: "Rano"
        val cleanServing = servingSize.trim()
        return if (cleanServing.isNotBlank() && cleanServing.length <= 20) {
            "$blockPrefix • $cleanServing"
        } else {
            val singleUnit = when (unit) {
                "kaps." -> "1 kaps."
                "tabl." -> "1 tabl."
                "sasz." -> "1 sasz."
                else -> "1 porcja"
            }
            "$blockPrefix • $singleUnit"
        }
    }

    fun buildCompactIngredientsNote(baseName: String, ingredients: String): String {
        val source = if (ingredients.isNotBlank()) ingredients else baseName
        return source.replace(Regex("\\s+"), " ").trim().take(260)
    }

    /**
     * Wyciaga zalecana dzienna dawke do przyjecia z opisu produktu, serving_size, tytulu lub wynikow Google.
     */
    fun extractRecommendedDose(
        baseName: String,
        servingSize: String,
        servingQty: Double,
        unit: String,
        snippetOrIngredients: String,
        fullText: String
    ): RecommendedDoseInfo {
        val combined = "$baseName $servingSize $snippetOrIngredients".replace(Regex("\\s+"), " ").trim()
        val norm = SupplementInteractionEngine.normalizeText(combined)
        val potency = extractPotencyTag("$baseName $snippetOrIngredients")

        fun enrichWithPotency(base: String): String {
            if (potency.isNullOrBlank()) return base
            val baseNorm = SupplementInteractionEngine.normalizeText(base)
            val potNorm = SupplementInteractionEngine.normalizeText(potency)
            return if (baseNorm.contains(potNorm)) base else "$base ($potency)"
        }

        fun normalizeDoseUnit(rawUnit: String): String {
            val u = SupplementInteractionEngine.normalizeText(rawUnit)
            return when {
                u.startsWith("kaps") || u.startsWith("cap") || u.startsWith("softgel") -> "kaps."
                u.startsWith("tab") || u.startsWith("pastyl") -> "tabl."
                u.startsWith("sasz") -> "sasz."
                u.startsWith("kropl") || u.startsWith("drop") -> "kropli"
                u.startsWith("miark") || u.startsWith("scoop") -> "miarka"
                u.startsWith("zelk") || u.startsWith("gumm") -> "żelki"
                u == "ml" -> "ml"
                u == "g" -> "g"
                else -> unit.ifBlank { "porcja" }
            }
        }

        // 1. Jawne polskie/angielskie zdania dawkowania (np. "1 kapsułka dziennie", "zalecana porcja: 2 tabletki", "spożywać 1-2 kaps.")
        val explicitRegexes = listOf(
            Regex("(?:zalecan[ae]\\s+porcj[aie]|dawkowanie|stosowanie|sposob\\s+uzycia|spozywac|przyjmowac|porcja\\s+dzienna)[^0-9]{0,36}(\\d{1,2}(?:[.,]\\d)?)(?:\\s*[-–]\\s*(\\d{1,2}))?\\s*(kapsul\\w*|kaps\\.?|caps\\w*|tabletk\\w*|tabl\\.?|tabs\\w*|kropl\\w*|saszet\\w*|sasz\\.?|miark\\w*|pastyl\\w*|zelk\\w*|porcj\\w*|g\\b|ml\\b)"),
            Regex("\\b(\\d{1,2}(?:[.,]\\d)?)(?:\\s*[-–]\\s*(\\d{1,2}))?\\s*(kapsul\\w*|kaps\\.?|caps\\w*|tabletk\\w*|tabl\\.?|tabs\\w*|kropl\\w*|saszet\\w*|sasz\\.?|miark\\w*|pastyl\\w*|zelk\\w*|ml)\\s*(?:dziennie|na\\s+dobe|raz\\s+dziennie|razy\\s+dziennie|1x\\s*dziennie|2x\\s*dziennie|daily|per\\s+day)"),
            Regex("\\b(\\d{1,2})\\s*x\\s*(\\d{1,2})\\s*(kapsul\\w*|kaps\\.?|tabletk\\w*|tabl\\.?|kropl\\w*|saszet\\w*|sasz\\.?)")
        )

        for ((rIdx, rx) in explicitRegexes.withIndex()) {
            val m = rx.find(norm) ?: continue
            if (rIdx == 2) {
                val times = m.groupValues[1].toIntOrNull() ?: 1
                val perTime = m.groupValues[2].toIntOrNull() ?: 1
                val uLbl = normalizeDoseUnit(m.groupValues[3])
                val totalUnits = (times * perTime).coerceIn(1, 12)
                val label = enrichWithPotency("${times}x $perTime $uLbl dziennie")
                return RecommendedDoseInfo(
                    label = label,
                    unitsPerIntake = if (uLbl in listOf("kaps.", "tabl.", "sasz.", "żelki")) totalUnits else 1,
                    confirmedFromSource = true,
                    note = "Odczytano z opisu dawkowania produktu"
                )
            } else {
                val firstNumRaw = m.groupValues[1].replace(",", ".")
                val secondNumRaw = m.groupValues[2]
                val uLbl = normalizeDoseUnit(m.groupValues[3])
                val numVal = firstNumRaw.toDoubleOrNull() ?: 1.0
                if (uLbl == "g" && numVal > 60.0) continue
                if (uLbl == "ml" && numVal > 100.0) continue
                if (uLbl in listOf("kaps.", "tabl.", "sasz.") && numVal > 12.0) continue

                val qtyText = if (secondNumRaw.isNotBlank()) "$firstNumRaw–$secondNumRaw" else firstNumRaw
                val cleanQty = qtyText.removeSuffix(".0")
                val unitsDeduct = if (uLbl in listOf("kaps.", "tabl.", "sasz.", "żelki")) {
                    numVal.toInt().coerceIn(1, 12)
                } else {
                    1
                }
                val label = enrichWithPotency("$cleanQty $uLbl dziennie")
                return RecommendedDoseInfo(
                    label = label,
                    unitsPerIntake = unitsDeduct,
                    confirmedFromSource = true,
                    note = "Odczytano z opisu dawkowania produktu"
                )
            }
        }

        // 2. Pole serving_size z Open Food Facts (np. "2 capsules", "5 g", "1 tablet")
        val cleanServing = servingSize.trim()
        if (cleanServing.isNotBlank()) {
            val sNorm = SupplementInteractionEngine.normalizeText(cleanServing)
            val sMatch = Regex("(\\d{1,2}(?:[.,]\\d)?)\\s*(kaps\\w*|cap\\w*|softgel\\w*|tab\\w*|sasz\\w*|kropl\\w*|drop\\w*|miark\\w*|scoop\\w*|g|ml)").find(sNorm)
            if (sMatch != null) {
                val numVal = sMatch.groupValues[1].replace(",", ".").toDoubleOrNull() ?: 1.0
                val uLbl = normalizeDoseUnit(sMatch.groupValues[2])
                val cleanNum = sMatch.groupValues[1].replace(",", ".").removeSuffix(".0")
                val unitsDeduct = if (uLbl in listOf("kaps.", "tabl.", "sasz.", "żelki")) {
                    numVal.toInt().coerceIn(1, 12)
                } else {
                    1
                }
                val label = enrichWithPotency("$cleanNum $uLbl dziennie")
                return RecommendedDoseInfo(
                    label = label,
                    unitsPerIntake = unitsDeduct,
                    confirmedFromSource = true,
                    note = "Odczytano z porcji na etykiecie (serving size)"
                )
            }
            if (cleanServing.length <= 24) {
                return RecommendedDoseInfo(
                    label = enrichWithPotency(cleanServing),
                    unitsPerIntake = 1,
                    confirmedFromSource = true,
                    note = "Odczytano z porcji na etykiecie"
                )
            }
        }

        // 3. Serving quantity (gramy/ml z bazy)
        if (!servingQty.isNaN() && servingQty in 0.5..60.0) {
            val qStr = if (servingQty % 1.0 == 0.0) servingQty.toInt().toString() else String.format(Locale.US, "%.1f", servingQty)
            return RecommendedDoseInfo(
                label = enrichWithPotency("1 porcja ($qStr g)"),
                unitsPerIntake = 1,
                confirmedFromSource = true,
                note = "Odczytano z wielkości porcji w bazie"
            )
        }

        // 4. Inteligentna dawka orientacyjna wg rodzaju suplementu + wykrytej mocy (np. 4000 IU / 1000 mg)
        val fullNorm = SupplementInteractionEngine.normalizeText(fullText)
        val estimatedLabel = when {
            fullNorm.contains("kreatyn") || fullNorm.contains("creatin") -> "1 porcja (5 g dziennie)"
            fullNorm.contains("bialk") || fullNorm.contains("whey") || fullNorm.contains("protein") -> "1 porcja (30 g)"
            fullNorm.contains("kolagen") || fullNorm.contains("collagen") ->
                if (unit == "porcji") "1 porcja (10 g dziennie)" else enrichWithPotency("1 $unit dziennie")
            fullNorm.contains("elektrolit") || fullNorm.contains("izoton") -> "1 porcja w wodzie"
            fullNorm.contains("kropl") -> enrichWithPotency("wg etykiety (krople)")
            unit == "kaps." -> enrichWithPotency("1 kaps. dziennie")
            unit == "tabl." -> enrichWithPotency("1 tabl. dziennie")
            unit == "sasz." -> enrichWithPotency("1 sasz. dziennie")
            unit == "szt." -> enrichWithPotency("1 szt. dziennie")
            else -> enrichWithPotency("1 porcja dziennie")
        }

        return RecommendedDoseInfo(
            label = estimatedLabel,
            unitsPerIntake = 1,
            confirmedFromSource = false,
            note = "Dawka orientacyjna — zweryfikuj zalecenie na etykiecie"
        )
    }

    private fun extractPotencyTag(text: String): String? {
        val m = Regex(
            "\\b(\\d{1,5}(?:[.,]\\d+)?)\\s*(iu|j\\.?m\\.?|mcg|µg|ug|mg)\\b",
            RegexOption.IGNORE_CASE
        ).find(text) ?: return null
        val num = m.groupValues[1]
        val rawU = m.groupValues[2].lowercase(Locale.ROOT)
        val cleanU = when {
            rawU == "iu" || rawU.startsWith("j") -> "IU"
            rawU == "mcg" || rawU == "µg" || rawU == "ug" -> "µg"
            else -> "mg"
        }
        return "$num $cleanU"
    }
}
