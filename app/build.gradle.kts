plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// GitHub Actions her derlemede artan bir numara verir; sürüm numarası bu olur.
val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
// Güncelleme kontrolü için repo adı (ör. kullanici/ezan-vakti). Workflow otomatik verir.
val githubRepo = (project.findProperty("githubRepo") as String?) ?: ""
val keystoreFile: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.ezanvakti.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ezanvakti.app"
        minSdk = 26
        targetSdk = 36 // Play Store şartı: Android 16 (API 36)
        versionCode = runNumber
        versionName = "1.0.$runNumber"
    }

    // İki sürüm:
    //  github -> APK, uygulama içi güncelleme var (GitHub Releases)
    //  play   -> AAB, güncelleyici yok, Play Store'a yüklenir
    flavorDimensions += "dagitim"
    productFlavors {
        create("github") {
            dimension = "dagitim"
            buildConfigField("boolean", "GUNCELLEYICI", "true")
            buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
        }
        create("play") {
            dimension = "dagitim"
            buildConfigField("boolean", "GUNCELLEYICI", "false")
            buildConfigField("String", "GITHUB_REPO", "\"\"")
        }
    }

    signingConfigs {
        create("release") {
            if (keystoreFile != null) {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Güncellemenin üstüne kurulabilmesi için HER sürüm aynı anahtarla imzalanmalı.
            signingConfig = if (keystoreFile != null) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
}
