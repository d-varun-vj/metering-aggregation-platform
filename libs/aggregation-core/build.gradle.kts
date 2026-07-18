plugins {
    `java-library`
}

dependencies {
    api(project(":libs:domain-model"))
    implementation(project(":libs:time-bucket-core"))
    implementation(project(":libs:quality-core"))
}
