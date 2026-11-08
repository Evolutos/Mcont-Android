plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", libs.kotlinx.coroutines.core)
    add("testImplementation", libs.kotlin.test)
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
