package com.idol.ouen.widget

/**
 * 文字风格，可多选叠加（组件自包含，不依赖业务层）。
 */
enum class TextStyle(val label: String) {
    BOLD("粗体"),
    ITALIC("斜体"),
    STROKE("描边"),
    SHADOW("投影"),
    NEON("霓虹发光")
}

/**
 * 滚动方向：横屏向左 / 横屏向右 / 横屏往返 / 竖屏（向上滚动）。
 */
enum class ScrollDirection(val label: String) {
    LEFT("向左"),
    RIGHT("向右"),
    BOUNCE("往返"),
    VERTICAL("竖屏")
}

/**
 * 跑马灯字体。
 *
 * [assetName] 为 assets 下的字体文件路径（ttf/otf/ttc），存在时优先加载；
 * 文件缺失时回退到 [fallbackFamily] 指定的系统字族，保证任何环境下都能正常渲染。
 * 内置字体见 `widget/src/main/assets/fonts/`，其余字体把字体文件按同名放入即可生效。
 */
enum class MarqueeFont(
    val label: String,
    val assetName: String?,
    val fallbackFamily: String?
) {
    DEFAULT("系统默认", null, null),
    HEITI("黑体", "fonts/heiti.ttf", "sans-serif"),
    FANGSONG("仿宋", "fonts/fangsong.ttf", "serif"),
    XIAOZHUAN("小篆", "fonts/xiaozhuan.otf", "serif"),
    MAOCAO("毛草", "fonts/maocao.ttf", "serif"),
    ZHENGKAI("正楷", "fonts/zhengkai.ttf", "serif"),
    XINGSHU("行书", "fonts/xingshu.ttf", "serif"),
    XINGKAI("行楷", "fonts/xingkai.ttf", "serif"),
    XUJINGLEI("徐静蕾", "fonts/xujinglei.ttf", "serif"),
    ROUND("圆润体", "fonts/round.ttf", "sans-serif")
}