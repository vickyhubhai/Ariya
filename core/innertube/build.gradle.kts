import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

abstract class StripNewPipeUtilsTask : DefaultTask() {
    @get:InputFiles
    abstract val rawJars: ConfigurableFileCollection

    @get:OutputFile
    abstract val outputJar: RegularFileProperty

    @TaskAction
    fun strip() {
        val outFile = outputJar.get().asFile
        outFile.parentFile.mkdirs()
        ZipOutputStream(outFile.outputStream().buffered()).use { zout ->
            val seen = HashSet<String>()
            for (jar in rawJars.files) {
                ZipInputStream(jar.inputStream().buffered()).use { zin ->
                    var entry = zin.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        val isUpstreamUtils =
                            name == "org/schabi/newpipe/extractor/utils/Utils.class" ||
                                name.startsWith("org/schabi/newpipe/extractor/utils/Utils\$")
                        if (!isUpstreamUtils && seen.add(name)) {
                            zout.putNextEntry(ZipEntry(name))
                            if (!entry.isDirectory) {
                                zin.copyTo(zout)
                            }
                            zout.closeEntry()
                        }
                        entry = zin.nextEntry
                    }
                }
            }
        }
    }
}

val newPipeExtractorRaw =
    configurations.create("newPipeExtractorRaw") {
        isTransitive = false
        isCanBeConsumed = false
    }

dependencies {
    newPipeExtractorRaw(libs.newpipe.extractor)
}

val newPipeExtractorStripped =
    tasks.register<StripNewPipeUtilsTask>("stripNewPipeExtractorUtils") {
        rawJars.from(newPipeExtractorRaw)
        outputJar.set(layout.buildDirectory.file("stripped-libs/NewPipeExtractor-0.26.3-noutils.jar"))
    }

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.encoding)
    implementation(libs.brotli)
    implementation(files(newPipeExtractorStripped))
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    implementation(libs.jsoup)
    implementation("com.google.code.findbugs:jsr305:3.0.2")
    implementation("com.google.protobuf:protobuf-javalite:4.35.0")
    implementation(libs.rhino)
    implementation("org.mozilla:rhino-engine:1.8.1")
    implementation(project(":cipher-api"))
    implementation(project(":morideobfuscator"))
    implementation(libs.re2j)
    testImplementation(libs.junit)
}
