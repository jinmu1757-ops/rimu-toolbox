package com.rimu.toolbox.data

/**
 * 本地角色元数据（依据 Enka.Network 官方 store/characters.json 整理）。
 *
 * 0.2.2：加入 SideIconName（用于加载角色图标）、旅行者各元素变体表、
 *        以及 fightProp 字符串枚举 → 数字 ID 的兼容映射。
 * 0.2.39：补齐 6.0~7.2 版本角色 ID（10000117~10000150），数据取自
 * miao-plugin character/<角色>/data.json 的 id / name / elem。
 * 0.2.40：新角色暂无 Enka SideIconName，iconName 留空后由 AvatarIcon
 * 读 assets/avatar/<id>.webp（取自 miao character 包的 imgs/face.webp）。
 * 后期可改为由服务器下发元数据，这里只作为离线兜底表使用。
 */
object GenshinMeta {

    data class Meta(val name: String, val element: String, val iconName: String)

    val E = mapOf(
        "Ice" to "冰", "Water" to "水", "Fire" to "火", "Electric" to "雷",
        "Wind" to "风", "Rock" to "岩", "Grass" to "草",
    )

    /** id → (中文名, 元素, 侧脸图标名) */
    private val raw = mapOf(
        10000002 to Triple("神里绫华", "Ice", "UI_AvatarIcon_Side_Ayaka"),
        10000003 to Triple("琴", "Wind", "UI_AvatarIcon_Side_Qin"),
        10000005 to Triple("空", "Wind", "UI_AvatarIcon_Side_PlayerBoy"),
        10000006 to Triple("丽莎", "Electric", "UI_AvatarIcon_Side_Lisa"),
        10000007 to Triple("荧", "Wind", "UI_AvatarIcon_Side_PlayerGirl"),
        10000014 to Triple("芭芭拉", "Water", "UI_AvatarIcon_Side_Barbara"),
        10000015 to Triple("凯亚", "Ice", "UI_AvatarIcon_Side_Kaeya"),
        10000016 to Triple("迪卢克", "Fire", "UI_AvatarIcon_Side_Diluc"),
        10000020 to Triple("雷泽", "Electric", "UI_AvatarIcon_Side_Razor"),
        10000021 to Triple("安柏", "Fire", "UI_AvatarIcon_Side_Ambor"),
        10000022 to Triple("温迪", "Wind", "UI_AvatarIcon_Side_Venti"),
        10000023 to Triple("香菱", "Fire", "UI_AvatarIcon_Side_Xiangling"),
        10000024 to Triple("北斗", "Electric", "UI_AvatarIcon_Side_Beidou"),
        10000025 to Triple("行秋", "Water", "UI_AvatarIcon_Side_Xingqiu"),
        10000026 to Triple("魈", "Wind", "UI_AvatarIcon_Side_Xiao"),
        10000027 to Triple("凝光", "Rock", "UI_AvatarIcon_Side_Ningguang"),
        10000029 to Triple("可莉", "Fire", "UI_AvatarIcon_Side_Klee"),
        10000030 to Triple("钟离", "Rock", "UI_AvatarIcon_Side_Zhongli"),
        10000031 to Triple("菲谢尔", "Electric", "UI_AvatarIcon_Side_Fischl"),
        10000032 to Triple("班尼特", "Fire", "UI_AvatarIcon_Side_Bennett"),
        10000033 to Triple("达达利亚", "Water", "UI_AvatarIcon_Side_Tartaglia"),
        10000034 to Triple("诺艾尔", "Rock", "UI_AvatarIcon_Side_Noel"),
        10000035 to Triple("七七", "Ice", "UI_AvatarIcon_Side_Qiqi"),
        10000036 to Triple("重云", "Ice", "UI_AvatarIcon_Side_Chongyun"),
        10000037 to Triple("甘雨", "Ice", "UI_AvatarIcon_Side_Ganyu"),
        10000038 to Triple("阿贝多", "Rock", "UI_AvatarIcon_Side_Albedo"),
        10000039 to Triple("迪奥娜", "Ice", "UI_AvatarIcon_Side_Diona"),
        10000041 to Triple("莫娜", "Water", "UI_AvatarIcon_Side_Mona"),
        10000042 to Triple("刻晴", "Electric", "UI_AvatarIcon_Side_Keqing"),
        10000043 to Triple("砂糖", "Wind", "UI_AvatarIcon_Side_Sucrose"),
        10000044 to Triple("辛焱", "Fire", "UI_AvatarIcon_Side_Xinyan"),
        10000045 to Triple("罗莎莉亚", "Ice", "UI_AvatarIcon_Side_Rosaria"),
        10000046 to Triple("胡桃", "Fire", "UI_AvatarIcon_Side_Hutao"),
        10000047 to Triple("枫原万叶", "Wind", "UI_AvatarIcon_Side_Kazuha"),
        10000048 to Triple("烟绯", "Fire", "UI_AvatarIcon_Side_Feiyan"),
        10000049 to Triple("宵宫", "Fire", "UI_AvatarIcon_Side_Yoimiya"),
        10000050 to Triple("托马", "Fire", "UI_AvatarIcon_Side_Tohma"),
        10000051 to Triple("优菈", "Ice", "UI_AvatarIcon_Side_Eula"),
        10000052 to Triple("雷电将军", "Electric", "UI_AvatarIcon_Side_Shougun"),
        10000053 to Triple("早柚", "Wind", "UI_AvatarIcon_Side_Sayu"),
        10000054 to Triple("珊瑚宫心海", "Water", "UI_AvatarIcon_Side_Kokomi"),
        10000055 to Triple("五郎", "Rock", "UI_AvatarIcon_Side_Gorou"),
        10000056 to Triple("九条裟罗", "Electric", "UI_AvatarIcon_Side_Sara"),
        10000057 to Triple("荒泷一斗", "Rock", "UI_AvatarIcon_Side_Itto"),
        10000058 to Triple("八重神子", "Electric", "UI_AvatarIcon_Side_Yae"),
        10000059 to Triple("鹿野院平藏", "Wind", "UI_AvatarIcon_Side_Heizo"),
        10000060 to Triple("夜兰", "Water", "UI_AvatarIcon_Side_Yelan"),
        10000061 to Triple("绮良良", "Grass", "UI_AvatarIcon_Side_Momoka"),
        10000062 to Triple("埃洛伊", "Ice", "UI_AvatarIcon_Side_Aloy"),
        10000063 to Triple("申鹤", "Ice", "UI_AvatarIcon_Side_Shenhe"),
        10000064 to Triple("云堇", "Rock", "UI_AvatarIcon_Side_Yunjin"),
        10000065 to Triple("久岐忍", "Electric", "UI_AvatarIcon_Side_Shinobu"),
        10000066 to Triple("神里绫人", "Water", "UI_AvatarIcon_Side_Ayato"),
        10000067 to Triple("柯莱", "Grass", "UI_AvatarIcon_Side_Collei"),
        10000068 to Triple("多莉", "Electric", "UI_AvatarIcon_Side_Dori"),
        10000069 to Triple("提纳里", "Grass", "UI_AvatarIcon_Side_Tighnari"),
        10000070 to Triple("妮露", "Water", "UI_AvatarIcon_Side_Nilou"),
        10000071 to Triple("赛诺", "Electric", "UI_AvatarIcon_Side_Cyno"),
        10000072 to Triple("坎蒂丝", "Water", "UI_AvatarIcon_Side_Candace"),
        10000073 to Triple("纳西妲", "Grass", "UI_AvatarIcon_Side_Nahida"),
        10000074 to Triple("莱依拉", "Ice", "UI_AvatarIcon_Side_Layla"),
        10000075 to Triple("流浪者", "Wind", "UI_AvatarIcon_Side_Wanderer"),
        10000076 to Triple("珐露珊", "Wind", "UI_AvatarIcon_Side_Faruzan"),
        10000077 to Triple("瑶瑶", "Grass", "UI_AvatarIcon_Side_Yaoyao"),
        10000078 to Triple("艾尔海森", "Grass", "UI_AvatarIcon_Side_Alhatham"),
        10000079 to Triple("迪希雅", "Fire", "UI_AvatarIcon_Side_Dehya"),
        10000080 to Triple("米卡", "Ice", "UI_AvatarIcon_Side_Mika"),
        10000081 to Triple("卡维", "Grass", "UI_AvatarIcon_Side_Kaveh"),
        10000082 to Triple("白术", "Grass", "UI_AvatarIcon_Side_Baizhuer"),
        10000083 to Triple("琳妮特", "Wind", "UI_AvatarIcon_Side_Linette"),
        10000084 to Triple("林尼", "Fire", "UI_AvatarIcon_Side_Liney"),
        10000085 to Triple("菲米尼", "Ice", "UI_AvatarIcon_Side_Freminet"),
        10000086 to Triple("莱欧斯利", "Ice", "UI_AvatarIcon_Side_Wriothesley"),
        10000087 to Triple("那维莱特", "Water", "UI_AvatarIcon_Side_Neuvillette"),
        10000088 to Triple("夏洛蒂", "Ice", "UI_AvatarIcon_Side_Charlotte"),
        10000089 to Triple("芙宁娜", "Water", "UI_AvatarIcon_Side_Furina"),
        10000090 to Triple("夏沃蕾", "Fire", "UI_AvatarIcon_Side_Chevreuse"),
        10000091 to Triple("娜维娅", "Rock", "UI_AvatarIcon_Side_Navia"),
        10000092 to Triple("嘉明", "Fire", "UI_AvatarIcon_Side_Gaming"),
        10000093 to Triple("闲云", "Wind", "UI_AvatarIcon_Side_Liuyun"),
        10000094 to Triple("千织", "Rock", "UI_AvatarIcon_Side_Chiori"),
        10000095 to Triple("希格雯", "Water", "UI_AvatarIcon_Side_Sigewinne"),
        10000096 to Triple("阿蕾奇诺", "Fire", "UI_AvatarIcon_Side_Arlecchino"),
        10000097 to Triple("赛索斯", "Electric", "UI_AvatarIcon_Side_Sethos"),
        10000098 to Triple("克洛琳德", "Electric", "UI_AvatarIcon_Side_Clorinde"),
        10000099 to Triple("艾梅莉埃", "Grass", "UI_AvatarIcon_Side_Emilie"),
        10000100 to Triple("卡齐娜", "Rock", "UI_AvatarIcon_Side_Kachina"),
        10000101 to Triple("基尼奇", "Grass", "UI_AvatarIcon_Side_Kinich"),
        10000102 to Triple("玛拉妮", "Water", "UI_AvatarIcon_Side_Mualani"),
        10000103 to Triple("希诺宁", "Rock", "UI_AvatarIcon_Side_Xilonen"),
        10000104 to Triple("恰斯卡", "Wind", "UI_AvatarIcon_Side_Chasca"),
        10000105 to Triple("欧洛伦", "Electric", "UI_AvatarIcon_Side_Olorun"),
        10000106 to Triple("玛薇卡", "Fire", "UI_AvatarIcon_Side_Mavuika"),
        10000107 to Triple("茜特菈莉", "Ice", "UI_AvatarIcon_Side_Citlali"),
        10000108 to Triple("蓝砚", "Wind", "UI_AvatarIcon_Side_Lanyan"),
        10000109 to Triple("梦见月瑞希", "Wind", "UI_AvatarIcon_Side_Mizuki"),
        10000110 to Triple("伊安珊", "Electric", "UI_AvatarIcon_Side_Iansan"),
        10000111 to Triple("瓦雷莎", "Electric", "UI_AvatarIcon_Side_Varesa"),
        10000112 to Triple("爱可菲", "Ice", "UI_AvatarIcon_Side_Escoffier"),
        10000113 to Triple("伊法", "Wind", "UI_AvatarIcon_Side_Ifa"),
        10000114 to Triple("丝柯克", "Ice", "UI_AvatarIcon_Side_SkirkNew"),
        10000115 to Triple("塔利雅", "Water", "UI_AvatarIcon_Side_Dahlia"),
        10000116 to Triple("伊涅芙", "Electric", "UI_AvatarIcon_Side_Ineffa"),
        10000119 to Triple("菈乌玛", "Grass", "UI_AvatarIcon_Side_Lauma"),
        10000120 to Triple("菲林斯", "Electric", "UI_AvatarIcon_Side_Flins"),
        10000121 to Triple("爱诺", "Water", "UI_AvatarIcon_Side_Aino"),
        10000122 to Triple("奈芙尔", "Grass", "UI_AvatarIcon_Side_Nefer"),
        10000123 to Triple("杜林", "Fire", "UI_AvatarIcon_Side_Durin"),
        10000124 to Triple("雅珂达", "Wind", "UI_AvatarIcon_Side_Jahoda"),
        10000901 to Triple("玛薇卡", "Fire", "UI_AvatarIcon_Side_Mavuika"),
        10000902 to Triple("胡桃", "Fire", "UI_AvatarIcon_Side_Hutao"),
        10000903 to Triple("伊涅芙", "Electric", "UI_AvatarIcon_Side_Ineffa"),
        10000904 to Triple("哥伦比娅", "Fire", "UI_AvatarIcon_Side_Columbina"),
        10000117 to Triple("奇偶·男性", "Fire", ""),
        10000118 to Triple("奇偶·女性", "Fire", ""),
        10000125 to Triple("哥伦比娅", "Water", ""),
        10000126 to Triple("兹白", "Rock", ""),
        10000127 to Triple("叶洛亚", "Rock", ""),
        10000128 to Triple("法尔伽", "Wind", ""),
        10000129 to Triple("洛恩", "Ice", ""),
        10000130 to Triple("莉奈娅", "Rock", ""),
        10000131 to Triple("尼可", "Fire", ""),
        10000132 to Triple("布伦妮", "Wind", ""),
        10000133 to Triple("桑多涅", "Ice", ""),
        10000136 to Triple("米提亚", "Electric", ""),
        10000137 to Triple("瓦列里", "Electric", ""),
        10000140 to Triple("沃雅妮莎", "Water", ""),
        10000143 to Triple("薇斯纳", "Wind", ""),
        10000147 to Triple("达妮卡", "Electric", ""),
        10000148 to Triple("阿罗夏", "Electric", ""),
        10000149 to Triple("安娜丝塔夏", "Ice", ""),
        10000150 to Triple("奥黛塔", "Ice", ""),
    )

    private val meta: Map<Int, Meta> = raw.mapValues { (_, v) ->
        Meta(v.first, E[v.second] ?: "?", v.third)
    }

    fun characterName(id: Int): String = meta[id]?.name ?: "角色 #$id"

    fun element(id: Int): String = meta[id]?.element ?: "?"

    fun iconName(id: Int): String = meta[id]?.iconName.orEmpty()

    fun known(id: Int): Boolean = meta.containsKey(id)

    /** 供「自定义队伍」选人：全部内置角色，按名字排序 */
    fun allCharacters(): List<Pair<Int, String>> = meta
        .map { (id, m) -> id to "${m.name}（${m.element}）" }
        .sortedBy { it.second }

    /* ---------------- 旅行者：元素随共鸣变化 ---------------- */

    /** characters.json 里 "10000005-502" 这类变体 key → 元素 */
    private val travelerVariants = mapOf(
        "10000005-501" to "None",
        "10000005-502" to "Fire",
        "10000005-503" to "Water",
        "10000005-504" to "Wind",
        "10000005-506" to "Rock",
        "10000005-507" to "Electric",
        "10000005-508" to "Grass",
        "10000007-701" to "None",
        "10000007-702" to "Fire",
        "10000007-703" to "Water",
        "10000007-704" to "Wind",
        "10000007-706" to "Rock",
        "10000007-707" to "Electric",
        "10000007-708" to "Grass",
    )

    /**
     * 旅行者元素。Enka 的 avatarId 可能是 "10000005-502"，也可能只给 10000005 +
     * skillDepotId（502/504/...）。两种都兼容；查不到时返回「可变」，不再硬写「风」。
     */
    fun travelerElement(avatarId: Int, rawId: String, skillDepotId: Int): String {
        if (avatarId != 10000005 && avatarId != 10000007) return element(avatarId)
        val key = rawId.takeIf { it.contains('-') }
            ?: if (skillDepotId > 0) "$avatarId-$skillDepotId" else ""
        val e = travelerVariants[key] ?: return "可变"
        return E[e] ?: "可变"
    }

    /* ---------------- fightProp 兼容解析 ---------------- */

    /** Enka 部分版本里 appendPropId / mainPropId 是字符串枚举，不是数字 */
    private val propNames = mapOf(
        "FIGHT_PROP_HP" to 2, "FIGHT_PROP_HP_PERCENT" to 3,
        "FIGHT_PROP_BASE_ATTACK" to 4, "FIGHT_PROP_ATTACK" to 5,
        "FIGHT_PROP_ATTACK_PERCENT" to 6, "FIGHT_PROP_BASE_DEFENSE" to 7,
        "FIGHT_PROP_DEFENSE" to 8, "FIGHT_PROP_DEFENSE_PERCENT" to 9,
        "FIGHT_PROP_CRITICAL" to 20, "FIGHT_PROP_CRITICAL_HURT" to 22,
        "FIGHT_PROP_CHARGE_EFFICIENCY" to 23, "FIGHT_PROP_HEAL_ADD" to 26,
        "FIGHT_PROP_HEALED_ADD" to 27, "FIGHT_PROP_ELEMENT_MASTERY" to 28,
        "FIGHT_PROP_PHYSICAL_SUB_HURT" to 29, "FIGHT_PROP_PHYSICAL_ADD_HURT" to 30,
        "FIGHT_PROP_FIRE_ADD_HURT" to 40, "FIGHT_PROP_ELEC_ADD_HURT" to 41,
        "FIGHT_PROP_WATER_ADD_HURT" to 42, "FIGHT_PROP_WIND_ADD_HURT" to 43,
        "FIGHT_PROP_ICE_ADD_HURT" to 44, "FIGHT_PROP_ROCK_ADD_HURT" to 45,
        "FIGHT_PROP_GRASS_ADD_HURT" to 46,
        "FIGHT_PROP_CUR_ATTACK" to 2001, "FIGHT_PROP_CUR_HP" to 2000,
        "FIGHT_PROP_CUR_DEFENSE" to 2002,
    )

    /** 把数字 / 数字字符串 / FIGHT_PROP_XXX 统一折成 ID */
    fun propId(v: Any?): Int = when (v) {
        is Number -> v.toInt()
        is String -> v.trim().toIntOrNull() ?: (propNames[v.trim().uppercase()] ?: 0)
        else -> 0
    }

    /** 圣遗物副词条：fightPropId → (中文名, 单次强化最大值, 通用权重) */
    private val subStats = mapOf(
        2 to Triple("生命值", 299.0, 0.20),
        3 to Triple("生命值%", 5.8, 0.45),
        5 to Triple("攻击力", 19.0, 0.30),
        6 to Triple("攻击力%", 5.8, 0.85),
        8 to Triple("防御力", 23.0, 0.18),
        9 to Triple("防御力%", 7.3, 0.35),
        20 to Triple("暴击率", 3.9, 1.00),
        22 to Triple("暴击伤害", 7.8, 1.00),
        23 to Triple("元素充能效率", 6.5, 0.55),
        26 to Triple("治疗加成", 4.5, 0.40),
        28 to Triple("元素精通", 23.0, 0.75),
        30 to Triple("物理伤害加成", 7.3, 0.60),
        40 to Triple("火伤加成", 5.8, 0.60),
        41 to Triple("雷伤加成", 5.8, 0.60),
        42 to Triple("水伤加成", 5.8, 0.60),
        43 to Triple("风伤加成", 5.8, 0.60),
        44 to Triple("冰伤加成", 5.8, 0.60),
        45 to Triple("岩伤加成", 5.8, 0.60),
        46 to Triple("草伤加成", 5.8, 0.60),
    )

    private val slots = mapOf(
        "EQUIP_BRACER" to "生之花", "EQUIP_NECKLACE" to "死之羽",
        "EQUIP_SHOES" to "时之沙", "EQUIP_RING" to "空之杯", "EQUIP_DRESS" to "理之冠",
    )

    fun slotName(equipType: String): String = slots[equipType] ?: "圣遗物"

    fun subStatName(id: Int): String = subStats[id]?.first ?: "词条#$id"

    /** 该词条在界面上是否要带 % 后缀 */
    fun isPercent(id: Int): Boolean = id in setOf(3, 6, 9, 20, 22, 23, 26, 29, 30, 40, 41, 42, 43, 44, 45, 46)

    /** 单条副词条折合「多少个满值 roll」，再乘权重。未知 ID 也给保守分，避免整件算 0 */
    fun rollScore(id: Int, value: Double): Double {
        val triple = subStats[id]
            ?: return (value / 10.0).coerceIn(0.0, 1.5) * 0.35
        val (_, max, weight) = triple
        if (max <= 0.0) return 0.0
        return (value / max).coerceIn(0.0, 2.0) * weight
    }
}
