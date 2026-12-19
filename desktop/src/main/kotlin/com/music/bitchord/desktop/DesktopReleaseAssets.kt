package com.music.bitchord.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Chooses the one file on a GitHub release page that this build can actually run.
 *
 * A release also carries Android APKs and iOS packages. Matching on a shared suffix such as
 * `.zip` would offer those to a desktop update, so every rule names the platform, architecture
 * and format together, and the version of the release being read. The URL comes from the asset
 * itself; no filename is ever constructed and requested.
 */
internal object DesktopReleaseAssets {

    enum class Platform { WINDOWS, MACOS, LINUX }

    enum class Architecture { X64, ARM64 }

    data class Asset(
        val name: String,
        val downloadUrl: String,
        val state: String? = "uploaded",
    )

    data class Target(
        val platform: Platform,
        val architecture: Architecture,
    )

    /** The desktop this JVM is running on, or null on a platform Ariya does not package. */
    fun currentTarget(): Target? {
        val architecture = if (DesktopPlatform.isArm64) Architecture.ARM64 else Architecture.X64
        return when {
            DesktopPlatform.isWindows -> Target(Platform.WINDOWS, architecture)
            DesktopPlatform.isMac -> Target(Platform.MACOS, architecture)
            DesktopPlatform.isLinux -> Target(Platform.LINUX, architecture)
            else -> null
        }
    }

    /** The release assets as the GitHub API spells them, or an empty list for a malformed body. */
    fun parseAssets(release: JsonObject): List<Asset> =
        release["assets"]?.jsonArray.orEmpty().mapNotNull { element ->
            val asset = element as? JsonObject ?: return@mapNotNull null
            val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (name.isBlank() || url.isBlank()) return@mapNotNull null
            Asset(
                name = name,
                downloadUrl = url,
                state = asset["state"]?.jsonPrimitive?.contentOrNull,
            )
        }

    fun parseRelease(json: String): JsonObject =
        Json.parseToJsonElement(json) as? JsonObject
            ?: throw IllegalArgumentException("release body is not a JSON object")

    /**
     * The checksum file the release itself published. A checksum fetched from anywhere else is
     * not evidence about these bytes, so the name and upload state are both required.
     */
    fun checksumAsset(release: JsonObject): Asset? =
        parseAssets(release).firstOrNull { asset ->
            asset.name.equals(CHECKSUM_NAME, ignoreCase = true) &&
                (asset.state == null || asset.state == "uploaded") &&
                asset.downloadUrl.startsWith("https://")
        }

    /**
     * The best asset for [target] at [version], or null when the release has none. A null result
     * is meaningful: callers open the release page instead of sending the user to a guessed file.
     */
    fun select(
        assets: List<Asset>,
        target: Target,
        version: String,
    ): Asset? {
        val normalizedVersion = version.removePrefix("v")
        if (normalizedVersion.isBlank()) return null
        val candidates = rules(target, normalizedVersion)
        return candidates.firstNotNullOfOrNull { rule ->
            assets.firstOrNull { asset ->
                (asset.state == null || asset.state == "uploaded") &&
                    asset.downloadUrl.startsWith("https://") &&
                    rule.pattern.matches(asset.name)
            }
        }
    }

    private const val CHECKSUM_NAME = "SHA256SUMS.txt"

    private data class Rule(val pattern: Regex, val preference: Int)

    private fun rules(target: Target, version: String): List<Rule> {
        // `Ariya-Eclipse-v1.3.0-...` and `Ariya-v1.3.0-...` are both valid; the codename is one
        // segment and the version starts with a v, so a missing codename cannot be mistaken for it.
        val prefix = """^Ariya-(?:[A-Za-z0-9]+-)?v?""" + Regex.escape(version) + "-"
        fun rule(token: String, preference: Int) =
            Rule(Regex(prefix + Regex.escape(token) + "$", RegexOption.IGNORE_CASE), preference)

        val filenames = when (target.platform) {
            Platform.WINDOWS -> listOf(
                rule("Windows-x64-Setup.exe", 0),
                rule("Windows-x64-Portable.zip", 1),
            )

            Platform.MACOS -> {
                // Apple Silicon runs an x64 build under Rosetta; an Intel Mac cannot run arm64.
                val archs = when (target.architecture) {
                    Architecture.ARM64 -> listOf("Universal", "arm64", "x64")
                    Architecture.X64 -> listOf("Universal", "x64")
                }
                archs.flatMapIndexed { index, arch ->
                    listOf(
                        rule("macOS-$arch.dmg", index * 2),
                        rule("macOS-$arch.zip", index * 2 + 1),
                    )
                }
            }

            // Ariya publishes Linux x64 only; an x64 package is not runnable on arm64.
            Platform.LINUX -> if (target.architecture != Architecture.X64) {
                emptyList()
            } else {
                listOf(
                    rule("Linux-x64.AppImage", 0),
                    rule("Linux-x64.deb", 1),
                    rule("Linux-x64.tar.gz", 2),
                )
            }
        }
        return filenames.sortedBy(Rule::preference)
    }
}
