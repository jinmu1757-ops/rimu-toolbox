package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 0.2.6：对齐 HyperLyric「内容布局 → 双行歌词」排序弹窗（用户图 2）的通用组件。
 * 形态：底部弹窗，顶栏「✕ 取消 / 标题 / ✓ 确定」，列表项
 * 「圆形勾选 + 名称(可带副标题) + 右侧≡拖拽手柄」，可勾选显隐、可长按拖动排序。
 *
 * 不引入 miuix-preference / reorderable 等新依赖，全部用工程已验证组件 +
 * Compose 基础手势实现，避免版本坐标不一致导致编译失败。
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
    val title = MiuixTheme.colorScheme.onSurface
    val subColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val primary = MiuixTheme.colorScheme.primary

    Column(modifier) {
        // 遍历副本：拖拽回调里会 removeAt/add，直接遍历 SnapshotStateList 有并发修改风险
        items.toList().forEach { item ->
            var acc by remember(item.id) { mutableFloatStateOf(0f) }
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 圆形勾选：选中主色 + 白勾，未选灰圆
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (item.checked) primary else subColor.copy(alpha = 0.32f))
                        .clickable {
                            if (singleSelect) {
                                items.forEachIndexed { i, it ->
                                    items[i] = it.copy(checked = it.id == item.id)
                                }
                            } else {
                                val idx = items.indexOfFirst { it.id == item.id }
                                if (idx >= 0) {
                                    val cur = items[idx]
                                    val canCheck = cur.checked || items.count { it.checked } < maxChecked
                                    if (canCheck) items[idx] = cur.copy(checked = !cur.checked)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.checked) Text("✓", fontSize = 14.sp, color = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, fontSize = 15.sp, color = title, maxLines = 1)
                    if (item.sub.isNotBlank()) {
                        Text(item.sub, fontSize = 11.sp, color = subColor, maxLines = 1)
                    }
                }
                // 拖拽手柄：跟手纵向拖动，跨过一行即交换
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .pointerInput(item.id) {
                            detectDragGestures(
                                onDragStart = { acc = 0f },
                                onDragEnd = { acc = 0f },
                                onDragCancel = { acc = 0f },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    acc += dragAmount.y
                                    val steps = (acc / rowPx).toInt()
                                    if (steps != 0) {
                                        val from = items.indexOfFirst { it.id == item.id }
                                        if (from >= 0) {
                                            val to = (from + steps).coerceIn(0, items.lastIndex)
                                            if (to != from) {
                                                val moved = items.removeAt(from)
                                                items.add(to, moved)
                                            }
                                        }
                                        acc -= steps * rowPx
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("≡", fontSize = 22.sp, color = subColor)
                }
            }
        }
    }
}

/**
 * 底部下拉栏版：图 2 那种「✕ 标题 ✓」顶栏 + 排序列表。
 * extraAction 可放「板块排序 ›」之类的次级入口。
 * 内容根加 navigationBarsPadding，避免「取消」压到全面屏手势条（用户图 3 问题）。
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(text = "✕", onClick = { show = false; onDismiss() })
                Text(
                    title,
                    fontSize = 17.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "✓",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { show = false; onConfirm(list.toList()) },
                )
            }
            Spacer(Modifier.height(6.dp))
            SortableList(items = list, singleSelect = singleSelect, maxChecked = maxChecked)
            extraAction()
            Spacer(Modifier.height(12.dp))
        }
    }
}
