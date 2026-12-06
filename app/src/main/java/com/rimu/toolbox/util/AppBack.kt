package com.rimu.toolbox.util

import androidx.activity.OnBackPressedCallback

/**
 * 系统级返回桥。
 *
 * Compose 的 BackHandler 在部分 HyperOS / 预测性返回场景下会被系统直接绕过，
 * 表现为「手势返回直接把 App 退到后台」。这里改成由 Activity 注册
 * OnBackPressedCallback（走系统 OnBackPressedDispatcher），App 侧只负责
 * 同步「能否返回」与「返回时做什么」，因此手势返回一定先被 App 截获。
 *
 * 配合 Manifest 的 android:enableOnBackInvokedCallback="true"，
 * Android 13+ 系统会同时提供预测性返回的跟手动画。
 */
object AppBack {
    var callback: OnBackPressedCallback? = null

    /** 返回 true 表示已在 App 内部消费（回到上一个页面 / 上一个 Tab） */
    var handler: () -> Boolean = { false }
}
