package com.shortblocker.app

import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.data.StatsStore
import com.shortblocker.app.data.StatsStoreEditor
import com.shortblocker.app.ui.InstalledAppCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BlockerPreferencesTest {

    private class InMemoryPrefsStore : StatsStore {
        private val data = LinkedHashMap<String, Any>()
        var editCount: Int = 0
            private set

        override fun getInt(key: String, defaultValue: Int): Int =
            (data[key] as? Int) ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long =
            (data[key] as? Long) ?: defaultValue

        override fun getString(key: String, defaultValue: String?): String? =
            (data[key] as? String) ?: defaultValue

        override fun allKeys(): Set<String> = data.keys.toSet()

        override fun edit(block: StatsStoreEditor.() -> Unit) {
            editCount += 1
            val editor = object : StatsStoreEditor {
                override fun putInt(key: String, value: Int) {
                    data[key] = value
                }

                override fun putLong(key: String, value: Long) {
                    data[key] = value
                }

                override fun putString(key: String, value: String) {
                    data[key] = value
                }

                override fun remove(key: String) {
                    data.remove(key)
                }

                override fun clear() {
                    data.clear()
                }
            }
            editor.block()
        }

        fun seedInt(key: String, value: Int) {
            data[key] = value
        }
    }

    @Test
    fun onboardingCompleted_defaultsToFalseAndPersistsTrueAndFalse() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store)

        assertFalse(prefs.hasCompletedOnboarding())
        assertFalse(store.allKeys().contains(BlockerPreferences.KEY_ONBOARDING_COMPLETED))

        prefs.setOnboardingCompleted(true)
        assertTrue(prefs.hasCompletedOnboarding())
        assertTrue(BlockerPreferences(store).hasCompletedOnboarding())

        prefs.setOnboardingCompleted(false)
        assertFalse(prefs.hasCompletedOnboarding())
        assertFalse(BlockerPreferences(store).hasCompletedOnboarding())
    }

    @Test
    fun builtInAndDynamicManualToggles_respectDefaultsAndUpdatePerTarget() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store)

        val defaults = prefs.getAllManualStates()
        assertEquals(BlockTarget.builtInSpecialTargets.size, defaults.size)
        assertEquals(6, defaults.size)
        assertTrue(defaults.getValue(BlockTarget.INSTAGRAM_REELS))
        assertTrue(defaults.getValue(BlockTarget.YOUTUBE_SHORTS))
        assertFalse(defaults.getValue(BlockTarget.YOUTUBE_VIDEOS))
        assertTrue(defaults.getValue(BlockTarget.TIKTOK))
        assertTrue(BlockTarget.TIKTOK.isSurgical)
        assertFalse(defaults.getValue(BlockTarget.SNAPCHAT_SPOTLIGHT))
        assertFalse(defaults.getValue(BlockTarget.FACEBOOK_REELS))

        // Add dynamic generic applications
        val whatsappPkg = "com.whatsapp"
        val discordPkg = "com.discord"
        assertTrue(prefs.addSelectedApp(whatsappPkg, "WhatsApp"))
        assertTrue(prefs.addSelectedApp(discordPkg, "Discord"))
        assertFalse(prefs.addSelectedApp(whatsappPkg)) // duplicate ignored

        val whatsappTarget = BlockTarget.forAppPackage(whatsappPkg)!!
        val discordTarget = BlockTarget.forAppPackage(discordPkg)!!

        assertEquals(listOf(whatsappPkg, discordPkg), prefs.getSelectedAppPackages())
        assertEquals("WhatsApp", prefs.getCachedAppLabel(whatsappPkg))
        assertTrue(prefs.isTargetBlocked(whatsappTarget))
        assertTrue(prefs.isTargetBlocked(discordTarget))

        prefs.setYoutubeVideosBlocked(true)
        prefs.setSnapchatSpotlightBlocked(true)
        prefs.setFacebookReelsBlocked(true)
        prefs.setTargetBlocked(whatsappTarget, false)

        val updated = prefs.getAllManualStates()
        assertEquals(8, updated.size)
        assertTrue(updated.getValue(BlockTarget.YOUTUBE_VIDEOS))
        assertTrue(updated.getValue(BlockTarget.SNAPCHAT_SPOTLIGHT))
        assertTrue(updated.getValue(BlockTarget.FACEBOOK_REELS))
        assertFalse(updated.getValue(whatsappTarget))
        assertTrue(updated.getValue(discordTarget))
    }

    @Test
    fun legacyGamesMigration_preservesStatesSeedsUsedOrInstalledAndAllowsRemovalAndReAddition() {
        val store = InMemoryPrefsStore()
        // Brawl Stars was explicitly set to false in legacy v1.1.0 prefs
        store.seedInt(BlockerPreferences.KEY_BLOCK_BRAWL_STARS, 0)

        // Clash Royale had no toggle key in prefs, but was installed; Clash of Clans had stats/quota usage
        val prefs = BlockerPreferences(
            store = store,
            ownPackageName = "com.shortblocker.app",
            installedLegacyPackages = setOf(BlockTarget.PACKAGE_CLASH_ROYALE),
            externalUsedLegacyPackages = setOf(BlockTarget.PACKAGE_CLASH_OF_CLANS)
        )

        // Legacy toggle key removed and migrated to canonical app:<packageName> key
        assertFalse(store.allKeys().contains(BlockerPreferences.KEY_BLOCK_BRAWL_STARS))
        assertEquals(
            listOf(
                BlockTarget.PACKAGE_BRAWL_STARS,
                BlockTarget.PACKAGE_CLASH_OF_CLANS,
                BlockTarget.PACKAGE_CLASH_ROYALE
            ),
            prefs.getSelectedAppPackages()
        )
        assertFalse(prefs.isTargetBlocked(BlockTarget.BRAWL_STARS))
        assertTrue(prefs.isTargetBlocked(BlockTarget.CLASH_OF_CLANS))
        assertTrue(prefs.isTargetBlocked(BlockTarget.CLASH_ROYALE))

        // Removing a migrated game removes it permanently across re-instantiation
        assertTrue(prefs.removeSelectedApp(BlockTarget.PACKAGE_CLASH_ROYALE))
        val reloaded = BlockerPreferences(
            store = store,
            ownPackageName = "com.shortblocker.app",
            installedLegacyPackages = setOf(BlockTarget.PACKAGE_CLASH_ROYALE),
            externalUsedLegacyPackages = setOf(BlockTarget.PACKAGE_CLASH_OF_CLANS)
        )
        assertFalse(reloaded.isAppSelected(BlockTarget.PACKAGE_CLASH_ROYALE))
        assertTrue(reloaded.isAppSelected(BlockTarget.PACKAGE_BRAWL_STARS))

        // Re-adding works like any generic application
        assertTrue(reloaded.addSelectedApp(BlockTarget.PACKAGE_CLASH_ROYALE, "Clash Royale"))
        assertTrue(reloaded.isAppSelected(BlockTarget.PACKAGE_CLASH_ROYALE))
    }

    @Test
    fun freshInstallWithNoLegacyGames_startsWithEmptySelectedApps() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store = store, ownPackageName = "com.shortblocker.app")
        assertTrue(prefs.getSelectedAppPackages().isEmpty())
        assertEquals(BlockTarget.builtInSpecialTargets, prefs.getActiveTargets())
    }

    @Test
    fun blockTargetAndCatalogExclusions_rejectSpecialAndCriticalSystemPackages() {
        val ownPkg = "com.shortblocker.app"
        val dynamicHomeAndDialer = setOf("com.google.android.apps.nexuslauncher", "com.oem.customdialer")

        // YouTube remains exclusively managed by built-in special targets
        assertNull(BlockTarget.forAppPackage(BlockTarget.PACKAGE_YOUTUBE))
        assertNull(BlockTarget.fromKey("app:${BlockTarget.PACKAGE_YOUTUBE}"))
        assertTrue(InstalledAppCatalog.shouldExcludePackage(BlockTarget.PACKAGE_YOUTUBE, ownPkg, dynamicHomeAndDialer))

        // Instagram, TikTok (all variants), Snapchat, and Facebook ARE allowed as full-app GenericApp targets
        assertNotNull(BlockTarget.forAppPackage(BlockTarget.PACKAGE_INSTAGRAM))
        assertEquals("app:${BlockTarget.PACKAGE_INSTAGRAM}", BlockTarget.forAppPackage(BlockTarget.PACKAGE_INSTAGRAM)!!.key)
        assertFalse(InstalledAppCatalog.shouldExcludePackage(BlockTarget.PACKAGE_INSTAGRAM, ownPkg, dynamicHomeAndDialer))
        for (tiktokPkg in BlockTarget.TIKTOK_PACKAGES) {
            assertNotNull(BlockTarget.forAppPackage(tiktokPkg))
            assertFalse(InstalledAppCatalog.shouldExcludePackage(tiktokPkg, ownPkg, dynamicHomeAndDialer))
        }
        assertNotNull(BlockTarget.forAppPackage(BlockTarget.PACKAGE_SNAPCHAT))
        assertFalse(InstalledAppCatalog.shouldExcludePackage(BlockTarget.PACKAGE_SNAPCHAT, ownPkg, dynamicHomeAndDialer))
        for (fbPkg in BlockTarget.FACEBOOK_PACKAGES) {
            assertNotNull(BlockTarget.forAppPackage(fbPkg))
            assertFalse(InstalledAppCatalog.shouldExcludePackage(fbPkg, ownPkg, dynamicHomeAndDialer))
        }

        // Critical system packages cannot become GenericApp targets or appear in picker
        assertNull(BlockTarget.forAppPackage("com.android.settings"))
        assertNull(BlockTarget.forAppPackage("com.android.systemui"))
        assertTrue(InstalledAppCatalog.shouldExcludePackage(ownPkg, ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage("com.android.settings", ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage("com.android.systemui", ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage("com.google.android.packageinstaller", ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage("com.google.android.apps.nexuslauncher", ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage("com.oem.customdialer", ownPkg, dynamicHomeAndDialer))
        assertTrue(InstalledAppCatalog.shouldExcludePackage(BlockTarget.PACKAGE_YOUTUBE, ownPkg, dynamicHomeAndDialer))

        // Valid third-party apps and historical games are accepted
        assertFalse(InstalledAppCatalog.shouldExcludePackage("com.whatsapp", ownPkg, dynamicHomeAndDialer))
        assertFalse(InstalledAppCatalog.shouldExcludePackage(BlockTarget.PACKAGE_BRAWL_STARS, ownPkg, dynamicHomeAndDialer))
        assertEquals(BlockTarget.BRAWL_STARS, BlockTarget.fromKey("brawl_stars"))
        assertEquals(BlockTarget.BRAWL_STARS, BlockTarget.fromKey("app:com.supercell.brawlstars"))
        assertEquals(BlockTarget.YOUTUBE_VIDEOS, BlockTarget.fromKey("youtube_videos"))
        assertEquals(BlockTarget.TIKTOK, BlockTarget.fromKey("tiktok"))
        assertEquals(BlockTarget.SNAPCHAT_SPOTLIGHT, BlockTarget.fromKey("snapchat_spotlight"))
        assertEquals(BlockTarget.FACEBOOK_REELS, BlockTarget.fromKey("facebook_reels"))
        assertTrue(BlockTarget.SNAPCHAT_SPOTLIGHT.supportsScrolls)
        assertTrue(BlockTarget.FACEBOOK_REELS.supportsScrolls)
        assertFalse(BlockTarget.YOUTUBE_VIDEOS.supportsScrolls)
        assertNotNull(BlockTarget.fromKey("app:com.whatsapp"))
        assertFalse(BlockTarget.fromKey("app:com.whatsapp")!!.supportsScrolls)

        // BlockerPreferences also refuses excluded packages
        val prefs = BlockerPreferences(InMemoryPrefsStore(), ownPackageName = ownPkg)
        assertFalse(prefs.addSelectedApp(ownPkg))
        assertFalse(prefs.addSelectedApp("com.android.settings"))
        assertFalse(prefs.addSelectedApp(BlockTarget.PACKAGE_YOUTUBE))
        assertTrue(prefs.addSelectedApp(BlockTarget.PACKAGE_INSTAGRAM, "Instagram"))
        assertTrue(prefs.addSelectedApp(BlockTarget.PACKAGE_TIKTOK_MUSICAL, "TikTok"))
        assertEquals(
            listOf(BlockTarget.PACKAGE_INSTAGRAM, BlockTarget.PACKAGE_TIKTOK_MUSICAL),
            prefs.getSelectedAppPackages()
        )
    }

    @Test
    fun languageOverride_defaultsToNullAndPersistsFrAndEn() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store)

        assertNull(prefs.getLanguageOverride())
        assertEquals(BlockerPreferences.LANG_FR, prefs.resolveEffectiveLanguage(Locale.FRENCH))
        assertEquals(BlockerPreferences.LANG_EN, prefs.resolveEffectiveLanguage(Locale.ENGLISH))

        prefs.setLanguageOverride("EN")
        assertEquals(BlockerPreferences.LANG_EN, prefs.getLanguageOverride())
        assertEquals(BlockerPreferences.LANG_EN, BlockerPreferences(store).resolveEffectiveLanguage(Locale.FRENCH))

        prefs.setLanguageOverride("fr")
        assertEquals(BlockerPreferences.LANG_FR, prefs.getLanguageOverride())
        assertEquals(BlockerPreferences.LANG_FR, BlockerPreferences(store).resolveEffectiveLanguage(Locale.ENGLISH))

        prefs.setLanguageOverride(null)
        assertNull(prefs.getLanguageOverride())
    }

    @Test
    fun lazyLegacyMigration_skipsExternalDetectionOnceMigratedAndBatchesAppLabelCaching() {
        val store = InMemoryPrefsStore()
        var installedCalls = 0
        var externalCalls = 0

        // First construction (not yet migrated): providers run exactly once
        val first = BlockerPreferences(
            store = store,
            ownPackageName = "com.shortblocker.app",
            installedLegacyPackagesProvider = {
                installedCalls += 1
                setOf(BlockTarget.PACKAGE_BRAWL_STARS)
            },
            externalUsedLegacyPackagesProvider = {
                externalCalls += 1
                emptySet()
            }
        )
        assertEquals(1, installedCalls)
        assertEquals(1, externalCalls)
        assertTrue(first.isAppSelected(BlockTarget.PACKAGE_BRAWL_STARS))

        // Subsequent constructions (already migrated): providers MUST NOT be invoked at all
        repeat(5) {
            BlockerPreferences(
                store = store,
                ownPackageName = "com.shortblocker.app",
                installedLegacyPackagesProvider = {
                    installedCalls += 1
                    error("Must not query installed legacy packages after migration")
                },
                externalUsedLegacyPackagesProvider = {
                    externalCalls += 1
                    error("Must not scan external prefs after migration")
                }
            )
        }
        assertEquals(1, installedCalls)
        assertEquals(1, externalCalls)

        // Batch label caching persists multiple labels in a single edit() and skips identical re-writes
        val editsBefore = store.editCount
        first.cacheAppLabels(
            mapOf(
                "com.whatsapp" to "WhatsApp",
                "com.discord" to "Discord",
                "com.reddit.frontpage" to "Reddit"
            )
        )
        assertEquals(editsBefore + 1, store.editCount)
        assertEquals("WhatsApp", first.getCachedAppLabel("com.whatsapp"))
        assertEquals("Discord", first.getCachedAppLabel("com.discord"))
        assertEquals("Reddit", first.getCachedAppLabel("com.reddit.frontpage"))

        // Calling again with identical values performs 0 writes
        first.cacheAppLabels(
            mapOf(
                "com.whatsapp" to "WhatsApp",
                "com.discord" to "Discord"
            )
        )
        assertEquals(editsBefore + 1, store.editCount)
    }

    @Test
    fun passiveStatsTracking_defaultsToFalsePersistsAndSurvivesDisplayReset() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store)

        assertFalse(prefs.isPassiveStatsTrackingEnabled())

        prefs.setPassiveStatsTrackingEnabled(true)
        assertTrue(prefs.isPassiveStatsTrackingEnabled())
        assertTrue(BlockerPreferences(store).isPassiveStatsTrackingEnabled())

        // Display customization reset must not wipe passive tracking preference
        prefs.resetDisplayCustomization()
        assertTrue(prefs.isPassiveStatsTrackingEnabled())

        prefs.setPassiveStatsTrackingEnabled(false)
        assertFalse(prefs.isPassiveStatsTrackingEnabled())
    }

    @Test
    fun hideBlockedNotifications_defaultsToFalsePersistsAndSurvivesDisplayReset() {
        val store = InMemoryPrefsStore()
        val prefs = BlockerPreferences(store)

        assertFalse(prefs.isHideBlockedNotificationsEnabled())

        prefs.setHideBlockedNotificationsEnabled(true)
        assertTrue(prefs.isHideBlockedNotificationsEnabled())
        assertTrue(BlockerPreferences(store).isHideBlockedNotificationsEnabled())

        // Display customization reset must not wipe notification hiding preference
        prefs.resetDisplayCustomization()
        assertTrue(prefs.isHideBlockedNotificationsEnabled())

        prefs.setHideBlockedNotificationsEnabled(false)
        assertFalse(prefs.isHideBlockedNotificationsEnabled())
    }

    @Test
    fun tikTokSurgicalMigration_preservesExistingKeyAndCoexistsWithFullAppTarget() {
        val store = InMemoryPrefsStore()
        // Pre-existing v1.2.1 user disabled TikTok manually under legacy key "block_tiktok"
        store.seedInt(BlockerPreferences.KEY_BLOCK_TIKTOK, 0)

        val prefs = BlockerPreferences(store, ownPackageName = "com.shortblocker.app")
        assertFalse(prefs.isTikTokBlocked())
        assertEquals(BlockTarget.TikTok, BlockTarget.fromKey("tiktok"))
        assertTrue(BlockTarget.TikTok.isSurgical)

        // Adding full-app TikTok does NOT collide with surgical TikTok Feed
        assertTrue(prefs.addSelectedApp(BlockTarget.PACKAGE_TIKTOK_MUSICAL, "TikTok"))
        val fullTikTok = BlockTarget.forAppPackage(BlockTarget.PACKAGE_TIKTOK_MUSICAL)!!
        assertTrue(prefs.isTargetBlocked(fullTikTok))
        assertFalse(prefs.isTargetBlocked(BlockTarget.TikTok))
        assertFalse(fullTikTok.key == BlockTarget.TikTok.key)
    }
}
