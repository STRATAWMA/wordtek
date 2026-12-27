import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Telegram api_id / api_hash can be baked in at build time (optional).
// Put TELEGRAM_API_ID / TELEGRAM_API_HASH in local.properties, or leave them
// out and enter the values in the app's Settings screen instead.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val apiIdProp: String = localProps.getProperty("TELEGRAM_API_ID") ?: "0"
val apiHashProp: String = localProps.getProperty("TELEGRAM_API_HASH") ?: ""

// The native TDLib bridge is only compiled when libtdjson.so has actually been
// placed in src/main/jniLibs/<abi>/. Without it the app still builds and the
// file-explorer half works; the Telegram half reports that TDLib is missing.
// See docs/TDLIB.md.
val tdlibAbis: List<String> = file("src/main/jniLibs")
    .listFiles()
    ?.filter { it.isDirectory && File(it, "libtdjson.so").exists() }
    ?.map { it.name }
    ?.sorted()
    .orEmpty()
val tdlibPresent = tdlibAbis.isNotEmpty()

android {
    namespace = "com.wordtek.telegrab"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.wordtek.telegrab"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "1.4"

        buildConfigField("int", "TELEGRAM_API_ID", apiIdProp)
        buildConfigField("String", "TELEGRAM_API_HASH", "\"$apiHashProp\"")
        buildConfigField("boolean", "TDLIB_BUNDLED", tdlibPresent.toString())

        if (tdlibPresent) {
            // The bridge is pure C and libtdjson.so is built with a static C++
            // runtime, so no STL needs to be selected or shipped here.
            ndk { abiFilters += tdlibAbis }
        }
    }

    if (tdlibPresent) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }


    // Release signing. Keystore details come from local.properties (never
    // committed); without them the release build falls back to the debug key so
    // that `assembleRelease` still yields an installable APK.
    val releaseStoreFile = localProps.getProperty("RELEASE_STORE_FILE")
    val hasReleaseKeystore = releaseStoreFile != null && file(releaseStoreFile).exists()
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD")
                keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // Name the APK after what is actually in it, so a cached download of an
    // older build cannot be mistaken for a new one.
    applicationVariants.all {
        val tdlibTag = if (tdlibPresent) "tdlib-" + tdlibAbis.joinToString("-") else "no-tdlib"
        outputs.all {
            (this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl)?.outputFileName =
                "TeleGrab-$versionName-$tdlibTag-$name.apk"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
    lint {
        abortOnError = false
    }
    testOptions {
        unitTests {
            // Logic under test only touches android.util.Log incidentally; let the
            // stubs return defaults instead of throwing.
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coil.gif)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.androidx.webkit)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)

}
