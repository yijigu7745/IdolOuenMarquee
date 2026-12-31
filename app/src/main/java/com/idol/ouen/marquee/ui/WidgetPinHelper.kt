package com.idol.ouen.marquee.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.idol.ouen.core.ui.ios.IosAlertDialog
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.appwidget.DeviceVendor
import com.idol.ouen.marquee.appwidget.VendorWidgetGuide
import com.idol.ouen.marquee.appwidget.WidgetShape
import com.idol.ouen.marquee.appwidget.WidgetVendorSupport

/**
 * 将指定尺寸的桌面小组件添加到桌面。
 *
 * 各厂商桌面差异较大（见 [WidgetVendorSupport]）：
 * - 小米：requestPinAppWidget 会走 MIUI 桌面的 AddItemActivity，但需 MIUI 私有「桌面快捷方式」AppOp，
 *   未收录第三方应用默认被拒绝且静默失败；这里在调用后回查 AppWidget 绑定数量，成功才提示已添加，
 *   失败则弹出小米小部件手动添加步骤。
 * - OPPO / 通用桌面：尝试 requestPinAppWidget 一键添加；
 * - vivo / 荣耀 / 华为 / 三星：默认桌面不支持一键添加，直接弹出该品牌的步骤弹窗，避免用户徒劳尝试。
 */
object WidgetPinHelper {

    fun pinHome(activity: Activity, shape: WidgetShape) {
        val guide = WidgetVendorSupport.guide(activity)
        val label = activity.getString(R.string.widget_pin_label_fmt, shape.label)
        if (!guide.pinSupported) {
            showGuide(activity, guide, prefix = activity.getString(R.string.widget_pin_manual_prefix_fmt, label))
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(
                activity,
                activity.getString(R.string.toast_pin_sdk_unsupported_fmt, label),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val manager = AppWidgetManager.getInstance(activity)
        if (!manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(
                activity,
                activity.getString(R.string.toast_pin_launcher_unsupported_fmt, label),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val component = ComponentName(activity, shape.providerClass)
        // 小米桌面在 AppOp 允许时会立即绑定新组件，被拒绝时静默失败：记录调用前的绑定数量用于回查
        val verifyXiaomi = guide.vendor == DeviceVendor.XIAOMI
        val beforeIds = if (verifyXiaomi) {
            runCatching { manager.getAppWidgetIds(component).toSet() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        val ok = runCatching {
            manager.requestPinAppWidget(component, null, null)
        }.getOrDefault(false)
        if (!ok) {
            Toast.makeText(
                activity,
                activity.getString(R.string.toast_pin_incomplete_fmt, label),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (verifyXiaomi) {
            Handler(Looper.getMainLooper()).postDelayed({
                if (activity.isFinishing || activity.isDestroyed) return@postDelayed
                val afterIds = runCatching {
                    AppWidgetManager.getInstance(activity).getAppWidgetIds(component).toSet()
                }.getOrDefault(beforeIds)
                if (afterIds.size > beforeIds.size) {
                    Toast.makeText(activity, activity.getString(R.string.toast_pin_added_fmt, label), Toast.LENGTH_LONG).show()
                } else {
                    showGuide(
                        activity,
                        guide,
                        prefix = activity.getString(R.string.widget_pin_xiaomi_prefix)
                    )
                }
            }, 700)
            return
        }
        Toast.makeText(activity, activity.getString(R.string.toast_pin_requested_fmt, label), Toast.LENGTH_LONG).show()
    }

    /** 展示当前品牌如何手动添加桌面小组件的说明弹窗 */
    fun showGuide(
        activity: Activity,
        guide: VendorWidgetGuide? = null,
        prefix: String? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val resolved = guide ?: WidgetVendorSupport.guide(activity)
        val message = buildString {
            if (!prefix.isNullOrBlank()) {
                append(prefix)
                append("\n\n")
            }
            append(resolved.fullText())
        }
        IosAlertDialog.show(
            context = activity,
            title = activity.getString(R.string.dialog_pin_guide_title_fmt, resolved.vendor.brandName),
            message = message,
            confirmText = activity.getString(R.string.dialog_got_it),
            cancelText = activity.getString(R.string.dialog_close),
            onConfirm = {}
        )
    }
}
