import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Secrets live in local.properties (never committed). See local.properties.example.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val homeLocation: List<String> = localProps.getProperty("home.location", "").split(",").map { it.trim() }

android {
    namespace = "com.diy.homeview"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.diy.homeview"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

    }

    // Two builds (DECISIONS D1): "personal" keeps everything and the app id already installed on Neresh's phone, so it
    // updates in place; "play" is the Google Play app, without Ride Home (accessibility) and the Galaxy Buds tiles.
    flavorDimensions += "edition"
    productFlavors {
        create("personal") {
            dimension = "edition"
            // "lat,lng" of home, for Ride Home. Kept out of the source (a private address) and out of the Play build.
            buildConfigField("String", "HOME_LAT", "\"${homeLocation.getOrElse(0) { "" }}\"")
            buildConfigField("String", "HOME_LNG", "\"${homeLocation.getOrElse(1) { "" }}\"")
        }
        create("play") {
            dimension = "edition"
            // Placeholder until the store name is chosen in Phase 7 (it can never change after the first upload).
            applicationId = "app.vibe.display"
        }
    }

    buildTypes {
        release {
            // Shrunk by R8 and stripped of unused resources (Phase 5): a smaller download and faster start. The perf
            // build has used the same rules on the S23 since Phase 2.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Build used for every performance measurement: not debuggable and shrunk by R8, like a real release.
        // Debuggable Compose builds run several times slower, so numbers taken from them mislead.
        // Signed with the debug key so it installs over the debug build and keeps the app's data.
        create("perf") {
            initWith(getByName("release"))
            isDebuggable = false
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.palette.ktx)
    // 3D Galaxy Buds on the Home face (our own model in assets/buds), drawn into a TextureView.
    "personalImplementation"(libs.filament.android)
    "personalImplementation"(libs.filament.gltfio)
    "personalImplementation"(libs.filament.utils)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
