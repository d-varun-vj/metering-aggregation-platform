plugins {
    `java-library`
}

dependencies {
    api(project(":libs:domain-model"))
    api(project(":contracts:reporting-proto"))

    runtimeOnly("com.clickhouse:clickhouse-jdbc:0.9.1:all")

    testImplementation("org.testcontainers:testcontainers-clickhouse:2.0.5")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter:2.0.5")
}

tasks.processTestResources {
    from(rootProject.file("clickhouse/ddl")) {
        include("*.sql")
        into("clickhouse/ddl")
    }
}
