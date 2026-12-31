package com.idol.ouen.marquee.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.idol.ouen.core.R as CoreR
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.databinding.DialogBorderLightSheetBinding
import kotlin.math.roundToInt

/**
 * 全屏播放的"配置灯带"底部弹窗：
 * - 从屏幕下方弹出（复用 core 的 iOS 风格滑入动画与玻璃面板背景）；
 * - 配置项实时生效：每次修改立即通过 [onChanged] 提交草稿（整体替换预览槽位配置）；
 * - "取消"不保存任何修改：通过 [onCancel] 回放打开弹窗前的快照还原；
 * - "确定"保留已生效的修改并关闭；
 * - 灯珠间距 / 宽度 / 圆角 / 宽度上限 / 圆角步进 / 转动方向 / 速度值仅在此弹窗配置。
 */
class BorderLightSheetDialog private constructor(context: Context) : Dialog(context) {

    private val binding = DialogBorderLightSheetBinding.inflate(LayoutInflater.from(context))
    private lateinit var draft: SlotConfig

    init {
        setContentView(binding.root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.25f)
            setWindowAnimations(CoreR.style.IosBottomSheetAnimation)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    setBackgroundBlurRadius(
                        (32 * context.resources.displayMetrics.density).toInt()
                    )
                }
            }
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.mandatorySystemGestures()
            )
            binding.root.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            binding.lightSheet.setPadding(
                binding.lightSheet.paddingLeft,
                binding.lightSheet.paddingTop,
                binding.lightSheet.paddingRight,
                SHEET_BASE_PADDING_BOTTOM_DP * context.resources.displayMetrics.density.toInt() + safe.bottom
            )
            WindowInsetsCompat.CONSUMED
        }
        setCancelable(true)
        setCanceledOnTouchOutside(false)
        // 点击遮罩等同取消（还原快照后关闭）；点击面板消费事件不关闭
        binding.root.setOnClickListener { actAsCancel() }
        binding.lightSheet.setOnClickListener { }
    }

    private var onCancelAction: (() -> Unit)? = null

    private fun actAsCancel() {
        onCancelAction?.invoke()
        dismiss()
    }

    private fun bind(
        initial: SlotConfig,
        onChanged: (SlotConfig) -> Unit,
        onCancel: (SlotConfig) -> Unit
    ) {
        draft = initial.copy()
        onCancelAction = { onCancel(initial) }
        val isLed = draft.borderLightStyle == SlotConfig.LIGHT_STYLE_LED
        binding.sheetLedGroup.visibility = if (isLed) View.VISIBLE else View.GONE
        val ctx = context

        // 速度值：0 为常亮（频闪）/ 静止（LED 流动）
        binding.sheetSpeedValue.text = draft.borderLightStrobeSpeed.toString()
        binding.sheetSpeedSlider.setRange(0f, 10f, draft.borderLightStrobeSpeed.toFloat()) { v ->
            draft = draft.copy(borderLightStrobeSpeed = v.roundToInt().coerceIn(0, 10))
            binding.sheetSpeedValue.text = draft.borderLightStrobeSpeed.toString()
            onChanged(draft)
        }

        if (isLed) {
            binding.sheetSpacingValue.text = draft.borderLightSpacing.toString()
            binding.sheetSpacingSlider.setRange(1f, 10f, draft.borderLightSpacing.toFloat()) { v ->
                draft = draft.copy(borderLightSpacing = v.roundToInt().coerceIn(1, 10))
                binding.sheetSpacingValue.text = draft.borderLightSpacing.toString()
                onChanged(draft)
            }
            binding.sheetFlowSegment.setItems(
                listOf(
                    ctx.getString(com.idol.ouen.marquee.R.string.flow_forward),
                    ctx.getString(com.idol.ouen.marquee.R.string.flow_reverse)
                )
            ) { idx ->
                draft = draft.copy(borderLightFlowReversed = idx == 1)
                onChanged(draft)
            }
            binding.sheetFlowSegment.setSelected(if (draft.borderLightFlowReversed) 1 else 0)
        }

        // 边框宽度：范围 1~宽度上限；上限变化时重设宽度滑杆范围并收敛宽度
        fun refreshWidthSlider() {
            binding.sheetWidthValue.text = "${draft.fsBorderLightWidthDp}dp"
            binding.sheetWidthSlider.setRange(
                SlotConfig.FS_LIGHT_WIDTH_MIN_DP.toFloat(),
                draft.fsBorderLightWidthMaxDp.toFloat(),
                draft.fsBorderLightWidthDp.toFloat()
            ) { v ->
                draft = draft.copy(
                    fsBorderLightWidthDp = SlotConfig.normalizeFsLightWidth(
                        v.roundToInt(), draft.fsBorderLightWidthMaxDp
                    )
                )
                binding.sheetWidthValue.text = "${draft.fsBorderLightWidthDp}dp"
                onChanged(draft)
            }
        }
        binding.sheetWidthMaxValue.text = "${draft.fsBorderLightWidthMaxDp}dp"
        binding.sheetWidthMaxSlider.setRange(
            SlotConfig.FS_LIGHT_WIDTH_LIMIT_MIN_DP.toFloat(),
            SlotConfig.FS_LIGHT_WIDTH_LIMIT_MAX_DP.toFloat(),
            draft.fsBorderLightWidthMaxDp.toFloat()
        ) { v ->
            val maxDp = SlotConfig.normalizeFsLightWidthMax(v.roundToInt())
            draft = draft.copy(
                fsBorderLightWidthMaxDp = maxDp,
                fsBorderLightWidthDp = draft.fsBorderLightWidthDp.coerceAtMost(maxDp)
            )
            binding.sheetWidthMaxValue.text = "${draft.fsBorderLightWidthMaxDp}dp"
            refreshWidthSlider()
            onChanged(draft)
        }
        refreshWidthSlider()

        // 边框圆角：0~绝对上限，按当前步进吸附；步进变化时重对齐已存圆角
        binding.sheetRadiusValue.text = "${draft.fsBorderLightRadiusDp}dp"
        binding.sheetRadiusSlider.setRange(
            SlotConfig.FS_LIGHT_RADIUS_MIN_DP.toFloat(),
            SlotConfig.FS_LIGHT_RADIUS_MAX_DP.toFloat(),
            draft.fsBorderLightRadiusDp.toFloat()
        ) { v ->
            draft = draft.copy(
                fsBorderLightRadiusDp = SlotConfig.normalizeFsLightRadius(
                    v.roundToInt(), draft.fsBorderLightRadiusStepDp
                )
            )
            binding.sheetRadiusValue.text = "${draft.fsBorderLightRadiusDp}dp"
            onChanged(draft)
        }
        binding.sheetRadiusStepValue.text = "${draft.fsBorderLightRadiusStepDp}dp"
        binding.sheetRadiusStepSlider.setRange(
            SlotConfig.FS_LIGHT_RADIUS_STEP_MIN.toFloat(),
            SlotConfig.FS_LIGHT_RADIUS_STEP_MAX.toFloat(),
            draft.fsBorderLightRadiusStepDp.toFloat()
        ) { v ->
            val step = v.roundToInt().coerceIn(SlotConfig.FS_LIGHT_RADIUS_STEP_MIN, SlotConfig.FS_LIGHT_RADIUS_STEP_MAX)
            draft = draft.copy(
                fsBorderLightRadiusStepDp = step,
                fsBorderLightRadiusDp = SlotConfig.normalizeFsLightRadius(draft.fsBorderLightRadiusDp, step)
            )
            binding.sheetRadiusStepValue.text = "${draft.fsBorderLightRadiusStepDp}dp"
            binding.sheetRadiusValue.text = "${draft.fsBorderLightRadiusDp}dp"
            onChanged(draft)
        }

        binding.sheetCancelButton.setOnClickListener { actAsCancel() }
        binding.sheetConfirmButton.setOnClickListener {
            onChanged(draft)
            dismiss()
        }
    }

    companion object {
        private const val SHEET_BASE_PADDING_BOTTOM_DP = 14

        fun show(
            activity: android.app.Activity,
            initial: SlotConfig,
            onChanged: (SlotConfig) -> Unit,
            onCancel: (SlotConfig) -> Unit
        ) {
            val dialog = BorderLightSheetDialog(activity)
            dialog.bind(initial, onChanged, onCancel)
            dialog.show()
        }
    }
}
