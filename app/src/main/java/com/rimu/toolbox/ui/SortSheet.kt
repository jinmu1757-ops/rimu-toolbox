package com.rimu.toolbox.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.IconButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 0.2.33：常用功能排序组件除文案和内容外，完全照搬 HyperLyric。
 *
 * 对照上游 `ui/component/ReorderableCheckboxList.kt`（调用点：
 * `ContentLayoutSections.kt` 的「下一句歌词」/ 双行歌词内容布局面板）：
 *  - `rememberReorderableLazyListState` + `ReorderableItem` + `longPressDraggableHandle`
 *  - 行组件就是 Miuix 官方 `CheckboxPreference`，参数一致：
 *    `checkboxLocation = CheckboxLocation.Start`、`endActions = { DragHandleIcon() }`、
 *    `holdDownState = isDragging`
 *  - `LazyColumn` 的 `state` / `fillMaxWidth().heightIn(max = maxHeight)` /
 *    `userScrollEnabled = !isAnyItemDragging` / `overscrollEffect = null`
 *  - `DragHandleIcon` 与上游逐行一致（Canvas 三条圆头横线、IconButtonDefaults.MinWidth、
 *    8.dp offset 抵消 CheckboxPreference 的 endActions 内边距）
 *
 * 上游最新提交已升级到 `miuix 0.9.5-rc04` + `kotlin 2.5.0`，与本工程完全一致，
 * 所以不再需要 0.2.32 那版自绘行布局的兼容写法。
 *
 * 保留项属于「文案和内容」：SortItem 的 name / sub 文本、条目数据、singleSelect /
 * maxChecked 业务约束，以及 SortSheet 的 ✕ / 标题 / ✓ 顶栏。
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
    state: LazyListState = rememberLazyListState(),
    onChanged: () -> Unit = {},
) {
    if (items.isEmpty()) return

    val hapticFeedback = LocalHapticFeedback.current
    /** 0.2.42 后续补丁：排序 / 勾选即时落盘（UID 管理页不再需要「保存」按钮） */
    val currentOnChanged by rememberUpdatedState(onChanged)

    /** 勾选：整行点击由 CheckboxPreference 的 onRowClick 转到这里 */
    val onCheckedChange = { key: String, checked: Boolean ->
        val idx = items.indexOfFirst { it.id == key }
        if (idx >= 0) {
            val cur = items[idx]
            if (singleSelect) {
                // UID 排序：勾选即当前，不允许取消勾选
                if (checked && !cur.checked) {
                    items.forEachIndexed { i, it -> items[i] = it.copy(checked = false) }
                    items[idx] = cur.copy(checked = true)
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnChanged()
                }
            } else {
                val canCheck = cur.checked || items.count { it.checked } < maxChecked
                if (canCheck && checked != cur.checked) {
                    items[idx] = cur.copy(checked = checked)
                    hapticFeedback.performHapticFeedback(
                        if (cur.checked) HapticFeedbackType.TextHandleMove
                        else HapticFeedbackType.LongPress,
                    )
                    currentOnChanged()
                }
            }
        }
        Unit
    }
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    /** 重排：与上游 onMove 回调同形态 */
    val onMove = { from: Int, to: Int ->
        if (from != to && from in items.indices && to in items.indices) {
            items.add(to, items.removeAt(from))
            currentOnChanged()
        }
        Unit
    }
    val currentOnMove by rememberUpdatedState(onMove)

    val reorderableState = rememberReorderableLazyListState(state) { from, to ->
        currentOnMove(from.index, to.index)
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyColumn(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
        userScrollEnabled = !reorderableState.isAnyItemDragging,
        overscrollEffect = null,
    ) {
        items(
            items = items,
            key = { item -> item.id },
        ) { item ->
            ReorderableItem(
                state = reorderableState,
                key = item.id,
            ) { isDragging ->
                val interactionSource = remember { MutableInteractionSource() }

                CheckboxPreference(
                    title = item.name,
                    summary = item.sub.takeIf { it.isNotBlank() },
                    checked = item.checked,
                    onCheckedChange = { checked ->
                        currentOnCheckedChange(item.id, checked)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .longPressDraggableHandle(
                            onDragStarted = {
                                hapticFeedback.performHapticFeedback(
                                    HapticFeedbackType.LongPress,
                                )
                            },
                            interactionSource = interactionSource,
                        ),
                    endActions = {
                        DragHandleIcon()
                    },
                    checkboxLocation = CheckboxLocation.Start,
                    holdDownState = isDragging,
                )
            }
        }
    }
}

/**
 * 与 HyperLyric 的 DragHandleIcon 逐行一致。
 * endOffset 是 CheckboxPreference 的 endActions 8dp 间距补偿；用 BasicComponent
 * 时该间距不存在，传 0.dp，否则手柄会整体偏右 8dp。
 */
@Composable
fun DragHandleIcon(endOffset: Dp = 8.dp) {
    val handleColor = MiuixTheme.colorScheme.onSurfaceVariantActions

    // Keep the action footprint aligned with Miuix's standard IconButton slot. The surrounding
    // CheckboxPreference supplies its own BasicComponent inside margin and start-action spacing.
    Canvas(
        modifier = Modifier
            .size(IconButtonDefaults.MinWidth)
            // CheckboxPreference adds 8.dp to endActions; cancel it so the drawable
            // follows the same 16.dp card inset as the leading checkbox.
            .offset(x = endOffset),
    ) {
        val strokeWidth = 2.dp.toPx()
        // Keep the visible drawable edge on the card's inner boundary instead of centering it
        // inside the action slot. Its right inset therefore matches the leading checkbox's 16.dp.
        val lineEndX = size.width - strokeWidth / 2f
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
