plugins {
    id("mconet.jvm")
}

dependencies {
    add("testImplementation", libs.kotlin.test)
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
