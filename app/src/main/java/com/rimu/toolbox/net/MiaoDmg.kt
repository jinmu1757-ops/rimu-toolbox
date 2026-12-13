package com.rimu.toolbox.net

import kotlin.math.max
import kotlin.math.min

/**
 * 0.2.36：miao-plugin `models/dmg/DmgCalc.js` 的伤害计算核心移植（gs 常规分支）。
 *
 * 上游 `calcRet()` 的 default 分支：
 *   dmgBase = atk * pctNum * (1 + multiNum) + plusNum
 *   avg = dmgBase * dmgNum * enemydmgNum * (1 + cpctNum * cdmgNum) * defNum * kNum * dmgReduceNum
 *   dmg = dmgBase * dmgNum * enemydmgNum * (1 + cdmgNum)          * defNum * kNum * dmgReduceNum
 *
 * 各乘区（逐行对照上游）：
 *  - 攻击/倍率区：atkNum = calc(atk)，pctNum = 技能倍率/100（本工程 mvp 已是倍率，直接乘）
 *  - 增伤区：dmgNum = 1 + dmg.base/100 + dmg.plus/100 + dynamicDmg/100
 *  - 易伤区：gs 恒为 1
 *  - 暴击区：cpctNum = cpct.base/100 + cpct.plus/100，clamp 到 0..1；为 0 时 cdmgNum 置 0
 *  - 防御区：(level+100) / ((level+100) + (enemyLv+100)*(1-enemyDef)*(1-enemyIgnore))
 *  - 抗性区：kx = 10 - 减抗；0 <= kx < 75 时 kNum = (100-kx)/100，即默认敌人 10% 抗性 → 0.9
 *  - 减伤区：gs 恒为 1
 *
 * 默认敌人等级 103 取自上游 `ProfileDmg.calcData({ enemyLv = 103 })`；
 * 默认角色等级 90、无减防/无视防御/减抗，均为上游未传参时的常规取值。
 *
 * 未移植（如实说明，不自行猜测）：角色专属 `character/<角色>/calc.js` 的天赋倍率表与
 * buff、`DmgBuffs`、元素反应 `DmgMastery` / `eleBaseDmg` 表、以及星铁分支。
 * App 的伤害页只做「手动填面板 → 算单次期望」，没有 profile 的完整 buff/天赋数据，
 * 所以这里只替换核心结算公式，不改动输入形态与展柜解析层。
 */
object MiaoDmg {

    data class Result(
        /** 上游 ret.avg：期望伤害（含暴击率加权） */
        val avg: Double,
        /** 上游 ret.dmg：暴击时的伤害 */
        val crit: Double,
        /** 未暴击伤害，用于界面对照 */
        val nonCrit: Double,
    )

    /** 抗性区，对应上游 kx 分段 */
    private fun resistNum(kxReduce: Double): Double {
        val kx = 10.0 - kxReduce
        return when {
            kx >= 75 -> 1.0 / (1.0 + 3.0 * kx / 100.0)
            kx >= 0 -> (100.0 - kx) / 100.0
            else -> 1.0 - kx / 200.0
        }
    }

    @Suppress("LongParameterList")
    fun calc(
        atk: Double,
        skillMvp: Double,
        critRate: Double,
        critDmg: Double,
        dmgBonus: Double,
        charLevel: Double = 90.0,
        enemyLevel: Double = 103.0,
        enemyDef: Double = 0.0,
        enemyIgnore: Double = 0.0,
        kxReduce: Double = 0.0,
    ): Result {
        val dmgBase = atk * skillMvp
        val dmgNum = 1.0 + dmgBonus / 100.0
        var cpctNum = (critRate / 100.0).coerceIn(0.0, 1.0)
        var cdmgNum = critDmg / 100.0
        if (cpctNum == 0.0) cdmgNum = 0.0
        val defDown = 1.0 - min(1.0, max(0.0, enemyDef))
        val ignore = 1.0 - min(1.0, max(0.0, enemyIgnore))
        val defNum = (charLevel + 100.0) /
            ((charLevel + 100.0) + (enemyLevel + 100.0) * defDown * ignore)
        val kNum = resistNum(kxReduce)
        val base = dmgBase * dmgNum * defNum * kNum
        return Result(
            avg = base * (1.0 + cpctNum * cdmgNum),
            crit = base * (1.0 + cdmgNum),
            nonCrit = base,
        )
    }
}
