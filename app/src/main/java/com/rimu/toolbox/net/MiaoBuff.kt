package com.rimu.toolbox.net

/**
 * 0.2.38：miao-plugin `character/<角色>/calc.js` 的 `buffs` 数据化移植。
 *
 * 上游 buff 形态：`{ cons, check, sort, title, data: { dmg: 20, qCpct: ({params}) => ... } }`。
 * 这里把 data 里的 JS 表达式编译成 [BExpr] AST（四则 / Math.min/max / 三元 /
 * calc(attr.X) / params 条件 / 命座门槛），运行时用展柜面板 + 天赋等级 + 命座求值，
 * 由 [MiaoBuff.bonus] 汇总成 [BuffBonus] 喂给 [MiaoDmg.calc]。
 *
 * 共 117 个角色 / 444 条 buff。如实说明：`talent.X[...]` 依赖完整 talentData 表、
 * `params.xxx` 自定义开关 App 无对应 UI，这两类编译为 0（保守不计）；
 * 3 条含 Math.floor / 多行 return 的复杂表达式同样回落 0。
 */
internal data class BCtx(
    /** 用户可改的基础数值：hp/atk/def/mastery/recharge/dmg/... */
    val attrs: Map<String, Double>,
    /** 当前技能分类 a/a2/a3/e/q/fy */
    val cat: String,
    val cons: Int,
    /** 0.2.39：装备 buff 上下文 */
    val refine: Int = 1,
    val element: String = "",
    val charName: String = "",
    val weapon: String? = null,
    /** 套装简写 → 件数 */
    val sets: Map<String, Int> = emptyMap(),
)

internal sealed interface BExpr {
    fun eval(c: BCtx): Double
    data class Const(val v: Double) : BExpr {
        override fun eval(c: BCtx) = v
    }
    /** 读面板属性（calc(attr.X) 或 attr.X.base） */
    data class Attr(val key: String) : BExpr {
        override fun eval(c: BCtx) = c.attrs[key] ?: 0.0
    }
    /** 技能分类命中（params.q / params.a2 这类条件） */
    data class Cat(val cat: String) : BExpr {
        override fun eval(c: BCtx) = if (c.cat == cat) 1.0 else 0.0
    }
    data class ConsAtLeast(val n: Int) : BExpr {
        override fun eval(c: BCtx) = if (c.cons >= n) 1.0 else 0.0
    }
    /** 武器精炼档位数值（vals[0]=精1 ... vals[4]=精5） */
    data class Refine(val values: DoubleArray) : BExpr {
        override fun eval(c: BCtx) = values[(c.refine - 1).coerceIn(0, values.size - 1)]
    }
    data class Cond(val cond: BExpr, val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = if (cond.eval(c) > 0.0) a.eval(c) else b.eval(c)
    }
    data class Add(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = a.eval(c) + b.eval(c)
    }
    data class Sub(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = a.eval(c) - b.eval(c)
    }
    data class Mul(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = a.eval(c) * b.eval(c)
    }
    data class Div(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = if (b.eval(c) == 0.0) 0.0 else a.eval(c) / b.eval(c)
    }
    data class Min(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = kotlin.math.min(a.eval(c), b.eval(c))
    }
    data class Max(val a: BExpr, val b: BExpr) : BExpr {
        override fun eval(c: BCtx) = kotlin.math.max(a.eval(c), b.eval(c))
    }
}

/** 单条 buff：命座门槛 cons、生效条件 check、data 里的各键值表达式 */
internal data class BuffDef(
    val cons: Int,
    val check: BExpr?,
    val sort: Int,
    val data: Map<String, BExpr>,
    val title: String,
)

/** 汇总后的加成，单位与 MiaoDmg.calc 的参数一致（百分比字段是「百分数」） */
internal data class BuffBonus(
    val dmg: Double = 0.0,
    val cpct: Double = 0.0,
    val cdmg: Double = 0.0,
    val kx: Double = 0.0,
    val enemyDef: Double = 0.0,
    val ignore: Double = 0.0,
    val atkPct: Double = 0.0,
    val atkPlus: Double = 0.0,
    val mastery: Double = 0.0,
    val mvpPct: Double = 0.0,
    val plus: Double = 0.0,
    val multi: Double = 0.0,
    val elevated: Double = 0.0,
    /** 0.2.41：治疗加成 / 受治疗加成（百分数）与固定治疗量，供 dmgFn.heal 使用 */
    val heal: Double = 0.0,
    val healInc: Double = 0.0,
    val healNum: Double = 0.0,
    /** 装备 buff 生效明细（武器名 / 套装件数），用于 UI 明示 */
    val equipTitles: List<String> = emptyList(),
    /** 反应系数加成：vaporize/melt/aggravate/... -> 百分数 */
    val reactionBonus: Map<String, Double> = emptyMap(),
    val titles: List<String> = emptyList(),
)

internal object MiaoBuff {

    private val MAP: Map<String, List<BuffDef>> = mapOf(

        "七七" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 1, mapOf("stellarConduct" to BExpr.Const(50.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(50.0)), ""),
        ),
        "丝柯克" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("qPct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(22.0), BExpr.Const(12.0))), ""),
            BuffDef(0, null, 1, mapOf("aDmg" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 1, mapOf("aMulti" to BExpr.Const(70.0), "qMulti" to BExpr.Const(60.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 1, mapOf("atkPct" to BExpr.Const(70.0)), ""),
            BuffDef(4, null, 1, mapOf("atkPct" to BExpr.Const(40.0)), ""),
        ),
        "丽莎" to listOf(
            BuffDef(0, null, 1, mapOf("enemyDef" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
        ),
        "久岐忍" to listOf(
            BuffDef(0, null, 1, mapOf("heal" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 9, mapOf("healNum" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.75)), "ePlus" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.25))), ""),
        ),
        "九条裟罗" to listOf(
            BuffDef(0, null, 1, mapOf("atkPlus" to BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("atk")), BExpr.Const(100.0))), ""),
            BuffDef(6, null, 1, mapOf("cdmg" to BExpr.Const(60.0)), ""),
        ),
        "云堇" to listOf(
            BuffDef(0, null, 9, mapOf("_q" to BExpr.Const(0.0)), ""),
        ),
        "五郎" to listOf(
            BuffDef(0, null, 1, mapOf("defPlus" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(1.0)), "dmg" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Mul(BExpr.Const(1.56), BExpr.Attr("def")), "qPlus" to BExpr.Mul(BExpr.Const(0.156), BExpr.Attr("def"))), ""),
            BuffDef(0, null, 1, mapOf("defPct" to BExpr.Const(25.0)), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(40.0)), ""),
        ),
        "伊安珊" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPct" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(25.0)), ""),
        ),
        "伊法" to listOf(
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Const(100.0)), ""),
        ),
        "伊涅芙" to listOf(
            BuffDef(0, null, 9, mapOf("mastery" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(6.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 9, mapOf("lunarCharged" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(2.5)), BExpr.Const(50.0))), ""),
        ),
        "优菈" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("kx" to BExpr.Const(0.0)), ""),
            BuffDef(1, null, 1, mapOf("phy" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(30.0), BExpr.Const(0.0))), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(25.0)), ""),
        ),
        "克洛琳德" to listOf(
            BuffDef(0, null, 1, mapOf("aPlus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(30.0), BExpr.Cond(BExpr.Const(20.0), BExpr.Const(2700.0), BExpr.Const(1800.0))), "qPlus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(30.0), BExpr.Cond(BExpr.Const(20.0), BExpr.Const(2700.0), BExpr.Const(1800.0)))), ""),
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Mul(BExpr.Const(10.0), BExpr.Const(2.0))), ""),
            BuffDef(4, null, 1, mapOf("buffCount" to BExpr.Min(BExpr.Mul(BExpr.Const(0.0), BExpr.Add(BExpr.Const(0.0), BExpr.Const(0.0))), BExpr.Const(200.0)), "qDmg" to BExpr.Min(BExpr.Mul(BExpr.Mul(BExpr.Const(0.0), BExpr.Add(BExpr.Const(0.0), BExpr.Const(0.0))), BExpr.Const(2.0)), BExpr.Const(200.0))), ""),
            BuffDef(6, null, 1, mapOf("cpct" to BExpr.Const(10.0), "cdmg" to BExpr.Const(70.0)), ""),
        ),
        "八重神子" to listOf(
            BuffDef(0, null, 9, mapOf("eDmg" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.15))), ""),
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Const(50.0), "stellarConduct" to BExpr.Const(50.0)), ""),
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Const(200.0)), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(4, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Const(100.0)), ""),
            BuffDef(6, null, 1, mapOf("eDef" to BExpr.Const(60.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("cdmg" to BExpr.Const(200.0)), ""),
        ),
        "兹白" to listOf(
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fyplus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(60.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 1, mapOf("mastery" to BExpr.Const(60.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("def"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(1, BExpr.ConsAtLeast(1), 1, mapOf("lunarCrystallize" to BExpr.Const(220.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 9, mapOf("_fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(550.0), BExpr.Const(0.0)), "fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(550.0)), BExpr.Const(100.0)), BExpr.Const(0.0))), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("elevated" to BExpr.Mul(BExpr.Const(1.6), BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(100.0)))), ""),
        ),
        "凝光" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(12.0)), ""),
        ),
        "刻晴" to listOf(
            BuffDef(0, null, 1, mapOf("qCpct" to BExpr.Const(15.0)), ""),
            BuffDef(4, null, 1, mapOf("atkPct" to BExpr.Const(25.0)), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(24.0)), ""),
        ),
        "北斗" to listOf(
            BuffDef(6, null, 1, mapOf("kx" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
        ),
        "千织" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(235.0)), BExpr.Const(100.0))), ""),
        ),
        "卡维" to listOf(
            BuffDef(0, null, 1, mapOf("bloom" to BExpr.Const(0.0)), ""),
            BuffDef(4, null, 1, mapOf("bloom" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(60.0), BExpr.Const(0.0))), ""),
        ),
        "卡齐娜" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(20.0)), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(20.0)), BExpr.Const(100.0))), ""),
            BuffDef(4, null, 1, mapOf("defPct" to BExpr.Const(20.0)), ""),
        ),
        "可莉" to listOf(
            BuffDef(0, null, 1, mapOf("a2Dmg" to BExpr.Const(50.0)), ""),
            BuffDef(0, null, 1, mapOf("a2Multi" to BExpr.Const(50.0)), ""),
            BuffDef(1, null, 1, mapOf("atkPct" to BExpr.Const(60.0)), ""),
            BuffDef(2, null, 1, mapOf("enemyDef" to BExpr.Const(23.0)), ""),
            BuffDef(4, BExpr.ConsAtLeast(4), 1, mapOf("dmg" to BExpr.Const(100.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("dmg" to BExpr.Const(50.0)), ""),
        ),
        "哥伦比娅" to listOf(
            BuffDef(0, BExpr.Cat("q"), 1, mapOf("lunarBloom" to BExpr.Const(0.0), "lunarCharged" to BExpr.Const(0.0), "lunarCrystallize" to BExpr.Const(0.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("cpct" to BExpr.Mul(BExpr.Const(5.0), BExpr.Const(3.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(0.2)), BExpr.Const(7.0))), ""),
            BuffDef(1, null, 1, mapOf("elevated" to BExpr.Const(1.5)), ""),
            BuffDef(2, null, 1, mapOf("elevated" to BExpr.Const(7.0), "hpPct" to BExpr.Const(40.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 9, mapOf("mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.35)), BExpr.Const(100.0)), BExpr.Const(0.0))), ""),
            BuffDef(3, null, 1, mapOf("elevated" to BExpr.Const(1.5)), ""),
            BuffDef(4, null, 1, mapOf("elevated" to BExpr.Const(1.5)), ""),
            BuffDef(4, BExpr.Const(0.0), 1, mapOf("fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(12.5), BExpr.Const(2.5))), ""),
            BuffDef(5, null, 1, mapOf("elevated" to BExpr.Const(1.5)), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(7.0), "cdmg" to BExpr.Const(80.0)), ""),
        ),
        "嘉明" to listOf(
            BuffDef(0, null, 1, mapOf("heal" to BExpr.Const(20.0), "a3Dmg" to BExpr.Const(20.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 1, mapOf("a3Cpct" to BExpr.Const(20.0), "a3Cdmg" to BExpr.Const(40.0)), ""),
        ),
        "坎蒂丝" to listOf(
            BuffDef(2, null, 1, mapOf("hpPct" to BExpr.Const(20.0)), ""),
            BuffDef(0, null, 9, mapOf("_a" to BExpr.Const(0.0)), ""),
        ),
        "埃洛伊" to listOf(
            BuffDef(0, null, 1, mapOf("aDmg" to BExpr.Const(0.0)), ""),
        ),
        "基尼奇" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("ePlus" to BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(320.0)), BExpr.Const(100.0)), BExpr.Const(2.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("eCdmg" to BExpr.Const(100.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(30.0), "eDmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(100.0), BExpr.Const(0.0))), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(70.0)), ""),
        ),
        "塔利雅" to listOf(
            BuffDef(2, null, 1, mapOf("shield" to BExpr.Const(25.0)), ""),
        ),
        "夏沃蕾" to listOf(
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(40.0)), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Min(BExpr.Const(40.0), BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)))), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(60.0)), ""),
        ),
        "夏洛蒂" to listOf(
            BuffDef(0, null, 1, mapOf("heal" to BExpr.Const(5.0), "dmg" to BExpr.Const(10.0)), ""),
            BuffDef(2, null, 1, mapOf("atk" to BExpr.Const(30.0)), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(10.0)), ""),
        ),
        "多莉" to listOf(
            BuffDef(4, null, 1, mapOf("healInc" to BExpr.Const(50.0)), ""),
        ),
        "夜兰" to listOf(
            BuffDef(0, null, 1, mapOf("hpPct" to BExpr.Const(30.0)), ""),
            BuffDef(4, null, 1, mapOf("hpPct" to BExpr.Const(40.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(50.0), BExpr.Const(0.0))), ""),
        ),
        "奈芙尔" to listOf(
            BuffDef(0, null, 1, mapOf("buff" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(5.0), BExpr.Const(3.0)), "mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(5.0), BExpr.Cond(BExpr.Const(3.0), BExpr.Const(100.0), BExpr.Const(0.0)))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.0175)), BExpr.Const(14.0))), ""),
            BuffDef(0, null, 1, mapOf("qDmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(5.0), BExpr.Const(3.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(1.4), BExpr.Const(1.24))), ""),
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(100.0), BExpr.Const(0.0))), ""),
            BuffDef(4, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("elevated" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
        ),
        "奥黛塔" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, BExpr.Cat("q"), 1, mapOf("stellarConduct" to BExpr.Const(0.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("stellarConduct" to BExpr.Cond(BExpr.ConsAtLeast(1), BExpr.Const(6.0), BExpr.Const(4.0))), ""),
            BuffDef(0, null, 9, mapOf("multi" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Max(BExpr.Mul(BExpr.Const(-1.0), BExpr.Attr("atk")), BExpr.Const(0.0)), BExpr.Const(100.0)), BExpr.Const(1.5)), BExpr.Const(30.0))), ""),
            BuffDef(0, null, 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("atkPct" to BExpr.Mul(BExpr.Const(7.0), BExpr.Const(6.0))), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("stellarConduct" to BExpr.Mul(BExpr.Const(6.0), BExpr.Const(15.0)), "atkPct" to BExpr.Mul(BExpr.Const(7.0), BExpr.Const(6.0))), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(20.0)), ""),
        ),
        "妮露" to listOf(
            BuffDef(0, null, 1, mapOf("mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(100.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 9, mapOf("bloom" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(0.0), BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Const(-1.0), BExpr.Attr("hp")), BExpr.Const(1000.0)), BExpr.Const(9.0)))), ""),
            BuffDef(1, null, 1, mapOf("eDmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(65.0), BExpr.Const(0.0))), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(35.0)), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(50.0)), ""),
            BuffDef(6, null, 9, mapOf("cpct" to BExpr.Min(BExpr.Const(30.0), BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(0.6))), "cdmg" to BExpr.Min(BExpr.Const(60.0), BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(1.2)))), ""),
        ),
        "娜维娅" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("_count" to BExpr.Const(0.0), "eDmg" to BExpr.Mul(BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0)), BExpr.Const(15.0))), ""),
            BuffDef(0, null, 1, mapOf("aDmg" to BExpr.Const(40.0), "a2Dmg" to BExpr.Const(40.0), "a3Dmg" to BExpr.Const(40.0)), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(40.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("eCpct" to BExpr.Min(BExpr.Const(36.0), BExpr.Mul(BExpr.Const(0.0), BExpr.Const(12.0)))), ""),
            BuffDef(4, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("_count" to BExpr.Const(0.0), "eCdmg" to BExpr.Min(BExpr.Const(135.0), BExpr.Mul(BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0)), BExpr.Const(45.0)))), ""),
        ),
        "安柏" to listOf(
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 1, mapOf("qCpct" to BExpr.Const(10.0)), ""),
            BuffDef(2, null, 1, mapOf("eDmg" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(200.0), BExpr.Const(0.0))), ""),
        ),
        "宵宫" to listOf(
            BuffDef(0, null, 1, mapOf("aMulti" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Mul(BExpr.Const(0.0), BExpr.Const(2.0)), BExpr.Const(20.0))), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
        ),
        "尼可" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPlus" to BExpr.Min(BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("atk")), BExpr.Const(100.0)), BExpr.Const(0.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPlus" to BExpr.Const(300.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPlus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(300.0), BExpr.Const(0.0)), "kx" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
            BuffDef(4, null, 1, mapOf("aPlus" to BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(70.0)), "a2Plus" to BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(70.0)), "a3Plus" to BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(70.0)), "ePlus" to BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(70.0)), "qPlus" to BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(70.0))), ""),
            BuffDef(6, null, 1, mapOf("ignore" to BExpr.Const(40.0)), ""),
        ),
        "布伦妮" to listOf(
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(90.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(40.0)), ""),
            BuffDef(6, null, 1, mapOf("atkPlus" to BExpr.Const(350.0)), ""),
        ),
        "希格雯" to listOf(
            BuffDef(0, null, 1, mapOf("eDmg" to BExpr.Mul(BExpr.Const(5.0), BExpr.Const(2.0))), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(8.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(35.0)), ""),
            BuffDef(6, null, 9, mapOf("qCpct" to BExpr.Min(BExpr.Const(20.0), BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(0.4))), "qCdmg" to BExpr.Min(BExpr.Const(110.0), BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(2.2)))), ""),
        ),
        "希诺宁" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("kx" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 1, mapOf("aDmg" to BExpr.Const(30.0), "a3Dmg" to BExpr.Const(30.0)), ""),
            BuffDef(0, null, 1, mapOf("defPct" to BExpr.Const(20.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("kx" to BExpr.Const(0.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(50.0)), ""),
            BuffDef(4, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(65.0)), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(65.0)), BExpr.Const(100.0)), "a3Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(65.0)), BExpr.Const(100.0))), ""),
            BuffDef(6, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(300.0)), BExpr.Const(100.0)), "a3Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(300.0)), BExpr.Const(100.0))), ""),
        ),
        "恰斯卡" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("a2Dmg" to BExpr.Const(65.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("a2Cdmg" to BExpr.Const(120.0)), ""),
        ),
        "托马" to listOf(
            BuffDef(0, null, 1, mapOf("shieldPlus" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 9, mapOf("qPlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.022))), ""),
        ),
        "提纳里" to listOf(
            BuffDef(0, null, 1, mapOf("mastery" to BExpr.Const(50.0)), ""),
            BuffDef(0, null, 9, mapOf("a2Dmg" to BExpr.Min(BExpr.Const(60.0), BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.06))), "qDmg" to BExpr.Min(BExpr.Const(60.0), BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.06)))), ""),
            BuffDef(1, null, 1, mapOf("a2Cpct" to BExpr.Const(15.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(120.0), BExpr.Const(0.0))), ""),
        ),
        "旅行者" to listOf(
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Add(BExpr.Const(6.0), BExpr.Const(9.0))), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 1, mapOf("aCdmg" to BExpr.Const(40.0), "a2Cdmg" to BExpr.Const(40.0), "a3Cdmg" to BExpr.Const(40.0)), ""),
        ),
        "早柚" to listOf(
            BuffDef(6, null, 9, mapOf("qPct" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.002)), BExpr.Const(400.0)), "_heal" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(3.0)), BExpr.Const(6000.0))), ""),
        ),
        "杜林" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("kx" to BExpr.Mul(BExpr.Const(20.0), BExpr.Const(1.75))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("vaporize" to BExpr.Mul(BExpr.Const(40.0), BExpr.Const(1.75)), "melt" to BExpr.Mul(BExpr.Const(40.0), BExpr.Const(1.75))), ""),
            BuffDef(0, null, 9, mapOf("multi" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(3.0)), BExpr.Const(75.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("qPct" to BExpr.Const(150.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(50.0)), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(40.0)), ""),
            BuffDef(6, null, 1, mapOf("qIgnore" to BExpr.Const(30.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("enemyDef" to BExpr.Const(30.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("qIgnore" to BExpr.Const(40.0)), ""),
        ),
        "林尼" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(100.0)), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(25.0)), ""),
            BuffDef(2, null, 1, mapOf("cdmg" to BExpr.Const(60.0)), ""),
            BuffDef(4, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.Cat("a2"), 9, mapOf("a2Plus" to BExpr.Mul(BExpr.Mul(BExpr.Div(BExpr.Const(0.0), BExpr.Const(100.0)), BExpr.Attr("atk")), BExpr.Const(0.8))), ""),
        ),
        "枫原万叶" to listOf(
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Const(200.0)), ""),
        ),
        "桑多涅" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(0, null, 9, mapOf("mastery" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(8.0)), BExpr.Const(160.0))), ""),
            BuffDef(1, null, 1, mapOf("stellarConduct" to BExpr.Const(30.0)), ""),
            BuffDef(2, BExpr.Cat("a2"), 1, mapOf("cdmg" to BExpr.Add(BExpr.Const(40.0), BExpr.Mul(BExpr.Const(20.0), BExpr.Const(3.0)))), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(20.0)), ""),
        ),
        "梦见月瑞希" to listOf(
            BuffDef(1, BExpr.Const(0.0), 9, mapOf("fyplus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(1100.0)), BExpr.Const(100.0))), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("cpct" to BExpr.Const(10.0), "cdmg" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 9, mapOf("cpct" to BExpr.Min(BExpr.Mul(BExpr.Max(BExpr.Mul(BExpr.Const(-1.0), BExpr.Attr("mastery")), BExpr.Const(0.0)), BExpr.Const(0.04)), BExpr.Const(20.0)), "cdmg" to BExpr.Min(BExpr.Mul(BExpr.Max(BExpr.Mul(BExpr.Const(-1.0), BExpr.Attr("mastery")), BExpr.Const(0.0)), BExpr.Const(0.16)), BExpr.Const(80.0))), ""),
            BuffDef(0, null, 1, mapOf("mastery" to BExpr.Add(BExpr.Const(100.0), BExpr.Div(BExpr.Mul(BExpr.Const(100.0), BExpr.Const(0.1)), BExpr.Const(0.0)))), ""),
            BuffDef(0, null, 1, mapOf("masteryPct" to BExpr.Const(10.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(1000.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 9, mapOf("swirl" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.0)), BExpr.Const(100.0)), "stellarSwirl" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.0)), BExpr.Const(100.0))), ""),
        ),
        "欧洛伦" to listOf(
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Const(50.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(40.0)), ""),
            BuffDef(6, null, 1, mapOf("atkPct" to BExpr.Const(30.0)), ""),
        ),
        "沃雅妮莎" to listOf(
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(0.0)), ""),
            BuffDef(0, BExpr.Cat("q"), 1, mapOf("dmg" to BExpr.Const(0.0)), ""),
            BuffDef(4, BExpr.ConsAtLeast(4), 1, mapOf("hpPct" to BExpr.Const(60.0)), ""),
            BuffDef(6, null, 1, mapOf("cdmg" to BExpr.Const(50.0), "dmg" to BExpr.Const(60.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("hpPct" to BExpr.Const(25.0)), ""),
        ),
        "法尔伽" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("multi" to BExpr.Const(120.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(7.5), BExpr.Const(4.0))), ""),
            BuffDef(0, null, 9, mapOf("dmg" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(1000.0)), BExpr.Const(10.0)), BExpr.Const(25.0))), ""),
            BuffDef(1, BExpr.ConsAtLeast(1), 1, mapOf("multi" to BExpr.Const(200.0)), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("cdmg" to BExpr.Mul(BExpr.Const(20.0), BExpr.Const(4.0))), ""),
        ),
        "洛恩" to listOf(
            BuffDef(0, null, 1, mapOf("buff" to BExpr.Const(0.0), "_eDmg" to BExpr.Add(BExpr.Const(100.0), BExpr.Mul(BExpr.Const(0.4), BExpr.Const(0.0))), "_qDmg" to BExpr.Add(BExpr.Const(100.0), BExpr.Mul(BExpr.Const(0.4), BExpr.Const(0.0)))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPct" to BExpr.Const(15.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("aDmg" to BExpr.Const(40.0), "a2Dmg" to BExpr.Const(40.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("eCdmg" to BExpr.Const(175.0), "qCdmg" to BExpr.Const(175.0)), ""),
        ),
        "流浪者" to listOf(
            BuffDef(0, null, 1, mapOf("aMulti" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0)), "a2Multi" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(30.0), BExpr.Const(0.0)), "cpct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(20.0), BExpr.Const(0.0))), ""),
            BuffDef(2, null, 1, mapOf("qDmg" to BExpr.Const(200.0)), ""),
        ),
        "温迪" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("aMulti" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0)), "_aMulti" to BExpr.Const(0.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(24.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 1, mapOf("eMulti" to BExpr.Const(200.0), "_eMulti" to BExpr.Const(300.0)), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Const(25.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("kx" to BExpr.Const(20.0), "cdmg" to BExpr.Const(100.0)), ""),
        ),
        "烟绯" to listOf(
            BuffDef(6, null, 1, mapOf("a2Dmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(20.0), BExpr.Const(0.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("a2Dmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("a2Dmg" to BExpr.Const(0.0)), ""),
        ),
        "爱可菲" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(55.0)), ""),
            BuffDef(1, null, 1, mapOf("cdmg" to BExpr.Const(60.0)), ""),
        ),
        "爱诺" to listOf(
            BuffDef(0, null, 9, mapOf("qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(50.0)), BExpr.Const(100.0))), ""),
            BuffDef(1, null, 1, mapOf("mastery" to BExpr.Const(80.0)), ""),
            BuffDef(6, null, 1, mapOf("electroCharged" to BExpr.Const(35.0), "bloom" to BExpr.Const(35.0), "lunarCharged" to BExpr.Const(35.0), "lunarBloom" to BExpr.Const(35.0)), ""),
        ),
        "玛拉妮" to listOf(
            BuffDef(0, null, 9, mapOf("aPlus" to BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0)), BExpr.Const(3.0)), "_aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 9, mapOf("qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(45.0)), BExpr.Const(100.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(66.0)), BExpr.Const(100.0))), ""),
            BuffDef(4, null, 1, mapOf("qDmg" to BExpr.Const(75.0)), ""),
            BuffDef(0, null, 1, mapOf("hpPct" to BExpr.Const(20.0), "atkPct" to BExpr.Const(20.0), "defPct" to BExpr.Const(20.0)), ""),
        ),
        "玛薇卡" to listOf(
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("qPlus" to BExpr.Div(BExpr.Mul(BExpr.Mul(BExpr.Const(200.0), BExpr.Const(0.0)), BExpr.Attr("atk")), BExpr.Const(100.0)), "aPlus" to BExpr.Div(BExpr.Mul(BExpr.Mul(BExpr.Const(200.0), BExpr.Const(0.0)), BExpr.Attr("atk")), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Mul(BExpr.Const(200.0), BExpr.Const(0.0)), BExpr.Attr("atk")), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(30.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(40.0)), ""),
            BuffDef(1, null, 1, mapOf("atkPct" to BExpr.Const(40.0)), ""),
            BuffDef(2, null, 2, mapOf("atkBase" to BExpr.Const(200.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("enemyDef" to BExpr.Const(20.0)), ""),
            BuffDef(2, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(60.0)), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(90.0)), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(120.0)), BExpr.Const(100.0))), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Const(10.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("enemyDef" to BExpr.Const(20.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPlus" to BExpr.Const(1203.0), "atkPct" to BExpr.Add(BExpr.Const(25.0), BExpr.Const(20.0)), "dmg" to BExpr.Add(BExpr.Const(15.0), BExpr.Const(40.0)), "kx" to BExpr.Add(BExpr.Const(36.0), BExpr.Const(20.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPlus" to BExpr.Const(1203.0), "atkPct" to BExpr.Add(BExpr.Add(BExpr.Const(25.0), BExpr.Const(20.0)), BExpr.Const(45.0)), "dmg" to BExpr.Add(BExpr.Add(BExpr.Add(BExpr.Add(BExpr.Const(15.0), BExpr.Const(40.0)), BExpr.Const(51.2)), BExpr.Const(56.0)), BExpr.Const(60.0)), "kx" to BExpr.Add(BExpr.Add(BExpr.Const(45.0), BExpr.Const(20.0)), BExpr.Const(20.0)), "qPlus" to BExpr.Mul(BExpr.Const(1500.0), BExpr.Const(2.0)), "mastery" to BExpr.Add(BExpr.Const(250.0), BExpr.Const(120.0))), ""),
        ),
        "珊瑚宫心海" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(100.0)), "heal" to BExpr.Const(25.0)), ""),
            BuffDef(0, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Mul(BExpr.Attr("hp"), BExpr.Attr("heal")), BExpr.Const(0.15)), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Mul(BExpr.Attr("hp"), BExpr.Attr("heal")), BExpr.Const(0.15)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 9, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 9, mapOf("a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0))), ""),
            BuffDef(6, null, 6, mapOf("dmg" to BExpr.Const(40.0)), ""),
        ),
        "珐露珊" to listOf(
            BuffDef(6, null, 1, mapOf("cdmg" to BExpr.Const(40.0)), ""),
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(30.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 1, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(32.0)), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(32.0)), BExpr.Const(100.0)), "a3Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(32.0)), BExpr.Const(100.0)), "ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(32.0)), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(32.0)), BExpr.Const(100.0))), ""),
        ),
        "班尼特" to listOf(
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
        ),
        "琳妮特" to listOf(
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(20.0)), ""),
            BuffDef(0, null, 1, mapOf("qDmg" to BExpr.Const(15.0)), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
        ),
        "琴" to listOf(
            BuffDef(1, null, 1, mapOf("eDmg" to BExpr.Const(40.0)), ""),
            BuffDef(4, null, 1, mapOf("kx" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(40.0), BExpr.Const(0.0))), ""),
        ),
        "瑶瑶" to listOf(
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
            BuffDef(4, null, 5, mapOf("mastery" to BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.3)), BExpr.Const(100.0))), ""),
        ),
        "瓦列里" to listOf(
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("dmg" to BExpr.Const(100.0)), ""),
        ),
        "瓦雷莎" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("a3Pct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(50.0), BExpr.Const(180.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("a3Pct" to BExpr.Const(180.0)), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Mul(BExpr.Const(35.0), BExpr.Const(2.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("a3Pct" to BExpr.Const(180.0)), ""),
            BuffDef(4, BExpr.Const(0.0), 9, mapOf("a3Plus" to BExpr.Min(BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(500.0)), BExpr.Const(100.0)), BExpr.Const(20000.0))), ""),
            BuffDef(4, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Const(100.0)), ""),
            BuffDef(6, null, 1, mapOf("a3Cpct" to BExpr.Const(10.0), "qCpct" to BExpr.Const(10.0), "a3Cdmg" to BExpr.Const(100.0), "qCdmg" to BExpr.Const(100.0)), ""),
        ),
        "甘雨" to listOf(
            BuffDef(0, null, 1, mapOf("a2Cpct" to BExpr.Const(20.0)), ""),
            BuffDef(1, null, 1, mapOf("kx" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(0.0), BExpr.Const(15.0))), ""),
            BuffDef(4, null, 1, mapOf("dmg" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
        ),
        "申鹤" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 1, mapOf("eDmg" to BExpr.Const(15.0), "qDmg" to BExpr.Const(15.0), "aDmg" to BExpr.Const(15.0), "a2Dmg" to BExpr.Const(15.0), "a3Dmg" to BExpr.Const(15.0)), ""),
            BuffDef(2, null, 1, mapOf("cdmg" to BExpr.Const(15.0)), ""),
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("atk")), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("atk")), BExpr.Const(100.0))), ""),
        ),
        "白术" to listOf(
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Const(80.0)), ""),
            BuffDef(6, null, 9, mapOf("qPlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.08))), ""),
        ),
        "神里绫人" to listOf(
            BuffDef(2, null, 1, mapOf("hpPct" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(0.0), BExpr.Const(50.0))), ""),
            BuffDef(1, null, 1, mapOf("aDmg" to BExpr.Const(40.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("aPlus" to BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0)), BExpr.Const(4.0))), ""),
            BuffDef(2, null, 9, mapOf("aPlus" to BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.0)), BExpr.Const(100.0)), BExpr.Const(5.0))), ""),
        ),
        "神里绫华" to listOf(
            BuffDef(0, null, 1, mapOf("aDmg" to BExpr.Const(30.0), "a2Dmg" to BExpr.Const(30.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(18.0)), ""),
            BuffDef(4, null, 1, mapOf("qDef" to BExpr.Const(30.0)), ""),
            BuffDef(6, null, 1, mapOf("a2Dmg" to BExpr.Const(298.0)), ""),
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
        ),
        "米提亚" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(5.0), BExpr.Const(4.0))), ""),
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Mul(BExpr.Const(5.0), BExpr.Const(4.0))), ""),
            BuffDef(0, null, 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.028)), BExpr.Const(14.0))), ""),
            BuffDef(1, BExpr.ConsAtLeast(1), 1, mapOf("cdmg" to BExpr.Const(40.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("mastery" to BExpr.Const(123.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("mastery" to BExpr.Const(234.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("_multi" to BExpr.Const(115.0), "multi" to BExpr.Const(15.0)), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(20.0)), ""),
        ),
        "纳西妲" to listOf(
            BuffDef(2, null, 1, mapOf("enemyDef" to BExpr.Const(30.0)), ""),
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Const(160.0)), ""),
            BuffDef(0, null, 7, mapOf("mastery" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(0.0), BExpr.Const(1.0))), ""),
            BuffDef(0, null, 9, mapOf("eDmg" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(0.0), BExpr.Const(1.0)), "eCpct" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(0.0), BExpr.Const(1.0))), ""),
            BuffDef(0, null, 1, mapOf("eDmg" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(0.0), BExpr.Cond(BExpr.Const(1.0), BExpr.Const(0.0), BExpr.Const(0.0)))), ""),
        ),
        "绮良良" to listOf(
            BuffDef(0, null, 9, mapOf("qDmg" to BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(0.3))), ""),
        ),
        "罗莎莉亚" to listOf(
            BuffDef(0, null, 1, mapOf("cpct" to BExpr.Const(12.0)), ""),
        ),
        "胡桃" to listOf(
            BuffDef(0, null, 9, mapOf("atkPlus" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(33.0)), ""),
        ),
        "艾尔海森" to listOf(
            BuffDef(0, null, 9, mapOf("eDmg" to BExpr.Min(BExpr.Const(100.0), BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.1))), "qDmg" to BExpr.Min(BExpr.Const(100.0), BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.1)))), ""),
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Const(150.0)), ""),
            BuffDef(4, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Const(30.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("cpct" to BExpr.Const(10.0), "cdmg" to BExpr.Const(70.0)), ""),
        ),
        "艾梅莉埃" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Min(BExpr.Const(36.0), BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(1000.0)), BExpr.Const(15.0)))), ""),
            BuffDef(1, BExpr.Cat("e"), 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(30.0)), ""),
            BuffDef(6, null, 1, mapOf("aPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(300.0)), BExpr.Const(100.0)), "a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(300.0)), BExpr.Const(100.0))), ""),
        ),
        "芙宁娜" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(300.0)), "healInc" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(300.0))), ""),
            BuffDef(0, null, 9, mapOf("eDmg" to BExpr.Min(BExpr.Const(28.0), BExpr.Mul(BExpr.Div(BExpr.Attr("hp"), BExpr.Const(1000.0)), BExpr.Const(0.7)))), ""),
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(100.0)), "healInc" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(100.0))), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("hpPct" to BExpr.Const(140.0)), ""),
        ),
        "芭芭拉" to listOf(
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
        ),
        "茜特菈莉" to listOf(
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(90.0)), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(1200.0)), BExpr.Const(100.0))), ""),
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Const(125.0)), ""),
            BuffDef(6, null, 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(2.5), BExpr.Const(40.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPlus" to BExpr.Const(1203.0), "atkPct" to BExpr.Add(BExpr.Const(25.0), BExpr.Const(20.0)), "kx" to BExpr.Const(36.0)), ""),
        ),
        "荒泷一斗" to listOf(
            BuffDef(0, null, 9, mapOf("a2Plus" to BExpr.Mul(BExpr.Attr("def"), BExpr.Const(0.35))), ""),
            BuffDef(6, null, 1, mapOf("a2Cdmg" to BExpr.Const(70.0)), ""),
            BuffDef(0, null, 9, mapOf("atkPlus" to BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("def")), BExpr.Const(100.0))), ""),
        ),
        "莉奈娅" to listOf(
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("def"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(30.0), BExpr.Const(15.0))), ""),
            BuffDef(1, BExpr.ConsAtLeast(1), 9, mapOf("_fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(1.5), BExpr.Const(1.0)), "fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(1.5), BExpr.Const(1.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 9, mapOf("_fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(1.5), BExpr.Const(1.0)), "fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(1.5), BExpr.Const(1.0))), ""),
            BuffDef(2, null, 1, mapOf("cdmg" to BExpr.Const(40.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 1, mapOf("cdmg" to BExpr.Const(150.0)), ""),
            BuffDef(4, null, 1, mapOf("defPct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(50.0), BExpr.Const(25.0))), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
        ),
        "莫娜" to listOf(
            BuffDef(0, BExpr.Cat("q"), 1, mapOf("dmg" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 4, mapOf("dmg" to BExpr.Mul(BExpr.Attr("recharge"), BExpr.Const(0.2))), ""),
            BuffDef(1, null, 1, mapOf("vaporize" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
            BuffDef(2, null, 1, mapOf("mastery" to BExpr.Const(80.0)), ""),
            BuffDef(4, null, 1, mapOf("cpct" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(15.0), BExpr.Const(0.0)), "cdmg" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(15.0), BExpr.Const(0.0))), ""),
            BuffDef(6, null, 1, mapOf("a2Dmg" to BExpr.Const(180.0)), ""),
            BuffDef(6, BExpr.ConsAtLeast(6), 1, mapOf("multi" to BExpr.Const(100.0)), ""),
        ),
        "莱依拉" to listOf(
            BuffDef(1, null, 1, mapOf("_shield" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 1, mapOf("eDmg" to BExpr.Const(40.0), "qDmg" to BExpr.Const(40.0)), ""),
            BuffDef(0, null, 1, mapOf("shield" to BExpr.Const(24.0)), ""),
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.015))), ""),
        ),
        "莱欧斯利" to listOf(
            BuffDef(0, null, 1, mapOf("_aMulti" to BExpr.Const(0.0), "aMulti" to BExpr.Mul(BExpr.Const(-1.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("a2Dmg" to BExpr.Const(50.0)), ""),
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Const(30.0)), ""),
            BuffDef(1, null, 1, mapOf("a2Dmg" to BExpr.Const(150.0)), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf(), ""),
            BuffDef(2, null, 1, mapOf("qDmg" to BExpr.Const(200.0)), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("aMulti" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(0.25))), ""),
            BuffDef(6, null, 1, mapOf("a2Cpct" to BExpr.Const(10.0), "a2Cdmg" to BExpr.Const(80.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPct" to BExpr.Const(25.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("cpct" to BExpr.Const(15.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("stellarConduct" to BExpr.Const(30.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("aCpct" to BExpr.Const(10.0), "aCdmg" to BExpr.Const(80.0)), ""),
        ),
        "菈乌玛" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("cpct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(10.0), BExpr.Const(0.0)), "cdmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(20.0), BExpr.Const(0.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("eDmg" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.04)), BExpr.Const(32.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(0.0175)), BExpr.Const(14.0))), ""),
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(0.0)), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(0.0), BExpr.Const(0.0))), ""),
            BuffDef(2, BExpr.Const(0.0), 9, mapOf("fyplus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(400.0), BExpr.Const(500.0))), ""),
            BuffDef(2, BExpr.Const(0.0), 1, mapOf("lunarBloom" to BExpr.Const(40.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("elevated" to BExpr.Const(25.0)), ""),
        ),
        "菲林斯" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("lunarCharged" to BExpr.Const(20.0)), ""),
            BuffDef(0, null, 9, mapOf("mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(10.0), BExpr.Cond(BExpr.Const(8.0), BExpr.Const(220.0), BExpr.Const(160.0)))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(25.0)), ""),
            BuffDef(4, null, 1, mapOf("atkPct" to BExpr.Const(20.0)), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(45.0)), ""),
        ),
        "菲米尼" to listOf(
            BuffDef(4, null, 1, mapOf("atkPct" to BExpr.Const(18.0)), ""),
            BuffDef(6, null, 1, mapOf("cdmg" to BExpr.Const(36.0)), ""),
        ),
        "菲谢尔" to listOf(
            BuffDef(0, null, 1, mapOf("ePct" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(200.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("qPct" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(222.0), BExpr.Const(0.0))), ""),
        ),
        "蓝砚" to listOf(
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(309.0)), BExpr.Const(100.0)), "qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(774.0)), BExpr.Const(100.0))), ""),
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Const(60.0)), ""),
        ),
        "薇斯纳" to listOf(
            BuffDef(0, null, 1, mapOf("atkPct" to BExpr.Cond(BExpr.Const(0.0), BExpr.Mul(BExpr.Const(6.0), BExpr.Const(3.0)), BExpr.Const(6.0)), "mastery" to BExpr.Cond(BExpr.Const(0.0), BExpr.Mul(BExpr.Const(25.0), BExpr.Const(3.0)), BExpr.Const(25.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("fypct" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("atk"), BExpr.Const(100.0)), BExpr.Const(0.7)), BExpr.Const(14.0))), ""),
            BuffDef(1, null, 1, mapOf("stellarSwirl" to BExpr.Const(20.0), "stellarVortex" to BExpr.Const(20.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(40.0)), ""),
            BuffDef(6, null, 1, mapOf("elevated" to BExpr.Const(20.0)), ""),
        ),
        "行秋" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(20.0)), ""),
            BuffDef(2, null, 1, mapOf("kx" to BExpr.Const(15.0)), ""),
            BuffDef(4, null, 1, mapOf("eMulti" to BExpr.Const(50.0)), ""),
        ),
        "诺艾尔" to listOf(
            BuffDef(0, null, 9, mapOf("atkPlus" to BExpr.Div(BExpr.Mul(BExpr.Const(0.0), BExpr.Attr("def")), BExpr.Const(100.0))), ""),
            BuffDef(6, null, 9, mapOf("atkPlus" to BExpr.Mul(BExpr.Attr("def"), BExpr.Const(0.5))), ""),
        ),
        "赛索斯" to listOf(
            BuffDef(0, BExpr.Cat("q"), 1, mapOf("a2Plus" to BExpr.Mul(BExpr.Div(BExpr.Attr("mastery"), BExpr.Const(100.0)), BExpr.Const(0.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("a2Plus" to BExpr.Div(BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(600.0)), BExpr.Const(100.0))), ""),
            BuffDef(1, BExpr.Const(0.0), 1, mapOf("a2Cpct" to BExpr.Const(15.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(15.0), BExpr.Const(2.0))), ""),
            BuffDef(4, null, 1, mapOf("mastery" to BExpr.Const(80.0)), ""),
        ),
        "赛诺" to listOf(
            BuffDef(0, null, 1, mapOf("mastery" to BExpr.Const(100.0)), ""),
            BuffDef(1, BExpr.ConsAtLeast(1), 1, mapOf("mastery" to BExpr.Const(200.0)), ""),
            BuffDef(2, null, 1, mapOf("dmg" to BExpr.Const(50.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 1, mapOf("stellarConduct" to BExpr.Mul(BExpr.Const(16.0), BExpr.Const(5.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("eDmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(35.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 9, mapOf("aPlus" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(1.5)), "_ePlus" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(2.5)), "_stellarPlus" to BExpr.Mul(BExpr.Attr("mastery"), BExpr.Const(6.0))), ""),
        ),
        "辛焱" to listOf(
            BuffDef(0, null, 1, mapOf("phy" to BExpr.Const(15.0)), ""),
            BuffDef(2, null, 1, mapOf("qCpct" to BExpr.Const(100.0)), ""),
            BuffDef(4, BExpr.Const(0.0), 1, mapOf("kx" to BExpr.Const(15.0)), ""),
            BuffDef(6, BExpr.Cat("a2"), 9, mapOf("atkPlus" to BExpr.Mul(BExpr.Attr("def"), BExpr.Const(0.5))), ""),
        ),
        "迪卢克" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Cond(BExpr.Cat("q"), BExpr.Const(20.0), BExpr.Const(0.0))), ""),
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(30.0)), ""),
            BuffDef(4, null, 1, mapOf("eDmg" to BExpr.Const(40.0)), ""),
        ),
        "迪奥娜" to listOf(
            BuffDef(0, null, 1, mapOf("_shield" to BExpr.Const(75.0)), ""),
            BuffDef(2, null, 1, mapOf("eDmg" to BExpr.Const(15.0), "_shield" to BExpr.Const(15.0)), ""),
            BuffDef(6, null, 1, mapOf("heal" to BExpr.Const(30.0)), ""),
        ),
        "迪希雅" to listOf(
            BuffDef(1, null, 1, mapOf("hpPct" to BExpr.Const(20.0)), ""),
            BuffDef(1, null, 9, mapOf("ePlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.036)), "qPlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.06))), ""),
            BuffDef(2, BExpr.Cat("e2"), 1, mapOf("eDmg" to BExpr.Const(50.0)), ""),
            BuffDef(6, null, 1, mapOf("cpct" to BExpr.Const(10.0), "cdmg" to BExpr.Const(60.0)), ""),
        ),
        "那维莱特" to listOf(
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(30.0)), ""),
            BuffDef(2, null, 1, mapOf("a2Cdmg" to BExpr.Const(42.0)), ""),
            BuffDef(0, null, 1, mapOf("hpPct" to BExpr.Const(25.0)), ""),
        ),
        "重云" to listOf(
            BuffDef(6, null, 1, mapOf("qDmg" to BExpr.Const(15.0)), ""),
        ),
        "钟离" to listOf(
            BuffDef(0, null, 1, mapOf("shield" to BExpr.Const(25.0)), ""),
            BuffDef(0, null, 1, mapOf("shieldInc" to BExpr.Const(50.0)), ""),
            BuffDef(0, null, 9, mapOf("ePlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.019)), "qPlus" to BExpr.Mul(BExpr.Attr("hp"), BExpr.Const(0.33))), ""),
            BuffDef(0, null, 1, mapOf("kx" to BExpr.Const(20.0)), ""),
        ),
        "闲云" to listOf(
            BuffDef(0, null, 9, mapOf("a3Plus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Min(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(2.0)), BExpr.Const(9000.0)), BExpr.Min(BExpr.Mul(BExpr.Attr("atk"), BExpr.Const(4.0)), BExpr.Const(18000.0)))), ""),
            BuffDef(2, null, 1, mapOf("atkPct" to BExpr.Const(20.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("buffCount" to BExpr.Const(0.0), "a3Cdmg" to BExpr.Mul(BExpr.Div(BExpr.Const(5.0), BExpr.Const(3.0)), BExpr.Const(0.0))), ""),
        ),
        "阿罗夏" to listOf(
            BuffDef(0, BExpr.Const(0.0), 1, mapOf("atkPct" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 4, mapOf("eDmg" to BExpr.Min(BExpr.Mul(BExpr.Attr("recharge"), BExpr.Const(0.35)), BExpr.Const(70.0)), "qDmg" to BExpr.Min(BExpr.Mul(BExpr.Attr("recharge"), BExpr.Const(0.35)), BExpr.Const(70.0))), ""),
        ),
        "阿蕾奇诺" to listOf(
            BuffDef(0, null, 1, mapOf("buffCount" to BExpr.Min(BExpr.Const(0.0), BExpr.Const(200.0)), "aPlus" to BExpr.Cond(BExpr.Const(0.0), BExpr.Add(BExpr.Const(0.0), BExpr.Const(100.0)), BExpr.Const(0.0))), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Const(40.0)), ""),
            BuffDef(6, null, 1, mapOf("qPlus" to BExpr.Div(BExpr.Mul(BExpr.Div(BExpr.Mul(BExpr.Attr("atk"), BExpr.Min(BExpr.Const(0.0), BExpr.Const(200.0))), BExpr.Const(100.0)), BExpr.Const(700.0)), BExpr.Const(100.0)), "aCpct" to BExpr.Const(10.0), "aCdmg" to BExpr.Const(70.0), "qCpct" to BExpr.Const(10.0), "qCdmg" to BExpr.Const(70.0)), ""),
        ),
        "阿贝多" to listOf(
            BuffDef(0, null, 1, mapOf("eDmg" to BExpr.Cond(BExpr.Const(0.0), BExpr.Const(25.0), BExpr.Const(0.0))), ""),
            BuffDef(0, BExpr.Const(0.0), 9, mapOf("ePlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(240.0)), BExpr.Const(100.0))), ""),
            BuffDef(0, null, 9, mapOf("eDmg" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("def"), BExpr.Const(1000.0)), BExpr.Const(14.0)), BExpr.Const(42.0)), "qDmg" to BExpr.Min(BExpr.Mul(BExpr.Div(BExpr.Attr("def"), BExpr.Const(1000.0)), BExpr.Const(14.0)), BExpr.Const(42.0))), ""),
            BuffDef(0, null, 1, mapOf("defPct" to BExpr.Const(50.0)), ""),
            BuffDef(2, BExpr.ConsAtLeast(2), 9, mapOf("qPlus" to BExpr.Div(BExpr.Mul(BExpr.Attr("def"), BExpr.Const(240.0)), BExpr.Const(100.0))), ""),
        ),
        "雅珂达" to listOf(
            BuffDef(6, null, 1, mapOf("cpct" to BExpr.Const(5.0), "cdmg" to BExpr.Const(40.0)), ""),
        ),
        "雷泽" to listOf(
            BuffDef(1, null, 1, mapOf("dmg" to BExpr.Const(10.0), "phy" to BExpr.Const(10.0)), ""),
            BuffDef(4, null, 1, mapOf("enemyDef" to BExpr.Const(15.0)), ""),
            BuffDef(6, null, 1, mapOf("cpct" to BExpr.Const(10.0), "cdmg" to BExpr.Const(50.0)), ""),
        ),
        "雷电将军" to listOf(
            BuffDef(0, null, 1, mapOf("qDmg" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(90.0))), ""),
            BuffDef(0, null, 1, mapOf("qPct" to BExpr.Const(0.0)), ""),
            BuffDef(0, BExpr.ConsAtLeast(2), 1, mapOf("qIgnore" to BExpr.Const(60.0)), ""),
            BuffDef(0, null, 4, mapOf("dmg" to BExpr.Add(BExpr.Attr("recharge"), BExpr.Attr("recharge"))), ""),
        ),
        "香菱" to listOf(
            BuffDef(1, null, 1, mapOf("kx" to BExpr.Const(15.0)), ""),
            BuffDef(6, BExpr.Const(0.0), 1, mapOf("dmg" to BExpr.Const(15.0)), ""),
        ),
        "魈" to listOf(
            BuffDef(0, null, 1, mapOf("a3Dmg" to BExpr.Const(0.0)), ""),
            BuffDef(0, null, 1, mapOf("dmg" to BExpr.Mul(BExpr.Const(0.0), BExpr.Const(5.0))), ""),
            BuffDef(0, null, 1, mapOf("eDmg" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(45.0), BExpr.Const(0.0))), ""),
        ),
        "鹿野院平藏" to listOf(
            BuffDef(6, null, 1, mapOf("eCpct" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(24.0), BExpr.Const(0.0)), "eCdmg" to BExpr.Cond(BExpr.Cat("e"), BExpr.Const(32.0), BExpr.Const(0.0))), ""),
        ),
    )

    private fun key(name: String) = MiaoNames.ruleName(name)
    fun has(name: String) = MAP.containsKey(key(name))
    fun count(name: String) = MAP[key(name)]?.size ?: 0

    /** 按当前角色 / 技能分类 / 面板求值全部生效 buff */
    fun bonus(name: String, ctx: BCtx): BuffBonus {
        val defs = MAP[key(name)].orEmpty()
        val acc = HashMap<String, Double>()
        val titles = ArrayList<String>()
        for (b in defs) {
            if (ctx.cons < b.cons) continue
            if (b.check != null && b.check.eval(ctx) <= 0.0) continue
            for ((k, e) in b.data) acc[k] = (acc[k] ?: 0.0) + e.eval(ctx)
            if (b.title.isNotBlank()) titles.add(b.title)
        }
        // 0.2.39：武器与圣遗物套装的非静态 buff（与角色 buff 同一套键名汇总）
        MiaoEquip.eval(ctx.weapon, ctx.refine, ctx.sets, ctx).forEach { (k, v) ->
            acc[k] = (acc[k] ?: 0.0) + v
        }
        val cat = ctx.cat
        fun pick(vararg keys: String): Double {
            var r = acc["dmg"] ?: 0.0
            for (k in keys) {
                val c = catOf(k)
                if (c.isEmpty() || c == cat || (c == "a" && cat.startsWith("a")) ||
                    (c == "e" && cat.startsWith("e")) || (c == "q" && cat.startsWith("q"))) {
                    // 分类专属键只在对应分类下叠加，通用键 dmg 已在上面计入
                }
            }
            return r
        }
        // 分类专属增伤 / 双爆 / 倍率加成：键名前缀决定是否命中当前技能分类
        fun catSum(suffix: String): Double {
            var r = 0.0
            for ((k, v) in acc) {
                if (!k.endsWith(suffix)) continue
                val c = catOf(k)
                if (c.isEmpty()) continue
                val hit = c == cat ||
                    (c == "a" && cat.startsWith("a")) ||
                    (c == "e" && cat.startsWith("e")) ||
                    (c == "q" && cat.startsWith("q"))
                if (hit) r += v
            }
            return r
        }
        // 0.2.41：装备 buff 生效明细（只列真正有定义的），供伤害页明确显示「已计入」
        val equipTitles = MiaoEquip.activeTitles(ctx.weapon, ctx.refine, ctx.sets)
        val reactive = HashMap<String, Double>()
        for ((k, v) in acc) {
            if (k in REACTION_KEYS && v != 0.0) reactive[k] = (reactive[k] ?: 0.0) + v
        }
        return BuffBonus(
            dmg = (acc["dmg"] ?: 0.0) + catSum("Dmg"),
            cpct = (acc["cpct"] ?: 0.0) + catSum("Cpct"),
            cdmg = (acc["cdmg"] ?: 0.0) + catSum("Cdmg"),
            kx = (acc["kx"] ?: 0.0) + (acc["fykx"] ?: 0.0),
            enemyDef = acc["enemyDef"] ?: 0.0,
            ignore = (acc["ignore"] ?: 0.0) + catSum("Ignore"),
            atkPct = acc["atkPct"] ?: 0.0,
            atkPlus = acc["atkPlus"] ?: 0.0,
            mastery = acc["mastery"] ?: 0.0,
            mvpPct = catSum("Pct"),
            plus = catSum("Plus"),
            multi = (acc["multi"] ?: 0.0) + catSum("Multi"),
            elevated = acc["elevated"] ?: 0.0,
            heal = acc["heal"] ?: 0.0,
            healInc = acc["healInc"] ?: 0.0,
            healNum = acc["healNum"] ?: 0.0,
            equipTitles = equipTitles,
            reactionBonus = reactive,
            titles = titles,
        )
    }

    private fun catOf(k: String): String = when {
        k.startsWith("a3") -> "a3"; k.startsWith("a2") -> "a2"
        k.startsWith("e2") -> "e2"; k.startsWith("q2") -> "q2"
        k.startsWith("a") -> "a"; k.startsWith("e") -> "e"; k.startsWith("q") -> "q"
        else -> ""
    }

    private val REACTION_KEYS = setOf(
        "vaporize", "melt", "aggravate", "spread", "bloom", "burgeon", "hyperBloom",
        "lunarCharged", "lunarBloom", "lunarCrystallize", "fypct", "fyplus",
        "stellarConduct", "stellarSwirl", "electroCharged", "overloaded", "swirl",
        "fykx", "fyReduce",
    )
}

