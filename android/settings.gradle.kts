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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google-hosted Maven Central mirror: avoids repo.maven.apache.org
        // rate limits (HTTP 429) breaking CI dependency downloads.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
    }
}

rootProject.name = "Unbar"
include(":app")
