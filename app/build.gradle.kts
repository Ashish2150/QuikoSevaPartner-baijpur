plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
}

val developmentApiOrigin = providers.gradleProperty("QUIKOSEVA_API_ORIGIN")
    .orElse("https://quikoseva.quiko.cloud").get().trimEnd('/')
require(Regex("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?").matches(developmentApiOrigin)) {
    "QUIKOSEVA_API_ORIGIN must be an HTTPS origin without a path"
}

val playWebClientId = "486106289701-f0bq1od6adg788munn3e8p87l42kqhc5.apps.googleusercontent.com"
val webClientId = providers.gradleProperty("QUIKOSEVA_WEB_CLIENT_ID")
    .orElse(playWebClientId)
    .get().trim()
require(Regex("[0-9]+-[A-Za-z0-9_-]+[.]apps[.]googleusercontent[.]com").matches(webClientId)) {
    "QUIKOSEVA_WEB_CLIENT_ID must be a Google OAuth web client ID"
}

android {
    namespace = "com.quikoseva.quikosevapartner"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.quikoseva.quikosevapartner"
        minSdk = 28
        targetSdk = 36
        versionCode = 4
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "WEB_CLIENT_ID", "\"$webClientId\"")
            buildConfigField("String", "API_BASE_URL", "\"$developmentApiOrigin/api/v1/\"")
        }
        release {
            buildConfigField("String", "WEB_CLIENT_ID", "\"$playWebClientId\"")
            buildConfigField("String", "API_BASE_URL", "\"https://quikoseva.quiko.cloud/api/v1/\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Repositories log through android.util.Log; return defaults instead of throwing in JVM tests.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.google.id)

    implementation(libs.coil.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
