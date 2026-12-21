plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mahmoud.bookfinder"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mahmoud.bookfinder"
        minSdk = 24
        targetSdk = 34
        val build = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 2
        versionCode = build
        versionName = "2.$build"
    }

    flavorDimensions += "dist"
    productFlavors {
        create("full") { dimension = "dist"; buildConfigField("boolean", "FULL", "true") }
        create("play") { dimension = "dist"; buildConfigField("boolean", "FULL", "false") }
    }

    // مفتاح ثابت داخل المشروع حتى تُثبَّت كل نسخة جديدة فوق السابقة دون حذف
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
