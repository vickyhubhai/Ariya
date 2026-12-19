/*
 * The catalogue, lyrics, playback-rules and Discord code the desktop application runs on.
 *
 * On BitChord this module is a Kotlin Multiplatform module with an `androidTarget` and a `jvm`
 * target, because BitChord's phone app and its desktop app share it. Ariya's phone and TV build
 * their own code in :app, so here only the JVM target survives: the source sets keep their
 * original names and layout (`commonMain`, `jvmSharedMain`) so the files stay identical to the
 * upstream module and a future Android target is a build-file change rather than a move.
 */
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // No versions: the root build already puts these on the classpath (see build.gradle.kts).
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                // The network stack the lyrics providers and the YouTube Music client run on.
                api("io.ktor:ktor-client-core:3.5.2")
                api("io.ktor:ktor-client-okhttp:3.5.2")
                api("io.ktor:ktor-client-websockets:3.5.2")
                api("io.ktor:ktor-client-content-negotiation:3.5.2")
                api("io.ktor:ktor-serialization-kotlinx-json:3.5.2")
                api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                api("org.jsoup:jsoup:1.22.2")
                // YouTube stream resolution: InnerTubeX's client catalog and cipher tiers, NewPipe
                // as the fallback. NewPipe is compile-only because the applications ship their own.
                api("com.github.MetrolistGroup.innertubex:innertubex:v0.7.0")
                compileOnly("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")
            }
        }
        jvmMain.get().dependsOn(jvmSharedMain)

        commonMain.dependencies {
            // Models in this module intentionally have no platform or Compose dependency.
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation("com.squareup.okhttp3:mockwebserver:5.3.2")
        }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
}
