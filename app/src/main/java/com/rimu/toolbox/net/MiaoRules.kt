package com.rimu.toolbox.net

/**
 * 0.2.35：miao-plugin `resources/meta-gs/character/<角色>/artis.js` 自定义评分规则。
 *
 * 77 个角色目录里有 artis.js，其余回落 `artifact/artis-mark.js` 的 usefulAttr。
 * JS 原文件是 `export default function ({ attr, cons, elem, weapon, artis, rule, def })`，
 * 形态统一为：以 usefulAttr[角色] 为基，若干 if 条件顺序叠加 particularAttr 覆盖，
 * 最后 title 非空则 def(particularAttr, title)，否则 def(usefulAttr[角色])。
 * 这里把条件编译成 [MiaoCond] AST、覆盖项编译成 [MiaoBranch]，逐行等价求值。
 *
 * 运行时上下文 [MiaoCtx] 只用展柜已有字段：面板属性来自 fightPropMap、命座来自
 * talentIdList、元素来自 avatarId / skillDepotId。weaponName / weaponBonusKey /
 * setAbbrs / mainKeys 目前不传（解析层按「展柜获取不做改动」未扩），相关条件
 * 会返回 false，等同回落通用权重；后续补存这些字段即可自动启用，无需改本文件。
 */
internal enum class MiaoField { CRIT, MASTERY, RECHARGE, HP, CONS }

internal data class MiaoCtx(
    val critScore: Double,
    val mastery: Double,
    val recharge: Double,
    val hp: Double,
    val cons: Int,
    val elem: String = "",
    val weaponName: String? = null,
    val weaponBonusKey: String? = null,
    val setAbbrs: Set<String> = emptySet(),
    val mainKeys: Map<Int, String> = emptyMap(),
)

internal sealed interface MiaoCond {
    fun eval(c: MiaoCtx): Boolean

    data class Cmp(val field: MiaoField, val op: String, val num: Double) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean {
            val v = when (field) {
                MiaoField.CRIT -> c.critScore
                MiaoField.MASTERY -> c.mastery
                MiaoField.RECHARGE -> c.recharge
                MiaoField.HP -> c.hp
                MiaoField.CONS -> c.cons.toDouble()
            }
            return when (op) {
                ">=" -> v >= num; ">" -> v > num
                "<=" -> v <= num; "<" -> v < num
                "==" -> v == num
                else -> false
            }
        }
    }

    /** weapon.name === X（negate=true 则为 !==） */
    data class Weapon(val name: String, val negate: Boolean = false) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean =
            if (c.weaponName == null) false else (c.weaponName == name) != negate
    }

    /** weapon.bonusKey === X / !== X */
    data class WeaponBonus(val key: String, val negate: Boolean = false) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean =
            if (c.weaponBonusKey == null) false else (c.weaponBonusKey == key) != negate
    }

    /** artis.is('套装简写4')：套装 4 件套判定 */
    data class SetAbbr(val abbr: String) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean = abbr in c.setAbbrs
    }

    /** artis.is('atk,cpct', 5) / artis.is('hp', '3,4,5')：指定位置主词条判定 */
    data class MainAttr(val keys: String, val positions: String) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean {
            if (c.mainKeys.isEmpty()) return false
            val attrs = keys.split(',')
            for (p in positions.split(',')) {
                val idx = p.trim().toIntOrNull() ?: continue
                val a = c.mainKeys[idx] ?: return false
                if (a !in attrs) {
                    // 杯位元素伤主词条等价于 dmg
                    if (idx == 4 && "dmg" in attrs && a in MiaoScore.ELEM_KEYS.keys) continue
                    return false
                }
            }
            return true
        }
    }

    data class Not(val a: MiaoCond) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean = !a.eval(c)
    }
    data class And(val a: MiaoCond, val b: MiaoCond) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean = a.eval(c) && b.eval(c)
    }
    data class Or(val a: MiaoCond, val b: MiaoCond) : MiaoCond {
        override fun eval(c: MiaoCtx): Boolean = a.eval(c) || b.eval(c)
    }
}

private data class Branch(
    val cond: MiaoCond,
    val titles: List<String>,
    val reset: Boolean,
    val overrides: Map<String, Int>,
    val stop: Boolean,
)

/** 求值结果：权重表 + miao 的 classTitle（null 表示「通用」） */
internal data class MiaoRuleResult(val weights: Map<String, Int>, val classTitle: String?)

internal object MiaoRules {

    private val ABBR: Map<String, String> = mapOf(
        "七七" to "七七",
        "丝柯克" to "丝柯克",
        "丽莎" to "丽莎",
        "久岐忍" to "久岐忍",
        "九条裟罗" to "九条",
        "云堇" to "云堇",
        "五郎" to "五郎",
        "伊安珊" to "伊安珊",
        "伊法" to "伊法",
        "伊涅芙" to "伊涅芙",
        "优菈" to "优菈",
        "克洛琳德" to "琳德",
        "八重神子" to "神子",
        "兹白" to "兹白",
        "凝光" to "凝光",
        "凯亚" to "凯亚",
        "刻晴" to "刻晴",
        "北斗" to "北斗",
        "千织" to "千织",
        "卡维" to "卡维",
        "卡齐娜" to "卡齐娜",
        "可莉" to "可莉",
        "叶洛亚" to "叶洛亚",
        "哥伦比娅" to "少女",
        "嘉明" to "嘉明",
        "坎蒂丝" to "坎蒂丝",
        "埃洛伊" to "埃洛伊",
        "基尼奇" to "基尼奇",
        "塔利雅" to "塔利雅",
        "夏沃蕾" to "夏沃蕾",
        "夏洛蒂" to "夏洛蒂",
        "多莉" to "多莉",
        "夜兰" to "夜兰",
        "奇偶·女性" to "女偶",
        "奇偶·男性" to "男偶",
        "奈芙尔" to "奈芙尔",
        "奥黛塔" to "奥黛塔",
        "妮露" to "妮露",
        "娜维娅" to "娜维娅",
        "安娜丝塔夏" to "安娜丝塔夏",
        "安柏" to "安柏",
        "宵宫" to "宵宫",
        "尼可" to "尼可",
        "布伦妮" to "布伦妮",
        "希格雯" to "希格雯",
        "希诺宁" to "希诺宁",
        "恰斯卡" to "恰斯卡",
        "托马" to "托马",
        "提纳里" to "提纳里",
        "旅行者" to "旅行者",
        "早柚" to "早柚",
        "杜林" to "杜林",
        "林尼" to "林尼",
        "枫原万叶" to "万叶",
        "柯莱" to "柯莱",
        "桑多涅" to "桑多涅",
        "梦见月瑞希" to "梦见月",
        "欧洛伦" to "欧洛伦",
        "沃雅妮莎" to "沃雅妮莎",
        "法尔伽" to "法尔伽",
        "洛恩" to "洛恩",
        "流浪者" to "流浪者",
        "温迪" to "温迪",
        "烟绯" to "烟绯",
        "爱可菲" to "爱可菲",
        "爱诺" to "爱诺",
        "玛拉妮" to "玛拉妮",
        "玛薇卡" to "玛薇卡",
        "珊瑚宫心海" to "心海",
        "珐露珊" to "珐露珊",
        "班尼特" to "班尼特",
        "琳妮特" to "琳妮特",
        "琴" to "琴",
        "瑶瑶" to "瑶瑶",
        "瓦列里" to "瓦列里",
        "瓦雷莎" to "瓦雷莎",
        "甘雨" to "甘雨",
        "申鹤" to "申鹤",
        "白术" to "白术",
        "砂糖" to "砂糖",
        "神里绫人" to "绫人",
        "神里绫华" to "绫华",
        "空" to "空",
        "米卡" to "米卡",
        "米提亚" to "米提亚",
        "纳西妲" to "纳西妲",
        "绮良良" to "绮良良",
        "罗莎莉亚" to "修女",
        "胡桃" to "胡桃",
        "艾尔海森" to "海森",
        "艾梅莉埃" to "调香师",
        "芙宁娜" to "芙宁娜",
        "芭芭拉" to "芭芭拉",
        "茜特菈莉" to "茜特",
        "荒泷一斗" to "一斗",
        "荧" to "荧",
        "莉奈娅" to "莉奈娅",
        "莫娜" to "莫娜",
        "莱依拉" to "莱依拉",
        "莱欧斯利" to "莱欧",
        "菈乌玛" to "菈乌玛",
        "菲林斯" to "菲林斯",
        "菲米尼" to "菲米尼",
        "菲谢尔" to "菲谢尔",
        "蓝砚" to "蓝砚",
        "薇斯纳" to "薇斯纳",
        "行秋" to "行秋",
        "诺艾尔" to "诺艾尔",
        "赛索斯" to "赛索斯",
        "赛诺" to "赛诺",
        "辛焱" to "辛焱",
        "达妮卡" to "达妮卡",
        "达达利亚" to "公子",
        "迪卢克" to "迪卢克",
        "迪奥娜" to "迪奥娜",
        "迪希雅" to "迪希雅",
        "那维莱特" to "那维",
        "重云" to "重云",
        "钟离" to "钟离",
        "闲云" to "闲云",
        "阿罗夏" to "阿罗夏",
        "阿蕾奇诺" to "仆人",
        "阿贝多" to "阿贝多",
        "雅珂达" to "雅珂达",
        "雷泽" to "雷泽",
        "雷电将军" to "雷神",
        "香菱" to "香菱",
        "魈" to "魈",
        "鹿野院平藏" to "平藏",
    )

    private fun title(name: String, titles: List<String>) =
        "${ABBR[name] ?: name}-" + (if (titles.isEmpty()) "通用" else titles.joinToString("|"))

    private fun W(vararg p: Pair<String, Int>) = mapOf(*p)

    private val RULES: Map<String, List<Branch>> = mapOf(
        "七七" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100, "phy" to 95), false)
        ),
        "丽莎" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 30, "dmg" to 100, "recharge" to 75), false)
        ),
        "久岐忍" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "云堇" to listOf(
            Branch(MiaoCond.And(MiaoCond.MainAttr("cpct,cdmg,def", "5"), MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0)), listOf("输出"), false, mapOf("atk" to 75, "def" to 100, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "五郎" to listOf(
            Branch(MiaoCond.And(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), MiaoCond.MainAttr("heal", "5")), listOf("治疗"), false, mapOf("heal" to 100), false),
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "def" to 100, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 55), false)
        ),
        "伊安珊" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "伊法" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("直伤"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "八重神子" to listOf(
            Branch(MiaoCond.SetAbbr("影中沉凝的幻灭4"), listOf("星超导"), false, mapOf("atk" to 100, "mastery" to 100, "dmg" to 0), false)
        ),
        "兹白" to listOf(
            Branch(MiaoCond.Weapon("息燧之笛", false), listOf("息燧"), false, mapOf("def" to 75), false)
        ),
        "凯亚" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 30), false)
        ),
        "刻晴" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, ">=", 80.0), listOf("精通"), false, mapOf("mastery" to 75), false)
        ),
        "北斗" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("hp" to 0, "atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 45, "dmg" to 100), false)
        ),
        "可莉" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, "<", 50.0), listOf("纯火"), false, mapOf("atk" to 85, "mastery" to 0), false)
        ),
        "坎蒂丝" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 75), false)
        ),
        "基尼奇" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 1.0), listOf("高命"), false, mapOf("atk" to 100, "recharge" to 35), false),
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), listOf(), false, mapOf("recharge" to 35), false)
        ),
        "塔利雅" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "夏沃蕾" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "夏洛蒂" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 85, "cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "多莉" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 75), false)
        ),
        "夜兰" to listOf(
            Branch(MiaoCond.And(MiaoCond.Cmp(MiaoField.CONS, ">=", 1.0), MiaoCond.Not(MiaoCond.SetAbbr("绝缘4"))), listOf("高命"), false, mapOf("recharge" to 55), false),
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, ">", 80.0), listOf("精通"), false, mapOf("mastery" to 75), false),
            Branch(MiaoCond.Weapon("若水", false), listOf("若水"), false, mapOf("hp" to 100), false)
        ),
        "奥黛塔" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), listOf("高命"), false, mapOf("recharge" to 50), false)
        ),
        "妮露" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, "==", 6.0), listOf("满命"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "宵宫" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, "<", 50.0), listOf("纯火"), false, mapOf("atk" to 85, "mastery" to 0), false)
        ),
        "布伦妮" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "希格雯" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, "==", 6.0), listOf("满命"), false, mapOf("dmg" to 100, "recharge" to 100, "heal" to 90), false)
        ),
        "希诺宁" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("战斗"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 55, "heal" to 70), false)
        ),
        "托马" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 75), false)
        ),
        "早柚" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 100, "dmg" to 100, "recharge" to 55), false)
        ),
        "杜林" to listOf(
            Branch(MiaoCond.And(MiaoCond.Cmp(MiaoField.CONS, ">", 0.0), MiaoCond.MainAttr("atk", "4")), listOf("辅助"), false, mapOf("atk" to 100, "mastery" to 30, "dmg" to 80), false)
        ),
        "枫原万叶" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, "==", 6.0), listOf("满命"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 55), false)
        ),
        "柯莱" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 75), false)
        ),
        "桑多涅" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 2.0), listOf("高命"), false, mapOf("atk" to 100), false)
        ),
        "梦见月瑞希" to listOf(
            Branch(MiaoCond.Or(MiaoCond.Cmp(MiaoField.CRIT, ">=", 200.0), MiaoCond.SetAbbr("血红之证4")), listOf("星扩散"), false, mapOf("cpct" to 100, "cdmg" to 100, "recharge" to 50), false),
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), listOf("高命"), false, mapOf("recharge" to 30), false)
        ),
        "爱可菲" to listOf(
            Branch(MiaoCond.Or(MiaoCond.And(MiaoCond.WeaponBonus("recharge", true), MiaoCond.Cmp(MiaoField.RECHARGE, ">=", 200.0)), MiaoCond.And(MiaoCond.WeaponBonus("recharge", false), MiaoCond.Cmp(MiaoField.RECHARGE, ">=", 220.0))), listOf("纯辅", "高命"), false, mapOf("atk" to 100, "cpct" to 0, "cdmg" to 0, "dmg" to 0, "recharge" to 100), false),
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">", 1.0), listOf("高命"), false, mapOf("atk" to 100), false)
        ),
        "爱诺" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 40), false)
        ),
        "玛拉妮" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), listOf("高命"), false, mapOf("recharge" to 30), false)
        ),
        "玛薇卡" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, "<", 50.0), listOf("纯火/超载"), false, mapOf("atk" to 85, "mastery" to 0), false)
        ),
        "珊瑚宫心海" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, "<", 50.0), listOf("治疗/纯水输出"), false, mapOf("mastery" to 0), false),
            Branch(MiaoCond.Or(MiaoCond.MainAttr("mastery", "3"), MiaoCond.Or(MiaoCond.MainAttr("mastery", "4"), MiaoCond.MainAttr("mastery", "5"))), listOf("(月)绽放"), false, mapOf("mastery" to 100), false)
        ),
        "班尼特" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 100, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "琳妮特" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "琴" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "瑶瑶" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "瓦雷莎" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, "==", 6.0), listOf("满命"), false, mapOf("recharge" to 0), false)
        ),
        "甘雨" to listOf(
            Branch(MiaoCond.SetAbbr("冰套4"), listOf("永冻"), false, mapOf("mastery" to 0, "recharge" to 55), false)
        ),
        "申鹤" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false),
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">", 0.0), listOf("高命"), false, mapOf("recharge" to 75), false)
        ),
        "白术" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, "==", 6.0), listOf("满命"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 35), false)
        ),
        "砂糖" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 75), false)
        ),
        "神里绫华" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, ">", 120.0), listOf("精通"), false, mapOf("mastery" to 75), true)
        ),
        "米卡" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "phy" to 100, "dmg" to 100, "recharge" to 55), false)
        ),
        "米提亚" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 1.0), listOf("高命"), false, mapOf("recharge" to 40), false)
        ),
        "绮良良" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("战斗"), false, mapOf("hp" to 50, "atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 30), false)
        ),
        "罗莎莉亚" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 255.0), listOf("输出"), false, mapOf("atk" to 75, "cdmg" to 100, "dmg" to 100, "phy" to 80, "recharge" to 30), false)
        ),
        "茜特菈莉" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CONS, ">=", 4.0), listOf("高命"), false, mapOf("recharge" to 75), false),
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("战斗"), false, mapOf("atk" to 80, "cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "莫娜" to listOf(
            Branch(MiaoCond.Weapon("西风秘典", false), listOf("西风"), false, mapOf("atk" to 0, "mastery" to 0, "cpct" to 100, "cdmg" to 0, "recharge" to 100, "dmg" to 0), false),
            Branch(MiaoCond.Weapon("讨龙英杰谭", false), listOf("讨龙"), false, mapOf("atk" to 0, "mastery" to 0, "cpct" to 0, "cdmg" to 0, "recharge" to 100, "dmg" to 0), false)
        ),
        "莱依拉" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 35), false)
        ),
        "莱欧斯利" to listOf(
            Branch(MiaoCond.SetAbbr("影中沉凝的幻灭4"), listOf("星超导"), false, mapOf("atk" to 100, "mastery" to 100, "dmg" to 0), false)
        ),
        "菈乌玛" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("战斗"), false, mapOf("atk" to 50, "cpct" to 100, "cdmg" to 100), false)
        ),
        "蓝砚" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "mastery" to 80, "dmg" to 100), false)
        ),
        "行秋" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, ">", 120.0), listOf("蒸发"), false, mapOf("mastery" to 75), false)
        ),
        "赛诺" to listOf(
            Branch(MiaoCond.SetAbbr("影中沉凝的幻灭4"), listOf("星超导", "专武"), false, mapOf("mastery" to 100, "dmg" to 0, "recharge" to 40, "atk" to 50), false),
            Branch(MiaoCond.Weapon("赤沙之杖", false), listOf("专武"), false, mapOf("atk" to 50), false)
        ),
        "迪奥娜" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "mastery" to 85, "recharge" to 90), false)
        ),
        "那维莱特" to listOf(
            Branch(MiaoCond.Weapon("万世流涌大典", false), listOf("专武"), false, mapOf("recharge" to 40), false)
        ),
        "阿罗夏" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "dmg" to 100), false)
        ),
        "阿蕾奇诺" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, "<", 50.0), listOf("纯火"), false, mapOf("atk" to 85, "mastery" to 0), false)
        ),
        "雅珂达" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.CRIT, ">=", 240.0), listOf("输出"), false, mapOf("cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100), false)
        ),
        "雷电将军" to listOf(
            Branch(MiaoCond.Cmp(MiaoField.MASTERY, ">", 500.0), listOf("精通"), false, mapOf("atk" to 50, "cpct" to 50, "cdmg" to 50, "mastery" to 100, "dmg" to 50, "recharge" to 50), false)
        ),
    )

    /**
     * 与 ArtisMarkCfg.getCharArtisCfg 等价：先跑角色自定义 artis.js 规则，
     * 没有规则的直接用 usefulAttr；返回的权重表交给 MiaoScore.getCfg 算 mark / fixWeight。
     */
    fun weights(name: String, ctx: MiaoCtx, useful: Map<String, Int>, def: Map<String, Int>): MiaoRuleResult {
        val key = MiaoNames.ruleName(name)
        val special = special(key, ctx, useful, def)
        if (special != null) return special
        val base = useful.ifEmpty { def }
        val branches = RULES[key] ?: return MiaoRuleResult(base, null)
        val w = HashMap(base)
        val titles = ArrayList<String>()
        for (b in branches) {
            if (!b.cond.eval(ctx)) continue
            if (b.reset) titles.clear()
            titles.addAll(b.titles)
            w.putAll(b.overrides)
            if (b.stop) break
        }
        return if (titles.isEmpty()) MiaoRuleResult(base, null)
        else MiaoRuleResult(w, title(name, titles))
    }

    /** 9 个写法特殊的 artis.js：switch / rule(title, weights) / 局部变量累加 / title 重置 */
    private fun special(name: String, c: MiaoCtx, useful: Map<String, Int>, def: Map<String, Int>): MiaoRuleResult? {
        val base = useful.ifEmpty { def }
        return when (name) {
            "旅行者" -> when (c.elem) {
                "anemo" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "def" to 0, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "phy" to 0, "recharge" to 55, "heal" to 0), "风主")
                "geo" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "def" to 0, "cpct" to 100, "cdmg" to 100, "mastery" to 0, "dmg" to 100, "phy" to 0, "recharge" to 55, "heal" to 0), "岩主")
                "electro" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "def" to 0, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "phy" to 0, "recharge" to 75, "heal" to 0), "雷主")
                "dendro" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "def" to 0, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "phy" to 0, "recharge" to 55, "heal" to 0), "草主")
                "hydro" -> MiaoRuleResult(W("hp" to 75, "atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 55), "水主")
                "pyro" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 55), "火主")
                "cryo" -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 0, "recharge" to 55), "冰主")
                else -> MiaoRuleResult(W("hp" to 0, "atk" to 75, "cpct" to 100, "cdmg" to 100, "mastery" to 75, "dmg" to 100, "recharge" to 55), "旅行者")
            }
            "迪希雅" -> {
                val blood = c.mainKeys.isNotEmpty() &&
                    listOf(3, 4, 5).all { c.mainKeys[it] == "hp" } &&
                    c.hp > 40000 && c.critScore < 100
                if (blood) MiaoRuleResult(W("hp" to 100, "atk" to 30, "cpct" to 41, "cdmg" to 41, "recharge" to 30), "迪希雅-血牛")
                else MiaoRuleResult(W("hp" to 75, "atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "phy" to 0, "recharge" to 75), null)
            }
            "神里绫人" -> if (c.mastery > 120)
                MiaoRuleResult(W("hp" to 45, "atk" to 60, "cpct" to 100, "cdmg" to 100, "mastery" to 60, "dmg" to 100, "recharge" to 30), "绫人-精通")
            else MiaoRuleResult(W("hp" to 50, "atk" to 75, "cpct" to 100, "cdmg" to 100, "dmg" to 100, "recharge" to 30), null)
            "钟离" -> {
                val w = HashMap(base); val t = ArrayList<String>()
                if (c.weaponName == "西风长枪") { t.add("西风"); w["cpct"] = 100 }
                if (c.critScore > 240) {
                    w["hp"] = 80; w["atk"] = 75; w["cpct"] = 100; w["cdmg"] = 100
                    w["dmg"] = 100; w["recharge"] = 30
                    if (c.mastery > 100) { t.add("月共鸣"); w["mastery"] = 100 }
                    t.add("武神")
                }
                if (t.isNotEmpty()) MiaoRuleResult(w, "钟离-${t.joinToString("")}")
                else MiaoRuleResult(base, null)
            }
            "芭芭拉" -> {
                val w = HashMap(base)
                if (c.critScore >= 240) {
                    w["hp"] = 50; w["atk"] = 75; w["cpct"] = 100; w["cdmg"] = 100
                    w["mastery"] = 75; w["dmg"] = 100; w["recharge"] = 30; w["heal"] = 50
                    return MiaoRuleResult(w, "芭芭拉-暴力")
                }
                MiaoRuleResult(base, null)
            }
            "芙宁娜" -> {
                val w = HashMap(base); val t = ArrayList<String>()
                if (c.cons >= 4) {
                    t.add("高命"); w["recharge"] = 75
                    if (c.cons == 6) w["mastery"] = 45
                }
                fun pure(wn: String, label: String, hp: Int, def: Int, cpct: Int) {
                    if (c.weaponName != wn || c.recharge < 220) return
                    t.clear(); t.add(label)
                    w["hp"] = hp; w["def"] = def; w["mastery"] = 0; w["cpct"] = cpct
                    w["cdmg"] = 0; w["recharge"] = 100; w["dmg"] = 0
                }
                if (c.weaponName == "西风剑" && c.recharge >= 250) {
                    t.clear(); t.add("西风纯辅")
                    w["hp"] = 0; w["mastery"] = 0; w["cpct"] = 100; w["cdmg"] = 0
                    w["recharge"] = 100; w["dmg"] = 0
                }
                pure("苍古自由之誓", "苍古纯辅", 0, 0, 0)
                pure("圣显之钥", "板砖纯辅", 100, 0, 0)
                pure("岩峰巡歌", "岩峰纯辅", 0, 100, 0)
                if (t.isNotEmpty()) MiaoRuleResult(w, title(name, t)) else MiaoRuleResult(base, null)
            }
            "诺艾尔" -> {
                val w = HashMap(base); val t = ArrayList<String>()
                if (c.critScore >= 240) {
                    t.add("输出")
                    w["atk"] = 50; w["cpct"] = 100; w["cdmg"] = 100
                    w["dmg"] = 100; w["recharge"] = 70
                    val noDmgCup = c.mainKeys.isEmpty() || c.mainKeys[4] != "dmg" &&
                        (c.mainKeys[4] == null || c.mainKeys[4] !in MiaoScore.ELEM_KEYS.keys)
                    if (noDmgCup && c.mastery > 80) {
                        t.clear(); t.add("月结晶")
                        w["atk"] = 30; w["dmg"] = 0; w["mastery"] = 100
                    }
                }
                if (t.isNotEmpty()) MiaoRuleResult(w, title(name, t)) else MiaoRuleResult(base, null)
            }
            "哥伦比娅" -> {
                val w = HashMap(base); var rc = base["recharge"] ?: 0; val t = ArrayList<String>()
                if (c.weaponName == "帷间夜曲") { t.add("专武"); rc -= 15 }
                if (c.cons >= 4) { t.add("高命"); rc -= 15 }
                if (t.isNotEmpty()) { w["recharge"] = rc; MiaoRuleResult(w, title(name, t)) }
                else MiaoRuleResult(base, null)
            }
            "娜维娅" -> {
                val w = HashMap(base); var rc = base["recharge"] ?: 0; val t = ArrayList<String>()
                if (c.cons >= 1) { t.add("高命"); rc -= 10; if (c.cons == 6) w["atk"] = 100 }
                if (t.isNotEmpty()) { w["recharge"] = rc; MiaoRuleResult(w, title(name, t)) }
                else MiaoRuleResult(base, null)
            }
            "菲林斯" -> {
                val w = HashMap(base); var rc = base["recharge"] ?: 0
                if (c.weaponName == "血染荒城") {
                    rc -= 5; w["recharge"] = rc
                    return MiaoRuleResult(w, title(name, listOf("专武")))
                }
                MiaoRuleResult(base, null)
            }
            "闲云" -> {
                val w = HashMap(base); var rc = base["recharge"] ?: 0; val t = ArrayList<String>()
                if (c.weaponName == "鹤鸣余音") rc -= 30
                if (c.cons > 0) rc -= 30
                if (rc != (base["recharge"] ?: 0)) { t.add("高配"); w["recharge"] = rc }
                if (c.cons == 6) {
                    t.add("战斗"); w["cpct"] = 100; w["cdmg"] = 100
                    w["dmg"] = 100; w["heal"] = 95
                }
                if (t.isNotEmpty()) MiaoRuleResult(w, title(name, t)) else MiaoRuleResult(base, null)
            }
            else -> null
        }
    }
}

