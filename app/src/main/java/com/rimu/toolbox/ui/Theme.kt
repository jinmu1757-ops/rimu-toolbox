package com.rimu.toolbox.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 0.2.22：主题内核按 InstallerX-Revived 的 InstallerTheme / InstallerMiuixTheme 照搬。
 *
 * 修掉两个实测问题：
 *  - 「背景仍未莫奈取色」：0.2.21 把 keyColor 传 null 交给库自己读壁纸，rc04
 *    这条路径没有生成整套 Monet 配色。InstallerX 是显式读
 *    android.R.color.system_accent1_500 传给 ThemeController，并且传 isDark。
 *  - 「调整预设颜色没有反应」：0.2.21 在动态取色开启时直接禁用主题色行且 seed 为
 *    null。照搬 InstallerX：自定义颜色为总开关，动态颜色（壁纸）关掉时
 *    keyColor = seedColor，点色板立即重建 controller。
 */
@Composable
fun RimuTheme(
    mode: Int,
    customColors: Boolean,
    dynamicColor: Boolean,
    themeColor: String,
    pureBlack: Boolean,
    paletteStyle: String,
    colorSpec: String,
    content: @Composable () -> Unit,
) {
    val isDark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val seed: Color = ThemeSpec.colorOf(themeColor)
    val palette = ThemeSpec.paletteOf(paletteStyle)
    val spec = ThemeSpec.specOf(colorSpec)

    val controller = if (customColors) {
        // --- Monet 引擎路径（InstallerX InstallerMiuixTheme 同款）---
        val keyColor = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colorResource(id = android.R.color.system_accent1_500)
        } else {
            seed
        }
        val schemeMode = when (mode) {
            1 -> ColorSchemeMode.MonetLight
            2 -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        }
        remember(schemeMode, keyColor, palette, spec, isDark) {
            ThemeController(
                colorSchemeMode = schemeMode,
                keyColor = keyColor,
                paletteStyle = palette,
                colorSpec = spec,
                isDark = isDark,
            )
        }
    } else {
        // --- 默认 Miuix 主题路径 ---
        val schemeMode = when (mode) {
            1 -> ColorSchemeMode.Light
            2 -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
        remember(schemeMode, isDark) {
            ThemeController(colorSchemeMode = schemeMode, isDark = isDark)
        }
    }

    MiuixTheme(controller = controller) {
        // InstallerX 同款：保留 controller 生成的整套动态色（含 background / surface），
        // 纯黑只把 surface 覆盖为黑色，不再整块绕过 controller。
        val colors = MiuixTheme.colorScheme
        MiuixTheme(
            colors = if (pureBlack && isDark) colors.copy(surface = Color.Black) else colors,
        ) {
            ThemeChrome(isDark, content)
        }
    }
}

/** 窗口底色与状态栏图标深浅，跟当前主题走 */
@Composable
private fun ThemeChrome(dark: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    LaunchedEffect(dark) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }
    val surface = MiuixTheme.colorScheme.surface
    LaunchedEffect(surface) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        window.setBackgroundDrawable(ColorDrawable(surface.toArgb()))
    }
    content()
}
