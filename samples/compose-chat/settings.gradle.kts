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
//   maven  - published artifacts (com.bitlakelab:cav-*, 0.2.0 or later): mavenLocal first, then
//            Maven Central, as an app outside this repository would use them.
val sdkMode = providers.gradleProperty("cavs.sdk").getOrElse("source")
if (sdkMode == "source") includeBuild("../..")

dependencyResolutionManagement {
    repositories {
        if (sdkMode == "maven") {
            // A version from `./gradlew publishToMavenLocal` wins over Maven Central's.
            mavenLocal { content { includeGroup("com.bitlakelab") } }
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
    // The SDK's own versions, so the sample builds with what the SDK is built with.
    versionCatalogs {
        create("libs") { from(files("../../gradle/libs.versions.toml")) }
    }
}

include(":composeApp")
