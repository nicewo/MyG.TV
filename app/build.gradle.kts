import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val anahtar = System.getenv("MYG_KEYSTORE_FILE")?.let(::File)?.takeIf { it.exists() }
val surumNo = System.getenv("MYG_VERSION")?.toIntOrNull() ?: 4

android {
    namespace = "com.mygtech.mygtv"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "com.mygtech.mygtv"; minSdk = 26; targetSdk = 34; versionCode = surumNo; versionName = "1.0.$surumNo" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    signingConfigs {
        if (anahtar != null) create("yayin") {
            storeFile = anahtar
            storePassword = System.getenv("MYG_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("MYG_KEY_ALIAS")
            keyPassword = System.getenv("MYG_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Anahtar yalnızca GitHub Actions'ta var; yerel derleme debug anahtarıyla imzalanır
            signingConfig = signingConfigs.getByName(if (anahtar != null) "yayin" else "debug")
        }
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
