package com.rimu.toolbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 0.2.24：加载转圈动画换成 InstallerX-Revived 解析软件包时用的官方组件。
 *
 * 上游位置（用户提供的 InstallerX-Revived-main 源码）：
 *   ui/page/miuix/installer/MiuixInstallerPage.kt
 *     is InstallerStage.Resolving, is InstallerStage.Analysing -> LoadingContent(...)
 *   ui/page/miuix/installer/sheetcontent/LoadingContent.kt
 *     InfiniteProgressIndicator()
 *   ui/page/miuix/installer/sheetcontent/InstallPreparingContent.kt
 *     InfiniteProgressIndicator()
 *   ui/page/miuix/widgets/MiuixBlockingLoadingDialog.kt
 *     InfiniteProgressIndicator()
 *
 * 即 Miuix 官方 `top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator`：
 * 「圆形指示器 + 一个绕圈的小点（orbiting dot）」，自带无限旋转。
 * 这正是之前那张 HyperCeiler「作用域」截图里想要的澎湃 OS 加载形态——
 * 之前几版用 Canvas 自绘细环 / 中心点 / 渐变亮弧去近似，都不对。
 *
 * 这里保留原函数名与签名，HomeScreen 下拉刷新调用点不用动：
 *  - progress 只用于跟手显现（透明度 + 轻微缩放），不再自绘弧长
 *  - refreshing 时全显并持续旋转
 *  - 0.2.27：颜色恢复官方默认（Color.Gray），不再跟随主题主色
 *
 * 不传 `color`，也不触碰较新版本才有的 size / strokeWidth /
 * orbitingDotSize 常量，避免 0.9.5-rc04 上出现 Unresolved reference。
 */
@Composable
fun MiuixLoadingRing(
    progress: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val appear = if (refreshing) 1f else (progress * 1.6f).coerceIn(0f, 1f)
    // 官方组件内部是 Spacer(modifier.size(20.dp)...)，外部 Modifier.size(...)
    // 会被它覆盖（0.2.24 传的 28.dp 其实没生效），且 rc04 是否暴露
    // size/strokeWidth 参数未确认，所以用 graphicsLayer 缩放视觉尺寸，
    // 布局占位不变、不引入新 API。
    // 0.2.26 调到 0.72（≈14.4dp）；0.2.29 按用户要求「再大一点」→
    // 0.92（≈18.4dp），仍小于官方 20dp，不裁切。
    val scale = 0.92f * (0.86f + 0.14f * appear)
    InfiniteProgressIndicator(
        modifier = modifier.graphicsLayer {
            alpha = appear
            scaleX = scale
            scaleY = scale
        },
        // 0.2.27：恢复官方默认颜色。官方 InfiniteProgressIndicator 默认
        // color = Color.Gray；此前取 MiuixTheme.colorScheme.primary 会随
        // 主题/莫奈/预设色变化，深色下过于抢眼。这里不传 color，只用默认。
    )
}

/** 数据加载态的居中加载圈（说明文字由调用方自己放） */
@Composable
fun MiuixLoadingRingCentered(modifier: Modifier = Modifier) {
    InfiniteProgressIndicator(
        modifier = modifier,
        color = MiuixTheme.colorScheme.primary,
    )
}
