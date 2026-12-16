plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Pure protocol core. Android Bluetooth adapters live in a separate module so this stays host-testable.
dependencies {
    implementation(libs.coroutines.core)
    implementation(project(":core:domain"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
