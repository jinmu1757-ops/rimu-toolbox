package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ToolsScreen(
    onOpenTool: (ToolItem) -> Unit,
    outerPadding: PaddingValues = PaddingValues(0.dp),
) {
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles

    Column(
        modifier = Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // 0.2.29：Scaffold 的 contentWindowInsets 改由滚动列首尾 spacer 承担，
        // 卡片可滚进顶栏背后，顶栏 textureBlur 才有内容可采样。
        Spacer(Modifier.height(outerPadding.calculateTopPadding()))
        ToolCatalog.groups.forEach { group ->
            SmallTitle(group, insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp))
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                ToolCatalog.all.filter { it.group == group }.forEach { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        insideMargin = PaddingValues(12.dp),
                        pressFeedbackType = PressFeedbackType.Sink,
                        showIndication = true,
                        onClick = { onOpenTool(t) },
                    ) {
                        Text(t.name, style = styles.body1, color = title)
                        Spacer(Modifier.height(4.dp))
                        Text(t.desc, style = styles.footnote1, color = sub)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        // 0.2.10：悬浮模式下给滚动内容末尾补一段，避免最后一张卡片被胶囊遮住；
        // 只在悬浮时加，通栏模式不多留空白。
        if (Prefs.floatingTabState.value) Spacer(Modifier.height(88.dp))
        Spacer(Modifier.height(outerPadding.calculateBottomPadding()))
    }
}
