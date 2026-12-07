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
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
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
 * 收起后只留一条贴边小把手，点一下即可展开，网页实例与缓存全程保留。
 * 关闭 / 收起都不会 clearCache，也不会删除 WebView 数据目录。
 */
/**
 * 0.2.8：系统级悬浮窗（WindowManager.addView）只能承载 View，
 * Miuix 是 Compose 库、没有 View 版控件，这里按 Miuix 规范（主色 / 圆角 /
 * 半透明底 / 按压缩放）绘制小型点击控件，替掉原来系统默认样式的方块按钮。
 */
private fun Context.miuixChip(label: String, primary: Boolean = false, onClick: () -> Unit): TextView {
    val d = resources.displayMetrics.density
    return TextView(this).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(if (primary) Color.WHITE else Color.parseColor("#FF3482F6"))
        background = GradientDrawable().apply {
            setColor(if (primary) Color.parseColor("#FF3482F6") else Color.parseColor("#1A3482F6"))
            cornerRadius = 12 * d
        }
        val pad = (10 * d).toInt()
        setPadding(pad * 2, pad, pad * 2, pad)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
        // Miuix Sink 手感：按下轻微缩小，不消费事件以保留点击回调
        setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }
}

object FloatingMap {
    const val URL = Intents.MAP_URL

    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var web: WebView? = null
    private var menu: LinearLayout? = null
    private var handleRow: LinearLayout? = null
    private var collapsedHandle: TextView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var fullWidth = 0
    private var fullHeight = 0
    private var savedX = 0
    private var savedY = 0

    val isRunning: Boolean get() = root != null
    val isCollapsed: Boolean get() = collapsed

    fun toggle(ctx: Context) {
        if (isRunning) {
            // 收起态点工具图标 = 恢复已有窗口（不是新建），方便随时调回来
            if (collapsed) {
                expand()
            } else {
                Intents.toast(ctx, "已经有一个地图在运行啦，不能再启动了哦～")
            }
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
        collapsed = false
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

        // 拖动柄：左侧「收起」按钮 + 中间拖动区（轻点弹出四项菜单）
        val collapseBtn = app.miuixChip("收起") { collapse(app) }
        val dragHandle = TextView(app).apply {
            text = "≡ 空荧酒馆 · 点我出菜单"
            textSize = 13f
            setTextColor(Color.parseColor("#222222"))
            gravity = Gravity.CENTER
        }
        var downX = 0f
        var downY = 0f
        var originX = 0
        var originY = 0
        var dragged = false
        dragHandle.setOnTouchListener { _, ev ->
            val p = lp ?: return@setOnTouchListener true
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    originX = p.x; originY = p.y
                    dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) dragged = true
                    p.x = originX + dx
                    p.y = originY + dy
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                // 自己消费事件：拖动过就不弹菜单，轻点才弹
                MotionEvent.ACTION_UP -> if (!dragged) toggleMenu()
            }
            true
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
                    // 把「当前网页」而不是首页地址带进主程序
                    MapBridge.request(web?.url ?: URL)
                    close()
                },
                "浏览器打开" to { Intents.browser(app, web?.url ?: URL) },
            ).forEach { (label, action) ->
                addView(app.miuixChip(label, primary = label == "全屏") {
                    action()
                    toggleMenu(forceHide = true)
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

        // 贴边小把手：收起时唯一可见、可点、可拖的视图
        val handle = TextView(app).apply {
            text = "‹ 展开地图"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC2C3346"))
                cornerRadius = 20 * density
            }
            visibility = View.GONE
        }
        var hDownX = 0f
        var hDownY = 0f
        var hOriginX = 0
        var hOriginY = 0
        var hDragged = false
        handle.setOnTouchListener { _, ev ->
            val p = lp ?: return@setOnTouchListener true
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    hDownX = ev.rawX; hDownY = ev.rawY
                    hOriginX = p.x; hOriginY = p.y
                    hDragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - hDownX).toInt()
                    val dy = (ev.rawY - hDownY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) hDragged = true
                    p.x = hOriginX + dx
                    p.y = hOriginY + dy
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                MotionEvent.ACTION_UP -> if (!hDragged) expand()
            }
            true
        }
        collapsedHandle = handle
        root!!.addView(handle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, (40 * density).toInt()))

        try {
            manager.addView(root, lp)
            wm = manager
        } catch (e: Exception) {
            Intents.toast(app, "悬浮窗启动失败：${e.message}")
            root = null; web = null; menu = null; handleRow = null
            collapsedHandle = null; wm = null; lp = null
        }
    }

    private fun toggleMenu(forceHide: Boolean = false) {
        val m = menu ?: return
        m.visibility = if (forceHide || m.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    /** 贴边隐藏：只留贴边把手，网页实例和缓存都保留 */
    private fun collapse(ctx: Context) {
        val r = root ?: return
        val p = lp ?: return
        if (collapsed) return
        collapsed = true
        savedX = p.x
        savedY = p.y
        menu?.visibility = View.GONE
        web?.visibility = View.GONE
        handleRow?.visibility = View.GONE
        collapsedHandle?.visibility = View.VISIBLE
        val density = ctx.resources.displayMetrics.density
        p.width = (108 * density).toInt()
        p.height = (40 * density).toInt()
        p.x = ctx.resources.displayMetrics.widthPixels - p.width - (6 * density).toInt()
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /** 展开：恢复收起前的位置与尺寸，网页不重新加载 */
    private fun expand() {
        val r = root ?: return
        val p = lp ?: return
        if (!collapsed) return
        collapsed = false
        handleRow?.visibility = View.VISIBLE
        web?.visibility = View.VISIBLE
        collapsedHandle?.visibility = View.GONE
        menu?.visibility = View.GONE
        p.width = fullWidth
        p.height = fullHeight
        p.x = savedX
        p.y = savedY
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /** 只移除视图，不清缓存、不删数据目录 */
    fun close() {
        try { root?.let { wm?.removeView(it) } } catch (e: Exception) { }
        root = null; web = null; menu = null; handleRow = null
        collapsedHandle = null
        lp = null; wm = null; collapsed = false
    }
}
