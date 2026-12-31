package com.idol.ouen.core.ui.ios

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.idol.ouen.core.R

/**
 * iOS 27 Liquid Glass 风格开关：玻璃胶囊轨道 + 顶部镜面高光 + 玻璃球圆钮，带切换动画。
 */
class IosSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var checked: Boolean = false
        private set

    private var listener: ((Boolean) -> Unit)? = null
    private var fraction = 0f
    private var animator: ValueAnimator? = null
    private val density = resources.displayMetrics.density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = context.getColor(R.color.ios_rim)
    }
    private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(5f * density, 0f, 2f * density, Color.argb(60, 0, 0, 0))
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clipPath = Path()

    private val onTop = context.getColor(R.color.ios_switch_on_top)
    private val onBottom = context.getColor(R.color.ios_switch_on_bottom)
    private val offTop = context.getColor(R.color.ios_switch_off_top)
    private val offBottom = context.getColor(R.color.ios_switch_off_bottom)
    private val thumbColors = intArrayOf(
        context.getColor(R.color.ios_thumb_top),
        context.getColor(R.color.ios_thumb_mid),
        context.getColor(R.color.ios_thumb_bottom)
    )

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null) // 圆钮阴影
    }

    fun setOnCheckedChangeListener(l: (Boolean) -> Unit) {
        listener = l
    }

    fun setChecked(value: Boolean, animate: Boolean = true) {
        if (value == checked) return
        checked = value
        val target = if (value) 1f else 0f
        animator?.cancel()
        if (animate && !isInEditMode) {
            animator = ValueAnimator.ofFloat(fraction, target).apply {
                duration = 200
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    fraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            fraction = target
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            trackPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(), offTop, offBottom, Shader.TileMode.CLAMP
            )
            onPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(), onTop, onBottom, Shader.TileMode.CLAMP
            )
            sheenPaint.shader = LinearGradient(
                0f, 0f, 0f, h * 0.55f,
                Color.argb(110, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        rect.set(0f, 0f, w, h)
        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)

        // 轨道底色（关闭态）
        canvas.drawRoundRect(rect, r, r, trackPaint)
        // 开启态绿色玻璃叠加
        if (fraction > 0f) {
            onPaint.alpha = (fraction * 255).toInt()
            canvas.drawRoundRect(rect, r, r, onPaint)
            onPaint.alpha = 255
        }
        // 顶部镜面高光
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(0f, 0f, w, h * 0.55f, sheenPaint)
        canvas.restore()
        // 玻璃亮边
        canvas.drawRoundRect(rect, r, r, rimPaint)

        // 玻璃球圆钮
        val pad = 2.5f * density
        val thumbR = r - pad
        val cx = pad + thumbR + fraction * (w - 2f * (pad + thumbR))
        val cy = h / 2f
        canvas.drawCircle(cx, cy, thumbR, thumbShadowPaint)
        thumbPaint.shader = RadialGradient(
            cx - thumbR * 0.35f, cy - thumbR * 0.45f, thumbR * 1.7f,
            thumbColors,
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, thumbR, thumbPaint)
        val baseRimAlpha = Color.alpha(context.getColor(R.color.ios_rim))
        rimPaint.alpha = (baseRimAlpha * 1.45f).toInt().coerceAtMost(255)
        canvas.drawCircle(cx, cy, thumbR - 0.5f * density, rimPaint)
        rimPaint.alpha = baseRimAlpha
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                setChecked(!checked)
                listener?.invoke(checked)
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
