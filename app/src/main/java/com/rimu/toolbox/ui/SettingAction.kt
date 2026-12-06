package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 设置页统一按钮（0.2.5）。
 *
 * 完全复刻「工具」Tab 里工具入口的组件：同名同款的 Miuix Card，
 * 12dp 内边距、PressFeedbackType.Sink 按下下沉、showIndication 水波纹，
 * 主文案 body1 + 描述 footnote1。这样设置页和工具页的按钮观感一致，
 * 不再是原来的「一行文字 + clickable」或扁 TextButton。
 */
@Composable
fun SettingAction(
    name: String,
    modifier: Modifier = Modifier,
    desc: String? = null,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val titleColor = MiuixTheme.colorScheme.onSurface
    val subColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
        insideMargin = PaddingValues(12.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MiuixTheme.textStyles.body1, color = titleColor)
                if (!desc.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(desc, style = MiuixTheme.textStyles.footnote1, color = subColor)
                }
            }
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
