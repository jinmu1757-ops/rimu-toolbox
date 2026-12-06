package com.rimu.toolbox.net

import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.SignAccount

/**
 * 兼容包装层。0.2 的真实实现已拆到 NewsApi / EnkaApi / GithubApi / ScoreEngine，
 * 这里保留几个旧入口，方便以后接入更多数据源。
 *
 * 关于签到：用户选择了「0.2 公开数据优先」，所以本版**不发起任何需要 Cookie 的请求**。
 * App 内登录页只负责把 Cookie 安全地存到本机，签到 / 树脂同步留到 0.3（届时才上 DS 签名）。
 */
object Api {

    suspend fun news(force: Boolean = false) = NewsApi.load(force)

    suspend fun panel(uid: String, force: Boolean = false) = EnkaApi.load(uid, force)

    suspend fun signInfo(account: SignAccount?): String =
        if (account == null || account.cookie.isBlank()) {
            "未配置米哈游通行证 Cookie\n可在「更多 → 账户设置 → App 内登录」获取"
        } else {
            "当前账号：${account.name}\nCookie 已保存在本机（仅本地）\n" +
                    "0.2 不发起签到请求，避免账号风控；签到与树脂同步将在 0.3 接入。"
        }

    suspend fun doSign(account: SignAccount?): String =
        if (account == null || account.cookie.isBlank()) {
            "请先在「更多 → 账户设置」里登录或粘贴 Cookie"
        } else {
            "一键签到将在 0.3 接入（需 DS 签名与风控校验）\n0.2 只用公开数据，不会动你的账号。"
        }

    /** 旧版占位页里用的文本查询，现在直接给出可跳转的面板结果摘要 */
    suspend fun enka(uid: String): String {
        val r = EnkaApi.load(uid)
        val p = r.data
        return buildString {
            append("${r.source} · ${r.message}\n\n")
            append("昵称：${p.nickname}\n等级：${p.level}  世界等级：${p.worldLevel}  深渊：${p.abyss}\n\n")
            if (p.characters.isEmpty()) {
                append("对方未公开展示角色（需在游戏内开启「显示角色详情」）")
            } else {
                p.characters.forEach {
                    append("${it.name}  Lv.${it.level}  ${ScoreEngine.grade(it.totalScore)} ${it.totalScore} 分\n")
                }
            }
        }
    }

}

/** 让旧 import 不报错的类型别名 */
typealias NewsList = List<NewsItem>
