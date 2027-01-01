import dev.nucleusframework.desktop.application.dsl.TargetFormat
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("dev.nucleusframework") version "3.0.9"
}

group = "com.alananasss"
version = "2.3.0"

val desktopIsWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
val desktopIsLinux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val desktopIsMac = System.getProperty("os.name").lowercase().let { it.contains("mac") || it.contains("darwin") }
/** The Skiko build Compose 1.13.0 and Nucleus 3.0 are compiled against. */
val SKIKO_VERSION = "0.156.1"
// Keep Windows app images separate by version, including when an older build is running.
val desktopDistributionDirectory = layout.buildDirectory.dir(
    if (desktopIsWindows) "compose/binaries/${project.version}" else "compose/binaries"
)

repositories {
    google()
    mavenCentral()
    maven("https://central.sonatype.com/repository/maven-snapshots")
    maven("https://oss.sonatype.org/content/repositories/snapshots")
    maven("https://jitpack.io") {
        content {
            excludeGroup("com.github.hypfvieh")
        }
    }
}

configurations.all {
    exclude(group = "org.jetbrains.skiko", module = "skiko-awt-runtime-all")
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.13")
    implementation("com.github.z-huang.InnerTune:lrclib:0.5.10")
    implementation(compose.desktop.currentOs)
    // Nucleus: native windows through Tao (no AWT window, native Wayland), tray without AWT.
    // 3.0 line: the AWT backend is gone, and it is the one built against Compose 1.13 (Nucleus reaches into
    // Compose internals, so its version has to match the Compose UI version exactly).
    // GraalVM's public image API, only for RuntimeOptions (NativeHeapTuning): present in the executable, never
    // called on the JVM, so it is not shipped as a dependency.
    compileOnly("org.graalvm.sdk:nativeimage:25.6.5.1")
    // Substitutions (@TargetClass) that keep library code off AWT in the native image: see
    // src/main/java/com/alananasss/kittytune/nativeimage. Never on the runtime classpath.
    compileOnly("org.graalvm.nativeimage:svm:25.0.5.1")
    val nucleusVersion = "3.0.9"
    implementation("dev.nucleusframework:nucleus.nucleus-application:$nucleusVersion")
    implementation("dev.nucleusframework:nucleus.window-runtime:$nucleusVersion")
    implementation("dev.nucleusframework:nucleus.tray:$nucleusVersion")
    implementation("dev.nucleusframework:nucleus.notification-common:$nucleusVersion")
    implementation("dev.nucleusframework:nucleus.menu-macos:$nucleusVersion")
    // Native file pickers (IFileDialog, NSOpenPanel, the XDG portal), parented to Tao windows by Nucleus.
    implementation("io.github.vinceglb:filekit-dialogs:0.17.1")
    // Compose 1.13 stopped bringing Skiko's native library through `currentOs`. One Skiko for every system, the
    // one Compose and Nucleus are built against: a different one fails at the first window (NoSuchMethodError).
    // (Linux used to pin 0.157 for AWT's offscreen GLX context; Tao renders without it.)
    run {
        val name = System.getProperty("os.name").lowercase()
        val skikoOs = when {
            name.contains("win") -> "windows"
            name.contains("mac") || name.contains("darwin") -> "macos"
            else -> "linux"
        }
        val skikoArch = if (System.getProperty("os.arch") in listOf("aarch64", "arm64")) "arm64" else "x64"
        runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-$skikoOs-$skikoArch:$SKIKO_VERSION")
    }
    implementation("com.mocharealm.accompanist:lyrics-ui:2.0.2") {
        if (!desktopIsWindows) {
            exclude(group = "org.jetbrains.compose.desktop", module = "desktop-jvm-windows-x64")
            exclude(group = "org.jetbrains.skiko", module = "skiko-awt-runtime-windows-x64")
        }
    }
    implementation("com.mocharealm.accompanist:lyrics-core:0.5.1")
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation(compose.materialIconsExtended)
    implementation(compose.components.resources)

    implementation(project(":shazamkit"))
    implementation(project(":innertube"))

    implementation("io.github.alexzhirkevich:compottie:2.4.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    implementation("org.jetbrains.androidx.navigation:navigation-compose:2.10.0")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")

    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")

    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.java-websocket:Java-WebSocket:1.6.1")
    implementation("com.squareup.okhttp3:logging-interceptor:5.5.1")

    val ktorVersion = "3.6.3"
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("io.ktor:ktor-client-encoding:$ktorVersion")

    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("com.mpatric:mp3agic:0.9.1")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")

    val javacvVersion = "1.5.10"
    implementation("org.bytedeco:javacv:$javacvVersion") {
        // The app only uses JavaCV's FFmpeg classes (FFmpegFrameGrabber/Recorder, Frame). JavaCV also pulls in the
        // presets of its other grabbers and of OCR/BLAS, which nothing here calls. Nucleus registers every native
        // method it finds on the classpath for JNI, so these ~26,700 native methods (OpenBLAS alone: 14,661) were
        // compiled into the image for nothing and made native-image need several GB more to build.
        listOf(
            "opencv", "openblas", "leptonica", "tesseract", "flycapture", "libdc1394", "libfreenect",
            "libfreenect2", "librealsense", "librealsense2", "videoinput", "artoolkitplus",
        ).forEach { exclude(group = "org.bytedeco", module = it) }
    }
    implementation("org.bytedeco:ffmpeg:6.1.1-$javacvVersion")

    val osName = System.getProperty("os.name").lowercase()
    val osArch = System.getProperty("os.arch").lowercase()
    val platformClassifier = when {
        osName.contains("win") -> "windows-x86_64"
        osName.contains("mac") && osArch.contains("aarch64") -> "macosx-arm64"
        osName.contains("mac") -> "macosx-x86_64"
        osName.contains("linux") && osArch.contains("aarch64") -> "linux-arm64"
        osName.contains("linux") -> "linux-x86_64"
        else -> null
    }
    if (platformClassifier != null) {
        implementation("org.bytedeco:ffmpeg:6.1.1-$javacvVersion:$platformClassifier")
        implementation("org.bytedeco:javacpp:$javacvVersion:$platformClassifier")
    }

    // ArtifactNet AI-music detection (issue #41): genuine TensorFlow Lite runtime with
    // desktop natives (Linux/Windows/macOS) + XNNPACK, via the JavaCPP preset. Runs the
    // exact same .tflite model file as the Android app. The classifier mirrors the
    // ffmpeg setup above: the main jar plus the current OS's native jar only.
    val tfliteVersion = "2.21.0-1.5.14"
    implementation("org.bytedeco:tensorflow-lite:$tfliteVersion")
    val tfliteClassifier = when {
        osName.contains("win") -> "windows-x86_64"
        osName.contains("mac") && osArch.contains("aarch64") -> "macosx-arm64"
        osName.contains("mac") -> "macosx-x86_64"
        osName.contains("linux") && osArch.contains("aarch64") -> "linux-arm64"
        osName.contains("linux") -> "linux-x86_64"
        else -> null
    }
    if (tfliteClassifier != null) {
        implementation("org.bytedeco:tensorflow-lite:$tfliteVersion:$tfliteClassifier")
    }

    val onnxVersion = "1.32.0"
    implementation("com.microsoft.onnxruntime:onnxruntime:$onnxVersion")

    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    implementation("com.materialkolor:material-kolor:5.0.1")
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    implementation("org.slf4j:slf4j-simple:2.0.20")

    // QR rendering for the Discord remote-auth (scan-to-log-in) flow. Same artifact and
    // version the Android app already uses for its VK QR login.
    implementation("com.google.zxing:core:3.6.0")
    // Shared playlists: the relay between listeners is MQTT (see data/together).
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")

    implementation("org.json:json:20261213")
    implementation("org.yaml:snakeyaml:2.7")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")

    implementation("com.github.hypfvieh:dbus-java-core:5.2.2")
    // The JDK's own Unix domain sockets (JEP 380). The jnr-unixsocket transport generated bytecode at run time
    // through jnr-ffi, which a native image cannot do; FileKit's XDG portal uses this transport too.
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.2.2")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

// `-PuiScale=1.5` runs the tests as on a display scaled to 150%. AWT reads the property once at start-up,
// which is why it is a JVM argument of the test task and not something a test could set for itself.
tasks.withType<Test>().configureEach {
    val profileName = if (name == "headlessTest") "test-profile" else "test-profile-$name"
    val profile = layout.buildDirectory.dir(profileName).get().asFile
    systemProperty("user.home", File(profile, "home").absolutePath)
    environment("APPDATA", File(profile, "roaming").absolutePath)
    environment("LOCALAPPDATA", File(profile, "local").absolutePath)
    systemProperty("java.io.tmpdir", File(profile, "tmp").absolutePath)
    doFirst { listOf("home", "roaming", "local", "tmp").forEach { File(profile, it).mkdirs() } }

    // Private session buses change between runs; do not reuse a cached, dead bus address
    // or a previous skipped test result from another bus/configuration.
    providers.environmentVariable("ALSA_CONFIG_PATH").orNull?.let {
        environment("ALSA_CONFIG_PATH", it)
        inputs.file(it).withPropertyName("linuxAudioTestBackend")
    }
    inputs.property("liveLinuxAudioTest", providers.environmentVariable("KITTYTUNE_LINUX_AUDIO_TEST").orElse(""))
    providers.environmentVariable("KITTYTUNE_LINUX_AUDIO_TEST").orNull?.let { environment("KITTYTUNE_LINUX_AUDIO_TEST", it) }
    val liveServices = providers.environmentVariable("KITTYTUNE_TEST_LIVE_SERVICES").orElse("")
    inputs.property("liveServiceTests", liveServices)
    environment("KITTYTUNE_TEST_LIVE_SERVICES", liveServices.get())
    providers.environmentVariable("KITTYTUNE_AI_FIXTURES").orNull?.let {
        val fixtures = file(it)
        inputs.dir(fixtures).withPropertyName("aiTestFixtures")
        environment("KITTYTUNE_AI_FIXTURES", fixtures.absolutePath)
    }
    inputs.property("mprisSessionBus", providers.environmentVariable("DBUS_SESSION_BUS_ADDRESS").orElse(""))
    inputs.property("mprisIiConfig", providers.environmentVariable("KITTYTUNE_II_CONFIG").orElse(""))
    providers.environmentVariable("DBUS_SESSION_BUS_ADDRESS").orNull?.let { environment("DBUS_SESSION_BUS_ADDRESS", it) }
    providers.environmentVariable("KITTYTUNE_II_CONFIG").orNull?.let {
        environment("KITTYTUNE_II_CONFIG", it)
        inputs.files(file("$it/services/MprisController.qml"), file("$it/services/CoverArt.qml"))
            .withPropertyName("mprisIiSources")
    }
    providers.gradleProperty("uiScale").orNull?.let { systemProperty("sun.java2d.uiScale", it) }
    jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
    systemProperty("ORT_DISABLE_TELEMETRY", "1")
    environment("ORT_DISABLE_TELEMETRY", "1")
    providers.environmentVariable("DISPLAY").orNull?.let { environment("DISPLAY", it) }
    providers.environmentVariable("XAUTHORITY").orNull?.let { environment("XAUTHORITY", it) }
    providers.environmentVariable("WAYLAND_DISPLAY").orNull?.let { environment("WAYLAND_DISPLAY", it) }
}

tasks.withType<JavaExec>().configureEach {
    systemProperty("ORT_DISABLE_TELEMETRY", "1")
    environment("ORT_DISABLE_TELEMETRY", "1")
    providers.environmentVariable("DISPLAY").orNull?.let { environment("DISPLAY", it) }
    providers.environmentVariable("XAUTHORITY").orNull?.let { environment("XAUTHORITY", it) }
    providers.environmentVariable("WAYLAND_DISPLAY").orNull?.let { environment("WAYLAND_DISPLAY", it) }
}

nucleus {
    application {
        mainClass = "com.alananasss.kittytune.MainKt"
        // KittyTune ships as a GraalVM native executable only (graalvm { } below): no JVM in any package. These
        // options apply to development runs (`./gradlew run`), which are a plain JVM; the shipped executable gets
        // its heap ceiling and collector from graalvm { maxHeapSize, garbageCollector } and its system
        // properties from NativeRuntime.configure().
        jvmArgs("-Xmx512m", "-XX:+UseG1GC", "-DORT_DISABLE_TELEMETRY=1", "--enable-native-access=ALL-UNNAMED")

        nativeDistributions {
            outputBaseDir.set(desktopDistributionDirectory)
            appResourcesRootDir.set(layout.buildDirectory.dir("generated/app-resources"))
            targetFormats(
                TargetFormat.Dmg,
                TargetFormat.Msi,
                TargetFormat.Deb,
                TargetFormat.Rpm,
                TargetFormat.AppImage
            )
            packageName = "KittyTune"
            // Must track the project version: the MSI ProductVersion has to increase with
            // every release, otherwise Windows Installer refuses the upgrade with
            // "Another version of this product is already installed" (issue #73).
            // Never hardcode this again — it drifted (1.3.9) while version moved to 1.4.0.
            packageVersion = project.version.toString()
            description = "KittyTune"
            vendor = "KittyTune"
            // electron-builder refuses to build a .deb without a homepage and a maintainer with an e-mail address.
            homepage = "https://github.com/alan7383/KittyTuneDesktop"
            cleanupNativeLibs = true

            // "Open with KittyTune" and the music entry in the OS's default-apps settings. Neither
            // Windows nor the Linux desktops hand over an existing default without the user saying
            // so; this only makes KittyTune one of the choices. Files arrive as main() arguments.
            val audioFileTypes = mapOf(
                "mp3" to "audio/mpeg",
                "flac" to "audio/flac",
                "m4a" to "audio/mp4",
                "aac" to "audio/aac",
                "ogg" to "audio/ogg",
                "opus" to "audio/opus",
                "wav" to "audio/wav",
                "wma" to "audio/x-ms-wma",
            )

            windows {
                audioFileTypes.forEach { (extension, mimeType) ->
                    fileAssociation(mimeType, extension, "Audio file (.$extension)", project.file("src/main/resources/icons/kittytune.ico"))
                }
                shortcut = true
                menu = true
                menuGroup = "KittyTune"
                dirChooser = true
                msi {
                    perMachine = false
                }
                upgradeUuid = "6f8d30e5-7971-4a7b-a19c-49fb1e5b1234"
                iconFile.set(project.file("src/main/resources/icons/kittytune.ico"))
            }

            linux {
                audioFileTypes.forEach { (extension, mimeType) ->
                    fileAssociation(mimeType, extension, "Audio file (.$extension)", project.file("src/main/resources/icons/kittytune_linux.png"))
                }
                shortcut = true
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo;Audio;Music;Player;"
                packageName = "kitty-tune"
                debMaintainer = "alan7383 <75907296+alan7383@users.noreply.github.com>"
                // The window's Wayland app_id / X11 WM_CLASS in every package: Nucleus bakes this into the executable
                // (nucleus/nucleus-app.properties) and reads it before main(), so it wins over the property the app sets.
                // It also goes into the .deb/.rpm desktop entry, which otherwise announced the main class. One identity,
                // matching kittytune.desktop (Arch, AppImage, and the entries the app writes itself).
                startupWMClass = "kittytune"
                // What the native executable and the libraries beside it link to (readelf NEEDED, minus what ships
                // in the package), as sonames so the same .rpm resolves on Fedora and openSUSE alike. electron-builder's
                // default list is Electron's (nss, libXScrnSaver...) and lacked ALSA: on a minimal openSUSE KittyTune
                // started without libasound, so without sound. Regenerate when a native library is added.
                rpmRequires = listOf(
                    "libasound.so.2()(64bit)",
                    "libcairo.so.2()(64bit)",
                    "libc.so.6()(64bit)",
                    "libdbus-1.so.3()(64bit)",
                    "libfontconfig.so.1()(64bit)",
                    "libfreetype.so.6()(64bit)",
                    "libgcc_s.so.1()(64bit)",
                    "libgdk-3.so.0()(64bit)",
                    "libgdk_pixbuf-2.0.so.0()(64bit)",
                    "libgio-2.0.so.0()(64bit)",
                    "libglib-2.0.so.0()(64bit)",
                    "libGL.so.1()(64bit)",
                    "libgobject-2.0.so.0()(64bit)",
                    "libgtk-3.so.0()(64bit)",
                    "libm.so.6()(64bit)",
                    "libpango-1.0.so.0()(64bit)",
                    "libstdc++.so.6()(64bit)",
                    "libsystemd.so.0()(64bit)",
                    "libX11.so.6()(64bit)",
                    "libxcb-shm.so.0()(64bit)",
                    "libxcb.so.1()(64bit)",
                    "libXext.so.6()(64bit)",
                    "libXi.so.6()(64bit)",
                    "libXrender.so.1()(64bit)",
                    "libXtst.so.6()(64bit)",
                    "libz.so.1()(64bit)",
                    "xdg-utils",
                )
                iconFile.set(project.file("src/main/resources/icons/kittytune_linux.png"))
            }

            macOS {
                bundleID = "com.alananasss.kittytune"
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array>
                        <dict>
                            <key>CFBundleURLName</key><string>SoundCloud OAuth</string>
                            <key>CFBundleURLSchemes</key><array><string>sc</string></array>
                            <key>CFBundleTypeRole</key><string>Viewer</string>
                        </dict>
                        <dict>
                            <key>CFBundleURLName</key><string>KittyTune Live Session</string>
                            <key>CFBundleURLSchemes</key><array><string>kittytune</string></array>
                            <key>CFBundleTypeRole</key><string>Viewer</string>
                        </dict>
                        </array>
                    """.trimIndent()
                }
                appCategory = "public.app-category.music"
                // The bundle icon; the variant switcher falls back to it.
                iconFile.set(project.file("src/main/resources/icons/kittytune.icns"))
            }
        }

        graalvm {
            isEnabled.set(true)
            imageName.set("KittyTune")
            javaLanguageVersion.set(25)
            march.set(dev.nucleusframework.desktop.application.dsl.NativeImageMarch.COMPATIBILITY)
            optimization.set(
                if (providers.gradleProperty("graalQuick").orNull == "true") {
                    dev.nucleusframework.desktop.application.dsl.NativeImageOptimization.QUICK_BUILD
                } else {
                    dev.nucleusframework.desktop.application.dsl.NativeImageOptimization.LEVEL_2
                },
            )
            // A guard, not a reservation: the live heap stays near 70-90 MB and the Serial GC only commits what it
            // uses. The former 384m (Linux, macOS) / 512m ceilings ended long sessions with "Garbage-collected heap
            // size exceeded".
            maxHeapSize.set("2g")
            buildArgs.addAll(
                // The young generation defaults to 10% of the ceiling; pin it where the old ceilings put it, so the
                // eden kept resident does not grow with the higher ceiling.
                // On Linux as a share of maxHeapSize (2% of 2g: 40 MB), the one form NativeHeapTuning can change later.
                when {
                    desktopIsLinux -> "-R:MaximumYoungGenerationSizePercent=2"
                    desktopIsMac -> "-R:MaxNewSize=38m"
                    else -> "-R:MaxNewSize=51m"
                },
                // NativeRuntime.dumpHeapOnOutOfMemory writes a heap dump when an OutOfMemoryError reaches a crash
                // handler, to see what filled the heap.
                "--enable-monitoring=heapdump",
            )
            // Empty heap chunks kept for later. Left to itself the collector keeps as many as it once needed, more than
            // playing and browsing use. NativeHeapTuning lowers it further for one collection at a time.
            if (desktopIsLinux) buildArgs.add("-R:MaxHeapFree=8m")
            providers.gradleProperty("graalBuildHeap").orNull?.let { heap ->
                require(Regex("[1-9][0-9]*[mMgG]").matches(heap)) { "graalBuildHeap must be a positive size such as 8g" }
                buildArgs.add("-J-Xmx$heap")
            }
            providers.gradleProperty("graalBuildThreads").orNull?.let { threads ->
                require((threads.toIntOrNull() ?: 0) > 0) { "graalBuildThreads must be positive" }
                buildArgs.add("--parallelism=$threads")
            }
            if (providers.gradleProperty("graalFallbackCompilation").orNull == "true") {
                buildArgs.addAll(listOf("-H:+UnlockExperimentalVMOptions", "-H:+EnableFallbackCompilation"))
            }
            // Extra native-image options for build experiments (space-separated), e.g. '-H:+PrintAnalysisCallTree'.
            providers.gradleProperty("graalExtraBuildArgs").orNull?.split(' ')?.filter { it.isNotBlank() }?.let {
                buildArgs.addAll(it)
            }
            garbageCollector.set(dev.nucleusframework.desktop.application.dsl.NativeImageGarbageCollector.G1)
            autoIncludeResources.set(true)
            reflectionForProjectClasses.set(false)
            toolchain {
                distribution.set(dev.nucleusframework.desktop.application.dsl.GraalvmDistribution.COMMUNITY)
                val graalvmHomeProp = providers.gradleProperty("graalvmHome").orNull
                if (!graalvmHomeProp.isNullOrBlank()) {
                    installDir.set(file(graalvmHomeProp))
                }
            }
            windows {
                bundleCRuntime.set(true)
            }
            // The tracing agent's output, recorded on Windows. Most of it is not Windows-specific (the app's own
            // reflection, Gson, the libraries); entries for classes another system's JDK lacks are skipped by
            // native-image. Each system can add its own trace under native/config (see native/README.md).
            // Note: runWithNativeAgent merges what it records into this directory; restore it and keep a new
            // system's trace in its own directory instead.
            nativeImageConfigBaseDir.set(layout.projectDirectory.dir("native/config/trace-windows"))
            // Linux's own tracing session: the JavaCPP/ffmpeg, SQLite and JNA libraries are resources named per
            // system (linux-x86_64/*.so), which the Windows trace cannot list.
            if (System.getProperty("os.name").lowercase().contains("linux")) {
                buildArgs.add("-H:ConfigurationFileDirectories=${project.file("native/config/trace-linux").absolutePath}")
            }
            if (desktopIsMac) {
                buildArgs.add("-H:ConfigurationFileDirectories=${project.file("native/config/trace-macos").absolutePath}")
            }
            if (desktopIsLinux || desktopIsMac || desktopIsWindows) {
                buildArgs.addAll(sqliteNativeImageBuildArgs(layout.buildDirectory.dir("native/sqlite-export").get().asFile))
                buildArgs.addAll(externalProjectResourceNativeImageBuildArgs())
            }
            if (desktopIsWindows) {
                buildArgs.addAll(windowsExternalNativeImageBuildArgs())
            }
            if (desktopIsLinux) {
                buildArgs.add("-H:ConfigurationFileDirectories=${project.file("native/config/static/config-dbus").absolutePath}")
            }
            val graalGeneratedDir = layout.buildDirectory.dir("graalvm/generated").get().asFile
            buildArgs.addAll(
                "-H:IncludeLocales=en,fr,de,hu,pt,ru,tr,vi,it,ja,ar,zh,ar-EG",
                "--enable-url-protocols=http,https",
                "-H:+ReportExceptionStackTraces",
                "-H:ConfigurationFileDirectories=${project.file("native/config/static/config-gson").absolutePath}",
                "-H:ConfigurationFileDirectories=${project.file("native/config/static/config-net").absolutePath}",
                "-H:ConfigurationFileDirectories=${project.file("native/config/static/config-nucleus").absolutePath}",
                "-H:ConfigurationFileDirectories=${graalGeneratedDir.resolve("app").absolutePath}",
                "-H:ConfigurationFileDirectories=${graalGeneratedDir.resolve("jna").absolutePath}",
                "-H:ConfigurationFileDirectories=${graalGeneratedDir.resolve("lib").absolutePath}",
            )
            if (providers.gradleProperty("graalDiag").orNull == "true") {
                buildArgs.addAll(
                    "-H:ThrowMissingRegistrationErrors=",
                    "-R:MissingRegistrationReportingMode=Warn",
                    "-H:MissingRegistrationWarnContextLines=14",
                )
            }
        }
    }
}

abstract class ExtractExternalNativesTask : DefaultTask() {
    @get:InputFiles
    @get:Classpath
    abstract val runtimeJars: ConfigurableFileCollection

    @get:InputFiles
    @get:Optional
    abstract val extraFiles: ConfigurableFileCollection

    @get:Input
    abstract val targetPlatform: Property<String>

    @get:Input
    abstract val osArch: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun execute() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()

        val arch = osArch.get().lowercase()
        val isArm64 = arch.contains("aarch64") || arch.contains("arm64")
        val platform = targetPlatform.get()

        val prefixes = when (platform) {
            "linux" -> {
                val bytedecoArch = if (isArm64) "linux-arm64" else "linux-x86_64"
                val ortArch = if (isArm64) "linux-aarch64" else "linux-x64"
                val jnaArch = if (isArm64) "linux-aarch64" else "linux-x86-64"
                val sqliteArch = if (isArm64) "aarch64" else "x86_64"
                listOf(
                    "org/bytedeco/ffmpeg/$bytedecoArch/",
                    "org/bytedeco/javacpp/$bytedecoArch/",
                    "org/bytedeco/tensorflowlite/$bytedecoArch/",
                    "ai/onnxruntime/native/$ortArch/",
                    "com/sun/jna/$jnaArch/",
                    "org/sqlite/native/Linux/$sqliteArch/",
                )
            }
            "macos" -> {
                val bytedecoArch = if (isArm64) "macosx-arm64" else "macosx-x86_64"
                val ortArch = if (isArm64) "osx-aarch64" else "osx-x64"
                val jnaArch = if (isArm64) "darwin-aarch64" else "darwin-x86-64"
                val sqliteArch = if (isArm64) "aarch64" else "x86_64"
                listOf(
                    "org/bytedeco/ffmpeg/$bytedecoArch/",
                    "org/bytedeco/javacpp/$bytedecoArch/",
                    "org/bytedeco/tensorflowlite/$bytedecoArch/",
                    "ai/onnxruntime/native/$ortArch/",
                    "com/sun/jna/$jnaArch/",
                    "org/sqlite/native/Mac/$sqliteArch/",
                )
            }
            "windows" -> {
                val bytedecoArch = if (isArm64) "windows-arm64" else "windows-x86_64"
                val ortArch = if (isArm64) "win-arm64" else "win-x64"
                val jnaArch = if (isArm64) "win32-aarch64" else "win32-x86-64"
                val sqliteArch = if (isArm64) "aarch64" else "x86_64"
                listOf(
                    "org/bytedeco/ffmpeg/$bytedecoArch/",
                    "org/bytedeco/javacpp/$bytedecoArch/",
                    "org/bytedeco/tensorflowlite/$bytedecoArch/",
                    "ai/onnxruntime/native/$ortArch/",
                    "com/sun/jna/$jnaArch/",
                    "org/sqlite/native/Windows/$sqliteArch/",
                )
            }
            else -> emptyList()
        }

        // Nucleus bundleCRuntime copies MSVC's concrt140/msvcp140*/vcruntime140* next to KittyTune.exe;
        // Windows 10+ resolves UCRT (ucrtbase + api-ms-win-*) natively from System32.
        val windowsBundledOrSystemDlls = setOf(
            "concrt140.dll", "msvcp140.dll", "msvcp140_1.dll", "msvcp140_2.dll",
            "vcruntime140.dll", "vcruntime140_1.dll", "ucrtbase.dll",
        )

        for (jar in runtimeJars.files) {
            if (!jar.isFile || !jar.name.endsWith(".jar")) continue
            ZipFile(jar).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (name.contains(".dSYM/")) continue
                    val isMatchingLib = when (platform) {
                        "linux" -> name.contains(".so")
                        "macos" -> name.endsWith(".dylib") || name.endsWith(".jnilib")
                        "windows" -> name.endsWith(".dll")
                        else -> false
                    }
                    if (!isMatchingLib || prefixes.none { name.startsWith(it) }) continue
                    val fileName = name.substringAfterLast('/')
                    if (platform == "windows" && (fileName in windowsBundledOrSystemDlls || fileName.startsWith("api-ms-win-"))) {
                        continue
                    }
                    val target = File(out, fileName)
                    zip.getInputStream(entry).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    target.setReadable(true, false)
                    target.setExecutable(true, false)
                }
            }
        }

        for (extra in extraFiles.files) {
            if (!extra.isFile) continue
            val target = File(out, extra.name)
            extra.copyTo(target, overwrite = true)
            target.setReadable(true, false)
            target.setExecutable(true, false)
        }

        if (platform == "linux") {
            val hasPatchelf = runCatching {
                ProcessBuilder("patchelf", "--version").redirectErrorStream(true).start().waitFor() == 0
            }.getOrDefault(false)
            if (hasPatchelf) {
                out.listFiles()?.filter { it.isFile && it.name.contains(".so") }?.forEach { so ->
                    val cmd = if (so.name == "libonnxruntime4j_jni.so") {
                        listOf("patchelf", "--set-rpath", "\$ORIGIN", "--replace-needed", "libonnxruntime.so.1", "libonnxruntime.so", so.absolutePath)
                    } else {
                        listOf("patchelf", "--set-rpath", "\$ORIGIN", so.absolutePath)
                    }
                    runToolChecked(cmd, "patchelf", so.name)
                }
            }
        } else if (platform == "macos") {
            out.listFiles()?.filter { it.isFile && (it.name.endsWith(".dylib") || it.name.endsWith(".jnilib")) }?.forEach { lib ->
                val otoolDeps = runCatching {
                    val proc = ProcessBuilder("otool", "-L", lib.absolutePath).redirectErrorStream(true).start()
                    val text = proc.inputStream.bufferedReader().readText()
                    if (proc.waitFor() == 0) text else ""
                }.getOrDefault("")
                if (!otoolDeps.contains("@rpath/")) return@forEach

                val hasLoaderRpath = runCatching {
                    val proc = ProcessBuilder("otool", "-l", lib.absolutePath).redirectErrorStream(true).start()
                    val text = proc.inputStream.bufferedReader().readText()
                    proc.waitFor() == 0 && text.contains("@loader_path")
                }.getOrDefault(false)
                val needsOrtRename = lib.name == "libonnxruntime4j_jni.dylib" && otoolDeps.contains("@rpath/libonnxruntime.1.dylib")
                if (hasLoaderRpath && !needsOrtRename) return@forEach

                runToolChecked(listOf("codesign", "--remove-signature", lib.absolutePath), "codesign", lib.name)
                if (!hasLoaderRpath) {
                    runToolChecked(listOf("install_name_tool", "-add_rpath", "@loader_path", lib.absolutePath), "install_name_tool", lib.name)
                }
                if (needsOrtRename) {
                    runToolChecked(
                        listOf("install_name_tool", "-change", "@rpath/libonnxruntime.1.dylib", "@loader_path/libonnxruntime.dylib", lib.absolutePath),
                        "install_name_tool",
                        lib.name,
                    )
                }
                runToolChecked(listOf("codesign", "--force", "--sign", "-", lib.absolutePath), "codesign", lib.name)
            }
        }
    }

    private fun runToolChecked(cmd: List<String>, tool: String, fileName: String) {
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val log = proc.inputStream.bufferedReader().readText()
        if (proc.waitFor() != 0) {
            logger.warn("$tool failed for $fileName: ${log.trim()}")
        }
    }
}

val prepareLinuxExternalNatives = tasks.register<ExtractExternalNativesTask>("prepareLinuxExternalNatives") {
    group = "distribution"
    description = "Extracts Linux native libraries beside the executable instead of embedding them in the GraalVM heap."
    enabled = desktopIsLinux
    runtimeJars.from(configurations.named("runtimeClasspath"))
    targetPlatform.set("linux")
    osArch.set(System.getProperty("os.arch"))
    outputDir.set(layout.buildDirectory.dir("generated/app-resources/linux"))
}

val prepareMacExternalNatives = tasks.register<ExtractExternalNativesTask>("prepareMacExternalNatives") {
    group = "distribution"
    description = "Extracts macOS native libraries into Contents/MacOS instead of embedding them in the GraalVM heap."
    enabled = desktopIsMac
    runtimeJars.from(configurations.named("runtimeClasspath"))
    targetPlatform.set("macos")
    osArch.set(System.getProperty("os.arch"))
    outputDir.set(layout.buildDirectory.dir("generated/app-resources/macos"))
}

val prepareWindowsExternalNatives = tasks.register<ExtractExternalNativesTask>("prepareWindowsExternalNatives") {
    group = "distribution"
    description = "Extracts Windows native libraries beside the executable instead of embedding them in the GraalVM heap."
    enabled = desktopIsWindows
    dependsOn(compileNativeDSP, compileNativeWidevine, compileNativeRive, compileCdmNativeHost)
    runtimeJars.from(configurations.named("runtimeClasspath"))
    extraFiles.from(
        layout.buildDirectory.file("generated/native-resources/native/libkittytune_audio_dsp.dll"),
        layout.buildDirectory.file("generated/native-resources/native/libkittytune_widevine.dll"),
        layout.buildDirectory.file("generated/native-resources/native/libkittytune_rive.dll"),
        layout.buildDirectory.file("generated/native-resources/native/widevinelinux/ktcdm.exe"),
        layout.projectDirectory.file("src/main/resources/native/WebView2Loader.dll"),
    )
    targetPlatform.set("windows")
    osArch.set(System.getProperty("os.arch"))
    outputDir.set(layout.buildDirectory.dir("generated/app-resources/windows"))
}

val prepareBundledAppResources = tasks.register<Sync>("prepareBundledAppResources") {
    group = "distribution"
    description = "Stages external project resources into appResourcesRootDir without duplicating them in source control."
    val excludeMacIcon = !desktopIsMac
    val excludeWinIcon = desktopIsMac
    from(layout.projectDirectory.dir("src/main/resources")) {
        include("fonts/**", "raw/**", "i18n/**", "icons/**", "pet/**", "flags/**")
        exclude("raw/waveform_animation.json")
        if (excludeMacIcon) exclude("icons/kittytune.icns")
        if (excludeWinIcon) exclude("icons/kittytune.ico")
    }
    into(layout.buildDirectory.dir("generated/app-resources/common"))
}

tasks.matching {
    it.name != "prepareBundledAppResources" &&
        it.name != "prepareLinuxExternalNatives" &&
        it.name != "prepareMacExternalNatives" &&
        it.name != "prepareWindowsExternalNatives" &&
        it.name.contains("AppResources")
}.configureEach {
    dependsOn(prepareBundledAppResources)
    if (desktopIsLinux) dependsOn(prepareLinuxExternalNatives)
    if (desktopIsMac) dependsOn(prepareMacExternalNatives)
    if (desktopIsWindows) dependsOn(prepareWindowsExternalNatives)
}

tasks.matching { it.name == "runGraalvmNative" }.configureEach {
    val commonResSrc = layout.buildDirectory.dir("generated/app-resources/common").get().asFile
    val libsDirName = when {
        desktopIsMac -> "macos"
        desktopIsWindows -> "windows"
        else -> "linux"
    }
    val externalLibsSrc = layout.buildDirectory.dir("generated/app-resources/$libsDirName").get().asFile
    val externalLibsDst = layout.buildDirectory.dir("compose/tmp/main/graalvm/nativeCompile").get().asFile
    dependsOn(prepareBundledAppResources)
    if (desktopIsLinux) dependsOn(prepareLinuxExternalNatives)
    if (desktopIsMac) dependsOn(prepareMacExternalNatives)
    if (desktopIsWindows) dependsOn(prepareWindowsExternalNatives)
    doFirst {
        externalLibsDst.mkdirs()
        if (commonResSrc.isDirectory) {
            commonResSrc.copyRecursively(externalLibsDst, overwrite = true)
        }
        if ((desktopIsLinux || desktopIsMac || desktopIsWindows) && externalLibsSrc.isDirectory) {
            externalLibsSrc.listFiles()?.filter { it.isFile }?.forEach { lib ->
                lib.copyTo(externalLibsDst.resolve(lib.name), overwrite = true)
            }
        }
    }
}

val generateGraalvmExtraMetadata = tasks.register("generateGraalvmExtraMetadata") {
    group = "nucleus"
    description = "Generate app, JNA, and reflection metadata beyond static bytecode analysis."
    val appJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val classpathFile = layout.buildDirectory.file("native/classpath.txt")
    val scriptsDir = layout.projectDirectory.dir("native/generators")
    val outDir = layout.buildDirectory.dir("graalvm/generated")
    val targetOs = when {
        desktopIsWindows -> "windows"
        desktopIsMac -> "mac"
        desktopIsLinux -> "linux"
        else -> "all"
    }
    dependsOn("jar", "writeNativeClasspath")
    inputs.file(appJar)
    inputs.file(classpathFile)
    inputs.dir(scriptsDir)
    inputs.property("targetOs", targetOs)
    outputs.dir(outDir)
    doLast {
        val baseOut = outDir.get().asFile
        val pythonCmd = if (System.getProperty("os.name").lowercase().contains("win")) "python" else "python3"
        val generators = scriptsDir.asFile
        fun runPy(script: String, arg: String, target: String, extraArg: String? = null) {
            val targetDir = baseOut.resolve(target)
            targetDir.mkdirs()
            val cmd = mutableListOf(pythonCmd, generators.resolve(script).absolutePath, arg, targetDir.absolutePath)
            if (extraArg != null) cmd.add(extraArg)
            val proc = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            val log = proc.inputStream.bufferedReader().readText()
            val exit = proc.waitFor()
            if (log.isNotBlank()) logger.lifecycle(log.trimEnd())
            if (exit != 0) error("$script failed with exit code $exit")
        }
        runPy("gen_app_reflect.py", appJar.get().asFile.absolutePath, "app", targetOs)
        runPy("gen_jna.py", classpathFile.get().asFile.absolutePath, "jna", targetOs)
        runPy("gen_lib_reflect.py", classpathFile.get().asFile.absolutePath, "lib")
    }
}

// No AWT at run time, on any OS. The clipboard is the OS's own (WindowsClipboard, MacClipboard, Nucleus' GTK one
// on Linux), links open through the OS shell (AppUriHandler) and Compose's cursors are substituted
// (Target_..._PointerIcon_desktopKt), so nothing loads libawt. Nucleus would still copy the AWT libraries and, for
// them, HotSpot's own libjvm (15 MB on Windows): libawt links libjava, which links libjvm. Skiko only dlopens
// libjawt for its AWT layer, which Tao windows never use. None of them is ever loaded, so none is shipped.
// Nor is any AWT event created: keys, drops and the wheel reach Compose through AwtFreeInput and AwtFreeScroll, by the
// substitutions in src/main/java/.../nativeimage. The sound library (jsound), copied by the same tasks,
// is javax.sound's and depends on neither libawt nor libjvm: it is kept, or playback finds no output line.
tasks.matching {
    it.name in setOf("copyGraalvmJvmDll", "copyGraalvmJawtToBin", "copyGraalvmJawtToLib", "copyGraalvmJvmSo")
}.configureEach {
    enabled = false
}
tasks.matching { it.name in setOf("copyGraalvmAwtDlls", "copyGraalvmAwtDylibs", "copyGraalvmAwtSoLibs") }.configureEach {
    (this as Copy).exclude { entry ->
        val name = entry.name.lowercase()
        !name.contains("jsound") && listOf(
            "awt", "java.", "libjava.", "jvm", "jawt", "fontmanager", "freetype", "javajpeg", "lcms", "mlib_image",
            "splashscreen", "javaaccessbridge",
        ).any { name.contains(it) }
    }
}

// Every MSI keeps the user's taskbar pin across upgrades (keep-taskbar-pin.ps1), and lets the in-app update of
// earlier versions install it (fix-msi-update.ps1): see both in packaging/windows.
tasks.matching { it.name in setOf("packageGraalvmMsi", "packageMsi", "packageReleaseMsi") }.configureEach {
    val msiScripts = listOf("keep-taskbar-pin.ps1", "fix-msi-update.ps1")
        .map { layout.projectDirectory.file("packaging/windows/$it").asFile }
    doLast {
        outputs.files.asFileTree.matching { include("**/*.msi") }.forEach { msi -> msiScripts.forEach { script ->
            val proc = ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-File", script.absolutePath, "-Msi", msi.absolutePath,
            ).redirectErrorStream(true).start()
            val log = proc.inputStream.bufferedReader().readText()
            if (log.isNotBlank()) logger.lifecycle(log.trimEnd())
            check(proc.waitFor() == 0) { "${script.name} failed for $msi" }
        } }
    }
}

tasks.matching { it.name == "unpackGraalvmNucleusNatives" }.configureEach {
    val nucleusAppJar = layout.buildDirectory.dir("compose/tmp/main/graalvm/nucleus-natives").get().asFile.resolve("app.jar")
    val isLinux = desktopIsLinux
    val isMac = desktopIsMac
    val isWindows = desktopIsWindows
    doLast {
        if (nucleusAppJar.isFile) {
            StripForeignNativesTask.stripJarEntries(nucleusAppJar, logger) {
                StripForeignNativesTask.shouldKeepGraalvmResource(it, isLinux, isMac, isWindows)
            }
        }
    }
}

tasks.matching { it.name == "nativeImageCompile" }.configureEach {
    dependsOn(generateGraalvmExtraMetadata)
    val graalTmp = layout.buildDirectory.dir("compose/tmp/main/graalvm").get().asFile
    val isLinux = desktopIsLinux
    val isMac = desktopIsMac
    val isWindows = desktopIsWindows
    doFirst {
        // Shipped beside the executable (BundledResources, BundledFontFile, and externalized native libs);
        // prevent auto-included/static globs and app.jar from pulling them into the native-image heap.
        val nucleusAppJar = graalTmp.resolve("nucleus-natives/app.jar")
        if (nucleusAppJar.isFile) {
            val needsStrip = ZipFile(nucleusAppJar).use { zip ->
                val entries = zip.entries()
                var strip = false
                while (entries.hasMoreElements()) {
                    if (!StripForeignNativesTask.shouldKeepGraalvmResource(entries.nextElement().name, isLinux, isMac, isWindows)) {
                        strip = true
                        break
                    }
                }
                strip
            }
            if (needsStrip) {
                StripForeignNativesTask.stripJarEntries(nucleusAppJar, logger) {
                    StripForeignNativesTask.shouldKeepGraalvmResource(it, isLinux, isMac, isWindows)
                }
            }
        }
        fun isKeepableReachableType(typeName: String): Boolean {
            if (typeName.startsWith("javax.swing.") ||
                typeName.startsWith("com.sun.java.swing.") ||
                typeName.startsWith("com.sun.swing.") ||
                typeName.startsWith("sun.swing.") ||
                typeName.startsWith("javax.accessibility.") ||
                typeName.startsWith("com.sun.java.accessibility.") ||
                typeName.startsWith("javax.imageio.") ||
                typeName.startsWith("com.sun.imageio.") ||
                typeName.startsWith("sun.awt.") ||
                typeName.startsWith("sun.font.") ||
                typeName.startsWith("sun.java2d.") ||
                typeName.startsWith("sun.lwawt.") ||
                typeName.startsWith("androidx.compose.ui.awt.") ||
                typeName == "org.jetbrains.skiko.SkiaLayer" ||
                typeName.startsWith("org.jetbrains.skiko.SkiaLayer$") ||
                typeName == "org.jetbrains.skiko.HardwareLayer" ||
                typeName.startsWith("org.jetbrains.skiko.HardwareLayer$") ||
                typeName == "org.jetbrains.skiko.AWTKt" ||
                typeName == "org.jetbrains.skiko.AWTLinuxDrawingSurfaceKt" ||
                typeName == "org.jetbrains.skiko.AccessibilityKt" ||
                typeName == "org.jetbrains.skiko.PlatformOperationsKt" ||
                typeName == "org.jetbrains.skiko.DisplayKt" ||
                typeName.startsWith("org.jetbrains.skiko.swing.") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.AwtRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.Direct3DRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.AbstractDirectSoftwareRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.LinuxSoftwareRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.MetalRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.WindowsSoftwareRenderer") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.WinApiEdtInvoker") ||
                typeName.startsWith("org.jetbrains.skiko.renderer.LinuxOpenGLRendererKt") ||
                typeName.startsWith("kotlinx.coroutines.swing.") ||
                typeName.startsWith("io.ktor.openapi.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.awt.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.swing.")
            ) return false
            if (typeName.startsWith("java.awt.") && !typeName.startsWith("java.awt.datatransfer.")) return false
            if (!isLinux && (
                typeName.startsWith("org.freedesktop.dbus.") ||
                typeName.startsWith("com.sun.jna.platform.linux.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.linux.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.xdg.")
            )) return false
            if (!isLinux && !isMac && typeName.startsWith("com.sun.jna.platform.unix.")) return false
            if (!isWindows && (
                typeName.startsWith("com.sun.jna.platform.win32.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.windows.")
            )) return false
            if (!isMac && (
                typeName.startsWith("com.sun.jna.platform.mac.") ||
                typeName.startsWith("io.github.vinceglb.filekit.dialogs.platform.mac.")
            )) return false
            return true
        }
        fun isKeepableTypeEntry(entry: Any?): Boolean {
            val map = entry as? Map<*, *> ?: return true
            val type = map["type"] ?: return true
            val keepType = when (type) {
                is String -> isKeepableReachableType(type)
                is Map<*, *> -> (type["proxy"] as? List<*>)?.all { it !is String || isKeepableReachableType(it) } ?: true
                else -> true
            }
            if (!keepType) return false
            val methods = map["methods"] as? List<*> ?: return true
            return methods.all { m ->
                val params = (m as? Map<*, *>)?.get("parameterTypes") as? List<*> ?: return@all true
                params.all { p -> p !is String || isKeepableReachableType(p.removeSuffix("[]")) }
            }
        }
        fun isKeepableResourceEntry(entry: Any?): Boolean {
            val map = entry as? Map<*, *> ?: return true
            val glob = map["glob"] as? String
            if (glob != null) {
                if (!StripForeignNativesTask.shouldKeepGraalvmResource(glob, isLinux, isMac, isWindows)) return false
                if (glob.startsWith("com/sun/accessibility/") ||
                    glob.startsWith("com/sun/java/swing/") ||
                    glob.startsWith("com/sun/swing/") ||
                    glob.startsWith("sun/awt/") ||
                    glob.startsWith("META-INF/services/java.awt.im.spi.")
                ) return false
                if (!isLinux && glob.startsWith("META-INF/services/org.freedesktop.dbus.")) return false
            }
            val bundle = map["bundle"] as? String
            if (bundle != null && (
                bundle.startsWith("com.sun.accessibility.") ||
                bundle.startsWith("com.sun.java.swing.") ||
                bundle.startsWith("com.sun.swing.") ||
                bundle.startsWith("sun.awt.resources.")
            )) return false
            return true
        }
        fun filterMetadataFile(metaFile: File, filterTypes: Boolean) {
            if (!metaFile.isFile) return
            @Suppress("UNCHECKED_CAST")
            val parsed = JsonSlurper().parse(metaFile) as MutableMap<String, Any?>
            var changed = false
            val resources = parsed["resources"] as? List<*>
            if (resources != null) {
                val filteredRes = resources.filter(::isKeepableResourceEntry)
                if (filteredRes.size != resources.size) {
                    parsed["resources"] = filteredRes
                    changed = true
                }
            }
            if (filterTypes) {
                for (section in listOf("reflection", "jni")) {
                    val entries = parsed[section] as? List<*> ?: continue
                    val filtered = entries.filter(::isKeepableTypeEntry)
                    if (filtered.size != entries.size) {
                        parsed[section] = filtered
                        changed = true
                    }
                }
            }
            if (changed) {
                metaFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(parsed)) + "\n")
            }
        }
        filterMetadataFile(graalTmp.resolve("projectResources/reachability-metadata.json"), filterTypes = false)
        filterMetadataFile(graalTmp.resolve("staticAnalysis/reachability-metadata.json"), filterTypes = true)
        filterMetadataFile(graalTmp.resolve("platformMetadata/reachability-metadata.json"), filterTypes = true)
        filterMetadataFile(graalTmp.resolve("libraryMetadata/reachability-metadata.json"), filterTypes = true)
        val metadataRepoDirs = graalTmp.resolve("metadataRepoDirs.txt")
        if (metadataRepoDirs.isFile) {
            val keptDirs = metadataRepoDirs.readLines().filterNot { line ->
                val norm = line.replace('\\', '/')
                norm.contains("/kotlinx-coroutines-swing/")
            }
            metadataRepoDirs.writeText(if (keptDirs.isEmpty()) "" else keptDirs.joinToString("\n", postfix = "\n"))
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    systemProperty("sun.java2d.wm.className", "kittytune")
    jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
}
kotlin {
    jvmToolchain(21)
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    compilerOptions.freeCompilerArgs.addAll("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api", "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi")
}

composeCompiler {
    // Use the compiler DSL rather than raw -P arguments containing Windows drive paths.
    if (providers.gradleProperty("composeReports").orNull == "true") {
        reportsDestination.set(layout.buildDirectory.dir("compose-reports"))
        metricsDestination.set(layout.buildDirectory.dir("compose-metrics"))
    }
}

// Auto-generate BuildConfig.kt from the project version so it's always in sync.
val generateBuildConfig by tasks.registering {
    val versionName = project.version.toString()
    val outDir = layout.projectDirectory.dir("src/main/kotlin/com/alananasss/kittytune")
    outputs.file(outDir.file("BuildConfig.kt"))
    doLast {
        outDir.file("BuildConfig.kt").asFile.writeText(
            "package com.alananasss.kittytune\n\n" +
            "/**\n" +
            " * Desktop replacement for the Android generated BuildConfig.\n" +
            " * AUTO-GENERATED \u2014 do not edit manually. Change `version` in build.gradle.kts instead.\n" +
            " */\n" +
            "object BuildConfig {\n" +
            "    const val APPLICATION_ID = \"com.alananasss.kittytune\"\n" +
            "    const val VERSION_NAME = \"$versionName\"\n" +
            "    const val VERSION_CODE = 1\n" +
            "    const val DEBUG = false\n" +
            "}\n"
        )
    }
}

tasks.named("compileKotlin") { dependsOn(generateBuildConfig) }

val compileNativeDSP = tasks.register<Exec>("compileNativeDSP") {
    val cppDir = project.file("src/main/cpp")
    val outDir = layout.buildDirectory.dir("generated/native-resources/native").get().asFile
    val linuxNativeDir = File(outDir, "linux-x86_64")
    
    val osName = System.getProperty("os.name").lowercase()
    val isMac = osName.contains("mac")
    val isWin = osName.contains("win")
    val libExt = if (isWin) "dll" else if (isMac) "dylib" else "so"
    val osIncludeDir = if (isWin) "win32" else if (isMac) "darwin" else "linux"

    doFirst {
        outDir.mkdirs()
        if (!isWin && !isMac) linuxNativeDir.mkdirs()
    }
    
    val outFile = File(outDir, "libkittytune_audio_dsp.$libExt")
    
    val javaHome = System.getProperty("java.home")
    inputs.dir(cppDir)
    inputs.file("scripts/build-native-windows.ps1")
    inputs.property("javaHome", javaHome)
    inputs.property("osName", osName)
    outputs.file(outFile)
    if (!isWin && !isMac) outputs.file(File(linuxNativeDir, "libkt_vk_priority.so"))

    if (isWin) {
        commandLine("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", project.file("scripts/build-native-windows.ps1").absolutePath,
            "-JavaHome", javaHome, "-OutputDirectory", outDir.absolutePath)
    } else {
        commandLine(
            "g++", "-shared", "-fPIC", "-O3",
            "-I$javaHome/include", "-I$javaHome/include/$osIncludeDir",
            "-I${File(cppDir, "ebur128/queue").absolutePath}",
            File(cppDir, "KittyTuneAudioDSP.cpp").absolutePath,
            File(cppDir, "ebur128/ebur128.c").absolutePath,
            "-o", outFile.absolutePath
        )
    }

    doLast {
        if (!isWin && !isMac) {
            val vkPriorityC = File(cppDir, "KittyTuneVkPriority.c")
            val vkPrioritySo = File(linuxNativeDir, "libkt_vk_priority.so")
            if (vkPriorityC.exists()) {
                val proc = ProcessBuilder("gcc", "-shared", "-fPIC", "-O2", "-Wall", vkPriorityC.absolutePath, "-ldl", "-o", vkPrioritySo.absolutePath).start()
                val exit = proc.waitFor()
                if (exit != 0) {
                    val err = proc.errorStream.bufferedReader().readText()
                    throw GradleException("Failed compiling libkt_vk_priority.so: $err")
                }
            }
        }
    }
}

val compileNativeWidevine = tasks.register<Exec>("compileNativeWidevine") {
    description = "Builds the Widevine CDM bridge from source into generated resources."
    val cppDir = project.file("src/main/cpp/widevine")
    val outDir = layout.buildDirectory.dir("generated/native-resources/native").get().asFile
    val osName = System.getProperty("os.name").lowercase()
    val libExt = if (osName.contains("win")) "dll" else if (osName.contains("mac")) "dylib" else "so"
    val outFile = File(outDir, "libkittytune_widevine.$libExt")

    inputs.dir(cppDir)
    inputs.property("osName", osName)
    outputs.file(outFile)

    doFirst { outDir.mkdirs() }

    doLast {
        if (!outFile.exists()) {
            logger.warn("Widevine bridge was not built; protected tracks will fall back to being skipped")
        }
    }

    if (osName.contains("win")) {
        // Expects MinGW g++ on PATH; the CDM is loaded with LoadLibrary either way. `-static` also
        // pulls in winpthread: the bridge starts its own timer thread, and without it the DLL would
        // need libwinpthread-1.dll next to it, which the portable app does not ship.
        commandLine(
            "g++", "-shared", "-O2", "-std=c++17",
            "-I${cppDir.absolutePath}",
            File(cppDir, "WidevineBridge.cpp").absolutePath,
            "-o", outFile.absolutePath,
            "-static"
        )
    } else if (osName.contains("mac") || osName.contains("darwin")) {
        commandLine(
            "g++", "-dynamiclib", "-fPIC", "-O2", "-std=c++17",
            "-I${cppDir.absolutePath}",
            File(cppDir, "WidevineBridge.cpp").absolutePath,
            "-o", outFile.absolutePath
        )
    } else {
        commandLine(
            "g++", "-shared", "-fPIC", "-O2", "-std=c++17",
            "-I${cppDir.absolutePath}",
            File(cppDir, "WidevineBridge.cpp").absolutePath,
            "-o", outFile.absolutePath,
            "-ldl", "-pthread"
        )
    }
}

val compileNativeRive = tasks.register<Exec>("compileNativeRive") {
    description = "Builds the native Rive JNI library from C++/Objective-C++ sources into generated resources."
    val osName = System.getProperty("os.name").lowercase()
    val isMac = osName.contains("mac")
    val libExt = if (desktopIsWindows) "dll" else if (isMac) "dylib" else "so"
    val libName = "libkittytune_rive.$libExt"
    val buildSubDir = if (desktopIsWindows) "native-rive-win" else if (isMac) "native-rive-mac" else "native-rive-linux"
    val outDir = layout.buildDirectory.dir("generated/native-resources/native")
    val buildDir = layout.buildDirectory.dir(buildSubDir)
    val fetchContentDir = gradle.gradleUserHomeDir.resolve("caches/kittytune-rive-deps")
    val riveDepsRoot = providers.gradleProperty("riveDepsRoot")
        .orElse(providers.environmentVariable("RIVE_DEPS_ROOT"))
        .orNull
        .orEmpty()
    val javaHome = System.getProperty("java.home") ?: System.getenv("JAVA_HOME") ?: ""

    inputs.files(
        "src/main/cpp/rive/CMakeLists.txt",
        "src/main/cpp/rive/KittyTuneRiveJNI.cpp",
        "src/main/cpp/rive/KittyTuneRiveBackend.hpp",
        "src/main/cpp/rive/KittyTuneRiveMetal.mm",
        "scripts/build-native-rive.sh",
        "scripts/build-native-rive.ps1"
    )
    outputs.file(outDir.map { it.file(libName) })

    if (desktopIsWindows) {
        val args = mutableListOf(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", project.file("scripts/build-native-rive.ps1").absolutePath,
            "-BuildDir", buildDir.get().asFile.absolutePath,
            "-OutDir", outDir.get().asFile.absolutePath,
            "-FetchContentBaseDir", fetchContentDir.absolutePath
        )
        if (javaHome.isNotBlank()) {
            args.addAll(listOf("-JavaHome", javaHome))
        }
        if (riveDepsRoot.isNotBlank()) {
            args.addAll(listOf("-RiveDepsRoot", riveDepsRoot))
        }
        commandLine(args)
    } else {
        val args = mutableListOf(
            "bash", project.file("scripts/build-native-rive.sh").absolutePath,
            "--build-dir", buildDir.get().asFile.absolutePath,
            "--out-dir", outDir.get().asFile.absolutePath,
            "--fetchcontent-base-dir", fetchContentDir.absolutePath
        )
        if (javaHome.isNotBlank()) {
            args.addAll(listOf("--java-home", javaHome))
        }
        if (riveDepsRoot.isNotBlank()) {
            args.addAll(listOf("--rive-deps-root", riveDepsRoot))
        }
        commandLine(args)
    }
}

val compileCdmNativeHost = tasks.register<Exec>("compileCdmNativeHost") {
    description = "Builds the native Linux-CDM host (ktcdm.exe) from source into generated resources."
    enabled = desktopIsWindows
    val outDir = layout.buildDirectory.dir("generated/native-resources/native/widevinelinux")
    inputs.dir("src/main/cpp/widevinelinux")
    inputs.files("src/main/cpp/cdmsidecar/CdmSidecar.cpp", "src/main/cpp/widevine/content_decryption_module.h",
        "scripts/build-native-cdm.ps1")
    outputs.file(outDir.map { it.file("ktcdm.exe") })
    commandLine("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
        "-File", project.file("scripts/build-native-cdm.ps1").absolutePath,
        "-OutputDirectory", outDir.get().asFile.absolutePath,
        "-OnlyHost")
}

val compileMacNowPlayingHelper = tasks.register<Exec>("compileMacNowPlayingHelper") {
    description = "Builds the native Swift macOS Now Playing helper app."
    val osName = System.getProperty("os.name").lowercase()
    enabled = osName.contains("mac")
    inputs.files("scripts/build-macos-nowplaying.sh", "src/main/swift/KittyTuneNowPlaying.swift",
        "src/main/resources/icons/kittytune.icns")
    outputs.file(layout.buildDirectory.file("macos-nowplaying/KittyTune-NowPlaying-Helper.app/Contents/MacOS/KittyTuneNowPlaying"))
    commandLine("bash", project.file("scripts/build-macos-nowplaying.sh").absolutePath, "--helper-only")
}

// Exclude non-target native resources so packages don't bundle binaries from other operating systems.
sourceSets.main {
    val osName = System.getProperty("os.name").lowercase()
    val osArch = System.getProperty("os.arch").lowercase()
    val isMac = osName.contains("mac")
    val isLinux = osName.contains("linux")
    val isArm64 = osArch.contains("aarch64") || osArch.contains("arm64")

    val extension = if (desktopIsWindows) "dll" else if (isMac) "dylib" else "so"
    resources.exclude("native/libkittytune_audio_dsp.$extension")
    resources.exclude("native/libkittytune_rive.$extension")
    // Demucs CLI binaries (31-34 MB) are downloaded on-demand with the model when Karaoke is enabled.
    resources.exclude("native/**/demucs*")
    if (desktopIsWindows) {
        resources.exclude("icons/kittytune.icns")
        resources.exclude("native/linux-x86_64/**")
        resources.exclude("native/*.so")
        resources.exclude("native/*.dylib")
    } else if (isLinux) {
        resources.exclude("icons/kittytune.icns")
        resources.exclude("native/windows-x86_64/**")
        resources.exclude("native/*.dll")
        resources.exclude("native/*.dylib")
        if (isArm64) {
            resources.exclude("native/linux-x86_64/demucs")
        }
        resources.exclude("native/linux-x86_64/libkt_vk_priority.so")
    } else if (isMac) {
        resources.exclude("icons/kittytune.ico")
        resources.exclude("native/windows-x86_64/**")
        resources.exclude("native/linux-x86_64/**")
        resources.exclude("native/*.dll")
        resources.exclude("native/*.so")
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(compileNativeDSP)
    dependsOn(compileNativeWidevine)
    dependsOn(compileNativeRive)
    if (desktopIsWindows) dependsOn(compileCdmNativeHost)
    from(layout.buildDirectory.dir("generated/native-resources")) {
        if (desktopIsWindows) {
            include("native/*.dll", "native/widevinelinux/ktcdm.exe")
        } else if (System.getProperty("os.name").lowercase().contains("mac")) {
            include("native/*.dylib")
        } else {
            include("native/*.so", "native/linux-x86_64/*.so")
        }
    }
}

fun sqliteNativeImageBuildArgs(exportDirectory: File): List<String> = listOf(
    "-Dorg.sqlite.lib.exportPath=" + exportDirectory.absolutePath,
    "-H:ExcludeResources=org/sqlite/native/.*",
)

fun externalProjectResourceNativeImageBuildArgs(): List<String> = listOf(
    "-H:ExcludeResources=fonts/.*",
    "-H:ExcludeResources=raw/.*",
    "-H:ExcludeResources=i18n/.*",
    "-H:ExcludeResources=icons/.*",
    "-H:ExcludeResources=pet/.*",
    "-H:ExcludeResources=flags/.*",
)

fun windowsExternalNativeImageBuildArgs(): List<String> = listOf(
    "-H:ExcludeResources=icudtl\\.dat",
    "-H:ExcludeResources=org/bytedeco/ffmpeg/windows-.*",
    "-H:ExcludeResources=org/bytedeco/javacpp/windows-.*",
    "-H:ExcludeResources=org/bytedeco/tensorflowlite/windows-.*",
    "-H:ExcludeResources=ai/onnxruntime/native/.*",
    "-H:ExcludeResources=com/sun/jna/.*\\.(dll|so|dylib|jnilib|a|tbd)",
    "-H:ExcludeResources=native/.*\\.(dll|so|dylib|exe)",
    "-H:ExcludeResources=skiko-windows-.*\\.dll",
    "-H:ExcludeResources=nucleus/native/.*",
    "-H:NativeLinkerOption=/SECTION:.svm_hea,!W",
)

abstract class StripForeignNativesTask : DefaultTask() {
    companion object {
        private val EXTERNALIZED_PROJECT_PREFIXES = listOf(
            "flags/",
            "fonts/",
            "i18n/",
            "icons/",
            "pet/",
            "raw/",
        )

        fun isExternalizedProjectResource(name: String): Boolean {
            val clean = name.removePrefix("/")
            return EXTERNALIZED_PROJECT_PREFIXES.any { clean.startsWith(it) }
        }

        fun shouldKeepGraalvmResource(
            name: String,
            isLinux: Boolean,
            isMac: Boolean = false,
            isWindows: Boolean = false,
        ): Boolean {
            if (isExternalizedProjectResource(name)) return false
            if (name.contains(".dSYM/")) return false
            if (isLinux) {
                if (name.startsWith("META-INF/native-image/linux-") && name.endsWith("/resource-config.json")) return false
                val isExternalLinuxNative =
                    (name.startsWith("org/bytedeco/ffmpeg/linux-") && name.contains(".so")) ||
                        (name.startsWith("org/bytedeco/javacpp/linux-") && name.contains(".so")) ||
                        (name.startsWith("org/bytedeco/tensorflowlite/linux-") && name.contains(".so")) ||
                        (name.startsWith("ai/onnxruntime/native/linux-") && name.contains(".so")) ||
                        (name.startsWith("com/sun/jna/linux-") && name.contains(".so")) ||
                        (name.startsWith("libskiko-linux-") && name.endsWith(".so")) ||
                        (name.startsWith("nucleus/native/linux-") && name.endsWith(".so"))
                return !isExternalLinuxNative
            }
            if (isMac) {
                if (name.startsWith("META-INF/native-image/macosx-") && name.endsWith("/resource-config.json")) return false
                val isExternalMacNative =
                    (name.startsWith("org/bytedeco/ffmpeg/macosx-") && (name.endsWith(".dylib") || name.endsWith("/ffmpeg") || name.endsWith("/ffprobe"))) ||
                        (name.startsWith("org/bytedeco/javacpp/macosx-") && name.endsWith(".dylib")) ||
                        (name.startsWith("org/bytedeco/tensorflowlite/macosx-") && name.endsWith(".dylib")) ||
                        (name.startsWith("ai/onnxruntime/native/osx-") && name.endsWith(".dylib")) ||
                        (name.startsWith("com/sun/jna/darwin-") && (name.endsWith(".jnilib") || name.endsWith(".dylib"))) ||
                        (name.startsWith("libskiko-macos-") && name.endsWith(".dylib")) ||
                        (name.startsWith("nucleus/native/darwin-") && name.endsWith(".dylib"))
                return !isExternalMacNative
            }
            if (isWindows) {
                if (name.startsWith("META-INF/native-image/windows-") && name.endsWith("/resource-config.json")) return false
                val isExternalWindowsNative =
                    name == "icudtl.dat" ||
                        (name.startsWith("org/bytedeco/ffmpeg/windows-") && (name.endsWith(".dll") || name.endsWith("/ffmpeg.exe") || name.endsWith("/ffprobe.exe"))) ||
                        (name.startsWith("org/bytedeco/javacpp/windows-") && name.endsWith(".dll")) ||
                        (name.startsWith("org/bytedeco/tensorflowlite/windows-") && name.endsWith(".dll")) ||
                        (name.startsWith("ai/onnxruntime/native/win-") && name.endsWith(".dll")) ||
                        (name.startsWith("com/sun/jna/") && (name.endsWith(".dll") || name.endsWith(".so") || name.endsWith(".dylib") || name.endsWith(".jnilib") || name.endsWith(".a") || name.endsWith(".tbd"))) ||
                        (name.startsWith("skiko-windows-") && name.endsWith(".dll")) ||
                        (name.startsWith("nucleus/native/win32-") && name.endsWith(".dll")) ||
                        (name.startsWith("native/") && (name.endsWith(".dll") || name.endsWith(".exe")))
                return !isExternalWindowsNative
            }
            return true
        }

        fun stripJarEntries(jarFile: File, logger: org.gradle.api.logging.Logger, predicate: (String) -> Boolean) {
            val tmp = File(jarFile.parentFile, jarFile.name + ".tmp")
            try {
                ZipFile(jarFile).use { zipIn ->
                    ZipOutputStream(FileOutputStream(tmp)).use { zipOut ->
                        val entries = zipIn.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (predicate(entry.name)) {
                                zipOut.putNextEntry(ZipEntry(entry.name))
                                zipIn.getInputStream(entry).use { it.copyTo(zipOut) }
                                zipOut.closeEntry()
                            }
                        }
                    }
                }
                tmp.copyTo(jarFile, overwrite = true)
            } catch (e: Exception) {
                logger.warn("Failed stripping ${jarFile.name}: ${e.message}")
            } finally {
                tmp.delete()
            }
        }
    }

    @get:Internal
    abstract val targetDirectory: DirectoryProperty

    @get:Internal
    abstract val targetDirectories: ListProperty<Directory>

    @TaskAction
    fun execute() {
        val singleDir = targetDirectory.orNull?.asFile
        val multiDirs = targetDirectories.orNull?.map { it.asFile } ?: emptyList()
        val allDirs = (listOfNotNull(singleDir) + multiDirs).filter { it.exists() }.distinct()
        if (allDirs.isEmpty()) return

        val osName = System.getProperty("os.name").lowercase()
        val osArch = System.getProperty("os.arch").lowercase()
        val isWin = osName.contains("win")
        val isMac = osName.contains("mac")
        val isArm64 = osArch.contains("aarch64") || osArch.contains("arm64")

        val targetOnnxSubdir = when {
            isWin -> "ai/onnxruntime/native/win-x64/"
            isMac && isArm64 -> "ai/onnxruntime/native/osx-aarch64/"
            isMac -> "ai/onnxruntime/native/osx-x64/"
            !isWin && !isMac && isArm64 -> "ai/onnxruntime/native/linux-aarch64/"
            else -> "ai/onnxruntime/native/linux-x64/"
        }

        val targetSqliteSubdir = when {
            isWin -> "org/sqlite/native/Windows/x86_64/"
            isMac && isArm64 -> "org/sqlite/native/Mac/aarch64/"
            isMac -> "org/sqlite/native/Mac/x86_64/"
            !isWin && !isMac && isArm64 -> "org/sqlite/native/Linux/aarch64/"
            else -> "org/sqlite/native/Linux/x86_64/"
        }

        for (dir in allDirs) {
            dir.walkTopDown().filter { file -> file.isFile && file.name.startsWith("onnxruntime-") && file.name.endsWith(".jar") }.forEach { jar ->
                stripJarEntries(jar, logger) { name ->
                    !name.contains(".dSYM/") && (!name.startsWith("ai/onnxruntime/native/") || name.startsWith(targetOnnxSubdir))
                }
            }

            dir.walkTopDown().filter { file -> file.isFile && file.name.startsWith("sqlite-jdbc-") && file.name.endsWith(".jar") }.forEach { jar ->
                stripJarEntries(jar, logger) { name -> !name.startsWith("org/sqlite/native/") || name.startsWith(targetSqliteSubdir) }
            }
        }
    }
}

/** The self-contained native app folder createGraalvmNativeDistributable writes (KittyTune.app on macOS). */
val graalvmAppDirectory = desktopDistributionDirectory.map {
    val os = System.getProperty("os.name").lowercase()
    val folder = when {
        os.contains("mac") -> "KittyTune.app"
        os.contains("win") -> "KittyTune"
        else -> "kitty-tune"
    }
    it.dir("main/graalvm-app/$folder")
}

abstract class EmbedMacNowPlayingHelperTask : DefaultTask() {
    @get:InputDirectory
    @get:Optional
    abstract val helperAppDirectory: DirectoryProperty

    @get:Internal
    abstract val appBundle: DirectoryProperty

    @TaskAction
    fun execute() {
        if (!System.getProperty("os.name").lowercase().contains("mac")) return
        val helperApp = helperAppDirectory.orNull?.asFile ?: return
        val app = appBundle.orNull?.asFile ?: return
        if (!helperApp.exists() || !app.exists()) return
        val helpersDir = File(app, "Contents/Helpers").apply { mkdirs() }
        val target = File(helpersDir, "KittyTune-NowPlaying-Helper.app")
        val proc = ProcessBuilder("ditto", helperApp.absolutePath, target.absolutePath).redirectErrorStream(true).start()
        val output = proc.inputStream.bufferedReader().readText()
        if (proc.waitFor() != 0) throw GradleException("Embedding the Now Playing helper failed:\n$output")
        for (cmd in listOf(
            listOf("codesign", "--force", "--deep", "--sign", "-", target.absolutePath),
            listOf("codesign", "--force", "--sign", "-", app.absolutePath),
        )) {
            val sign = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val signOut = sign.inputStream.bufferedReader().readText()
            if (sign.waitFor() != 0) throw GradleException("Re-signing bundle after embedding helper failed:\n$signOut")
        }
    }
}

val embedMacNowPlayingHelper = tasks.register<EmbedMacNowPlayingHelperTask>("embedMacNowPlayingHelper") {
    description = "Embeds the macOS Now Playing helper into the native KittyTune.app bundle."
    val isMac = System.getProperty("os.name").lowercase().contains("mac")
    enabled = isMac
    if (isMac) dependsOn(compileMacNowPlayingHelper)
    mustRunAfter(tasks.matching { it.name == "packageGraalvmNative" || it.name == "createGraalvmNativeDistributable" })
    helperAppDirectory.set(layout.buildDirectory.dir("macos-nowplaying/KittyTune-NowPlaying-Helper.app"))
    appBundle.set(graalvmAppDirectory)
}

/**
 * Opts the Windows executable into the segment heap (scripts/enable-segment-heap.ps1 has the why): every native
 * allocation of the app (Skia, ANGLE/Direct3D, FFmpeg, the CRT behind all of them) goes through the process heap,
 * whose allocator the executable's manifest decides.
 */
abstract class EnableSegmentHeapTask : DefaultTask() {
    @get:InputFile
    abstract val script: RegularFileProperty

    @get:Internal
    abstract val appDirectory: DirectoryProperty

    @TaskAction
    fun execute() {
        val exe = File(appDirectory.get().asFile, "KittyTune.exe")
        if (!exe.isFile) return
        // powershell.exe -File binds one value per named parameter, even for string[].
        val command = listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.get().asFile.absolutePath, "-Executable", exe.absolutePath)
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor() != 0) throw GradleException("Enabling the segment heap failed:\n$output")
        logger.lifecycle(output.trim())
    }
}

val enableSegmentHeap = tasks.register<EnableSegmentHeapTask>("enableSegmentHeap") {
    description = "Opts the native Windows executable into the segment heap."
    enabled = desktopIsWindows
    script.set(layout.projectDirectory.file("scripts/enable-segment-heap.ps1"))
    appDirectory.set(graalvmAppDirectory)
}

tasks.matching { it.name == "createGraalvmNativeDistributable" }.configureEach {
    if (desktopIsWindows) {
        finalizedBy(enableSegmentHeap)
        // The installed version, read by the updater script and the portable zip check.
        val packagedVersion = project.version.toString()
        val appDir = graalvmAppDirectory
        inputs.property("readableVersion", packagedVersion)
        doLast { appDir.get().asFile.resolve("version.txt").writeText("$packagedVersion\n", Charsets.UTF_8) }
    }
    if (System.getProperty("os.name").lowercase().contains("mac")) finalizedBy(embedMacNowPlayingHelper)
}

// Every installer is built from the finished app folder: patched manifest, version file, embedded helper.
val graalvmInstallerTasks = setOf(
    "packageGraalvmMsi", "packageGraalvmDmg", "packageGraalvmDeb", "packageGraalvmRpm", "packageGraalvmAppImage",
    "packageGraalvmNativeDistributionForCurrentOS",
)
tasks.matching { it.name in graalvmInstallerTasks }.configureEach {
    if (desktopIsWindows) dependsOn(enableSegmentHeap)
    if (System.getProperty("os.name").lowercase().contains("mac")) dependsOn(embedMacNowPlayingHelper)
}

tasks.register<Test>("headlessTest") {
    description = "Runs deterministic desktop regressions without windows or audio output."
    group = "verification"
    // Both suites can render previews to build/previews.
    mustRunAfter(tasks.named("test"))
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "768m"
    maxParallelForks = 1
    filter {
        listOf("*NativeDemucsPlatformTest", "*ConfiguredDemucsTest", "*KaraokeOnnxFallbackTest", "*LinuxUpdateAssetsTest", "*LinuxWorkingSetTest", "*NeverDueTest", "*NativeWidevineIdleTest", "*ComposeFontsTest", "*SharedStringsTest", "*ArtistSupportTest", "*TrackHonoursTest", "*RestoredPlayTest", "*FollowedArtistsTest", "*ArtistSocialTest", "*ReleaseWatchTest", "*SpooledStreamTest", "*AmbientPcmTest", "*StreamingAmbientPlaybackTest", "*RainPlayerTest", "StereoRackTest", "CommentSupportTest", "*CommentThreadUpdatesTest", "TimeStretcherTest", "SignedUrlTest", "SidebarNavLayoutTest", "QueuePlayedMarkingTest", "QuickMprisSkipTest", "TerminationSignalsTest",
            "PlayerRemainingTimeTest", "PlaylistTotalDurationTest", "SettingsSearchTest",
            "VolumeCurveTest", "TrackTrimTest", "TrimTimeParseTest", "SyncMergeTest", "SyncListeningStatsTest", "ListeningReportTest", "LibraryBatchTest", "DownloadJobsTest", "DownloadFilesTest", "LyricsMergePerformanceTest", "*LyricsMatcherTest",
            "WindowBoundsRestorationTest", "TextFieldShortcutGuardTest", "PaletteCacheTest", "PeakLimiterTest", "*FadingEdgeRenderTest",
            "*WindowsUpdateTest", "WindowsNativeDspTest", "AudioLineCloserTest", "PlaybackDrmSessionTest", "*HlsRetirementTest", "*SoundCloudDrmPipelineTest", "DesktopRenderTest", "DesktopDensityTest",
            "PeerPitchTest", "ConnectNetworkStateTest", "ConnectRefactorTest", "SyncPlaybackTest", "ConnectWireTest",
            "ConnectSocketListenerTest", "ConnectHandoffTest", "ConnectLanServerTest", "ConnectRenderTest", "LocalizationParityTest",
            "*SyncProjectionReplayTest", "*SyncHistoricalTimeTest", "QueueLikesTest", "*SyncSeedDrainTest", "*SyncEditOrderTest",
            "*SyncSequenceTest", "*SyncSequenceFloorTest", "*SyncLikeRefreshTest", "*SyncPlaylistInfoTest",
            "*SyncSessionArchiveTest", "*SyncSessionFileTest", "*SyncFavoriteProviderTest", "*SyncSequenceRangesTest", "*VkImportTest",
            "*DiscordPresenceTest", "*DiscordArtworkTest", "TogetherDiscordPartyTest", "*TogetherReactionsTest", "*TogetherReactionPresentationTest",
            "*AudioFxPresetTest",
            "PlayerButtonRowsTest", "PlayheadClockTest", "WheelSeekTest", "WheelNotchesTest", "PlayingBarsTest", "*WslSidecarSetupTest", "*WslUninstallRenderTest", "*ProtectedTracksTest", "WaveRankingTest", "*MixQueuePlannerTest", "*MixRenderTest", "*AudioPathRenderTest", "*LyricsSweepRenderTest", "*ShareCardTest",
            "OnnxNativeLoadTest", "FloatingComposeWindowTest", "*SoundCloudOAuthTest", "*SessionRenewalTest", "OAuthTokensTest", "ClearStreamFilesTest", "ThemePersistenceTest", "KittyThemeTest", "SetupOnboardingTest",
            "*WindowsProtectedPlaybackTest", "*WindowsProtectedMediaTest",
            "Issue93BugfixesTest.testWindowsUpdaterScriptConstruction*", "InstallerProcessTest", "*ChromeCdmArchiveTest", "KittyTuneProcessesTest", "*SidecarLockOrderTest",
            "*HlsOpeningTest", "*WindowsHeadphoneDetectionTest", "*LazyAudioEngineTest", "*LocalMediaScanIndexTest", "PerformanceSettingsTest", "GraphicsDevicesTest", "PerformanceGraphicsRenderTest",
            "*HistoryRequestsTest", "*LibraryPageGuardTest", "*SleepTimerTickTest", "*VolumeNormalizationTest",
            "*DownloadDaoDownloadedPlaylistsTest",
            "*SyncCallbackTest", "*PairAfterSignOutTest", "*PairedDevicesEndToEndTest", "*PlaylistSyncTest", "*RemotePlayNextTest", "*PlaybackProjectionTest", "*MenuQueueIndexTest", "*AutoplayStationTest", "*AutoplayQueueTest", "QueueAutoplaySectionTest", "ReleaseCardMenuTest"
        ).forEach(::includeTestsMatching)
    }
}

tasks.register<Zip>("zipWindowsPortable") {
    description = "Packages the native Windows app as a zip; no installer, no Java."
    group = "distribution"
    dependsOn("createGraalvmNativeDistributable", enableSegmentHeap)
    from(graalvmAppDirectory) { into("KittyTune") }
    destinationDirectory.set(layout.projectDirectory.dir("release"))
    archiveFileName.set("KittyTune-${project.version}-Windows-Portable-x64.zip")
    entryCompression = ZipEntryCompression.DEFLATED
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.register<JavaExec>("connectBenchmark") {
    description = "Reports Connect allocation and packet-size baselines without audio or user profiles."
    group = "verification"
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("ConnectBenchmark")
    systemProperty("java.awt.headless", "true")
}

tasks.register<JavaExec>("runTogetherInterop") {
    description = "Runs a Together MQTT peer with --args=\"host CODE\" or --args=\"listener CODE\"."
    group = "verification"
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.alananasss.kittytune.data.together.TogetherInteropKt")
    providers.gradleProperty("togetherTestBroker").orNull?.let {
        systemProperty("kittytune.together.testBroker", it)
    }
    doFirst {
        val profile = Files.createTempDirectory("kittytune-together-").toFile()
        environment("APPDATA", profile)
        environment("LOCALAPPDATA", profile)
    }
}

// GraalVM native image (see native/README.md): the application jar and its runtime classpath, not shrunk by
// ProGuard (native-image removes unused code itself, and ProGuard strips classes that libraries' own
// native-image configurations name), one absolute path per line.
tasks.register("writeNativeClasspath") {
    description = "Writes the unshrunk runtime classpath used to build the native image."
    group = "distribution"
    val appJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val runtime: FileCollection = configurations.getByName("runtimeClasspath")
    val out = layout.buildDirectory.file("native/classpath.txt")
    inputs.file(appJar)
    inputs.files(runtime)
    outputs.file(out)
    doLast {
        val entries = listOf(appJar.get().asFile) + runtime.files
        out.get().asFile.apply { parentFile.mkdirs(); writeText(entries.joinToString("\n") { it.absolutePath }) }
    }
}

// The classpath of `run`, one file, so the app can be started with a plain `java -cp @file` (tests, profiling).
tasks.register("writeRunClasspath") {
    description = "Writes the runtime classpath (classes + dependencies) to build/run-classpath.txt."
    dependsOn("classes")
    val cp: FileCollection = sourceSets.main.get().runtimeClasspath
    val out = layout.buildDirectory.file("run-classpath.txt")
    outputs.file(out)
    doLast { out.get().asFile.writeText(cp.files.joinToString(File.pathSeparator)) }
}
