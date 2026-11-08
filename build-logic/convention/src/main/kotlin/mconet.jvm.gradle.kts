import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
}

group = checkNotNull(findProperty("group") as String?) {
    "gradle.properties must set group"
}
version = checkNotNull(findProperty("version") as String?) {
    "gradle.properties must set version"
}

val artifactNames =
    mapOf(
        ":core:domain" to "mconet-core-domain",
        ":core:spi" to "mconet-core-spi",
        ":core:runtime" to "mconet-core-runtime",
        ":codec:json" to "mconet-codec-json",
        ":authorization:standard" to "mconet-authorization-standard",
        ":integration:openai:chat-completions" to "mconet-integration-openai-chat-completions",
        ":transport:ktor" to "mconet-transport-ktor",
        ":client" to "mconet-client",
        ":testing" to "mconet-testing",
    )

artifactNames[path]?.let { artifactName ->
    extensions.configure<org.gradle.api.plugins.BasePluginExtension>("base") {
        archivesName.set(artifactName)
    }
}

extensions.configure<KotlinJvmProjectExtension>("kotlin") {
    jvmToolchain(17)
}

extensions.configure<dev.detekt.gradle.extensions.DetektExtension>("detekt") {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(rootProject.layout.projectDirectory.file("config/detekt/detekt.yml"))
}

tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    jvmTarget.set("17")
}
