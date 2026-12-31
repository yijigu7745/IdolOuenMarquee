package com.idol.ouen.marquee.appwidget

import android.os.Build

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

    fun guide(vendor: DeviceVendor = detect()): VendorWidgetGuide = when (vendor) {
        DeviceVendor.XIAOMI -> VendorWidgetGuide(
            vendor = vendor,
            pinSupported = true,
            summary = "小米 / Redmi（MIUI / HyperOS）桌面的小部件列表同时包含「支持小部件应用」与「安卓小部件」两个入口，原生 AppWidget 位于「安卓小部件」中。" +
                "本应用组件走标准 Android AppWidget 通路（不声明 miuiWidget 标识，未接入小米小部件平台），因此会直接显示在「安卓小部件」列表中。" +
                "注意：小米桌面的一键添加（requestPinAppWidget）会校验 MIUI 私有的「桌面快捷方式」AppOp，未收录的第三方应用默认被拒绝，因此请优先按手动步骤添加。",
            steps = listOf(
                "桌面双指捏合 → 点击「添加小部件」",
                "下滑到「支持小部件应用 → 全部 → 安卓小部件」，找到「跑马灯」",
                "长按组件拖到桌面指定尺寸的格子中"
            )
        )

        DeviceVendor.VIVO -> VendorWidgetGuide(
            vendor = vendor,
            summary = "vivo / iQOO（OriginOS）桌面为「原子组件」入口：标准 AppWidget 加 vivo 元数据" +
                "（vivo_widget / vivoWidgetVersion / vivo.widget.description）。本应用已为全部组件补齐声明；" +
                "vivo 默认桌面不支持一键添加，请从原子组件库手动添加到桌面。",
            steps = listOf(
                "桌面双指捏合 / 长按空白处 → 原子组件（添加组件）",
                "搜索「跑马灯」→ 长按拖到桌面"
            ),
            pinSupported = false
        )

        DeviceVendor.OPPO -> VendorWidgetGuide(
            vendor = vendor,
            summary = "OPPO / 一加 / 真我（ColorOS）桌面在「插件」中展示安卓原生小部件。",
            steps = listOf(
                "桌面双指捏合 → 「插件」→ 找到「跑马灯」",
                "选择需要的尺寸 → 添加到桌面"
            ),
            pinSupported = true
        )

        DeviceVendor.HONOR -> VendorWidgetGuide(
            vendor = vendor,
            summary = "荣耀（MagicOS）桌面在「小部件 → 经典小工具」中展示安卓原生小部件。",
            steps = listOf(
                "桌面双指捏合 → 小部件（经典小工具）",
                "找到「跑马灯」→ 拖到桌面使用"
            ),
            pinSupported = false
        )

        DeviceVendor.HUAWEI -> VendorWidgetGuide(
            vendor = vendor,
            summary = "华为（EMUI / HarmonyOS）桌面在「窗口小工具」中展示安卓原生小部件。",
            steps = listOf(
                "桌面双指捏合 → 窗口小工具",
                "找到「跑马灯」→ 添加到桌面"
            ),
            pinSupported = false
        )

        DeviceVendor.SAMSUNG -> VendorWidgetGuide(
            vendor = vendor,
            summary = "三星（One UI）桌面通过长按空白处进入「小部件」列表。",
            steps = listOf(
                "长按桌面空白处 → 小部件",
                "找到「跑马灯」→ 拖到桌面使用"
            ),
            pinSupported = false
        )

        DeviceVendor.OTHER -> VendorWidgetGuide(
            vendor = vendor,
            summary = "使用系统桌面小部件入口添加。",
            steps = listOf(
                "长按桌面空白处 → 小部件（窗口小工具）",
                "找到「跑马灯」→ 拖到桌面使用"
            ),
            pinSupported = true
        )
    }
}
