package com.idol.ouen.marquee.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.idol.ouen.core.R as CoreR
import com.idol.ouen.core.ui.ios.IosSlider
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.databinding.DialogColorPickerBinding
import kotlin.math.roundToInt

/**
 * iOS 27 Liquid Glass 风格自定义颜色弹窗：
 * 高圆角毛玻璃卡片 + 居中标题 + 圆角色块/HEX 预览 + R/G/B（可选透明度）玻璃滑杆 + 胶囊按钮。
 */
class ColorPickerDialog private constructor(context: Context) : Dialog(context) {

    private val binding = DialogColorPickerBinding.inflate(LayoutInflater.from(context))
    private val density = context.resources.displayMetrics.density
    private val secondaryColor = context.getColor(com.idol.ouen.core.R.color.ios_secondary)

    init {
        setContentView(binding.root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((320 * density).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.25f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    setBackgroundBlurRadius((24 * density).toInt())
                }
            }
        }
        setCancelable(true)
        setCanceledOnTouchOutside(false)
    }

    private fun bind(
        title: String,
        initialColor: Int,
        showAlpha: Boolean,
        onPick: (Int) -> Unit
    ) {
        binding.pickerTitle.text = title
        val rgba = intArrayOf(
            Color.red(initialColor),
            Color.green(initialColor),
            Color.blue(initialColor),
            if (showAlpha) Color.alpha(initialColor) else 255
        )
        val labels = if (showAlpha) listOf(
            context.getString(R.string.color_channel_red),
            context.getString(R.string.color_channel_green),
            context.getString(R.string.color_channel_blue),
            context.getString(R.string.color_channel_alpha)
        ) else listOf(
            context.getString(R.string.color_channel_red),
            context.getString(R.string.color_channel_green),
            context.getString(R.string.color_channel_blue)
        )
        val valueViews = mutableListOf<TextView>()

        fun refresh() {
            val color = Color.argb(rgba[3], rgba[0], rgba[1], rgba[2])
            binding.colorSwatch.background = GradientDrawable().apply {
                cornerRadius = 18 * density
                setColor(color)
                setStroke((1 * density).toInt(), context.getColor(CoreR.color.ios_dot_stroke))
            }
            binding.colorSwatch.alpha = if (Color.alpha(color) == 0) 1f else 1f
            binding.colorHex.text = if (showAlpha) {
                String.format("#%08X", color)
            } else {
                String.format("#%06X", color and 0x00FFFFFF)
            }
            binding.colorRgba.text = if (showAlpha) {
                "R ${rgba[0]}  G ${rgba[1]}  B ${rgba[2]}  A ${rgba[3]}"
            } else {
                "R ${rgba[0]}  G ${rgba[1]}  B ${rgba[2]}"
            }
            valueViews.forEachIndexed { i, tv -> tv.text = rgba[i].toString() }
        }

        labels.forEachIndexed { i, label ->
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (if (i == 0) 4 else 10).let { it * density }.toInt(), 0, 0)
            }
            header.addView(TextView(context).apply {
                text = label
                textSize = 15f
                setTextColor(secondaryColor)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            })
            val valueView = TextView(context).apply {
                textSize = 14f
                typeface = Typeface.MONOSPACE
                setTextColor(secondaryColor)
            }
            valueViews.add(valueView)
            header.addView(valueView)
            binding.sliderContainer.addView(header)

            val slider = IosSlider(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, (40 * density).toInt()
                )
            }
            slider.setRange(0f, 255f, rgba[i].toFloat()) {
                rgba[i] = it.roundToInt().coerceIn(0, 255)
                refresh()
            }
            binding.sliderContainer.addView(slider)
        }

        refresh()

        binding.confirmButton.setOnClickListener {
            dismiss()
            onPick(Color.argb(rgba[3], rgba[0], rgba[1], rgba[2]))
        }
        binding.cancelButton.setOnClickListener { dismiss() }
    }

    companion object {
        fun show(
            activity: Activity,
            title: String,
            initialColor: Int,
            showAlpha: Boolean,
            onPick: (Int) -> Unit
        ) {
            val dialog = ColorPickerDialog(activity)
            dialog.bind(title, initialColor, showAlpha, onPick)
            dialog.show()
        }
    }
}

/**
 * 通用调色板行：预设颜色圆点 + 末尾“+”自定义颜色入口。
 * - [preserveAlpha] 为 true 时（如灵动岛背景，透明度由单独滑杆控制），
 *   选中判断按 RGB 比较，取色结果保留当前 alpha；
 * - 否则按完整 ARGB 比较与取色（如桌面组件背景，支持完全透明）。
 */
class ColorPaletteRow(
    private val activity: Activity,
    private val container: LinearLayout,
    private val presets: List<Int>,
    private val preserveAlpha: Boolean,
    private val showAlphaInPicker: Boolean,
    private val pickerTitle: String? = null,
    private val onPick: (Int) -> Unit
) {

    private val density = activity.resources.displayMetrics.density
    private val accentColor = activity.getColor(CoreR.color.ios_blue)
    private val dotStrokeColor = activity.getColor(CoreR.color.ios_dot_stroke)
    private val dotClearColor = activity.getColor(CoreR.color.ios_dot_clear)
    private val secondaryTextColor = activity.getColor(CoreR.color.ios_secondary)
    private val onPrimaryColor = activity.getColor(CoreR.color.ios_on_primary)
    private val size = (36 * density).toInt()
    private val margin = (8 * density).toInt()
    private val presetDots = mutableListOf<Pair<Int, View>>()
    private lateinit var customDot: TextView
    private var currentColor: Int = Color.WHITE

    init {
        build()
    }

    fun render(color: Int) {
        currentColor = color
        val selectedRgb = color and 0x00FFFFFF
        var anySelected = false
        presetDots.forEach { (preset, dot) ->
            val selected = if (preserveAlpha) {
                (preset and 0x00FFFFFF) == selectedRgb
            } else {
                preset == color
            }
            if (selected) anySelected = true
            val display = if (preserveAlpha) {
                // 透明度由灵动岛单独滑杆控制，色点始终按不透明展示，仅用描边表示选中
                Color.argb(255, Color.red(preset), Color.green(preset), Color.blue(preset))
            } else {
                preset
            }
            styleDot(dot, display, selected)
        }
        styleCustomDot(selected = !anySelected)
    }

    private fun build() {
        presets.forEach { preset ->
            val dot: View = if (Color.alpha(preset) == 0) {
                TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        setMargins(margin, 0, margin, 0)
                    }
                    text = activity.getString(R.string.transparent_dot_badge)
                    textSize = 11f
                    gravity = Gravity.CENTER
                    setTextColor(secondaryTextColor)
                }
            } else {
                View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        setMargins(margin, 0, margin, 0)
                    }
                }
            }
            dot.setOnClickListener {
                val alpha = if (preserveAlpha) Color.alpha(currentColor) else Color.alpha(preset)
                onPick(
                    Color.argb(
                        alpha,
                        Color.red(preset),
                        Color.green(preset),
                        Color.blue(preset)
                    )
                )
            }
            presetDots.add(preset to dot)
            container.addView(dot)
        }
        customDot = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(margin, 0, margin, 0)
            }
            text = "+"
            textSize = 20f
            gravity = Gravity.CENTER
            setOnClickListener {
                ColorPickerDialog.show(
                    activity = activity,
                    title = pickerTitle ?: activity.getString(R.string.picker_default),
                    initialColor = currentColor,
                    showAlpha = showAlphaInPicker
                ) { picked ->
                    onPick(
                        if (preserveAlpha) {
                            Color.argb(
                                Color.alpha(currentColor),
                                Color.red(picked),
                                Color.green(picked),
                                Color.blue(picked)
                            )
                        } else {
                            picked
                        }
                    )
                }
            }
        }
        container.addView(customDot)
    }

    private fun styleDot(dot: View, color: Int, selected: Boolean) {
        val isTransparent = Color.alpha(color) == 0
        dot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (isTransparent) {
                setColor(dotClearColor)
                setStroke(
                    ((if (selected) 3 else 1) * density).toInt(),
                    if (selected) accentColor else dotStrokeColor
                )
            } else {
                setColor(color)
                if (selected) {
                    setStroke((3 * density).toInt(), accentColor)
                } else {
                    setStroke((1 * density).toInt(), dotStrokeColor)
                }
            }
        }
    }

    private fun styleCustomDot(selected: Boolean) {
        val transparent = Color.alpha(currentColor) == 0
        val display = if (transparent) dotClearColor
        else Color.argb(255, Color.red(currentColor), Color.green(currentColor), Color.blue(currentColor))
        customDot.text = "+"
        customDot.setTextColor(
            if (selected && !transparent) onPrimaryColor else accentColor
        )
        customDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (selected) display else dotClearColor)
            if (selected) {
                setStroke((3 * density).toInt(), accentColor)
            } else {
                setStroke((1 * density).toInt(), dotStrokeColor)
            }
        }
    }

    companion object {
        val TEXT_PRESETS = listOf(
            Color.WHITE,
            Color.BLACK,
            Color.parseColor("#FF3B30"),
            Color.parseColor("#FF9500"),
            Color.parseColor("#FFCC00"),
            Color.parseColor("#34C759"),
            Color.parseColor("#5AC8FA"),
            Color.parseColor("#0A84FF"),
            Color.parseColor("#AF52DE"),
            Color.parseColor("#FF2D55")
        )

        val WIDGET_BG_PRESETS = listOf(
            Color.TRANSPARENT,
            Color.parseColor("#0B0B10"),
            Color.BLACK,
            Color.WHITE,
            Color.parseColor("#0A84FF"),
            Color.parseColor("#AF52DE"),
            Color.parseColor("#34C759"),
            Color.parseColor("#FF3B30"),
            Color.parseColor("#FF9500")
        )

        val ISLAND_BG_PRESETS = listOf(
            Color.BLACK,
            Color.WHITE,
            Color.parseColor("#0A84FF"),
            Color.parseColor("#AF52DE"),
            Color.parseColor("#34C759"),
            Color.parseColor("#FF3B30"),
            Color.parseColor("#FF9500")
        )
    }
}
