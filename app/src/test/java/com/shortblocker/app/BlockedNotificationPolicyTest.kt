package com.shortblocker.app

import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockedNotificationPolicy
import com.shortblocker.app.data.DeferredNotificationStore
import com.shortblocker.app.data.NotificationSuppressionAction
import com.shortblocker.app.data.Routine
import com.shortblocker.app.data.StatsStore
import com.shortblocker.app.data.StatsStoreEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class BlockedNotificationPolicyTest {

    private class InMemoryStore : StatsStore {
        private val data = LinkedHashMap<String, Any>()

        override fun getInt(key: String, defaultValue: Int): Int =
            (data[key] as? Int) ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long =
            (data[key] as? Long) ?: defaultValue

        override fun getString(key: String, defaultValue: String?): String? =
            (data[key] as? String) ?: defaultValue

        override fun allKeys(): Set<String> = data.keys.toSet()

        override fun edit(block: StatsStoreEditor.() -> Unit) {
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
    }

    @Test
    fun evaluateNotification_respectsOptInExemptCategoriesOngoingAndBlockedApps() {
        val ownPkg = "com.shortblocker.app"
        val blockedSet = setOf("com.instagram.android", "com.whatsapp")

        // 1. Disabled by default (opt-in off) -> always IGNORE
        assertEquals(
            NotificationSuppressionAction.IGNORE,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = false,
                packageName = "com.instagram.android",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                category = "social",
                currentlyBlockedFullAppPackages = blockedSet
            )
        )

        // 2. Own package, system packages, and non-blocked apps -> IGNORE
        assertEquals(
            NotificationSuppressionAction.IGNORE,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = ownPkg,
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                category = null,
                currentlyBlockedFullAppPackages = blockedSet + ownPkg
            )
        )
        assertEquals(
            NotificationSuppressionAction.IGNORE,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = "com.android.phone",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                category = "call",
                currentlyBlockedFullAppPackages = blockedSet + "com.android.phone"
            )
        )
        assertEquals(
            NotificationSuppressionAction.IGNORE,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = "com.discord",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                category = "msg",
                currentlyBlockedFullAppPackages = blockedSet
            )
        )

        // 3. Calls, alarms, ongoing notifications are NEVER suppressed even on a blocked app
        assertEquals(
            NotificationSuppressionAction.IGNORE,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = "com.whatsapp",
                ownPackageName = ownPkg,
                isOngoing = true,
                isGroupSummary = false,
                category = "msg",
                currentlyBlockedFullAppPackages = blockedSet
            )
        )
        for (exemptCat in listOf("call", "alarm", "navigation", "progress", "transport", "missed_call")) {
            assertEquals(
                "Category $exemptCat must remain exempt",
                NotificationSuppressionAction.IGNORE,
                BlockedNotificationPolicy.evaluateNotification(
                    featureEnabled = true,
                    packageName = "com.whatsapp",
                    ownPackageName = ownPkg,
                    isOngoing = false,
                    isGroupSummary = false,
                    category = exemptCat,
                    currentlyBlockedFullAppPackages = blockedSet
                )
            )
        }

        // 4. Normal notification on a blocked app -> SUPPRESS_AND_RECORD
        assertEquals(
            NotificationSuppressionAction.SUPPRESS_AND_RECORD,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = "com.instagram.android",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                category = "social",
                currentlyBlockedFullAppPackages = blockedSet
            )
        )

        // 5. Group summary on a blocked app -> SUPPRESS_SILENTLY (avoids double counting)
        assertEquals(
            NotificationSuppressionAction.SUPPRESS_SILENTLY,
            BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = "com.whatsapp",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = true,
                category = "msg",
                currentlyBlockedFullAppPackages = blockedSet
            )
        )
    }

    @Test
    fun resolveBlockedAndUnlockedPackages_handlesManualQuotaRoutineAndPomodoro() {
        val instaFull = BlockTarget.forAppPackage(BlockTarget.PACKAGE_INSTAGRAM)!!
        val whatsapp = BlockTarget.forAppPackage("com.whatsapp")!!
        val discord = BlockTarget.forAppPackage("com.discord")!!
        val reddit = BlockTarget.forAppPackage("com.reddit.frontpage")!!

        val selected = listOf(instaFull.packageName, whatsapp.packageName, discord.packageName, reddit.packageName)
        val routine = Routine(
            id = "r1",
            name = "Work",
            startMinuteOfDay = 9 * 60,
            endMinuteOfDay = 12 * 60,
            daysOfWeek = setOf(DayOfWeek.MONDAY),
            targets = setOf(discord),
            enabled = true
        )
        val monday10am = LocalDateTime.of(2026, 12, 28, 10, 0)
        val monday12pm = LocalDateTime.of(2026, 12, 28, 12, 0)

        // Manual (insta), Quota (whatsapp), Routine (discord) are blocked; reddit is NOT blocked
        val blockedAt10 = BlockedNotificationPolicy.resolveCurrentlyBlockedFullAppPackages(
            selectedAppPackages = selected,
            manualStates = mapOf(
                instaFull to true,
                whatsapp to false,
                discord to false,
                reddit to false
            ),
            focusEndEpochMs = 0L,
            routines = listOf(routine),
            quotaExhaustedPackages = setOf(whatsapp.packageName),
            nowEpochMs = 1_000_000L,
            nowDateTime = monday10am
        )
        assertEquals(setOf(instaFull.packageName, whatsapp.packageName, discord.packageName), blockedAt10)

        // At 12:00 routine ends -> discord unlocks while insta & whatsapp stay blocked
        val blockedAt12 = BlockedNotificationPolicy.resolveCurrentlyBlockedFullAppPackages(
            selectedAppPackages = selected,
            manualStates = mapOf(
                instaFull to true,
                whatsapp to false,
                discord to false,
                reddit to false
            ),
            focusEndEpochMs = 0L,
            routines = listOf(routine),
            quotaExhaustedPackages = setOf(whatsapp.packageName),
            nowEpochMs = 8_200_000L,
            nowDateTime = monday12pm
        )
        assertEquals(setOf(instaFull.packageName, whatsapp.packageName), blockedAt12)

        val unlocked = BlockedNotificationPolicy.resolveUnlockedPendingPackages(
            pendingPackages = listOf(instaFull.packageName, discord.packageName),
            currentlyBlockedFullAppPackages = blockedAt12,
            featureEnabled = true
        )
        assertEquals(listOf(discord.packageName), unlocked)

        // Turning the feature off unlocks all pending packages so nothing is lost
        val flushedOnDisable = BlockedNotificationPolicy.resolveUnlockedPendingPackages(
            pendingPackages = listOf(instaFull.packageName, whatsapp.packageName),
            currentlyBlockedFullAppPackages = blockedAt12,
            featureEnabled = false
        )
        assertEquals(listOf(instaFull.packageName, whatsapp.packageName), flushedOnDisable)

        // Pomodoro locks all selected apps including reddit
        val blockedByPomodoro = BlockedNotificationPolicy.resolveCurrentlyBlockedFullAppPackages(
            selectedAppPackages = selected,
            manualStates = mapOf(reddit to false),
            focusEndEpochMs = 2_000_000L,
            routines = emptyList(),
            quotaExhaustedPackages = emptySet(),
            nowEpochMs = 1_000_000L,
            nowDateTime = monday10am
        )
        assertEquals(selected.toSet(), blockedByPomodoro)
    }

    @Test
    fun computeEarliestUnlockDelayMs_findsNearestTimedUnlockAndIgnoresManualOnly() {
        val discord = BlockTarget.forAppPackage("com.discord")!!
        val instaFull = BlockTarget.forAppPackage(BlockTarget.PACKAGE_INSTAGRAM)!!
        val nowDateTime = LocalDateTime.of(2026, 12, 28, 11, 50)
        val routine = Routine(
            id = "r1",
            name = "Morning",
            startMinuteOfDay = 9 * 60,
            endMinuteOfDay = 12 * 60,
            daysOfWeek = setOf(DayOfWeek.MONDAY),
            targets = setOf(discord),
            enabled = true
        )

        // Purely manual block -> null (wakes via preference listener, no polling needed)
        assertNull(
            BlockedNotificationPolicy.computeEarliestUnlockDelayMs(
                pendingPackages = listOf(instaFull.packageName),
                manualStates = mapOf(instaFull to true),
                focusEndEpochMs = 0L,
                routines = emptyList(),
                quotaExhaustedPackages = emptySet(),
                nowEpochMs = 1_000_000L,
                nowDateTime = nowDateTime
            )
        )

        // Routine ends in 10 min (600_000 ms + 250 ms buffer)
        val routineDelay = BlockedNotificationPolicy.computeEarliestUnlockDelayMs(
            pendingPackages = listOf(discord.packageName),
            manualStates = mapOf(discord to false),
            focusEndEpochMs = 0L,
            routines = listOf(routine),
            quotaExhaustedPackages = emptySet(),
            nowEpochMs = 1_000_000L,
            nowDateTime = nowDateTime
        )
        assertEquals(600_250L, routineDelay)

        // Pomodoro ending in 30 s takes priority over routine
        val pomodoroDelay = BlockedNotificationPolicy.computeEarliestUnlockDelayMs(
            pendingPackages = listOf(discord.packageName),
            manualStates = mapOf(discord to false),
            focusEndEpochMs = 1_030_000L,
            routines = listOf(routine),
            quotaExhaustedPackages = emptySet(),
            nowEpochMs = 1_000_000L,
            nowDateTime = nowDateTime
        )
        assertEquals(30_250L, pomodoroDelay)
    }

    @Test
    fun deferredNotificationStore_recordsSanitizesConsumesAndClearsLocally() {
        val store = DeferredNotificationStore(InMemoryStore())

        // Record 2 notifications for WhatsApp and 1 for Instagram
        store.recordSuppressed("com.whatsapp", "WhatsApp", "WhatsApp", timestampMs = 1_000L)
        val updated = store.recordSuppressed("com.whatsapp", "WhatsApp", "Alex\nMessage", timestampMs = 2_000L)
        assertEquals(2, updated?.count)
        assertEquals(1_000L, updated?.firstTimestampMs)
        assertEquals(2_000L, updated?.lastTimestampMs)
        assertEquals("Alex Message", updated?.latestTitle)

        val longTitle = "A".repeat(80)
        store.recordSuppressed("com.instagram.android", "Instagram", longTitle, timestampMs = 3_000L)
        val instaSummary = store.getPendingSummary("com.instagram.android")!!
        assertEquals(1, instaSummary.count)
        assertEquals(BlockedNotificationPolicy.MAX_TITLE_LENGTH, instaSummary.latestTitle!!.length)
        assertTrue(instaSummary.latestTitle!!.endsWith("..."))

        // Consuming WhatsApp removes only WhatsApp and leaves Instagram pending
        val consumed = store.consumeSummaries(listOf("com.whatsapp"))
        assertEquals(1, consumed.size)
        assertEquals("com.whatsapp", consumed[0].packageName)
        assertEquals(2, consumed[0].count)
        assertNull(store.getPendingSummary("com.whatsapp"))
        assertEquals(1, store.getAllPendingSummaries().size)

        // clearAll wipes remaining entries
        store.clearAll()
        assertTrue(store.getAllPendingSummaries().isEmpty())
    }
}
