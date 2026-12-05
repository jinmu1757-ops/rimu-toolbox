package com.rimu.toolbox.util

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow

/** 悬浮窗 → 主程序窗口的桥（同进程，用 StateFlow 传 URL） */
object MapBridge {
    val fullscreenUrl = MutableStateFlow<String?>(null)
    fun request(url: String) { fullscreenUrl.value = url }
    fun consume() { fullscreenUrl.value = null }
}

/**
 * 空荧酒馆悬浮窗（纯 View 实现，不用前台服务）。
 * 单例：已存在时再次点击只弹 Toast，不重复创建。
 * 关闭 / 收起都不会 clearCache，也不会删除 WebView 数据目录，缓存留在应用数据里。
 */
object FloatingMap {
    const val URL = Intents.MAP_URL

    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var web: WebView? = null
    private var menu: LinearLayout? = null
    private var handleRow: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var fullWidth = 0
    private var fullHeight = 0

    val isRunning: Boolean get() = root != null

    fun toggle(ctx: Context) {
        if (isRunning) {
            Intents.toast(ctx, "已经有一个地图在运行啦，不能再启动了哦～")
            return
        }
        show(ctx)
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun show(ctx: Context) {
        if (isRunning) {
            Intents.toast(ctx, "已经有一个地图在运行啦，不能再启动了哦～")
            return
        }
        if (!Intents.canOverlay(ctx)) {
            Intents.toast(ctx, "请先开启「悬浮窗」权限，再点一次空荧酒馆～")
            Intents.requestOverlay(ctx)
            return
        }

        val app = ctx.applicationContext
        val density = app.resources.displayMetrics.density
        fullWidth = (360 * density).toInt()
        fullHeight = (520 * density).toInt()
        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

        lp = WindowManager.LayoutParams(
            fullWidth, fullHeight, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (120 * density).toInt()
        }

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#F2FFFFFF"))
            cornerRadius = 18 * density
        }

        root = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            elevation = 12 * density
        }

        // 拖动柄：左侧「收起」按钮 + 中间拖动区（点击弹出四项菜单）
        val collapseBtn = Button(app).apply {
            text = "收起"
            textSize = 11f
            setOnClickListener { collapse(app) }
        }
        val dragHandle = TextView(app).apply {
            text = "≡ 空荧酒馆 · 点我出菜单"
            textSize = 13f
            setTextColor(Color.parseColor("#222222"))
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { toggleMenu() }
        }
        var downX = 0f
        var downY = 0f
        var originX = 0
        var originY = 0
        dragHandle.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    originX = lp!!.x; originY = lp!!.y
                }
                MotionEvent.ACTION_MOVE -> {
                    lp!!.x = originX + (ev.rawX - downX).toInt()
                    lp!!.y = originY + (ev.rawY - downY).toInt()
                    try { wm?.updateViewLayout(root, lp) } catch (e: Exception) { }
                }
            }
            false // 不消费，保留点击弹出菜单
        }

        handleRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(collapseBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(dragHandle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root!!.addView(handleRow)

        menu = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            listOf(
                "关闭" to { close() },
                "收起" to { collapse(app) },
                "全屏" to {
                    MapBridge.request(URL)
                    close()
                },
                "浏览器打开" to { Intents.browser(app, URL) },
            ).forEach { (label, action) ->
                addView(Button(app).apply {
                    text = label
                    textSize = 12f
                    setOnClickListener {
                        action()
                        toggleMenu(forceHide = true)
                    }
                })
            }
        }
        root!!.addView(menu)

        web = WebView(app).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.setSupportZoom(true)
            webViewClient = WebViewClient()
            loadUrl(URL)
        }
        root!!.addView(web, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        try {
            manager.addView(root, lp)
            wm = manager
        } catch (e: Exception) {
            Intents.toast(app, "悬浮窗启动失败：${e.message}")
            root = null; web = null; menu = null; handleRow = null; wm = null
        }
    }

    private fun toggleMenu(forceHide: Boolean = false) {
        val m = menu ?: return
        m.visibility = if (forceHide || m.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    /** 贴边隐藏：只留一条小把手，网页实例和缓存都保留 */
    private fun collapse(ctx: Context) {
        val r = root ?: return
        val p = lp ?: return
        if (collapsed) return
        collapsed = true
        menu?.visibility = View.GONE
        web?.visibility = View.GONE
        val density = ctx.resources.displayMetrics.density
        p.width = (96 * density).toInt()
        p.height = (44 * density).toInt()
        p.x = ctx.resources.displayMetrics.widthPixels - p.width - (8 * density).toInt()
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
        // 再次点把手恢复
        r.setOnClickListener {
            if (!collapsed) return@setOnClickListener
            collapsed = false
            p.width = fullWidth; p.height = fullHeight
            web?.visibility = View.VISIBLE
            try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
        }
    }

    /** 只移除视图，不清缓存、不删数据目录 */
    fun close() {
        try { root?.let { wm?.removeView(it) } } catch (e: Exception) { }
        root = null; web = null; menu = null; handleRow = null
        lp = null; wm = null; collapsed = false
    }
}
