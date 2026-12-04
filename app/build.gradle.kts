plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI passes -PversionCode=<run number>; local builds default to 1.
val ciVersionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1

// Optional stable release key (set by the GitHub Actions workflow from repo secrets).
// Without it, release builds are signed with the debug key so the APK still installs.
val keystorePath: String? = System.getenv("LAUNCHER_KEYSTORE")

android {
    namespace = "com.retniw.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.retniw.launcher"
        minSdk = 26
        targetSdk = 34
        versionCode = ciVersionCode
        versionName = "1.0.$ciVersionCode"
        // Ship English resources only: drops ~80 locales of library strings from the APK.
        resourceConfigurations += listOf("en")
        vectorDrawables.useSupportLibrary = false
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("LAUNCHER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LAUNCHER_KEY_ALIAS")
                keyPassword = System.getenv("LAUNCHER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/**/*.kotlin_builtins",
                "/kotlin/**",
                "DebugProbesKt.bin",
            )
        }
    }

    // Keep the dependency metadata blob out of the APK (it is only useful to the Play Store).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

composeCompiler {
    // Treat our model classes as stable so unchanged rows are skipped during recomposition.
    stabilityConfigurationFile = project.layout.projectDirectory.file("compose-stability.conf")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // Installs the baseline profiles that ship inside Compose (and ours) on sideloaded installs,
    // so the app starts and scrolls AOT-compiled instead of interpreted.
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
}
