plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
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
    val bom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    // JellyFab: قائمة الفاب اللي بتتمدد على قوس بفيزياء سبرينج (Apache-2.0)
    implementation("io.github.iprashantpanwar:jellyfab:2.0.0")
    testImplementation("junit:junit:4.13.2")
}
