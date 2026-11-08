pluginManagement {
    // The settings plugins block has no generated catalog accessor.
    // The version is read from the catalog so it remains the only version source.
    val foojayVersion =
        Regex("""(?m)^foojay\s*=\s*"([^"]+)"""")
            .find(file("gradle/libs.versions.toml").readText())
            ?.groupValues
            ?.get(1)
            ?: error("foojay version is missing from gradle/libs.versions.toml")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        id("org.gradle.toolchains.foojay-resolver-convention") version foojayVersion
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "mconet-kotlin-sdk"

includeBuild("build-logic")

include(
    ":core:domain",
    ":core:spi",
    ":core:runtime",
    ":codec:json",
    ":authorization:standard",
    ":integration:openai:chat-completions",
    ":transport:ktor",
    ":client",
    ":testing",
    ":examples:text-chat",
)
