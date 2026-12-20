import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries.android)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val discordApplicationId =
    (
        localProperties.getProperty("DISCORD_CLIENT_ID")
            ?: localProperties.getProperty("DISCORD_APPLICATION_ID")
            ?: System.getenv("DISCORD_CLIENT_ID")
            ?: System.getenv("DISCORD_APPLICATION_ID")
            ?: "1457236899344416851"
        ).trim()
val discordApplicationIdLong = discordApplicationId.toLongOrNull() ?: 1457236899344416851L
val discordRedirectScheme = "discord-$discordApplicationId"
val remoteConfigOrigin =
    localProperties.getProperty("REMOTE_CONFIG_ORIGIN")
        ?: System.getenv("REMOTE_CONFIG_ORIGIN")
        ?: ""
val remoteConfigPublicKey =
    localProperties.getProperty("REMOTE_CONFIG_PUBLIC_KEY")
        ?: System.getenv("REMOTE_CONFIG_PUBLIC_KEY")
        ?: ""
val remoteUsageConfig =
    localProperties.getProperty("REMOTE_USAGE_CONFIG")
        ?: System.getenv("REMOTE_USAGE_CONFIG")
        ?: ""
val releaseKeystoreFile =
    System.getenv("ARIYA_KEYSTORE")?.takeIf { it.isNotBlank() }?.let { file(it) }
        ?: rootProject.file("app/keystore/release.keystore")
val releaseStorePassword =
    localProperties.getProperty("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("ARIYA_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias =
    localProperties.getProperty("ALIAS")?.takeIf { it.isNotBlank() }
        ?: System.getenv("ARIYA_KEY_ALIAS")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
        ?: System.getenv("ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword =
    localProperties.getProperty("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("ARIYA_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }

val hasReleaseSigningConfig =
    releaseKeystoreFile.isFile &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null

val requireReleaseSigning = project.findProperty("requireReleaseSigning") == "true" ||
        System.getenv("REQUIRE_RELEASE_SIGNING") == "true"

if (requireReleaseSigning && !hasReleaseSigningConfig) {
    val missing = mutableListOf<String>()
    if (!releaseKeystoreFile.isFile) missing += "release keystore file ($releaseKeystoreFile)"
    if (releaseStorePassword == null) missing += "STORE_PASSWORD (in local.properties or environment variable)"
    if (releaseKeyAlias == null) missing += "ALIAS (in local.properties or environment variable)"
    if (releaseKeyPassword == null) missing += "KEY_PASSWORD (in local.properties or environment variable)"
    throw GradleException(
        "Production release signing credentials are missing. Set the following in local.properties or environment variables: ${missing.joinToString(", ")}"
    )
}

android {
    namespace = "com.ariya.music"
    compileSdk = 37
    ndkVersion = "28.2.13676358"

    defaultConfig {
    applicationId = "com.ariya.music"
        minSdk = 26
        targetSdk = 37
        versionCode = 22
        versionName = "2.0.0"

        manifestPlaceholders["appName"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        val lastfmApiKey =
            localProperties.getProperty("LASTFM_API_KEY")
                ?: System.getenv("LASTFM_API_KEY")
                ?: ""
        val lastfmSecret =
            localProperties.getProperty("LASTFM_SECRET")
                ?: System.getenv("LASTFM_SECRET")
                ?: ""
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastfmApiKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastfmSecret\"")

        val togetherBearerToken =
            localProperties.getProperty("TOGETHER_BEARER_TOKEN")
                ?: System.getenv("TOGETHER_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "TOGETHER_BEARER_TOKEN", "\"$togetherBearerToken\"")

        val canvasBearerToken =
            localProperties.getProperty("CANVAS_BEARER_TOKEN")
                ?: System.getenv("CANVAS_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "CANVAS_BEARER_TOKEN", "\"$canvasBearerToken\"")

        val canvasTidalToken =
            localProperties.getProperty("CANVAS_TIDAL_TOKEN")
                ?: System.getenv("CANVAS_TIDAL_TOKEN")
                ?: ""
        buildConfigField("String", "CANVAS_TIDAL_TOKEN", "\"$canvasTidalToken\"")

        val extractorBearer =
            localProperties.getProperty("EXTRACTOR_BEARER")
                ?: System.getenv("EXTRACTOR_BEARER")
                ?: ""
        buildConfigField("String", "EXTRACTOR_BEARER", "\"$extractorBearer\"")

        buildConfigField("String", "DISTRIBUTION", "\"gms\"")
        buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
        buildConfigField("String", "REMOTE_CONFIG_ORIGIN", "\"$remoteConfigOrigin\"")
        buildConfigField("String", "REMOTE_CONFIG_PUBLIC_KEY", "\"$remoteConfigPublicKey\"")
        buildConfigField("String", "REMOTE_USAGE_CONFIG", "\"$remoteUsageConfig\"")

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                cppFlags += "-Wl,-z,max-page-size=16384"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    flavorDimensions += listOf("distribution", "device", "abi")
    productFlavors {
        create("gms") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("String", "DISTRIBUTION", "\"gms\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "false")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"foss\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("mobile") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"mobile\"")
        }
        create("tv") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"tv\"")
        }
        create("universal") {
            dimension = "abi"
            ndk {
                abiFilters.clear()
                abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            }
            buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        }
        create("arm64") {
            dimension = "abi"
            ndk {
                abiFilters.clear()
                abiFilters += "arm64-v8a"
            }
            buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
        }
        create("armeabi") {
            dimension = "abi"
            ndk {
                abiFilters.clear()
                abiFilters += "armeabi-v7a"
            }
            buildConfigField("String", "ARCHITECTURE", "\"armeabi\"")
        }
        create("x86") {
            dimension = "abi"
            ndk {
                abiFilters.clear()
                abiFilters += "x86"
            }
            buildConfigField("String", "ARCHITECTURE", "\"x86\"")
        }
        create("x86_64") {
            dimension = "abi"
            ndk {
                abiFilters.clear()
                abiFilters += "x86_64"
            }
            buildConfigField("String", "ARCHITECTURE", "\"x86_64\"")
        }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigningConfig) {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            manifestPlaceholders["appName"] = "@string/app_name"

            // Never silently produce a debug-signed production release
            signingConfig = if (hasReleaseSigningConfig) {
                signingConfigs.getByName("release")
            } else {
                null
            }

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        create("profile") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
        }

        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so"
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }
}

base {
    archivesName.set("Ariya")
}

kotlin {
    jvmToolchain(21)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
implementation(libs.androidx.foundation.layout)
    implementation(libs.animation.core)
    implementation(libs.foundation.layout)
    //    implementation(libs.app.update.ktx)
    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.core.splashscreen)
    implementation(libs.navigation)
    implementation(libs.hilt.navigation)
    implementation(libs.datastore)
    implementation(libs.work.runtime)
    implementation("androidx.browser:browser:1.10.0")

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    compileOnly("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.material3)
    implementation(libs.palette)
implementation(libs.materialkolor)
    implementation(libs.androidsvg)
    implementation("com.google.zxing:core:3.5.3")
    implementation(libs.aboutlibraries.core)
    implementation(libs.markwon.core)
    implementation(libs.markwon.ext.strikethrough)
    implementation(libs.markwon.ext.tables)
    implementation(libs.markwon.ext.tasklist)
    implementation(libs.markwon.html)
    implementation(libs.markwon.image)
    implementation(libs.markwon.linkify)
    implementation(libs.markwon.simple.ext)

    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)

    implementation(libs.shimmer)
    implementation(libs.lottie.compose)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.graphics.shapes)

    implementation(libs.google.material)

    // Glance Widget support
    implementation("androidx.glance:glance:1.1.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    implementation(libs.media3)
    implementation("androidx.media3:media3-exoplayer-hls:${libs.versions.media3.get()}")
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation("androidx.media3:media3-ui:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-ui-compose:${libs.versions.media3.get()}")
    add("gmsImplementation", libs.media3.cast)
    add("gmsImplementation", libs.mediarouter)
    add("gmsImplementation", libs.play.app.update)
    implementation(libs.squigglyslider)

    implementation(libs.room.runtime)
    implementation(libs.kuromoji.ipadic)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.apache.lang3)

    implementation(libs.hilt)
    implementation(libs.re2j)
    annotationProcessor(libs.kotlin.metadata.jvm)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

    implementation(project(":designsystem"))
    implementation(project(":database"))
    implementation(project(":core"))
    implementation(project(":core:audio-dsp"))
    implementation(project(":flaccore"))
    implementation(project(":lyrics:kugou"))
    implementation(project(":lyrics:lrclib"))
    implementation(project(":lyrics:simpmusic"))
    implementation(project(":lyrics:betterlyrics"))
    implementation(project(":lyrics:unison"))
    implementation(project(":lyrics:youlyplus"))
    implementation(project(":lyrics:lrc-red"))
    implementation(project(":lyrics:genius"))
    implementation(project(":jiosaavn"))
    implementation(project(":lyrics:bini"))
    implementation(project(":lyrics:megalobiz"))
    implementation(project(":lyrics:paxsenix"))
    implementation(project(":lastfm"))
    implementation(project(":canvas"))
    implementation(project(":shazamkit"))
    implementation(project(":spotifycore"))
    implementation(project(":moriextractor"))
    implementation(project(":morideobfuscator"))
    implementation(project(":morideobfuscator-quickjs"))
    implementation(project(":cipher-api"))
    implementation(project(":addons"))

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.content.negotiation)

    coreLibraryDesugaring(libs.desugaring)

    implementation(libs.timber)
    testImplementation(libs.junit)
    testImplementation(libs.turbine)
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
    implementation("androidx.lifecycle:lifecycle-process:2.11.0")
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0-rc01")
    implementation(libs.webkit)
    implementation("org.json:json:20240303")
    implementation(libs.kopus)
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val capitalizedVariantName =
            variant.name.replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase() else character.toString()
            }
        val generateIconPack =
            tasks.register<GenerateIconPackTask>("generate${capitalizedVariantName}IconPack") {
                metadataFile.set(rootProject.layout.projectDirectory.file("IconPack/metadata.json"))
                svgDirectory.set(rootProject.layout.projectDirectory.dir("IconPack/svg"))
                applicationId.set(variant.applicationId)
                targetActivityClassName.set("moe.rukamori.archivetune.MainActivity")
                resourceOutputDirectory.set(
                    layout.buildDirectory.dir("generated/iconPack/${variant.name}/res"),
                )
                assetOutputDirectory.set(
                    layout.buildDirectory.dir("generated/iconPack/${variant.name}/assets"),
                )
                manifestOutputFile.set(
                    layout.buildDirectory.file(
                        "generated/iconPack/${variant.name}/AndroidManifest.xml",
                    ),
                )
            }

        variant.sources.res?.addGeneratedSourceDirectory(
            generateIconPack,
            GenerateIconPackTask::resourceOutputDirectory,
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            generateIconPack,
            GenerateIconPackTask::assetOutputDirectory,
        )
        variant.sources.manifests.addGeneratedManifestFile(
            generateIconPack,
            GenerateIconPackTask::manifestOutputFile,
        )
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val variantName = variant.name
        val capitalizedVariantName =
            variantName.replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase() else character.toString()
            }
        val flavors = variant.productFlavors.toMap()
        val distRaw = flavors["distribution"] ?: "gms"
        val deviceRaw = flavors["device"] ?: "mobile"
        val abiRaw = flavors["abi"] ?: "universal"

        val distribution = distRaw.uppercase()
        val device = when (deviceRaw) { "tv" -> "TV"; else -> deviceRaw.replaceFirstChar { it.uppercase() } }
        val abi = abiRaw.replaceFirstChar { it.uppercase() }

        val flavorPart = "$distRaw${deviceRaw.replaceFirstChar { it.uppercase() }}${abiRaw.replaceFirstChar { it.uppercase() }}"
        val buildType = variant.buildType ?: "release"

        val apkName = when (buildType) {
            "release" -> "Ariya-$distribution-$device-$abi.apk"
            "debug" -> "Ariya-debug.apk"
            else -> "Ariya-$distribution-$device-$abi-${buildType.replaceFirstChar { it.uppercase() }}.apk"
        }

        variant.outputs.forEach { output ->
            output.outputFileName.set(apkName)
        }

        // AGP always writes the raw APK under outputs/apk/<flavor>/<buildType>/.
        // Flatten it into outputs/apk/<flavor>/ so each flavor has exactly one
        // predictable folder, then drop the nested build-type copy.
        val canonicalDir = layout.buildDirectory.dir("outputs/apk/$flavorPart")
        val collectApk =
            tasks.register<Copy>("collect${capitalizedVariantName}Apk") {
                from(variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)) {
                    include("*.apk")
                }
                into(canonicalDir)
                rename { apkName }
                doLast {
                    val nestedDir = canonicalDir.get().asFile.resolve(buildType)
                    if (nestedDir.isDirectory) {
                        nestedDir.walkTopDown()
                            .filter { it.isFile && it.extension == "apk" }
                            .forEach { it.delete() }
                    }
                }
            }
        tasks.matching { it.name == "assemble$capitalizedVariantName" }.configureEach {
            finalizedBy(collectApk)
        }

        // AGP's listing redirect task consumes collectApk's output; declare the dependency
        tasks.matching { it.name == "create${capitalizedVariantName}ApkListingFileRedirect" }.configureEach {
            dependsOn(collectApk)
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn"
        )
        // Suppress warnings
//        suppressWarnings.set(true)
    }
}

configurations.configureEach {
    resolutionStrategy.force(
        "androidx.compose.runtime:runtime:${libs.versions.compose.get()}",
        "androidx.compose.foundation:foundation:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-util:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-tooling:${libs.versions.compose.get()}",
        "androidx.compose.animation:animation-graphics:${libs.versions.compose.get()}",
        "org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlinMetadata.get()}",
    )
}
