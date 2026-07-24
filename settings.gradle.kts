pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "metering-aggregation-platform"

include(
    "libs:domain-model",
    "libs:time-bucket-core",
    "libs:quality-core",
    "libs:aggregation-core",
    "tests:legacy-compatibility",
    "tests:storage-contract"
)
