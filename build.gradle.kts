import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.binary.compatibility.validator)
}

apiValidation {
    ignoredProjects.addAll(
        listOf(
            "domain",
            "spi",
            "runtime",
            "json",
            "standard",
            "chat-completions",
            "ktor",
            "testing",
            "text-chat",
        ),
    )
}

val coreProjects = listOf(":core:domain", ":core:spi", ":core:runtime")

abstract class DependencyDirectionCheck : DefaultTask() {
    @get:Input
    abstract val declaredDependencies: ListProperty<String>

    @get:Input
    abstract val spiExposesCoroutines: Property<Boolean>

    @TaskAction
    fun check() {
        val violations = mutableListOf<String>()
        declaredDependencies.get().forEach { line ->
            val owner = line.substringBefore('|')
            val configurationName = line.substringAfter('|').substringBefore('|')
            val marker = line.substringAfterLast('|')
            val projectPath = marker.removePrefix("project:")
            val moduleName = marker.substringAfterLast(':')
            val forbiddenProject = marker.startsWith("project:") && projectPath.startsWith(":integration")
            val forbiddenModule = marker.startsWith("module:io.ktor:") || moduleName.startsWith("ktor-")
            if (forbiddenProject || forbiddenModule) {
                violations += "$owner $configurationName -> $marker"
            }
        }
        if (!spiExposesCoroutines.get()) {
            violations += ":core:spi api does not expose kotlinx-coroutines-core"
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Dependency direction check failed:\n${violations.joinToString("\n")}",
            )
        }
    }
}

val checkDependencyDirection =
    tasks.register<DependencyDirectionCheck>("checkDependencyDirection") {
        group = "verification"
        description = "Fails when a core module depends on Ktor or integration."
        spiExposesCoroutines.set(false)
        dependsOn(":testing:compileTestKotlin")
    }

subprojects {
    if (path !in coreProjects) {
        return@subprojects
    }
    val projectPath = path
    afterEvaluate {
        configurations.forEach { configuration ->
            configuration.dependencies.forEach { dependency ->
                val marker =
                    when (dependency) {
                        is ProjectDependency -> "project:${dependency.path}"
                        else -> "module:${dependency.group}:${dependency.name}"
                    }
                val line = "$projectPath|${configuration.name}|$marker"
                checkDependencyDirection.configure {
                    declaredDependencies.add(line)
                }
            }
        }
        if (projectPath == ":core:spi") {
            val exposesCoroutines =
                configurations.getByName("api").dependencies.any { dependency ->
                    dependency.group == "org.jetbrains.kotlinx" &&
                        dependency.name == "kotlinx-coroutines-core"
                }
            checkDependencyDirection.configure {
                spiExposesCoroutines.set(exposesCoroutines)
            }
        }
    }
}

subprojects {
    plugins.withId("java") {
        tasks.named("check").configure {
            dependsOn(checkDependencyDirection)
        }
    }
}
