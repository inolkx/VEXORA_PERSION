plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vexora.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vexora.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 26
        versionName = "0.13.0"

        // Keep only the native code for 64-bit ARM phones (almost all modern Android phones).
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        debug {
            // Built with assembleDebug, but optimized like a release: not debuggable and shrunk. Much smoother.
            isDebuggable = false
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = false
            // Signed with the debug key so it installs without a separate keystore.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Store native libraries compressed inside the APK, so the download is smaller.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // QR scanner for pasting server links with the camera.
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation(files("libs/libbox.aar"))
}

// After the debug APK is built, copy it to VEXORA.apk and remove the original.
val renameApk by tasks.registering(Copy::class) {
    val debugDir = layout.buildDirectory.dir("outputs/apk/debug")
    from(debugDir.map { it.file("app-debug.apk") })
    into(debugDir)
    rename { "VEXORA.apk" }
    doLast {
        debugDir.get().file("app-debug.apk").asFile.delete()
    }
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(renameApk)
}

// The APK listing must be written after the renamed file exists.
tasks.matching { it.name == "createDebugApkListingFileRedirect" }.configureEach {
    dependsOn(renameApk)
}
