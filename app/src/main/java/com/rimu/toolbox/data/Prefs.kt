package com.rimu.toolbox.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 极简本地存储。只存设置、UID、Cookie 与计算历史。
 *
 * 0.2.43：按存放内容分到不同目录（见 AppStorage）：
 * 配置 → config/，UID → uid/，Cookie → cookies/，
 * 玩家昵称与深渊信息 → userinfo/。对外 API 与全局 Compose 状态保持不变。
 * 注意：Cookie 等同账号凭证，明文存于应用私有目录，仅本机可读、不会上传。
 */
object Prefs {
    private const val FILE = "rimu_prefs"

    /** 按 key 路由到对应目录的 JSON 文件 */
    private fun store(k: String): JsonStore = when (k) {
        "uids", "uid" -> AppStorage.uidStore
        "accounts" -> AppStorage.cookiesStore
        "uid_names", "playerinfo", "passport_uids" -> AppStorage.userinfoStore
        else -> AppStorage.configStore
    }

    /** 0.2.43：把旧版 shared_prefs/rimu_prefs.xml 的内容迁到新目录，只迁一次 */
    private fun migrate(ctx: Context) {
        val old = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val all = old.all
        if (all.isEmpty()) return
        val groups = HashMap<JsonStore, MutableMap<String, Any?>>()
        all.forEach { (k, v) ->
            val st = store(k)
            if (st.contains(k)) return@forEach
            groups.getOrPut(st) { LinkedHashMap() }[k] = v
        }
        groups.forEach { (st, entries) ->
            st.edit { o -> entries.forEach { (k, v) -> if (v != null) o.put(k, v) } }
        }
    }

    fun init(ctx: Context) {
        AppStorage.init(ctx)
        migrate(ctx)
        // 0.2.10：同步全局状态初值，保证主题页开关一改主界面立即重组
        floatingTabState.value = bool("floating_tab", false)
        // 0.2.20：主题设置重构，全部走「全局 Compose 状态 + sp 双写」，
        // 设置页一改，RimuTheme 立即重组，不用退出页面再进。
        themeModeState.intValue = int("theme_mode", 0)
        dynamicColorState.value = bool("dynamic_color", false)
        themeColorState.value = str("theme_color", "blue")
        // 0.2.27：模糊已在 0.2.25 / 0.2.26 修好层级与位置、不再闪退，
        // 用户确认「App 重启后模糊会自动关闭」需要修复 → 撤销会话态安全网，
        // 启动直接读持久化值；设置页写入仍是全局 Compose 状态 + sp 双写。
        blurEffectState.value = bool("blur_effect", false)
        customColorsState.value = bool("custom_colors", true)
        pureBlackState.value = bool("pure_black", false)
        paletteStyleState.value = str("palette_style", "TonalSpot")
        colorSpecState.value = str("color_spec", "Spec2021")
        if (!AppStorage.configStore.contains("home_ids")) homeIds = ToolCatalog.defaultHomeIds()
        if (!AppStorage.configStore.contains("home_sections")) homeSections = HomeSections.defaults()
        // 0.2.1 迁移：旧版单 UID → 多 UID 列表
        if (!AppStorage.uidStore.contains("uids")) {
            val old = store("uid").read().optString("uid", "")
            uids = if (old.isNotBlank()) listOf(old) else emptyList()
        }
    }

    private fun str(k: String, d: String = "") = try {
        store(k).read().opt(k)?.toString() ?: d
    } catch (_: Throwable) { d }
    private fun bool(k: String, d: Boolean = true) = try {
        when (val v = store(k).read().opt(k)) {
            is Boolean -> v
            is String -> v.toBooleanStrictOrNull() ?: d
            else -> d
        }
    } catch (_: Throwable) { d }
    private fun int(k: String, d: Int = 0) = try {
        when (val v = store(k).read().opt(k)) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: d
            else -> d
        }
    } catch (_: Throwable) { d }
    private fun put(k: String, v: Any?) {
        if (v == null) return
        store(k).edit { o -> o.put(k, v) }
    }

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

    // ---- 0.2.20：主题设置（照搬 InstallerX Revived 主题章节，排除四项）----
    // 全部用全局状态 + sp 双写，避免「设置改了但界面不重组」。
    val themeModeState = mutableIntStateOf(0)          // 0 跟随系统 / 1 浅色 / 2 深色
    val dynamicColorState = mutableStateOf(false)      // 动态颜色（基于壁纸）
    val customColorsState = mutableStateOf(true)       // 0.2.22 自定义颜色（Miuix Monet 总开关）
    val themeColorState = mutableStateOf("blue")       // 手动主题色 key
    val blurEffectState = mutableStateOf(false)        // 模糊效果（顶栏 / 底栏）
    val pureBlackState = mutableStateOf(false)         // 0.2.21 纯黑背景
    val paletteStyleState = mutableStateOf("TonalSpot")// 0.2.21 调色板样式
    val colorSpecState = mutableStateOf("Spec2021")    // 0.2.21 颜色规格

    var themeMode: Int
        get() = int("theme_mode", 0)
        set(v) { put("theme_mode", v); themeModeState.intValue = v }

    var dynamicColor: Boolean
        get() = bool("dynamic_color", false)
        set(v) { put("dynamic_color", v); dynamicColorState.value = v }

    var customColors: Boolean
        get() = bool("custom_colors", true)
        set(v) { put("custom_colors", v); customColorsState.value = v }

    var themeColor: String
        get() = str("theme_color", "blue")
        set(v) { put("theme_color", v); themeColorState.value = v }

    var blurEffect: Boolean
        get() = bool("blur_effect", false)
        set(v) { put("blur_effect", v); blurEffectState.value = v }

    var pureBlack: Boolean
        get() = bool("pure_black", false)
        set(v) { put("pure_black", v); pureBlackState.value = v }

    var paletteStyle: String
        get() = str("palette_style", "TonalSpot")
        set(v) { put("palette_style", v); paletteStyleState.value = v }

    var colorSpec: String
        get() = str("color_spec", "Spec2021")
        set(v) { put("color_spec", v); colorSpecState.value = v }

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

    // ---- 0.3：通行证 UID 与统一选择状态 ----
    /** 通行证账号下的绑定角色 UID（由米游社 getUserGameRolesByStoken 读出，单独存不并进展柜列表） */
    var passportUids: List<PassportUid>
        get() {
            val arr = JSONArray(str("passport_uids", "[]"))
            return (0 until arr.length()).mapNotNull {
                val o = arr.optJSONObject(it) ?: return@mapNotNull null
                val uid = o.optString("uid")
                if (uid.isBlank()) null
                else PassportUid(uid, o.optString("aid"), o.optString("region"),
                    o.optString("nickname"))
            }
        }
        set(v) = put("passport_uids", JSONArray().apply {
            v.forEach { put(JSONObject().put("uid", it.uid).put("aid", it.aid)
                .put("region", it.region).put("nickname", it.nickname)) }
        }.toString())

    /** UID 管理里两类条目的合并排布顺序（只记 key，不合并条目内容） */
    var uidOrder: List<String>
        get() {
            val arr = JSONArray(str("uid_order", "[]"))
            return (0 until arr.length()).map { arr.getString(it) }
        }
        set(v) = put("uid_order", JSONArray().apply { v.forEach { put(it) } }.toString())

    /** 当前选中的条目 key；空 = 未按新口径选过，回落到原 activeUid 对应的展柜 UID */
    var activeKey: String get() = str("active_key"); set(v) = put("active_key", v)

    /** 展柜 UID 与通行证 UID 并存、**不合并**；顺序遵循 UID 管理里的排布 */
    fun uidEntries(): List<UidEntry> {
        val natural = buildList {
            uids.forEach { u -> add(UidEntry.showcase(u) to uidName(u)) }
            passportUids.forEach { p ->
                add(UidEntry.passport(p.uid, p.aid).copy(region = p.region) to p.nickname)
            }
        }.map { (e, name) -> e.copy(nickname = name) }
        val order = uidOrder
        if (order.isEmpty()) return natural
        val byKey = natural.associateBy { it.key }
        val seen = HashSet<String>()
        val out = ArrayList<UidEntry>()
        order.forEach { k -> byKey[k]?.let { if (seen.add(k)) out.add(it) } }
        natural.forEach { if (seen.add(it.key)) out.add(it) }
        return out
    }

    fun currentEntry(): UidEntry? {
        val all = uidEntries()
        all.firstOrNull { it.key == activeKey }?.let { return it }
        val old = uids.getOrNull(activeUid)
        if (old != null) all.firstOrNull { !it.isPassport && it.uid == old }?.let { return it }
        return all.firstOrNull()
    }

    /** 切换 UID：展柜条目同步兼容旧 activeUid，通行证条目只改 activeKey */
    fun selectEntry(key: String) {
        activeKey = key
        val e = uidEntries().firstOrNull { it.key == key } ?: return
        if (!e.isPassport) {
            val i = uids.indexOf(e.uid)
            if (i >= 0) activeUid = i
        }
    }

    fun entryByUid(uid: String): UidEntry? {
        val all = uidEntries()
        return all.firstOrNull { it.key == activeKey && it.uid == uid }
            ?: all.firstOrNull { !it.isPassport && it.uid == uid }
            ?: all.firstOrNull { it.uid == uid }
    }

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
                // 兼容 0.2.42 及以前的 {name, cookie} 结构：旧 name 当昵称，AID 留空
                SignAccount(
                    aid = o.optString("aid"),
                    nickname = o.optString("nickname").ifBlank { o.optString("name") },
                    cookie = o.optString("cookie"),
                )
            }
        }
        set(v) = put("accounts", JSONArray().apply {
            v.forEach {
                put(JSONObject()
                    .put("aid", it.aid)
                    .put("nickname", it.nickname)
                    .put("cookie", it.cookie))
            }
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
