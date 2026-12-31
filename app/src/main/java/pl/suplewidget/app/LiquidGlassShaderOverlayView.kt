package pl.suplewidget.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import android.util.AttributeSet
import android.view.View

/**
 * Opcjonalna, eksperymentalna warstwa delikatnego połysku / refrakcji szkła oparta o AGSL RuntimeShader
 * (WYŁĄCZNIE Android 13+ / API 33+, domyślnie WYŁĄCZONA).
 * Gdy opcja jest wyłączona, włączone jest oszczędzanie baterii albo animacje systemowe są wyłączone —
 * shader w ogóle nie jest kompilowany ani rysowany.
 * Wszelkie błędy GPU/sterownika są bezpiecznie przechwytywane z fallbackiem do zwykłego szkła.
 */
class LiquidGlassShaderOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val boundsRect = RectF()

    private var featureEnabled: Boolean = false
    private var lightMode: Boolean = false
    private var paused: Boolean = false
    private var shaderFailed: Boolean = false
    private var runtimeShader: Any? = null // android.graphics.RuntimeShader na API 33+
    private var startTimeMs: Long = 0L
    private var cornerRadiusPx: Float = 0f

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
        cornerRadiusPx = resources.getDimension(R.dimen.radius_panel)
    }

    fun configure(enabled: Boolean, isLight: Boolean) {
        featureEnabled = enabled
        lightMode = isLight
        updateActiveState()
    }

    fun setPaused(isPaused: Boolean) {
        if (paused == isPaused) return
        paused = isPaused
        if (!paused && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    private fun isPowerSaveActive(): Boolean {
        return try {
            val pm = context.getSystemService(PowerManager::class.java)
            pm?.isPowerSaveMode == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isEligibleNow(): Boolean {
        if (shaderFailed) return false
        return shouldRunAgslLiquidGlass(
            sdkInt = Build.VERSION.SDK_INT,
            featureEnabled = featureEnabled,
            animationsEnabled = UiMotionHelper.areAnimationsEnabled(context),
            powerSaveMode = isPowerSaveActive()
        )
    }

    private fun updateActiveState() {
        if (!isEligibleNow()) {
            visibility = GONE
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader == null) {
            try {
                val shader = RuntimeShader(AGSL_LIQUID_GLASS_SHEEN)
                runtimeShader = shader
                shaderPaint.shader = shader
            } catch (_: Throwable) {
                shaderFailed = true
                runtimeShader = null
                shaderPaint.shader = null
                visibility = GONE
                return
            }
        }
        if (startTimeMs == 0L) {
            startTimeMs = System.currentTimeMillis()
        }
        visibility = VISIBLE
        if (!paused) {
            postInvalidateOnAnimation()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        boundsRect.set(0f, 0f, w.toFloat(), h.toFloat())
        clipPath.reset()
        clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && this.visibility == VISIBLE && !paused) {
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!isEligibleNow()) {
            visibility = GONE
            return
        }
        val shader = runtimeShader as? RuntimeShader ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        try {
            val elapsedSec = ((System.currentTimeMillis() - startTimeMs) % 60_000L) / 1000f
            shader.setFloatUniform("iResolution", w, h)
            shader.setFloatUniform("iTime", elapsedSec)
            shader.setFloatUniform("iLightMode", if (lightMode) 1f else 0f)

            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(boundsRect, shaderPaint)
            canvas.restore()

            if (!paused && windowVisibility == VISIBLE) {
                postInvalidateOnAnimation()
            }
        } catch (_: Throwable) {
            shaderFailed = true
            runtimeShader = null
            shaderPaint.shader = null
            visibility = GONE
        }
    }

    companion object {
        /**
         * Czysta reguła decyzyjna uruchamiania eksperymentalnego shadera AGSL RuntimeShader.
         * Wymaga API 33+, świadomego włączenia przez użytkownika, aktywnych animacji i braku trybu oszczędzania energii.
         */
        fun shouldRunAgslLiquidGlass(
            sdkInt: Int,
            featureEnabled: Boolean,
            animationsEnabled: Boolean,
            powerSaveMode: Boolean
        ): Boolean {
            return sdkInt >= Build.VERSION_CODES.TIRAMISU &&
                featureEnabled &&
                animationsEnabled &&
                !powerSaveMode
        }

        private const val AGSL_LIQUID_GLASS_SHEEN = """
            uniform float2 iResolution;
            uniform float iTime;
            uniform float iLightMode;

            half4 main(float2 fragCoord) {
                float2 uv = fragCoord / max(iResolution, float2(1.0, 1.0));
                float wave = sin(uv.x * 3.6 + uv.y * 2.2 - iTime * 0.85) * 0.5 + 0.5;
                float band = exp(-pow((uv.x * 0.85 + uv.y * 0.55) - (0.35 + 0.35 * sin(iTime * 0.45)), 2.0) * 18.0);
                float edgeTop = smoothstep(0.28, 0.0, uv.y);
                float edgeRim = smoothstep(0.14, 0.0, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));

                float intensity = (band * 0.45 + wave * 0.14) * (0.45 + 0.55 * edgeTop) + edgeRim * 0.38;

                float3 darkTint = mix(float3(0.22, 0.82, 0.72), float3(0.88, 0.96, 1.0), wave);
                float3 lightTint = mix(float3(0.08, 0.62, 0.52), float3(1.0, 1.0, 1.0), 0.72);
                float3 col = mix(darkTint, lightTint, iLightMode);

                float maxAlpha = mix(0.11, 0.16, iLightMode);
                float a = clamp(intensity * maxAlpha, 0.0, maxAlpha);
                return half4(half3(col * a), half(a));
            }
        """
    }
}
