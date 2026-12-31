package com.idol.ouen.core.ui.ios

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.idol.ouen.core.R
import kotlin.math.min

/**
 * iOS 27 Liquid Glass 风格分段选择器：半透明玻璃胶囊轨道 + 带阴影的玻璃滑块，单选。
 */
class IosSegmentedControl @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var items: List<String> = emptyList()
    private var selectedIndex = 0
    private var thumbPosition = 0f
    private var listener: ((Int) -> Unit)? = null
    private var animator: ValueAnimator? = null
    private val density = resources.displayMetrics.density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelColor = context.getColor(R.color.ios_label)
    private val secondaryColor = context.getColor(R.color.ios_secondary)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.ios_segment_thumb)
        setShadowLayer(5f * density, 0f, 2f * density, Color.argb(45, 0, 0, 0))
    }
    private val thumbGlossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = context.getColor(R.color.ios_rim)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f * resources.displayMetrics.scaledDensity
    }
    private val rect = RectF()
    private val thumbClip = Path()

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null) // 滑块阴影
    }

    fun setItems(labels: List<String>, selected: Int = 0, onSelected: (Int) -> Unit) {
        items = labels
        selectedIndex = selected.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
        thumbPosition = selectedIndex.toFloat()
        listener = onSelected
        invalidate()
    }

    fun setSelected(index: Int) {
        if (index != selectedIndex && index in items.indices) {
            selectedIndex = index
            animateThumb(index.toFloat())
            invalidate()
        }
    }

    private fun animateThumb(target: Float) {
        animator?.cancel()
        if (isInEditMode) {
            thumbPosition = target
            return
        }
        animator = ValueAnimator.ofFloat(thumbPosition, target).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                thumbPosition = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            trackPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                context.getColor(R.color.ios_segment_track_top),
                context.getColor(R.color.ios_segment_track_bottom),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (items.isEmpty()) return
        val r = height / 2f
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, r, r, trackPaint)
        canvas.drawRoundRect(rect, r, r, rimPaint)

        val segW = width.toFloat() / items.size
        val pad = 3f * density
        rect.set(
            thumbPosition * segW + pad, pad,
            (thumbPosition + 1) * segW - pad, height - pad
        )
        canvas.drawRoundRect(rect, r - pad, r - pad, thumbPaint)
        // 滑块顶部高光
        thumbClip.reset()
        thumbClip.addRoundRect(rect, r - pad, r - pad, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(thumbClip)
        thumbGlossPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom,
            context.getColor(R.color.ios_segment_gloss), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRect(rect, thumbGlossPaint)
        canvas.restore()

        val fm = textPaint.fontMetrics
        val baseY = height / 2f - (fm.ascent + fm.descent) / 2f
        for (i in items.indices) {
            textPaint.color = if (i == selectedIndex) labelColor else secondaryColor
            textPaint.isFakeBoldText = i == selectedIndex
            canvas.drawText(items[i], (i + 0.5f) * segW, baseY, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (items.isEmpty()) return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val segW = width.toFloat() / items.size
                val idx = min(items.size - 1, (event.x / segW).toInt().coerceAtLeast(0))
                if (idx != selectedIndex) {
                    selectedIndex = idx
                    animateThumb(idx.toFloat())
                    invalidate()
                    listener?.invoke(idx)
                }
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
