package com.rimu.toolbox.net

import kotlin.math.max
import kotlin.math.min

/**
 * 0.2.34：miao-plugin 圣遗物评分算法的 Kotlin 移植（方案 A）。
 *
 * 数据来自 miao-plugin `resources/meta-gs/artifact/artis-mark.js`（usefulAttr 角色权值表）
 * 与 `artifact/extra.js`（attrMap / attrPct / mainAttr / subAttr / basicNum），
 * 算法逐行对照 `models/artis/ArtisMark.js`、`models/artis/ArtisMarkCfg.js`：
 *
 *   ArtisMarkCfg.getCfg(profile)   -> [getCfg]  角色权值 -> attrs[key] = { weight, mark, fixWeight }
 *   ArtisMark.getMaxMark(attrs)    -> [getMaxMark] 各部位裸分上限 posMaxMark
 *   ArtisMark.getMark(...)         -> [getMark]   单件得分 0~66（上限 70）
 *   ArtisMark.getMarkClass(mark)  -> [markClass] D/C/B/A/S/SS/SSS/ACE/MAX
 *   ArtisMark.getMarkDetail        -> [detail]   5 件总分 + 按平均分取评级
 *
 * 与 miao 一致的单位约定：百分比词条的值是「百分数」（3.9 表示 3.9%），
 * 点数词条是绝对值；本工程 EnkaApi 解析出的 statValue 正好是这个单位，无需换算。
 *
 * 0.2.35 补齐：
 *  - character/<角色>/artis.js 自定义评分规则 → [MiaoRules]（77 个角色，条件编译成 AST）
 *  - character/<角色>/data.json 的 baseAttr → [MiaoBaseAttr]（129 个角色真实基础属性）
 *  - 仍未启用：ArtisMarkCfg 的武器 / 绝缘4 / 西风动态调权（需武器名与套装名；
 *    另外 artis.js 里依赖 weapon.name / artis.is(套装) 的条件，在解析层补存这些字段前恒不触发，
 *    等同回落通用权重，不会给出错误分数）。
 */
object MiaoScore {

    /** 档位阈值，ArtisMark.getMarkClass 原表 */
    private val SCORE_MAP = listOf(
        "D" to 7.0, "C" to 14.0, "B" to 21.0, "A" to 28.0, "S" to 35.0,
        "SS" to 42.0, "SSS" to 49.0, "ACE" to 56.0, "MAX" to 70.0,
    )

    fun markClass(mark: Double): String =
        SCORE_MAP.firstOrNull { mark < it.second }?.first ?: "MAX"

    /** extra.js: basicNum */
    private const val BASIC_NUM = 3.885

    /** extra.js: attrPct，attr.value = basicNum * attrPct[key] */
    private val ATTR_PCT = mapOf(
        "atk" to 1.5, "atkPlus" to 5.0, "def" to 1.875, "defPlus" to 6.0,
        "hp" to 1.5, "hpPlus" to 1.875 * 41, "cpct" to 1.0, "cdmg" to 2.0,
        "mastery" to 6.0, "recharge" to 1.0 / 0.6, "dmg" to 1.5,
        "phy" to 1.875, "heal" to 1.5 / 1.3,
    )

    /** attrMap 里全部 13 个 key（顺序与 extra.js 一致，getCfg 遍历顺序影响不到结果） */
    private val ATTR_KEYS = listOf(
        "atk", "atkPlus", "def", "defPlus", "hp", "hpPlus", "cpct", "cdmg",
        "mastery", "recharge", "dmg", "phy", "heal",
    )

    /** extra.js: attr.base = { hpPlus:'hp', atkPlus:'atk', defPlus:'def' }[key] */
    private val BASE = mapOf("hpPlus" to "hp", "atkPlus" to "atk", "defPlus" to "def")

    /** extra.js: mainAttr，key 是部位 idx（1 花 / 2 羽 / 3 沙 / 4 杯 / 5 冠） */
    private val MAIN_ATTR = mapOf(
        3 to listOf("atk", "def", "hp", "mastery", "recharge"),
        4 to listOf("atk", "def", "hp", "mastery", "dmg", "phy"),
        5 to listOf("atk", "def", "hp", "mastery", "heal", "cpct", "cdmg"),
    )

    /** extra.js: subAttr */
    private val SUB_ATTR = listOf(
        "atk", "atkPlus", "def", "defPlus", "hp", "hpPlus",
        "mastery", "recharge", "cpct", "cdmg",
    )

    /** ArtisMarkCfg.getCharArtisCfg 的默认规则 */
    private val DEF_WEIGHT = mapOf(
        "atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "phy" to 100,
    )

    private data class Attr(val weight: Int, val mark: Double, val fixWeight: Double)

    /** 单个角色的评分配置 */
    private data class Cfg(val attrs: Map<String, Attr>, val posMaxMark: Map<Int, Double>)

    private fun w(
        hp: Int, atk: Int, def: Int, cpct: Int, cdmg: Int,
        mastery: Int, dmg: Int, phy: Int, recharge: Int, heal: Int,
    ) = mapOf(
        "hp" to hp, "atk" to atk, "def" to def, "cpct" to cpct, "cdmg" to cdmg,
        "mastery" to mastery, "dmg" to dmg, "phy" to phy,
        "recharge" to recharge, "heal" to heal,
    )

    /** usefulAttr：从 artis-mark.js 逐行转录，顺序 hp,atk,def,cpct,cdmg,mastery,dmg,phy,recharge,heal */
    private val USEFUL_ATTR: Map<String, Map<String, Int>> = buildMap {
        put("芭芭拉", w(100, 0, 0, 0, 0, 0, 0, 0, 55, 100))
        put("甘雨", w(0, 75, 0, 100, 100, 75, 100, 0, 0, 0))
        put("雷电将军", w(0, 75, 0, 100, 100, 0, 75, 0, 90, 0))
        put("神里绫人", w(50, 75, 0, 100, 100, 0, 100, 0, 30, 0))
        put("八重神子", w(0, 75, 0, 100, 100, 75, 75, 0, 55, 0))
        put("申鹤", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 0))
        put("云堇", w(0, 0, 100, 0, 0, 0, 0, 0, 80, 0))
        put("荒泷一斗", w(0, 50, 100, 100, 100, 0, 100, 0, 30, 0))
        put("五郎", w(0, 0, 75, 0, 0, 0, 0, 0, 100, 0))
        put("班尼特", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 100))
        put("枫原万叶", w(0, 0, 0, 0, 0, 100, 0, 0, 75, 0))
        put("行秋", w(0, 75, 0, 100, 100, 0, 100, 0, 100, 0))
        put("钟离", w(100, 0, 0, 0, 0, 0, 0, 0, 55, 0))
        put("神里绫华", w(0, 85, 0, 100, 100, 0, 100, 0, 55, 0))
        put("香菱", w(0, 75, 0, 100, 100, 75, 100, 0, 100, 0))
        put("胡桃", w(80, 50, 0, 100, 100, 75, 100, 0, 0, 0))
        put("温迪", w(0, 100, 0, 100, 100, 0, 100, 0, 45, 0))
        put("珊瑚宫心海", w(100, 0, 0, 0, 0, 75, 100, 0, 55, 100))
        put("莫娜", w(0, 75, 0, 100, 100, 75, 100, 0, 75, 0))
        put("阿贝多", w(0, 0, 75, 100, 100, 0, 100, 0, 0, 0))
        put("迪奥娜", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 100))
        put("优菈", w(0, 75, 0, 100, 100, 0, 40, 100, 55, 0))
        put("达达利亚", w(0, 75, 0, 100, 100, 75, 100, 0, 30, 0))
        put("魈", w(0, 75, 0, 100, 100, 0, 100, 0, 55, 0))
        put("宵宫", w(0, 75, 0, 100, 100, 75, 100, 0, 0, 0))
        put("九条裟罗", w(0, 75, 0, 100, 100, 0, 100, 0, 100, 0))
        put("琴", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 100))
        put("菲谢尔", w(0, 75, 0, 100, 100, 75, 100, 0, 50, 0))
        put("罗莎莉亚", w(0, 75, 0, 100, 0, 0, 0, 0, 100, 0))
        put("可莉", w(0, 75, 0, 100, 100, 75, 100, 0, 30, 0))
        put("凝光", w(0, 75, 0, 100, 100, 0, 100, 0, 30, 0))
        put("北斗", w(75, 0, 0, 0, 0, 0, 0, 0, 100, 0))
        put("刻晴", w(0, 75, 0, 100, 100, 0, 100, 0, 0, 0))
        put("托马", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 0))
        put("迪卢克", w(0, 75, 0, 100, 100, 75, 100, 0, 0, 0))
        put("诺艾尔", w(0, 0, 100, 0, 0, 0, 0, 0, 0, 99))
        put("旅行者", w(0, 75, 0, 100, 100, 0, 100, 0, 55, 0))
        put("重云", w(0, 75, 0, 100, 100, 75, 100, 0, 55, 0))
        put("七七", w(0, 100, 0, 0, 0, 0, 0, 0, 75, 100))
        put("凯亚", w(0, 75, 0, 0, 0, 0, 0, 0, 100, 0))
        put("烟绯", w(0, 75, 0, 100, 100, 75, 100, 0, 30, 0))
        put("早柚", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 100))
        put("安柏", w(0, 75, 0, 100, 100, 75, 100, 0, 0, 0))
        put("丽莎", w(0, 75, 0, 0, 0, 0, 0, 0, 100, 0))
        put("埃洛伊", w(0, 75, 0, 100, 100, 0, 100, 0, 0, 0))
        put("辛焱", w(0, 75, 75, 100, 100, 0, 100, 100, 0, 0))
        put("砂糖", w(0, 0, 0, 0, 0, 100, 0, 0, 100, 0))
        put("雷泽", w(0, 75, 0, 100, 100, 0, 100, 100, 0, 0))
        put("夜兰", w(80, 0, 0, 100, 100, 0, 100, 0, 100, 0))
        put("久岐忍", w(100, 0, 0, 0, 0, 100, 0, 0, 55, 100))
        put("鹿野院平藏", w(0, 75, 0, 100, 100, 30, 100, 0, 30, 0))
        put("提纳里", w(0, 75, 0, 100, 100, 90, 100, 0, 30, 0))
        put("柯莱", w(0, 0, 0, 0, 0, 0, 0, 0, 100, 0))
        put("赛诺", w(0, 75, 0, 100, 100, 75, 100, 0, 55, 0))
        put("坎蒂丝", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 0))
        put("妮露", w(100, 0, 0, 0, 0, 80, 0, 0, 30, 0))
        put("纳西妲", w(0, 55, 0, 100, 100, 100, 100, 0, 55, 0))
        put("多莉", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 100))
        put("莱依拉", w(100, 0, 0, 0, 0, 0, 0, 0, 75, 0))
        put("流浪者", w(0, 80, 0, 100, 100, 0, 100, 0, 35, 0))
        put("珐露珊", w(0, 75, 0, 100, 100, 0, 100, 0, 100, 0))
        put("瑶瑶", w(100, 0, 0, 0, 0, 75, 0, 0, 100, 100))
        put("艾尔海森", w(0, 55, 0, 100, 100, 100, 100, 0, 35, 0))
        put("迪希雅", w(75, 75, 0, 100, 100, 100, 100, 0, 55, 0))
        put("米卡", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 100))
        put("白术", w(100, 0, 0, 0, 0, 50, 0, 0, 100, 100))
        put("卡维", w(0, 75, 0, 100, 100, 75, 100, 0, 75, 0))
        put("绮良良", w(100, 0, 0, 0, 0, 0, 0, 0, 75, 0))
        put("林尼", w(0, 75, 0, 100, 100, 0, 100, 0, 30, 0))
        put("琳妮特", w(0, 75, 0, 0, 0, 0, 0, 0, 100, 0))
        put("菲米尼", w(0, 75, 0, 100, 100, 0, 100, 100, 55, 0))
        put("那维莱特", w(100, 0, 0, 100, 100, 0, 100, 0, 55, 0))
        put("莱欧斯利", w(0, 75, 0, 100, 100, 75, 100, 0, 45, 0))
        put("芙宁娜", w(100, 0, 0, 100, 100, 0, 95, 0, 100, 95))
        put("夏洛蒂", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 100))
        put("娜维娅", w(0, 75, 0, 100, 100, 0, 100, 0, 55, 0))
        put("夏沃蕾", w(100, 0, 0, 0, 0, 0, 0, 0, 55, 55))
        put("闲云", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 75))
        put("嘉明", w(0, 75, 0, 100, 100, 75, 100, 0, 55, 0))
        put("千织", w(0, 50, 75, 100, 100, 0, 100, 0, 55, 0))
        put("阿蕾奇诺", w(0, 75, 0, 100, 100, 75, 100, 0, 30, 0))
        put("赛索斯", w(0, 30, 0, 100, 100, 100, 100, 0, 55, 0))
        put("克洛琳德", w(0, 100, 0, 100, 100, 30, 100, 0, 35, 0))
        put("希格雯", w(100, 0, 0, 100, 100, 0, 95, 0, 30, 100))
        put("艾梅莉埃", w(0, 100, 0, 100, 100, 30, 100, 0, 55, 0))
        put("卡齐娜", w(0, 0, 75, 100, 100, 0, 100, 0, 75, 0))
        put("玛拉妮", w(100, 0, 0, 100, 100, 100, 100, 0, 45, 0))
        put("基尼奇", w(0, 85, 0, 100, 100, 0, 100, 0, 50, 0))
        put("希诺宁", w(0, 0, 100, 0, 0, 0, 0, 0, 100, 100))
        put("恰斯卡", w(0, 85, 0, 100, 100, 30, 85, 0, 40, 0))
        put("欧洛伦", w(0, 75, 0, 100, 100, 50, 100, 0, 75, 0))
        put("玛薇卡", w(0, 75, 0, 100, 100, 85, 100, 0, 0, 0))
        put("茜特菈莉", w(0, 50, 0, 50, 50, 100, 80, 0, 100, 0))
        put("蓝砚", w(0, 100, 0, 0, 0, 30, 0, 0, 75, 0))
        put("梦见月瑞希", w(0, 0, 0, 0, 0, 100, 0, 0, 75, 95))
        put("伊安珊", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 0))
        put("瓦雷莎", w(0, 90, 0, 100, 100, 0, 100, 0, 40, 0))
        put("爱可菲", w(0, 100, 0, 100, 100, 0, 99, 0, 75, 95))
        put("伊法", w(0, 75, 0, 0, 0, 100, 0, 0, 35, 100))
        put("丝柯克", w(0, 100, 0, 100, 100, 0, 100, 0, 0, 0))
        put("塔利雅", w(100, 0, 0, 0, 0, 0, 0, 0, 100, 0))
        put("伊涅芙", w(0, 75, 0, 100, 100, 75, 0, 0, 40, 0))
        put("菈乌玛", w(0, 0, 0, 0, 0, 100, 0, 0, 100, 0))
        put("爱诺", w(0, 0, 0, 0, 0, 100, 0, 0, 100, 0))
        put("菲林斯", w(0, 100, 0, 100, 100, 50, 0, 0, 50, 0))
        put("奈芙尔", w(0, 0, 0, 100, 100, 100, 0, 0, 20, 0))
        put("杜林", w(0, 75, 0, 100, 100, 75, 100, 0, 20, 0))
        put("雅珂达", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 100))
        put("哥伦比娅", w(100, 0, 0, 100, 100, 75, 0, 0, 100, 0))
        put("兹白", w(0, 0, 100, 100, 100, 60, 0, 0, 40, 0))
        put("叶洛亚", w(0, 0, 0, 0, 0, 100, 0, 0, 100, 0))
        put("法尔伽", w(0, 100, 0, 100, 100, 0, 99, 0, 20, 0))
        put("莉奈娅", w(0, 0, 100, 100, 100, 50, 0, 0, 50, 99))
        put("尼可", w(0, 100, 0, 0, 0, 0, 0, 0, 0, 0))
        put("布伦妮", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 0))
        put("洛恩", w(0, 100, 0, 100, 100, 0, 100, 0, 30, 0))
        put("桑多涅", w(0, 85, 0, 100, 100, 60, 0, 0, 50, 0))
        put("奥黛塔", w(0, 100, 0, 100, 100, 75, 0, 0, 20, 0))
        put("阿罗夏", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 99))
        put("沃雅妮莎", w(100, 0, 0, 0, 0, 0, 0, 0, 0, 75))
        put("薇斯纳", w(0, 100, 0, 100, 100, 100, 0, 0, 50, 0))
        put("米提亚", w(0, 0, 0, 100, 100, 100, 0, 0, 50, 0))
        put("瓦列里", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 0))
        put("达妮卡", w(0, 100, 0, 0, 0, 0, 0, 0, 100, 0))
        put("安娜丝塔夏", w(0, 85, 0, 100, 100, 60, 0, 0, 75, 0))
    }

    private fun value(key: String) = BASIC_NUM * (ATTR_PCT[key] ?: 0.0)

    /** ArtisMarkCfg.getCfg(profile)：角色权值（含 artis.js 自定义规则）-> attrs */
    private fun getCfg(charName: String, ctx: MiaoCtx = MiaoCtx(0.0, 0.0, 0.0, 0.0, 0)): Cfg {
        val key = MiaoNames.ruleName(charName)
        val weight0 = MiaoRules.weights(
            key, ctx, USEFUL_ATTR[key].orEmpty(), DEF_WEIGHT,
        ).weights
        val baseAttr = MiaoBaseAttr.of(charName)
        val attrs = LinkedHashMap<String, Attr>()
        for (key in ATTR_KEYS) {
            val k = BASE[key].orEmpty()
            val weight = weight0[k.ifEmpty { key }] ?: 0
            if (weight == 0) continue
            val v = value(key)
            if (!k.isEmpty()) {
                // plus 类小词条：按基础属性折算
                val plus = if (k == "atk") 520.0 else 0.0
                val baseV = when (k) {
                    "hp" -> baseAttr.hp; "atk" -> baseAttr.atk; "def" -> baseAttr.def
                    else -> 0.0
                }
                val denom = value(k) * (baseV + plus)
                if (denom <= 0.0) continue
                attrs[key] = Attr(
                    weight = weight,
                    mark = weight / denom * 100.0,
                    fixWeight = weight * v / denom * 100.0,
                )
            } else {
                if (v <= 0.0) continue
                attrs[key] = Attr(weight = weight, mark = weight / v, fixWeight = weight.toDouble())
            }
        }
        return Cfg(attrs, getMaxMark(attrs))
    }

    /** ArtisMark.getMaxAttr：按 fixWeight 降序取前 maxLen 个，排除 banAttr */
    private fun getMaxAttr(
        attrs: Map<String, Attr>, list: List<String>, maxLen: Int = 1, banAttr: String = "",
    ): List<String> = list.filter { it != banAttr && attrs.containsKey(it) }
        .sortedByDescending { attrs[it]!!.fixWeight }
        .take(maxLen)

    /** ArtisMark.getMaxMark：各位置裸分上限，同时记 m<idx> 为最优主词条的 fixWeight */
    private fun getMaxMark(attrs: Map<String, Attr>): Map<Int, Double> {
        val ret = HashMap<Int, Double>()
        for (idx in 1..5) {
            var total = 0.0
            var mMark = 0.0
            var mAttr = ""
            when {
                idx == 1 -> mAttr = "hpPlus"
                idx == 2 -> mAttr = "atkPlus"
                else -> {
                    val cand = getMaxAttr(attrs, MAIN_ATTR[idx].orEmpty())
                    if (cand.isNotEmpty()) {
                        mAttr = cand[0]
                        mMark = attrs[mAttr]?.fixWeight ?: 0.0
                        total += mMark * 2
                    } else {
                        mAttr = MAIN_ATTR[idx]?.firstOrNull().orEmpty()
                    }
                }
            }
            val sub = getMaxAttr(attrs, SUB_ATTR, 4, mAttr)
            sub.forEachIndexed { aIdx, attr ->
                total += (attrs[attr]?.fixWeight ?: 0.0) * (if (aIdx == 0) 6.0 else 1.0)
            }
            ret[idx] = total
            // m<idx>：负值 key 与位置 key 分开存，避免混淆
            ret[-idx] = mMark
        }
        return ret
    }

    /** ArtisMark.getMainMaxMark */
    private fun getMainMaxMark(attrs: Map<String, Attr>, mainKey: String): Double {
        var total = (attrs[mainKey]?.fixWeight ?: 0.0) * 2
        getMaxAttr(attrs, SUB_ATTR, 4, mainKey).forEachIndexed { aIdx, attr ->
            total += (attrs[attr]?.fixWeight ?: 0.0) * (if (aIdx == 0) 6.0 else 1.0)
        }
        return total
    }

    /** ArtisMark.getPosMaxMark */
    private fun getPosMaxMark(cfg: Cfg, idx: Int, mainKey: String): Double {
        val pMax = cfg.posMaxMark[idx] ?: 0.0
        return if (idx < 3) pMax else max(pMax, getMainMaxMark(cfg.attrs, mainKey))
    }

    /** ArtisMark.getMainKey：元素伤害杯同元素时按 dmg 计；法尔伽特殊 */
    private fun getMainKey(idx: Int, key: String, elem: String, avatarId: Int): String {
        if (key.isEmpty() || key == "recharge") return key
        if (idx == 4 && (ELEM_KEYS[key] == elem || avatarId == 10000128)) return "dmg"
        return key
    }

    /** 元素伤害词条名 -> 中文元素名（对应 Format.sameElem） */
    internal val ELEM_KEYS = mapOf(
        "pyro" to "火", "electro" to "雷", "hydro" to "水", "anemo" to "风",
        "cryo" to "冰", "geo" to "岩", "dendro" to "草",
    )

    /** 工程 fightPropId -> miao 词条 key */
    fun attrKey(propId: Int): String = when (propId) {
        2 -> "hpPlus"; 3 -> "hp"; 5 -> "atkPlus"; 6 -> "atk"
        8 -> "defPlus"; 9 -> "def"; 20 -> "cpct"; 22 -> "cdmg"
        23 -> "recharge"; 26 -> "heal"; 28 -> "mastery"; 30 -> "phy"
        40 -> "pyro"; 41 -> "electro"; 42 -> "hydro"; 43 -> "anemo"
        44 -> "cryo"; 45 -> "geo"; 46 -> "dendro"
        else -> ""
    }

    /** equipType -> miao 部位 idx（1 花 / 2 羽 / 3 沙 / 4 杯 / 5 冠） */
    fun slotIdx(equipType: String): Int = when (equipType) {
        "EQUIP_BRACER" -> 1; "EQUIP_NECKLACE" -> 2; "EQUIP_SHOES" -> 3
        "EQUIP_RING" -> 4; "EQUIP_DRESS" -> 5
        else -> 0
    }

    /**
     * ArtisMark.getMark：单件圣遗物得分。
     * @param substats 副词条 (fightPropId, 值)，单位与 EnkaApi 一致
     * @param mainId / mainValue 主词条
     * @param critScore / mastery / recharge / hp / cons 面板与命座，供 artis.js 规则判定
     * @param weaponName / weaponBonusKey / setAbbrs / mainKeys 预留：解析层补存后自动启用相关规则
     */
    @Suppress("LongParameterList")
    fun artifactScore(
        charName: String,
        idx: Int,
        mainId: Int,
        mainValue: Double,
        substats: List<Pair<Int, Double>>,
        elem: String,
        avatarId: Int,
        critScore: Double = 0.0,
        mastery: Double = 0.0,
        recharge: Double = 0.0,
        hp: Double = 0.0,
        cons: Int = 0,
        weaponName: String? = null,
        weaponBonusKey: String? = null,
        setAbbrs: Set<String> = emptySet(),
        mainKeys: Map<Int, String> = emptyMap(),
    ): Double {
        if (idx !in 1..5) return 0.0
        // miao 的 elem 是 'anemo'/'pyro' 这类，工程存中文元素名，做个映射给旅行者 switch 用
        val elemKey = ELEM_KEYS.entries.firstOrNull { it.value == elem }?.key ?: elem
        val ctx = MiaoCtx(
            critScore = critScore, mastery = mastery, recharge = recharge, hp = hp,
            cons = cons, elem = elemKey, weaponName = weaponName,
            weaponBonusKey = weaponBonusKey, setAbbrs = setAbbrs, mainKeys = mainKeys,
        )
        val cfg = getCfg(charName, ctx)
        val attrs = cfg.attrs
        val key = attrKey(mainId)
        if (key.isEmpty()) return 0.0
        var ret = 0.0
        var fixPct = 1.0
        var pMax = cfg.posMaxMark[idx] ?: 0.0
        if (idx >= 3) {
            val mainKey = getMainKey(idx, key, elem, avatarId)
            if (key != "recharge") {
                val mMax = cfg.posMaxMark[-idx] ?: 0.0
                val a = attrs[mainKey]
                fixPct = if (mMax > 0) min(1.0, max(0.0, (a?.weight ?: 0) / mMax)) else 1.0
                // gs 特判：atk/hp/def 主词条且权重 >=75 时不折损
                if (mainKey in listOf("atk", "hp", "def") && (a?.weight ?: 0) >= 75) fixPct = 1.0
            }
            ret += (attrs[mainKey]?.mark ?: 0.0) * mainValue / 4
            pMax = getPosMaxMark(cfg, idx, mainKey)
        }
        for ((pid, v) in substats) {
            ret += (attrs[attrKey(pid)]?.mark ?: 0.0) * v
        }
        return if (pMax > 0) min(ret * (1 + fixPct) / 2 / pMax * 66, 70.0) else 0.0
    }

    /** ArtisMark.getMarkDetail：5 件总分 + 按平均分取评级 */
    data class Detail(val total: Double, val markClass: String)

    fun detail(scores: List<Double>) = Detail(
        total = scores.sum(),
        markClass = markClass(scores.sum() / 5.0),
    )
}

