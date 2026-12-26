package com.rimu.toolbox.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 0.2.43：统一文件存放位置。
 *
 * 外部存储（/storage/emulated/0/Android/data/com.rimu.toolbox/）：
 *  - cache/icon/artifact/      圣遗物图标缓存
 *  - cache/icon/characters/    角色图标缓存
 *  - cache/information/        资讯图片与内容缓存
 *  - cache/logs/               日志
 *  - cache/update/             GitHub releases 与更新日志缓存
 *  - cache/realtime/           米游社实时便笺（树脂 / 探索派遣）
 *  - cache/sign/                米游社签到状态
 *  - files/characters/         角色数据（展柜数值）
 *
 * 内部存储（/data/user/<Android 用户标识>/com.rimu.toolbox/files/）：
 *  - userinfo/                 玩家昵称、深渊螺旋等信息
 *  - uid/                     用户添加的 UID（仅数字）
 *  - cookies/                  账号 Cookie
 *  - config/                   App 配置项
 *
 * 外部存储不可用时（未挂载 / 无权限）自动回落到内部同名子目录，
 * 保证功能不崩；此时实际路径与上面列出的不同，会在设置页说明里提示。
 */
object AppStorage {
    private lateinit var ctx: Context

    fun init(context: Context) {
        ctx = context.applicationContext
        listOf(
            artifactIconDir, characterIconDir, informationDir, logsDir, updateDir, realtimeDir, signDir,
            charactersDir, userinfoDir, uidDir, cookiesDir, configDir,
        ).forEach { runCatching { it.mkdirs() } }
        migrateConfigDir()
    }

    /** 0.2.43：配置目录从 files/configurations/ 改成 files/config/，
     * 已有配置原样搬过去，避免升级后主题、常用功能、首页内容等设置全丢。 */
    private fun migrateConfigDir() {
        try {
            val old = File(ctx.filesDir, "configurations/app_config.json")
            val now = File(configDir, "app_config.json")
            if (old.exists() && !now.exists()) {
                now.parentFile?.mkdirs()
                old.copyTo(now, overwrite = false)
            }
        } catch (_: Throwable) { }
    }

    private val extCache: File
        get() = ctx.externalCacheDir ?: File(ctx.cacheDir, "external_cache")
    private val extFiles: File
        get() = ctx.getExternalFilesDir(null) ?: ctx.filesDir

    /** 外部存储是否真的可用（回落时说明页会提示） */
    val externalAvailable: Boolean
        get() = ctx.externalCacheDir != null && ctx.getExternalFilesDir(null) != null

    // ---- 外部 cache ----
    val artifactIconDir: File get() = File(extCache, "icon/artifact")
    val characterIconDir: File get() = File(extCache, "icon/characters")
    val informationDir: File get() = File(extCache, "information")
    val logsDir: File get() = File(extCache, "logs")
    val updateDir: File get() = File(extCache, "update")
    val realtimeDir: File get() = File(extCache, "realtime")
    val signDir: File get() = File(extCache, "sign")

    // ---- 外部 files ----
    val charactersDir: File get() = File(extFiles, "characters")

    // ---- 内部 files ----
    val userinfoDir: File get() = File(ctx.filesDir, "userinfo")
    val uidDir: File get() = File(ctx.filesDir, "uid")
    val cookiesDir: File get() = File(ctx.filesDir, "cookies")
    val configDir: File get() = File(ctx.filesDir, "config")

    // ---- 各目录里的 JSON 存储 ----
    val configStore: JsonStore by lazy { JsonStore(File(configDir, "app_config.json")) }
    val uidStore: JsonStore by lazy { JsonStore(File(uidDir, "uids.json")) }
    val cookiesStore: JsonStore by lazy { JsonStore(File(cookiesDir, "accounts.json")) }
    val userinfoStore: JsonStore by lazy { JsonStore(File(userinfoDir, "userinfo.json")) }

    /** 缓存 key → 文件（null 表示仍走旧的 SharedPreferences 路径） */
    fun cacheFile(key: String): File? = when {
        key.startsWith("enka_") -> File(charactersDir, "$key.json")
        key == "news_v2" -> File(informationDir, "$key.json")
        key == "gh_latest_v1" || key == "gh_releases_v1" -> File(updateDir, "$key.json")
        key.startsWith("realtime_") -> File(realtimeDir, "$key.json")
        key.startsWith("sign_") -> File(signDir, "$key.json")
        else -> null
    }

    /** 日志统一入口 */
    val crashLogFile: File get() = File(logsDir, "last_crash.txt")
}

/**
 * 极简 JSON 文件 KV 存储，线程安全、写入失败不影响主流程。
 * 与 SharedPreferences 的语义对齐：get 有默认值、put 立即落盘。
 */
class JsonStore(private val file: File) {
    private val lock = Any()

    fun read(): JSONObject = synchronized(lock) {
        try {
            if (file.exists()) JSONObject(file.readText()) else JSONObject()
        } catch (_: Throwable) {
            JSONObject()
        }
    }

    fun edit(block: (JSONObject) -> Unit) {
        synchronized(lock) {
            try {
                val o = read()
                block(o)
                file.parentFile?.mkdirs()
                file.writeText(o.toString())
            } catch (_: Throwable) {
            }
        }
    }

    fun remove(vararg keys: String) = edit { o -> keys.forEach { o.remove(it) } }

    fun clear() = edit { o ->
        o.keys().asSequence().toList().forEach { o.remove(it) }
    }

    fun contains(key: String): Boolean = read().has(key)
}
