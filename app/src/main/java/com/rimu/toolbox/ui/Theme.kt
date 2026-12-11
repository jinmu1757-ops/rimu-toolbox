package com.rimu.toolbox.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 0.2.20：以 Miuix 主题作为整个 App 的界面底层。
 *
 * 对照 InstallerX Revived 主题章节重构：
 *  - 浅色 / 深色 / 跟随系统（themeMode）
 *  - 动态取色：Android 12+ 读系统壁纸 accent（dynamicColor）
 *  - 手动主题色：注入 lightColorScheme / darkColorScheme 的 primary（themeColor）
 *
 * 刻意不用 ThemeController / ColorSchemeMode：项目锁在 miuix 0.9.5-rc04，
 * 而自定义配色只需官方 colorScheme 的 primary 命名参数即可，零新 API 风险。
 */
@Composable
fun RimuTheme(
    mode: Int,
    dynamicColor: Boolean,
    themeColor: String,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val accent: Color = if (dynamicColor) ThemeSpec.systemAccent(ctx) else ThemeSpec.colorOf(themeColor)

    // edge-to-edge 下系统状态栏是透明的，图标深浅要跟着 App 主题走，
    // 否则浅色主题会出现「白底 + 白图标」看不清的情况。
    val view = LocalView.current
    LaunchedEffect(dark) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        // 沉浸模式下不要给手势导航条补半透明底板（浅色主题尤其明显）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }

    val colors = if (dark) {
        darkColorScheme(
            primary = accent,
            primaryVariant = accent,
            primaryContainer = accent.copy(alpha = 0.82f),
        )
    } else {
        lightColorScheme(
            primary = accent,
            primaryVariant = accent,
            primaryContainer = accent.copy(alpha = 0.82f),
        )
    }

    MiuixTheme(colors = colors) {
        // 0.2.7：窗口底色 = 当前 Miuix surface。
        // 二级页面内容不足一屏、或列表滚到底部时，露在透明状态栏/手势导航栏
        // 后面的就是这块底色；写死浅色会让深色主题「破相」，看起来像没沉浸。
        val surface = MiuixTheme.colorScheme.surface
        LaunchedEffect(surface) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            window.setBackgroundDrawable(ColorDrawable(surface.toArgb()))
        }
        content()
    }
}
