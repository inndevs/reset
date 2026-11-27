plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-library`
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(libs.coroutines.core)
    api("org.jetbrains.kotlinx:kotlinx-serialization-core:${libs.versions.serialization.get()}")
    testImplementation(libs.junit)
}
