import java.util.Properties

// AGP 9.x 自带 Kotlin 编译支持，不要再显式应用独立的 Kotlin Android 插件，
// 否则会触发 AgpWithBuiltInKotlinAppliedCheck 报错。只保留 compose 编译器子插件。
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 仓库自带一份「CI 公开测试签名」(ci-signing.jks + keystore.properties)，
// 保证每次 Actions 编译用同一把 key，更新测试包不会再提示签名不一致。
// 若配置了 KEYSTORE_BASE64 等 Secrets，workflow 会覆盖 keystore.properties，
// 那时 storeFile 指向 rimu-toolbox.jks，自动切换成正式签名。
val ksProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKey = ksProps.getProperty("storeFile")?.isNotBlank() == true
    && rootProject.file(ksProps.getProperty("storeFile")).exists()

android {
    namespace = "com.rimu.toolbox"
    // Miuix 0.9.5-rc04 的 AAR 元数据硬性要求 minCompileSdk = 37.2
    // （与 HyperLyric 同款写法：compileSdk 37 + compileSdkMinor 2）
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.rimu.toolbox"
        minSdk = 26
        targetSdk = 37
        versionCode = 44
        versionName = "0.2.42"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("rimu") {
                storeFile = rootProject.file(ksProps.getProperty("storeFile"))
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 固定 CI 签名（或 Secrets 注入的正式签名），绝不用临时 debug keystore
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("rimu")
        }
        debug {
            isMinifyEnabled = false
            // debug 包也用同一把 key，避免 release/debug 混装时签名冲突
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("rimu")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    // 首页卡片交错淡入 / 上滑进场动画（版本由 Compose BOM 管理）
    implementation("androidx.compose.animation:animation")
    // HorizontalPager：主界面跟手左右滑动切 Tab
    implementation("androidx.compose.foundation:foundation")
    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons.symbol)
    // Miuix 官方导航：独立页面栈 + 预测性返回转场
    implementation(libs.miuix.nav.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.blur.android)
    // 0.2.32：HyperLyric 下一句歌词排序组件同款拖拽引擎
    implementation(libs.reorderable)
    implementation(libs.kotlinx.coroutines.android)
    // 0.2 数据接入：OkHttp（普通 Maven 依赖，不需要额外 Gradle 插件）
    // 解析统一用 Android 内置的 org.json，避免引入 serialization 编译器插件。
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // 二维码登录：本地把官方登录 url 编码成二维码，不经第三方二维码服务
    implementation(libs.zxing.core)
}
