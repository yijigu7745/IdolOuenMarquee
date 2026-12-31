package com.idol.ouen.core.ui.ios

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.idol.ouen.core.R
import com.idol.ouen.core.databinding.DialogIosBottomSheetBinding
import kotlin.math.min

/**
 * 底部弹窗的通用列表项：可用于单选列表、操作菜单等任意场景。
 *
 * @param label      主标题
 * @param subtitle   可选的副标题
 * @param typeface   可选的自定义字体（如字体选择器中用字体本身预览名称）
 * @param enabled    是否可点击，禁用项置灰且不响应点击
 * @param tag        业务数据，回调时原样返回
 */
data class IosSheetItem(
    val label: CharSequence,
    val subtitle: CharSequence? = null,
    val typeface: Typeface? = null,
    val enabled: Boolean = true,
    val tag: Any? = null
)

/**
 * 通用的 iOS 27 Liquid Glass 风格底部弹窗（悬浮大圆角毛玻璃面板）：
 * - 底部滑入的悬浮玻璃面板 + 顶部拖动指示条；
 * - 圆角玻璃分组列表，支持标题、副标题、自定义字体、禁用项；
 * - 传入 [selectedIndex] 时展示单选对勾（`-1` 表示纯操作菜单）；
 * - 列表高度自适应，最多占屏幕约 58%，超出内部滚动并自动定位选中项；
 * - 可选的独立胶囊「取消」按钮，点击遮罩或返回键可关闭。
 */
class IosBottomSheetDialog private constructor(context: Context) : Dialog(context) {

    private val binding = DialogIosBottomSheetBinding.inflate(LayoutInflater.from(context))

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
            setWindowAnimations(R.style.IosBottomSheetAnimation)
            // 全面屏：弹窗窗口同样铺满整屏，再按 WindowInsets 给面板留出系统栏/手势条/挖孔空间
            WindowCompat.setDecorFitsSystemWindows(this, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    val radius = (32 * context.resources.displayMetrics.density).toInt()
                    setBackgroundBlurRadius(radius)
                }
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.mandatorySystemGestures()
            )
            binding.root.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setCancelable(true)
        setCanceledOnTouchOutside(false)
        // 点击遮罩关闭；点击面板消费事件不关闭
        binding.root.setOnClickListener { dismiss() }
        binding.sheet.setOnClickListener { }
    }

    private fun bind(
        title: CharSequence?,
        items: List<IosSheetItem>,
        selectedIndex: Int,
        cancelText: CharSequence?,
        dismissOnItemClick: Boolean,
        onItemClick: (index: Int, item: IosSheetItem) -> Unit
    ) {
        val res = context.resources
        val density = res.displayMetrics.density
        val rowHeight = (52 * density).toInt()
        val rowHeightWithSubtitle = (64 * density).toInt()
        val horizontalPadding = (16 * density).toInt()
        val dividerHeight = maxOf(1, (0.5f * density).toInt())
        val labelColor = context.getColor(R.color.ios_label)
        val dividerColor = context.getColor(R.color.ios_divider)
        val secondaryColor = context.getColor(R.color.ios_secondary)
        val accentColor = context.getColor(R.color.ios_blue)

        // 标题：为空时隐藏
        if (title.isNullOrEmpty()) {
            binding.sheetTitle.visibility = View.GONE
        } else {
            binding.sheetTitle.text = title
            binding.sheetTitle.visibility = View.VISIBLE
        }

        // 取消按钮：为空时隐藏
        if (cancelText.isNullOrEmpty()) {
            binding.cancelButton.visibility = View.GONE
        } else {
            binding.cancelButton.text = cancelText
            binding.cancelButton.visibility = View.VISIBLE
            binding.cancelButton.setOnClickListener { dismiss() }
        }

        val selectable = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, selectable, true)

        binding.sheetList.removeAllViews()
        var selectedRow: View? = null
        var totalHeight = 0
        val hasSelection = selectedIndex >= 0

        items.forEachIndexed { index, item ->
            val hasSubtitle = !item.subtitle.isNullOrEmpty()
            val height = if (hasSubtitle) rowHeightWithSubtitle else rowHeight
            totalHeight += height

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, height
                )
                setBackgroundResource(selectable.resourceId)
                setPadding(horizontalPadding, 0, horizontalPadding, 0)
                isClickable = true
                isEnabled = item.enabled
                alpha = if (item.enabled) 1f else 0.35f
            }

            val textColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            textColumn.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = item.label
                textSize = 18f
                setTextColor(labelColor)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                if (item.typeface != null) typeface = item.typeface
            })
            if (hasSubtitle) {
                textColumn.addView(TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    text = item.subtitle
                    textSize = 12f
                    setTextColor(secondaryColor)
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }
            row.addView(textColumn)

            if (hasSelection) {
                row.addView(TextView(context).apply {
                    text = "✓"
                    textSize = 18f
                    setTextColor(accentColor)
                    visibility = if (index == selectedIndex) View.VISIBLE else View.INVISIBLE
                })
            }

            row.setOnClickListener {
                if (!item.enabled) return@setOnClickListener
                if (dismissOnItemClick) dismiss()
                onItemClick(index, item)
            }
            binding.sheetList.addView(row)
            if (index == selectedIndex) selectedRow = row

            if (index < items.lastIndex) {
                totalHeight += dividerHeight
                binding.sheetList.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dividerHeight
                    ).apply {
                        marginStart = horizontalPadding
                        marginEnd = horizontalPadding
                    }
                    setBackgroundColor(dividerColor)
                })
            }
        }

        // 列表高度按内容自适应，最多占屏幕约 58%，超出内部滚动
        val maxListHeight = (res.displayMetrics.heightPixels * 0.58f).toInt()
        val scroll = binding.sheetScroll
        scroll.layoutParams = scroll.layoutParams.apply {
            height = min(totalHeight, maxListHeight)
        }

        // 选中项不在首屏时自动滚动到可见位置
        selectedRow?.let { row ->
            scroll.post { scroll.smoothScrollTo(0, row.top) }
        }
    }

    /**
     * 链式构建弹窗，适合需要自定义标题、取消文案、是否点击后关闭等场景。
     */
    class Builder(private val context: Context) {
        private var title: CharSequence? = null
        private var items: List<IosSheetItem> = emptyList()
        private var selectedIndex: Int = -1
        private var cancelText: CharSequence? = context.getString(R.string.dialog_cancel)
        private var dismissOnItemClick: Boolean = true
        private var onItemClick: (index: Int, item: IosSheetItem) -> Unit = { _, _ -> }

        fun setTitle(title: CharSequence?): Builder = apply { this.title = title }

        fun setItems(items: List<IosSheetItem>): Builder = apply { this.items = items }

        fun setSelectedIndex(index: Int): Builder = apply { selectedIndex = index }

        fun setCancelText(cancelText: CharSequence?): Builder = apply { this.cancelText = cancelText }

        fun setDismissOnItemClick(dismiss: Boolean): Builder = apply { dismissOnItemClick = dismiss }

        fun setOnItemClickListener(listener: (index: Int, item: IosSheetItem) -> Unit): Builder =
            apply { onItemClick = listener }

        fun build(): IosBottomSheetDialog {
            val dialog = IosBottomSheetDialog(context)
            dialog.bind(title, items, selectedIndex, cancelText, dismissOnItemClick, onItemClick)
            return dialog
        }

        fun show(): IosBottomSheetDialog = build().also { it.show() }
    }

    companion object {

        /**
         * 显示通用底部弹窗。
         *
         * @param selectedIndex 选中项下标；传 `-1` 时不显示对勾，作为普通操作菜单使用
         * @param onItemClick   点击某项后的回调（默认点击后自动关闭弹窗）
         */
        fun show(
            context: Context,
            items: List<IosSheetItem>,
            title: CharSequence? = null,
            selectedIndex: Int = -1,
            cancelText: CharSequence? = context.getString(R.string.dialog_cancel),
            dismissOnItemClick: Boolean = true,
            onItemClick: (index: Int, item: IosSheetItem) -> Unit
        ) {
            Builder(context)
                .setTitle(title)
                .setItems(items)
                .setSelectedIndex(selectedIndex)
                .setCancelText(cancelText)
                .setDismissOnItemClick(dismissOnItemClick)
                .setOnItemClickListener(onItemClick)
                .show()
        }
    }
}
