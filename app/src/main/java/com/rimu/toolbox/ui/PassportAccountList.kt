package com.rimu.toolbox.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.data.SignAccount
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「通行证账号」页的账号排序组件。
 *
 * 与「UID管理」的 SortableList 用同一套 HyperLyric 拖拽引擎
 * （rememberReorderableLazyListState + ReorderableItem + longPressDraggableHandle
 * + DragHandleIcon），行形态同样用 Miuix BasicComponent，但按需求改造：
 *  - 主文本 = 米哈游通行证账号昵称（原 UID 位置）
 *  - 次要文本 = 米哈游通行证账号 AID（原游戏昵称位置）
 *  - 移除左侧选择组件（CheckboxPreference 的 checkbox）
 *  - 拖动图标左侧新增「退出登录」图标按钮（MiuixIcons.Symbol.Import）
 */
@Composable
fun SortableAccountList(
    items: MutableList<SignAccount>,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 420.dp,
    onChanged: () -> Unit = {},
    onLogout: (SignAccount) -> Unit,
) {
    if (items.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val currentOnChanged by rememberUpdatedState(onChanged)
    val state = rememberLazyListState()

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
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth().heightIn(max = maxHeight),
        userScrollEnabled = !reorderableState.isAnyItemDragging,
        overscrollEffect = null,
    ) {
        items(items = items, key = { it.aid.ifBlank { it.cookie } }) { account ->
            ReorderableItem(state = reorderableState, key = account.aid.ifBlank { account.cookie }) { isDragging ->
                val interactionSource = remember { MutableInteractionSource() }
                BasicComponent(
                    title = account.nickname.ifBlank { "未获取昵称" },
                    summary = account.aid.ifBlank { "AID 未获取" },
                    onClick = null,
                    holdDownState = isDragging,
                    modifier = Modifier
                        .fillMaxWidth()
                        .longPressDraggableHandle(
                            onDragStarted = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            interactionSource = interactionSource,
                        ),
                    endActions = {
                        IconButton(onClick = { onLogout(account) }) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Import.toImageVector(),
                                contentDescription = "退出登录",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        DragHandleIcon(endOffset = 0.dp)
                    },
                )
            }
        }
    }
}
