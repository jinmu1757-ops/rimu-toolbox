// Kotlin 2.5.0 于 2026-12-02 发布，plugin marker 在部分 CI 仓库同步滞后，
// 用 buildscript classpath 直接提供 KGP（内含 compose compiler 子插件实现），
// 绕开 marker 解析；AGP 9 内置 Kotlin 会据此对齐 KGP 到 2.5.0。
buildscript {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
