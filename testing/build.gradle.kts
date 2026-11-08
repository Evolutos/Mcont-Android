plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", project(":core:spi"))
}

tasks.named<Test>("test") {
    failOnNoDiscoveredTests.set(false)
}
