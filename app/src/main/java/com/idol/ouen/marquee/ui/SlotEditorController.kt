package com.idol.ouen.marquee.ui

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.TextView
import com.idol.ouen.core.ui.ios.IosBottomSheetDialog
import com.idol.ouen.core.ui.ios.IosSheetItem
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.databinding.ViewSlotEditorBinding
import com.idol.ouen.marquee.mvi.MarqueeIntent
import com.idol.ouen.marquee.mvi.MarqueeReducer
import com.idol.ouen.marquee.mvi.MarqueeViewModel
import com.idol.ouen.widget.MarqueeFont
import com.idol.ouen.widget.ScrollDirection
import com.idol.ouen.widget.TextStyle
import com.idol.ouen.widget.createTypeface
import kotlin.math.roundToInt

/**
 * 通用跑马灯配置编辑器控制器：把 [ViewSlotEditorBinding] 绑定到指定槽位，
 * 预览页与设置页三个子页签复用同一套交互与渲染逻辑。
 */
class SlotEditorController(
    private val activity: Activity,
    private val binding: ViewSlotEditorBinding,
    private val slot: MarqueeSlot,
    private val vm: MarqueeViewModel,
    private val showFps: Boolean = false,
    private val showBorderLight: Boolean = false,
    private val directionProvider: (SlotConfig) -> List<ScrollDirection>,
    private val hintProvider: ((SlotConfig) -> String?)? = null
) {

    private val chips = linkedMapOf<TextStyle, TextView>()
    private var currentDirections: List<ScrollDirection> = emptyList()
    private val colorRow: ColorPaletteRow
    private var borderLightColorRow: ColorPaletteRow? = null

    init {
        binding.textInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString() ?: ""
                if (text != vm.state.value.config(slot).text) {
                    vm.dispatch(MarqueeIntent.TextChanged(slot, text))
                }
            }
        })

        binding.fontRow.setOnClickListener { showFontSheet() }

        binding.sizeSlider.setRange(
            MarqueeReducer.MIN_TEXT_SP, MarqueeReducer.MAX_TEXT_SP, 48f
        ) { vm.dispatch(MarqueeIntent.TextSizeChanged(slot, it)) }

        binding.speedSlider.setRange(
            MarqueeReducer.MIN_SPEED, MarqueeReducer.MAX_SPEED, 1f
        ) { vm.dispatch(MarqueeIntent.SpeedChanged(slot, it)) }

        binding.fpsGroup.visibility = if (showFps) View.VISIBLE else View.GONE
        if (showFps) {
            binding.fpsSlider.setRange(
                MarqueeReducer.MIN_FPS.toFloat(), MarqueeReducer.MAX_FPS.toFloat(), 20f
            ) { value ->
                val fps = ((value / MarqueeReducer.FPS_STEP).roundToInt() * MarqueeReducer.FPS_STEP)
                    .coerceIn(MarqueeReducer.MIN_FPS, MarqueeReducer.MAX_FPS)
                vm.dispatch(MarqueeIntent.FpsChanged(slot, fps))
            }
        }

        binding.borderLightCard.visibility = if (showBorderLight) View.VISIBLE else View.GONE
        if (showBorderLight) {
            binding.borderLightSwitch.setOnCheckedChangeListener { enabled ->
                vm.dispatch(MarqueeIntent.BorderLightEnabledChanged(slot, enabled))
            }
            borderLightColorRow = ColorPaletteRow(
                activity = activity,
                container = binding.borderLightColorRow,
                presets = ColorPaletteRow.TEXT_PRESETS,
                preserveAlpha = false,
                showAlphaInPicker = false,
                pickerTitle = activity.getString(com.idol.ouen.marquee.R.string.picker_border_light)
            ) { color -> vm.dispatch(MarqueeIntent.BorderLightColorChanged(slot, color)) }
            binding.borderLightStyleSegment.setItems(
                listOf(
                    activity.getString(com.idol.ouen.marquee.R.string.style_light_strobe),
                    activity.getString(com.idol.ouen.marquee.R.string.style_light_led)
                )
            ) { idx ->
                val style = if (idx == 1) SlotConfig.LIGHT_STYLE_LED else SlotConfig.LIGHT_STYLE_STROBE
                vm.dispatch(MarqueeIntent.BorderLightStyleChanged(slot, style))
            }
        }

        chips[TextStyle.BOLD] = binding.chipBold
        chips[TextStyle.ITALIC] = binding.chipItalic
        chips[TextStyle.STROKE] = binding.chipStroke
        chips[TextStyle.SHADOW] = binding.chipShadow
        chips[TextStyle.NEON] = binding.chipNeon
        chips.forEach { (style, chip) ->
            chip.setOnClickListener { vm.dispatch(MarqueeIntent.StyleToggled(slot, style)) }
        }

        colorRow = ColorPaletteRow(
            activity = activity,
            container = binding.colorRow,
            presets = ColorPaletteRow.TEXT_PRESETS,
            preserveAlpha = false,
            showAlphaInPicker = false,
            pickerTitle = activity.getString(com.idol.ouen.marquee.R.string.picker_text_color)
        ) { color -> vm.dispatch(MarqueeIntent.ColorSelected(slot, color)) }
    }

    fun render(cfg: SlotConfig) {
        if (binding.textInput.text.toString() != cfg.text) {
            binding.textInput.setText(cfg.text)
            binding.textInput.setSelection(cfg.text.length)
        }
        binding.fontValue.text = cfg.font.label
        binding.fontValue.typeface = cfg.font.createTypeface(activity)

        binding.sizeSlider.setValue(cfg.textSizeSp)
        binding.sizeValue.text = "${cfg.textSizeSp.toInt()} sp"

        binding.speedSlider.setValue(cfg.speed)
        binding.speedValue.text = String.format("%.1fx", cfg.speed)

        if (showFps) {
            binding.fpsSlider.setValue(cfg.frameRate.toFloat())
            binding.fpsValue.text = "${cfg.frameRate} fps"
        }

        renderDirection(cfg)

        chips.forEach { (style, chip) ->
            val on = style in cfg.styles
            chip.setBackgroundResource(
                if (on) com.idol.ouen.marquee.R.drawable.bg_chip_on else com.idol.ouen.marquee.R.drawable.bg_chip_off
            )
            chip.setTextColor(
                activity.getColor(
                    if (on) com.idol.ouen.core.R.color.ios_on_primary
                    else com.idol.ouen.core.R.color.ios_label
                )
            )
        }

        colorRow.render(cfg.textColor)

        if (showBorderLight) {
            binding.borderLightSwitch.setChecked(cfg.borderLightEnabled)
            binding.borderLightOptions.visibility =
                if (cfg.borderLightEnabled) View.VISIBLE else View.GONE
            borderLightColorRow?.render(cfg.borderLightColor)
            binding.borderLightStyleSegment.setSelected(
                if (cfg.borderLightStyle == SlotConfig.LIGHT_STYLE_LED) 1 else 0
            )
        }
    }

    private fun renderDirection(cfg: SlotConfig) {
        val dirs = directionProvider(cfg).ifEmpty { listOf(ScrollDirection.LEFT) }
        if (dirs != currentDirections) {
            currentDirections = dirs
            binding.directionSegment.setItems(dirs.map { it.label }, 0) { idx ->
                currentDirections.getOrNull(idx)?.let { dir ->
                    vm.dispatch(MarqueeIntent.DirectionChanged(slot, dir))
                }
            }
        }
        val selected = dirs.indexOf(cfg.direction).let { if (it >= 0) it else 0 }
        binding.directionSegment.setSelected(selected)

        val hint = hintProvider?.invoke(cfg)
        if (hint.isNullOrEmpty()) {
            binding.directionHint.visibility = View.GONE
        } else {
            binding.directionHint.visibility = View.VISIBLE
            binding.directionHint.text = hint
        }
    }

    private fun showFontSheet() {
        val fonts = MarqueeFont.entries
        IosBottomSheetDialog.show(
            context = activity,
            title = activity.getString(com.idol.ouen.marquee.R.string.sheet_select_font),
            items = fonts.map { font ->
                IosSheetItem(label = font.label, typeface = font.createTypeface(activity), tag = font)
            },
            selectedIndex = fonts.indexOf(vm.state.value.config(slot).font)
        ) { _, item ->
            (item.tag as? MarqueeFont)?.let { vm.dispatch(MarqueeIntent.FontSelected(slot, it)) }
        }
    }
}
