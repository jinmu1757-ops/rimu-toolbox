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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 0.2.7：MIUI / HyperCeiler「作用域」页面风格的加载圈。
 *
 * 不是单色圆弧转圈，而是：
 *  - 一圈很淡的轨道（track）
 *  - 一段 sweepGradient 渐变弧（尾端透明 → 主色），带圆头笔帽
 *  - 无限匀速旋转 + 轻微呼吸缩放，弧长随 pullProgress 增长
 *  - 刷新中（refreshing）全速旋转、弧长固定，纯色弧变成渐变弧
 *
 * 纯 Canvas 自绘，不引入任何新依赖 / 新 Miuix API。
 */
@Composable
fun MiuixLoadingRing(
    progress: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MiuixTheme.colorScheme.primary
    val track = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val infinite = rememberInfiniteTransition(label = "loadingRing")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (refreshing) 850 else 1400, easing = LinearEasing),
        ),
        label = "loadingSpin",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "loadingBreathe",
    )
    val sweep by animateFloatAsState(
        targetValue = if (refreshing) 268f else (36f + progress.coerceIn(0f, 1f) * 232f),
        animationSpec = tween(180, easing = LinearEasing),
        label = "loadingSweep",
    )

    val gradient = Brush.sweepGradient(
        0.00f to primary.copy(alpha = 0.06f),
        0.35f to primary.copy(alpha = 0.35f),
        0.75f to primary.copy(alpha = 0.92f),
        1.00f to primary,
    )

    Canvas(modifier = modifier) {
        val stroke = 3.2f.dp.toPx()
        val pad = stroke / 2f + 1.dp.toPx()
        val diameter = (size.minDimension - pad * 2f) * (if (refreshing) breathe else 1f)
        val topLeft = Offset(
            (size.width - diameter) / 2f,
            (size.height - diameter) / 2f,
        )
        val arcSize = Size(diameter, diameter)

        // 淡轨道
        drawArc(
            color = track.copy(alpha = 0.16f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        // 渐变弧：整体旋转，弧尾透明、弧头主色
        rotate(spin - 90f) {
            drawArc(
                brush = gradient,
                startAngle = 0f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** 数据加载态的居中加载圈（说明文字由调用方自己放） */
@Composable
fun MiuixLoadingRingCentered(modifier: Modifier = Modifier) {
    MiuixLoadingRing(progress = 1f, refreshing = true, modifier = modifier)
}
