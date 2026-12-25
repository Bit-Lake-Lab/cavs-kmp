rootProject.name = "cavs-compose-chat"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}

// Where the SDK comes from (gradle.properties `cavs.sdk`):
//   source - this repository's own modules, built from source (the default here);
//   maven  - published artifacts: mavenLocal first, then GitHub Packages (gpr.user / gpr.key or
//            GITHUB_ACTOR / GITHUB_TOKEN), as an app outside this repository would use them.
val sdkMode = providers.gradleProperty("cavs.sdk").getOrElse("source")
if (sdkMode == "source") includeBuild("../..")

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        if (sdkMode == "maven") {
            mavenLocal { content { includeGroup("com.bitlakelab.cavs") } }
            maven("https://maven.pkg.github.com/Bit-Lake-Lab/cavs-kmp") {
                content { includeGroup("com.bitlakelab.cavs") }
                credentials {
                    username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).getOrElse("")
                    password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).getOrElse("")
                }
            }
        }
    }
    // The SDK's own versions, so the sample builds with what the SDK is built with.
    versionCatalogs {
        create("libs") { from(files("../../gradle/libs.versions.toml")) }
    }
}

include(":composeApp")
