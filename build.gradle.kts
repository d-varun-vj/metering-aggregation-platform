allprojects {
    group = "com.metering.platform"
    version = "0.1.0-SNAPSHOT"
}

subprojects {
    apply(plugin = "java")

    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(17))
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(17)
        options.compilerArgs.addAll(
            listOf(
                "-Xlint:unchecked",
                "-Xlint:deprecation"
            )
        )
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    dependencies {
        "testImplementation"(
            "org.junit.jupiter:junit-jupiter-api:5.11.4"
        )
        "testRuntimeOnly"(
            "org.junit.jupiter:junit-jupiter-engine:5.11.4"
        )
        "testRuntimeOnly"(
            "org.junit.platform:junit-platform-launcher:1.11.4"
        )
        "testImplementation"(
            "org.assertj:assertj-core:3.27.3"
        )
    }
}
