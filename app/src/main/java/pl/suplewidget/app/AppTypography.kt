package pl.suplewidget.app

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * Centralny pomocnik autorskiej typografii aplikacji oparty wyłącznie o lokalne pliki TTF (SIL OFL)
 * w res/font/ (bez pobierania czcionek z sieci i bez dodatkowych bibliotek Gradle):
 * - Plus Jakarta Sans (Medium / Bold) dla nagłówków, tytułów zakładek i kart,
 * - JetBrains Mono (Medium / SemiBold) dla liczb (%, godzin, zapasów, wody, badge'a wersji).
 */
object AppTypography {

    @Volatile
    private var cachedHeadingBold: Typeface? = null

    @Volatile
    private var cachedHeadingMedium: Typeface? = null

    @Volatile
    private var cachedMonoSemiBold: Typeface? = null

    @Volatile
    private var cachedMonoMedium: Typeface? = null

    fun headingBold(context: Context): Typeface {
        cachedHeadingBold?.let { return it }
        val loaded = safeLoadFont(context, R.font.plus_jakarta_sans_bold)
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        cachedHeadingBold = loaded
        return loaded
    }

    fun headingMedium(context: Context): Typeface {
        cachedHeadingMedium?.let { return it }
        val loaded = safeLoadFont(context, R.font.plus_jakarta_sans_medium)
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        cachedHeadingMedium = loaded
        return loaded
    }

    fun monoSemiBold(context: Context): Typeface {
        cachedMonoSemiBold?.let { return it }
        val loaded = safeLoadFont(context, R.font.jetbrains_mono_semibold)
            ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        cachedMonoSemiBold = loaded
        return loaded
    }

    fun monoMedium(context: Context): Typeface {
        cachedMonoMedium?.let { return it }
        val loaded = safeLoadFont(context, R.font.jetbrains_mono_medium)
            ?: Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        cachedMonoMedium = loaded
        return loaded
    }

    private fun safeLoadFont(context: Context, fontRes: Int): Typeface? {
        return try {
            ResourcesCompat.getFont(context, fontRes)
        } catch (_: Throwable) {
            null
        }
    }
}

fun TextView.applyDisplayHeading(bold: Boolean = true) {
    typeface = if (bold) AppTypography.headingBold(context) else AppTypography.headingMedium(context)
    letterSpacing = if (bold) -0.015f else 0f
}

fun TextView.applyTabularMono(semiBold: Boolean = true) {
    typeface = if (semiBold) AppTypography.monoSemiBold(context) else AppTypography.monoMedium(context)
    fontFeatureSettings = "tnum"
}
