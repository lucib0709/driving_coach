plugins {
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(libs.serialization.json)
    implementation(project(":core:domain"))
    testImplementation(libs.junit)
}
