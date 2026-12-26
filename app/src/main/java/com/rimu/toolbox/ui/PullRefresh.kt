package com.rimu.toolbox.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * 与首页下拉刷新**同规格**的可复用容器，供评分板块四个页面使用。
 *
 * 规格逐项对齐 HomeScreen：
 *  - `PointerEventPass.Initial` 旁听手势，不消费事件，verticalScroll 照常工作
 *  - 90.dp 触发阈值、150.dp 最大下拉、0.45 阻尼、0.32 跟手系数
 *  - 专属 36.dp 指示器空间 + `MiuixLoadingRing`（progress 1f 完整转圈）
 *  - 下拉即显示并全程常显，松手且过阈值才执行 [onRefresh]（对应原「强制刷新」）
 *  - 刷新期间 holdOffset 保持下拉位移；最短展示 500ms → 圈淡出收缩 →
 *    240ms 后 holdOffset 归零上移界面
 *  - spring 跟手 / tween(260) 恢复，与 pageScrollModifiers 的回弹位移相抵消
 *
 * [onRefresh] 是 suspend 动作，组件自己管 refreshing 与收尾时序。
 *
 * 0.3：[indicator] 供「首次进入先展示缓存、联网在后台进行」使用：页面内容已可见，
 * 仅用同款下拉加载动画（MiuixLoadingRing）提示后台刷新，不再显示文字加载提示。
 */
@Composable
fun PullRefreshColumn(
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    indicator: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val insets = LocalPageInsets.current
    // 0.2.34：抵消 overScrollVertical 叠加到 Column placement 的回弹位移，
    // 否则加载过程中圈会被自动上移，只有手指按住才看得到（首页同款修复）。
    val pageOverscrollOffset = LocalPageScrollBehavior.current?.state?.overscrollOffset ?: 0f

    var pullPx by remember { mutableFloatStateOf(0f) }
    var holdOffset by remember { mutableFloatStateOf(0f) }
    var refreshing by remember { mutableStateOf(false) }
    val refreshingNow = rememberUpdatedState(refreshing)
    val thresholdPx = remember(density) { with(density) { 90.dp.toPx() } }
    val maxPullPx = remember(density) { with(density) { 150.dp.toPx() } }

    fun doRefresh() {
        if (refreshingNow.value) return
        refreshing = true
        holdOffset = thresholdPx * 0.32f
        val startedAt = SystemClock.elapsedRealtime()
        scope.launch {
            try {
                onRefresh()
            } finally {
                val left = 500L - (SystemClock.elapsedRealtime() - startedAt)
                if (left > 0L) delay(left)
                refreshing = false
                delay(240L)
                holdOffset = 0f
            }
        }
    }

    val pullModifier = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                var ev = awaitPointerEvent(PointerEventPass.Initial)
                val down = ev.changes.firstOrNull { it.pressed } ?: continue
                if (scrollState.value != 0) continue
                var lastY = down.position.y
                var accum = 0f
                var tracking = true
                while (tracking) {
                    ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { tracking = false; break }
                    val dy = ch.position.y - lastY
                    lastY = ch.position.y
                    if (dy > 0f && scrollState.value == 0) {
                        accum += dy
                        pullPx = (accum * 0.45f).coerceIn(0f, maxPullPx)
                    } else if (dy < 0f) {
                        accum = 0f
                        pullPx = 0f
                    }
                }
                if (pullPx >= thresholdPx && !refreshingNow.value) doRefresh()
                pullPx = 0f
            }
        }
    }

    val pullTarget = if (holdOffset > 0f) holdOffset else pullPx * 0.32f
    val smoothOffset by animateFloatAsState(
        targetValue = pullTarget,
        animationSpec = if (pullPx > 0f || holdOffset > 0f) {
            spring<Float>(stiffness = Spring.StiffnessHigh)
        } else {
            tween<Float>(durationMillis = 260)
        },
        label = "pullOffset",
    )

    Box(modifier = modifier.fillMaxSize().then(pullModifier)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .offset { IntOffset(0, (smoothOffset - pageOverscrollOffset).roundToInt()) }
                .pageScrollModifiers()
                .scrollEndHaptic()
                .verticalScroll(scrollState, overscrollEffect = null)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Spacer(Modifier.height(insets.calculateTopPadding()))
            val indicatorVisible = pullPx > 0f || refreshing || indicator
            val indicatorHeight by animateDpAsState(
                targetValue = if (indicatorVisible) 36.dp else 0.dp,
                animationSpec = tween(durationMillis = 220),
                label = "indicatorSlot",
            )
            // 必须放在 Column 作用域，不能塞进下面的 Box（DSL_SCOPE_VIOLATION）
            AnimatedVisibility(
                visible = indicatorVisible,
                enter = fadeIn(tween(durationMillis = 120)),
                exit = fadeOut(tween(durationMillis = 150)),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(indicatorHeight)
                        .offset(y = (-6).dp).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixLoadingRing(progress = 1f, refreshing = refreshing || indicator)
                }
            }
            content()
            Spacer(Modifier.height(insets.calculateBottomPadding()))
        }
    }
}
