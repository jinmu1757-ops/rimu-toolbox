package com.rimu.toolbox.net

/**
 * 0.2.34（方案 A）：评分入口改为 miao-plugin 算法。
 *
 * 原「社区通用近似评分」（副词条折 roll、0~100 综合分、S+/S/A/B/C 评级）已移除，
 * 改为 [MiaoScore] 的「角色专属有效词条权重 → 单件 0~66 分 → 5 件总分 → D~MAX 评级」。
 * 全部计算与数据都在 MiaoScore.kt，这里只留薄封装与伤害期望工具。
 */
object ScoreEngine {

    /** 单件圣遗物：miao 算法，0~66（上限 70） */
    @Suppress("LongParameterList")
    fun artifact(
        substats: List<Pair<Int, Double>>,
        charName: String,
        slotIdx: Int,
        mainId: Int,
        mainValue: Double,
        elem: String,
        avatarId: Int,
        critScore: Double,
        mastery: Double,
        recharge: Double,
        hp: Double,
        cons: Int,
        weaponName: String? = null,
        weaponBonusKey: String? = null,
        setAbbrs: Set<String> = emptySet(),
        mainKeys: Map<Int, String> = emptyMap(),
    ): Double = MiaoScore.artifactScore(
        charName = charName,
        idx = slotIdx,
        mainId = mainId,
        mainValue = mainValue,
        substats = substats,
        elem = elem,
        avatarId = avatarId,
        critScore = critScore,
        mastery = mastery,
        recharge = recharge,
        hp = hp,
        cons = cons,
        weaponName = weaponName,
        weaponBonusKey = weaponBonusKey,
        setAbbrs = setAbbrs,
        mainKeys = mainKeys,
    )

    /** 5 件总分与评级（getMarkDetail 口径，评级按总分 / 5 取档） */
    fun detail(scores: List<Double>) = MiaoScore.detail(scores)

    /** 期望伤害：miao-plugin DmgCalc 核心公式（含防御区与抗性区），见 [MiaoDmg] */
    @Suppress("LongParameterList")
    fun damageExpect(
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
    ): MiaoDmg.Result = MiaoDmg.calc(
        atk = atk, skillMvp = skillMvp, critRate = critRate, critDmg = critDmg,
        dmgBonus = dmgBonus, charLevel = charLevel, enemyLevel = enemyLevel,
        enemyDef = enemyDef, enemyIgnore = enemyIgnore, kxReduce = kxReduce,
    )
}
