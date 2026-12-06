package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.ArtifactInfo
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.GenshinMeta
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ReleaseInfo
import com.rimu.toolbox.net.EnkaApi
import com.rimu.toolbox.net.GithubApi
import com.rimu.toolbox.net.ScoreEngine
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable private fun titleColor() = MiuixTheme.colorScheme.onSurface
@Composable private fun subColor() = MiuixTheme.colorScheme.onSurfaceVariantSummary

/** 来源小标签：实时 / 缓存 / 离线 */
@Composable
private fun SourceTag(source: String) {
    val tint = if (source == ApiResult.LIVE) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(source, fontSize = 11.sp, color = tint)
    }
}

@Composable
private fun PageColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        content = content,
    )
}

@Composable
private fun InfoCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        insideMargin = PaddingValues(14.dp),
        content = content,
    )
}

/* ---------------- 评分板块：6 个独立页面共用数据层，内容各自不同 ---------------- */

@Composable
fun EnkaPanelScreen(mode: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val styles = MiuixTheme.textStyles
    var uid by remember { mutableStateOf(Prefs.uid) }
    var showUidMenu by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ApiResult<EnkaPanel>?>(null) }
    var loading by remember { mutableStateOf(false) }

    // 伤害计算器参数
    var atk by remember { mutableStateOf("2000") }
    var mvp by remember { mutableStateOf("2.0") }
    var cr by remember { mutableStateOf("60") }
    var cd by remember { mutableStateOf("120") }
    var bonus by remember { mutableStateOf("46.6") }

    fun query(force: Boolean, withUid: String = uid) {
        val v = withUid.trim()
        if (v.isBlank()) {
            Intents.toast(ctx, "请先输入或选择一个 UID")
            return
        }
        uid = v
        Prefs.uid = v
        loading = true
        scope.launch {
            result = EnkaApi.load(v, force)
            loading = false
        }
    }

    LaunchedEffect(Unit) { if (uid.isNotBlank()) query(false) }

    PageColumn {
        // ① 公共：UID 输入 + 多 UID 切换 + 查询
        InfoCard {
            Text("公开角色展柜 · Enka.Network", style = styles.title3, color = titleColor())
            Spacer(Modifier.height(6.dp))
            Text(
                "只需 UID，不需要登录、不读取账号。对方需在游戏内开启「显示角色详情」。\n同 UID 至少间隔 5 分钟才会重新请求。",
                fontSize = 12.sp, color = subColor(),
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = uid, onValueChange = { uid = it },
                label = "输入 8~10 位 UID", modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(text = "查询", modifier = Modifier.weight(1f),
                    minHeight = 44.dp, onClick = { query(false) })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "强制刷新", modifier = Modifier.weight(1f),
                    minHeight = 44.dp, onClick = { query(true) })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "切换 UID", modifier = Modifier.weight(1f),
                    minHeight = 44.dp, onClick = { showUidMenu = true })
            }
            val saved = Prefs.uids
            if (saved.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("已保存 ${saved.size} 个 UID，当前：${saved.getOrNull(Prefs.activeUid) ?: "无"}",
                    fontSize = 12.sp, color = subColor())
            }
        }

        if (loading) {
            Spacer(Modifier.height(12.dp))
            Text("正在拉取…", fontSize = 13.sp, color = subColor())
        }

        result?.let { r ->
            val p = r.data
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("数据", style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
                SourceTag(r.source)
            }
            if (r.message.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(r.message, fontSize = 12.sp, color = subColor())
            }

            when (mode) {
                "showcase" -> ShowcaseBlock(p)
                "role" -> RoleBlock(p)
                "artifact" -> ArtifactBlock(p)
                "damage" -> DamageBlock(p, atk, { atk = it }, mvp, { mvp = it },
                    cr, { cr = it }, cd, { cd = it }, bonus, { bonus = it })
                "team" -> TeamBlock(p)
                "resonance" -> ResonanceBlock(p)
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "评分为社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），非官方数据。",
                fontSize = 11.sp, color = subColor(),
            )
        } ?: run {
            Spacer(Modifier.height(12.dp))
            Text("输入 UID 后点「查询」即可拉取公开展柜。", fontSize = 13.sp, color = subColor())
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showUidMenu) {
        val saved = Prefs.uids
        val items: List<Pair<String, () -> Unit>> = if (saved.isEmpty()) {
            listOf("还没有保存 UID，请先到账户设置添加" to { })
        } else {
            saved.mapIndexed { i, u ->
                (if (i == Prefs.activeUid) "● " else "○ ") + u to {
                    Prefs.activeUid = i
                    query(false, u)
                }
            } + listOf("管理 UID（账户设置）" to { })
        }
        SimpleMenuDialog(title = "切换 UID", items = items, onDismiss = { showUidMenu = false })
    }
}

/* ---- 角色展柜：原始面板 ---- */
@Composable
private fun ShowcaseBlock(p: EnkaPanel) {
    InfoCard {
        Text(p.nickname, style = MiuixTheme.textStyles.title2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        Text("冒险等阶 ${p.level}  ·  世界等级 ${p.worldLevel}  ·  深境螺旋 ${p.abyss}",
            fontSize = 13.sp, color = subColor())
    }
    if (p.characters.isEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("对方未公开展示角色（需在游戏内开启「显示角色详情」）",
            fontSize = 13.sp, color = subColor())
        return
    }
    SmallTitle("展示角色（${p.characters.size}）", insideMargin = PaddingValues(vertical = 8.dp))
    p.characters.forEach { c ->
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${c.name}  Lv.${c.level}  ·  ${c.element}元素",
                        style = MiuixTheme.textStyles.body2, color = titleColor())
                    Spacer(Modifier.height(4.dp))
                    Text("武器 Lv.${c.weaponLevel} ${c.weaponRarity}★  ·  天赋合计 ${c.talentTotal}  ·  命座 ${c.constellation}",
                        fontSize = 12.sp, color = subColor())
                }
            }
        }
    }
}

/* ---- 角色评分：综合分与评级 ---- */
@Composable
private fun RoleBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        Text("没有可评分的展示角色", fontSize = 13.sp, color = subColor())
        return
    }
    SmallTitle("综合评分（按分数排序）", insideMargin = PaddingValues(vertical = 8.dp))
    p.characters.forEach { c ->
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${c.name}  Lv.${c.level}", style = MiuixTheme.textStyles.body2, color = titleColor())
                    Spacer(Modifier.height(4.dp))
                    Text("圣遗物 ${"%.1f".format(c.artifactScore)} / 250  ·  天赋 ${c.talentTotal}  ·  命座 ${c.constellation}",
                        fontSize = 12.sp, color = subColor())
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text("${c.totalScore}", style = MiuixTheme.textStyles.title2, color = titleColor())
                    Text(ScoreEngine.grade(c.totalScore), fontSize = 11.sp, color = subColor())
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("权重：等级 20 / 武器 15 / 圣遗物 40 / 天赋 15 / 命座 10",
            fontSize = 12.sp, color = subColor())
    }
}

/* ---- 圣遗物评分：逐件明细 ---- */
@Composable
private fun ArtifactBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        Text("没有可评分的展示角色", fontSize = 13.sp, color = subColor())
        return
    }
    p.characters.forEach { c ->
        SmallTitle("${c.name}  ·  合计 ${"%.1f".format(c.artifactScore)} 分",
            insideMargin = PaddingValues(vertical = 8.dp))
        if (c.artifacts.isEmpty()) {
            InfoCard { Text("该角色未展示圣遗物", fontSize = 13.sp, color = subColor()) }
        } else {
            c.artifacts.forEach { a -> ArtifactCard(a) }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("单件满分 50：按副词条折合「满值 roll × 权重」累计，再线性映射。主词条不计分。",
            fontSize = 12.sp, color = subColor())
    }
}

@Composable
private fun ArtifactCard(a: ArtifactInfo) {
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${a.slot}  ${a.rarity}★  +${a.level}",
                style = MiuixTheme.textStyles.body2, color = titleColor(),
                modifier = Modifier.weight(1f))
            Text("${"%.1f".format(a.score)} / 50", fontSize = 13.sp,
                color = MiuixTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(6.dp))
        Text("主词条 ${a.mainStat}", fontSize = 12.sp, color = subColor())
        a.subStats.forEach {
            Text(it, fontSize = 12.sp, color = subColor())
        }
        if (a.subStats.isEmpty()) {
            Text("（无副词条数据）", fontSize = 12.sp, color = subColor())
        }
    }
}

/* ---- 角色伤害：期望伤害计算器 ---- */
@Composable
private fun DamageBlock(
    p: EnkaPanel,
    atk: String, onAtk: (String) -> Unit,
    mvp: String, onMvp: (String) -> Unit,
    cr: String, onCr: (String) -> Unit,
    cd: String, onCd: (String) -> Unit,
    bonus: String, onBonus: (String) -> Unit,
) {
    InfoCard {
        Text("期望伤害模拟", style = MiuixTheme.textStyles.title3, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("公式：攻击 × 技能倍率 × (1 + 暴击率 × 暴伤) × (1 + 增伤)。未计防御、抗性与元素反应。",
            fontSize = 12.sp, color = subColor())
        Spacer(Modifier.height(10.dp))
        TextField(value = atk, onValueChange = onAtk, label = "攻击力", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        TextField(value = mvp, onValueChange = onMvp, label = "技能倍率（如 2.0）", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        TextField(value = cr, onValueChange = onCr, label = "暴击率 %", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        TextField(value = cd, onValueChange = onCd, label = "暴击伤害 %", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        TextField(value = bonus, onValueChange = onBonus, label = "增伤 %", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        val expect = ScoreEngine.damageExpect(
            atk.toDoubleOrNull() ?: 0.0, mvp.toDoubleOrNull() ?: 0.0,
            cr.toDoubleOrNull() ?: 0.0, cd.toDoubleOrNull() ?: 0.0,
            bonus.toDoubleOrNull() ?: 0.0,
        )
        val nonCrit = (atk.toDoubleOrNull() ?: 0.0) * (mvp.toDoubleOrNull() ?: 0.0) *
                (1.0 + (bonus.toDoubleOrNull() ?: 0.0) / 100.0)
        Text("期望伤害  ${"%,.0f".format(expect)}", style = MiuixTheme.textStyles.title2,
            color = MiuixTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text("非暴击  ${"%,.0f".format(nonCrit)}", fontSize = 13.sp, color = subColor())
    }
    if (p.characters.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        SmallTitle("展柜角色（可参照养成度调整参数）", insideMargin = PaddingValues(vertical = 8.dp))
        p.characters.take(6).forEach { c ->
            InfoCard {
                Text("${c.name}  Lv.${c.level}  ·  圣遗物 ${"%.1f".format(c.artifactScore)} 分",
                    fontSize = 13.sp, color = titleColor())
            }
        }
    }
}

/* ---- 配队评分：元素构成 ---- */
@Composable
private fun TeamBlock(p: EnkaPanel) {
    val ids = p.characters.map { it.avatarId }
    val elements = ids.map { GenshinMeta.element(it) }.filter { it != "?" }
        .groupingBy { it }.eachCount().toSortedMap()
    InfoCard {
        Text("展示队伍元素构成", style = MiuixTheme.textStyles.title3, color = titleColor())
        Spacer(Modifier.height(8.dp))
        if (elements.isEmpty()) {
            Text("暂无元素数据", fontSize = 13.sp, color = subColor())
        } else {
            elements.forEach { (e, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("$e 元素", fontSize = 13.sp, color = titleColor(), modifier = Modifier.weight(1f))
                    Text("$n 人", fontSize = 13.sp, color = subColor())
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val res = GenshinMeta.resonanceOf(ids)
    InfoCard {
        Text("可触发的元素共鸣", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        if (res.isEmpty()) Text("暂无同元素 ≥2 人的组合", fontSize = 12.sp, color = subColor())
        else res.forEach { Text("· $it", fontSize = 12.sp, color = subColor()) }
    }
    Spacer(Modifier.height(8.dp))
    val avg = if (p.characters.isEmpty()) 0 else p.characters.sumOf { it.totalScore } / p.characters.size
    InfoCard {
        Text("展示角色平均综合分  $avg", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("基于公开展柜的近似评估，非实战配队强度。", fontSize = 12.sp, color = subColor())
    }
}

/* ---- 共鸣覆盖率：元素分布统计 ---- */
@Composable
private fun ResonanceBlock(p: EnkaPanel) {
    val ids = p.characters.map { it.avatarId }
    val counts = ids.map { GenshinMeta.element(it) }.filter { it != "?" }
        .groupingBy { it }.eachCount().toSortedMap()
    val total = counts.values.sum()
    InfoCard {
        Text("元素共鸣覆盖率", style = MiuixTheme.textStyles.title3, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("按当前展示角色的元素分布统计，仅反映公开展柜阵容。",
            fontSize = 12.sp, color = subColor())
        Spacer(Modifier.height(10.dp))
        if (total == 0) {
            Text("暂无可统计的角色", fontSize = 13.sp, color = subColor())
        } else {
            counts.forEach { (e, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("$e 元素", fontSize = 13.sp, color = titleColor(), modifier = Modifier.weight(1f))
                    Text("$n 人  ·  ${"%.0f".format(n * 100.0 / total)}%",
                        fontSize = 12.sp, color = subColor())
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("共鸣组合", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        val res = GenshinMeta.resonanceOf(ids)
        if (res.isEmpty()) Text("同元素角色不足 2 人，暂无共鸣", fontSize = 12.sp, color = subColor())
        else res.forEach { Text("· $it", fontSize = 12.sp, color = subColor()) }
    }
}

/* ---------------- 更新日志 ---------------- */

@Composable
fun ChangelogScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<ApiResult<List<ReleaseInfo>>?>(null) }
    val styles = MiuixTheme.textStyles

    fun load(force: Boolean) {
        scope.launch { result = GithubApi.changelog(force) }
    }
    LaunchedEffect(Unit) { load(false) }

    PageColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("更新日志", style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
            result?.let { SourceTag(it.source) }
        }
        result?.message?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 12.sp, color = subColor())
        }
        Spacer(Modifier.height(8.dp))
        result?.data?.forEach { r ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                insideMargin = PaddingValues(14.dp),
                onClick = { Intents.browser(ctx, r.htmlUrl) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.tag, style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
                    Text(r.publishedAt, fontSize = 12.sp, color = subColor())
                }
                if (r.name.isNotBlank() && r.name != r.tag) {
                    Spacer(Modifier.height(4.dp))
                    Text(r.name, style = styles.body2, color = titleColor())
                }
                Spacer(Modifier.height(8.dp))
                Text(r.body, fontSize = 13.sp, color = subColor())
                if (r.apkUrl.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("含 APK 附件 · 点卡片前往 Release 页", fontSize = 12.sp, color = subColor())
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(
            text = "强制刷新",
            colors = ButtonDefaults.textButtonColorsPrimary(),
            minHeight = 44.dp,
            modifier = Modifier.fillMaxWidth(),
            onClick = { load(true) },
        )
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 使用说明 ---------------- */

@Composable
fun UsageScreen() {
    PageColumn {
        InfoCard {
            Text(Fallback.USAGE.trim(), fontSize = 13.sp, color = titleColor())
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 检查更新弹窗 ---------------- */

@Composable
fun CheckUpdateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<ApiResult<ReleaseInfo?>?>(null) }
    var show by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { result = GithubApi.latest() }

    WindowDialog(
        show = show,
        title = "检查更新",
        onDismissRequest = { show = false; onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth()) {
            when {
                result == null -> Text("正在向 GitHub 查询…", fontSize = 14.sp, color = subColor())
                else -> {
                    val r = result!!
                    SourceTag(r.source)
                    Spacer(Modifier.height(10.dp))
                    val rel = r.data
                    if (rel == null) {
                        Text("仓库还没有发布过 Release。", fontSize = 14.sp, color = titleColor())
                    } else {
                        val newer = GithubApi.isNewer(rel.tag)
                        Text(
                            "当前版本 ${GithubApi.LOCAL_VERSION}\n最新版本 ${rel.tag}（${rel.publishedAt}）\n" +
                                    if (newer) "发现新版本 🎉" else "已是最新版本",
                            fontSize = 14.sp, color = titleColor(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(rel.body.take(300), fontSize = 12.sp, color = subColor())
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(
                    text = "关闭", modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = { show = false; onDismiss() },
                )
                Spacer(Modifier.width(10.dp))
                TextButton(
                    text = "前往 Release",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = {
                        val u = result?.data?.apkUrl?.takeIf { it.isNotBlank() }
                            ?: result?.data?.htmlUrl
                            ?: "https://github.com/jinmu1757-ops/rimu-toolbox/releases"
                        Intents.browser(ctx, u)
                        show = false; onDismiss()
                    },
                )
            }
        }
    }
}
