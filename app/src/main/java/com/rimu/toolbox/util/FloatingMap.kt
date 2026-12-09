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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.rimu.toolbox.data.Prefs
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.MutableStateFlow

/** 悬浮窗 → 主程序窗口的桥（同进程，用 StateFlow 传 URL） */
object MapBridge {
    val fullscreenUrl = MutableStateFlow<String?>(null)
    fun request(url: String) { fullscreenUrl.value = url }
    fun consume() { fullscreenUrl.value = null }
}

/**
 * 系统级悬浮窗（WindowManager.addView）只能承载 View，Miuix 是 Compose 库、
 * 没有 View 版控件，这里按 Miuix 规范（主色 / 圆角 / 半透明底 / 按压缩放）
 * 绘制小型点击控件。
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

/**
 * 空荧酒馆悬浮窗（纯 View 实现，不用前台服务）。
 *
 * 0.2.11 四项结构改动：
 *  1. 去掉越界 flag + 手动 clamp y ≥ 状态栏高度 → 不再遮挡状态栏 / 系统提示 / 顶部歌词；
 *     加 FLAG_NOT_TOUCH_MODAL，窗口外触摸能透传给下层。
 *  2. root 由 LinearLayout 改 FrameLayout，菜单变成**叠加浮层**，显示时不再把网页挤掉一半。
 *  3. 右下角 resize 把手（菜单「调整大小」唤出），拖动改宽高，松手保存。
 *  4. 尺寸持久化到 Prefs；**位置不持久化**，每次 show 都从状态栏下方默认位置开始。
 *
 * 单例：已存在时再次点击只弹 Toast；收起后只留贴边小把手，网页实例与缓存全程保留。
 */
object FloatingMap {
    const val URL = Intents.MAP_URL

    private var wm: WindowManager? = null
    private var root: FrameLayout? = null
    private var web: WebView? = null
    private var menu: LinearLayout? = null
    private var handleRow: LinearLayout? = null
    private var collapsedHandle: TextView? = null
    private var resizeHandle: TextView? = null
    private var lp: WindowManager.LayoutParams? = null

    private var collapsed = false
    private var resizing = false
    private var fullWidth = 0
    private var fullHeight = 0
    private var savedX = 0
    private var savedY = 0

    private var density = 1f
    private var screenW = 0
    private var screenH = 0
    private var statusBarPx = 0
    private var navBarPx = 0

    val isRunning: Boolean get() = root != null
    val isCollapsed: Boolean get() = collapsed

    fun toggle(ctx: Context) {
        if (isRunning) {
            // 收起态点工具图标 = 恢复已有窗口（不是新建）
            if (collapsed) expand()
            else Intents.toast(ctx, "已经有一个地图在运行啦，不能再启动了哦～")
            return
        }
        show(ctx)
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun show(ctx: Context, startUrl: String = URL) {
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
        val dm = app.resources.displayMetrics
        density = dm.density
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        statusBarPx = systemDim(app, "status_bar_height", 24)
        navBarPx = systemDim(app, "navigation_bar_height", 0)
        collapsed = false
        resizing = false

        // 0.2.11：只恢复尺寸，位置每次都从默认点开始
        fullWidth = (Prefs.mapWidthDp * density).toInt()
        fullHeight = (Prefs.mapHeightDp * density).toInt()

        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

        lp = WindowManager.LayoutParams(
            fullWidth, fullHeight, type,
            // 不再使用越界 flag：那个开关会让窗口越到状态栏 / 挖孔区，
            // 把系统提示、状态栏、音乐歌词全盖住。NOT_TOUCH_MODAL 让窗口外触摸透传。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = statusBarPx + (16 * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
            }
        }

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#F2FFFFFF"))
            cornerRadius = 18 * density
        }
        root = FrameLayout(app).apply {
            background = bg
            elevation = 12 * density
        }

        val handleH = (44 * density).toInt()

        // ---------- 顶部拖动柄 ----------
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
                    clampPos(p)
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                // 拖动过就不弹菜单，轻点才弹
                MotionEvent.ACTION_UP -> if (!dragged) toggleMenu()
            }
            true
        }
        handleRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(collapseBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(dragHandle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root!!.addView(handleRow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, handleH, Gravity.TOP))

        // ---------- 网页：占满剩余空间，菜单显示与否都不影响它 ----------
        web = WebView(app).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.setSupportZoom(true)
            webViewClient = WebViewClient()
            loadUrl(startUrl)
        }
        root!!.addView(web, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ).apply { topMargin = handleH })

        // ---------- 弹出式菜单：FrameLayout 浮层，不占布局高度 ----------
        val actions = listOf<Pair<String, () -> Unit>>(
            "关闭" to { close() },
            "收起" to { collapse(app) },
            "全屏" to {
                MapBridge.request(web?.url ?: URL)
                close()
            },
            "浏览器打开" to { Intents.browser(app, web?.url ?: URL) },
            "调整大小" to {
                resizing = !resizing
                resizeHandle?.visibility = if (resizing) View.VISIBLE else View.GONE
                Intents.toast(app, if (resizing)
                    "拖右下角把手调整大小，松手自动记住" else "已退出大小调整")
            },
            "恢复默认大小" to {
                Prefs.resetMapSize()
                val p = lp
                if (p != null && !collapsed) {
                    p.width = (360 * density).toInt()
                    p.height = (520 * density).toInt()
                    fullWidth = p.width
                    fullHeight = p.height
                    clampPos(p)
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                Intents.toast(app, "已恢复默认大小")
            },
        )
        menu = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E62C3346"))
                cornerRadius = 14 * density
            }
            elevation = 8 * density
            val pad = (8 * density).toInt()
            setPadding(pad, pad, pad, pad)
            actions.forEach { (label, action) ->
                addView(app.miuixChip(label, primary = label == "全屏") {
                    action()
                    toggleMenu(forceHide = true)
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = (4 * density).toInt() })
            }
        }
        root!!.addView(menu, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END,
        ).apply {
            topMargin = handleH + (4 * density).toInt()
            rightMargin = (8 * density).toInt()
        })

        // ---------- 贴边小把手（收起态唯一可见） ----------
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
                    clampPos(p)
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                MotionEvent.ACTION_UP -> if (!hDragged) expand()
            }
            true
        }
        collapsedHandle = handle
        root!!.addView(handle, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, (40 * density).toInt(), Gravity.CENTER))

        // ---------- 右下角 resize 把手 ----------
        val rh = TextView(app).apply {
            text = "⌟"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC3482F6"))
                cornerRadius = 14 * density
            }
            visibility = View.GONE
        }
        var rDownX = 0f
        var rDownY = 0f
        var rW = 0
        var rH = 0
        rh.setOnTouchListener { _, ev ->
            val p = lp ?: return@setOnTouchListener true
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    rDownX = ev.rawX; rDownY = ev.rawY
                    rW = p.width; rH = p.height
                }
                MotionEvent.ACTION_MOVE -> {
                    val minW = (240 * density).toInt()
                    val minH = (320 * density).toInt()
                    val maxW = max(minW, screenW - (16 * density).toInt())
                    val maxH = max(minH, screenH - statusBarPx - navBarPx - (16 * density).toInt())
                    p.width = (rW + (ev.rawX - rDownX).toInt()).coerceIn(minW, maxW)
                    p.height = (rH + (ev.rawY - rDownY).toInt()).coerceIn(minH, maxH)
                    clampPos(p)
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                MotionEvent.ACTION_UP -> {
                    saveSize(p)
                    Intents.toast(app, "已记住悬浮窗大小")
                }
            }
            true
        }
        resizeHandle = rh
        root!!.addView(rh, FrameLayout.LayoutParams(
            (30 * density).toInt(), (30 * density).toInt(),
            Gravity.BOTTOM or Gravity.END,
        ).apply {
            rightMargin = (6 * density).toInt()
            bottomMargin = (6 * density).toInt()
        })

        try {
            manager.addView(root, lp)
            wm = manager
        } catch (e: Exception) {
            Intents.toast(app, "悬浮窗启动失败：${e.message}")
            root = null; web = null; menu = null; handleRow = null
            collapsedHandle = null; resizeHandle = null
            lp = null; wm = null
        }
    }

    private fun systemDim(ctx: Context, name: String, fallbackDp: Int): Int {
        val id = ctx.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id)
        else (fallbackDp * density).toInt()
    }

    /** 把窗口限制在「状态栏以下、导航栏以上、屏幕以内」 */
    private fun clampPos(p: WindowManager.LayoutParams) {
        p.x = p.x.coerceIn(0, max(0, screenW - p.width))
        val minY = statusBarPx
        val maxY = max(minY, screenH - p.height - navBarPx)
        p.y = p.y.coerceIn(minY, maxY)
    }

    private fun saveSize(p: WindowManager.LayoutParams) {
        fullWidth = p.width
        fullHeight = p.height
        Prefs.mapWidthDp = (p.width / density).toInt()
        Prefs.mapHeightDp = (p.height / density).toInt()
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
        resizeHandle?.visibility = View.GONE
        collapsedHandle?.visibility = View.VISIBLE
        p.width = (108 * density).toInt()
        p.height = (40 * density).toInt()
        p.x = screenW - p.width - (6 * density).toInt()
        clampPos(p)
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /** 展开：恢复收起前的尺寸与位置，网页不重新加载 */
    private fun expand() {
        val r = root ?: return
        val p = lp ?: return
        if (!collapsed) return
        collapsed = false
        handleRow?.visibility = View.VISIBLE
        web?.visibility = View.VISIBLE
        collapsedHandle?.visibility = View.GONE
        menu?.visibility = View.GONE
        resizeHandle?.visibility = if (resizing) View.VISIBLE else View.GONE
        p.width = fullWidth
        p.height = fullHeight
        p.x = savedX
        p.y = savedY
        clampPos(p)
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /** 只移除视图，不清缓存、不删数据目录 */
    fun close() {
        try { root?.let { wm?.removeView(it) } } catch (e: Exception) { }
        root = null; web = null; menu = null; handleRow = null
        collapsedHandle = null; resizeHandle = null
        lp = null; wm = null
        collapsed = false; resizing = false
    }
}
