package com.rimu.toolbox.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 0.2.27：集中式主题状态，照 InstallerX-Revived 的 `InstallerTheme` 方案。
 *
 * 之前主题参数由 `RimuApp` 逐项 `by Prefs.xxxState` 读出再传给 `RimuTheme`，
 * 主界面骨架又各自散落读 `Prefs.floatingTabState` / `Prefs.blurEffectState`，
 * 一条链上任何一处漏订阅都会造成「设置页改了、界面没跟上」这类反复出现的问题。
 * 现在 `RimuTheme` 自己订阅所有全局状态，算好一份不可变快照，用
 * `CompositionLocalProvider` 下发；骨架层统一通过 `RimuTheme.xxx` 只读访问。
 *
 * 上游是 `object InstallerTheme` + 一组 `staticCompositionLocalOf`。只读访问器
 * `object RimuTheme` 放在 Theme.kt 与 `@Composable fun RimuTheme` 同文件
 * （官方 MiuixTheme 正是 object 与同名 Composable 共存于同一文件的写法）。
 */
data class ThemeState(
    val themeMode: Int = 0,               // 0 跟随系统 / 1 浅色 / 2 深色
    val customColors: Boolean = true,     // 上游 useMiuixMonet
    val dynamicColor: Boolean = false,    // 基于壁纸
    val seedKey: String = "blue",
    val seedColor: Color = Color.Unspecified,
    val pureBlack: Boolean = false,
    val paletteStyle: String = "TonalSpot",
    val colorSpec: String = "Spec2021",
    val useBlur: Boolean = false,
    val useFloatingBar: Boolean = false,
    val isDark: Boolean = false,
)

val LocalThemeState = staticCompositionLocalOf { ThemeState() }
