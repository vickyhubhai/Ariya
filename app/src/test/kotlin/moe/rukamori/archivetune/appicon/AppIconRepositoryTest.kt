/*
 * Ariya (2026) | Unit tests for AppIconRepository
 */

package moe.rukamori.archivetune.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.AssetManager
import android.content.res.Resources
import com.ariya.music.R
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class AppIconRepositoryTest {
    private val catalogJson =
        """
        [
          {
            "id": "ariya_amethyst",
            "name": "Ariya Amethyst",
            "author": "Ariya",
            "link": "",
            "githubAuthorUrl": "",
            "source": "ariya_amethyst.svg",
            "drawableResourceName": "icon_pack_694140ce6bdcf9ab25096b0d",
            "aliasClassName": "com.ariya.music.launcher.IconAlias694140ce6bdcf9ab25096b0d"
          }
        ]
        """.trimIndent()

    @Test
    fun `loadCatalog returns default and generated icons with matching resource IDs`() =
        runBlocking {
            val packageManager = mockk<PackageManager>(relaxed = true)
            val assets = mockk<AssetManager>()
            val resources = mockk<Resources>(relaxed = true)
            val context = mockk<Context>(relaxed = true)

            every { context.packageManager } returns packageManager
            every { context.packageName } returns "com.ariya.music"
            every { context.assets } returns assets
            every { context.resources } returns resources
            every { assets.open("icon_pack/catalog.json") } returns ByteArrayInputStream(catalogJson.toByteArray())
            every {
                resources.getIdentifier("icon_pack_694140ce6bdcf9ab25096b0d", "drawable", "com.ariya.music")
            } returns 4242
            every { packageManager.getComponentEnabledSetting(any<ComponentName>()) } returns
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT

            val repository = AppIconRepository(context)
            val catalog = repository.loadCatalog()

            assertEquals("default", catalog.selectedIconId)
            assertEquals(2, catalog.icons.size)
            assertTrue(catalog.icons[0].isDefault)
            assertEquals(R.drawable.ariya_logo, catalog.icons[0].previewDrawableResId)
            assertEquals("ariya_amethyst", catalog.icons[1].id)
            assertEquals(4242, catalog.icons[1].previewDrawableResId)
        }

    @Test
    fun `loadCatalog still returns catalog when launcher reconciliation throws`() =
        runBlocking {
            val packageManager = mockk<PackageManager>(relaxed = true)
            val assets = mockk<AssetManager>()
            val resources = mockk<Resources>(relaxed = true)
            val context = mockk<Context>(relaxed = true)

            every { context.packageManager } returns packageManager
            every { context.packageName } returns "com.ariya.music"
            every { context.assets } returns assets
            every { context.resources } returns resources
            every { assets.open("icon_pack/catalog.json") } returns ByteArrayInputStream(catalogJson.toByteArray())
            every {
                resources.getIdentifier("icon_pack_694140ce6bdcf9ab25096b0d", "drawable", "com.ariya.music")
            } returns 4242
            every { packageManager.getComponentEnabledSetting(any<ComponentName>()) } returns
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            every { packageManager.setComponentEnabledSettings(any()) } throws SecurityException("not allowed")

            val repository = AppIconRepository(context)
            val catalog = repository.loadCatalog()

            assertEquals("default", catalog.selectedIconId)
            assertEquals(2, catalog.icons.size)
            verify(atLeast = 1) { packageManager.getComponentEnabledSetting(any()) }
        }

    @Test
    fun `loadCatalog skips missing drawable assets and undeclared manifest aliases safely`() =
        runBlocking {
            val mixedJson =
                """
                [
                  {
                    "id": "missing_drawable",
                    "name": "Missing Drawable",
                    "author": "Ariya",
                    "source": "missing.svg",
                    "drawableResourceName": "icon_pack_missing",
                    "aliasClassName": "com.ariya.music.launcher.IconAliasMissing"
                  },
                  {
                    "id": "undeclared_alias",
                    "name": "Undeclared Alias",
                    "author": "Ariya",
                    "source": "undeclared.svg",
                    "drawableResourceName": "icon_pack_undeclared",
                    "aliasClassName": "com.ariya.music.launcher.IconAliasUndeclared"
                  },
                  {
                    "id": "ariya_amethyst",
                    "name": "Ariya Amethyst",
                    "author": "Ariya",
                    "source": "ariya_amethyst.svg",
                    "drawableResourceName": "icon_pack_694140ce6bdcf9ab25096b0d",
                    "aliasClassName": "com.ariya.music.launcher.IconAlias694140ce6bdcf9ab25096b0d"
                  }
                ]
                """.trimIndent()
            val packageManager = mockk<PackageManager>(relaxed = true)
            val assets = mockk<AssetManager>()
            val resources = mockk<Resources>(relaxed = true)
            val context = mockk<Context>(relaxed = true)

            every { context.packageManager } returns packageManager
            every { context.packageName } returns "com.ariya.music"
            every { context.assets } returns assets
            every { context.resources } returns resources
            every { assets.open("icon_pack/catalog.json") } returns ByteArrayInputStream(mixedJson.toByteArray())
            every { resources.getIdentifier("icon_pack_missing", "drawable", "com.ariya.music") } returns 0
            every { resources.getIdentifier("icon_pack_undeclared", "drawable", "com.ariya.music") } returns 5151
            every {
                resources.getIdentifier("icon_pack_694140ce6bdcf9ab25096b0d", "drawable", "com.ariya.music")
            } returns 4242
            @Suppress("DEPRECATION")
            every {
                packageManager.getActivityInfo(any(), PackageManager.MATCH_DISABLED_COMPONENTS)
            } throws PackageManager.NameNotFoundException("Not in manifest") andThen ActivityInfo() andThen ActivityInfo()
            every { packageManager.getComponentEnabledSetting(any<ComponentName>()) } returns
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT

            val catalog = AppIconRepository(context).loadCatalog()

            assertEquals(listOf("default", "ariya_amethyst"), catalog.icons.map { it.id })
            assertEquals("default", catalog.selectedIconId)
        }

    @Test
    fun `reconcileOnStartup recovers cleanly from corrupt catalog and orphaned enabled alias`() =
        runBlocking {
            val packageManager = mockk<PackageManager>(relaxed = true)
            val assets = mockk<AssetManager>()
            val resources = mockk<Resources>(relaxed = true)
            val context = mockk<Context>(relaxed = true)
            val orphanInfo =
                ResolveInfo().apply {
                    activityInfo =
                        ActivityInfo().apply {
                            packageName = "com.ariya.music"
                            name = "com.ariya.music.launcher.IconAliasDeletedOld"
                        }
                }

            every { context.packageManager } returns packageManager
            every { context.packageName } returns "com.ariya.music"
            every { context.assets } returns assets
            every { context.resources } returns resources
            every { assets.open("icon_pack/catalog.json") } returns ByteArrayInputStream("{broken json".toByteArray())
            @Suppress("DEPRECATION")
            every {
                packageManager.queryIntentActivities(any(), PackageManager.MATCH_DISABLED_COMPONENTS)
            } returns listOf(orphanInfo)
            every { packageManager.getComponentEnabledSetting(any()) } returns
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED

            val catalog = AppIconRepository(context).reconcileOnStartup()

            assertEquals("default", catalog.selectedIconId)
            assertEquals(1, catalog.icons.size)
            assertTrue(catalog.icons.single().isDefault)
        }
}
