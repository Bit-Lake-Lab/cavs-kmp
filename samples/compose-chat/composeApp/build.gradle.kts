import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

/** The SDK's version: any in source mode (the included build answers), this one in maven mode. */
val sdk = providers.gradleProperty("cavs.sdk.version").get()

/** Compose for Desktop's artifact for this machine. */
val desktopHost: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "arm64" else "x64"
    when {
        "mac" in os -> "macos-$arch"
        "win" in os -> "windows-$arch"
        else -> "linux-$arch"
    }
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation("com.bitlakelab:cav-runtime:$sdk")
            implementation("com.bitlakelab:cav-compose:$sdk")
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        jvmMain.dependencies {
            implementation("org.jetbrains.compose.desktop:desktop-jvm-$desktopHost:${libs.versions.composeMultiplatform.get()}")
            implementation(libs.kotlinx.coroutines.swing)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test.junit)
            implementation(libs.compose.ui.test.junit4)
        }
    }
}

android {
    namespace = "com.bitlakelab.cavs.sample.chat"
    // Compose Multiplatform 1.13 compiles against Android 37.1, a minor API level, which an
    // app that uses it must compile against too.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.bitlakelab.cavs.sample.chat"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        // The runtime is built for these two (phones and the emulator on a 64-bit host).
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packaging {
        // The runtime library is stripped already.
        jniLibs.keepDebugSymbols += "**/libmesh_ffi.so"
    }
}

compose.desktop {
    application {
        mainClass = "com.bitlakelab.cavs.sample.chat.MainKt"
    }
}

// The end-to-end test reads its model source from the environment; pass it through.
tasks.withType<Test>().configureEach {
    listOf(
        "CAVS_SAMPLE_SOURCE", "CAVS_SAMPLE_TOKEN", "CAVS_SAMPLE_MODEL", "CAVS_SAMPLE_DATA_DIR",
        "CAVS_SAMPLE_DEVICE", "CAVS_SAMPLE_THREADS", "CAVS_SAMPLE_MAX_TOKENS",
    ).forEach { k ->
        System.getenv(k)?.let { environment(k, it) }
    }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}

// `./gradlew :composeApp:run` passes these to the desktop app.
tasks.withType<JavaExec>().configureEach {
    listOf(
        "cavs.sample.source", "cavs.sample.token", "cavs.sample.model", "cavs.sample.dataDir",
        "cavs.sample.device", "cavs.sample.threads", "cavs.sample.maxTokens",
    ).forEach { k ->
        providers.systemProperty(k).orNull?.let { systemProperty(k, it) }
    }
}
