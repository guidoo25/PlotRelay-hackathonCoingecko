import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    id("com.google.gms.google-services")
}

val riveAssetsBaseUrl = providers.gradleProperty("riveAssetsBaseUrl")
    .orElse(providers.environmentVariable("RIVE_ASSETS_BASE_URL"))
    .getOrElse("")
    .trim()
    .trimEnd('/')
val localRiveClient = Properties().apply {
    val file = rootProject.file("rive-client.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
val riveAssetsClientToken = providers.gradleProperty("riveAssetsClientToken")
    .orElse(providers.environmentVariable("RIVE_ASSETS_CLIENT_TOKEN"))
    .orElse(localRiveClient.getProperty("riveAssetsClientToken", ""))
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
        versionCode = 7
        versionName = "0.1.5"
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
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation("androidx.fragment:fragment:1.8.9")
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("app.rive:rive-android:11.17.1")
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation(libs.multimult)
    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))
    implementation("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
