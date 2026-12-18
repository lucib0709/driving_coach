pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
                // KSP is published on Maven Central and the plugin portal, not on Google's repository. Asking Google first
                // adds a network hop whose transient errors fail plugin resolution instead of falling through.
                excludeGroup("com.google.devtools.ksp")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "DrivingCoach"
include(":app")
include(":core:domain", ":core:application", ":core:analytics", ":core:designsystem")
include(":data:vehiclecatalog", ":data:obd", ":data:storage", ":data:sensors", ":test:replay")
include(":feature:garage")
include(":feature:connection")
include(":feature:trip")
include(":platform:recording")
