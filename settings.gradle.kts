pluginManagement {
    // 插件 marker 绕行：把插件 id 直接映射到「实现 artifact」，
    // 跳过 Gradle Plugin Portal 那层 *.gradle.plugin marker（同步最易滞后的一环）。
    //
    // 0.2.16：只映射 com.android.application（AGP marker 偶发滞后）。
    // 0.2.25 编译修补：这次报的是 kotlin.compose 的 marker
    //   org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.5.0
    // 在 Google / dl.google / MavenRepo / Gradle Central Plugin Repository 四处均未解析到。
    // 已核实 repo1.maven.org 上两个坐标都真实存在（均 2026-12-02 发布）：
    //   org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.5.0  (marker)
    //   org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0                                  (实现)
    // 以及它传递依赖的 org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0。
    // 所以 0.2.8 那次「映射 compose 反而找不到」属于 CDN 同步抖动，不是坐标错误。
    // 这版给 compose 也做同样的映射，并加 repo1 直连兜底，双保险。
    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "com.android.application" -> {
                    val ver = requested.version ?: "9.2.1"
                    useModule("com.android.tools.build:gradle:$ver")
                }
                "org.jetbrains.kotlin.plugin.compose" -> {
                    val ver = requested.version ?: "2.5.0"
                    useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$ver")
                }
            }
        }
    }
    repositories {
        // Kotlin 全家桶在 Maven Central；直连官方源放在第一位，
        // 避免 mavenCentral() 默认 CDN 节点尚未同步 2.5.0 时的 negative cache。
        maven { url = uri("https://repo1.maven.org/maven2") }
        mavenCentral()
        google()
        maven { url = uri("https://dl.google.com/dl/android/maven2") }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        // 备用：官方 Miuix 也发布在 GitHub Packages。
        // 只有当环境里提供了 token 时才启用，避免萌新第一次编译被 401 卡住。
        val actor = System.getenv("GITHUB_ACTOR")
        val token = System.getenv("GITHUB_TOKEN") ?: System.getenv("GPR_KEY")
        if (!actor.isNullOrBlank() && !token.isNullOrBlank()) {
            maven {
                url = uri("https://maven.pkg.github.com/compose-miuix-ui/miuix")
                credentials {
                    username = actor
                    password = token
                }
            }
        }
    }
}

rootProject.name = "RimuToolbox"
include(":app")
