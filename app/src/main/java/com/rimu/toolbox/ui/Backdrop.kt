package com.rimu.toolbox.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 0.2.22 照搬 InstallerX-Revived 的 ui/theme/Backdrop.kt；
 * 0.2.25 结合 Miuix 官方 blur 源码做受控恢复。
 *
 * 关键点是 rememberLayerBackdrop 必须带 onDraw：先画一层不透明 surface 再
 * drawContent()。官方 blur 文档明确写过「layerBackdrop 只捕获自身绘制的内容，
 * 不包含父级背景；捕获内容存在透明区域时，模糊颜色会扩散到透明像素」。
 * 0.2.21 直接 rememberLayerBackdrop() 不带 onDraw，内容层里有透明/网页区域，
 * 就是「打开模糊直接闪退且再也起不来」的根因。
 *
 * 返回 null 时整条链路完全不接触任何 blur API（低版本自动回退）。
 *
 * 另一半修复在 App.kt：官方 LayerBackdrop.shouldSkipSampling 明确要求
 * "Place consumers outside the layerBackdrop capture"，且官方中文文档写明
 * 「如果采样源由祖先捕获或正在录制，Miuix 会跳过该次采样」。InstallerX 的
 * InstallerMiuixBackdropSurface 把 layerBackdrop 放在 Scaffold content 内层，
 * TopAppBar / NavigationBar / FloatingBottomBar 全在捕获层外，本工程照此对齐。
 */
@Composable
fun rememberBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    if (!enableBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val surfaceColor = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}

/** 有 backdrop 时栏体透明，交给 textureBlur 画采样结果 */
@Composable
fun LayerBackdrop?.appBarColor(): Color =
    this?.let { Color.Transparent } ?: MiuixTheme.colorScheme.surface

/** 内容层采样源：backdrop 为 null 时返回 Modifier，不录制 */
fun Modifier.contentBackdrop(backdrop: LayerBackdrop?): Modifier =
    this.then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)

/**
 * 0.2.26：通栏底栏照 InstallerX-Revived `SettingsCompactLayout` 的结构：
 *   Box( Modifier.textureBlur(...).background(barColor) ) { NavigationBar(color = barColor) }
 * 模糊画在栏体容器上，而不是挂在 NavigationBar 自身；barColor 透明时由
 * textureBlur 提供采样结果，不透明时 background 就是普通 surface 底栏。
 */
@Composable
fun Modifier.barSurfaceBlur(backdrop: LayerBackdrop?): Modifier {
    val barColor = backdrop.appBarColor()
    // 与上游 installerMiuixBlurEffect 一致：混合色取 surface 的 80%，
    // 不能取 barColor（模糊开启时它是 Color.Transparent，copy 后会变成半透明黑）。
    val blendColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.8f)
    return this
        .then(
            backdrop?.let {
                Modifier.textureBlur(
                    backdrop = it,
                    shape = RectangleShape,
                    blurRadius = 25f,
                    colors = BlurColors(
                        blendColors = listOf(BlendColorEntry(color = blendColor)),
                    ),
                )
            } ?: Modifier,
        )
        .background(barColor)
}

/** 顶栏 / 底栏的玻璃模糊，带 80% surface 混合，避免纯透明看不清字 */
@Composable
fun Modifier.barBlurEffect(
    backdrop: LayerBackdrop?,
    shape: Shape = RectangleShape,
): Modifier {
    if (backdrop == null) return this
    val blendColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.8f)
    return this.then(
        Modifier.textureBlur(
            backdrop = backdrop,
            shape = shape,
            blurRadius = 25f,
            colors = BlurColors(blendColors = listOf(BlendColorEntry(color = blendColor))),
        ),
    )
}
