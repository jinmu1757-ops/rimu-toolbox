// 标准官方配置：AGP 9 内置 Kotlin，顶层只需声明 com.android.application 与
// org.jetbrains.kotlin.plugin.compose（版本由 version catalog 提供）。
// 不要再加 buildscript classpath 或 pluginManagement.resolutionStrategy，
// 那会让 Gradle 9 的 plugins{} DSL 解析路径变复杂、反而拉不到插件。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
