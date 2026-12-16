plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(project(":core:domain"))
    testImplementation(libs.junit)
}
