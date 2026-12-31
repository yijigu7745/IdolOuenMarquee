package com.idol.ouen.marquee.appwidget

import com.idol.ouen.widget.ScrollDirection

/** 小组件宽高关系 */
enum class WidgetAspect { WIDE, TALL, SQUARE }

/**
 * 桌面小组件支持的 9 种尺寸（单元格）。每个尺寸对应一个独立的 AppWidgetProvider。
 */
enum class WidgetShape(val key: String, val cellsW: Int, val cellsH: Int) {
    W4x2("4x2", 4, 2),
    W4x1("4x1", 4, 1),
    W1x4("1x4", 1, 4),
    W2x4("2x4", 2, 4),
    W5x3("5x3", 5, 3),
    W3x5("3x5", 3, 5),
    W1x5("1x5", 1, 5),
    W5x1("5x1", 5, 1),
    W4x4("4x4", 4, 4);

    val label: String get() = "${cellsW}×${cellsH}"

    /** 无 options 时的最小尺寸（dp） */
    val minWidthDp: Int get() = cellsW * 70 - 30
    val minHeightDp: Int get() = cellsH * 70 - 30

    val aspect: WidgetAspect
        get() = when {
            cellsW > cellsH -> WidgetAspect.WIDE
            cellsW < cellsH -> WidgetAspect.TALL
            else -> WidgetAspect.SQUARE
        }

    val providerClass: Class<*>
        get() = when (this) {
            W4x2 -> HomeWidget4x2Provider::class.java
            W4x1 -> HomeWidget4x1Provider::class.java
            W1x4 -> HomeWidget1x4Provider::class.java
            W2x4 -> HomeWidget2x4Provider::class.java
            W5x3 -> HomeWidget5x3Provider::class.java
            W3x5 -> HomeWidget3x5Provider::class.java
            W1x5 -> HomeWidget1x5Provider::class.java
            W5x1 -> HomeWidget5x1Provider::class.java
            W4x4 -> HomeWidget4x4Provider::class.java
        }

    companion object {
        val homeShapes: List<WidgetShape> = entries

        fun fromKey(key: String?): WidgetShape =
            entries.firstOrNull { it.key == key } ?: W4x2
    }
}

/**
 * 按宽高关系给出可选滚动方向：
 * - 宽 > 高：向左、向右；
 * - 宽 < 高：默认（且仅）竖屏；
 * - 宽 = 高：向左、向右、竖屏。
 */
fun allowedDirections(aspect: WidgetAspect): List<ScrollDirection> = when (aspect) {
    WidgetAspect.WIDE -> listOf(ScrollDirection.LEFT, ScrollDirection.RIGHT)
    WidgetAspect.TALL -> listOf(ScrollDirection.VERTICAL)
    WidgetAspect.SQUARE -> listOf(ScrollDirection.LEFT, ScrollDirection.RIGHT, ScrollDirection.VERTICAL)
}

/** 根据组件实际像素宽高约束最终滚动方向 */
fun resolveWidgetDirection(configured: ScrollDirection, width: Int, height: Int): ScrollDirection {
    val diff = width - height
    return when {
        diff < -2 -> ScrollDirection.VERTICAL
        diff > 2 -> if (configured == ScrollDirection.RIGHT) ScrollDirection.RIGHT else ScrollDirection.LEFT
        else -> when (configured) {
            ScrollDirection.LEFT, ScrollDirection.RIGHT, ScrollDirection.VERTICAL -> configured
            ScrollDirection.BOUNCE -> ScrollDirection.LEFT
        }
    }
}
