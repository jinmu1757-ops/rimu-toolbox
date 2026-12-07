package com.rimu.toolbox.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 0.2.7：对齐 HyperLyric「内容布局 → 双行歌词」排序弹窗（用户图 2）的通用组件。
 *
 * 这版把交互全部换成系统组件级体验：
 *  - 勾选改用 Miuix 官方 [Checkbox]：对勾路径 trim 动画 + spring 缩放 + 自带触感
 *  - **整行可点**切换勾选（点中间文字也能取消），不再只能点左侧圆点
 *  - 拖拽改长按触发（[detectDragGesturesAfterLongPress]），拖动项跟手位移、
 *    轻微放大 + 阴影，列表实时让位，跨行有触感反馈
 *  - 每行用 [key] 固定身份，重排时拖拽节点不会被复用打断
 *
 * 不引入 miuix-preference / reorderable 等新依赖，只用工程已验证模块 + Compose 基础手势。
 */
data class SortItem(
    val id: String,
    val name: String,
    val sub: String = "",
    val checked: Boolean = true,
)

@Composable
fun SortableList(
    items: MutableList<SortItem>,
    modifier: Modifier = Modifier,
    singleSelect: Boolean = false,
    maxChecked: Int = Int.MAX_VALUE,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { 56.dp.toPx() }
    val haptic = LocalHapticFeedback.current
    val title = MiuixTheme.colorScheme.onSurface
    val subColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val surface = MiuixTheme.colorScheme.surface

    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    fun toggle(id: String) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return
        val cur = items[idx]
        if (singleSelect) {
            if (cur.checked) return
            items.forEachIndexed { i, it -> items[i] = it.copy(checked = false) }
            items[idx] = cur.copy(checked = true)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            val canCheck = cur.checked || items.count { it.checked } < maxChecked
            if (!canCheck) return
            items[idx] = cur.copy(checked = !cur.checked)
            haptic.performHapticFeedback(
                if (cur.checked) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress,
            )
        }
    }

    Column(modifier) {
        // 遍历副本：拖拽回调里会 removeAt/add，避免并发修改
        items.toList().forEach { item ->
            key(item.id) {
                val isDragging = draggingId == item.id
                val lift by animateFloatAsState(
                    targetValue = if (isDragging) 1.035f else 1f,
                    label = "sortLift",
                )
                val elevation by animateDpAsState(
                    targetValue = if (isDragging) 10.dp else 0.dp,
                    label = "sortElev",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffset else 0f
                            scaleX = lift
                            scaleY = lift
                        }
                        .shadow(elevation, RoundedCornerShape(12.dp))
                        .background(
                            if (isDragging) surface else Color.Transparent,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { toggle(item.id) }
                        .pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = item.id
                                    dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = { draggingId = null; dragOffset = 0f },
                                onDragCancel = { draggingId = null; dragOffset = 0f },
                                onDrag = { change, drag ->
                                    change.consume()
                                    dragOffset += drag.y
                                    val i = items.indexOfFirst { it.id == item.id }
                                    if (i < 0) return@detectDragGesturesAfterLongPress
                                    when {
                                        dragOffset > rowPx * 0.55f && i < items.lastIndex -> {
                                            val moved = items.removeAt(i)
                                            items.add(i + 1, moved)
                                            dragOffset -= rowPx
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        dragOffset < -rowPx * 0.55f && i > 0 -> {
                                            val moved = items.removeAt(i)
                                            items.add(i - 1, moved)
                                            dragOffset += rowPx
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        else -> {
                                            dragOffset = dragOffset.coerceIn(
                                                -rowPx * 0.55f, rowPx * 0.55f,
                                            )
                                        }
                                    }
                                },
                            )
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Miuix 官方复选框：圆形容器 + 动画对勾 + 弹簧 + 自带触感
                    Checkbox(
                        state = if (item.checked) ToggleableState.On else ToggleableState.Off,
                        onClick = { toggle(item.id) },
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontSize = 15.sp, color = title, maxLines = 1)
                        if (item.sub.isNotBlank()) {
                            Text(item.sub, fontSize = 11.sp, color = subColor, maxLines = 1)
                        }
                    }
                    // 拖拽手柄：视觉提示 + 提示文字，长按整行任意位置都能拖
                    Box(
                        modifier = Modifier.size(42.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("≡", fontSize = 22.sp, color = subColor)
                    }
                }
            }
        }
    }
}

/**
 * 底部下拉栏版：图 2 那种「✕ 标题 ✓」顶栏 + 排序列表。
 * extraAction 可放「板块排序 ›」之类的次级入口。
 * 内容根加 navigationBarsPadding，避免「取消」压到全面屏手势条。
 */
@Composable
fun SortSheet(
    title: String,
    initial: List<SortItem>,
    onDismiss: () -> Unit,
    onConfirm: (List<SortItem>) -> Unit,
    singleSelect: Boolean = false,
    maxChecked: Int = Int.MAX_VALUE,
    extraAction: @Composable () -> Unit = {},
) {
    var show by remember { mutableStateOf(true) }
    val list = remember { mutableStateListOf<SortItem>().apply { addAll(initial) } }
    val titleColor = MiuixTheme.colorScheme.onSurface

    WindowBottomSheet(
        show = show,
        onDismissRequest = { show = false; onDismiss() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp),
        ) {
            // 0.2.8：对齐 HyperLyric「双行歌词」图 2 的顶栏 —— ✕ / 标题 / ✓
            // 全是纯文字，没有按钮背景、也没有水波纹 indication。
            // 文字仍用 Miuix 官方 Text，只是把可点击区域交给无外观的 clickable。
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "✕",
                    fontSize = 20.sp,
                    color = titleColor,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { show = false; onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Text(
                    title,
                    fontSize = 17.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "✓",
                    fontSize = 20.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { show = false; onConfirm(list.toList()) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            SortableList(items = list, singleSelect = singleSelect, maxChecked = maxChecked)
            extraAction()
            Spacer(Modifier.height(12.dp))
        }
    }
}
