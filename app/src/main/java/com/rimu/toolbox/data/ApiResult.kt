package com.rimu.toolbox.data

/**
 * 统一数据结果。
 * source: "实时" / "缓存" / "离线"，UI 会把它显示成一个小标签，
 * 让用户知道当前看到的数据是新拉的、上次缓存的还是内置兜底。
 */
data class ApiResult<T>(
    val data: T,
    val source: String,
    val message: String = "",
) {
    val isLive: Boolean get() = source == "实时"
    val isFallback: Boolean get() = source == "离线"

    companion object {
        const val LIVE = "实时"
        const val CACHE = "缓存"
        const val FALLBACK = "离线"
    }
}
