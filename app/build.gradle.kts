import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "ro.drivingcoach"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "ro.drivingcoach"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(project(":core:designsystem"))
    implementation(project(":core:application"))
    implementation(project(":core:analytics"))
    implementation(project(":core:domain"))
    implementation(project(":data:vehiclecatalog"))
    implementation(project(":data:storage"))
    implementation(project(":data:sensors"))
    implementation(project(":feature:garage"))
    implementation(project(":feature:connection"))
    implementation(project(":feature:trip"))
    implementation(project(":platform:recording"))
    implementation(project(":data:obd"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity)
    implementation(libs.lifecycle)
    implementation(libs.compose.ui)
    implementation(libs.compose.material)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.android.junit)
    androidTestImplementation(libs.android.runner)
}

val bundleInputs by tasks.registering(Sync::class) {
    for (folder in listOf("vehicle-profiles", "config")) {
        from(rootProject.file(folder)) {
            include("*.json")
            into(folder)
        }
    }
    into(layout.buildDirectory.dir("generated/coach-assets"))
}

android.sourceSets["androidTest"].assets.srcDir(rootProject.file("data/storage/schemas"))
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/coach-assets"))
tasks.named("preBuild") { dependsOn(bundleInputs) }
