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
import java.util.concurrent.Executors

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val assetSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseUpdateInfo, val currentVersion: String) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestTag: String = "") : UpdateCheckResult()
    data class NoReleaseAvailable(val currentVersion: String) : UpdateCheckResult()
    data class AccessError(val message: String, val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String, val currentVersion: String) : UpdateCheckResult()
}

object AppUpdateChecker {

    const val REPO_OWNER = "kamilpio8888-hash"
    const val REPO_NAME = "SupleWidget"
    const val ACTIONS_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/actions"
    const val RELEASES_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val PREFS_UPDATE = "suple_update_prefs"
    private const val KEY_LAST_CHECK_MS = "last_auto_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName?.trim().orEmpty().ifBlank { "10.9" }
        } catch (_: Exception) {
            "10.9"
        }
    }

    fun shouldRunSilentAutoCheck(context: Context): Boolean {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return false
        val prefs = context.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        return System.currentTimeMillis() - last >= AUTO_CHECK_INTERVAL_MS
    }

    fun checkForUpdateAsync(
        context: Context,
        markChecked: Boolean = true,
        onResult: (UpdateCheckResult) -> Unit
    ) {
        val appContext = context.applicationContext
        val currentVersion = getCurrentVersionName(appContext)
        if (!BuildConfig.ENABLE_SELF_UPDATE) {
            onResult(UpdateCheckResult.UpToDate(currentVersion))
            return
        }

        if (!isNetworkAvailable(appContext)) {
            onResult(UpdateCheckResult.Error("Brak połączenia z internetem", currentVersion))
            return
        }

        if (markChecked) {
            appContext.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis())
                .apply()
        }

        executor.execute {
            val result = try {
                fetchLatestRelease(currentVersion)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "nie udało się sprawdzić GitHub Releases"
                UpdateCheckResult.Error("Błąd sprawdzania aktualizacji: $msg", currentVersion)
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun fetchLatestRelease(currentVersion: String): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "SupleWidget/$currentVersion (Android)")
            }

            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.NoReleaseAvailable(currentVersion = currentVersion)
            }
            if (code == 401 || code == 403) {
                return UpdateCheckResult.AccessError(
                    message = "GitHub tymczasowo ograniczył zapytania (HTTP $code). Możesz sprawdzić wydania bezpośrednio w przeglądarce.",
                    currentVersion = currentVersion
                )
            }
            if (code !in 200..299) {
                return UpdateCheckResult.Error("GitHub zwrócił kod HTTP $code", currentVersion)
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            return parseLatestReleaseJson(body, currentVersion)
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseLatestReleaseJson(jsonBody: String, currentVersion: String): UpdateCheckResult {
        val root = JSONObject(jsonBody)
        val tagName = root.optString("tag_name", "").trim()
        val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
        val htmlUrl = normalizeHttpUrl(root.optString("html_url", "")) ?: RELEASES_URL
        val releaseNotes = root.optString("body", "").trim()

        if (remoteVersion.isBlank() || !isRemoteNewer(remoteVersion, currentVersion)) {
            return UpdateCheckResult.UpToDate(currentVersion, tagName)
        }

        val assets = root.optJSONArray("assets")
        var apkUrl = ""
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                val bUrl = normalizeHttpUrl(a.optString("browser_download_url", "")).orEmpty()
                if (name.endsWith(".apk", ignoreCase = true) && bUrl.isNotBlank()) {
                    apkUrl = bUrl
                    apkSize = a.optLong("size", 0L).coerceAtLeast(0L)
                    break
                }
            }
        }

        if (apkUrl.isBlank()) {
            return UpdateCheckResult.NoReleaseAvailable(currentVersion)
        }

        return UpdateCheckResult.UpdateAvailable(
            info = ReleaseUpdateInfo(
                tagName = tagName.ifBlank { "v$remoteVersion" },
                versionName = remoteVersion,
                releaseNotes = releaseNotes,
                apkDownloadUrl = apkUrl,
                htmlUrl = htmlUrl,
                assetSizeBytes = apkSize
            ),
            currentVersion = currentVersion
        )
    }

    fun isRemoteNewer(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    /**
     * Zwraca bezpieczny adres URL do otwarcia w przegladarce przy pobieraniu aktualizacji:
     * preferuje bezposredni link do pliku wydania, a w razie jego braku strone wydania lub liste Releases.
     */
    fun resolveDownloadUrl(info: ReleaseUpdateInfo): String {
        return normalizeHttpUrl(info.apkDownloadUrl)
            ?: normalizeHttpUrl(info.htmlUrl)
            ?: RELEASES_URL
    }

    /**
     * Zwraca bezpieczny adres strony wydania w GitHub Releases.
     */
    fun resolveReleasePageUrl(info: ReleaseUpdateInfo): String {
        return normalizeHttpUrl(info.htmlUrl) ?: RELEASES_URL
    }

    private fun normalizeHttpUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return trimmed
        }
        return null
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
}
