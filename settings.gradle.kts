pluginManagement {
    // 标准配置，不加 resolutionStrategy / 自定义映射。
    // Kotlin 2.5.0 的 *.gradle.plugin marker 于 2026-12-03 进入 Maven Central，
    // 把 mavenCentral() 放第一位直连 Central，避开 Plugin Portal CDN 节点的同步差异。
    repositories {
        mavenCentral()
        google()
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
