plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.baselineprofile)
}

// 生产签名只从本机环境变量或 ~/.gradle/gradle.properties 读取，不入库。
val releaseKeystorePath = providers.gradleProperty("FITNOTE_RELEASE_KEYSTORE")
    .orElse(providers.environmentVariable("FITNOTE_RELEASE_KEYSTORE"))
val releaseStorePassword = providers.gradleProperty("FITNOTE_RELEASE_STORE_PASSWORD")
    .orElse(providers.environmentVariable("FITNOTE_RELEASE_STORE_PASSWORD"))
val releaseKeyAlias = providers.gradleProperty("FITNOTE_RELEASE_KEY_ALIAS")
    .orElse(providers.environmentVariable("FITNOTE_RELEASE_KEY_ALIAS"))
    .orElse("fitnote")
val releaseKeyPassword = providers.gradleProperty("FITNOTE_RELEASE_KEY_PASSWORD")
    .orElse(providers.environmentVariable("FITNOTE_RELEASE_KEY_PASSWORD"))

android {
    namespace = "com.fitnote.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.fitnote.app"
        minSdk = 33
        targetSdk = 37
        versionCode = 275
        versionName = "1.3.12"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = releaseKeystorePath.orNull
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = releaseStorePassword.orNull
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.orNull
            }
        }
    }

    buildTypes {
        debug {
            // 调试包使用独立包名（com.fitnote.app.debug），可与手机上已安装的正式版/其他版本共存，
            // 避免覆盖或卸载正式版。
            applicationIdSuffix = ".debug"
            isDebuggable = false
            // 仅本机模拟器端到端（androidTest）时传 -PfitnoteE2eNoOpt=true：优化过的 debug 包会把
            // androidx.tracing.Trace.endSection 裁掉，AndroidJUnitRunner 在 onCreate 即 NoSuchMethodError。
            // 正常打包（不传该属性）行为不变。
            val e2eNoOpt = providers.gradleProperty("fitnoteE2eNoOpt").orNull == "true"
            optimization {
                enable = !e2eNoOpt
                if (!e2eNoOpt) {
                    packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
                }
            }
        }
        release {
            if (!releaseKeystorePath.orNull.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
        // 真机性能对照包：继承 release 的 R8 优化与 release 版 Compose 运行时（debug 包里的
        // Compose 调试检查 / LiveLiteral 开销 AOT 消不掉），用 debug 签名、独立包名 .perf，
        // 可与正式版和 debug 包共存，仅用于本机装包测帧，不发布到在线更新。
        create("perf") {
            initWith(getByName("release"))
            applicationIdSuffix = ".perf"
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore)
    implementation(libs.gson)
    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.espresso.intents)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // 仅调试包：玻璃质感调试页直接使用 mochi-compose 原版组件做对照，正式包不引入
    debugImplementation(libs.mochi.compose)
    baselineProfile(project(":baselineprofile"))
}


