import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val APP_VERSION = "1.0.9"
base.archivesName = "AirMouse-$APP_VERSION" // APK: AirMouse-1.0.3-release.apk, not app-release.apk

android {
    namespace = "dev.airmouse"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.airmouse"
        minSdk = 28
        targetSdk = 36
        versionCode = 10
        versionName = APP_VERSION
    }

    // Release key from android/keystore.properties (git-ignored). Without it, release falls back to the debug key.
    val keyProps = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
    signingConfigs {
        if (keyProps != null) create("release") {
            storeFile = rootProject.file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Debug key so `assembleRelease` yields an installable APK.
            // Real releases should be signed with their own key.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
