package com.idol.ouen.core.ui.ios

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import com.idol.ouen.core.R
import com.idol.ouen.core.databinding.DialogIosAlertBinding

/**
 * iOS 27 Liquid Glass 风格确认弹窗：高圆角毛玻璃卡片 + 居中标题/说明 +
 * 胶囊主/次按钮；API 31+ 开启窗口背景模糊（真实毛玻璃）。
 * 用于在发起权限/敏感能力请求前征得用户确认。
 */
class IosAlertDialog private constructor(context: Context) : Dialog(context) {

    private val binding = DialogIosAlertBinding.inflate(LayoutInflater.from(context))

    init {
        setContentView(binding.root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.25f)
            applyGlassBlur(24)
        }
        setCancelable(true)
        setCanceledOnTouchOutside(false)
    }

    private fun Window.applyGlassBlur(radiusDp: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val radius = (radiusDp * context.resources.displayMetrics.density).toInt()
                setBackgroundBlurRadius(radius)
            }
        }
    }

    companion object {

        /**
         * 显示确认弹窗；点击确认按钮后回调 [onConfirm]，取消则仅关闭。
         */
        fun show(
            context: Context,
            title: String,
            message: String,
            confirmText: String? = null,
            cancelText: String? = null,
            onConfirm: () -> Unit
        ) {
            val dialog = IosAlertDialog(context)
            dialog.binding.alertTitle.text = title
            if (message.isEmpty()) {
                dialog.binding.alertMessage.visibility = View.GONE
            } else {
                dialog.binding.alertMessage.text = message
            }
            dialog.binding.cancelButton.text = cancelText ?: context.getString(R.string.dialog_deny)
            dialog.binding.confirmButton.text = confirmText ?: context.getString(R.string.dialog_allow)
            dialog.binding.cancelButton.setOnClickListener { dialog.dismiss() }
            dialog.binding.confirmButton.setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
            dialog.show()
        }
    }
}
