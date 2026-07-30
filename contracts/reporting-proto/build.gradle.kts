plugins {
    `java-library`
    id("com.google.protobuf") version "0.10.0"
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

sourceSets {
    main {
        proto {
            srcDir(rootProject.file("proto"))
            include("reporting_service.proto")
        }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.35.0"
    }
}

dependencies {
    api("com.google.protobuf:protobuf-java:4.35.0")
}
