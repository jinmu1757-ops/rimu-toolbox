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
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme

/**
 * 0.2.21：主题内核切到 Miuix 官方 ThemeController。
 *
 * - 动态取色 = ColorSchemeMode.Monet* + keyColor = null（用系统壁纸色），
 *   官方 currentColors() 会生成整套配色，**background / surface 一起变**，
 *   主界面容器色自然跟着莫奈走。
 * - 手动主题色 = 非 Monet 模式 + keyColor = 预设色（Monet 模式下 keyColor 生效）。
 * - 调色板样式 / 颜色规格 = controller 的 paletteStyle / colorSpec。
 * - 纯黑背景优先：深色态且开纯黑时强制用纯黑 colors 覆盖 surface / background，
 *   Monet 生成的背景色此时不生效（设置页会写明这一点）。
 *
 * ThemeController 的属性是 val，所以状态变化时用 remember(key...) 重建控制器。
 */
@Composable
fun RimuTheme(
    mode: Int,
    dynamicColor: Boolean,
    themeColor: String,
    pureBlack: Boolean,
    paletteStyle: String,
    colorSpec: String,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val seed: Color? = if (dynamicColor) null else ThemeSpec.colorOf(themeColor)
    val schemeMode = if (dynamicColor) {
        when (mode) {
            1 -> ColorSchemeMode.MonetLight
            2 -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        }
    } else {
        when (mode) {
            1 -> ColorSchemeMode.Light
            2 -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
    }
    val palette = ThemeSpec.paletteOf(paletteStyle)
    val spec = ThemeSpec.specOf(colorSpec)
    val controller = remember(schemeMode, seed, palette, spec) {
        ThemeController(
            colorSchemeMode = schemeMode,
            keyColor = seed,
            paletteStyle = palette,
            colorSpec = spec,
        )
    }

    if (pureBlack && dark) {
        // 纯黑优先：直接给 MiuixTheme 一套纯黑 surface/background 的 colors，
        // 绕过 controller 在 Monet 模式下生成的背景色。
        MiuixTheme(
            colors = darkColorScheme(
                primary = seed ?: Color(0xFF277AF7),
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color.Black,
                surfaceContainer = Color.Black,
                surfaceContainerHigh = Color.Black,
                surfaceContainerHighest = Color(0xFF0A0A0A),
            ),
        ) { ThemeChrome(dark, content) }
    } else {
        MiuixTheme(controller = controller) { ThemeChrome(dark, content) }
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
