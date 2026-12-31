package com.idol.ouen.widget

import android.content.Context
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * 字体加载与缓存：
 * 1. 优先加载 [MarqueeFont.assetName] 对应的 assets 字体文件；
 * 2. 文件不存在或解析失败时，回退到 [MarqueeFont.fallbackFamily] 系统字族（sans-serif / serif）；
 * 3. 再叠加粗体/斜体样式（无对应字重时由系统合成），结果按 字体+样式 缓存，避免重复解析。
 */
internal object MarqueeTypefaceCache {

    private val cache = ConcurrentHashMap<String, Typeface>()
    private val missingAssets = ConcurrentHashMap.newKeySet<String>()

    fun resolve(context: Context, font: MarqueeFont, bold: Boolean, italic: Boolean): Typeface {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val key = "${font.name}#$style"
        cache[key]?.let { return it }

        val base = loadBase(context.applicationContext, font)
        val typeface = runCatching { Typeface.create(base, style) }.getOrDefault(base)
        cache[key] = typeface
        return typeface
    }

    private fun loadBase(context: Context, font: MarqueeFont): Typeface {
        val asset = font.assetName
        if (asset != null && asset !in missingAssets) {
            cache["asset:$asset"]?.let { return it }
            val loaded = runCatching { Typeface.createFromAsset(context.assets, asset) }.getOrNull()
            if (loaded != null) {
                cache["asset:$asset"] = loaded
                return loaded
            }
            // 记录缺失，避免每次重建画笔都重复尝试打开资源
            missingAssets += asset
        }

        val family = font.fallbackFamily
        if (family != null) {
            val key = "family:$family"
            return cache.getOrPut(key) {
                runCatching { Typeface.create(family, Typeface.NORMAL) }.getOrDefault(Typeface.DEFAULT)
            }
        }
        return Typeface.DEFAULT
    }
}

/**
 * 获取字体对应的 [Typeface]（带缓存与系统字族回退）。
 * 组件内部渲染与宿主 UI 的字体预览（如字体选择列表）共用同一份缓存。
 */
fun MarqueeFont.createTypeface(
    context: Context,
    bold: Boolean = false,
    italic: Boolean = false
): Typeface = MarqueeTypefaceCache.resolve(context, this, bold, italic)

/**
 * 小篆（崇羲篆體）只覆盖传统字形体系，现代简体字（如「欢」「马」「灯」）常无篆形。
 * 映射表按崇羲篆體的 cmap 预筛选：仅保留繁体篆形确实存在的简体字（如 欢->歡、马->馬），
 * 其余字符原样保留。其他字体不做转换。
 * 映射表来自 assets/fonts/xiaozhuan_s2t.txt（OpenCC STCharacters，Apache-2.0，已按字体收字过滤）。
 */
internal object SealTextAdapter {

    private const val MAP_ASSET = "fonts/xiaozhuan_s2t.txt"

    @Volatile
    private var mapping: Map<Char, Char>? = null

    fun adapt(context: Context, font: MarqueeFont, text: String): String {
        if (font != MarqueeFont.XIAOZHUAN || text.isEmpty()) return text
        val map = loadMapping(context.applicationContext) ?: return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(map[ch] ?: ch)
        }
        return sb.toString()
    }

    private fun loadMapping(context: Context): Map<Char, Char>? {
        mapping?.let { return it }
        val loaded = runCatching {
            val map = HashMap<Char, Char>(4096)
            context.assets.open(MAP_ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isEmpty() || line[0] == '#') return@forEach
                    val tab = line.indexOf('	')
                    if (tab == 1 && line.length == 3) map[line[0]] = line[2]
                }
            }
            map
        }.getOrNull()
        mapping = loaded
        return loaded
    }
}
