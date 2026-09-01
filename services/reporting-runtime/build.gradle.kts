plugins {
    `java-library`
}

dependencies {
    api(project(":adapters:clickhouse-reporting"))

    implementation("com.zaxxer:HikariCP:7.1.0")
    runtimeOnly("com.clickhouse:clickhouse-jdbc:0.9.1:all")

    testImplementation("com.h2database:h2:2.3.232")
    testImplementation("org.testcontainers:testcontainers-clickhouse:2.0.5")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter:2.0.5")
}
