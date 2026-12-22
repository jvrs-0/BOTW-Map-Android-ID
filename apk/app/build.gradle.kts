plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.botwmap"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.botwmap"
        minSdk = 24
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0"
    }
    signingConfigs {
        create("app") {
            val p = System.getenv("KEYSTORE_PATH")
            if (p != null && file(p).length() > 0) {
                storeFile = file(p)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            val p = System.getenv("KEYSTORE_PATH")
            if (p != null && file(p).length() > 0) signingConfig = signingConfigs.getByName("app")
        }
        getByName("debug") {
            val p = System.getenv("KEYSTORE_PATH")
            if (p != null && file(p).length() > 0) signingConfig = signingConfigs.getByName("app")
        }
    }
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += listOf("png", "jpg", "jpeg", "webp", "mp3", "ogg", "json") }
}
