plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", project(":core:spi"))
    add("testImplementation", libs.kotlin.test)
    add("testImplementation", project(":testing"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
