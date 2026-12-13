package com.rimu.toolbox.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 0.2.32：照用户提供的 HyperLyric 源码重构排序组件。
 *
 * 对应上游「内容布局 → 双行歌词 → 下一句歌词」编辑面板里的
 * `ui/component/ReorderableCheckboxList.kt`（调用点在 ContentLayoutSections.kt
 * 的 `LyricSecondaryContent.NEXT_LINE` 选择列表）：
 *  - 拖拽引擎用 `sh.calvin.reorderable:reorderable:3.1.0` 的
 *    `rememberReorderableLazyListState` + `ReorderableItem` + 长按手柄
 *  - 行形态照 `CheckboxPreference(checkboxLocation = Start, endActions = ...,
 *    holdDownState = isDragging)`：左侧复选框、右侧三横线手柄、拖拽行抬起
 *  - 整行可点切换（等价 onRowClick），长按手柄触发拖拽，跨行有触感反馈
 *
 * 与上游一处差异（如实说明）：本工程 miuix 锁 0.9.5-rc04，上游用 rc06，
 * `CheckboxPreference` 的 `endActions` / `checkboxLocation` / `holdDownState`
 * 参数在 rc04 未验证存在，因此这里用本工程已验证的 Miuix 官方 `Checkbox`
 * + 自绘行布局还原同款形态，拖拽引擎与交互完全一致。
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
    maxHeight: Dp = 420.dp,
) {
    if (items.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    val title = MiuixTheme.colorScheme.onSurface
    val subColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val surface = MiuixTheme.colorScheme.surface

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

    val currentOnMove by rememberUpdatedState<(Int, Int) -> Unit>({ from, to ->
        if (from != to && from in items.indices && to in items.indices) {
            items.add(to, items.removeAt(from))
        }
    })
    val state = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(state) { from, to ->
        currentOnMove(from.index, to.index)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth().heightIn(max = maxHeight),
        userScrollEnabled = !reorderableState.isAnyItemDragging,
        overscrollEffect = null,
    ) {
        items(items = items, key = { it.id }) { item ->
            ReorderableItem(state = reorderableState, key = item.id) { isDragging ->
                val interactionSource = remember { MutableInteractionSource() }
                val lift = if (isDragging) 1.03f else 1f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = lift
                            scaleY = lift
                        }
                        .shadow(if (isDragging) 10.dp else 0.dp, RoundedCornerShape(12.dp))
                        .background(
                            if (isDragging) surface else Color.Transparent,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { toggle(item.id) }
                        .longPressDraggableHandle(
                            onDragStarted = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            interactionSource = interactionSource,
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 左侧复选框（等价 CheckboxLocation.Start），整行点击统一切换
                    Checkbox(
                        state = if (item.checked) ToggleableState.On else ToggleableState.Off,
                        onClick = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontSize = 15.sp, color = title, maxLines = 1)
                        if (item.sub.isNotBlank()) {
                            Text(item.sub, fontSize = 11.sp, color = subColor, maxLines = 1)
                        }
                    }
                    // 右侧三横线拖拽手柄（等价 endActions）
                    DragHandleIcon()
                }
            }
        }
    }
}

/** 照 HyperLyric DragHandleIcon：Canvas 三条圆头短横线，颜色跟 Miuix 次要色 */
@Composable
private fun DragHandleIcon() {
    val handleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Canvas(
        modifier = Modifier
            .size(42.dp)
            .offset(x = 4.dp),
    ) {
        val strokeWidth = 2.dp.toPx()
        val lineEndX = size.width - strokeWidth / 2f - 4.dp.toPx()
        val lineStartX = lineEndX - size.width * 0.44f
        repeat(3) { index ->
            val y = size.height * (0.35f + index * 0.15f)
            drawLine(
                color = handleColor,
                start = Offset(lineStartX, y),
                end = Offset(lineEndX, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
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
