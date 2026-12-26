package com.rimu.toolbox.data

/**
 * 0.3：UID 的两个来源——用户手动添加的「展柜UID」与米哈游通行证账号下的绑定角色 UID。
 *
 * 两者**不合并**：同一个 UID 会各占一行、各有各的 key、昵称与数据来源；
 * 唯一共享的是角色数据缓存（按 avatarId 合并，见 EnkaApi.mergeAvatarList）。
 */
data class UidEntry(
    /** "s:<uid>" 展柜 / "p:<aid>:<uid>" 通行证 */
    val key: String,
    val uid: String,
    val source: String,
    val aid: String = "",
    val nickname: String = "",
    val region: String = "",
) {
    val isPassport: Boolean get() = source == SOURCE_PASSPORT
    val displayNickname: String get() = nickname.ifBlank { "未获取" }
    val serverLabel: String get() = if (uid.startsWith("5")) "世界树" else "天空岛"

    companion object {
        const val SOURCE_SHOWCASE = "showcase"
        const val SOURCE_PASSPORT = "passport"
        fun showcase(uid: String) = UidEntry("s:$uid", uid, SOURCE_SHOWCASE)
        fun passport(uid: String, aid: String) = UidEntry("p:$aid:$uid", uid, SOURCE_PASSPORT, aid)
    }
}

/** 从通行证账号读取到的绑定角色 UID（昵称与区服单独存，不写进展柜的 uid_names） */
data class PassportUid(
    val uid: String,
    val aid: String,
    val region: String,
    val nickname: String,
)

/** 本次 App 运行内「评分板块首次加载」标记；进程重启自动归零 */
object PanelFirstLoad {
    var done: Boolean = false
}
