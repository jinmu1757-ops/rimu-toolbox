package com.rimu.toolbox.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.rimu.toolbox.data.AppStorage
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 通用远程位图加载（0.2.3）。
 * 不引入 Coil 等新依赖，复用项目已有 OkHttp + 内存 LruCache。
 * 角色图标与资讯封面共用同一个缓存。
 */
internal object BitmapLoader {
    private val cache = LruCache<String, ImageBitmap>(120)
    // 0.2.10：同时缓存每张原图的真实宽高比，供资讯缩略图按原比例显示
    private val ratios = LruCache<String, Float>(120)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun normalize(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    /** 同步查内存缓存：让刚进入组合的图片直接命中、零延迟显示 */
    fun peek(url: String): ImageBitmap? {
        if (url.isBlank() || !url.startsWith("http")) return null
        return cache.get(normalize(url))
    }

    /** 查原图真实宽高比（已缓存时零延迟） */
    fun peekRatio(url: String): Float? {
        if (url.isBlank() || !url.startsWith("http")) return null
        return ratios.get(normalize(url))
    }

    /** 预取：在 IO 线程顺序拉取，写进同一个 LruCache，展开时直接命中。
     * 0.2.43：传 disk 时同时落盘到规范目录，下次进入直接读文件、不再联网。 */
    fun prefetch(url: String, disk: File? = null) {
        if (url.isBlank() || !url.startsWith("http")) return
        load(url, disk)
    }

    /** URL → 磁盘缓存文件（MD5 命名，避免中文 / 特殊字符 / 路径过长） */
    private fun diskFile(dir: File, u: String): File {
        val md = MessageDigest.getInstance("MD5").digest(u.toByteArray())
        val name = md.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return File(dir, "$name.img")
    }

    private fun putBitmap(u: String, bmp: android.graphics.Bitmap): ImageBitmap {
        val img = bmp.asImageBitmap()
        cache.put(u, img)
        if (bmp.height > 0) ratios.put(u, bmp.width.toFloat() / bmp.height)
        return img
    }

    /** 0.2.40：加载打包进 assets 的本地头像（webp），与远程图共用同一个 LruCache */
    fun loadAsset(ctx: Context, path: String): ImageBitmap? {
        val key = "asset:$path"
        cache.get(key)?.let { return it }
        return try {
            ctx.applicationContext.assets.open(path).use { ins ->
                val bmp = BitmapFactory.decodeStream(ins) ?: return null
                val img = bmp.asImageBitmap()
                cache.put(key, img)
                img
            }
        } catch (e: Exception) {
            null
        }
    }

    /** 0.2.43：disk 非空时先读磁盘缓存、下载成功后写盘，与内存 LruCache 共用 key。
     *  - 角色图标 → icon/characters/
     *  - 圣遗物图标 → icon/artifact/
     *  - 资讯封面 → information/
     */
    fun load(url: String, disk: File? = null): ImageBitmap? {
        if (url.isBlank() || !url.startsWith("http")) return null
        // App 关了明文流量，旧封面偶尔是 http://，统一升成 https
        val u = normalize(url)
        cache.get(u)?.let { return it }
        val file = disk?.let { runCatching { diskFile(it, u) }.getOrNull() }
        if (file != null && file.exists()) {
            try {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) return putBitmap(u, bmp)
            } catch (_: Throwable) { }
        }
        return try {
            val req = Request.Builder().url(u)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RimuToolbox/0.2.3")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val img = putBitmap(u, bmp)
                if (file != null) try {
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                } catch (_: Throwable) { }
                img
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * 角色头像：0.2.3 起**只用正脸图标**。
 * GenshinMeta 里存的是 Enka 的 SideIconName（UI_AvatarIcon_Side_XXX），
 * 去掉 `_Side_` 即正脸资源名 UI_AvatarIcon_XXX；
 * 按 enka.network → ambr.top → yatta.moe 依次回退，不再请求侧脸图。
 *
 * 0.2.40：6.0~7.2 新角色 Enka 尚无 SideIconName，改为打包 miao-plugin
 * character/<角色>/imgs/face.webp（256×256 正脸）到 assets/avatar/<id>.webp，
 * 在 iconName 为空时优先读本地图，失败再走远程链路，最后才是文字占位。
 */
@Composable
fun AvatarIcon(
    iconName: String,
    name: String,
    size: Dp = 46.dp,
    avatarId: Int = 0,
) {
    val ctx = LocalContext.current
    val front = remember(iconName) { iconName.replace("_Side_", "_") }
    val urls = remember(front) {
        listOf(
            "https://enka.network/ui/$front.png",
            "https://api.ambr.top/assets/UI/$front.png",
            "https://gi.yatta.moe/assets/UI/$front.png",
        )
    }
    var bmp by remember(front, avatarId) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(front, avatarId) {
        bmp = withContext(Dispatchers.IO) {
            val local = if (iconName.isBlank() && avatarId > 0) {
                BitmapLoader.loadAsset(ctx, "avatar/$avatarId.webp")
            } else null
            local ?: urls.firstNotNullOfOrNull {
                BitmapLoader.load(it, AppStorage.characterIconDir)
            }
        }
    }

    val shape = RoundedCornerShape(12.dp)
    Box(modifier = Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape),
            )
        } else {
            Box(
                modifier = Modifier.size(size)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(name.take(1), fontSize = 18.sp, color = MiuixTheme.colorScheme.primary)
            }
        }
    }
}

/** 通用远程图片：加载成功显示图片，失败 / 无 URL 显示调用方给的占位 */
@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    disk: File? = null,
    placeholder: @Composable () -> Unit,
) {
    // 0.2.9：初始值直接查缓存。首页已预取过全部 8 张封面，
    // 展开剩下 6 条时这里立刻命中，不再"展开后才开始加载"。
    var bmp by remember(url) { mutableStateOf(BitmapLoader.peek(url)) }
    LaunchedEffect(url) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { BitmapLoader.load(url, disk) }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        placeholder()
    }
}

/**
 * 0.2.10：返回某张远程图的**真实宽高比**。
 *
 * 米游社资讯封面并没有统一比例：帖子封面常见 1080×608（≈1.78:1），
 * 官方公告/活动 banner 还有 2:1、1920×1080、1:1 等，米游社 App 首页
 * 三图又会裁成 1:1。所以不再写死 16:9，按每张原图像素比例渲染。
 *
 * 未加载出来时先给 16:9 占位；预取完成后自动重组到真实比例。
 * 极端比例（超宽 banner / 竖图）做轻微收敛，避免把右侧文字挤没。
 */
@Composable
fun rememberImageAspectRatio(url: String): Float {
    var ratio by remember(url) { mutableStateOf(BitmapLoader.peekRatio(url) ?: (16f / 9f)) }
    LaunchedEffect(url) {
        if (BitmapLoader.peekRatio(url) == null) {
            withContext(Dispatchers.IO) { BitmapLoader.load(url) }
            BitmapLoader.peekRatio(url)?.let { ratio = it }
        }
    }
    return ratio.coerceIn(0.8f, 2.4f)
}
