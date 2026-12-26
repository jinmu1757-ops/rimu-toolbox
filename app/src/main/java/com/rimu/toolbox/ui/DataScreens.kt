package com.rimu.toolbox.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.AppStorage
import com.rimu.toolbox.data.ArtifactInfo
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.EnkaCharacter
import com.rimu.toolbox.net.MiaoScore
import com.rimu.toolbox.net.MiaoSetInfo
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.PanelFirstLoad
import com.rimu.toolbox.data.UidEntry
import com.rimu.toolbox.data.ReleaseInfo
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.net.CharacterData
import com.rimu.toolbox.net.MihoyoCharacterApi
import com.rimu.toolbox.net.GithubApi
import com.rimu.toolbox.net.BCtx
import com.rimu.toolbox.net.MiaoBasicSkill
import com.rimu.toolbox.net.MiaoBuff
import com.rimu.toolbox.net.MiaoDmg
import com.rimu.toolbox.net.MiaoNames
import com.rimu.toolbox.net.MiaoTalent
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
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

/** 评分页说明卡片；0.2.42 后续补丁起「展柜UID」页也复用同一组件 */
@Composable
fun InfoCard(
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
fun EnkaPanelScreen(
    mode: String,
    showUidMenu: Boolean,
    onDismissUidMenu: () -> Unit,
    refreshTick: Int = 0,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val styles = MiuixTheme.textStyles
    var current by remember { mutableStateOf(Prefs.currentEntry()) }
    var result by remember { mutableStateOf<ApiResult<EnkaPanel>?>(null) }
    var bgLoading by remember { mutableStateOf(false) }

    /** suspend 版：供下拉刷新容器在同一协程里等待完成再做收尾动画 */
    suspend fun query(force: Boolean, e: UidEntry? = current) {
        if (e == null) {
            Intents.toast(ctx, "请先在「UID管理」或「展柜UID」选择 UID")
            return
        }
        current = e
        Prefs.selectEntry(e.key)
        bgLoading = true
        try { result = CharacterData.load(ctx, e, force) } finally { bgLoading = false }
    }

    /**
     * 0.3：本次运行 App 首次进入评分板块，先把本地角色数据缓存展示出来，联网加载放后台；
     * 加载提示用下拉加载动画（PullRefreshColumn 的 indicator），不再只显示「正在刷新」文字。
     */
    LaunchedEffect(Unit) {
        if (!PanelFirstLoad.done) {
            PanelFirstLoad.done = true
            try { MihoyoCharacterApi.syncPassportUids(ctx) } catch (_: Exception) { }
            current = Prefs.currentEntry()
        }
        val e = current
        if (e != null) {
            CharacterData.cached(e)?.let { result = it }
            bgLoading = true
            try { result = CharacterData.load(ctx, e, false) } finally { bgLoading = false }
        }
    }

    /** 在 UID 管理里切换 UID 后回到本页，按新条目的来源重新加载 */
    LaunchedEffect(refreshTick) {
        if (refreshTick == 0) return@LaunchedEffect
        val e = Prefs.currentEntry()
        if (e != null && e.key != current?.key) {
            current = e
            CharacterData.cached(e)?.let { result = it }
            bgLoading = true
            try { result = CharacterData.load(ctx, e, false) } finally { bgLoading = false }
        }
    }

    // 0.2.43：与首页同款下拉刷新组件；松手过阈值执行的动作 = 原「强制刷新」。
    // 0.3：后台加载也用同一个下拉加载动画提示，页面始终先展示缓存数据。
    PullRefreshColumn(onRefresh = { query(true) }, indicator = bgLoading) {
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
                "damage" -> DamageBlock(p)
            }

            Spacer(Modifier.height(10.dp))
            Text("评分与伤害均基于 miao-plugin 的公开权重表与天赋倍率表，非官方数据。",
                fontSize = 11.sp, color = subColor())
        } ?: run {
            Spacer(Modifier.height(12.dp))
            Text("点顶栏「切换」选择已保存的 UID，下拉可强制刷新。", fontSize = 13.sp, color = subColor())
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showUidMenu) {
        // 显示文本：昵称 UID 天空岛/世界树（通行证条目再加来源标记）。
        // 展柜 UID 与通行证 UID 即使数字相同也是两个独立条目，用 choiceKey 区分。
        val entries = Prefs.uidEntries()
        val choices = entries.map { e ->
            val suffix = if (e.isPassport) "｜米哈游通行证" else ""
            UidChoice(
                uid = e.uid,
                label = "${e.displayNickname}  ${e.uid}  ${e.serverLabel}$suffix",
                choiceKey = e.key,
            )
        }
        UidSwitchDialog(
            title = "切换 UID",
            choices = choices,
            selectedIndex = entries.indexOfFirst {
                it.key == (current?.key ?: Prefs.activeKey)
            }.coerceAtLeast(0),
            onDismiss = onDismissUidMenu,
            onSelect = { _, c ->
                val e = entries.firstOrNull { it.key == c.choiceKey } ?: Prefs.entryByUid(c.uid)
                scope.launch { query(false, e) }
            },
        )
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
                AvatarIcon(c.iconName, c.name, 52.dp, c.avatarId)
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
                AvatarIcon(c.iconName, c.name, 48.dp, c.avatarId)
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

/* ---- 圣遗物评分：按角色折叠 + 2 列卡片网格 ---- */
@Composable
private fun ArtifactBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        Text("没有可评分的展示角色", fontSize = 13.sp, color = subColor()); return
    }
    // 0.2.43：打开圣遗物页时就把全部单件图标拉下来并缓存到
    // cache/icon/artifact/，展开任意角色时直接命中，不再逐个现拉。
    LaunchedEffect(p) {
        withContext(Dispatchers.IO) {
            p.characters.asSequence().flatMap { it.artifacts.asSequence() }
                .mapNotNull { it.iconName.takeIf { n -> n.isNotBlank() } }
                .distinct()
                .forEach {
                    BitmapLoader.prefetch(
                        "https://enka.network/ui/$it.png", AppStorage.artifactIconDir
                    )
                }
        }
    }
    // 默认全部折叠。头行始终是「开启岛」式开关，其余内容整块跟随出现/消失，
    // 动画照 HyperIsland 应用通知设置里「岛」板块的 IslandSettingsVisibility。
    var expanded by remember { mutableStateOf(emptySet<Int>()) }
    p.characters.forEach { c ->
        val open = c.avatarId in expanded
        ArtifactHeader(c, open) {
            expanded = if (open) expanded - c.avatarId else expanded + c.avatarId
        }
        IslandSettingsVisibility(visible = open) {
            Column {
                Spacer(Modifier.height(2.dp))
                // 固定 3 行 2 列：生之花/死之羽、时之沙/空之杯、理之冠/套装效果。
                // 按部位名定位，缺某件圣遗物时该格留白，其余卡片位置不串。
                val slotOrder = listOf("生之花", "死之羽", "时之沙", "空之杯", "理之冠", "套装效果")
                val bySlot = c.artifacts.associateBy { it.slot }
                for (r in 0..2) {
                    if (r < 2) {
                        // 前两行：height(IntrinsicSize.Min) + fillMaxHeight，同行两张卡片等高
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            for (col in 0..1) {
                                val slot = slotOrder[r * 2 + col]
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    bySlot[slot]?.let { ArtifactCard(it) }
                                }
                            }
                        }
                    } else {
                        // 第三行：套装卡片高度跟随「理之冠」卡片；
                        // 内容超出时套装卡片内部滚动，不再把整行撑高。
                        val density = LocalDensity.current
                        var leftPx by remember { mutableIntStateOf(0) }
                        val rowH = with(density) { leftPx.toDp() }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(Modifier.weight(1f)) {
                                bySlot["理之冠"]?.let {
                                    ArtifactCard(it) { h -> if (h > 0 && h != leftPx) leftPx = h }
                                }
                            }
                            Box(
                                Modifier.weight(1f).then(
                                    if (leftPx > 0) Modifier.height(rowH) else Modifier.fillMaxHeight()
                                ),
                            ) { SetCard(c) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("单件满分 66：按 miao-plugin 角色专属权重逐条计分，含主词条适配与部位上限归一化。点击角色行展开明细。",
            fontSize = 12.sp, color = subColor())
    }
}

/** 展开/收起按钮：与「主界面 - 工具」里工具入口同款 Miuix Card
 * （12dp 内边距、Sink 按下反馈、showIndication 水波纹）。 */
@Composable
private fun ArtifactHeader(c: EnkaCharacter, open: Boolean, onClick: () -> Unit) {
    val styles = MiuixTheme.textStyles
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        insideMargin = PaddingValues(12.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarIcon(c.iconName, c.name, 42.dp, c.avatarId)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${c.name}  ·  ${c.markClass}", style = styles.body1, color = titleColor())
                Spacer(Modifier.height(4.dp))
                Text("${c.element}元素 · 圣遗物总分: ${"%.1f".format(c.artifactScore)}",
                    style = styles.footnote1, color = subColor())
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = (if (open) MiuixIcons.Symbol.ExpandList
                    else MiuixIcons.Symbol.Next).toImageVector(),
                contentDescription = if (open) "收起" else "展开",
                modifier = Modifier.size(16.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        }
    }
}

/** HyperIsland 的 IslandSettingsVisibility 同款折叠动画：顶部展开/收起 + 1/4 位移 + 淡入淡出 */
private const val ISLAND_ENTER_DURATION = 420
private const val ISLAND_EXIT_DURATION = 380

@Composable
private fun IslandSettingsVisibility(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = tween(ISLAND_ENTER_DURATION, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ) + slideInVertically(
            animationSpec = tween(ISLAND_ENTER_DURATION, easing = FastOutSlowInEasing),
            initialOffsetY = { -it / 4 },
        ) + fadeIn(tween(ISLAND_ENTER_DURATION / 2)),
        exit = shrinkVertically(
            animationSpec = tween(ISLAND_EXIT_DURATION, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Top,
        ) + slideOutVertically(
            animationSpec = tween(ISLAND_EXIT_DURATION, easing = FastOutSlowInEasing),
            targetOffsetY = { -it / 4 },
        ) + fadeOut(tween(ISLAND_EXIT_DURATION / 2)),
    ) { content() }
}

/** 0.2.42：圣遗物单件图标。取 Enka flat.icon（UI_RelicIcon_xxx），
 * 走 enka.network → yatta.moe 两链路，与角色头像共用 BitmapLoader 缓存；
 * 失败时退化成套装名首字色块。 */
@Composable
private fun ArtifactIcon(iconName: String, name: String) {
    val urls = remember(iconName) {
        listOf(
            "https://enka.network/ui/$iconName.png",
            "https://gi.yatta.moe/assets/UI/$iconName.png",
        )
    }
    var bmp by remember(iconName) {
        mutableStateOf(if (iconName.isBlank()) null else BitmapLoader.peek(urls[0]))
    }
    LaunchedEffect(iconName) {
        if (iconName.isBlank()) { bmp = null; return@LaunchedEffect }
        if (bmp == null) {
            bmp = withContext(Dispatchers.IO) {
                urls.firstNotNullOfOrNull {
                    BitmapLoader.load(it, AppStorage.artifactIconDir)
                }
            }
        }
    }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(36.dp).clip(shape), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = name,
                modifier = Modifier.size(36.dp).clip(shape),
            )
        } else {
            Box(
                Modifier.size(36.dp).clip(shape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(name.take(1), fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.primary)
            }
        }
    }
}

/** 一张圣遗物卡片：评分等级与评分分数用强调色 */
@Composable
private fun ArtifactCard(a: ArtifactInfo, onHeight: ((Int) -> Unit)? = null) {
    val accent = MiuixTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth()
            .then(if (onHeight == null) Modifier.fillMaxHeight() else Modifier)
            // 必须放在 padding **之前**：测到的是含 4dp 上下 padding 的格子总高度，
            // 否则套装格子的 height(rowH) 会比理之冠卡片少 8dp。
            .onSizeChanged { if (onHeight != null && it.height > 0) onHeight(it.height) }
            .padding(horizontal = 3.dp, vertical = 4.dp),
        insideMargin = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.slot, style = MiuixTheme.textStyles.body2, color = subColor())
            }
            ArtifactIcon(a.iconName, a.setName.ifBlank { a.slot })
        }
        Spacer(Modifier.height(3.dp))
        Text(a.setName.ifBlank { "${a.rarity}★ 圣遗物" },
            style = MiuixTheme.textStyles.body1, color = titleColor(), maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Text("主词条: ${a.mainStat}", fontSize = 12.sp, color = titleColor())
        Spacer(Modifier.height(4.dp))
        Text("副词条:", fontSize = 11.sp, color = subColor())
        if (a.subStats.isEmpty()) {
            Text("暂无数据", fontSize = 11.sp, color = subColor())
        } else {
            a.subStats.take(4).forEach {
                Text(it, fontSize = 11.sp, color = titleColor(), maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("评分等级", fontSize = 10.sp, color = accent)
                Text(MiaoScore.markClass(a.score), style = MiuixTheme.textStyles.title2,
                    color = accent)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("评分分数", fontSize = 10.sp, color = accent)
                Text("%.1f".format(a.score), style = MiuixTheme.textStyles.title2,
                    color = accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("品质 ${a.rarity}★ · 等级 +${a.level}", fontSize = 10.sp, color = subColor())
    }
}

/** 套装卡片：等级/评分强调色，最多 3 行 x件套，描述按 ①②③ 名称:换行内容 */
@Composable
private fun SetCard(c: EnkaCharacter) {
    val accent = MiuixTheme.colorScheme.primary
    // 有效套装：件数 >= 2 才算生效；按件数降序取前三，与图中 3 行对应
    val active = c.sets.mapNotNull { (abbr, n) ->
        val tier = if (n >= 4) 4 else if (n >= 2) 2 else 0
        if (tier == 0) null else Triple(abbr, tier, n)
    }.sortedByDescending { it.third }.take(3)
    // 口径：2件套 20 分 / 4件套 40 分，上限 100；等级复用 miao 评级阈值（折算到单件 66 尺度）
    val setScore = minOf(100, active.sumOf { if (it.second >= 4) 40 else 20 })
    val setLevel = MiaoScore.markClass(setScore * 0.66)
    Card(
        modifier = Modifier.fillMaxWidth().fillMaxHeight()
            .padding(horizontal = 3.dp, vertical = 4.dp),
        insideMargin = PaddingValues(12.dp),
    ) {
        // 0.2.42：卡片高度跟随同行的「理之冠」，内容超出时内嵌滚动条
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("套装等级", fontSize = 12.sp, color = accent, modifier = Modifier.weight(1f))
                Text("套装评分", fontSize = 12.sp, color = accent)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(setLevel, style = MiuixTheme.textStyles.title2, color = accent,
                    modifier = Modifier.weight(1f))
                Text("$setScore", style = MiuixTheme.textStyles.title2, color = accent)
            }
            Spacer(Modifier.height(8.dp))
            // 没有对应件套的行不显示，空出的位置留给下面的描述
            active.forEach { (abbr, tier, _) ->
                Text("${tier}件套:${MiaoSetInfo.name(abbr)}",
                    style = MiuixTheme.textStyles.body1, color = titleColor(), maxLines = 1)
                Spacer(Modifier.height(3.dp))
            }
            Spacer(Modifier.height(6.dp))
            if (active.isEmpty()) {
                Text("该角色圣遗物不存在套装效果",
                    style = MiuixTheme.textStyles.body1, color = subColor())
            } else {
                val marks = listOf("①", "②", "③")
                val desc = active.mapIndexed { i, (abbr, _, n) ->
                    "${marks[i]}${MiaoSetInfo.name(abbr)}:\n${MiaoSetInfo.effectDesc(abbr, n)}"
                }.joinToString("\n")
                Text(desc, fontSize = 11.sp, color = subColor())
            }
        }
    }
}

/* ---- 角色伤害：miao 天赋倍率表 + 技能条目 + 可改基础数值 ---- */
@Composable
private fun DamageBlock(p: EnkaPanel) {
    if (p.characters.isEmpty()) {
        InfoCard { Text("没有可计算的角色数据", fontSize = 13.sp, color = subColor()) }
        return
    }
    var selected by remember { mutableStateOf(p.characters.first().avatarId) }
    val c = p.characters.find { it.avatarId == selected } ?: p.characters.first()

    // 选择角色后，基础数值默认来自展柜 fightPropMap，可逐项修改
    // 用不带 locale 的字符串，避免部分系统把小数点点成逗号后 toDoubleOrNull 失败
    fun n0(x: Double) = x.toLong().toString()
    fun n1(x: Double) = (kotlin.math.round(x * 10.0) / 10.0).toString()
    var hp by remember(c.avatarId) { mutableStateOf(n0(c.hp)) }
    var atk by remember(c.avatarId) { mutableStateOf(n0(c.atk)) }
    var def by remember(c.avatarId) { mutableStateOf(n0(c.def)) }
    var mastery by remember(c.avatarId) { mutableStateOf(n0(c.mastery)) }
    var recharge by remember(c.avatarId) { mutableStateOf(n1(c.energyRecharge)) }
    var bonus by remember(c.avatarId) { mutableStateOf(n1(c.dmgBonus)) }
    var cr by remember(c.avatarId) { mutableStateOf(n1(c.critRate)) }
    var cd by remember(c.avatarId) { mutableStateOf(n1(c.critDmg)) }
    var heal by remember(c.avatarId) { mutableStateOf(n1(c.healBonus)) }
    var healed by remember(c.avatarId) { mutableStateOf(n1(c.healedBonus)) }

    SmallTitle("选择角色", insideMargin = PaddingValues(vertical = 8.dp))
    InfoCard {
        Row(Modifier.fillMaxWidth()) {
            p.characters.forEach { x ->
                val on = x.avatarId == selected
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (on) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else MiuixTheme.colorScheme.surface.copy(alpha = 0.6f),
                        )
                        .clickable { selected = x.avatarId }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AvatarIcon(x.iconName, x.name, 38.dp, x.avatarId)
                    Spacer(Modifier.height(4.dp))
                    Text(x.name, fontSize = 11.sp, color = titleColor(), maxLines = 1)
                }
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("${c.name}  Lv.${c.level}  ·  ${c.element}元素",
            style = MiuixTheme.textStyles.body2, color = titleColor())
        Spacer(Modifier.height(4.dp))
        val t = c.talents
        Text("展柜天赋等级：普攻 ${t["a"] ?: 1}  ·  E ${t["e"] ?: 1}  ·  Q ${t["q"] ?: 1}",
            fontSize = 12.sp, color = subColor())
        if (t.isEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("当前数据没有天赋等级（旧缓存或离线示例），按 1 级计算。",
                fontSize = 12.sp, color = subColor())
        }
        if (c.weaponName != null || c.sets.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            val setsText = c.sets.entries.filter { it.value >= 2 }
                .joinToString("、") { "${MiaoSetInfo.name(it.key)}${it.value}" }
            Text("${c.weaponName ?: "未知武器"} 精${c.refine}" +
                (if (setsText.isNotEmpty()) "  ·  $setsText" else ""),
                fontSize = 12.sp, color = subColor())
        }
    }

    Spacer(Modifier.height(8.dp))
    SmallTitle("基础数值（可修改）", insideMargin = PaddingValues(vertical = 8.dp))
    InfoCard {
        val rows = listOf(
            "生命值" to hp to { v: String -> hp = v },
            "攻击力" to atk to { v: String -> atk = v },
            "防御力" to def to { v: String -> def = v },
            "元素精通" to mastery to { v: String -> mastery = v },
            "元素充能效率 %" to recharge to { v: String -> recharge = v },
            "${c.element}元素伤害加成 %" to bonus to { v: String -> bonus = v },
            "暴击率 %" to cr to { v: String -> cr = v },
            "暴击伤害 %" to cd to { v: String -> cd = v },
            "治疗加成 %" to heal to { v: String -> heal = v },
            "受治疗加成 %" to healed to { v: String -> healed = v },
        )
        rows.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (labelValue, setter) ->
                    val (label, value) = labelValue
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        TextField(value = value, onValueChange = setter, label = label,
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
        }
        val equipText = MiaoBuff.bonus(
            MiaoNames.ruleName(c.name),
            BCtx(emptyMap(), "a", c.constellation, refine = c.refine,
                element = c.element, charName = c.name, weapon = c.weaponName, sets = c.sets),
        ).equipTitles
        Text("生命 / 防御 / 精通 / 充能 / 治疗加成已通过角色专属 buff、武器与圣遗物套装 buff、元素反应参与结算。",
            fontSize = 12.sp, color = subColor())
        if (equipText.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("当前已计入装备 buff：${equipText.joinToString("、")}",
                fontSize = 11.sp, color = subColor())
        }
    }

    Spacer(Modifier.height(8.dp))
    // 0.2.41：miao 规则表统一用「旅行者」作 key，展柜的「空 / 荧」需要映射；
    // 且 basic/heal 形态的技能必须无条件渲染，不能因为没有 dmg() 形态倍率就整块跳过。
    val ruleName = MiaoNames.ruleName(c.name)
    val a = atk.toDoubleOrNull() ?: 0.0
    val crV = cr.toDoubleOrNull() ?: 0.0
    val cdV = cd.toDoubleOrNull() ?: 0.0
    val b = bonus.toDoubleOrNull() ?: 0.0
    val masteryV = mastery.toDoubleOrNull() ?: 0.0
    val healV = heal.toDoubleOrNull() ?: 0.0
    val healedV = healed.toDoubleOrNull() ?: 0.0
    // 角色专属 buff 求值上下文：面板用用户可改的数值，命座/装备来自展柜
    val baseAttrs = mapOf(
        "hp" to (hp.toDoubleOrNull() ?: 0.0),
        "atk" to a, "def" to (def.toDoubleOrNull() ?: 0.0),
        "mastery" to masteryV, "recharge" to (recharge.toDoubleOrNull() ?: 0.0),
        "dmg" to b, "cpct" to crV, "cdmg" to cdV,
        "heal" to healV, "healInc" to healedV,
    )
    val defs = MiaoTalent.of(c.name)
    val basics = MiaoBasicSkill.of(c.name)
    SmallTitle("对应天赋等级的伤害", insideMargin = PaddingValues(vertical = 8.dp))
    if (defs == null || defs.skills.isEmpty()) {
        if (basics.isEmpty()) {
            InfoCard { Text("该角色暂无可用的 miao 技能倍率规则（calc.js 为复杂写法或未提供）。",
                fontSize = 13.sp, color = subColor()) }
        }
    }
    defs?.skills.orEmpty().forEach { sk ->
            val ctx = BCtx(
                baseAttrs, sk.cat.ifEmpty { "a" }, c.constellation,
                refine = c.refine, element = c.element, charName = c.name,
                weapon = c.weaponName, sets = c.sets,
            )
            val bf = MiaoBuff.bonus(ruleName, ctx)
            val atkV = a * (1.0 + bf.atkPct / 100.0) + bf.atkPlus
            val mastery2 = masteryV + bf.mastery
            val reaction = when (sk.reaction) {
                "蔓激化" -> "spread"; "超激化" -> "aggravate"
                "蒸发" -> "vaporize"; "融化" -> "melt"
                else -> sk.reaction
            }
            val mvp = sk.mvp(c.talents) + bf.mvpPct / 100.0
            val r = MiaoDmg.calcSkill(
                MiaoDmg.SkillInput(
                    atk = atkV, skillMvp = mvp,
                    critRate = crV + bf.cpct, critDmg = cdV + bf.cdmg,
                    dmgBonus = b + bf.dmg,
                    charLevel = c.level.toDouble(),
                    enemyDef = bf.enemyDef, enemyIgnore = bf.ignore, kxReduce = bf.kx,
                    plus = bf.plus, multi = bf.multi, mastery = mastery2,
                    reaction = reaction, element = c.element,
                    reactionBonus = bf.reactionBonus, elevated = bf.elevated,
                    fyPct = bf.reactionBonus["fypct"] ?: 0.0,
                    fyPlus = bf.reactionBonus["fyplus"] ?: 0.0,
                ),
            )
            InfoCard {
                Text(sk.title, style = MiuixTheme.textStyles.body2, color = titleColor())
                Spacer(Modifier.height(4.dp))
                Text("${sk.cat.ifEmpty { "通用" }}  ·  倍率 ${"%.3f".format(mvp)}" +
                    (if (reaction.isNotBlank()) "  ·  反应 $reaction" else ""),
                    fontSize = 12.sp, color = subColor())
                if (bf.dmg != 0.0 || bf.cpct != 0.0 || bf.cdmg != 0.0 || bf.atkPlus != 0.0) {
                    Text("已计入角色专属 buff（增伤 ${"%.1f".format(bf.dmg)} / 暴击 ${"%.1f".format(bf.cpct)} / 攻击 ${"%.0f".format(bf.atkPlus)}）",
                        fontSize = 11.sp, color = subColor())
                }
                Spacer(Modifier.height(6.dp))
                Text("期望  ${"%,.0f".format(r.avg)}", style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.primary)
                Text("暴击  ${"%,.0f".format(r.crit)}  ·  非暴击  ${"%,.0f".format(r.nonCrit)}",
                    fontSize = 12.sp, color = subColor())
            }
        }
        // 0.2.41：basic() / heal() 形态的角色（如芙宁娜、哥伦比娅、旅行者），
        // 无条件渲染，不再依赖 MiaoTalent 是否有 dmg() 形态倍率
        basics.forEach { bs ->
            val ctx = BCtx(
                baseAttrs, bs.cat.ifEmpty { "a" }, c.constellation,
                refine = c.refine, element = c.element, charName = c.name,
                weapon = c.weaponName, sets = c.sets,
            )
            val bf = MiaoBuff.bonus(ruleName, ctx)
            val num = bs.basicNum(c.talents, baseAttrs)
            InfoCard {
                Text(bs.title, style = MiuixTheme.textStyles.body2, color = titleColor())
                Spacer(Modifier.height(4.dp))
                Text("${bs.cat.ifEmpty { "通用" }}  ·  基础数值 ${"%,.0f".format(num)}" +
                    (if (bs.reaction.isNotBlank()) "  ·  反应 ${bs.reaction}" else ""),
                    fontSize = 12.sp, color = subColor())
                Spacer(Modifier.height(6.dp))
                if (bs.isHeal) {
                    // 上游 dmgFn.heal：num * (1 + calc(attr.heal)/100 + attr.heal.inc/100)
                    // 装备/角色 buff 的 heal、healInc、healNum 一并计入
                    val healPct = healV + bf.heal
                    val healIncPct = healedV + bf.healInc
                    val total = (num + bf.healNum) *
                        (1.0 + healPct / 100.0 + healIncPct / 100.0)
                    Text("治疗量  ${"%,.0f".format(total)}", style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.primary)
                    Text("基础 ${"%,.0f".format(num)}  ·  治疗加成 ${"%.1f".format(healPct)}%  ·  受治疗加成 ${"%.1f".format(healIncPct)}%" +
                        (if (bf.healNum != 0.0) "  ·  固定治疗 ${"%.0f".format(bf.healNum)}" else ""),
                        fontSize = 11.sp, color = subColor())
                } else {
                    val reaction = when (bs.reaction) {
                        "蔓激化" -> "spread"; "超激化" -> "aggravate"
                        "蒸发" -> "vaporize"; "融化" -> "melt"
                        else -> bs.reaction
                    }
                    val r = MiaoDmg.calcSkill(
                        MiaoDmg.SkillInput(
                            atk = a, skillMvp = 0.0, basicNum = num,
                            critRate = crV + bf.cpct, critDmg = cdV + bf.cdmg,
                            dmgBonus = b + bf.dmg, charLevel = c.level.toDouble(),
                            enemyDef = bf.enemyDef, enemyIgnore = bf.ignore, kxReduce = bf.kx,
                            plus = bf.plus, multi = bf.multi, mastery = masteryV + bf.mastery,
                            reaction = reaction, element = c.element,
                            reactionBonus = bf.reactionBonus, elevated = bf.elevated,
                            fyPct = bf.reactionBonus["fypct"] ?: 0.0,
                            fyPlus = bf.reactionBonus["fyplus"] ?: 0.0,
                        ),
                    )
                    Text("期望  ${"%,.0f".format(r.avg)}", style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.primary)
                    Text("暴击  ${"%,.0f".format(r.crit)}  ·  非暴击  ${"%,.0f".format(r.nonCrit)}",
                        fontSize = 12.sp, color = subColor())
                }
            }
        }

        if (MiaoBuff.has(ruleName) || c.weaponName != null || c.sets.isNotEmpty()) {
            InfoCard {
                Text("角色专属 buff 与装备 buff", style = MiuixTheme.textStyles.body2, color = titleColor())
                Spacer(Modifier.height(4.dp))
                Text("共 ${MiaoBuff.count(ruleName)} 条角色规则，已按命座与技能分类套用；武器与圣遗物套装 buff 按展柜装备生效并计入上方伤害与圣遗物评分，元素反应精通系数走 DmgMastery，剧变反应用 eleBaseDmg 等级基数。",
                    fontSize = 12.sp, color = subColor())
            }
        }

    Spacer(Modifier.height(8.dp))
    InfoCard {
        Text("miao-plugin DmgCalc 公式 + 角色专属 buff + 武器/圣遗物套装 buff + 元素反应：倍率取自 15 级天赋表按展柜天赋等级取档，basic/heal 形态按面板与天赋等级算基础数值，治疗量走 dmgFn.heal（治疗加成 / 受治疗加成），增幅/剧变/激化反应走 DmgMastery 系数与 eleBaseDmg 等级基数。默认 103 级敌人 / 10% 抗性；自定义 params 开关与部分复杂表达式未启用。",
            fontSize = 12.sp, color = subColor())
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
        val f = AppStorage.crashLogFile
        if (f.exists()) f.readText() else ""
    } catch (_: Throwable) { "" }
    fun clear(ctx: android.content.Context) {
        try { AppStorage.crashLogFile.delete() } catch (_: Throwable) { }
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
