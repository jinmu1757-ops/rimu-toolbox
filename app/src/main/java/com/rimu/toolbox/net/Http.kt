package com.rimu.toolbox.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 统一 HTTP 客户端：自定义 UA、超时、只在 IO 线程发请求 */
object Http {
    const val UA = "RimuToolbox/0.2 (personal non-commercial; github.com/jinmu1757-ops/rimu-toolbox)"
    /** 米哈游 passport / 米游社接口需要对齐官方客户端 UA 与版本号 */
    const val BBS_UA = "Mozilla/5.0 miHoYoBBS/2.111.0 RimuToolbox/0.2"
    const val BBS_VERSION = "2.111.0"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    class HttpException(val code: Int, message: String) : Exception(message)

    /** 带响应头的 JSON 结果（登录风控要读 X-Rpc-Aigis） */
    class JsonResponse(val json: JSONObject, val headers: Map<String, String>) {
        fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, true) }?.value
    }

    /** @return 响应体字符串；非 2xx 或网络异常直接抛 */
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json, text/plain, */*")
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                // 带上网关返回体摘要，便于区分「域名/网关 5xx」与「接口 retcode」
                val hint = body.replace(Regex("\\s+"), " ").take(160)
                throw IllegalStateException("HTTP ${resp.code}" + if (hint.isBlank()) "" else "：$hint")
            }
            body
        }
    }

    suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = JSONObject(get(url, headers))

    suspend fun postJson(
        url: String,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            try {
                JSONObject(text)
            } catch (_: Exception) {
                throw HttpException(resp.code, "响应解析失败: ${text.take(200)}")
            }
        }
    }

    /** 原样发送 body 字符串：DS2 里签的 b 必须与请求体字节完全一致 */
    suspend fun postJsonRaw(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            try {
                JSONObject(text)
            } catch (_: Exception) {
                throw HttpException(resp.code, "响应解析失败: ${text.take(200)}")
            }
        }
    }

    suspend fun postJsonWithHeaders(
        url: String,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
    ): JsonResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw HttpException(resp.code, "响应解析失败: ${text.take(200)}")
            }
            val map = HashMap<String, String>()
            resp.headers.names().forEach { name -> resp.headers[name]?.let { map[name] = it } }
            JsonResponse(json, map)
        }
    }
}
