package com.rimu.toolbox.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 极简本地存储。只存设置、UID、Cookie 与计算历史。
 * 注意：Cookie 等同账号凭证，当前明文存于应用私有目录，仅本机可读、不会上传。
 */
object Prefs {
    private const val FILE = "rimu_prefs"
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        // 0.2.10：同步全局状态初值，保证主题页开关一改主界面立即重组
        floatingTabState.value = sp.getBoolean("floating_tab", false)
        if (!sp.contains("home_ids")) homeIds = ToolCatalog.defaultHomeIds()
        if (!sp.contains("home_sections")) homeSections = HomeSections.defaults()
        // 0.2.1 迁移：旧版单 UID → 多 UID 列表
        if (!sp.contains("uids")) {
            val old = sp.getString("uid", "").orEmpty()
            uids = if (old.isNotBlank()) listOf(old) else emptyList()
        }
    }

    private fun str(k: String, d: String = "") = sp.getString(k, d) ?: d
    private fun bool(k: String, d: Boolean = true) = sp.getBoolean(k, d)
    private fun int(k: String, d: Int = 0) = sp.getInt(k, d)
    private fun put(k: String, v: Any?) = sp.edit().apply {
        when (v) {
            is String -> putString(k, v)
            is Boolean -> putBoolean(k, v)
            is Int -> putInt(k, v)
        }
    }.apply()

    // ---- 首页卡片显隐 ----
    var showQuote: Boolean get() = bool("show_quote"); set(v) = put("show_quote", v)
    var showNews: Boolean get() = bool("show_news"); set(v) = put("show_news", v)
    var showSign: Boolean get() = bool("show_sign"); set(v) = put("show_sign", v)

    // ---- 常用功能（0.2.6 起上限 8）----
    var homeIds: List<String>
        get() {
            val arr = JSONArray(str("home_ids", "[]"))
            return (0 until arr.length()).map { arr.getString(it) }
        }
        set(v) = put("home_ids", JSONArray().apply { v.forEach { put(it) } }.toString())

    // ---- 0.2.6：首页板块排序（勾选 = 显示，顺序 = 首页渲染顺序）----
    var homeSections: List<HomeSection>
        get() {
            val arr = JSONArray(str("home_sections", "[]"))
            if (arr.length() == 0) return HomeSections.defaults()
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                HomeSection(o.optString("id"), o.optBoolean("on", true))
            }
        }
        set(v) = put("home_sections", JSONArray().apply {
            v.forEach { put(JSONObject().put("id", it.id).put("on", it.on)) }
        }.toString())

    // ---- 0.2.6：悬浮 Tab 栏（默认关闭）----
    // 0.2.10：之前只是普通 sp 属性，主题页 Switch 写入后主界面不一定重组，
    // 表现为「开了悬浮却还是通栏底栏」。改成全局 Compose 状态 + sp 双写。
    val floatingTabState = mutableStateOf(false)
    var floatingTab: Boolean
        get() = bool("floating_tab", false)
        set(v) {
            put("floating_tab", v)
            floatingTabState.value = v
        }

    // ---- 0.2.11：空荧酒馆悬浮窗尺寸（只记大小、不记位置）----
    var mapWidthDp: Int get() = int("map_w", 360); set(v) = put("map_w", v)
    var mapHeightDp: Int get() = int("map_h", 520); set(v) = put("map_h", v)
    fun resetMapSize() { put("map_w", 360); put("map_h", 520) }

    // ---- 0.2.15：悬浮窗层级（默认 TYPE_APPLICATION_OVERLAY，桌面可见但层级最高）----
    // 开启后降到 TYPE_APPLICATION_PANEL（应用窗口层），不再遮挡系统 toast / 自由小窗。
    // 代价：需保持日暮工具箱在前台或小窗中，App 完全退后台时窗口随 Activity 隐藏。
    var mapAvoidOverlay: Boolean
        get() = bool("map_avoid_overlay", false)
        set(v) = put("map_avoid_overlay", v)

    // ---- 0.2.6：UID → 游戏内昵称（Enka 查询成功后自动写入）----
    var uidNames: Map<String, String>
        get() {
            val o = JSONObject(str("uid_names", "{}"))
            return o.keys().asSequence().associateWith { o.optString(it, "") }
        }
        set(v) = put("uid_names", JSONObject().apply {
            v.forEach { (k, name) -> put(k, name) }
        }.toString())

    fun uidName(uid: String): String = try {
        JSONObject(str("uid_names", "{}")).optString(uid, "")
    } catch (e: Exception) { "" }

    fun setUidName(uid: String, name: String) {
        if (uid.isBlank() || name.isBlank()) return
        val m = uidNames.toMutableMap()
        m[uid] = name
        uidNames = m
    }

    // ---- 主题：0 跟随系统 / 1 浅色 / 2 深色 ----
    var themeMode: Int get() = int("theme_mode", 0); set(v) = put("theme_mode", v)

    // ---- 0.2.2：资讯数据源（后期换成自己的服务器地址即可，留空用仓库默认）----
    var newsUrl: String get() = str("news_url"); set(v) = put("news_url", v.trim())

    // ---- 0.2.3：首页「启动原神」默认客户端（空 = 检测到多个时每次询问）----
    var defaultLaunchPkg: String get() = str("default_launch_pkg")
        set(v) = put("default_launch_pkg", v.trim())

    // ---- 账户：多 UID ----
    var uids: List<String>
        get() {
            val arr = JSONArray(str("uids", "[]"))
            return (0 until arr.length()).map { arr.getString(it) }
        }
        set(v) = put("uids", JSONArray().apply { v.forEach { put(it) } }.toString())

    var activeUid: Int get() = int("active_uid", 0); set(v) = put("active_uid", v)

    /** 兼容旧调用：读 = 当前选中的 UID；写 = 替换当前项，列表为空则新增 */
    var uid: String
        get() = uids.getOrNull(activeUid) ?: ""
        set(v) {
            val list = uids.toMutableList()
            if (list.isEmpty()) {
                if (v.isNotBlank()) { list.add(v); activeUid = 0 }
            } else {
                val i = activeUid.coerceIn(0, list.lastIndex)
                list[i] = v
            }
            uids = list
            put("uid", v)
        }

    var activeAccount: Int get() = int("active_account", 0); set(v) = put("active_account", v)

    var accounts: List<SignAccount>
        get() {
            val arr = JSONArray(str("accounts", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SignAccount(o.optString("name"), o.optString("cookie"))
            }
        }
        set(v) = put("accounts", JSONArray().apply {
            v.forEach { put(JSONObject().put("name", it.name).put("cookie", it.cookie)) }
        }.toString())

    // ---- 材料计算器历史 ----
    var history: List<HistoryRecord>
        get() {
            val arr = JSONArray(str("history", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                HistoryRecord(o.optLong("id"), o.optString("title"), o.optString("detail"), o.optString("time"))
            }
        }
        set(v) = put("history", JSONArray().apply {
            v.forEach {
                put(JSONObject().put("id", it.id).put("title", it.title)
                    .put("detail", it.detail).put("time", it.time))
            }
        }.toString())
}
