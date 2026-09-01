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
    "adapters:clickhouse-reporting",
    "contracts:reporting-proto",
    "libs:domain-model",
    "libs:time-bucket-core",
    "libs:quality-core",
    "libs:aggregation-core",
    "services:reporting-runtime",
    "tests:legacy-compatibility",
    "tests:storage-contract"
)
