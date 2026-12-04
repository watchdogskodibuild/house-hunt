import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Each CI build gets a higher version code so new APKs install over old ones (keeping your data).
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// Firebase settings for live sync come from app/google-services.json when it exists.
// Without it the app still builds and works, just without sync.
@Suppress("UNCHECKED_CAST")
val firebaseConfig: Map<String, String> = run {
    val f = file("google-services.json")
    if (!f.exists()) return@run emptyMap<String, String>()
    val root = JsonSlurper().parse(f) as Map<String, Any?>
    val info = root["project_info"] as Map<String, Any?>
    val clients = root["client"] as List<Map<String, Any?>>
    fun pkg(c: Map<String, Any?>): Any? =
        ((c["client_info"] as Map<String, Any?>)["android_client_info"] as Map<String, Any?>)["package_name"]
    val client = clients.firstOrNull { pkg(it) == "com.househunt.app" } ?: clients.first()
    val appId = (client["client_info"] as Map<String, Any?>)["mobilesdk_app_id"] as String
    val apiKey = (client["api_key"] as List<Map<String, Any?>>).first()["current_key"] as String
    mapOf(
        "FB_APP_ID" to appId,
        "FB_API_KEY" to apiKey,
        "FB_PROJECT_ID" to (info["project_id"] as String),
    )
}

android {
    namespace = "com.househunt.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.househunt.app"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.1.$buildNumber"
        listOf("FB_APP_ID", "FB_API_KEY", "FB_PROJECT_ID").forEach { key ->
            buildConfigField("String", key, "\"${firebaseConfig[key] ?: ""}\"")
        }
    }

    signingConfigs {
        // A fixed key so every build can be installed as an update over the previous one.
        create("release") {
            storeFile = file("release.keystore")
            storePassword = "househunt"
            keyAlias = "househunt"
            keyPassword = "househunt"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Live sync
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}
