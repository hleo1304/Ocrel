package com.shortblocker.app.service

import android.app.Notification
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockedNotificationPolicy
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.data.DailyQuotaPreferences
import com.shortblocker.app.data.DeferredNotificationStore
import com.shortblocker.app.data.FocusSchedulePreferences
import com.shortblocker.app.data.NotificationSuppressionAction
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicReference

/**
 * 100% opt-in, local-only [NotificationListenerService] that hides notifications from
 * currently blocked full applications and delivers a clean local recap when each app unlocks.
 * Never touches calls, alarms, ongoing notifications, or apps that are not blocked.
 */
class ShortBlockerNotificationListenerService : NotificationListenerService() {

    private lateinit var preferences: BlockerPreferences
    private lateinit var focusPreferences: FocusSchedulePreferences
    private lateinit var quotaPreferences: DailyQuotaPreferences
    private lateinit var deferredStore: DeferredNotificationStore

    private val mainHandler = Handler(Looper.getMainLooper())
    private val seenNotificationKeys = LinkedHashSet<String>()

    @Volatile
    private var isListenerConnected = false

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (!isListenerConnected) return@OnSharedPreferenceChangeListener
            if (BlockerSelectors.shouldIgnorePreferenceKey(key)) return@OnSharedPreferenceChangeListener
            postSyncAndFlush()
        }

    private val unlockCheckRunnable = Runnable {
        if (!isListenerConnected) return@Runnable
        syncAndFlushUnlocked()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ensureInitialized()
        registerPrefListeners()
        isListenerConnected = true
        activeInstanceRef.set(WeakReference(this))
        syncAndFlushUnlocked()
    }

    override fun onListenerDisconnected() {
        teardown()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !isListenerConnected) return
        ensureInitialized()

        val featureEnabled = preferences.isHideBlockedNotificationsEnabled()
        if (!featureEnabled) return

        val blockedPackages = resolveCurrentlyBlockedFullAppPackages()
        val notification = sbn.notification
        val isOngoing = sbn.isOngoing ||
            ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) ||
            ((notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0)
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        val action = BlockedNotificationPolicy.evaluateNotification(
            featureEnabled = true,
            packageName = sbn.packageName,
            ownPackageName = packageName,
            isOngoing = isOngoing,
            isGroupSummary = isGroupSummary,
            category = notification.category,
            currentlyBlockedFullAppPackages = blockedPackages
        )
        if (action == NotificationSuppressionAction.IGNORE) return

        if (action == NotificationSuppressionAction.SUPPRESS_AND_RECORD) {
            if (markNotificationKeySeen(sbn.key)) {
                val appLabel = resolveDisplayLabel(sbn.packageName)
                val rawTitle = notification.extras?.getCharSequence(Notification.EXTRA_TITLE)
                deferredStore.recordSuppressed(
                    packageName = sbn.packageName,
                    appLabel = appLabel,
                    rawTitle = rawTitle,
                    timestampMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            }
        }

        runCatching { cancelNotification(sbn.key) }
        postScheduleNextUnlockCheck()
    }

    private fun ensureInitialized() {
        if (!::preferences.isInitialized) {
            preferences = BlockerPreferences(this)
        }
        if (!::focusPreferences.isInitialized) {
            focusPreferences = FocusSchedulePreferences(this)
        }
        if (!::quotaPreferences.isInitialized) {
            quotaPreferences = DailyQuotaPreferences(this)
        }
        if (!::deferredStore.isInitialized) {
            deferredStore = DeferredNotificationStore(this)
        }
    }

    private fun registerPrefListeners() {
        unregisterPrefListeners()
        preferences.registerListener(preferenceListener)
        focusPreferences.registerListener(preferenceListener)
        quotaPreferences.registerListener(preferenceListener)
    }

    private fun unregisterPrefListeners() {
        if (::preferences.isInitialized) {
            preferences.unregisterListener(preferenceListener)
        }
        if (::focusPreferences.isInitialized) {
            focusPreferences.unregisterListener(preferenceListener)
        }
        if (::quotaPreferences.isInitialized) {
            quotaPreferences.unregisterListener(preferenceListener)
        }
    }

    private fun teardown() {
        isListenerConnected = false
        val currentRef = activeInstanceRef.get()
        if (currentRef?.get() === this) {
            activeInstanceRef.compareAndSet(currentRef, null)
        }
        unregisterPrefListeners()
        mainHandler.removeCallbacksAndMessages(null)
        synchronized(seenNotificationKeys) {
            seenNotificationKeys.clear()
        }
    }

    private fun postSyncAndFlush() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            syncAndFlushUnlocked()
        } else {
            mainHandler.post {
                if (isListenerConnected) {
                    syncAndFlushUnlocked()
                }
            }
        }
    }

    private fun postScheduleNextUnlockCheck() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scheduleNextUnlockCheck()
        } else {
            mainHandler.post {
                if (isListenerConnected) {
                    scheduleNextUnlockCheck()
                }
            }
        }
    }

    private fun syncAndFlushUnlocked() {
        if (!isListenerConnected) return
        ensureInitialized()

        val featureEnabled = preferences.isHideBlockedNotificationsEnabled()
        val nowEpochMs = System.currentTimeMillis()
        val nowDateTime = LocalDateTime.now()
        val blockedPackages = resolveCurrentlyBlockedFullAppPackages(nowEpochMs, nowDateTime)

        val pendingSummaries = deferredStore.getAllPendingSummaries()
        val unlockedPackages = BlockedNotificationPolicy.resolveUnlockedPendingPackages(
            pendingPackages = pendingSummaries.map { it.packageName },
            currentlyBlockedFullAppPackages = blockedPackages,
            featureEnabled = featureEnabled
        )
        if (unlockedPackages.isNotEmpty()) {
            val consumed = deferredStore.consumeSummaries(unlockedPackages)
            if (consumed.isNotEmpty()) {
                DeferredNotificationDelivery.deliverSummaries(this, consumed)
            }
        }

        if (featureEnabled && blockedPackages.isNotEmpty()) {
            suppressExistingActiveNotifications(blockedPackages)
        }

        scheduleNextUnlockCheck(nowEpochMs, nowDateTime)
    }

    private fun suppressExistingActiveNotifications(blockedPackages: Set<String>) {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        for (sbn in active) {
            val notification = sbn.notification ?: continue
            val isOngoing = sbn.isOngoing ||
                ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) ||
                ((notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0)
            val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val action = BlockedNotificationPolicy.evaluateNotification(
                featureEnabled = true,
                packageName = sbn.packageName,
                ownPackageName = packageName,
                isOngoing = isOngoing,
                isGroupSummary = isGroupSummary,
                category = notification.category,
                currentlyBlockedFullAppPackages = blockedPackages
            )
            if (action == NotificationSuppressionAction.IGNORE) continue
            if (action == NotificationSuppressionAction.SUPPRESS_AND_RECORD) {
                if (markNotificationKeySeen(sbn.key)) {
                    val appLabel = resolveDisplayLabel(sbn.packageName)
                    val rawTitle = notification.extras?.getCharSequence(Notification.EXTRA_TITLE)
                    deferredStore.recordSuppressed(
                        packageName = sbn.packageName,
                        appLabel = appLabel,
                        rawTitle = rawTitle,
                        timestampMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                }
            }
            runCatching { cancelNotification(sbn.key) }
        }
    }

    private fun scheduleNextUnlockCheck(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ) {
        mainHandler.removeCallbacks(unlockCheckRunnable)
        if (!isListenerConnected || !preferences.isHideBlockedNotificationsEnabled()) return

        val pendingPackages = deferredStore.getAllPendingSummaries().map { it.packageName }
        if (pendingPackages.isEmpty()) return

        val selectedPackages = preferences.getSelectedAppPackages()
        val selectedTargets = selectedPackages.mapNotNull { BlockTarget.forAppPackage(it) }
        val manualStates = preferences.getAllManualStates(selectedTargets)
        val focusEndEpochMs = focusPreferences.getFocusEndEpochMs()
        val routines = focusPreferences.getRoutines()
        val today = nowDateTime.toLocalDate()
        val quotaExhaustedPackages = selectedTargets
            .filter { quotaPreferences.isQuotaExhausted(it, today) }
            .map { it.packageName }
            .toSet()

        val delayMs = BlockedNotificationPolicy.computeEarliestUnlockDelayMs(
            pendingPackages = pendingPackages,
            manualStates = manualStates,
            focusEndEpochMs = focusEndEpochMs,
            routines = routines,
            quotaExhaustedPackages = quotaExhaustedPackages,
            nowEpochMs = nowEpochMs,
            nowDateTime = nowDateTime
        )
        if (delayMs != null) {
            mainHandler.postDelayed(unlockCheckRunnable, delayMs.coerceAtLeast(250L))
        }
    }

    private fun resolveCurrentlyBlockedFullAppPackages(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ): Set<String> {
        val selectedPackages = preferences.getSelectedAppPackages()
        if (selectedPackages.isEmpty()) return emptySet()
        val selectedTargets = selectedPackages.mapNotNull { BlockTarget.forAppPackage(it) }
        val manualStates = preferences.getAllManualStates(selectedTargets)
        val focusEndEpochMs = focusPreferences.getFocusEndEpochMs()
        val routines = focusPreferences.getRoutines()
        val today = nowDateTime.toLocalDate()
        val quotaExhaustedPackages = selectedTargets
            .filter { quotaPreferences.isQuotaExhausted(it, today) }
            .map { it.packageName }
            .toSet()

        return BlockedNotificationPolicy.resolveCurrentlyBlockedFullAppPackages(
            selectedAppPackages = selectedPackages,
            manualStates = manualStates,
            focusEndEpochMs = focusEndEpochMs,
            routines = routines,
            quotaExhaustedPackages = quotaExhaustedPackages,
            nowEpochMs = nowEpochMs,
            nowDateTime = nowDateTime
        )
    }

    private fun resolveDisplayLabel(pkg: String): String =
        BlockTarget.forAppPackage(pkg)?.getDisplayName(this) ?: pkg

    private fun markNotificationKeySeen(key: String?): Boolean {
        if (key.isNullOrBlank()) return true
        synchronized(seenNotificationKeys) {
            if (!seenNotificationKeys.add(key)) return false
            if (seenNotificationKeys.size > MAX_SEEN_KEYS) {
                val iterator = seenNotificationKeys.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
            return true
        }
    }

    companion object {
        private const val MAX_SEEN_KEYS = 256
        private val activeInstanceRef =
            AtomicReference<WeakReference<ShortBlockerNotificationListenerService>?>(null)

        fun triggerSyncIfConnected() {
            val instance = activeInstanceRef.get()?.get() ?: return
            if (!instance.isListenerConnected) return
            instance.postSyncAndFlush()
        }
    }
}
