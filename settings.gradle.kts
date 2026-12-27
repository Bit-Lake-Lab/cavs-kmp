rootProject.name = "cavs-kmp"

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
    }
}

// Published as com.bitlakelab:cav-runtime, :cav-models and :cav-compose; the folders keep
// their names.
include(":cav-runtime")
project(":cav-runtime").projectDir = file("mesh")
include(":cav-models")
project(":cav-models").projectDir = file("models")
include(":cav-compose")
project(":cav-compose").projectDir = file("compose")
