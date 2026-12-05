pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                val ver = requested.version ?: "2.5.0"
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$ver")
            }
        }
    }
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
