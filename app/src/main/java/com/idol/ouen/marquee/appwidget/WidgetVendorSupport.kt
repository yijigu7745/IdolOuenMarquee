package com.idol.ouen.marquee.appwidget

import android.content.Context
import android.os.Build
import com.idol.ouen.marquee.R

/**
 * 设备品牌识别：
 * 不同厂商桌面添加小组件的入口、命名与一键添加（requestPinAppWidget）支持程度存在差异，
 * 需要在运行期识别品牌后给出对应的添加步骤与说明。
 */
enum class DeviceVendor(val brandName: String) {
    XIAOMI("小米 / Redmi"),
    VIVO("vivo / iQOO"),
    OPPO("OPPO / 一加 / 真我"),
    HONOR("荣耀"),
    HUAWEI("华为"),
    SAMSUNG("三星"),
    OTHER("通用 Android")
}

/** 单个品牌的桌面小组件添加说明 */
data class VendorWidgetGuide(
    val vendor: DeviceVendor,
    val summary: String,
    val steps: List<String>,
    /** 该品牌默认桌面是否支持 requestPinAppWidget 一键添加 */
    val pinSupported: Boolean
) {
    fun fullText(): String {
        val numbered = steps.mapIndexed { index, step -> "${index + 1}. $step" }.joinToString("\n")
        return "$summary\n\n$numbered"
    }
}

object WidgetVendorSupport {

    fun detect(): DeviceVendor {
        val brand = (Build.BRAND ?: "").lowercase()
        val manufacturer = (Build.MANUFACTURER ?: "").lowercase()
        val id = "$brand $manufacturer"
        return when {
            id.contains("xiaomi") || id.contains("redmi") || id.contains("poco") -> DeviceVendor.XIAOMI
            id.contains("vivo") || id.contains("iqoo") -> DeviceVendor.VIVO
            id.contains("oppo") || id.contains("oneplus") || id.contains("realme") -> DeviceVendor.OPPO
            id.contains("honor") -> DeviceVendor.HONOR
            id.contains("huawei") -> DeviceVendor.HUAWEI
            id.contains("samsung") -> DeviceVendor.SAMSUNG
            else -> DeviceVendor.OTHER
        }
    }

    fun guide(context: Context, vendor: DeviceVendor = detect()): VendorWidgetGuide = when (vendor) {
        DeviceVendor.XIAOMI -> VendorWidgetGuide(
            vendor = vendor,
            pinSupported = true,
            summary = context.getString(R.string.guide_xiaomi_summary),
            steps = context.resources.getStringArray(R.array.guide_xiaomi_steps).toList()
        )

        DeviceVendor.VIVO -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_vivo_summary),
            steps = context.resources.getStringArray(R.array.guide_vivo_steps).toList(),
            pinSupported = false
        )

        DeviceVendor.OPPO -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_oppo_summary),
            steps = context.resources.getStringArray(R.array.guide_oppo_steps).toList(),
            pinSupported = true
        )

        DeviceVendor.HONOR -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_honor_summary),
            steps = context.resources.getStringArray(R.array.guide_honor_steps).toList(),
            pinSupported = false
        )

        DeviceVendor.HUAWEI -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_huawei_summary),
            steps = context.resources.getStringArray(R.array.guide_huawei_steps).toList(),
            pinSupported = false
        )

        DeviceVendor.SAMSUNG -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_samsung_summary),
            steps = context.resources.getStringArray(R.array.guide_samsung_steps).toList(),
            pinSupported = false
        )

        DeviceVendor.OTHER -> VendorWidgetGuide(
            vendor = vendor,
            summary = context.getString(R.string.guide_other_summary),
            steps = context.resources.getStringArray(R.array.guide_other_steps).toList(),
            pinSupported = true
        )
    }
}
