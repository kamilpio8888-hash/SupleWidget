package pl.suplewidget.app

import android.app.Activity
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

enum class HapticEvent {
    /** Drobna zmiana: przełącznik, kafelek Skala, przełączenie zakładki lub miesiąca. */
    SUBTLE_TICK,
    /** Odhaczenie pojedynczej dawki suplementu lub wody. */
    DOSE_CHECK,
    /** Osiągnięcie 100% dziennego celu (wyraźniejsze podwójne potwierdzenie). */
    FULL_DAY_CELEBRATION
}

/**
 * Zróżnicowana, lekka haptyka UI oparta o natywne HapticFeedbackConstants (bez FLAG_IGNORE_GLOBAL_SETTING).
 * Respektuje przełącznik „Wibracje (haptyka)” w Ustawieniach aplikacji.
 */
object AppHaptics {

    const val ANDROID_UPSIDE_DOWN_CAKE_API = 34
    const val ANDROID_R_API = 30
    const val ANDROID_M_API = 23

    private const val DOUBLE_PULSE_DELAY_MS = 85L

    /**
     * Czysta funkcja decyzyjna stałej HapticFeedbackConstants w zależności od typu zdarzenia i wersji API.
     */
    fun resolveFeedbackConstant(event: HapticEvent, sdkInt: Int): Int {
        return when (event) {
            HapticEvent.SUBTLE_TICK -> {
                if (sdkInt >= ANDROID_UPSIDE_DOWN_CAKE_API) {
                    HapticFeedbackConstants.SEGMENT_TICK
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
            }
            HapticEvent.DOSE_CHECK,
            HapticEvent.FULL_DAY_CELEBRATION -> {
                when {
                    sdkInt >= ANDROID_R_API -> HapticFeedbackConstants.CONFIRM
                    sdkInt >= ANDROID_M_API -> HapticFeedbackConstants.CONTEXT_CLICK
                    else -> HapticFeedbackConstants.VIRTUAL_KEY
                }
            }
        }
    }

    fun shouldPerformDoublePulse(event: HapticEvent): Boolean {
        return event == HapticEvent.FULL_DAY_CELEBRATION
    }

    fun perform(view: View, event: HapticEvent) {
        val enabled = try {
            SupplementRepository(view.context).getSettings().hapticsEnabled
        } catch (_: Exception) {
            false
        }
        if (!enabled) return

        val constant = resolveFeedbackConstant(event, Build.VERSION.SDK_INT)
        try {
            view.performHapticFeedback(constant)
            if (shouldPerformDoublePulse(event)) {
                val secondConstant = resolveFeedbackConstant(HapticEvent.SUBTLE_TICK, Build.VERSION.SDK_INT)
                view.postDelayed({
                    if (view.isAttachedToWindow) {
                        try {
                            view.performHapticFeedback(secondConstant)
                        } catch (_: Exception) {
                        }
                    }
                }, DOUBLE_PULSE_DELAY_MS)
            }
        } catch (_: Exception) {
        }
    }

    fun perform(activity: Activity, event: HapticEvent) {
        val targetView = activity.window?.decorView ?: return
        perform(targetView, event)
    }
}
