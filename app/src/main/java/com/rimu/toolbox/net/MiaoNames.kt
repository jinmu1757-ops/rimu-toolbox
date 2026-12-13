package com.rimu.toolbox.net

/**
 * 0.2.41：miao-plugin 规则表与展柜角色名的统一映射。
 *
 * miao 的 `resources/meta-gs/character/` 目录里旅行者只有一个「旅行者」文件夹，
 * 而 Enka 展柜给的是「空」（10000005）/「荧」（10000007）。
 * 之前各表用 c.name 直查，旅行者永远命中不了规则，表现为「没有伤害计算规则」。
 */
internal object MiaoNames {
    /** 查 miao 规则表（MiaoTalent / MiaoBasicSkill / MiaoBuff / MiaoRules）时用的 key */
    fun ruleName(name: String): String = when (name) {
        "空", "荧", "旅行者" -> "旅行者"
        else -> name
    }
}
