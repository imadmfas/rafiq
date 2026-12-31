pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "BYDAssistantNG"
include(":app")
include(":phone")

// Only for the emulator test of the cable: -PfakeClimate
if (gradle.startParameter.projectProperties.containsKey("fakeClimate")) {
    include(":fakeclimate")
    project(":fakeclimate").projectDir = file("tools/fakeclimate")
}
