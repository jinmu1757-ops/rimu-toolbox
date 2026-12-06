package com.rimu.toolbox.util

/**
 * 已废弃：返回逻辑现在完全由 Miuix NavDisplay 的页面栈接管
 * （配合 Manifest 的 android:enableOnBackInvokedCallback="true" 走系统预测性返回）。
 *
 * 保留这个文件只是为了让「文件管理器解压覆盖」时不会残留旧引用；
 * 项目里已无任何地方 import 它，可以随时删除。
 */
@Deprecated("返回逻辑由 ui/nav/Navigator.kt 与 NavDisplay 接管")
object AppBack
