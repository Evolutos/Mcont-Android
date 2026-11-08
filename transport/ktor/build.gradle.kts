plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", project(":core:spi"))
    add("implementation", libs.ktor.client.core)
    add("implementation", libs.ktor.client.cio)
}
