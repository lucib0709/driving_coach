plugins {
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(libs.serialization.json)
    implementation(project(":core:domain"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}

sourceSets.test {
    resources.srcDir(rootProject.file("config"))
    resources.srcDir(rootProject.file("vehicle-profiles"))
}
