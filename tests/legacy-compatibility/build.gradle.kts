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
    from(rootProject.file("input_value_filtered.csv")) {
        into("golden/input-21202505169-database-export")
    }
    from(rootProject.file("input_value_aggregator.csv")) {
        into("golden/input-21202505169-database-export")
    }
    from(rootProject.file("input_value_filtered.csv")) {
        into("golden/measurement-21202505171-database-export")
    }
    from(rootProject.file("input_value_aggregator.csv")) {
        into("golden/measurement-21202505171-database-export")
    }
    from(rootProject.file("measurement_input.csv")) {
        into("golden/measurement-21202505171-database-export")
    }
    from(rootProject.file("measurement_value_aggregator.csv")) {
        into("golden/measurement-21202505171-database-export")
    }
}

dependencies {
    testImplementation(project(":libs:domain-model"))
    testImplementation(project(":libs:time-bucket-core"))
    testImplementation(project(":libs:quality-core"))
    testImplementation(project(":libs:aggregation-core"))
}
