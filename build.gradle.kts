plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

allprojects {
    dependencyLocking {
        lockAllConfigurations()
    }
}

subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            allWarningsAsErrors.set(true)
        }
    }
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
}

val ktlint by configurations.creating {
    attributes.attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
}
dependencies { ktlint(libs.ktlint) }

fun registerLint(
    name: String,
    format: Boolean,
) = tasks.register<JavaExec>(name) {
    maxHeapSize = "256m"
    jvmArgs("-XX:ActiveProcessorCount=2")
    if (format) args("-F")
    group = "verification"
    classpath = ktlint
    mainClass.set("com.pinterest.ktlint.Main")
    args("**/src/**/*.kt", "**/*.gradle.kts", "!**/build/**", "!**/.gradle/**")
}

registerLint("ktlintCheck", false)
registerLint("ktlintFormat", true)

tasks.register("replayTest") {
    group = "verification"
    dependsOn(":core:application:test", ":test:replay:test", ":data:obd:test")
}

apply(from = "gradle/verification.gradle.kts")
