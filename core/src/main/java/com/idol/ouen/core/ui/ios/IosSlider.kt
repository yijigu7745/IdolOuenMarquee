package com.idol.ouen.core.ui.ios

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.idol.ouen.core.R

/**
 * iOS 27 Liquid Glass 风格滑杆：半透明玻璃胶囊轨道 + 蓝色渐变进度 + 玻璃球滑块。
 */
class IosSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var min: Float = 0f
        private set
    var max: Float = 1f
        private set
    var value: Float = 0f
        private set

    private var listener: ((Float) -> Unit)? = null
    private val density = resources.displayMetrics.density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimColor = context.getColor(R.color.ios_rim)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(110, 255, 255, 255)
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = rimColor
    }
    private val thumbColors = intArrayOf(
        context.getColor(R.color.ios_thumb_top),
        context.getColor(R.color.ios_thumb_mid),
        context.getColor(R.color.ios_thumb_bottom)
    )
    private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(6f * density, 0f, 2.5f * density, Color.argb(70, 0, 0, 0))
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setRange(min: Float, max: Float, initial: Float, onChange: (Float) -> Unit) {
        this.min = min
        this.max = max
        this.value = initial.coerceIn(min, max)
        listener = onChange
        invalidate()
    }

    fun setValue(v: Float) {
        val clamped = v.coerceIn(min, max)
        if (clamped != value) {
            value = clamped
            invalidate()
        }
    }

    private fun fraction() = if (max > min) (value - min) / (max - min) else 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            trackPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                context.getColor(R.color.ios_slider_track_top),
                context.getColor(R.color.ios_slider_track_bottom),
                Shader.TileMode.CLAMP
            )
            progressPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                context.getColor(R.color.ios_slider_progress_start),
                context.getColor(R.color.ios_slider_progress_end),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val thumbR = height / 2f - 5f * density
        val trackH = 9f * density
        val cy = height / 2f
        val left = thumbR
        val right = width - thumbR
        val x = left + fraction() * (right - left)
        val half = trackH / 2f

        // 玻璃轨道
        rect.set(left, cy - half, right, cy + half)
        canvas.drawRoundRect(rect, half, half, trackPaint)
        rect.set(left, cy - half + 1f * density, right, cy + half - 1f * density)
        canvas.drawRoundRect(rect, half, half, sheenPaint)

        // 蓝色渐变进度
        if (x > left) {
            rect.set(left, cy - half, x, cy + half)
            canvas.drawRoundRect(rect, half, half, progressPaint)
        }

        // 玻璃球滑块
        canvas.drawCircle(x, cy, thumbR, thumbShadowPaint)
        thumbPaint.shader = RadialGradient(
            x - thumbR * 0.35f, cy - thumbR * 0.45f, thumbR * 1.7f,
            thumbColors,
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, cy, thumbR, thumbPaint)
        canvas.drawCircle(x, cy, thumbR - 0.5f * density, rimPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val thumbR = height / 2f - 5f * density
                val left = thumbR
                val right = width - thumbR
                val t = ((event.x - left) / (right - left)).coerceIn(0f, 1f)
                value = min + t * (max - min)
                invalidate()
                listener?.invoke(value)
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
