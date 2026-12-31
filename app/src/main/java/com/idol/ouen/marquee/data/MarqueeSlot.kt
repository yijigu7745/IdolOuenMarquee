package com.idol.ouen.marquee.data

/**
 * 三个互相独立的跑马灯配置槽位：
 * 预览页、桌面组件、灵动岛，各自单独持久化。
 */
enum class MarqueeSlot(val key: String, val label: String) {
    PREVIEW("preview", "预览"),
    WIDGET("widget", "桌面组件"),
    ISLAND("island", "灵动岛");

    companion object {
        /** 设置页顶部的两个子页签 */
        val settingsSlots: List<MarqueeSlot> = listOf(WIDGET, ISLAND)
    }
}
