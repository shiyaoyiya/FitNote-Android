plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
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
        versionCode = 2
        versionName = "1.0.0"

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
        release {
            if (!releaseKeystorePath.orNull.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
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
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.espresso.intents)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
