import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0"
    id("com.google.gms.google-services") version "4.4.4"
}

android {
    namespace = "com.teddy.bpositive"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.teddy.bpositive"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.0.5"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../app/src/main/AndroidManifest.xml")
            java.setSrcDirs(listOf("../app/src/main/java", "../app/src/main/kotlin"))
            res.setSrcDirs(listOf("../app/src/main/res"))
            assets.setSrcDirs(listOf("../app/src/main/assets"))
            jniLibs.setSrcDirs(listOf("../app/src/main/jniLibs"))
            resources.setSrcDirs(listOf("../app/src/main/resources"))
        }

        getByName("debug") {
            java.setSrcDirs(listOf("../app/src/debug/java", "../app/src/debug/kotlin"))
            res.setSrcDirs(listOf("../app/src/debug/res"))
            assets.setSrcDirs(listOf("../app/src/debug/assets"))
            jniLibs.setSrcDirs(listOf("../app/src/debug/jniLibs"))
            resources.setSrcDirs(listOf("../app/src/debug/resources"))
        }

        getByName("release") {
            java.setSrcDirs(listOf("../app/src/release/java", "../app/src/release/kotlin"))
            res.setSrcDirs(listOf("../app/src/release/res"))
            assets.setSrcDirs(listOf("../app/src/release/assets"))
            jniLibs.setSrcDirs(listOf("../app/src/release/jniLibs"))
            resources.setSrcDirs(listOf("../app/src/release/resources"))
        }

        getByName("test") {
            java.setSrcDirs(listOf("../app/src/test/java", "../app/src/test/kotlin"))
            resources.setSrcDirs(listOf("../app/src/test/resources"))
        }

        getByName("androidTest") {
            java.setSrcDirs(listOf("../app/src/androidTest/java", "../app/src/androidTest/kotlin"))
            resources.setSrcDirs(listOf("../app/src/androidTest/resources"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    signingConfigs {
        create("cloudDebug") {
            storeFile = rootProject.file("cloud-debug.jks")
            storePassword = providers.environmentVariable("CLOUD_DEBUG_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("CLOUD_DEBUG_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("CLOUD_DEBUG_KEY_PASSWORD").orNull
        }

        create("productionRelease") {
            storeFile = rootProject.file("production-release.jks")
            storePassword = providers.environmentVariable("PRODUCTION_RELEASE_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("PRODUCTION_RELEASE_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("PRODUCTION_RELEASE_KEY_PASSWORD").orNull
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("cloudDebug")
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
        }

        getByName("release") {
            signingConfig = signingConfigs.getByName("productionRelease")
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "../app/proguard-rules.pro"
            )
        }
    }
}

dependencies {
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.fragment:fragment:1.9.1")
    implementation("androidx.compose.ui:ui:1.11.2")
    implementation("androidx.compose.foundation:foundation:1.11.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui-tooling-preview:1.11.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.firebase:firebase-messaging:26.0.2")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("org.jetbrains.compose.components:components-resources:1.11.1")
    implementation("io.github.webrtc-sdk:android-prefixed-stripped:150.7871.09")

    testImplementation("junit:junit:4.13.2")
    // Android's local-test android.jar stubs throw for org.json methods; use the JVM implementation.
    testImplementation("org.json:json:20240303")
}
