package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * 0.2.31：照 Miuix 官方 example/shared 的 `PageUtils.pageScrollModifiers` 接线。
 *
 * 官方把 `nestedScroll(behavior.nestedScrollConnection)` 挂在**滚动列本身**，
 * 并把 `overScrollVertical(onOffsetChanged = ...)` 的阻尼位移写进
 * `TopAppBarState.overscrollOffset`。此前本工程把 connection 挂在 Scaffold 上、
 * 滚动列只写不带回调的 `overScrollVertical()`，于是列表已经在最上端时继续下拉，
 * 越界位移只用于列表自身回弹，标题栏完全不跟随 —— 即「下拉无法下拉标题栏」。
 *
 * 同时把 Scaffold 的 insets 通过 [LocalPageInsets] 下发给各页面滚动列，
 * 由滚动列首尾 spacer 承担（与首页三个页面 0.2.29 的做法一致），
 * 内容才能滚进顶栏背后被 textureBlur 采样到。
 */
// 0.2.31 编译修复：staticCompositionLocalOf 的参数是
// `defaultFactory: () -> T`（非空函数类型），直接传 null 会报
// NULL_FOR_NONNULL_TYPE；默认空值要写成 `{ null }` 这个 lambda。
val LocalPageScrollBehavior = staticCompositionLocalOf<ScrollBehavior?> { null }

val LocalPageInsets = staticCompositionLocalOf { PaddingValues(0.dp) }

@Composable
fun Modifier.pageScrollModifiers(): Modifier {
    val behavior = LocalPageScrollBehavior.current
    val state = behavior?.state
    val onOffsetChanged: (Float) -> Unit = remember(state) {
        { offset -> state?.overscrollOffset = offset }
    }
    return this
        .overScrollVertical(onOffsetChanged = onOffsetChanged)
        .then(behavior?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier)
}
