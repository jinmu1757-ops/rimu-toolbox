import java.util.Properties

// AGP 9.x 自带 Kotlin 编译支持，不要再显式应用独立的 Kotlin Android 插件，
// 否则会触发 AgpWithBuiltInKotlinAppliedCheck 报错。只保留 compose 编译器子插件。
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 签名文件只放在本地 / GitHub Secrets 中，仓库里只有 .example
val ksProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKey = ksProps.getProperty("storeFile")?.isNotBlank() == true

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
        versionCode = 1
        versionName = "0.1.0"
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
            // 没配 Secrets 时自动退回 debug 签名，保证第一次 push 也能出包
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("rimu")
            else signingConfigs.getByName("debug")
        }
        debug { isMinifyEnabled = false }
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
    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.kotlinx.coroutines.android)
}
