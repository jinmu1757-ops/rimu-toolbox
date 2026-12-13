package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.ArtifactInfo
import com.rimu.toolbox.data.EnkaCharacter
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.GenshinMeta
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ReleaseInfo
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.net.EnkaApi
import com.rimu.toolbox.net.GithubApi
import com.rimu.toolbox.net.ScoreEngine
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable private fun titleColor() = MiuixTheme.colorScheme.onSurface
@Composable private fun subColor() = MiuixTheme.colorScheme.onSurfaceVariantSummary

@Composable
private fun SourceTag(source: String) {
    val tint = if (source == ApiResult.LIVE) MiuixTheme.colorScheme.primary
    else MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(
        modifier = Modifier.clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Text(source, fontSize = 11.sp, color = tint) }
}

@Composable
private fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    val insets = LocalPageInsets.current
    Column(
        Modifier.fillMaxSize()
            .pageScrollModifiers()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Spacer(Modifier.height(insets.calculateTopPadding()))
        content()
        Spacer(Modifier.height(insets.calculateBottomPadding()))
    }
}

@Composable
private fun InfoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        insideMargin = PaddingValues(14.dp),
        content = content,
    )
}

/* ---------------- 评分板块：6 个独立页面共用数据层 ---------------- */

@Composable
fun EnkaPanelScreen(mode: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val styles = MiuixTheme.textStyles
    var uid by remember { mutableStateOf(Prefs.uid) }
    var showUidMenu by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ApiResult<EnkaPanel>?>(null) }
    var loading by remember { mutableStateOf(false) }

    var atk by remember { mutableStateOf("2000") }
    var mvp by remember { mutableStateOf("2.0") }
    var cr by remember { mutableStateOf("60") }
    var cd by remember { mutableStateOf("120") }
    var bonus by remember { mutableStateOf("46.6") }

    fun query(force: Boolean, withUid: String = uid) {
        val v = withUid.trim()
        if (v.isBlank()) { Intents.toast(ctx, "请先输入或选择一个 UID"); return }
        uid = v
        Prefs.uid = v
        loading = true
        scope.launch { result = EnkaApi.load(v, force); loading = false }
    }

    LaunchedEffect(Unit) { if (uid.isNotBlank()) query(false) }

    PageColumn {
        InfoCard {
            Text("公开角色展柜 · Enka.Network", style = styles.title3, color = titleColor())
            Spacer(Modifier.height(6.dp))
            Text("只需 UID，不需要登录、不读取账号。对方需在游戏内开启「显示角色详情」。\n同 UID 至少间隔 5 分钟才会重新请求。",
                fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(10.dp))
            TextField(value = uid, onValueChange = { uid = it }, label = "输入 8~10 位 UID",
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(text = "查询", modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = { query(false) })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "强制刷新", modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = { query(true) })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "切换 UID", modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = { showUidMenu = true })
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
                "damage" -> DamageBlock(
                    p, atk, { atk = it }, mvp, { mvp = it }, cr, { cr = it },
                    cd, { cd = it }, bonus, { bonus = it },
                )
                "team" -> TeamBlock(p)
                "resonance" -> ResonanceBlock(p)
            }

            Spacer(Modifier.height(10.dp))
            Text("评分为社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），非官方数据。",
                fontSize = 11.sp, color = subColor())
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
                    Prefs.activeUid = i; query(false, u)
                }
            }
        }
        SimpleMenuDialog(title = "切换 UID", items = items, onDismiss = { showUidMenu = false })
    }
}

/* ---- 角色展柜：原始面板 + 图标 ---- */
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
                AvatarIcon(c.iconName, c.name, 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${c.name}  Lv.${c.level}  ·  ${c.element}元素",
                        style = MiuixTheme.textStyles.body2, color = titleColor())
                    Spacer(Modifier.height(4.dp))
                    Text("武器 Lv.${c.weaponLevel} ${c.weaponRarity}★  ·  天赋合计 ${c.talentTotal}  ·  命座 ${c.constellation}",
                        fontSize = 12.sp, color = subColor())
                    Spacer(Modifier.height(3.dp))
                    Text("攻击 ${c.atk.toInt()}  ·  暴击 ${"%.1f".format(c.critRate)}/${"%.1f".format(c.critDmg)}",
                        fontSize = 12.sp, color = subColor())
                }
            }
        }
    }
}

/* ---- 角色评分：综合分与评级 + 图标 ---- */
@Composable
private fun RoleBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        Text("没有可评分的展示角色", fontSize = 13.sp, color = subColor()); return
    }
    SmallTitle("圣遗物评分（按总分排序）", insideMargin = PaddingValues(vertical = 8.dp))
    p.characters.forEach { c ->
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarIcon(c.iconName, c.name, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${c.name}  Lv.${c.level}", style = MiuixTheme.textStyles.body2,
                        color = titleColor())
                    Spacer(Modifier.height(4.dp))
                    Text("圣遗物 ${"%.1f".format(c.artifactScore)} / 330  ·  天赋 ${c.talentTotal}  ·  命座 ${c.constellation}",
                        fontSize = 12.sp, color = subColor())
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(c.markClass, style = MiuixTheme.textStyles.title2,
                        color = MiuixTheme.colorScheme.primary)
                    Text("${c.totalScore} 分", fontSize = 11.sp, color = subColor())
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard { Text("miao-plugin 角色专属有效词条权重 · 单件满分 66 · 评级取 5 件平均分",
        fontSize = 12.sp, color = subColor()) }
}

/* ---- 圣遗物评分：逐件明细 ---- */
@Composable
private fun ArtifactBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        Text("没有可评分的展示角色", fontSize = 13.sp, color = subColor()); return
    }
    // 0.2.36：默认全部折叠，点角色行展开逐件明细，避免角色多时列表过长
    var expanded by remember { mutableStateOf(emptySet<Int>()) }
    p.characters.forEach { c ->
        val open = c.avatarId in expanded
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        expanded = if (open) expanded - c.avatarId else expanded + c.avatarId
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${c.name}  ·  ${c.markClass}",
                        style = MiuixTheme.textStyles.body2, color = titleColor())
                    Spacer(Modifier.height(3.dp))
                    Text("合计 ${"%.1f".format(c.artifactScore)} 分  ·  ${c.artifacts.size} 件",
                        fontSize = 12.sp, color = subColor())
                }
                Spacer(Modifier.width(8.dp))
                Text(if (open) "▾" else "▸", fontSize = 16.sp, color = subColor())
            }
        }
        if (open) {
            Spacer(Modifier.height(4.dp))
            if (c.artifacts.isEmpty()) {
                InfoCard { Text("该角色未展示圣遗物", fontSize = 13.sp, color = subColor()) }
            } else c.artifacts.forEach { a -> ArtifactCard(a) }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("单件满分 66：按 miao-plugin 角色专属权重逐条计分，含主词条适配与部位上限归一化。点击角色行展开明细。",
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
            Text("${"%.1f".format(a.score)} / 66", fontSize = 13.sp,
                color = MiuixTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        Text("主词条  ${a.mainStat}", fontSize = 13.sp, color = titleColor())
        Spacer(Modifier.height(4.dp))
        if (a.subStats.isEmpty()) {
            Text("副词条：暂无数据", fontSize = 12.sp, color = subColor())
        } else {
            Text("副词条", fontSize = 12.sp, color = subColor())
            a.subStats.forEach { Text("· $it", fontSize = 13.sp, color = titleColor()) }
        }
    }
}

/* ---- 角色伤害：真实面板 + 一键填入计算器 ---- */
@Composable
private fun DamageBlock(
    p: EnkaPanel,
    atk: String, onAtk: (String) -> Unit,
    mvp: String, onMvp: (String) -> Unit,
    cr: String, onCr: (String) -> Unit,
    cd: String, onCd: (String) -> Unit,
    bonus: String, onBonus: (String) -> Unit,
) {
    if (p.characters.isNotEmpty()) {
        SmallTitle("角色实际面板（点「填入」自动带入计算器）",
            insideMargin = PaddingValues(vertical = 8.dp))
        p.characters.forEach { c ->
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarIcon(c.iconName, c.name, 46.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${c.name}  Lv.${c.level}  ·  ${c.element}元素",
                            style = MiuixTheme.textStyles.body2, color = titleColor())
                        Spacer(Modifier.height(4.dp))
                        Text("生命 ${c.hp.toInt()}  ·  攻击 ${c.atk.toInt()}  ·  防御 ${c.def.toInt()}",
                            fontSize = 12.sp, color = subColor())
                        Text("暴击 ${"%.1f".format(c.critRate)}%  ·  暴伤 ${"%.1f".format(c.critDmg)}%  ·  充能 ${"%.1f".format(c.energyRecharge)}%",
                            fontSize = 12.sp, color = subColor())
                        Text("精通 ${c.mastery.toInt()}  ·  伤害加成 ${"%.1f".format(c.dmgBonus)}%  ·  圣遗物 ${"%.1f".format(c.artifactScore)} 分",
                            fontSize = 12.sp, color = subColor())
                    }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(
                    text = "填入该角色数据",
                    minHeight = 44.dp,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onAtk(c.atk.toInt().toString())
                        onMvp(mvp)
                        onCr("%.1f".format(c.critRate))
                        onCd("%.1f".format(c.critDmg))
                        onBonus("%.1f".format(c.dmgBonus))
                    },
                )
            }
        }
    } else {
        InfoCard { Text("未获取到角色面板，可手动填写下方参数。",
            fontSize = 13.sp, color = subColor()) }
    }

    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("期望伤害模拟", style = MiuixTheme.textStyles.title3, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("miao-plugin DmgCalc 公式：攻击 × 倍率 × 增伤区 × 暴击区 × 防御区 × 抗性区；默认 90 级角色 / 103 级敌人 / 10% 抗性，未计元素反应与角色专属 buff。",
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
        val dmg = ScoreEngine.damageExpect(
            atk.toDoubleOrNull() ?: 0.0, mvp.toDoubleOrNull() ?: 0.0,
            cr.toDoubleOrNull() ?: 0.0, cd.toDoubleOrNull() ?: 0.0,
            bonus.toDoubleOrNull() ?: 0.0,
        )
        Text("期望伤害  ${"%,.0f".format(dmg.avg)}", style = MiuixTheme.textStyles.title2,
            color = MiuixTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text("暴击  ${"%,.0f".format(dmg.crit)}  ·  非暴击  ${"%,.0f".format(dmg.nonCrit)}",
            fontSize = 13.sp, color = subColor())
    }
}

/* ---- 配队评分：可自定义 4 人队伍 ---- */
@Composable
private fun TeamBlock(p: EnkaPanel) {
    var team by remember { mutableStateOf<List<Int?>>(listOf(null, null, null, null)) }
    var pickIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(p.characters) {
        if (team.all { it == null } && p.characters.isNotEmpty()) {
            team = (0..3).map { p.characters.getOrNull(it)?.avatarId }
        }
    }

    val chosen = team.mapNotNull { it }
    val elements = chosen.map { GenshinMeta.element(it) }
        .filter { it != "?" && it != "可变" }
    val counts = elements.groupingBy { it }.eachCount().toSortedMap()
    val resonances = GenshinMeta.resonanceOf(elements)
    val scores = chosen.mapNotNull { id -> p.characters.find { it.avatarId == id }?.totalScore }
    val avg = if (scores.isEmpty()) 0 else scores.sum() / scores.size

    InfoCard {
        Text("自定义队伍（4 个槽位，点选角色）", style = MiuixTheme.textStyles.title3,
            color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("默认带出展柜前 4 位，点槽位可从「你的展柜角色」里换人，实时重算元素构成与共鸣。",
            fontSize = 12.sp, color = subColor())
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            (0..3).forEach { i ->
                val id = team[i]
                val name = id?.let { GenshinMeta.characterName(it) } ?: "空位"
                Column(
                    modifier = Modifier.weight(1f)
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
                        .clickable { pickIndex = i }
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (id != null) AvatarIcon(GenshinMeta.iconName(id), name, 40.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(name, fontSize = 12.sp, color = titleColor(), maxLines = 1)
                    Text(if (id != null) GenshinMeta.element(id) else "点击选择",
                        fontSize = 11.sp, color = subColor())
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            TextButton(text = "恢复展柜前 4 位", minHeight = 44.dp, modifier = Modifier.weight(1f),
                onClick = { team = (0..3).map { p.characters.getOrNull(it)?.avatarId } })
            Spacer(Modifier.width(10.dp))
            TextButton(text = "清空队伍", minHeight = 44.dp, modifier = Modifier.weight(1f),
                onClick = { team = listOf(null, null, null, null) })
        }
    }

    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("元素构成", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        if (counts.isEmpty()) Text("暂无元素数据", fontSize = 12.sp, color = subColor())
        else counts.forEach { (e, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text("$e 元素", fontSize = 13.sp, color = titleColor(), modifier = Modifier.weight(1f))
                Text("$n 人", fontSize = 12.sp, color = subColor())
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("可触发的元素共鸣", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        if (resonances.isEmpty()) Text("暂无同元素 ≥2 人的组合", fontSize = 12.sp, color = subColor())
        else resonances.forEach { Text("· $it", fontSize = 12.sp, color = subColor()) }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("已选角色平均综合分  $avg", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("仅统计展柜中能查到练度的角色，非实战配队强度。", fontSize = 12.sp, color = subColor())
    }

    pickIndex?.let { idx ->
        CharacterPicker(
            candidates = p.characters,
            current = team[idx],
            onDismiss = { pickIndex = null },
            onPick = { id ->
                team = team.toMutableList().also { it[idx] = id }
                pickIndex = null
            },
        )
    }
}

/**
 * 角色选择（0.2.3）：
 *  - 候选只来自**当前 UID 展柜里已有的角色**，不再列全角色表；
 *  - 改成 Miuix 底部弹窗 + 4 列头像网格 + 选中高亮，点一下即上阵，不再是生硬的文字列表。
 */
@Composable
private fun CharacterPicker(
    candidates: List<EnkaCharacter>,
    current: Int?,
    onDismiss: () -> Unit,
    onPick: (Int?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(true) }
    val list = remember(query, candidates) {
        val q = query.trim()
        if (q.isBlank()) candidates
        else candidates.filter { it.name.contains(q, true) || it.element.contains(q, true) }
    }

    fun close() {
        show = false
        onDismiss()
    }

    WindowBottomSheet(
        show = show,
        title = "从展柜选择角色",
        onDismissRequest = { close() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(
                "共 ${candidates.size} 位展示角色 · 点头像即可上阵",
                fontSize = 12.sp, color = subColor(),
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                label = "搜索角色名 / 元素",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            Column(
                Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (candidates.isEmpty()) {
                    Text("对方未公开展示角色，先去展柜查一个开了「显示角色详情」的 UID 吧～",
                        fontSize = 13.sp, color = subColor())
                } else if (list.isEmpty()) {
                    Text("没有匹配的角色", fontSize = 13.sp, color = subColor())
                } else {
                    list.chunked(4).forEach { rowChars ->
                        Row(Modifier.fillMaxWidth()) {
                            rowChars.forEach { c ->
                                // weight 必须在 RowScope 里解析，所以在这里传入而不是放进独立函数
                                CharacterGridItem(
                                    modifier = Modifier.weight(1f),
                                    c = c,
                                    selected = c.avatarId == current,
                                    onClick = {
                                        onPick(c.avatarId)
                                        close()
                                    },
                                )
                            }
                            repeat(4 - rowChars.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(
                    text = "清空此槽位",
                    minHeight = 44.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { onPick(null); close() },
                )
                Spacer(Modifier.width(10.dp))
                TextButton(
                    text = "取消",
                    minHeight = 44.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { close() },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CharacterGridItem(
    modifier: Modifier,
    c: EnkaCharacter,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)
    else MiuixTheme.colorScheme.primary.copy(alpha = 0.06f)
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AvatarIcon(c.iconName, c.name, 52.dp)
        Spacer(Modifier.height(8.dp))
        Text(c.name, fontSize = 12.sp, color = titleColor(), maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text("${c.element} · Lv.${c.level}", fontSize = 10.sp, color = subColor(), maxLines = 1)
        if (selected) {
            Spacer(Modifier.height(4.dp))
            Text("已上阵 ✓", fontSize = 10.sp, color = MiuixTheme.colorScheme.primary)
        }
    }
}

/* ---- 共鸣覆盖率：元素分布统计 ---- */
@Composable
private fun ResonanceBlock(p: EnkaPanel) {
    val elements = p.characters.map { it.element }
    val counts = elements.filter { it != "?" && it != "可变" }
        .groupingBy { it }.eachCount().toSortedMap()
    val total = counts.values.sum()
    InfoCard {
        Text("元素共鸣覆盖率", style = MiuixTheme.textStyles.title3, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("按当前展示角色的元素分布统计。旅行者按当前共鸣元素计入，未同步时标为「可变」不计入。",
            fontSize = 12.sp, color = subColor())
        Spacer(Modifier.height(10.dp))
        if (total == 0) Text("暂无可统计的角色", fontSize = 13.sp, color = subColor())
        else counts.forEach { (e, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("$e 元素", fontSize = 13.sp, color = titleColor(), modifier = Modifier.weight(1f))
                Text("$n 人  ·  ${"%.0f".format(n * 100.0 / total)}%",
                    fontSize = 12.sp, color = subColor())
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("共鸣组合", style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(6.dp))
        val res = GenshinMeta.resonanceOf(elements)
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

    fun load(force: Boolean) { scope.launch { result = GithubApi.changelog(force) } }
    LaunchedEffect(Unit) { load(false) }

    PageColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("更新日志", style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
            result?.let { SourceTag(it.source) }
        }
        result?.message?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp)); Text(it, fontSize = 12.sp, color = subColor())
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
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(text = "强制刷新", colors = ButtonDefaults.textButtonColorsPrimary(),
            minHeight = 44.dp, modifier = Modifier.fillMaxWidth(), onClick = { load(true) })
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 使用说明 ---------------- */

@Composable
fun UsageScreen() {
    val ctx = LocalContext.current
    var crash by remember { mutableStateOf(CrashLog.read(ctx)) }
    PageColumn {
        InfoCard { Text(Fallback.USAGE.trim(), fontSize = 13.sp, color = titleColor()) }
        Spacer(Modifier.height(8.dp))
        InfoCard {
            Text("最近一次崩溃日志", style = MiuixTheme.textStyles.body2, color = titleColor())
            Spacer(Modifier.height(6.dp))
            if (crash.isBlank()) {
                Text("暂无崩溃记录。若遇到闪退，重新打开 App 后这里会显示崩溃栈，可直接截图反馈。",
                    fontSize = 12.sp, color = subColor())
            } else {
                Text(crash, fontSize = 11.sp, color = subColor())
                Spacer(Modifier.height(8.dp))
                TextButton(text = "清空日志", onClick = {
                    CrashLog.clear(ctx); crash = ""
                    Intents.toast(ctx, "已清空")
                })
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** 0.2.13：崩溃栈落盘读写，供「使用说明」页展示 */
private object CrashLog {
    fun read(ctx: android.content.Context): String = try {
        val f = java.io.File(ctx.filesDir, "last_crash.txt")
        if (f.exists()) f.readText() else ""
    } catch (_: Throwable) { "" }
    fun clear(ctx: android.content.Context) {
        try { java.io.File(ctx.filesDir, "last_crash.txt").delete() } catch (_: Throwable) { }
    }
}

/* ---------------- 数据源设置（为后期服务器形式预留） ---------------- */

@Composable
fun DataSourceScreen() {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf(Prefs.newsUrl) }
    PageColumn {
        InfoCard {
            Text("资讯数据源", style = MiuixTheme.textStyles.title3, color = titleColor())
            Spacer(Modifier.height(6.dp))
            Text("默认先请求米游社官方板块；全部失败时改读远程 JSON。\n" +
                    "留空 = 使用本仓库 data/news.json 快照；填入你自己的服务器地址后，\n" +
                    "以后只更新服务器文件即可换数据，App 不用发版。",
                fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(10.dp))
            TextField(value = url, onValueChange = { url = it },
                label = "自定义 JSON 地址（可留空）", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            SettingAction(
                name = "保存",
                desc = "清空资讯缓存，下次刷新生效",
                onClick = {
                    Prefs.newsUrl = url
                    Cache.clear("news_v2")
                    Intents.toast(ctx, "已保存，下次刷新生效")
                },
            )
            SettingAction(
                name = "恢复默认",
                desc = "改回本仓库 data/news.json 快照",
                onClick = {
                    url = ""; Prefs.newsUrl = ""
                    Cache.clear("news_v2")
                    Intents.toast(ctx, "已恢复仓库快照")
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        InfoCard {
            Text("JSON 格式", style = MiuixTheme.textStyles.body2, color = titleColor())
            Spacer(Modifier.height(6.dp))
            Text(
                "{\n  \"updated\": \"2026-12-06\",\n  \"items\": [\n" +
                        "    { \"title\": \"标题\", \"date\": \"2026/12/06\",\n" +
                        "      \"postId\": \"\", \"image\": \"\", \"category\": \"公告\" }\n" +
                        "  ]\n}\n\n" +
                        "postId 填米游社帖子 ID，点条目会跳对应帖子；留空则跳官方板块。\n" +
                        "也支持直接返回数组 [...] 的最简格式。",
                fontSize = 12.sp, color = subColor(),
            )
        }
        Spacer(Modifier.height(8.dp))
        InfoCard {
            Text("当前默认地址", style = MiuixTheme.textStyles.body2, color = titleColor())
            Spacer(Modifier.height(6.dp))
            com.rimu.toolbox.net.NewsApi.DEFAULT_JSON_URLS.forEach {
                Text("· $it", fontSize = 11.sp, color = subColor())
            }
            Spacer(Modifier.height(6.dp))
            Text("角色元数据（名称 / 元素 / 图标）后期也可按同样方式下发，当前先用内置离线表。",
                fontSize = 11.sp, color = subColor())
        }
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
                TextButton(text = "关闭", modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = { show = false; onDismiss() })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "前往 Release",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f), minHeight = 44.dp,
                    onClick = {
                        val u = result?.data?.apkUrl?.takeIf { it.isNotBlank() }
                            ?: result?.data?.htmlUrl
                            ?: "https://github.com/jinmu1757-ops/rimu-toolbox/releases"
                        Intents.browser(ctx, u)
                        show = false; onDismiss()
                    })
            }
        }
    }
}
