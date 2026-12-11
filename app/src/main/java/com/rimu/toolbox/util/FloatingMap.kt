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
 * 系统级悬浮窗只能承载 View，Miuix 是 Compose 库、没有 View 版控件，
 * 菜单项这里按 Miuix 规范（主色 / 圆角 / 半透明底 / 按压缩放）绘制。
 * 顶栏则改用真正的 Miuix 组件，见 FloatingMapBar。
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
 * 0.2.12：
 *  - 全屏 ↔ 小窗通过 MapWebView 复用同一 WebView，切换不重载
 *  - 顶栏 30dp、无文案，改 Miuix IconButton(收起/关闭) + 小米小窗横条拖动手柄
 *  - 菜单是 FrameLayout 叠加浮层，不压缩网页
 *  - 收起态是 48×48 Miuix 圆形 FAB + MapAlbum，顶栏收起用 ZoomOut
 *  - 尺寸记忆、位置不记忆；拖动位置不设限 / 不抢窗口外触摸 / 依系统 insets 避开状态栏与挖孔
 */
object FloatingMap {
    const val URL = Intents.MAP_URL

    private var wm: WindowManager? = null
    private var root: FrameLayout? = null
    private var webHost: FrameLayout? = null
    private var barRoot: FrameLayout? = null
    private var barRelease: (() -> Unit)? = null
    private var menu: LinearLayout? = null
    private var collapsedHandle: FrameLayout? = null
    private var collapsedRelease: (() -> Unit)? = null
    private var rootBg: GradientDrawable? = null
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
    private var barH = 0

    val isRunning: Boolean get() = root != null
    val isCollapsed: Boolean get() = collapsed

    fun toggle(ctx: Context) {
        if (isRunning) {
            if (collapsed) expand()
            else Intents.toast(ctx, "已经有一个地图在运行啦，不能再启动了哦～")
            return
        }
        // 全屏页左上返回后窗口已关，但 WebView 实例仍在：直接复用，不重载
        show(ctx, MapWebView.currentUrl ?: URL)
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun show(ctx: Context, startUrl: String = URL) {
        // 0.2.13：任何一步抛异常都只 toast + 清理，绝不让进程崩溃
        try { showInternal(ctx, startUrl) }
        catch (t: Throwable) {
            Intents.toast(ctx.applicationContext, "悬浮窗启动失败：${t.javaClass.simpleName} ${t.message ?: ""}")
            try { close(keepWeb = true) } catch (_: Throwable) { }
        }
    }

    private fun showInternal(ctx: Context, startUrl: String) {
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
        // 0.2.17：顶栏 20dp → 30dp（增加 10dp）
        barH = (30 * density).toInt()
        collapsed = false
        resizing = false

        // 只恢复尺寸，位置每次都从默认点开始
        fullWidth = (Prefs.mapWidthDp * density).toInt()
        fullHeight = (Prefs.mapHeightDp * density).toInt()

        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

        // 0.2.17：移除 0.2.15 的应用窗口层兼容模式（需保持前台、
        // 退后台窗口就消失，体验太差）。改参考 Capsulyric 桌面歌词悬浮窗的做法：
        // 窗口仍是 TYPE_APPLICATION_OVERLAY，但靠「不抢焦点 + 不吞触摸 +
        // 依系统 insets 避开系统栏/挖孔 + 半透明装饰、小阴影」做到不压系统界面。
        // 桌面歌词本身就是这种透明小窗，支持透明度与位置、不遮挡关键操作。
        lp = WindowManager.LayoutParams(
            fullWidth, fullHeight, type,
            // NOT_FOCUSABLE + NOT_TOUCH_MODAL：不抢焦点、窗口外触摸透给下层，
            // 即便视觉上有重叠，下层通知 / 系统小窗 / 歌词仍可正常操作。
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
            // 0.2.17 Capsulyric 式避让：明确要求系统把「系统栏 + 挖孔」insets
            // 应用到四边，让浮窗内容避开状态栏、导航栏、手势区与刘海。
            // 这是系统窗口策略，不是 App 里手写的坐标限制，拖动依旧自由。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // 用 API 30 的公开 setter，不碰可能带 @hide 的字段。
                setFitInsetsTypes(
                    android.view.WindowInsets.Type.systemBars() or
                            android.view.WindowInsets.Type.displayCutout(),
                )
                setFitInsetsSides(
                    android.view.WindowInsets.Side.TOP or
                            android.view.WindowInsets.Side.BOTTOM or
                            android.view.WindowInsets.Side.LEFT or
                            android.view.WindowInsets.Side.RIGHT,
                )
            }
            // 桌面歌词是半透明小窗，不靠大阴影压住下层；dimAmount 保持默认。
            dimAmount = 0f
        }

        // 0.2.16：取消窗口圆角。之前 root 是 18dp 圆角白底，而顶栏深色带
        //（#991C1F26）是方形、铺满 MATCH_PARENT 宽度，方角会凸出在 root 圆角
        // 轮廓之外 → 顶部两角出现「黑色半透明直角」。两者统一为方角后完全贴合，
        // 直角凸出消失；菜单 / 把手 / resize 的圆角是独立浮层，不受影响。
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#F2FFFFFF"))
            cornerRadius = 0f
        }
        rootBg = bg
        root = FrameLayout(app).apply {
            background = bg
            elevation = 4 * density
        }

        // 0.2.14：WindowRecomposer 绑在窗口根 View 上，attach 时会从这个 root
        // 往上找 ViewTreeLifecycleOwner。必须在 addView 之前注入，否则
        // 抛 IllegalStateException 并直接闪退（异常在 ViewRootImpl 遍历里，
        // try/catch 与 runCatching 都兜不住）。注入失败就强制走纯 View 顶栏。
        // 0.2.14 编译修复：不再用 findViewTreeLifecycleOwner 回读（该符号在
        // 当前 lifecycle 版本里不是可解析的顶层扩展，全限定也报 Unresolved）。
        // setter 与 getter 操作的是同一个 ViewTree tag，三个 setter 在
        // runCatching 内全部成功即代表注入完成，回读本就是多余的一次确认。
        val ownersReady = FloatingMapBar.injectWindowOwners(ctx, root!!)

        // ---------- 网页容器：复用唯一 WebView，绝不重新 loadUrl ----------
        val host = FrameLayout(app)
        webHost = host
        root!!.addView(
            host,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ).apply { topMargin = barH },
        )
        MapWebView.attach(host, startUrl)

        // ---------- Miuix 顶栏（30dp，无文案） ----------
        // 0.2.13：传**原始 ctx**（Activity），不再降级成 applicationContext。
        // create() 内部会解包 Activity 并复用它的三个 owner；拿不到 Activity
        // 或 Compose 顶栏构造失败时自动降级为纯 View 顶栏，绝不闪退。
        val (barView, releaseBar) = FloatingMapBar.create(
            ctx = ctx,
            density = density,
            onCollapse = { collapse(app) },
            onClose = { close(keepWeb = false) },
            onMenu = { toggleMenu() },
            onDrag = { dx, dy -> moveBy(dx, dy) },
            ownersReady = ownersReady,
        )
        barRoot = barView
        barRelease = releaseBar
        root!!.addView(
            barView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, barH, Gravity.TOP,
            ),
        )

        // ---------- 弹出式菜单：浮层，不占布局高度 ----------
        // 0.2.19：顺序按需求固定为 收起/全屏/重载/关闭/调整大小/恢复默认大小/浏览器打开。
        val actions = listOf<Pair<String, () -> Unit>>(
            "收起" to { collapse(app) },
            "全屏" to {
                MapBridge.request(MapWebView.currentUrl ?: URL)
                close(keepWeb = true)
            },
            // 0.2.19「重载」：销毁旧 WebView 实例、重新走一遍打开流程
            // loadUrl(URL)，不是 WebView.reload() 那种刷新当前页。
            "重载" to {
                val host = webHost
                if (host != null) {
                    MapWebView.reload(host, URL)
                    Intents.toast(app, "已重新加载空荧酒馆")
                }
            },
            "关闭" to { close(keepWeb = false) },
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
                    try { wm?.updateViewLayout(root, p) } catch (e: Exception) { }
                }
                Intents.toast(app, "已恢复默认大小")
            },
            "浏览器打开" to { Intents.browser(app, MapWebView.currentUrl ?: URL) },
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
                addView(app.miuixChip(label) {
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
            topMargin = barH + (4 * density).toInt()
            rightMargin = (8 * density).toInt()
        })

        // ---------- 圆形悬浮展开按钮（收起态唯一可见） ----------
        // 0.2.18：Miuix FloatingActionButton（圆形）+ MapAlbum 图标，
        // 取代原来「‹ 展开地图」的文字胶囊。容器自己拦截触摸，
        // 拖动与轻点仍由下面的 onTouchListener 统一处理。
        val (handle, releaseHandle) = FloatingMapBar.createCollapsedHandle(
            ctx = ctx, density = density, ownersReady = ownersReady,
        )
        handle.visibility = View.GONE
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
        collapsedRelease = releaseHandle
        root!!.addView(handle, FrameLayout.LayoutParams(
            (48 * density).toInt(), (48 * density).toInt(), Gravity.CENTER))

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
            releaseBar.invoke()
            root = null; webHost = null; barRoot = null; barRelease = null; menu = null
            collapsedHandle = null; collapsedRelease = null; rootBg = null; resizeHandle = null
            lp = null; wm = null
        }
    }

    private fun systemDim(ctx: Context, name: String, fallbackDp: Int): Int {
        val id = ctx.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id)
        else (fallbackDp * density).toInt()
    }

    /** 顶栏手柄拖动：只改 x/y，不动宽高，位置完全不设限 */
    private fun moveBy(dx: Int, dy: Int) {
        val p = lp ?: return
        val r = root ?: return
        p.x += dx
        p.y += dy
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    // 0.2.15：不再限制拖动位置（可拖到状态栏上方 / 贴边 / 部分移出屏幕）。
    // 尺寸调整仍保留自己的 min/max 约束，避免把窗口缩得不可用。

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
        webHost?.visibility = View.GONE
        barRoot?.visibility = View.GONE
        resizeHandle?.visibility = View.GONE
        collapsedHandle?.visibility = View.VISIBLE
        // 0.2.18：收起态是圆形 FAB（0.2.19 缩到 48×48），窗口根背景必须透明，
        // 否则方角白底会从圆形按钮后面露出来；阴影也一并去掉。
        r.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        r.elevation = 0f
        p.width = (48 * density).toInt()
        p.height = (48 * density).toInt()
        p.x = screenW - p.width - (12 * density).toInt()
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /** 展开：恢复收起前的尺寸与位置，网页不重新加载 */
    private fun expand() {
        val r = root ?: return
        val p = lp ?: return
        if (!collapsed) return
        collapsed = false
        barRoot?.visibility = View.VISIBLE
        webHost?.visibility = View.VISIBLE
        collapsedHandle?.visibility = View.GONE
        r.background = rootBg
        r.elevation = 4 * density
        menu?.visibility = View.GONE
        resizeHandle?.visibility = if (resizing) View.VISIBLE else View.GONE
        p.width = fullWidth
        p.height = fullHeight
        p.x = savedX
        p.y = savedY
        try { wm?.updateViewLayout(r, p) } catch (e: Exception) { }
    }

    /**
     * 只移除视图。
     * keepWeb = true：全屏切换，保留 WebView 实例（页面不重载）
     * keepWeb = false：菜单「关闭」，销毁页面实例但保留缓存 / 数据目录
     */
    fun close(keepWeb: Boolean = false) {
        try { root?.let { wm?.removeView(it) } } catch (e: Exception) { }
        barRelease?.invoke()
        try { collapsedRelease?.invoke() } catch (_: Throwable) { }
        if (keepWeb) MapWebView.detach() else MapWebView.destroy()
        root = null; webHost = null; barRoot = null; barRelease = null; menu = null
        collapsedHandle = null; collapsedRelease = null; rootBg = null; resizeHandle = null
        lp = null; wm = null
        collapsed = false; resizing = false
    }
}
