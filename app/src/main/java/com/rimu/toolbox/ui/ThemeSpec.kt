package com.rimu.toolbox.ui

import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color

/**
 * 0.2.20：主题色表，对应 InstallerX Revived「动态取色 / 手动主题色」那一组。
 * 用官方 lightColorScheme(primary = ...) / darkColorScheme(primary = ...)
 * 注入 Miuix 主题，所有 Miuix 组件（Switch / Checkbox / 按钮 / 选中态）
 * 都会跟着换色，不需要额外依赖。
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

    /**
     * 动态取色：Android 12+ 直接读系统壁纸派生的 accent1_500，
     * 与「Material You / 动态取色」同源；低版本回退到默认蓝。
     * 这是纯 Android 平台 API，不引入任何新依赖。
     */
    fun systemAccent(ctx: Context): Color = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Color(ctx.getColor(android.R.color.system_accent1_500))
        } else {
            colorOf("blue")
        }
    } catch (e: Throwable) {
        colorOf("blue")
    }
}
