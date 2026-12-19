package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A release page carries files for every platform. The updater may only hand the installer a URL
 * that belongs to this desktop, matches this release, and is a format this platform can run.
 */
class DesktopReleaseAssetsTest {

    private val fixture = """
        {
          "tag_name": "v1.3.0",
          "html_url": "https://github.com/vickyhubhai/Ariya/releases/tag/v1.3.0",
          "assets": [
            {"name":"Ariya-Eclipse-v1.3.0-Android-GMS-Universal.apk","browser_download_url":"https://example.invalid/android.apk","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-Android-TV-FOSS.apk","browser_download_url":"https://example.invalid/tv.apk","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-Windows-x64-Portable.zip","browser_download_url":"https://example.invalid/windows.zip","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-Windows-x64-Setup.exe","browser_download_url":"https://example.invalid/windows.exe","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-macOS-Universal.dmg","browser_download_url":"https://example.invalid/macos.dmg","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-macOS-arm64.zip","browser_download_url":"https://example.invalid/macos-arm64.zip","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-Linux-x64.AppImage","browser_download_url":"https://example.invalid/ariya.AppImage","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-Linux-x64.deb","browser_download_url":"https://example.invalid/ariya.deb","state":"uploaded"},
            {"name":"Ariya-Eclipse-v1.3.0-iOS.ipa","browser_download_url":"https://example.invalid/ariya.ipa","state":"uploaded"},
            {"name":"SHA256SUMS.txt","browser_download_url":"https://example.invalid/SHA256SUMS.txt","state":"uploaded"}
          ]
        }
    """.trimIndent()

    private fun assets() = DesktopReleaseAssets.parseAssets(DesktopReleaseAssets.parseRelease(fixture))

    private fun select(platform: DesktopReleaseAssets.Platform, architecture: DesktopReleaseAssets.Architecture, version: String = "1.3.0") =
        DesktopReleaseAssets.select(assets(), DesktopReleaseAssets.Target(platform, architecture), version)

    @Test
    fun `windows chooses the installer url from the release and ignores android`() {
        assertEquals("https://example.invalid/windows.exe", select(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64)?.downloadUrl)
    }

    @Test
    fun `windows falls back to the portable zip when no installer is uploaded`() {
        val withoutSetup = assets().filterNot { it.name.endsWith("Setup.exe") }
        val chosen = DesktopReleaseAssets.select(
            withoutSetup,
            DesktopReleaseAssets.Target(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64),
            "1.3.0",
        )
        assertEquals("https://example.invalid/windows.zip", chosen?.downloadUrl)
    }

    @Test
    fun `apple silicon prefers the universal disk image`() {
        assertEquals("https://example.invalid/macos.dmg", select(DesktopReleaseAssets.Platform.MACOS, DesktopReleaseAssets.Architecture.ARM64)?.downloadUrl)
    }

    @Test
    fun `intel mac prefers the universal disk image too`() {
        assertEquals("https://example.invalid/macos.dmg", select(DesktopReleaseAssets.Platform.MACOS, DesktopReleaseAssets.Architecture.X64)?.downloadUrl)
    }

    @Test
    fun `an intel mac never takes an arm64-only package`() {
        val armOnly = assets().filterNot { it.name.endsWith("Universal.dmg") }
        assertNull(
            DesktopReleaseAssets.select(
                armOnly,
                DesktopReleaseAssets.Target(DesktopReleaseAssets.Platform.MACOS, DesktopReleaseAssets.Architecture.X64),
                "1.3.0",
            ),
        )
    }

    @Test
    fun `linux chooses appimage before deb`() {
        assertEquals("https://example.invalid/ariya.AppImage", select(DesktopReleaseAssets.Platform.LINUX, DesktopReleaseAssets.Architecture.X64)?.downloadUrl)
    }

    @Test
    fun `linux arm64 does not take an x64 package`() {
        assertNull(select(DesktopReleaseAssets.Platform.LINUX, DesktopReleaseAssets.Architecture.ARM64))
    }

    @Test
    fun `a different release version cannot borrow an old asset`() {
        assertNull(select(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64, version = "1.4.0"))
    }

    @Test
    fun `a release carrying only android and ios files has no desktop download`() {
        val mobileOnly = assets().filter { it.name.contains("Android") || it.name.contains("iOS") }
        assertNull(
            DesktopReleaseAssets.select(
                mobileOnly,
                DesktopReleaseAssets.Target(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64),
                "1.3.0",
            ),
        )
    }

    @Test
    fun `an asset still uploading is never selected`() {
        val pending = assets().map {
            if (it.name.endsWith("Setup.exe")) it.copy(state = "starter") else it
        }
        val chosen = DesktopReleaseAssets.select(
            pending,
            DesktopReleaseAssets.Target(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64),
            "1.3.0",
        )
        assertEquals("https://example.invalid/windows.zip", chosen?.downloadUrl)
    }

    @Test
    fun `a non-https download url is refused`() {
        val insecure = assets().map {
            if (it.name.endsWith("Setup.exe")) it.copy(downloadUrl = "http://example.invalid/windows.exe") else it
        }
        val chosen = DesktopReleaseAssets.select(
            insecure,
            DesktopReleaseAssets.Target(DesktopReleaseAssets.Platform.WINDOWS, DesktopReleaseAssets.Architecture.X64),
            "1.3.0",
        )
        assertEquals("https://example.invalid/windows.zip", chosen?.downloadUrl)
    }

    @Test
    fun `a release without assets returns an empty list`() {
        val release = DesktopReleaseAssets.parseRelease("""{"tag_name":"v1.3.0"}""")
        assertEquals(emptyList(), DesktopReleaseAssets.parseAssets(release))
    }

    @Test
    fun `the checksum file comes from the same release`() {
        val release = DesktopReleaseAssets.parseRelease(fixture)
        assertEquals("https://example.invalid/SHA256SUMS.txt", DesktopReleaseAssets.checksumAsset(release)?.downloadUrl)
    }

    @Test
    fun `a checksum file that is still uploading is not trusted`() {
        val release = DesktopReleaseAssets.parseRelease(
            """
                {"assets":[
                  {"name":"SHA256SUMS.txt","browser_download_url":"https://example.invalid/SHA256SUMS.txt","state":"starter"}
                ]}
            """.trimIndent(),
        )
        assertNull(DesktopReleaseAssets.checksumAsset(release))
    }
}
