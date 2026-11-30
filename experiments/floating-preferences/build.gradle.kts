plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    application
}
repositories { mavenCentral(); google() }
dependencies {
    implementation("org.jetbrains.compose.runtime:runtime-desktop:1.13.0-rc01")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}
kotlin { jvmToolchain(21) }
sourceSets.main { kotlin.srcDir("build/probe-src") }
application { mainClass.set("ProbeKt") }
