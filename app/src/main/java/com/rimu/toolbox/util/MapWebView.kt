package com.rimu.toolbox.util

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * 0.2.12：全屏页 ↔ 悬浮小窗 **共用唯一 WebView 实例**。
 *
 * 之前两边各自 new WebView + loadUrl，切换一次就重载一次，地图标记、
 * 滚动位置、登录态全丢。现在切换时只把同一个 View 从旧 parent 摘下、
 * 挂到新 parent，绝不重新 loadUrl / destroy，页面状态全程保留。
 *
 * 只有菜单里的「关闭」才 destroy()；WebView 的数据目录 / domStorage /
 * 缓存仍在应用私有数据里，关闭不会清掉，下次打开还能复用。
 */
object MapWebView {
    private var web: WebView? = null

    val hasInstance: Boolean get() = web != null
    val currentUrl: String? get() = web?.url

    @SuppressLint("SetJavaScriptEnabled")
    fun get(app: Context, startUrl: String): WebView {
        web?.let { return it }
        return WebView(app.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.setSupportZoom(true)
            webViewClient = WebViewClient()
            loadUrl(startUrl)
        }.also { web = it }
    }

    /**
     * 把唯一实例挂到 container。已经是同一个 parent 时不做任何事，
     * 避免重组 / 重复调用造成闪烁。
     */
    fun attach(container: ViewGroup, startUrl: String): WebView {
        val w = get(container.context, startUrl)
        val old = w.parent as? ViewGroup
        if (old !== container) {
            old?.removeView(w)
            container.removeAllViews()
            container.addView(
                w,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        w.requestLayout()
        w.invalidate()
        return w
    }

    /**
     * 0.2.19 菜单「重载」：销毁旧实例，重新走一遍打开流程（loadUrl 初始地图地址）。
     * 刻意不用 web.reload() —— 那只是刷新当前页，JS 状态 / 标记不会重置。
     * 重建后把新实例挂回同一个 host，窗口尺寸与位置都不变。
     */
    fun reload(container: ViewGroup, url: String): WebView {
        destroy()
        return attach(container, url)
    }

    /** 只从 parent 摘下，不销毁、不清缓存 */
    fun detach() {
        (web?.parent as? ViewGroup)?.removeView(web)
    }

    /** 仅「关闭」调用：销毁页面实例；缓存与数据目录保留在应用数据里 */
    fun destroy() {
        detach()
        web?.destroy()
        web = null
    }
}
