import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import org.gradle.api.tasks.bundling.Compression
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/** The Android app's versionName is the one version every platform ships. */
val versionNameFromApp = providers.fileContents(
    rootProject.layout.projectDirectory.file("app/build.gradle.kts"),
).asText.map { text ->
    Regex("""(?m)^\s*versionName\s*=\s*"([^"]+)"""")
        .find(text)
        ?.groupValues
        ?.get(1)
}

/** What the packages, the launcher and the settings footer all say. */
val appVersion: String = providers.gradleProperty("ariya.version").orNull
    ?.removePrefix("v")
    ?.takeIf { it.isNotBlank() }
    // The old property name is still accepted so existing build scripts keep their number.
    ?: providers.gradleProperty("bitchord.version").orNull
        ?.removePrefix("v")
        ?.takeIf { it.isNotBlank() }
    ?: versionNameFromApp.orNull
    ?: error("could not read versionName from app/build.gradle.kts")

/** The codename release.yml already puts in Android file names. */
val releaseCodename: String =
    providers.gradleProperty("ariya.codename").orNull?.takeIf { it.isNotBlank() }
        ?: providers.fileContents(
            rootProject.layout.projectDirectory.file(".github/workflows/release.yml"),
        ).asText.map { text ->
            Regex("""(?m)^\s*RELEASE_CODENAME:\s*([A-Za-z0-9]+)\s*$""")
                .find(text)
                ?.groupValues
                ?.get(1)
        }.orNull
        ?: "Eclipse"

/** Ariya-Eclipse-v1.3.0, the prefix every release file carries. */
val releaseStem = "Ariya-$releaseCodename-v$appVersion"

/** Which platform this build is *for*, which is the host unless told otherwise. */
val hostIsWindows = System.getProperty("os.name").contains("Windows", ignoreCase = true)
val hostIsLinux = System.getProperty("os.name").contains("Linux", ignoreCase = true)
val hostIsMac = System.getProperty("os.name").contains("Mac", ignoreCase = true)
// The old `bitchord.target` name is still accepted so existing build scripts keep their target.
val targetOs: String = (providers.gradleProperty("ariya.target").orNull
    ?: providers.gradleProperty("bitchord.target").orNull
    ?: when {
        hostIsWindows -> "windows"
        hostIsLinux -> "linux"
        hostIsMac -> "macos"
        else -> error("Ariya desktop supports Linux, Windows, and macOS only")
    }).lowercase()

val hostArch = System.getProperty("os.arch").lowercase()
val isArm64 = hostArch == "aarch64" || hostArch == "arm64"

// Explicit target architecture override (e.g. ARIYA_ARCH=aarch64 for ARM64 cross builds).
// Defaults to the host architecture. Used for native classifiers and package labels.
val targetArch: String =
    (providers.gradleProperty("ariya.arch").orNull
        ?: providers.gradleProperty("bitchord.arch").orNull
        ?: when {
            hostIsWindows -> if (isArm64) "arm64" else "x64"
            hostIsLinux -> if (isArm64) "arm64" else "x64"
            hostIsMac -> if (isArm64) "arm64" else "x64"
            else -> error("Ariya desktop supports Linux, Windows, and macOS only")
        }).lowercase()

// Windows installer metadata requires MAJOR.MINOR.BUILD. The public version may have two parts
// or a pre-release suffix, neither of which MSI accepts.
val nativePackageVersion = appVersion.substringBefore('-').split('.').let { parts ->
    require(parts.all { it.toIntOrNull() != null }) { "desktop version must be numeric: $appVersion" }
    (parts + listOf("0", "0")).take(3).joinToString(".")
}

val platformLabel = when (targetOs) {
    "windows" -> "Windows"
    "macos" -> "macOS"
    else -> "Linux"
}

// Windows and Linux native classifiers are x86_64 unless overridden; macOS has a separate arm64 build.
val architectureLabel = when (targetOs) {
    "macos" -> if (targetArch == "arm64") "arm64" else "x64"
    else -> if (targetArch == "arm64") "arm64" else "x64"
}

/** Every package this build should have produced, with the name the release script expects. */
val releaseStagingDir = layout.buildDirectory.dir("release-staging")

// FFmpeg decodes audio; see DesktopAudioDecoder.
val javacppVersion = "1.5.12"
val ffmpegVersion = "7.1.1-$javacppVersion"
val nativeClassifier = when (targetOs) {
    "windows" -> if (targetArch == "arm64") "windows-arm64" else "windows-x86_64"
    "linux" -> if (targetArch == "arm64") "linux-arm64" else "linux-x86_64"
    "macos" -> if (targetArch == "arm64") "macosx-arm64" else "macosx-x86_64"
    else -> error("Ariya desktop supports Linux, Windows, and macOS only")
}
private fun localProperty(name: String): String = rootProject.file("local.properties")
    .takeIf { it.isFile }
    ?.readLines()
    ?.firstOrNull { it.startsWith("$name=") }
    ?.substringAfter('=')
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv(name).orEmpty().trim()

val desktopModuleIndexUrl = localProperty("MODULE_INDEX_URL")

// Last.fm signs every request with these, so signing in from inside the app
// needs them at hand. Supplied locally and never committed, as on Android.
val listenTogetherServer = localProperty("LISTEN_TOGETHER_SERVER")
val lastfmApiKey = localProperty("LASTFM_API_KEY")
val lastfmSecret = localProperty("LASTFM_SECRET")

// Ariya's own Discord application, named in the developer portal. Never fall back to another
// project's id: Discord draws that application's name and icon on the presence card.
val discordApplicationId = localProperty("DISCORD_APPLICATION_ID")
    .takeIf { it.matches(Regex("""\d{17,20}""")) }

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    // Already on the classpath through the NewPipe extractor.
    implementation("org.jsoup:jsoup:1.22.2")
    implementation("com.google.zxing:core:3.5.3")

    implementation(project(":shared"))
    // Its own copy of the player and pages; the phone and TV keep :sharedUi.
    implementation(project(":ariya"))
    // BotGuard, for the PoTokens YouTube's web clients need: the phone runs it in an Android
    // WebView, the desktop in JavaFX's (WebKit). Per-platform jars carry the natives.
    val targetIsArm64 = targetArch == "arm64"
    val javafxClassifier = when (targetOs) {
        "windows" -> {
            if (targetIsArm64) {
                error("Windows ARM64 desktop builds are blocked: Compose Desktop Skiko/JavaFX/FFmpeg native artifacts are not published for windows-arm64 in this dependency graph. Do not bundle x64 natives as ARM64.")
            }
            "win"
        }
        "macos" -> if (targetIsArm64) "mac-aarch64" else "mac"
        else -> {
            if (targetIsArm64) "linux-aarch64" else "linux"
        }
    }
    listOf("base", "graphics", "controls", "media", "web").forEach { module ->
        implementation("org.openjfx:javafx-$module:21.0.11:$javafxClassifier")
    }

    // The shared player loads artwork through Coil, as the phone does.
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")

    // Decoding, resampling and demuxing for the audio engine.
    implementation("org.bytedeco:javacpp:$javacppVersion")
    implementation("org.bytedeco:javacpp:$javacppVersion:$nativeClassifier")
    implementation("org.bytedeco:ffmpeg:$ffmpegVersion")
    implementation("org.bytedeco:ffmpeg:$ffmpegVersion:$nativeClassifier")

    // The same backdrop blur the Android build uses for its floating bars.
    // On Windows, 1.7.2 keeps this Compose Desktop 1.10.3 app on the matching UI/text/animation
    // runtime. Preserve Linux's existing dependency graph exactly as it was.
    val desktopHazeVersion = if (targetOs == "windows") "1.7.2" else "1.7.3"
    implementation("dev.chrisbanes.haze:haze:$desktopHazeVersion")
    implementation("dev.chrisbanes.haze:haze-materials:$desktopHazeVersion")

    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.components.resources)
    implementation(compose.materialIconsExtended)
    // The Skiko runtime rides in on this, and Skiko is per-platform.
    implementation(
        when (targetOs) {
            "windows" -> compose.desktop.windows_x64
            "macos" -> if (targetIsArm64) compose.desktop.macos_arm64 else compose.desktop.macos_x64
            else -> if (targetIsArm64) compose.desktop.linux_arm64 else compose.desktop.linux_x64
        }
    )

    implementation("io.ktor:ktor-client-core:3.0.3")
    implementation("io.ktor:ktor-client-cio:3.0.3")
    implementation("io.ktor:ktor-client-content-negotiation:3.0.3")
    // Listen Together speaks over a WebSocket; the Discord gateway already uses the same engine.
    implementation("io.ktor:ktor-client-websockets:3.0.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.slf4j:slf4j-nop:2.0.16")

    // Browsers keep their cookies in SQLite, and importing a session from one is how this app signs
    // in — see DesktopBrowserCookies.
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")
    // Chromium protects its Windows master key with DPAPI. JNA's platform helpers let the app
    // unwrap that key in the same Windows user session without invoking a shell or exposing it.
    implementation("net.java.dev.jna:jna-platform:5.19.1")

    // Linux desktop media controls use the standard session-bus MPRIS interfaces.
    implementation("com.github.hypfvieh:dbus-java-core:5.2.0")
    implementation("com.github.hypfvieh:dbus-java-transport-junixsocket:5.2.0")

    // Same URL deobfuscation helper used by Android's StreamResolver.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")

    // JVM equivalent of Android's QuickJS module host.
    implementation("org.graalvm.polyglot:polyglot:24.1.2")
    implementation("org.graalvm.polyglot:js:24.1.2")
    implementation("org.graalvm.js:js-language:24.1.2")

    testImplementation(kotlin("test"))
}

tasks.withType<Test> {
    systemProperty("java.awt.headless", "true")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

/** Builds the Automix analyser from the same C++ the Android app compiles. */
// Per target, because both write the library under the same name and a Windows cross-build
// otherwise left a `.dll` where the next Linux run looked for its `.so`.
val analysisNativeDir = layout.buildDirectory.dir("native/$targetOs")

/** The tiny Windows frame bridge is independent of the optional analyser and SMTC libraries. */
val windowNativeDir = layout.buildDirectory.dir("native-window/$targetOs")

/**
 * Whether this build is producing the analyser for a platform that is not the one running the
 * build.
 */
val crossBuildingForWindows = targetOs == "windows" && !hostIsWindows

/**
 * An executable's absolute path, from the PATH this build was invoked with.
 *
 * Resolved here rather than left to the child process. Gradle runs external
 * commands from the daemon, whose own PATH is whatever it was started with, so
 * a daemon reused from a shell that had no cmake cannot find the one the
 * current shell does — it fails with a bare "No such file or directory" while
 * `cmake --version` works fine in the terminal beside it.
 */
/**
 * Whether a tool on the PATH can actually be started.
 *
 * A PATH entry can be a wrapper script whose own interpreter is gone; it is a file, it is
 * executable, and it fails only at exec time — which surfaces as a build failure rather than as the
 * missing-tool path this build already handles.
 */
fun runs(tool: File): Boolean = runCatching {
    val process = ProcessBuilder(tool.absolutePath, "--version")
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    if (!process.waitFor(10, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        false
    } else {
        process.exitValue() == 0
    }
}.getOrDefault(false)

fun findOnPath(tool: String, verify: Boolean = true): File? {
    // Windows keeps the extension on the file and off the command line, so a bare name matches
    // nothing on disk: PATHEXT is the list a shell would have tried.
    val names = if (!hostIsWindows) {
        listOf(tool)
    } else {
        val extensions = System.getenv("PATHEXT").orEmpty()
            .ifBlank { ".COM;.EXE;.BAT;.CMD" }
            .split(';')
            .filter(String::isNotBlank)
        listOf(tool) + extensions.map { tool + it.lowercase() }
    }
    return System.getenv("PATH").orEmpty()
        .split(File.pathSeparator)
        .filter(String::isNotBlank)
        .flatMap { directory -> names.map { File(directory, it) } }
        // A PATHEXT match is executable by definition, and Windows' own canExecute is unreliable.
        // `cl` is checked by presence because it has no `--version` to probe.
        .firstOrNull { it.isFile && (hostIsWindows || it.canExecute()) && (!verify || runs(it)) }
}

fun cmakeBinary(): String = findOnPath("cmake")?.absolutePath ?: "cmake"

val buildAnalysisNative by tasks.registering {
    val cmakeSource = project.file("native")
    val outputDir = analysisNativeDir.get().asFile
    val crossing = crossBuildingForWindows
    val toolchain = project.file("native/mingw-w64.cmake")
    val windowsTarget = targetOs == "windows"
    // Resolved now, not inside the closures below: a closure that called findOnPath() itself
    // would capture the build script. Null means "this machine cannot build it", which is the
    // skip path.
    val cmakeExe = findOnPath("cmake")?.absolutePath
    val msvc = findOnPath("cl", verify = false)
    val compilerExe = findOnPath(if (crossing) "x86_64-w64-mingw32-g++" else "g++")?.absolutePath
    val ninjaExe = findOnPath("ninja")?.absolutePath
    inputs.dir(project.file("native"))
    // The analyser's sources live with Android's, so a change there must rebuild this too.
    inputs.dir(project.file("../app/src/main/cpp/analyzer"))
    inputs.dir(project.file("../app/src/main/cpp/jni"))
    inputs.property("target", targetOs)
    outputs.dir(outputDir)
    onlyIf {
        cmakeExe != null &&
            (!windowsTarget || msvc != null || (compilerExe != null && ninjaExe != null))
    }
    doLast {
        val javaHome = System.getProperty("java.home")
        // Plain ProcessBuilder, not Gradle's `providers.exec`: a task action that reaches back
        // into the build script makes the task hold a reference to the script, which the
        // configuration cache this project runs with cannot serialise — the run then fails with
        // "Could not evaluate onlyIf predicate" before anything compiles.
        val run = { command: List<String> ->
            val process = ProcessBuilder(command)
                .also { it.environment()["JAVA_HOME"] = javaHome }
                .inheritIO()
                .start()
            val exit = process.waitFor()
            check(exit == 0) { "${command.first()} failed with exit code $exit" }
        }
        val cmake = requireNotNull(cmakeExe) { "cmake disappeared while building the analyser" }
        val configure = buildList {
            addAll(listOf(cmake, "-S", cmakeSource.absolutePath, "-B", outputDir.absolutePath))
            if (windowsTarget) {
                // Discard any generator cached by an earlier configure. MSVC uses the default
                // Visual Studio generator; MinGW gets Ninja and an explicit compiler.
                add("--fresh")
                if (msvc == null) {
                    addAll(
                        listOf(
                            "-G", "Ninja",
                            "-DCMAKE_MAKE_PROGRAM=${requireNotNull(ninjaExe)}",
                            "-DCMAKE_CXX_COMPILER=${requireNotNull(compilerExe)}",
                        ),
                    )
                } else {
                    addAll(listOf("-A", "x64"))
                }
            }
            add("-DCMAKE_BUILD_TYPE=Release")
            if (crossing) add("-DCMAKE_TOOLCHAIN_FILE=${toolchain.absolutePath}")
        }
        run(configure)
        run(listOf(cmake, "--build", outputDir.absolutePath, "--config", "Release", "-j", "4"))
        logger.lifecycle("analyser: built into ${outputDir.absolutePath}")
    }
}

/**
 * Builds the Win32/DWM frame bridge even when the much larger analyser build is skipped during a
 * desktop UI run. It is intentionally absent from Linux builds, whose window manager remains the
 * sole owner of decoration and behaviour.
 */
val buildWindowNative by tasks.registering {
    val cmakeSource = project.file("native/window")
    val outputDir = windowNativeDir.get().asFile
    val crossing = crossBuildingForWindows
    val toolchain = project.file("native/mingw-w64.cmake")
    val windowsTarget = targetOs == "windows"
    val cmakeExe = findOnPath("cmake")?.absolutePath
    val msvc = findOnPath("cl", verify = false)
    val compilerExe = findOnPath(if (crossing) "x86_64-w64-mingw32-g++" else "g++")?.absolutePath
    val ninjaExe = findOnPath("ninja")?.absolutePath
    inputs.dir(cmakeSource)
    inputs.property("target", targetOs)
    outputs.dir(outputDir)
    onlyIf { windowsTarget && cmakeExe != null && (msvc != null || (compilerExe != null && ninjaExe != null)) }
    doLast {
        val javaHome = System.getProperty("java.home")
        // See buildAnalysisNative: no build-script references from inside a task action.
        val run = { command: List<String> ->
            val process = ProcessBuilder(command)
                .also { it.environment()["JAVA_HOME"] = javaHome }
                .inheritIO()
                .start()
            val exit = process.waitFor()
            check(exit == 0) { "${command.first()} failed with exit code $exit" }
        }
        val cmake = requireNotNull(cmakeExe) { "cmake disappeared while building the Windows frame" }
        val configure = buildList {
            addAll(listOf(cmake, "-S", cmakeSource.absolutePath, "-B", outputDir.absolutePath, "--fresh"))
            if (msvc == null) {
                addAll(
                    listOf(
                        "-G", "Ninja",
                        "-DCMAKE_MAKE_PROGRAM=${requireNotNull(ninjaExe)}",
                        "-DCMAKE_CXX_COMPILER=${requireNotNull(compilerExe)}",
                    ),
                )
            } else {
                addAll(listOf("-A", "x64"))
            }
            add("-DCMAKE_BUILD_TYPE=Release")
            if (crossing) add("-DCMAKE_TOOLCHAIN_FILE=${toolchain.absolutePath}")
        }
        run(configure)
        run(listOf(cmake, "--build", outputDir.absolutePath, "--config", "Release", "-j", "4"))
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(buildAnalysisNative, buildWindowNative)
    from(analysisNativeDir) {
        include("*.so", "*.dll", "*.dylib")
        into("native")
    }
    from(windowNativeDir) {
        include("*.dll")
        into("native")
    }
}

// Kotlin 2.4 no longer contributes this JVM target's compiler output to Gradle's plain `jar`
// task in this project. Compose's dev runner and the portable launcher both use that jar, so add
// the output explicitly instead of producing a resources-only application archive.
tasks.named<Jar>("jar") {
    val kotlinClasses = tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileKotlin")
    dependsOn(kotlinClasses)
    from(kotlinClasses.flatMap { it.destinationDirectory })
}

val composeMainClass = "com.music.bitchord.desktop.MainKt"

// The window and dock artwork lives in src/main/composeResources. Named explicitly, as on
// :ariya, because the default package is derived from the root project's name - and this
// project is Ariya, while the sources still import the class by its original name.
compose.resources {
    publicResClass = true
    packageOfResClass = "bitchord.desktopapp.generated.resources"
    generateResClass = always
}

compose.desktop {
    application {
        javaHome = javaToolchains.launcherFor(java.toolchain).map {
            it.metadata.installationPath.asFile.absolutePath
        }.get()
        mainClass = composeMainClass
        jvmArgs("-Xmx512m")
        jvmArgs("-XX:+UseG1GC", "-XX:G1PeriodicGCInterval=20000", "-XX:G1PeriodicGCSystemLoadThreshold=0")
        jvmArgs("-Dariya.version=$appVersion")
        if (discordApplicationId != null) {
            jvmArgs("-Dariya.discord.applicationId=$discordApplicationId")
        }
        if (desktopModuleIndexUrl.isNotBlank()) {
            jvmArgs("-Dariya.module.index=$desktopModuleIndexUrl")
        }
        if (lastfmApiKey.isNotBlank() && lastfmSecret.isNotBlank()) {
            jvmArgs("-Dariya.lastfm.key=$lastfmApiKey", "-Dariya.lastfm.secret=$lastfmSecret")
        }
        if (listenTogetherServer.isNotBlank()) {
            jvmArgs("-Dariya.listentogether.server=$listenTogetherServer")
        }

        buildTypes.release.proguard {
            isEnabled.set(false)
            obfuscate.set(false)
            optimize.set(false)
            configurationFiles.from(project.file("packaging/proguard-rules.pro"))
        }

        nativeDistributions {
            targetFormats(
                TargetFormat.Dmg,
                TargetFormat.Pkg,
                TargetFormat.Exe,
                TargetFormat.Msi,
                TargetFormat.Deb,
                TargetFormat.Rpm,
            )
            packageName = "Ariya"
            packageVersion = nativePackageVersion
            description = "Ariya — music player for YouTube Music and local libraries"
            vendor = "TerrorBhai"
            copyright = "Copyright (C) 2026 TerrorBhai"

            modules(
                "java.base",
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.scripting",
                "java.sql",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.dynalink",
                // JavaFX WebEngine returns JavaScript objects through netscape.javascript.JSObject.
                // Without this module the slim production runtime crashes in twkExecuteScript,
                // while development runs work because the full JDK already contains it.
                "jdk.jsobject",
                "jdk.localedata",
                "jdk.security.auth",
                "jdk.unsupported",
                "jdk.zipfs",
            )

            macOS {
                iconFile.set(project.file("packaging/icons/AppIcon.icns"))
                bundleID = "com.vickyhubhai.ariya"
                appCategory = "public.app-category.music"
                dockName = "Ariya"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSRequiresAquaSystemAppearance</key>
                        <false/>
                    """.trimIndent()
                }
            }

            linux {
                iconFile.set(project.file("packaging/icons/AppIcon.png"))
                menuGroup = "Audio"
                appCategory = "AudioVideo;Audio;Player"
                debMaintainer = "TerrorBhai <vickyhubhai@users.noreply.github.com>"
                rpmLicenseType = "GPL-3.0"
            }

            windows {
                iconFile.set(project.file("packaging/icons/AppIcon.ico"))
                upgradeUuid = "8f3c1d24-6a2b-4f5e-9c17-2b8d54e0a913"
                menuGroup = "Ariya"
                shortcut = true
                dirChooser = false
                perUserInstall = true
            }
        }
    }

}

val stageWindowsSetup by tasks.registering {
    group = "distribution"
    description = "Stages the Windows installer under its release name."
    dependsOn(tasks.named("packageExe"))
    val sourceDir = layout.buildDirectory.dir("compose/binaries/main/exe")
    val destinationDir = releaseStagingDir
    val version = nativePackageVersion
    val targetName = "$releaseStem-Windows-x64-Setup.exe"
    doLast {
        val source = sourceDir.get().asFile
        val found = source.listFiles { file: File -> file.extension.equals("exe", true) }
            .orEmpty()
            .filter { it.isFile && it.name.contains(version) }
        check(found.size == 1) {
            "expected one $version .exe in $source, found ${found.size}: ${found.joinToString { it.name }}"
        }
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        found.single().copyTo(out, overwrite = true)
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageWindowsPortable by tasks.registering(Zip::class) {
    group = "distribution"
    description = "Zips the jpackage app image, which carries its own runtime."
    dependsOn(tasks.named("createDistributable"))
    from(layout.buildDirectory.dir("compose/binaries/main/app/Ariya"))
    archiveFileName.set("$releaseStem-Windows-x64-Portable.zip")
    destinationDirectory.set(releaseStagingDir)
}

val stageWindowsMsi by tasks.registering {
    group = "distribution"
    description = "Stages the Windows MSI installer under its release name."
    dependsOn(tasks.named("packageMsi"))
    val sourceDir = layout.buildDirectory.dir("compose/binaries/main/msi")
    val destinationDir = releaseStagingDir
    val version = nativePackageVersion
    val targetName = "$releaseStem-Windows-x64.msi"
    doLast {
        val source = sourceDir.get().asFile
        val found = source.listFiles { file: File -> file.extension.equals("msi", true) }
            .orEmpty()
            .filter { it.isFile && it.name.contains(version) }
        check(found.size == 1) {
            "expected one $version .msi in $source, found ${found.size}: ${found.joinToString { it.name }}"
        }
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        found.single().copyTo(out, overwrite = true)
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageMacosDmg by tasks.registering {
    group = "distribution"
    description = "Stages the macOS disk image under its release name."
    dependsOn(tasks.named("packageDmg"))
    val sourceDir = layout.buildDirectory.dir("compose/binaries/main/dmg")
    val destinationDir = releaseStagingDir
    val version = nativePackageVersion
    val targetName = "$releaseStem-macOS-$architectureLabel.dmg"
    doLast {
        val source = sourceDir.get().asFile
        val found = source.listFiles { file: File -> file.extension.equals("dmg", true) }
            .orEmpty()
            .filter { it.isFile && it.name.contains(version) }
        check(found.size == 1) {
            "expected one $version .dmg in $source, found ${found.size}: ${found.joinToString { it.name }}"
        }
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        found.single().copyTo(out, overwrite = true)
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageLinuxDeb by tasks.registering {
    group = "distribution"
    description = "Stages the Debian package under its release name."
    dependsOn(tasks.named("packageDeb"))
    val sourceDir = layout.buildDirectory.dir("compose/binaries/main/deb")
    val destinationDir = releaseStagingDir
    val version = nativePackageVersion
    val targetName = "$releaseStem-Linux-$architectureLabel.deb"
    doLast {
        val source = sourceDir.get().asFile
        val found = source.listFiles { file: File -> file.extension.equals("deb", true) }
            .orEmpty()
            .filter { it.isFile && it.name.contains(version) }
        check(found.size == 1) {
            "expected one $version .deb in $source, found ${found.size}: ${found.joinToString { it.name }}"
        }
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        found.single().copyTo(out, overwrite = true)
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageLinuxRpm by tasks.registering {
    group = "distribution"
    description = "Stages the RPM package under its release name."
    dependsOn(tasks.named("packageRpm"))
    val sourceDir = layout.buildDirectory.dir("compose/binaries/main/rpm")
    val destinationDir = releaseStagingDir
    val version = nativePackageVersion
    val targetName = "$releaseStem-Linux-$architectureLabel.rpm"
    doLast {
        val source = sourceDir.get().asFile
        val found = source.listFiles { file: File -> file.extension.equals("rpm", true) }
            .orEmpty()
            .filter { it.isFile && it.name.contains(version) }
        check(found.size == 1) {
            "expected one $version .rpm in $source, found ${found.size}: ${found.joinToString { it.name }}"
        }
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        found.single().copyTo(out, overwrite = true)
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageLinuxAppImage by tasks.registering {
    group = "distribution"
    description = "Stages the Linux AppImage using packaging/appimage.sh (skipped if appimagetool is missing)."
    dependsOn(tasks.named("createDistributable"))
    val destinationDir = releaseStagingDir
    val targetName = "$releaseStem-Linux-$architectureLabel.AppImage"
    val appImageTool = providers.gradleProperty("ariya.appimagetool").orNull
        ?: System.getenv("ARIYA_APPIMAGETOOL")
        ?: "appimagetool"
    // Resolve outside the task closures: configuration cache cannot serialize build-script calls.
    val appImageToolFile = if (targetOs == "linux") findOnPath(appImageTool, verify = false) else null
    val appImageAvailable = appImageToolFile != null
    val appImageCommand = appImageToolFile?.absolutePath ?: appImageTool
    val appDir = layout.buildDirectory.dir("compose/binaries/main/app/Ariya")
    val script = project.file("packaging/appimage.sh")
    onlyIf { appImageAvailable }
    doLast {
        val out = File(destinationDir.get().asFile.apply { mkdirs() }, targetName)
        val process = ProcessBuilder(
            "bash", script.absolutePath,
            appDir.get().asFile.absolutePath, out.absolutePath, appImageCommand
        ).inheritIO().start()
        val exit = process.waitFor()
        check(exit == 0) { "appimage.sh exited with code $exit" }
        logger.lifecycle("staged: ${out.absolutePath} (${out.length()} bytes)")
    }
}

val stageLinuxTarball by tasks.registering(Tar::class) {
    group = "distribution"
    description = "Tars the jpackage app image, which carries its own runtime."
    dependsOn(tasks.named("createDistributable"))
    from(layout.buildDirectory.dir("compose/binaries/main/app/Ariya")) {
        into("Ariya")
    }
    archiveFileName.set("$releaseStem-Linux-$architectureLabel.tar.gz")
    destinationDirectory.set(releaseStagingDir)
    compression = Compression.GZIP
    archiveExtension.set("tar.gz")
}

val stageRelease by tasks.registering {
    group = "distribution"
    description = "Builds this host's packages and stages the release-named files in desktop/build/release-staging."
    when (targetOs) {
        "windows" -> dependsOn(stageWindowsSetup, stageWindowsPortable, stageWindowsMsi)
        "macos" -> dependsOn(stageMacosDmg)
        else -> dependsOn(stageLinuxDeb, stageLinuxRpm, stageLinuxTarball, stageLinuxAppImage)
    }
    val staging = releaseStagingDir
    val prefix = "$releaseStem-"
    val nativeAnalysis = analysisNativeDir
    val nativeWindow = windowNativeDir
    val appImage = layout.buildDirectory.dir("compose/binaries/main/app/Ariya")
    val requireNative = providers.gradleProperty("ariya.requireNative").orNull?.toBoolean() ?: false
    val analysisName = when (targetOs) {
        "windows" -> "bitchord_analysis.dll"
        "macos" -> "libbitchord_analysis.dylib"
        else -> "libbitchord_analysis.so"
    }
    val windows = targetOs == "windows"
    doLast {
        val files = staging.get().asFile
            .listFiles { file: File -> file.isFile && file.name.startsWith(prefix) }
            .orEmpty()
        check(files.isNotEmpty()) { "stageRelease produced no $prefix files" }
        files.forEach { logger.lifecycle("release: ${it.name} (${it.length()} bytes)") }

        if (requireNative) {
            val required = buildList {
                add(File(nativeAnalysis.get().asFile, analysisName))
                if (windows) add(File(nativeWindow.get().asFile, "bitchord_window.dll"))
            }
            val missing = required.filterNot(File::isFile)
            check(missing.isEmpty()) {
                "stageRelease: native libraries missing: ${missing.joinToString { it.name }}"
            }
            val entries = buildList {
                add("native/$analysisName")
                if (windows) add("native/bitchord_window.dll")
            }
            val jars = when (targetOs) {
                "macos" -> File(appImage.get().asFile, "Ariya.app/Contents/app")
                else -> File(appImage.get().asFile, "app")
            }.listFiles { file: File -> file.extension.equals("jar", true) }
                .orEmpty()
            val unjarred = entries.filterNot { entry ->
                jars.any { jar -> ZipFile(jar).use { it.getEntry(entry) != null } }
            }
            check(unjarred.isEmpty()) {
                "stageRelease: the packaged jar is missing $unjarred"
            }
            logger.lifecycle("release: native libraries verified in the app image")
        }
    }
}

