plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-parcelize")
}

val packageName = "com.kakao.taxi"
val samsungHealthAars = fileTree("libs") { include("samsung-health-data-api-*.aar") }
val hasSamsungHealthSdk = !samsungHealthAars.isEmpty

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

android {
    namespace = packageName
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt())
    }

    defaultConfig {
        applicationId = "com.kakao.taxi"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // Overwritten by CI when building from a vX.Y tag
        versionCode = 59
        versionName = "3.15.0"

        buildConfigField("String", "GITHUB_OWNER", "\"Nessuno6\"")
        buildConfigField("String", "GITHUB_REPO", "\"NowBrief\"")
        buildConfigField("boolean", "HAS_SAMSUNG_HEALTH_SDK", hasSamsungHealthSdk.toString())
    }
    sourceSets {
        getByName("main") {
            java.srcDir(if (hasSamsungHealthSdk) "src/samsungHealth/kotlin" else "src/noSamsungHealth/kotlin")
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        create("sign")
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles("proguard-rules.pro")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("sign")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
    }
    @Suppress("UnstableApiUsage")
    androidResources {
        localeFilters.add("en")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material.icons.core)
    implementation(libs.material.icons.extended)

    // Feature Dependencies
    implementation(libs.androidx.palette.ktx)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.zhanghai.preference)
    implementation(libs.skydoves.colorpicker)

    // Health Connect — reads steps, sleep, HR from Samsung Health / Google Fit etc.
    implementation(libs.health.connect.client)

    // Optional Samsung Health Data SDK (drop samsung-health-data-api-*.aar into app/libs/ for native Energy Score & Sleep Score)
    if (hasSamsungHealthSdk) {
        implementation(samsungHealthAars)
        implementation("com.google.code.gson:gson:2.11.0")
    }

    // Liquid Glass / Aurora visual system
    implementation(libs.kyant.backdrop)              // Compose: io.github.kyant0:backdrop
    implementation(libs.kyant.shapes)                 // Compose: io.github.kyant0:shapes (provides com.kyant.shapes.Capsule)
    implementation(libs.qmdeve.liquidglass.core)      // View/XML: com.qmdeve.liquidglass:core (Android 13+, degrades gracefully below)

    // One UI 9 frosted glass blur (Haze)
    implementation(libs.haze)

    // On-device AI via Android AICore (ML Kit GenAI Prompt API — Gemini Nano, zero API keys)
    implementation(libs.mlkit.genai.prompt)

    // Periodic 24-hour background auto-update checks against GitHub Releases
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

}

apply(from = rootProject.file("signing.gradle"))