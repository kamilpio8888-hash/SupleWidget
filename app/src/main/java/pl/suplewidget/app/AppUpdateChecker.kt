package pl.suplewidget.app

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val assetApiUrl: String,
    val htmlUrl: String,
    val assetSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseUpdateInfo, val currentVersion: String) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestTag: String = "") : UpdateCheckResult()
    data class NoReleaseOrPrivate(val currentVersion: String, val hasToken: Boolean) : UpdateCheckResult()
    data class AuthError(val message: String, val currentVersion: String) : UpdateCheckResult()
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
    private const val KEY_GITHUB_TOKEN = "github_pat_token_v1"
    private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getCurrentVersionName(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName?.trim().orEmpty().ifBlank { "8.0" }
        } catch (_: Exception) {
            "8.0"
        }
    }

    fun getGithubToken(context: Context): String {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return ""
        return context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .getString(KEY_GITHUB_TOKEN, "")
            ?.trim()
            .orEmpty()
    }

    fun saveGithubToken(context: Context, token: String) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_TOKEN, token.trim())
            .apply()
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
        val token = getGithubToken(appContext)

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
                fetchLatestRelease(currentVersion, token)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "nie udało się sprawdzić GitHub Releases"
                UpdateCheckResult.Error("Błąd sprawdzania aktualizacji: $msg", currentVersion)
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun fetchLatestRelease(currentVersion: String, token: String): UpdateCheckResult {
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
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }

            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.NoReleaseOrPrivate(
                    currentVersion = currentVersion,
                    hasToken = token.isNotBlank()
                )
            }
            if (code == 401 || code == 403) {
                return UpdateCheckResult.AuthError(
                    message = if (token.isNotBlank()) {
                        "Token GitHub odrzucony (HTTP $code) — sprawdź uprawnienie Contents: Read lub wygeneruj nowy."
                    } else {
                        "GitHub odmówił dostępu (HTTP $code) — limit zapytań lub prywatne repozytorium."
                    },
                    currentVersion = currentVersion
                )
            }
            if (code !in 200..299) {
                return UpdateCheckResult.Error("GitHub zwrócił kod HTTP $code", currentVersion)
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val root = JSONObject(body)
            val tagName = root.optString("tag_name", "").trim()
            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            val htmlUrl = root.optString("html_url", RELEASES_URL)
            val releaseNotes = root.optString("body", "").trim()

            if (remoteVersion.isBlank() || !isRemoteNewer(remoteVersion, currentVersion)) {
                return UpdateCheckResult.UpToDate(currentVersion, tagName)
            }

            val assets = root.optJSONArray("assets")
            var apkUrl = ""
            var assetApiUrl = ""
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name", "")
                    val bUrl = a.optString("browser_download_url", "")
                    val aUrl = a.optString("url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && (bUrl.isNotBlank() || aUrl.isNotBlank())) {
                        apkUrl = bUrl
                        assetApiUrl = aUrl
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
            }

            if (apkUrl.isBlank() && assetApiUrl.isBlank()) {
                return UpdateCheckResult.NoReleaseOrPrivate(currentVersion, token.isNotBlank())
            }

            return UpdateCheckResult.UpdateAvailable(
                info = ReleaseUpdateInfo(
                    tagName = tagName.ifBlank { "v$remoteVersion" },
                    versionName = remoteVersion,
                    releaseNotes = releaseNotes,
                    apkDownloadUrl = apkUrl,
                    assetApiUrl = assetApiUrl,
                    htmlUrl = htmlUrl,
                    assetSizeBytes = apkSize
                ),
                currentVersion = currentVersion
            )
        } finally {
            conn?.disconnect()
        }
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

    fun downloadApkAsync(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (Int) -> Unit,
        onFinished: (File?, String?) -> Unit
    ) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) {
            mainHandler.post { onFinished(null, "Aktualizacje obsługuje Google Play") }
            return
        }
        val appContext = context.applicationContext
        val token = getGithubToken(appContext)
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                val updatesDir = File(appContext.cacheDir, "updates")
                if (!updatesDir.exists()) updatesDir.mkdirs()
                val outFile = File(updatesDir, "SupleWidget-${info.versionName}.apk")
                if (outFile.exists()) outFile.delete()

                // Dla prywatnego repo pobieramy przez API asset URL z Bearer token,
                // a po przekierowaniu 302 na objects.githubusercontent.com NIE wysylamy naglowka Authorization!
                val initialUrl = if (token.isNotBlank() && info.assetApiUrl.isNotBlank()) {
                    info.assetApiUrl
                } else {
                    info.apkDownloadUrl.ifBlank { info.assetApiUrl }
                }

                var currentUrl = initialUrl
                var redirects = 0
                while (true) {
                    conn?.disconnect()
                    val urlObj = URL(currentUrl)
                    val isApiHost = urlObj.host.equals("api.github.com", ignoreCase = true)
                    conn = (urlObj.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "SupleWidget (Android Updater)")
                        if (isApiHost) {
                            setRequestProperty("Accept", "application/octet-stream")
                            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                            if (token.isNotBlank()) {
                                setRequestProperty("Authorization", "Bearer $token")
                            }
                        }
                    }

                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val nextLoc = conn.getHeaderField("Location")
                        if (nextLoc.isNullOrBlank() || redirects >= 6) {
                            throw IllegalStateException("Zbyt wiele przekierowań przy pobieraniu APK")
                        }
                        currentUrl = URL(urlObj, nextLoc).toString()
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("HTTP $code przy pobieraniu APK")
                    }
                    break
                }

                val activeConn = conn ?: throw IllegalStateException("Brak połączenia")
                val total = if (activeConn.contentLengthLong > 0L) activeConn.contentLengthLong else info.assetSizeBytes
                var downloaded = 0L
                var lastPct = -1

                activeConn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    mainHandler.post { onProgress(pct) }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                mainHandler.post { onFinished(outFile, null) }
            } catch (e: Exception) {
                mainHandler.post {
                    onFinished(null, e.localizedMessage ?: "Błąd pobierania pliku APK")
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun installDownloadedApk(context: Context, apkFile: File): Boolean {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return false
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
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
}
