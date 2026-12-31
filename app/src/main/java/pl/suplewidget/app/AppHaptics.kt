package pl.suplewidget.app

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

enum class HapticEvent {
    /** Drobna zmiana: przełącznik, kafelek Skala, przełączenie zakładki lub miesiąca. */
    SUBTLE_TICK,
    /** Odhaczenie pojedynczej dawki suplementu lub wody. */
    DOSE_CHECK,
    /** Osiągnięcie 100% dziennego celu (wyraźny podwójny impuls). */
    FULL_DAY_CELEBRATION
}

data class HapticVibrationSpec(
    val predefinedEffectId: Int?,
    val fallbackDurationMs: Long,
    val fallbackAmplitude: Int,
    val isDoubleWaveform: Boolean
)

/**
 * Pewna, wyraźnie wyczuwalna i zróżnicowana haptyka UI oparta o VibratorManager (API 31+) / Vibrator
 * z wykorzystaniem już obecnego w manifeście uprawnienia android.permission.VIBRATE.
 *
 * Dzięki użyciu VibrationEffect działa niezawodnie również na urządzeniach Samsung One UI,
 * na których View.performHapticFeedback(SEGMENT_TICK/CONFIRM) bywa wyciszone lub ignorowane.
 * W 100% respektuje przełącznik „Wibracje (haptyka)” w Ustawieniach aplikacji.
 */
object AppHaptics {

    const val ANDROID_UPSIDE_DOWN_CAKE_API = 34
    const val ANDROID_R_API = 30
    const val ANDROID_M_API = 23

    const val TICK_DURATION_MS = 16L
    const val TICK_AMPLITUDE = 165
    const val CLICK_DURATION_MS = 26L
    const val CLICK_AMPLITUDE = 225

    val CELEBRATION_TIMINGS = longArrayOf(0L, 22L, 55L, 38L)
    val CELEBRATION_AMPLITUDES = intArrayOf(0, 190, 0, 255)

    /**
     * Czysta funkcja decyzyjna stałej HapticFeedbackConstants (dla fallbacku bez Vibratora i testów).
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

    /**
     * Czysta specyfikacja profilu wibracji per typ zdarzenia (w pełni testowalna w JUnit).
     */
    fun resolveVibrationSpec(event: HapticEvent): HapticVibrationSpec {
        return when (event) {
            HapticEvent.SUBTLE_TICK -> HapticVibrationSpec(
                predefinedEffectId = VibrationEffect.EFFECT_TICK,
                fallbackDurationMs = TICK_DURATION_MS,
                fallbackAmplitude = TICK_AMPLITUDE,
                isDoubleWaveform = false
            )
            HapticEvent.DOSE_CHECK -> HapticVibrationSpec(
                predefinedEffectId = VibrationEffect.EFFECT_CLICK,
                fallbackDurationMs = CLICK_DURATION_MS,
                fallbackAmplitude = CLICK_AMPLITUDE,
                isDoubleWaveform = false
            )
            HapticEvent.FULL_DAY_CELEBRATION -> HapticVibrationSpec(
                predefinedEffectId = null,
                fallbackDurationMs = 38L,
                fallbackAmplitude = 255,
                isDoubleWaveform = true
            )
        }
    }

    fun shouldPerformDoublePulse(event: HapticEvent): Boolean {
        return event == HapticEvent.FULL_DAY_CELEBRATION
    }

    fun perform(context: Context, event: HapticEvent, fallbackView: View? = null) {
        val enabled = try {
            SupplementRepository(context).getSettings().hapticsEnabled
        } catch (_: Exception) {
            false
        }
        if (!enabled) return

        if (vibrateWithHardware(context, event)) {
            return
        }

        // Fallback przez View.performHapticFeedback wyłącznie jeśli Vibrator był niedostępny
        val view = fallbackView ?: return
        try {
            view.isHapticFeedbackEnabled = true
            view.performHapticFeedback(resolveFeedbackConstant(event, Build.VERSION.SDK_INT))
        } catch (_: Exception) {
        }
    }

    fun perform(view: View, event: HapticEvent) {
        perform(view.context, event, fallbackView = view)
    }

    fun perform(activity: Activity, event: HapticEvent) {
        perform(activity, event, fallbackView = activity.window?.decorView)
    }

    private fun vibrateWithHardware(context: Context, event: HapticEvent): Boolean {
        return try {
            val vibrator = resolveVibrator(context) ?: return false
            if (!vibrator.hasVibrator()) return false

            val spec = resolveVibrationSpec(event)
            val effect = buildVibrationEffect(vibrator, spec)
            vibrator.vibrate(effect)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun buildVibrationEffect(vibrator: Vibrator, spec: HapticVibrationSpec): VibrationEffect {
        if (spec.isDoubleWaveform) {
            return if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(CELEBRATION_TIMINGS, CELEBRATION_AMPLITUDES, -1)
            } else {
                VibrationEffect.createWaveform(CELEBRATION_TIMINGS, -1)
            }
        }

        val predefinedId = spec.predefinedEffectId
        if (predefinedId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val supported = try {
                vibrator.areAllEffectsSupported(predefinedId) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
            } catch (_: Exception) {
                false
            }
            if (supported) {
                return VibrationEffect.createPredefined(predefinedId)
            }
        }

        val amp = if (vibrator.hasAmplitudeControl()) {
            spec.fallbackAmplitude
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        return VibrationEffect.createOneShot(spec.fallbackDurationMs, amp)
    }
}
