pluginManagement {
    // 0.2.16 编译修复：AGP 的 *.gradle.plugin marker 偶发在三个仓库里同步滞后，
    // 报 "Plugin [id: 'com.android.application', version: '9.2.1'] was not found"。
    // 直接把插件 id 映射到 AGP 实现 artifact —— 它在 Google Maven 稳定发布，
    // 且 0.2.13~0.2.16 多轮编译已验证可拉，绕开 marker 这一步。
    //
    // 只映射 com.android.application；kotlin.compose 维持标准解析（0.2.10 起
    // 回归的标准配置已稳定，之前试过把 compose 映射到实现 artifact 反而找不到）。
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.application") {
                val ver = requested.version ?: "9.2.1"
                useModule("com.android.tools.build:gradle:$ver")
            }
        }
    }
    repositories {
        // 实现 artifact 在 Google Maven，提前到第一位；再加一条直连兜底。
        google()
        maven { url = uri("https://dl.google.com/dl/android/maven2") }
        mavenCentral()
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
