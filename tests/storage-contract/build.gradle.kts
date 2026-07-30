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
        include("*.sql")
        into("clickhouse/ddl")
    }
    from(rootProject.file("proto/reporting_service.proto")) {
        into("proto")
    }
}

dependencies {
    testImplementation(project(":libs:domain-model"))
    testImplementation("org.testcontainers:testcontainers-clickhouse:2.0.5")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter:2.0.5")
    testRuntimeOnly("com.clickhouse:clickhouse-jdbc:0.9.1:all")
}
