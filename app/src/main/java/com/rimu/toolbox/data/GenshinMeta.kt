package com.rimu.toolbox.data

/**
 * 本地角色元数据（依据 Enka.Network 官方 store/characters.json 的 avatarId 整理）。
 *
 * 0.2.1 修正：
 *  - 旧表从 10000081 起整体错位，把芙宁娜标成了希格雯等。
 *    完整重建 120 个纯数字 ID 的中文名与元素。希格雯正确 ID 是 10000095。
 *  - 圣遗物副词条的 fightPropId 旧表也错位（攻击力% 实际是 6 不是 30），
 *    导致圣遗物评分几乎全为 0，这里一并改正。
 */
object GenshinMeta {

    data class Meta(val name: String, val element: String)

    private val E = mapOf(
        "Ice" to "冰", "Water" to "水", "Fire" to "火", "Electric" to "雷",
        "Wind" to "风", "Rock" to "岩", "Grass" to "草",
    )

    private val raw = mapOf(
        10000002 to ("神里绫华" to "Ice"), 10000003 to ("琴" to "Wind"),
        10000005 to ("空" to "Wind"), 10000006 to ("丽莎" to "Electric"),
        10000007 to ("荧" to "Wind"), 10000014 to ("芭芭拉" to "Water"),
        10000015 to ("凯亚" to "Ice"), 10000016 to ("迪卢克" to "Fire"),
        10000020 to ("雷泽" to "Electric"), 10000021 to ("安柏" to "Fire"),
        10000022 to ("温迪" to "Wind"), 10000023 to ("香菱" to "Fire"),
        10000024 to ("北斗" to "Electric"), 10000025 to ("行秋" to "Water"),
        10000026 to ("魈" to "Wind"), 10000027 to ("凝光" to "Rock"),
        10000029 to ("可莉" to "Fire"), 10000030 to ("钟离" to "Rock"),
        10000031 to ("菲谢尔" to "Electric"), 10000032 to ("班尼特" to "Fire"),
        10000033 to ("达达利亚" to "Water"), 10000034 to ("诺艾尔" to "Rock"),
        10000035 to ("七七" to "Ice"), 10000036 to ("重云" to "Ice"),
        10000037 to ("甘雨" to "Ice"), 10000038 to ("阿贝多" to "Rock"),
        10000039 to ("迪奥娜" to "Ice"), 10000041 to ("莫娜" to "Water"),
        10000042 to ("刻晴" to "Electric"), 10000043 to ("砂糖" to "Wind"),
        10000044 to ("辛焱" to "Fire"), 10000045 to ("罗莎莉亚" to "Ice"),
        10000046 to ("胡桃" to "Fire"), 10000047 to ("枫原万叶" to "Wind"),
        10000048 to ("烟绯" to "Fire"), 10000049 to ("宵宫" to "Fire"),
        10000050 to ("托马" to "Fire"), 10000051 to ("优菈" to "Ice"),
        10000052 to ("雷电将军" to "Electric"), 10000053 to ("早柚" to "Wind"),
        10000054 to ("珊瑚宫心海" to "Water"), 10000055 to ("五郎" to "Rock"),
        10000056 to ("九条裟罗" to "Electric"), 10000057 to ("荒泷一斗" to "Rock"),
        10000058 to ("八重神子" to "Electric"), 10000059 to ("鹿野院平藏" to "Wind"),
        10000060 to ("夜兰" to "Water"), 10000061 to ("绮良良" to "Grass"),
        10000062 to ("埃洛伊" to "Ice"), 10000063 to ("申鹤" to "Ice"),
        10000064 to ("云堇" to "Rock"), 10000065 to ("久岐忍" to "Electric"),
        10000066 to ("神里绫人" to "Water"), 10000067 to ("柯莱" to "Grass"),
        10000068 to ("多莉" to "Electric"), 10000069 to ("提纳里" to "Grass"),
        10000070 to ("妮露" to "Water"), 10000071 to ("赛诺" to "Electric"),
        10000072 to ("坎蒂丝" to "Water"), 10000073 to ("纳西妲" to "Grass"),
        10000074 to ("莱依拉" to "Ice"), 10000075 to ("流浪者" to "Wind"),
        10000076 to ("珐露珊" to "Wind"), 10000077 to ("瑶瑶" to "Grass"),
        10000078 to ("艾尔海森" to "Grass"), 10000079 to ("迪希雅" to "Fire"),
        10000080 to ("米卡" to "Ice"), 10000081 to ("卡维" to "Grass"),
        10000082 to ("白术" to "Grass"), 10000083 to ("琳妮特" to "Wind"),
        10000084 to ("林尼" to "Fire"), 10000085 to ("菲米尼" to "Ice"),
        10000086 to ("莱欧斯利" to "Ice"), 10000087 to ("那维莱特" to "Water"),
        10000088 to ("夏洛蒂" to "Ice"), 10000089 to ("芙宁娜" to "Water"),
        10000090 to ("夏沃蕾" to "Fire"), 10000091 to ("娜维娅" to "Rock"),
        10000092 to ("嘉明" to "Fire"), 10000093 to ("闲云" to "Wind"),
        10000094 to ("千织" to "Rock"), 10000095 to ("希格雯" to "Water"),
        10000096 to ("阿蕾奇诺" to "Fire"), 10000097 to ("赛索斯" to "Electric"),
        10000098 to ("克洛琳德" to "Electric"), 10000099 to ("艾梅莉埃" to "Grass"),
        10000100 to ("卡齐娜" to "Rock"), 10000101 to ("基尼奇" to "Grass"),
        10000102 to ("玛拉妮" to "Water"), 10000103 to ("希诺宁" to "Rock"),
        10000104 to ("恰斯卡" to "Wind"), 10000105 to ("欧洛伦" to "Electric"),
        10000106 to ("玛薇卡" to "Fire"), 10000107 to ("茜特菈莉" to "Ice"),
        10000108 to ("蓝砚" to "Wind"), 10000109 to ("梦见月瑞希" to "Wind"),
        10000110 to ("伊安珊" to "Electric"), 10000111 to ("瓦雷莎" to "Electric"),
        10000112 to ("爱可菲" to "Ice"), 10000113 to ("伊法" to "Wind"),
        10000114 to ("丝柯克" to "Ice"), 10000115 to ("塔利雅" to "Water"),
        10000116 to ("伊涅芙" to "Electric"), 10000119 to ("菈乌玛" to "Grass"),
        10000120 to ("菲林斯" to "Electric"), 10000121 to ("爱诺" to "Water"),
        10000122 to ("奈芙尔" to "Grass"), 10000123 to ("杜林" to "Fire"),
        10000124 to ("雅珂达" to "Wind"),
        10000901 to ("玛薇卡" to "Fire"), 10000902 to ("胡桃" to "Fire"),
        10000903 to ("伊涅芙" to "Electric"), 10000904 to ("哥伦比娅" to "Fire"),
    )

    private val meta: Map<Int, Meta> = raw.mapValues { (_, v) ->
        Meta(v.first, E[v.second] ?: "?")
    }

    fun characterName(id: Int): String = meta[id]?.name ?: "角色 #$id"

    fun element(id: Int): String = meta[id]?.element ?: "?"

    fun known(id: Int): Boolean = meta.containsKey(id)

    /** 元素共鸣：同元素 ≥2 人时触发 */
    fun resonanceOf(ids: List<Int>): List<String> {
        val counts = ids.map { element(it) }
            .filter { it != "?" }
            .groupingBy { it }.eachCount()
        return counts.filter { it.value >= 2 }
            .map { "${it.key}元素共鸣（${it.value} 人）" }
            .sorted()
    }

    /**
     * 圣遗物副词条 fightPropId → (中文名, 单次强化最大值, 通用权重)。
     * 这些才是游戏里真实的 ID：攻击力% 是 6 不是 30；30 是物理伤害加成。
     */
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

    /** 装备部位 */
    private val slots = mapOf(
        "EQUIP_BRACER" to "生之花", "EQUIP_NECKLACE" to "死之羽",
        "EQUIP_SHOES" to "时之沙", "EQUIP_RING" to "空之杯", "EQUIP_DRESS" to "理之冠",
    )

    fun slotName(equipType: String): String = slots[equipType] ?: "圣遗物"

    fun subStatName(id: Int): String = subStats[id]?.first ?: "词条#$id"

    /** 该词条在界面上是否要带 % 后缀 */
    fun isPercent(id: Int): Boolean = id in setOf(3, 6, 9, 20, 22, 23, 26, 30, 40, 41, 42, 43, 44, 45, 46)

    /** 单条副词条折合「多少个满值 roll」，再乘权重。未知 ID 也给一个保守分，避免整件算 0 */
    fun rollScore(id: Int, value: Double): Double {
        val triple = subStats[id]
            ?: return (value / 10.0).coerceIn(0.0, 1.5) * 0.35
        val (_, max, weight) = triple
        if (max <= 0.0) return 0.0
        return (value / max).coerceIn(0.0, 2.0) * weight
    }
}
