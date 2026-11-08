plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", project(":core:spi"))
    add("implementation", libs.ktor.client.core)
    add("implementation", libs.ktor.client.cio)
    add("testImplementation", libs.kotlin.test)
    add("testImplementation", libs.ktor.client.mock)
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
