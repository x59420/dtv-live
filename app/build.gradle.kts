plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.dtvg.glass"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.dtvg.glass"
        // miuix-blur (same as KernelSU) requires API 33+
        minSdk = 33
        targetSdk = 36
        versionCode = 59
        versionName = "1.5.6"
    }

    buildFeatures { compose = true; buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // Fixed signing key in the project: every build (local/CI, debug/release)
    // has the same signature, so new builds install over the old one and
    // app data (follows/settings) is kept. Do not publish this keystore.
    signingConfigs {
        // Keystore and passwords come from CI secrets (repo is public);
        // locally, drop dtv-release.keystore in the root and set the env vars.
        val storePass = System.getenv("DTV_STORE_PASSWORD")
        val keyPass = System.getenv("DTV_KEY_PASSWORD") ?: storePass
        getByName("debug") {
            storeFile = rootProject.file("dtv-release.keystore")
            storePassword = storePass
            keyAlias = "dtv"
            keyPassword = keyPass
        }
        create("release") {
            storeFile = rootProject.file("dtv-release.keystore")
            storePassword = storePass
            keyAlias = "dtv"
            keyPassword = keyPass
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            // R8 code shrinking/obfuscation/optimization + resource shrinking.
            // The bulk of the unminified APK is unused library code (thousands of
            // material-icons-extended / miuix symbol icons, unused Miuix/
            // Media3/Ktor surface) and unused library resources; only ~42 material
            // icons and ~23 miuix symbol icons are actually referenced.
            // Reflective/JNI entry points that R8 cannot see are kept in
            // proguard-rules.pro (serialization companions, Media3 HLS factory,
            // Rhino Native*/VMBridge, QuickJS JNI, HiddenApiBypass).
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-process:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
    implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
    implementation("org.jetbrains.compose.ui:ui:1.13.0")
    // material-icons-extended stays: ~42 Icons.Filled/Outlined/AutoMirrored
    // icons are referenced (several extended-only, e.g. AspectRatio, Swipe,
    // ViewCarousel, Brightness*); R8 tree-shakes the unused icon classes.
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("io.github.kyant0:shapes:1.2.1")

    // Miuix (HyperOS-style Compose UI) — same library and version as KernelSU v3.3.2
    val miuixVersion = "0.9.5-rc06"
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuixVersion")
    // Screens.kt references miuix-material types directly (GlassMaterials/
    // GlassEdgeStrokes for the picture-following player buttons); the
    // miuix docs require an explicit dependency for direct type use.
    implementation("top.yukonga.miuix.kmp:miuix-material-android:$miuixVersion")

    // upstream interface layer dependencies (copied from dtv_mobile shared/build.gradle.kts)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    val ktorVersion = "2.3.12"
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("io.ktor:ktor-client-cio:$ktorVersion")
    implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
    implementation("io.ktor:ktor-client-websockets:$ktorVersion")
    implementation("org.mozilla:rhino:1.7.14")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("app.cash.quickjs:quickjs-android:0.9.2")
    implementation("com.google.zxing:core:3.5.3")
    val media3Version = "1.3.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    // KernelSU's predictive-back toggle flips ApplicationInfo.setEnableOnBackInvokedCallback
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.2")
}

// TEMP diagnostic: surface Kotlin compile errors as workflow annotations
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    logging.addStandardErrorListener { raw ->
        val line = raw.toString()
        if (line.startsWith("e:") || line.contains("error:")) {
            println("::error::" + line.replace("%", "%25").replace("\n", "%0A"))
        }
    }
    logging.addStandardOutputListener { raw ->
        val line = raw.toString()
        if (line.startsWith("e:") || line.contains("error:")) {
            println("::error::" + line.replace("%", "%25").replace("\n", "%0A"))
        }
    }
}
