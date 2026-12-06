// 标准官方配置：AGP 9 内置 Kotlin，顶层只声明两个插件。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
