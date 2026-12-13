package com.rimu.toolbox.net

/**
 * 0.2.38：miao-plugin `models/dmg/DmgMastery.js` + `DmgCalcMeta.js` 的元素反应移植。
 *
 * getMultiple(type, mastery) 的五类系数完全照上游：
 *   pct(增幅) (25/9)*m/(m+1400)，fusion(剧变) 16m/(m+2000)，
 *   lunar/stellar 6m/(m+2000)，bonus(激化) 5m/(m+1200)，shield (40/9)*m/(m+1400)。
 * erType.num 给出反应基数：蒸发/融化按触发元素 1.5 或 2，激化 4.6/5.0 等。
 *
 * 剧变 / 激化反应用的等级基数取自上游 eleBaseDmg[90] = 361.713
 * （App 角色等级来自展柜，clamp 到 60~90）。
 */
internal object MiaoReaction {

    /** 反应类型 → 五大系数类别 */
    private val TYPE = mapOf(
        "vaporize" to "pct", "melt" to "pct", "crystallize" to "shield",
        "burning" to "fusion", "superConduct" to "fusion", "swirl" to "fusion",
        "electroCharged" to "fusion", "shatter" to "fusion", "overloaded" to "fusion",
        "bloom" to "fusion", "burgeon" to "fusion", "hyperBloom" to "fusion",
        "aggravate" to "bonus", "spread" to "bonus",
        "lunarBloom" to "lunar", "lunarCharged" to "lunar", "lunarCrystallize" to "lunar",
        "stellarConduct" to "stellar", "stellarSwirl" to "stellar",
    )

    /** erType.num：增幅按触发元素判 1.5 / 2；其余为固定基数 */
    private val BASE_PCT = mapOf(
        "aggravate" to 4.6, "spread" to 5.0,
        "stellarConduct" to 2.0, "stellarSwirl" to 1.0, "stellarVortex" to 8.0,
        "superConduct" to 6.0, "swirl" to 2.4, "electroCharged" to 8.0,
        "shatter" to 12.0, "overloaded" to 11.0, "bloom" to 8.0,
        "burgeon" to 12.0, "hyperBloom" to 12.0,
        "lunarCharged" to 3.0, "lunarBloom" to 1.0, "lunarCrystallize" to 1.6,
    )

    /** 上游 eleBaseDmg 表（等级 → 剧变基础伤害），60~90 级逐项真实值 */
    private val ELE_BASE = doubleArrayOf(
        // 60..90，索引 = level-60；逐项取自上游 eleBaseDmg 表（90 级 = 361.713）
        123.221, 128.392, 134.776, 141.378, 148.135, 156.111, 162.868, 169.874, 176.949, 184.168,
        191.41, 198.693, 206.169, 212.789, 219.436, 228.557, 236.687, 244.853, 252.806, 261.198,
        269.361, 277.499, 285.744, 294.092, 302.546, 313.459, 322.238, 331.371, 340.864, 351.274,
        361.713,
    )

    fun isAmplifying(type: String) = type == "vaporize" || type == "melt"
    fun isBonus(type: String) = type == "aggravate" || type == "spread"
    fun isFusion(type: String) = TYPE[type] == "fusion"
    fun isLunar(type: String) = TYPE[type] == "lunar" || TYPE[type] == "stellar"

    /** DmgMastery.getMultiple */
    fun multiple(type: String, mastery: Double): Double {
        val m = if (mastery > 0.0) mastery else 0.0
        return when (TYPE[type]) {
            "pct" -> (25.0 / 9.0) * m / (m + 1400.0)
            "fusion" -> 16.0 * m / (m + 2000.0)
            "lunar", "stellar" -> 6.0 * m / (m + 2000.0)
            "bonus" -> 5.0 * m / (m + 1200.0)
            "shield" -> (40.0 / 9.0) * m / (m + 1400.0)
            else -> 0.0
        }
    }

    /** DmgMastery.getBasePct：蒸发 水打火=2 / 火打水=1.5，融化 火打冰=2 / 冰打火=1.5 */
    fun basePct(type: String, element: String): Double {
        if (type == "vaporize") return if (element == "水") 2.0 else 1.5
        if (type == "melt") return if (element == "火") 2.0 else 1.5
        return BASE_PCT[type] ?: 1.0
    }

    fun eleBase(level: Int): Double {
        val i = (level - 60).coerceIn(0, ELE_BASE.size - 1)
        return ELE_BASE[i]
    }
}
