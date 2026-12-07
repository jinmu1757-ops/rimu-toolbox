package com.rimu.toolbox.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 0.2.9：按用户给的 HyperCeiler「作用域」页面截图重做澎湃 OS 加载圈。
 *
 * 截图里的形态不是渐变弧、也不是常规转圈进度条，而是：
 *  - 一圈**完整闭合的细圆环**（深色模式为纯白描边）
 *  - **圆心一个实心小圆点**
 *  - 环上一段同色高亮短弧匀速绕圈（静态帧下几乎看不出，转起来才有"在加载"的感觉）
 *
 * 所以这版去掉了 0.2.7 的渐变弧和粗轨道，改成
 * 「细环 + 中心点 + 纯色亮弧」，颜色统一取 Miuix onSurface，
 * 浅色/深色都不会出现突兀的品牌色。
 *
 * 下拉时 progress 控制亮弧长度；refreshing 时全速旋转 + 轻微呼吸。
 * 纯 Canvas 自绘，不引入任何新依赖 / 新 Miuix API。
 */
@Composable
fun MiuixLoadingRing(
    progress: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = MiuixTheme.colorScheme.onSurface

    val infinite = rememberInfiniteTransition(label = "loadingRing")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (refreshing) 1100 else 1800, easing = LinearEasing),
        ),
        label = "loadingSpin",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "loadingBreathe",
    )
    val sweep by animateFloatAsState(
        targetValue = if (refreshing) 62f else (14f + progress.coerceIn(0f, 1f) * 62f),
        animationSpec = tween(160, easing = LinearEasing),
        label = "loadingSweep",
    )

    Canvas(modifier = modifier) {
        // 细环：截图里约 2px 白色描边
        val stroke = 2f.dp.toPx()
        val pad = stroke / 2f + 1.dp.toPx()
        val diameter = (size.minDimension - pad * 2f) * (if (refreshing) breathe else 1f)
        val topLeft = Offset(
            (size.width - diameter) / 2f,
            (size.height - diameter) / 2f,
        )
        val arcSize = Size(diameter, diameter)
        val center = Offset(size.width / 2f, size.height / 2f)

        // ① 完整闭合的细圆环（低透明度底环）
        drawArc(
            color = ink.copy(alpha = 0.34f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke),
        )

        // ② 环上高亮短弧匀速绕圈（同色、无渐变）
        rotate(spin - 90f) {
            drawArc(
                color = ink,
                startAngle = 0f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }

        // ③ 圆心实心小点（截图里最显眼的特征）
        drawCircle(
            color = ink,
            radius = diameter * 0.095f,
            center = center,
        )
    }
}

/** 数据加载态的居中加载圈（说明文字由调用方自己放） */
@Composable
fun MiuixLoadingRingCentered(modifier: Modifier = Modifier) {
    MiuixLoadingRing(progress = 1f, refreshing = true, modifier = modifier)
}
