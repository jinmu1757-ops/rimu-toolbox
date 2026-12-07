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
            tag = "v0.2.9",
            name = "0.2.9 · 悬浮底栏 / 资讯 16:9 / 澎湃加载圈",
            body = "· 悬浮底栏背景彻底修复：Miuix Scaffold 只要声明了 bottomBar 槽就会画底栏背景，现在悬浮模式完全不传该参数（拆成两个 Scaffold 调用）\n· 首页资讯封面改为 16:9 横幅（图在上、标题日期在下），前 2 条与展开的 6 条封面在进首页时一并预取进内存缓存，展开不再重新加载\n· 加载圈按 HyperCeiler 作用域页截图重做澎湃 OS 样式：完整细圆环 + 圆心实心点 + 同色亮短弧旋转，去掉渐变弧与粗轨道\n· 全项目组件体检：主界面 0 个 material3 / 原生控件 import，Text/Card/Button/Switch/Checkbox/Scaffold/NavigationBar 等均为 Miuix 官方组件\n· 启动原神按钮改用 Miuix 官方 FloatingActionButton（原为 Box+shadow+clip+clickable 自绘胶囊）\n· 悬浮底栏修复：Miuix Scaffold 会为 bottomBar 槽绘制整条 surface 背景，悬浮模式现在让槽位留空，FloatingNavigationBar 改为叠加在 content 上，背后不再有背景条\n· 常用功能排序顶栏 ✕ / ✓ 改为无背景纯文字（Miuix Text + 无 indication clickable），对齐 HyperLyric 图 2\n· 空荧酒馆悬浮窗去掉系统默认方块按钮，改按 Miuix 主色/圆角/按压缩放绘制（系统级 WindowManager 窗口只能承载 View，Miuix 无 View 版控件）\n· 修复养成计算器打开就自动查看安柏：URL 里的 aid=10000021 正是安柏 avatarId，已移除\n· 资讯「更多」不再套娃：改用 mihoyobbs://home?game_id=2 直接进米游社原神专栏\n· 二级页面导航栏沉浸：窗口底色改为运行时跟随 Miuix surface，不再写死浅色\n· 加载圈换成 MIUI / HyperCeiler 风格渐变旋转环（轨道 + 渐变弧 + 呼吸缩放）\n· 主题设置改用 Miuix 官方锚定下拉 WindowListPopup（InstallerX 同款）\n· 悬浮 Tab 栏改用官方 FloatingNavigationBar，开关即时生效\n· 排序组件：整行可点切换、Miuix Checkbox 动画与触感、长按跟手拖拽 + 跨行触感",
            publishedAt = "2026-12-06",
            htmlUrl = "https://github.com/jinmu1757-ops/rimu-toolbox/releases",
            apkUrl = "",
        ),
    )

    val USAGE = """
日暮工具箱 · 0.2.9

【首页下拉刷新】
在首页列表顶部向下拉，出现「松开即可刷新」后松手，会一次刷新：官方资讯、签到状态、树脂与探索派遣详情。
资讯卡右上角「刷新」只刷新资讯；「实时状态」卡里的「刷新」只刷新树脂 / 探索派遣；两者互不影响，也不会动签到状态。

【实时状态 · 占位】
资讯上方的「实时状态」卡片展示原粹树脂、恢复至满、探索派遣、派遣详情四项，当前为占位数据；0.3 版本接入实时接口（需通行证 Cookie 与 DS 签名），刷新时会更新「上次刷新」时间。

【资讯折叠】
资讯默认只显示最新 2 条，其余收进底部「展开其余 N 条资讯」栏，点一下展开 / 收起。展开后按钮会随内容落到最下端；「更多 ›」小字按钮也在展开内容的最下端、收起栏上方，点它进米游社官方板块。

【登录渠道】
更多 → 账户设置 →「App 内登录获取 Cookie」会先弹出一个底部面板，让你选「国内 · 米游社通行证」或「国际服 · 原有入口」。原有 account.mihoyo.com 入口保留不删，国内新增 user.miyoushe.com。选完在 App 内 WebView 登录，Cookie 只存本机；抓 Cookie 时国内 / 国际两组域都会扫，避免漏抓。

【启动原神】
首页右下角有「启动原神」悬浮按钮。只装一个客户端会直接启动；同时装了官方 / B站 / 小米 / 国际服 / 官方云·原神 / 国际服云·原神等多个时，会弹底部面板问你启动哪个，可勾选「同时设为默认」。
以后想改，去「更多 → 个性化 → 默认启动原神」，也能设回「每次询问」。默认应用被卸载后会自动重新询问。

【数据从哪来】
· 官方资讯：米游社原神官方板块（公告 + 活动 + 资讯），点条目跳米游社 App，没装则走浏览器。
  接口全部不可用时会自动改读远程 JSON 数据快照，可在「更多 → 数据源设置」换成自己的服务器地址。
· 评分板块 6 个功能：Enka.Network 公开接口，只需 UID，不需要登录、不碰账号。
· 更新日志 / 检查更新：本仓库 GitHub Releases。

【角色图标与封面】
角色评分 / 角色展柜 / 角色伤害 / 配队选人里会加载**正脸**图标（不再用侧脸），
按 enka.network → ambr.top → yatta.moe 顺序回退，加载失败显示文字占位。
资讯列表会显示每条资讯自带的封面图，没有封面时才回退到分类色块。

【多个 UID】
账户设置里可保存多个 UID，点击列表项切换当前 UID；评分页顶部「切换 UID」也能快速换号。查询会自动记住当前使用的 UID。

【离线与限流】
所有请求都带缓存。断网、接口改版或被限流时，优先展示上次成功的数据，再退到内置示例；页面会标「实时 / 缓存 / 离线」，并显示具体失败原因。Enka 同 UID 至少间隔 5 分钟才重新请求。

【米哈游通行证】
通行证账号 →「App 内登录获取 Cookie」会先用底部面板询问登录渠道（国内米游社 / 国际服原有入口），再打开对应官方登录页。登录成功后只在本机保存 Cookie，不会上传到任何服务器。0.2 版本不会用它发起签到或任何账号请求，签到与树脂同步留到 0.3。Cookie 等同账号凭证，请自行保管，别截图外发。

【评分说明】
角色综合评分与圣遗物评分是社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），不是官方数据，仅供横向参考。角色名依据 Enka 官方角色表内置，未收录的新角色会显示「角色 #ID」。
"""
}
