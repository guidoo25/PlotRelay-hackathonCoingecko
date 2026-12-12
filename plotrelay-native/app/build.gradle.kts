import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

val riveAssetsBaseUrl = providers.gradleProperty("riveAssetsBaseUrl")
    .orElse(providers.environmentVariable("RIVE_ASSETS_BASE_URL"))
    .getOrElse("")
    .trim()
    .trimEnd('/')
val riveAssetsClientToken = providers.gradleProperty("riveAssetsClientToken")
    .orElse(providers.environmentVariable("RIVE_ASSETS_CLIENT_TOKEN"))
    .getOrElse("")
    .trim()
if (riveAssetsBaseUrl.isNotEmpty()) {
    val url = URI(riveAssetsBaseUrl)
    require(url.scheme == "https" && url.host != null && url.userInfo == null &&
        url.rawQuery == null && url.rawFragment == null) {
        "riveAssetsBaseUrl must be a public HTTPS URL without credentials, query or fragment"
    }
}

android {
    namespace = "com.example.plotrelay"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.plotrelay.guido"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.1.1"
        buildConfigField("String", "RIVE_ASSETS_BASE_URL", "\"$riveAssetsBaseUrl\"")
        buildConfigField("String", "RIVE_ASSETS_CLIENT_TOKEN", "\"$riveAssetsClientToken\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
                "String",
                "API_URL",
                "\"" + (project.findProperty("apiUrl") ?: "http://10.0.2.2:3000/api") + "\""
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("app.rive:rive-android:11.17.1")
    implementation("com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.0.7")
    implementation("io.github.funkatronics:multimult:0.2.0")
    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))
    implementation("com.google.firebase:firebase-messaging")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
