package pl.suplewidget.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import org.json.JSONArray
import org.json.JSONTokener
import java.util.Locale

object GoogleWebBarcodeDialog {

    private val UI_NOISE_TITLES = setOf(
        "wszystkie",
        "grafika",
        "obrazy",
        "filmy",
        "zakupy",
        "wiadomości",
        "wiadomosci",
        "więcej",
        "wiecej",
        "narzędzia",
        "narzedzia",
        "wyniki wyszukiwania",
        "wyniki w sieci",
        "podobne wyszukiwania",
        "inni szukali również",
        "inni szukali rowniez",
        "użytkownicy pytali też o",
        "uzytkownicy pytali tez o",
        "zanim przejdziesz do google",
        "before you continue to google",
        "opinie",
        "filtry",
        "pomoc",
        "prywatność",
        "prywatnosc",
        "warunki",
        "ustawienia",
        "zaloguj się",
        "zaloguj sie",
        "nawigacja na stronie",
        "linki ułatwień dostępu",
        "opis",
        "sprawdź też",
        "sprawdz tez",
        "produkty",
        "sklepy"
    )

    private val TRUSTED_PHARMA_DOMAINS = listOf(
        "doz.pl",
        "aptekagemini",
        "gemini.pl",
        "apteline",
        "wapteka",
        "zikoapteka",
        "drmax",
        "superpharm",
        "ceneo",
        "allegro",
        "sfd.pl",
        "kfd.pl",
        "ostrovit",
        "olimp",
        "swanson",
        "solgar",
        "aliness",
        "myprotein",
        "empik",
        "rossmann",
        "hebe",
        "gdziepolek",
        "ktomalek",
        "melissa",
        "olmed",
        "nowafarmacja",
        "medme",
        "cefarm"
    )

    private val SUPPLEMENT_KEYWORDS = listOf(
        "witamin",
        "vitamin",
        "magnez",
        "cynk",
        "zelaz",
        "wapn",
        "potas",
        "selen",
        "omega",
        "kreatyn",
        "creatin",
        "kolagen",
        "biotyna",
        "ashwagand",
        "melatonin",
        "probiot",
        "elektrolit",
        "bialk",
        "whey",
        "suplement",
        "kaps",
        "tabl",
        "sasz",
        "kropl",
        "syrop",
        "forte",
        "complex",
        "d3",
        "k2",
        "b12",
        "mg",
        "iu",
        "j.m"
    )

    private val EXTRACT_JS = """
        (function() {
            var host = (location.hostname || '').toLowerCase();
            var isGoogle = host.indexOf('google.') !== -1;
            var isConsent = host.indexOf('consent.google') !== -1 ||
                (document.body && (document.body.innerText || '').indexOf('Zanim przejdziesz do Google') !== -1);
            if (isConsent) {
                return JSON.stringify({ state: 'consent', items: [] });
            }

            var items = [];
            var seen = {};

            function pushItem(title, snippet, linkHost) {
                if (!title) return;
                var t = title.replace(/\s+/g, ' ').trim();
                if (t.length < 4 || t.length > 180) return;
                var key = t.toLowerCase();
                if (seen[key]) return;
                seen[key] = true;
                var s = (snippet || '').replace(/\s+/g, ' ').trim().slice(0, 650);
                items.push({ title: t, snippet: s, host: (linkHost || '').toLowerCase() });
            }

            if (isGoogle) {
                var headings = document.querySelectorAll('h3, a div[role="heading"], div[role="heading"]');
                for (var i = 0; i < headings.length; i++) {
                    var el = headings[i];
                    var txt = (el.innerText || el.textContent || '').trim();
                    if (txt.length < 5) continue;

                    var link = el.closest ? el.closest('a') : null;
                    var linkHost = '';
                    if (link && link.href) {
                        try { linkHost = new URL(link.href).hostname; } catch (e) {}
                    }

                    var box = el;
                    var snippet = '';
                    for (var depth = 0; depth < 6 && box && box.parentElement; depth++) {
                        box = box.parentElement;
                        var bText = (box.innerText || '').trim();
                        if (bText.length > txt.length + 25 && bText.length < 950) {
                            snippet = bText;
                            if (!linkHost) {
                                var aInside = box.querySelector('a[href^="http"]');
                                if (aInside && aInside.href) {
                                    try { linkHost = new URL(aInside.href).hostname; } catch (e) {}
                                }
                            }
                            break;
                        }
                    }
                    pushItem(txt, snippet, linkHost);
                    if (items.length >= 12) break;
                }
            } else {
                var h1 = document.querySelector('h1');
                var h1Txt = h1 ? (h1.innerText || h1.textContent || '').trim() : '';
                var ogTitleEl = document.querySelector('meta[property="og:title"]');
                var ogTitle = ogTitleEl ? (ogTitleEl.content || '').trim() : '';
                var metaDescEl = document.querySelector('meta[name="description"], meta[property="og:description"]');
                var metaDesc = metaDescEl ? (metaDescEl.content || '').trim() : '';
                var bodyTxt = (document.body && document.body.innerText) ? document.body.innerText.replace(/\s+/g, ' ') : '';
                var doseMatch = bodyTxt.match(/(?:zalecan[ae]\s+porcj|dawkowanie|stosowanie|spo[żz]ywa[ćc]|\b\d+\s*(?:kapsu[łl]|tabletk|kaps\.|tabl\.|kropl|saszet|miark)[^.]{0,60}dziennie)[^.\n]{0,140}/i);
                var extraDose = doseMatch ? (' ' + doseMatch[0]) : '';
                var enrichedDesc = (metaDesc || document.title || '') + extraDose;
                if (h1Txt) pushItem(h1Txt, enrichedDesc, host);
                if (ogTitle) pushItem(ogTitle, enrichedDesc, host);
                if (document.title) pushItem(document.title, enrichedDesc, host);
            }

            return JSON.stringify({ state: 'ok', items: items });
        })();
    """.trimIndent()

    @SuppressLint("SetJavaScriptEnabled")
    fun show(
        context: Context,
        barcode: String,
        onImported: (ScannedSupplementDraft) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        val handler = Handler(Looper.getMainLooper())
        var dialogRef: AlertDialog? = null
        var dismissed = false

        val p = AppUiPalette.current
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (p.isLight) p.screenBgTop else Color.parseColor("#0F172A"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Gorny pasek statusu
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            setBackgroundColor(if (p.isLight) p.panelBg else Color.parseColor("#111C33"))
        }

        val tvTitle = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "Auto-import z Google ($barcode)"
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_globe, "#38BDF8", sizeDp = 15, paddingDp = 6)
        }

        val btnRescan = AppCompatButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (32 * d).toInt()
            ).apply { marginEnd = (6 * d).toInt() }
            text = "Odczytaj"
            textSize = 11f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#7DD3FC"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_cycle, "#7DD3FC", sizeDp = 13, paddingDp = 5)
        }

        val btnClose = AppCompatButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (32 * d).toInt()
            )
            text = "✕"
            textSize = 12f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#CBD5E1"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
        }

        topBar.addView(tvTitle)
        topBar.addView(btnRescan)
        topBar.addView(btnClose)
        root.addView(topBar)

        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (3 * d).toInt()
            )
            isIndeterminate = true
        }
        root.addView(progressBar)

        // WebView z wynikami Google
        val webView = WebView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(webView)

        // Dolny panel z wykrytymi produktami do 1-klikniecia
        val resultsPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (p.isLight) p.panelBg else Color.parseColor("#111C33"))
            setPadding((12 * d).toInt(), (9 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
        }

        val tvExtractStatus = TextView(context).apply {
            text = "⏳ Ładuję wyniki Google dla kodu $barcode..."
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#38BDF8"))
        }
        resultsPanel.addView(tvExtractStatus)

        val candidatesScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val candidatesBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        candidatesScroll.addView(candidatesBox)
        resultsPanel.addView(candidatesScroll)
        root.addView(resultsPanel)

        fun renderCandidates(candidates: List<ScannedSupplementDraft>, isConsentScreen: Boolean) {
            if (dismissed) return
            candidatesBox.removeAllViews()

            if (isConsentScreen) {
                tvExtractStatus.text = "🍪 Zaakceptuj (lub odrzuć) cookies Google powyżej — tylko ten jeden raz, a potem wyniki pobiorą się same."
                tvExtractStatus.setTextColor(themedColor("#FBBF24"))
                return
            }

            if (candidates.isEmpty()) {
                tvExtractStatus.text = "Jeśli wyniki są już widoczne, dotknij „Odczytaj” u góry (albo kliknij wybrany sklep i potem „Odczytaj”)."
                tvExtractStatus.setTextColor(themedColor("#94A3B8"))
                return
            }

            tvExtractStatus.text = "✓ Wykryto w Google — kliknij produkt, aby automatycznie wypełnić formularz:"
            tvExtractStatus.setTextColor(themedColor("#34D399"))

            candidates.take(3).forEachIndexed { idx, draft ->
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setThemedBackgroundResource(if (idx == 0) R.drawable.bg_interaction_synergy else R.drawable.bg_fluid_glass_panel)
                    setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = (6 * d).toInt()
                    }
                    setOnClickListener {
                        HapticHelper.triggerClick(context)
                        dismissed = true
                        dialogRef?.dismiss()
                        onImported(draft)
                    }
                }

                val stockPart = if (draft.stockCapacity != null) {
                    " • ${draft.stockCapacity} ${draft.stockUnit}"
                } else {
                    ""
                }
                card.addView(TextView(context).apply {
                    text = "${SupplementIcons.shortEmojiForIcon(draft.icon)} ${draft.displayName}$stockPart"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })

                card.addView(TextView(context).apply {
                    val doseTag = if (draft.doseConfirmedFromSource) "Dawka:" else "Sugerowana dawka:"
                    text = "$doseTag ${draft.effectiveDoseLabel()}"
                    textSize = 11.5f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#7DD3FC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#7DD3FC", sizeDp = 12, paddingDp = 5)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                })

                val detectedTags = SupplementInteractionEngine.detectTagsFromText(
                    "${draft.displayName} ${draft.ingredientsNote}"
                )
                val blockLabel = draft.suggestedTimeBlocks.firstOrNull()?.let { "${it.emoji} ${it.shortLabel}" } ?: ""
                val tagsPart = if (detectedTags.isNotEmpty()) {
                    " • " + detectedTags.take(3).joinToString(", ") { it.displayName }
                } else {
                    ""
                }
                val sourcePart = if (draft.brand.isNotBlank()) " (${draft.brand})" else ""
                card.addView(TextView(context).apply {
                    text = "$blockLabel$tagsPart$sourcePart • Dotknij, aby podpiąć"
                    textSize = 10f
                    setTextColor(if (idx == 0) themedColor("#6EE7B7") else themedColor("#CBD5E1"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                })

                candidatesBox.addView(card)
            }
        }

        fun runExtraction() {
            if (dismissed) return
            webView.evaluateJavascript(EXTRACT_JS) { rawResult ->
                if (dismissed) return@evaluateJavascript
                val parsed = parseJsPayload(barcode, rawResult)
                renderCandidates(parsed.first, parsed.second)
            }
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return !(url.startsWith("http://") || url.startsWith("https://"))
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (dismissed) return
                progressBar.visibility = View.GONE
                cookieManager.flush()
                runExtraction()
                handler.postDelayed({ runExtraction() }, 950L)
            }
        }

        btnRescan.setOnClickListener {
            tvExtractStatus.text = "⏳ Odczytuję widoczną stronę..."
            tvExtractStatus.setTextColor(themedColor("#38BDF8"))
            runExtraction()
        }

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()
        dialogRef = dialog

        btnClose.setOnClickListener {
            dismissed = true
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            dismissed = true
            handler.removeCallbacksAndMessages(null)
            cookieManager.flush()
            try {
                webView.stopLoading()
                webView.destroy()
            } catch (_: Exception) {
            }
        }

        dialog.show()
        val metrics = context.resources.displayMetrics
        dialog.window?.setLayout(
            (metrics.widthPixels * 0.96).toInt(),
            (metrics.heightPixels * 0.88).toInt()
        )

        val searchUrl = "https://www.google.com/search?q=" + Uri.encode(barcode) + "&hl=pl&gl=pl"
        webView.loadUrl(searchUrl)
    }

    private fun parseJsPayload(barcode: String, rawJsResult: String?): Pair<List<ScannedSupplementDraft>, Boolean> {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") {
            return Pair(emptyList(), false)
        }
        return try {
            val decoded = when (val tok = JSONTokener(rawJsResult).nextValue()) {
                is String -> tok
                else -> rawJsResult
            }
            val root = org.json.JSONObject(decoded)
            if (root.optString("state") == "consent") {
                return Pair(emptyList(), true)
            }
            val arr = root.optJSONArray("items") ?: JSONArray()
            val scored = mutableListOf<Pair<Int, ScannedSupplementDraft>>()
            val seenDisplayNames = mutableSetOf<String>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawTitle = obj.optString("title", "").trim()
                val rawSnippet = obj.optString("snippet", "").trim()
                val host = obj.optString("host", "").trim()

                val lowerTitle = rawTitle.lowercase(Locale.ROOT)
                if (UI_NOISE_TITLES.contains(lowerTitle)) continue
                if (lowerTitle.startsWith("http://") || lowerTitle.startsWith("https://")) continue
                if (lowerTitle == barcode) continue

                val cleanedTitle = stripStoreSuffixes(rawTitle, barcode)
                if (cleanedTitle.length < 3) continue

                val fullText = "$cleanedTitle $rawSnippet"
                val (capacity, unit) = BarcodeProductLookup.parseStockFromMetadata(
                    baseName = cleanedTitle,
                    quantity = rawSnippet,
                    servingSize = "",
                    servingQty = Double.NaN,
                    fullText = fullText
                )

                val displayName = BarcodeProductLookup.buildShortDisplayName(cleanedTitle, "")
                val nameKey = displayName.lowercase(Locale.ROOT)
                if (!seenDisplayNames.add(nameKey)) continue

                val icon = BarcodeProductLookup.inferIcon(fullText, unit)
                val blocks = BarcodeProductLookup.inferRecommendedTimeBlocks(fullText)
                val doseInfo = BarcodeProductLookup.extractRecommendedDose(
                    baseName = cleanedTitle,
                    servingSize = "",
                    servingQty = Double.NaN,
                    unit = unit,
                    snippetOrIngredients = rawSnippet,
                    fullText = fullText
                )
                val ingredientsNote = BarcodeProductLookup.buildCompactIngredientsNote(cleanedTitle, rawSnippet)

                val score = scoreCandidate(cleanedTitle, rawSnippet, host, capacity != null)
                val draft = ScannedSupplementDraft(
                    barcode = barcode,
                    displayName = displayName,
                    brand = host.removePrefix("www.").take(24),
                    icon = icon,
                    suggestedHint = doseInfo.label,
                    suggestedTimeBlocks = blocks,
                    stockCapacity = capacity,
                    stockUnit = unit,
                    ingredientsNote = ingredientsNote,
                    sourceName = "Google Auto-Import",
                    recommendedDose = doseInfo.label,
                    unitsPerIntake = doseInfo.unitsPerIntake,
                    doseConfirmedFromSource = doseInfo.confirmedFromSource,
                    doseNote = doseInfo.note
                )
                scored.add(Pair(score, draft))
            }

            val top = scored.sortedByDescending { it.first }.map { it.second }.take(4)
            Pair(top, false)
        } catch (_: Exception) {
            Pair(emptyList(), false)
        }
    }

    private fun stripStoreSuffixes(rawTitle: String, barcode: String): String {
        var s = rawTitle
            .replace(barcode, "")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Odetnij typowe nazwy sklepow i aptek po separatorach " - ", " | ", " • "
        val separators = listOf(" | ", " - ", " – ", " — ", " • ")
        for (sep in separators) {
            val parts = s.split(sep)
            if (parts.size >= 2) {
                val tail = parts.last().lowercase(Locale.ROOT)
                val isStoreTail = listOf(
                    "allegro", "ceneo", "doz", "gemini", "apteka", "apteline",
                    "wapteka", "ziko", "dr.max", "drmax", "super-pharm", "superpharm",
                    "sfd", "kfd", "empik", "rossmann", "hebe", "cena", "opinie",
                    "sklep", "gdziepolek", "ktomalek", "melissa", "olmed", "medme",
                    "kup teraz", "taniej", "porównanie", "porownanie", "darmowa dostawa"
                ).any { tail.contains(it) }
                if (isStoreTail) {
                    s = parts.dropLast(1).joinToString(" ").trim()
                }
            }
        }

        s = s
            .replace(Regex("\\b\\d+[.,]\\d{2}\\s*zł\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(suplement diety|cena|opinie|skład|sklad|apteka internetowa)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '|', ',', '.', ':', '•', '–', '—')

        return s
    }

    private fun scoreCandidate(title: String, snippet: String, host: String, hasCapacity: Boolean): Int {
        var score = 0
        val norm = SupplementInteractionEngine.normalizeText("$title $snippet")
        if (TRUSTED_PHARMA_DOMAINS.any { host.contains(it) }) score += 35
        if (hasCapacity) score += 20
        if (SUPPLEMENT_KEYWORDS.any { norm.contains(it) }) score += 25
        val tags = SupplementInteractionEngine.detectTagsFromText("$title $snippet")
        score += (tags.size * 12).coerceAtMost(36)
        if (title.length in 6..70) score += 10
        return score
    }
}
