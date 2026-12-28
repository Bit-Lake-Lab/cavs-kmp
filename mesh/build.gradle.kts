import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSetTree
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.dokka)
    `maven-publish`
}

description = "On-device AI for Kotlin Multiplatform: models pulled from a CAVS DB source, verified and run on the device by the CAVS Mesh runtime (Android, iOS, desktop JVM)."

/** Where scripts/build-natives.sh puts the runtime for each iOS target. */
val iosNatives = mapOf(
    "iosArm64" to layout.projectDirectory.dir("natives/ios-arm64"),
    "iosSimulatorArm64" to layout.projectDirectory.dir("natives/ios-simulator-arm64"),
)

/** The SDK's version, readable at run time (CavsMesh.sdkVersion). */
val sdkVersionSource = tasks.register("generateSdkVersion") {
    val out = layout.buildDirectory.dir("generated/sdkVersion/commonMain/kotlin")
    val v = project.version.toString()
    inputs.property("version", v)
    outputs.dir(out)
    doLast {
        val f = out.get().file("com/bitlakelab/cavs/mesh/SdkVersion.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package com.bitlakelab.cavs.mesh\n\n" +
                "/** The version of this SDK (com.bitlakelab:cav-runtime). */\n" +
                "const val SDK_VERSION: String = \"$v\"\n",
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
        publishLibraryVariants("release")
        // The device tests share commonTest's scenarios.
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        instrumentedTestVariant.sourceSetTree.set(KotlinSourceSetTree.test)
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.compilations.getByName("main").cinterops.create("cavs_mesh") {
            definitionFile.set(project.file("src/nativeInterop/cinterop/cavs_mesh.def"))
            includeDirs(project.file("src/nativeInterop/cinterop"))
            // The static library goes inside the klib when it has been built; without it
            // the bindings still compile (and only linking an executable fails).
            val dir = iosNatives.getValue(target.name).asFile
            val lib = dir.resolve("libmesh_ffi.a")
            if (lib.isFile) {
                extraOpts("-libraryPath", dir.absolutePath, "-staticLibrary", "libmesh_ffi.a")
                // Rebuilt runtime, rebuilt klib: the library is an input of the cinterop
                // task, which otherwise only sees the .def and the header.
                tasks.named(interopProcessingTaskName) {
                    inputs.file(lib).withPropertyName("staticLibrary").withPathSensitivity(PathSensitivity.NONE)
                }
            }
        }
    }

    // Android and the desktop JVM share one JNI source set: jniMain.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jni") {
                withAndroidTarget()
                withJvm()
            }
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(sdkVersionSource)
            dependencies {
                api(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test.junit)
        }
        getByName("androidInstrumentedTest") {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlin.test.junit)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.ext.junit)
            }
        }
    }
}

android {
    namespace = "com.bitlakelab.cavs.mesh"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The JNI entry points are found by name from native code: keep them in apps
        // that shrink their code.
        consumerProguardFiles("consumer-rules.pro")
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packaging {
        // The runtime is stripped already; keep it as built.
        jniLibs.keepDebugSymbols += "**/libmesh_ffi.so"
    }
}

// The media the device tests send (src/commonTest/resources/media), as the test APK's assets.
androidComponents {
    onVariants { variant ->
        variant.androidTest?.sources?.assets?.addStaticSourceDirectory("src/commonTest/resources")
    }
}

// The integration tests read where the models are from the environment; pass it through.
val testEnv = listOf(
    "CAVS_KMP_TEST_SOURCE", "CAVS_KMP_TEST_TOKEN", "CAVS_KMP_TEST_REQUIRES", "CAVS_KMP_TEST_MODEL",
    "CAVS_KMP_TEST_GEMMA3", "CAVS_KMP_TEST_FUNCTIONGEMMA", "CAVS_KMP_TEST_EMBED",
    "CAVS_KMP_TEST_GEMMA4", "CAVS_KMP_TEST_IMAGE", "CAVS_KMP_TEST_AUDIO",
    "CAVS_KMP_TEST_SEGMENT", "CAVS_KMP_TEST_EMBED_MEDIA", "CAVS_KMP_TEST_TRANSCRIBE", "CAVS_KMP_TEST_SPEAK",
    "CAVS_KMP_TEST_FILE", "CAVS_KMP_TEST_CATALOG", "CAVS_KMP_TEST_CATALOG_MODEL",
)

// The media the tests send, unless the environment names others.
val testMedia = mapOf(
    "CAVS_KMP_TEST_IMAGE" to file("src/commonTest/resources/media/red-circle.png").absolutePath,
    "CAVS_KMP_TEST_AUDIO" to file("src/commonTest/resources/media/remind-milk.wav").absolutePath,
)
fun testValue(k: String): String? = System.getenv(k) ?: testMedia[k]

tasks.withType<Test>().configureEach {
    testEnv.forEach { k -> testValue(k)?.let { environment(k, it) } }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    // simctl hands SIMCTL_CHILD_<name> to the test process as <name>.
    testEnv.forEach { k -> testValue(k)?.let { environment("SIMCTL_CHILD_$k", it) } }
}

/** The jar carries the desktop libraries, so their terms and notices travel with it. */
tasks.named<Jar>("jvmJar") {
    from(rootProject.files("LICENSE-BINARIES.md", "THIRD-PARTY-NOTICES.txt")) { into("META-INF/cav-runtime") }
}
