package com.rimu.toolbox.ui

import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * 0.2.20 起：主题色表；0.2.21 增加调色板样式 / 颜色规格表。
 * 全部映射到 Miuix 官方 ThemeController 的枚举，不自己实现配色算法。
 */
object ThemeSpec {
    data class Preset(val key: String, val label: String, val color: Color)

    val presets = listOf(
        Preset("blue", "默认蓝", Color(0xFF3482FF)),
        Preset("violet", "紫罗兰", Color(0xFF8C63F7)),
        Preset("cyan", "青碧", Color(0xFF00A9C8)),
        Preset("green", "竹青", Color(0xFF31A76A)),
        Preset("orange", "暖橙", Color(0xFFEE8A32)),
        Preset("pink", "樱粉", Color(0xFFE9679B)),
        Preset("red", "朱红", Color(0xFFE3554B)),
        Preset("graphite", "石墨", Color(0xFF6B7789)),
    )

    fun colorOf(key: String): Color = presets.firstOrNull { it.key == key }?.color
        ?: Color(0xFF3482FF)

    fun labelOf(key: String): String = presets.firstOrNull { it.key == key }?.label
        ?: "默认蓝"

    // ---- 调色板样式（Miuix ThemePaletteStyle 全部枚举条目）----
    val palettes = listOf(
        "TonalSpot" to "色调点（默认）",
        "Neutral" to "中性",
        "Vibrant" to "鲜艳",
        "Expressive" to "表现力",
        "Rainbow" to "彩虹",
        "FruitSalad" to "水果沙拉",
        "Monochrome" to "单色",
        "Fidelity" to "保真",
        "Content" to "内容",
        "Cmf" to "CMF",
    )

    fun paletteOf(key: String): ThemePaletteStyle = try {
        ThemePaletteStyle.valueOf(key)
    } catch (e: Throwable) {
        ThemePaletteStyle.TonalSpot
    }

    fun paletteLabel(key: String): String = palettes.firstOrNull { it.first == key }?.second
        ?: "色调点（默认）"

    // ---- 颜色规格（Miuix ThemeColorSpec）----
    val specs = listOf(
        "Spec2021" to "2021 规范（默认）",
        "Spec2025" to "2025 规范",
    )

    fun specOf(key: String): ThemeColorSpec = try {
        ThemeColorSpec.valueOf(key)
    } catch (e: Throwable) {
        ThemeColorSpec.Spec2021
    }

    fun specLabel(key: String): String = specs.firstOrNull { it.first == key }?.second
        ?: "2021 规范（默认）"
}
