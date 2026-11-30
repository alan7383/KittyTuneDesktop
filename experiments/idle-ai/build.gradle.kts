plugins { kotlin("jvm") version "2.4.21"; application }
repositories { mavenCentral() }
kotlin { jvmToolchain(21) }
sourceSets.main { kotlin.srcDir("build/probe-src") }
application {
    mainClass.set("ProbeKt")
    applicationDefaultJvmArgs = listOf("-Xmx256m")
}
