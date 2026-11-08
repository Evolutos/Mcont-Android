plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:runtime"))
    add("api", libs.kotlinx.coroutines.core)
    add("implementation", project(":codec:json"))
    add("implementation", project(":authorization:standard"))
    add("implementation", project(":integration:openai:chat-completions"))
    add("implementation", project(":transport:ktor"))
    add("testImplementation", libs.kotlin.test)
    add("testImplementation", project(":testing"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
