package pl.suplewidget.app

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * Centralny pomocnik typografii aplikacji:
 * - Plus Jakarta Sans (lokalne TTF w res/font/, SIL OFL) dla nagłówków, tytułów zakładek i kart,
 * - czysta bezszeryfowa typografia systemowa (sans-serif-medium) z cechą OpenType "tnum" dla liczb
 *   (równe szerokości cyfr bez szeryfowego/monospaced wyglądu).
 */
object AppTypography {

    @Volatile
    private var cachedHeadingBold: Typeface? = null

    @Volatile
    private var cachedHeadingMedium: Typeface? = null

    @Volatile
    private var cachedNumericBold: Typeface? = null

    @Volatile
    private var cachedNumericMedium: Typeface? = null

    fun headingBold(context: Context): Typeface {
        cachedHeadingBold?.let { return it }
        val loaded = safeLoadFont(context, R.font.plus_jakarta_sans_bold)
            ?: Typeface.create("sans-serif-medium", Typeface.BOLD)
        cachedHeadingBold = loaded
        return loaded
    }

    fun headingMedium(context: Context): Typeface {
        cachedHeadingMedium?.let { return it }
        val loaded = safeLoadFont(context, R.font.plus_jakarta_sans_medium)
            ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
        cachedHeadingMedium = loaded
        return loaded
    }

    fun numericBold(@Suppress("UNUSED_PARAMETER") context: Context): Typeface {
        cachedNumericBold?.let { return it }
        val loaded = Typeface.create("sans-serif-medium", Typeface.BOLD)
        cachedNumericBold = loaded
        return loaded
    }

    fun numericMedium(@Suppress("UNUSED_PARAMETER") context: Context): Typeface {
        cachedNumericMedium?.let { return it }
        val loaded = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        cachedNumericMedium = loaded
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

fun TextView.applyTabularNumbers(bold: Boolean = true) {
    typeface = if (bold) AppTypography.numericBold(context) else AppTypography.numericMedium(context)
    fontFeatureSettings = "tnum"
}
