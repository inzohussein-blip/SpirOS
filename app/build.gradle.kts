plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.spiros.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.spiros.app"
        minSdk = 30
        targetSdk = 37
        // CI run number, so every published build updates in place over the previous one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        // The SpirOS version (gradle.properties); the build number is versionCode.
        versionName = providers.gradleProperty("spirosVersion").get()

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
            }
        }
    }

    // Two apps from one codebase:
    //  - secure: SpirOS itself, modern targetSdk with every Android hardening. It holds
    //    all secrets (vault, space, keys) and the whole UI.
    //  - engine: "SpirOS Engine", a headless helper (no icon, no secrets) that runs the
    //    Linux system (proot) and the private AI. Running programs from app storage is
    //    only allowed for apps targeting API 28 or lower (like Termux), so only this
    //    small helper targets 28. SpirOS installs it on demand and drives it over
    //    Binder; both sides only talk to apps signed with the SpirOS key.
    flavorDimensions += "edition"
    productFlavors {
        create("secure") {
            dimension = "edition"
            isDefault = true
        }
        create("engine") {
            dimension = "edition"
            applicationIdSuffix = ".engine"
            versionNameSuffix = "-engine"
            targetSdk = 28
        }
    }

    signingConfigs {
        // Fixed debug key so CI builds update in place instead of forcing an
        // uninstall (which would wipe the vault). Never used for releases.
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        // What users install: optimised by R8 and not debuggable, which makes the
        // Compose UI noticeably faster than the debug build. Signed with the same
        // project key as debug builds, so it updates over them keeping all data.
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }
    // One APK per ABI: phones get only arm64 (QEMU is ~40 MB per ABI); the x86_64 APK
    // exists for the Lab self-test on the CI emulator.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    lint {
        // CI runs lintDebug only to catch calls to APIs newer than minSdk.
        checkOnly += "NewApi"
        abortOnError = true
    }
    packaging {
        jniLibs {
            // Extract native libs to nativeLibraryDir: the bundled QEMU executable must
            // exist as a real file there to be executed.
            useLegacyPackaging = true
            // QEMU and its libraries arrive already stripped from Termux; don't let the
            // build rewrite them again.
            keepDebugSymbols += "**/*.so"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.tink.android)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}

// AGP 9 compiles Kotlin itself (built-in Kotlin); options go here.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
