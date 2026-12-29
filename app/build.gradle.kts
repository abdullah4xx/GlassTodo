plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
base { archivesName.set("GlassTodo") }

android {
    namespace = "com.abdullah.glasstodo"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.abdullah.glasstodo"
        minSdk = 26
        targetSdk = 34
        versionCode = 58
        versionName = "1.10.20"
    }
    signingConfigs {
        create("release") {
            val ks = System.getenv("GLASSTODO_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("GLASSTODO_KEYSTORE_PASSWORD")
                keyAlias = "glasstodo"
                keyPassword = System.getenv("GLASSTODO_KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.work.runtime.ktx)
    // بلور حقيقي للمحتوى اللي ورا القائمة، من مكتبة haze
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    testImplementation(libs.junit)
}
