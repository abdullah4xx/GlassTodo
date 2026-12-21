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
        versionCode = 11
        versionName = "1.9.0"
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
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size.class)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.work.runtime.ktx)
    // JellyFab: قائمة الفاب اللي بتتمدد على قوس بفيزياء سبرينج (Apache-2.0)
    implementation(libs.jellyfab)
    testImplementation(libs.junit)
}
