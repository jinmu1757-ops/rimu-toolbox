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
 * 0.2.38：接入 [MiaoReaction]（DmgMastery / eleBaseDmg）与 [MiaoBuff]（角色专属 buff），
 * 新增 [calcSkill] 走上游 calcRet 的各反应分支；[calc] 保留为无 buff / 无反应的简化入口。
 * 未移植：武器 / 圣遗物套装 buff（DmgBuffs.getWeaponBuffs / getArtisBuffs）、
 * 自定义 params 开关、星铁分支。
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


    /** 0.2.38：接入角色 buff 与元素反应后的完整单次技能结算输入 */
    @Suppress("LongParameterList")
    data class SkillInput(
        val atk: Double,
        val skillMvp: Double,
        val critRate: Double,
        val critDmg: Double,
        val dmgBonus: Double,
        val charLevel: Double = 90.0,
        val enemyLevel: Double = 103.0,
        val enemyDef: Double = 0.0,
        val enemyIgnore: Double = 0.0,
        val kxReduce: Double = 0.0,
        /** 上游 plusNum：伤害值提高（固定数值） */
        val plus: Double = 0.0,
        /** 上游 multiNum：独立倍率乘区 */
        val multi: Double = 0.0,
        /** 面板元素精通（已叠加 buff 的 mastery） */
        val mastery: Double = 0.0,
        /** 反应类型 vaporize/melt/aggravate/...；空串为无反应 */
        val reaction: String = "",
        /** 角色中文元素名，用于增幅反应判 1.5 / 2 */
        val element: String = "",
        /** buff 给出的反应系数加成（百分数） */
        val reactionBonus: Map<String, Double> = emptyMap(),
        /** 上游 elevated：擢升（lunar 反应用） */
        val elevated: Double = 0.0,
        /** 0.2.39：basic() 模式，非空时用它作为伤害基数（mode='basic'） */
        val basicNum: Double? = null,
        /** 上游 fypct / fyplus：反应基础伤害提升 */
        val fyPct: Double = 0.0,
        val fyPlus: Double = 0.0,
    )

    /**
     * 逐分支对齐 DmgCalc.calcRet（gs）：
     *  - 增幅 vaporize/melt：乘 eleBase * eleNum
     *  - 激化 aggravate/spread：倍率区先加 eleBase * eleNum（eleBase 已乘等级基数）
     *  - 剧变 fusion：完全不走攻击/防御/双爆，只用等级基数 * 精通 * 抗性
     *  - 月/星反应：独立分支，吃擢升与双爆
     *  - default：常规结算
     */
    fun calcSkill(x: SkillInput): Result {
        val cpct = (x.critRate / 100.0).coerceIn(0.0, 1.0)
        val cdmg = if (cpct == 0.0) 0.0 else x.critDmg / 100.0
        val dmgNum = 1.0 + x.dmgBonus / 100.0
        val defNum = (x.charLevel + 100.0) /
            ((x.charLevel + 100.0) + (x.enemyLevel + 100.0) *
                (1.0 - min(1.0, max(0.0, x.enemyDef / 100.0))) *
                (1.0 - min(1.0, max(0.0, x.enemyIgnore / 100.0))))
        val kNum = resistNum(x.kxReduce)
        var dmgBase = (x.basicNum ?: (x.atk * x.skillMvp)) * (1.0 + x.multi / 100.0) + x.plus
        val r = x.reaction
        val isEle = r.isNotEmpty() && r != "phy" && r != "scene" && r != "coloringDmg"
        val attrBonus = (x.reactionBonus[r] ?: 0.0) / 100.0
        val eleBase = if (isEle) 1.0 + attrBonus + MiaoReaction.multiple(r, x.mastery) else 1.0
        val eleNum = if (isEle) MiaoReaction.basePct(r, x.element) else 1.0
        val level = x.charLevel.toInt()

        if (MiaoReaction.isFusion(r)) {
            // 剧变反应：不吃攻击/防御/双爆
            val avg = (MiaoReaction.eleBase(level) * (1.0 + x.fyPct / 100.0) *
                eleBase * eleNum + x.fyPlus) * kNum
            return Result(avg = avg, crit = avg, nonCrit = avg)
        }
        if (MiaoReaction.isLunar(r)) {
            val base = (if (dmgBase > 0.0) dmgBase else MiaoReaction.eleBase(level)) *
                (1.0 + x.fyPct / 100.0) * eleBase * eleNum + x.fyPlus
            val c = base * (1.0 + x.elevated / 100.0) * kNum
            return Result(
                avg = c * (1.0 + cpct * cdmg), crit = c * (1.0 + cdmg), nonCrit = c,
            )
        }
        if (MiaoReaction.isBonus(r)) {
            // 超激化 / 蔓激化：把基础伤害加成叠进倍率区
            dmgBase += MiaoReaction.eleBase(level) * eleBase * eleNum
        }
        var base = dmgBase * dmgNum * defNum * kNum
        if (MiaoReaction.isAmplifying(r)) base *= eleBase * eleNum
        return Result(
            avg = base * (1.0 + cpct * cdmg),
            crit = base * (1.0 + cdmg),
            nonCrit = base,
        )
    }
}
