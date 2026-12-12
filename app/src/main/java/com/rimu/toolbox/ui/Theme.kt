package com.rimu.toolbox.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowInsetsControllerCompat
import com.rimu.toolbox.data.Prefs
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

object RimuTheme {
    val state: ThemeState
        @Composable @ReadOnlyComposable
        get() = LocalThemeState.current

    val isDark: Boolean
        @Composable @ReadOnlyComposable
        get() = state.isDark

    val useBlur: Boolean
        @Composable @ReadOnlyComposable
        get() = state.useBlur

    val useFloatingBar: Boolean
        @Composable @ReadOnlyComposable
        get() = state.useFloatingBar

    val customColors: Boolean
        @Composable @ReadOnlyComposable
        get() = state.customColors

    val dynamicColor: Boolean
        @Composable @ReadOnlyComposable
        get() = state.dynamicColor

    val pureBlack: Boolean
        @Composable @ReadOnlyComposable
        get() = state.pureBlack

    val seedColor: Color
        @Composable @ReadOnlyComposable
        get() = state.seedColor

    val themeMode: Int
        @Composable @ReadOnlyComposable
        get() = state.themeMode

    val paletteStyle: String
        @Composable @ReadOnlyComposable
        get() = state.paletteStyle

    val colorSpec: String
        @Composable @ReadOnlyComposable
        get() = state.colorSpec
}

/**
 * 0.2.27 主题层重构（按用户确认的范围：主题层 + 主界面骨架）。
 *
 * 对照 Miuix 官方 `ThemeController` 与 InstallerX-Revived 的 `InstallerTheme` /
 * `InstallerMiuixTheme`：
 *  - 不再由 `RimuApp` 逐项传 8 个参数；这里自己订阅 `Prefs` 的全局 Compose 状态，
 *    算一份 `ThemeState` 快照，用 `CompositionLocalProvider` 下发给整个界面树
 *  - `movableContentOf` 与上游同款：主题切换时把内容整体搬家，不重建 composition，
 *    避免「换个主题色页面状态被重置」这类反复出现的问题
 *  - controller 生成整套 Monet 配色（含 background / surface）；纯黑只覆盖 surface
 *  - Manifest 的 `enableOnBackInvokedCallback`、NavDisplay 的预测性返回不在此层
 *
 * 上游 `InstallerTheme` 同时支持 material3 引擎与 `useMiuixOs4`，本工程按之前的约定
 * 排除「UI 引擎 / MIUIX UI 版本」，所以只保留 Miuix 分支，不引入 material3 依赖。
 */
@Composable
fun RimuTheme(content: @Composable () -> Unit) {
    val preservedContent = remember {
        movableContentOf<@Composable () -> Unit> { targetContent -> targetContent() }
    }

    val mode by Prefs.themeModeState
    val customColors by Prefs.customColorsState
    val dynamicColor by Prefs.dynamicColorState
    val themeColorKey by Prefs.themeColorState
    val pureBlack by Prefs.pureBlackState
    val paletteStyle by Prefs.paletteStyleState
    val colorSpec by Prefs.colorSpecState
    val useBlur by Prefs.blurEffectState
    val useFloatingBar by Prefs.floatingTabState

    val isDark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val seed: Color = ThemeSpec.colorOf(themeColorKey)
    val palette = ThemeSpec.paletteOf(paletteStyle)
    val spec = ThemeSpec.specOf(colorSpec)

    val state = ThemeState(
        themeMode = mode,
        customColors = customColors,
        dynamicColor = dynamicColor,
        seedKey = themeColorKey,
        seedColor = seed,
        pureBlack = pureBlack,
        paletteStyle = paletteStyle,
        colorSpec = colorSpec,
        useBlur = useBlur,
        useFloatingBar = useFloatingBar,
        isDark = isDark,
    )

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
        // 保留 controller 生成的整套动态色（含 background / surface），
        // 纯黑只把 surface 覆盖为黑色，不整块绕过 controller。
        val colors = MiuixTheme.colorScheme
        MiuixTheme(
            colors = if (pureBlack && isDark) colors.copy(surface = Color.Black) else colors,
        ) {
            CompositionLocalProvider(LocalThemeState provides state) {
                ThemeChrome(isDark) { preservedContent(content) }
            }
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
