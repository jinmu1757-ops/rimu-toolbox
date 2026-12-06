package com.rimu.toolbox.net

import com.rimu.toolbox.data.GenshinMeta
import kotlin.math.roundToInt

/**
 * 社区通用近似评分（不是官方算法）。
 * 只依赖 Enka 展柜里公开可见的字段，便于横向比较自己练得怎么样。
 */
object ScoreEngine {

    /** 一件圣遗物：把每条副词条折成「满值 roll 数 × 权重」，再换算到 0~50 分 */
    fun artifact(substats: List<Pair<Int, Double>>): Double {
        if (substats.isEmpty()) return 0.0
        val rolls = substats.sumOf { (id, v) -> GenshinMeta.rollScore(id, v) }
        // 一件满配 4 词条 × 平均 6 次强化 ≈ 8~9 rolls，映射到 50 分封顶
        return (rolls / 9.0 * 50.0).coerceIn(0.0, 50.0)
    }

    /** 角色综合评分 0~100：等级 20 / 武器 15 / 圣遗物 40 / 天赋 15 / 命座 10 */
    fun character(
        level: Int,
        weaponLevel: Int,
        artifactScoreSum: Double,
        talentTotal: Int,
        constellation: Int,
    ): Int {
        val lv = (level.coerceIn(1, 90) - 1) / 89.0 * 20.0
        val wp = (weaponLevel.coerceIn(1, 90) - 1) / 89.0 * 15.0
        // 5 件圣遗物，每件 0~50，总分 250 → 40
        val art = (artifactScoreSum / 250.0 * 40.0).coerceIn(0.0, 40.0)
        // 三组天赋，单组 1~10，合计 3~30 → 15
        val tal = ((talentTotal.coerceIn(3, 30) - 3) / 27.0 * 15.0)
        val con = constellation.coerceIn(0, 6) / 6.0 * 10.0
        return (lv + wp + art + tal + con).roundToInt().coerceIn(0, 100)
    }

    /** 期望伤害：攻击 × 技能倍率 × (1+暴击率×暴伤) × (1+增伤)，未计防御/抗性/反应 */
    fun damageExpect(
        atk: Double,
        skillMvp: Double,
        critRate: Double,
        critDmg: Double,
        dmgBonus: Double,
    ): Double {
        val cr = (critRate / 100.0).coerceIn(0.0, 1.0)
        val cd = critDmg / 100.0
        return atk * skillMvp * (1.0 + cr * cd) * (1.0 + dmgBonus / 100.0)
    }

    fun grade(score: Int): String = when {
        score >= 90 -> "S+ · 毕业"
        score >= 80 -> "S · 优秀"
        score >= 70 -> "A · 成型"
        score >= 55 -> "B · 可用"
        else -> "C · 养成中"
    }
}
