package com.rimu.toolbox.data

/** 工具卡片的点击行为 */
sealed interface ToolAction {
    data object FloatingMap : ToolAction
    data object MiyousheMap : ToolAction
    data object BilibiliYingyueyue : ToolAction
    data object MiyousheCalculator : ToolAction
    data class Page(val route: String) : ToolAction
    data class Link(val url: String) : ToolAction
}

data class ToolItem(
    val id: String,
    val name: String,
    val desc: String,
    val group: String,
    val action: ToolAction,
)

/** 官方资讯条目。postId 用于跳米游社 App 内对应帖子 */
data class NewsItem(
    val title: String,
    val date: String,
    val postId: String,
    val image: String = "",
    val category: String = "资讯",
)

data class Quote(val text: String, val from: String)

/**
 * 米哈游通行证账号。
 * aid = 米哈游通行证账号 ID（getUserFullInfo 的 user_info.uid / 米游社 UID），
 * 不是 passport 的 mid、邮箱、手机号或游戏 UID；mid 只留在 Cookie 里供接口使用
 * nickname = 通行证账号昵称（社区资料）
 * cookie = 登录凭证，仅存本机 cookies/
 */
data class SignAccount(val aid: String, val nickname: String, val cookie: String)

data class HistoryRecord(
    val id: Long,
    val title: String,
    val detail: String,
    val time: String,
)

/** GitHub Release */
data class ReleaseInfo(
    val tag: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkUrl: String,
)

/** 一件圣遗物的评分明细 */
data class ArtifactInfo(
    val slot: String,
    val rarity: Int,
    val level: Int,
    val mainStat: String,
    val subStats: List<String>,
    val score: Double,
    /** 0.2.42：套装全名（如「千岩牢固」），由 itemId → setAbbr → MiaoSetInfo.name 得到 */
    val setName: String = "",
    /** 0.2.42：Enka flat.icon（UI_RelicIcon_xxx），供卡片显示圣遗物图标 */
    val iconName: String = "",
)

/** Enka 展柜里的一角色 */
data class EnkaCharacter(
    val avatarId: Int,
    val name: String,
    val level: Int,
    val weaponLevel: Int,
    val weaponRarity: Int,
    val artifactScore: Double,
    /** miao 圣遗物总分（5 件之和，0~330），替代原 0~100 综合分 */
    val totalScore: Int,
    val talentTotal: Int,
    val constellation: Int,
    val element: String = "?",
    /** miao 评级 D/C/B/A/S/SS/SSS/ACE/MAX，按总分 / 5 取档。
     * 放在默认参数区，避免打乱 Fallback 里位置参数构造的顺序。 */
    val markClass: String = "D",
    val artifacts: List<ArtifactInfo> = emptyList(),
    /** 侧脸图标名（Enka UI 资源），空则显示文字占位 */
    val iconName: String = "",
    /** 角色实际面板数值，来自 fightPropMap；百分比字段已 ×100，如 60.0 表示 60% */
    val hp: Double = 0.0,
    val atk: Double = 0.0,
    val def: Double = 0.0,
    val critRate: Double = 0.0,
    val critDmg: Double = 0.0,
    val energyRecharge: Double = 0.0,
    val mastery: Double = 0.0,
    val dmgBonus: Double = 0.0,
    /** 0.2.41：fightPropMap 26 治疗加成 / 27 受治疗加成（百分数） */
    val healBonus: Double = 0.0,
    val healedBonus: Double = 0.0,
    /** 0.2.37：展柜 skillLevelMap 解析出的天赋等级 a/e/q，按技能 id 升序映射 */
    val talents: Map<String, Int> = emptyMap(),
    /** 0.2.39：装备信息，供角色专属评分规则与武器/套装 buff 使用 */
    val weaponName: String? = null,
    val refine: Int = 1,
    /** 套装简写 → 件数 */
    val sets: Map<String, Int> = emptyMap(),
    /** 部位 idx → 主词条 key（artis.js 的 MainAttr 规则） */
    val mainKeys: Map<Int, String> = emptyMap(),
)

/** Enka UID 面板 */
data class EnkaPanel(
    val nickname: String,
    val level: Int,
    val worldLevel: Int,
    val abyss: String,
    val ttlSeconds: Long,
    val characters: List<EnkaCharacter>,
)

/** 0.2.6：首页板块（可排序 / 可隐藏） */
data class HomeSection(val id: String, val on: Boolean = true)

object HomeSections {
    const val QUOTE = "quote"
    const val STATE = "state"
    const val NEWS = "news"
    const val SIGN = "sign"
    const val TOOLS = "tools"

    val ALL = listOf(
        QUOTE to "精选语句",
        STATE to "实时状态",
        NEWS to "官方资讯",
        SIGN to "米游社签到",
        TOOLS to "常用功能",
    )

    fun label(id: String) = ALL.firstOrNull { it.first == id }?.second ?: id

    fun defaults() = ALL.map { HomeSection(it.first, true) }

    /** 旧版本可能缺板块，进来时按默认补齐，避免升级后首页少卡片 */
    fun normalize(list: List<HomeSection>): List<HomeSection> {
        val known = list.filter { ALL.any { (id, _) -> id == it.id } }
            .distinctBy { it.id }.toMutableList()
        ALL.forEach { (id, _) -> if (known.none { it.id == id }) known.add(HomeSection(id, true)) }
        return known
    }
}

/** 所有工具集中在这里，首页常用功能和工具页共用一份数据 */
object ToolCatalog {
    const val G_EXPLORE = "探索"
    const val G_SCORE = "评分"
    const val G_WISH = "祈愿"
    const val G_GROW = "养成"

    val all: List<ToolItem> = listOf(
        ToolItem("miyoushe_map", "提瓦特大地图", "官方互动地图网页版（米游社新版已下线 App 内入口）", G_EXPLORE, ToolAction.MiyousheMap),
        ToolItem("kongying_map", "空荧酒馆", "提瓦特全探索点都在这里", G_EXPLORE, ToolAction.FloatingMap),
        ToolItem("yingyueyue", "「你的影月月」的B站主页", "最受欢迎的原神攻略up主", G_EXPLORE, ToolAction.BilibiliYingyueyue),

        ToolItem("role_score", "角色评分", "查看角色的综合水平（等级/武器/圣遗物/天赋/命座）", G_SCORE, ToolAction.Page("placeholder:角色评分")),
        ToolItem("artifact_score", "圣遗物评分", "圣遗物本身评分 + 应用到对应角色上的效果评分", G_SCORE, ToolAction.Page("placeholder:圣遗物评分")),
        ToolItem("damage", "角色伤害", "模拟实战输出后的战斗能力", G_SCORE, ToolAction.Page("placeholder:角色伤害")),
        ToolItem("enka_panel", "角色展柜", "输入 UID 查询公开展示的角色面板（Enka）", G_SCORE, ToolAction.Page("placeholder:角色展柜")),
        ToolItem("gacha", "抽卡分析", "查询并记录祈愿详情", G_WISH, ToolAction.Page("placeholder:抽卡分析")),
        ToolItem("gacha_io", "数据管理", "通过系统文件框架导入 / 导出抽卡记录", G_WISH, ToolAction.Page("placeholder:数据管理")),
        ToolItem("gacha_sim", "祈愿概率", "多卡池模拟抽卡与道具数量同步", G_WISH, ToolAction.Page("placeholder:祈愿概率")),
        ToolItem("banner_history", "角色", "查询角色进池次数与距上次进池的时间", G_WISH, ToolAction.Page("placeholder:角色")),

        ToolItem("grow_calc", "养成计算器", "官方养成计算器网页版（米游社新版已下线 App 内入口）", G_GROW, ToolAction.MiyousheCalculator),
        ToolItem("material_calc", "材料计算器", "计算还需收集的材料，并保留历史记录", G_GROW, ToolAction.Page("history")),
        ToolItem("kongying_material", "空荧酒馆", "查看各项材料的所在位置", G_GROW, ToolAction.FloatingMap),
    )

    val groups = listOf(G_EXPLORE, G_SCORE, G_WISH, G_GROW)

    fun byId(id: String): ToolItem? = all.find { it.id == id }

    fun defaultHomeIds() = listOf("kongying_map", "role_score", "gacha", "material_calc", "grow_calc")
}
