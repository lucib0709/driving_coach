import groovy.json.JsonOutput
import org.gradle.api.artifacts.component.ProjectComponentIdentifier

// Inspect actual dependencies rather than inferring the graph from build script text.
val graph = layout.buildDirectory.file("verification/modules.json")
val architectureCheck =
    tasks.register<Exec>("architectureCheck") {
        group = "verification"
        val output = graph.get().asFile
        commandLine("python3", "tools/architecture.py", output)
        doFirst {
            val modules =
                subprojects.filter { it.buildFile.exists() }.associate { module ->
                    val declared =
                        module.configurations.flatMap { config ->
                            config.dependencies.map { dependency ->
                                mapOf(
                                    "config" to config.name,
                                    "target" to (dependency as? ProjectDependency)?.path,
                                    "group" to dependency.group,
                                    "name" to dependency.name,
                                    "version" to dependency.version,
                                )
                            }
                        }
                    val resolved =
                        module.configurations
                            .filter {
                                it.isCanBeResolved &&
                                    it.name in
                                    setOf(
                                        "compileClasspath",
                                        "runtimeClasspath",
                                        "debugCompileClasspath",
                                        "debugRuntimeClasspath",
                                        "releaseCompileClasspath",
                                        "releaseRuntimeClasspath",
                                    )
                            }.flatMap { config ->
                                config.incoming.resolutionResult.allComponents.mapNotNull {
                                    (it.id as? ProjectComponentIdentifier)?.projectPath
                                }
                            }.distinct() - module.path
                    module.path to mapOf("declared" to declared, "resolved" to resolved)
                }
            output.parentFile.mkdirs()
            output.writeText(JsonOutput.toJson(modules))
        }
    }

fun pythonCheck(
    name: String,
    vararg args: String,
) = tasks.register<Exec>(name) {
    group = "verification"
    commandLine("python3", *args)
}

val profiles = pythonCheck("validateProfiles", "tools/assets.py", "profiles")
val analytics = pythonCheck("validateAnalytics", "tools/assets.py", "analytics")
val packaged = pythonCheck("verifyBundledAssets", "tools/assets.py", "packaged")
val offline = pythonCheck("verifyOfflineApk", "tools/offline.py")
listOf(packaged, offline).forEach {
    it.configure { dependsOn(":app:assembleDebug", ":app:assembleRelease") }
}

tasks.named("check") {
    dependsOn(architectureCheck, "ktlintCheck", profiles, analytics, packaged, offline, "replayTest")
}
