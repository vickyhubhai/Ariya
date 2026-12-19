package com.music.bitchord.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Release metadata decides whether there is an update at all. A higher Android-only tag, a
 * pre-release, or a release with no file this desktop can run must not produce a prompt.
 */
class DesktopUpdateCheckerTest {

    private fun release(
        tag: String,
        prerelease: Boolean = false,
        draft: Boolean = false,
        assets: String = ALL_DESKTOP_ASSETS,
        body: String = "Notes",
    ): JsonObject = Json.parseToJsonElement(
        """
        {
          "tag_name": "$tag",
          "html_url": "https://github.com/vickyhubhai/Ariya/releases/tag/$tag",
          "prerelease": $prerelease,
          "draft": $draft,
          "body": "$body",
          "assets": [$assets]
        }
        """.trimIndent(),
    ) as JsonObject

    @Test
    fun `a newer release with this desktop's asset is offered`() {
        val update = DesktopUpdateChecker.updateFromRelease(release("v1.4.0"))
        assertNotNull(update)
        assertEquals("1.4.0", update.version)
        assertTrue(update.assetName.startsWith("Ariya-Eclipse-v1.4.0-"))
        assertEquals("https://example.invalid/SHA256SUMS.txt", update.checksumUrl)
    }

    @Test
    fun `an Android-only release is not a desktop update`() {
        val update = DesktopUpdateChecker.updateFromRelease(
            release(
                "v1.4.0",
                assets = """
                    {"name":"Ariya-Eclipse-v1.4.0-Android-GMS-Universal.apk","browser_download_url":"https://example.invalid/app.apk","state":"uploaded"},
                    {"name":"Ariya-Eclipse-v1.4.0-Android-GMS.aab","browser_download_url":"https://example.invalid/app.aab","state":"uploaded"}
                """.trimIndent(),
            ),
        )
        assertNull(update)
    }

    @Test
    fun `the Android-only v1 is not treated as a desktop release`() {
        val update = DesktopUpdateChecker.updateFromRelease(
            release(
                "v1.3.0",
                assets = """
                    {"name":"Ariya-Eclipse-v1.3.0-Android-GMS-Universal.apk","browser_download_url":"https://example.invalid/app.apk","state":"uploaded"}
                """.trimIndent(),
            ),
        )
        assertNull(update)
    }

    @Test
    fun `a pre-release is ignored even when its version is higher`() {
        assertNull(DesktopUpdateChecker.updateFromRelease(release("v1.4.0", prerelease = true)))
    }

    @Test
    fun `a tag with a pre-release suffix is ignored even without the flag`() {
        assertNull(DesktopUpdateChecker.updateFromRelease(release("v1.4.0-beta1")))
    }

    @Test
    fun `a draft is ignored`() {
        assertNull(DesktopUpdateChecker.updateFromRelease(release("v1.4.0", draft = true)))
    }

    @Test
    fun `the version already running is not an update`() {
        assertNull(DesktopUpdateChecker.updateFromRelease(release("v${DesktopUpdateChecker.currentVersion}")))
    }

    @Test
    fun `an older release is not an update`() {
        assertNull(DesktopUpdateChecker.updateFromRelease(release("v0.9.0")))
    }

    @Test
    fun `a release without a checksum still reports the desktop asset`() {
        val update = DesktopUpdateChecker.updateFromRelease(
            release(
                "v1.4.0",
                assets = """
                    {"name":"Ariya-Eclipse-v1.4.0-Windows-x64-Setup.exe","browser_download_url":"https://example.invalid/windows.exe","state":"uploaded"},
                    {"name":"Ariya-Eclipse-v1.4.0-macOS-arm64.dmg","browser_download_url":"https://example.invalid/macos-arm64.dmg","state":"uploaded"},
                    {"name":"Ariya-Eclipse-v1.4.0-Linux-x64.deb","browser_download_url":"https://example.invalid/linux.deb","state":"uploaded"}
                """.trimIndent(),
            ),
        )
        assertNotNull(update)
        assertNull(update.checksumUrl)
    }

    @Test
    fun `release notes are carried into the prompt`() {
        val update = DesktopUpdateChecker.updateFromRelease(release("v1.4.0", body = "Fixed things"))
        assertEquals("Fixed things", update?.notes)
    }

    @Test
    fun `version comparison counts the numeric parts`() {
        assertTrue(DesktopUpdateChecker.isNewer("1.4.0", "1.3.0"))
        assertTrue(DesktopUpdateChecker.isNewer("1.4.1", "1.4.0"))
        assertTrue(DesktopUpdateChecker.isNewer("2.0", "1.9.9"))
        assertTrue(DesktopUpdateChecker.isNewer("1.4.0", "1.4.0-beta1"))
    }

    @Test
    fun `a pre-release is older than the release it leads to`() {
        assertEquals(false, DesktopUpdateChecker.isNewer("1.4.0-beta1", "1.4.0"))
        assertEquals(false, DesktopUpdateChecker.isNewer("1.4.0", "1.4.0"))
    }

    private companion object {
        const val ALL_DESKTOP_ASSETS = """
            {"name":"Ariya-Eclipse-v1.4.0-Windows-x64-Setup.exe","browser_download_url":"https://example.invalid/windows.exe","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.4.0-Windows-x64-Portable.zip","browser_download_url":"https://example.invalid/windows.zip","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.4.0-macOS-arm64.dmg","browser_download_url":"https://example.invalid/macos-arm64.dmg","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.4.0-macOS-x64.dmg","browser_download_url":"https://example.invalid/macos-x64.dmg","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.4.0-Linux-x64.deb","browser_download_url":"https://example.invalid/linux.deb","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.4.0-Linux-x64.tar.gz","browser_download_url":"https://example.invalid/linux.tar.gz","state":"uploaded"},
            {"name":"SHA256SUMS.txt","browser_download_url":"https://example.invalid/SHA256SUMS.txt","state":"uploaded"}
        """
    }
}
