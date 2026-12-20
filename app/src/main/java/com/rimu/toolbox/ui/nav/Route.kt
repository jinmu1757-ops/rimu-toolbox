package com.rimu.toolbox.ui.nav

import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * 每个 Route 就是一个「独立页面」的标签。
 * 用 data object / data class 保证 equals 与 toString 稳定（NavDisplay 用它做 contentKey）。
 *
 * 这里不写 @Serializable：本项目用 navBackStackOf 建内存栈，
 * 不需要 kotlinx-serialization 插件，也不需要在进程死亡后恢复页面栈。
 */
sealed interface Route : NavKey {
    /** 三 Tab 主界面（HorizontalPager） */
    data object Main : Route

    data object HomeSettings : Route
    data object Theme : Route
    data object History : Route

    /** 0.2.6：UID 管理 / 通行证账号拆成两个独立页面 */
    data object UidManage : Route
    data object PassportAccount : Route
    /** 0.2.42 后续补丁：展柜 UID（手动添加的 UID / 刷新与删除） */
    data object ShowcaseUid : Route

    /** 0.2 新增：App 内米哈游通行证登录；0.2.5 起带渠道（国内 / 国际服） */
    data class Login(val channel: String) : Route

    /** 0.2.1：评分板块 6 个功能各自独立成页，mode 决定页面标题与内容侧重 */
    data class EnkaPanel(val mode: String) : Route

    /** 0.2 新增：GitHub 更新日志 / 使用说明 */
    data object Changelog : Route
    data object Usage : Route

    /** 0.2.2：资讯数据源设置（为后期服务器下发数据预留） */
    data object DataSource : Route

    /** 0.2.3：个性化 → 默认启动原神 App */
    data object LaunchApp : Route

    data class FullMap(val url: String) : Route

    /** 功能占位页：标题 + 描述由入口传入 */
    data class Placeholder(val name: String, val desc: String) : Route
}
