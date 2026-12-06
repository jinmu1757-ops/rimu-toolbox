package com.rimu.toolbox.ui.nav

import androidx.compose.runtime.compositionLocalOf
import top.yukonga.miuix.kmp.nav.core.NavBackStack

/**
 * 极简导航器：只做 push / pop，页面栈由 Miuix NavDisplay 驱动。
 * 参考 HyperLyric 的 Navigator 与 InstallerX-Revived 的 Navigator，
 * 去掉了它们的结果总线与防重入逻辑，本项目暂时用不到。
 */
class Navigator(private val backStack: NavBackStack) {

    fun navigate(route: Route) {
        // 防重复入栈：连点两次不会叠两层
        if (backStack.lastOrNull() == route) return
        backStack.add(route)
    }

    fun pop() {
        // 永远保留 Main 作为栈底；栈见底时系统接管 → 正常退出 App
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
}

val LocalNavigator = compositionLocalOf<Navigator> {
    error("Navigator 未提供：请在 AppNavigation 里包一层 CompositionLocalProvider")
}
