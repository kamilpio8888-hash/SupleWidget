package pl.suplewidget.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast

object AppShareHelper {

    const val CHOOSER_TITLE = "Udostępnij aplikację"
    const val SHARE_PREVIEW_TITLE = "SupleWidget — poleć aplikację"
    const val SHARE_URL_DIRECT = "https://kamilpio8888-hash.github.io/SupleWidget/"
    const val PLAY_STORE_URL_PREFIX = "https://play.google.com/store/apps/details?id="
    private const val DEFAULT_PACKAGE_NAME = "pl.suplewidget.app"

    fun resolveShareUrl(
        isDirectFlavor: Boolean,
        packageName: String,
        directDownloadUrl: String = SHARE_URL_DIRECT
    ): String {
        return if (isDirectFlavor) {
            directDownloadUrl.trim().ifBlank { SHARE_URL_DIRECT }
        } else {
            val safePackage = packageName.trim().ifBlank { DEFAULT_PACKAGE_NAME }
            "$PLAY_STORE_URL_PREFIX$safePackage"
        }
    }

    fun buildShareMessage(
        isDirectFlavor: Boolean,
        packageName: String,
        directDownloadUrl: String = SHARE_URL_DIRECT
    ): String {
        val link = resolveShareUrl(
            isDirectFlavor = isDirectFlavor,
            packageName = packageName,
            directDownloadUrl = directDownloadUrl
        )
        return "Polecam SupleWidget — wygodny widget do śledzenia witamin i suplementów na ekranie głównym. Pobierz tutaj:\n$link"
    }

    fun shareApp(context: Context): Boolean {
        val message = buildShareMessage(
            isDirectFlavor = BuildConfig.ENABLE_SELF_UPDATE,
            packageName = context.packageName
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            putExtra(Intent.EXTRA_TITLE, SHARE_PREVIEW_TITLE)
        }
        val chooserIntent = Intent.createChooser(sendIntent, CHOOSER_TITLE).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return try {
            context.startActivity(chooserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Brak aplikacji obsługującej udostępnianie", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
