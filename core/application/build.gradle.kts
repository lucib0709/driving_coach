plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    testImplementation(project(":test:replay"))
    testImplementation(libs.coroutines.test)
    implementation(libs.coroutines.core)
    implementation(project(":core:domain"))
    testImplementation(libs.junit)
}
