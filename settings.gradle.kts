pluginManagement {
    // 插件 marker 绕行只用于 AGP：0.2.16 验证过 com.android.application 的
    // *.gradle.plugin marker 偶发同步滞后，直接映射到 Google Maven 上的实现
    // artifact com.android.tools.build:gradle:9.2.1 可稳定拉取。
    //
    // 0.2.25 编译修补曾给 org.jetbrains.kotlin.plugin.compose 也加 useModule，
    // 但那版 CI 报 "could not resolve plugin artifact
    // org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0" —— 映射生效了、
    // 实现 artifact 本身也没拉到。已核实 repo1.maven.org 与
    // repo.maven.apache.org 上该版本的 .jar/.module/.pom 均齐全，坐标无误。
    // 且 0.2.24 的 settings 与 0.2.16~0.2.23 完全相同（那些轮次全部编译成功），
    // 说明是 CI 仓库/CDN 的临时同步或 negative cache，不是配置错误。
    // 故撤销 compose 映射，回到长期验证过的标准 marker 解析；抖动交给
    // workflow 的多轮 --refresh-dependencies 重试熬过去。
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.application") {
                val ver = requested.version ?: "9.2.1"
                useModule("com.android.tools.build:gradle:$ver")
            }
        }
    }
    repositories {
        // Central 官方直连优先（Kotlin 全家桶在此），另一官方域名作备用节点，
        // 其次 mavenCentral() 默认 CDN，Google / dl.google / Plugin Portal 兜底。
        maven { url = uri("https://repo1.maven.org/maven2") }
        maven { url = uri("https://repo.maven.apache.org/maven2") }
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
