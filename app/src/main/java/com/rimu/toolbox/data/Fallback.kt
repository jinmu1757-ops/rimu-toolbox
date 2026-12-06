package com.rimu.toolbox.data

/** 网络不可用、接口改版、被限流时的内置兜底数据，保证 App 不白屏 */
object Fallback {

    val news = listOf(
        NewsItem("「地脉移涌」活动：「藏金之花」「启示之花」双倍掉落", "2026/12/05", "00000002", category = "活动"),
        NewsItem("她的「枷锁」、她的「慈爱」——安娜丝塔夏轶事", "2026/12/05", "00000001", category = "资讯"),
        NewsItem("7.2 版本活动祈愿预告", "2026/11/23", "00000003", category = "公告"),
    )

    val panel = EnkaPanel(
        nickname = "旅行者（离线示例）",
        level = 60,
        worldLevel = 8,
        abyss = "12-3",
        ttlSeconds = 300,
        characters = listOf(
            EnkaCharacter(10000002, "神里绫华", 90, 90, 5, 42.6, 88, 30, 0),
            EnkaCharacter(10000050, "雷电将军", 90, 90, 5, 38.2, 84, 27, 2),
            EnkaCharacter(10000046, "枫原万叶", 90, 80, 4, 35.1, 79, 24, 0),
        ),
    )

    val releases = listOf(
        ReleaseInfo(
            tag = "v0.2.1",
            name = "0.2.1 · 数据接入修订",
            body = "· 米游社官方资讯接入（多端点回退）\n· Enka 完整角色名与元素表，修正希格雯等 ID\n· 圣遗物逐件评分\n· 评分板块 6 个独立页面\n· 多 UID 保存与切换\n· GitHub 更新日志与检查更新\n· 缓存 + 内置离线兜底",
            publishedAt = "2026-12-06",
            htmlUrl = "https://github.com/jinmu1757-ops/rimu-toolbox/releases",
            apkUrl = "",
        ),
    )

    val USAGE = """
日暮工具箱 · 0.2.1

【数据从哪来】
· 官方资讯：米游社原神官方板块（公告 + 活动 + 资讯），点条目跳米游社 App，没装则走浏览器。
· 评分板块 6 个功能：Enka.Network 公开接口，只需 UID，不需要登录、不碰账号。
· 更新日志 / 检查更新：本仓库 GitHub Releases。

【多个 UID】
账户设置里可保存多个 UID，点击列表项切换当前 UID；评分页顶部「切换 UID」也能快速换号。查询会自动记住当前使用的 UID。

【离线与限流】
所有请求都带缓存。断网、接口改版或被限流时，优先展示上次成功的数据，再退到内置示例；页面会标「实时 / 缓存 / 离线」，并显示具体失败原因。Enka 同 UID 至少间隔 5 分钟才重新请求。

【米哈游通行证】
账户设置 →「App 内登录」会打开官方登录页，登录成功后只在本机保存 Cookie，不会上传到任何服务器。0.2 版本不会用它发起签到或任何账号请求，签到与树脂同步留到 0.3。Cookie 等同账号凭证，请自行保管，别截图外发。

【评分说明】
角色综合评分与圣遗物评分是社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），不是官方数据，仅供横向参考。角色名依据 Enka 官方角色表内置，未收录的新角色会显示「角色 #ID」。
"""
}
