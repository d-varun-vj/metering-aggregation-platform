plugins {
    java
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.named<Jar>("jar") {
    enabled = false
}

tasks.processTestResources {
    from(rootProject.file("clickhouse/ddl")) {
        include("measurement_aggregate_hourly_current.sql")
        include("measurement_aggregate_daily_current.sql")
        include("measurement_aggregate_monthly_current.sql")
        include("measurement_aggregate_yearly_current.sql")
        into("clickhouse/ddl")
    }
}
