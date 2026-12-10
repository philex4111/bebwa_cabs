plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val debugApiUrl = providers.gradleProperty("bebwaApiBaseUrl")
    .orElse(providers.environmentVariable("BEBWA_API_BASE_URL"))
    .getOrElse("http://10.0.2.2:8080")
val releaseApiUrl = providers.gradleProperty("bebwaReleaseApiBaseUrl")
    .orElse(providers.environmentVariable("BEBWA_RELEASE_API_BASE_URL"))
    .getOrElse("https://api.bebwacabs.co.ke")
require(debugApiUrl.startsWith("http://") || debugApiUrl.startsWith("https://")) {
    "bebwaApiBaseUrl must be an HTTP(S) URL"
}
require(releaseApiUrl.startsWith("https://")) {
    "The release API URL must use HTTPS"
}

android {
    namespace = "co.ke.bebwacabs.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "co.ke.bebwacabs.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
        }
        release {
            isMinifyEnabled = true
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("io.ktor:ktor-client-core:3.0.3")
    implementation("io.ktor:ktor-client-android:3.0.3")
    implementation("io.ktor:ktor-client-content-negotiation:3.0.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
}
