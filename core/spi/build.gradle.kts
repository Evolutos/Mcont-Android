plugins {
    id("mconet.jvm")
}

dependencies {
    add("api", project(":core:domain"))
    add("api", libs.kotlinx.coroutines.core)
}
