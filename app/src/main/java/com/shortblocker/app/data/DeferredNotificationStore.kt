package com.shortblocker.app.data

import android.content.Context
import android.content.SharedPreferences
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

data class DeferredAppNotificationSummary(
    val packageName: String,
    val appLabel: String,
    val count: Int,
    val firstTimestampMs: Long,
    val lastTimestampMs: Long,
    val latestTitle: String?
)

enum class NotificationSuppressionAction {
    IGNORE,
    SUPPRESS_AND_RECORD,
    SUPPRESS_SILENTLY
}

/**
 * Pure policy for deciding which notifications should be hidden while full-app blockers are active
 * and when deferred summaries should be delivered on unlock.
 */
object BlockedNotificationPolicy {

    const val MAX_TITLE_LENGTH = 60

    /**
     * Notification categories that must NEVER be hidden (calls, alarms, navigation, active progress,
     * media transport, system/service alerts).
     */
    val EXEMPT_CATEGORIES: Set<String> = setOf(
        "call",
        "missed_call",
        "alarm",
        "navigation",
        "progress",
        "transport",
        "system",
        "service",
        "err",
        "stopwatch",
        "workout",
        "location_sharing"
    )

    fun evaluateNotification(
        featureEnabled: Boolean,
        packageName: String?,
        ownPackageName: String,
        isOngoing: Boolean,
        isGroupSummary: Boolean,
        category: String?,
        currentlyBlockedFullAppPackages: Set<String>
    ): NotificationSuppressionAction {
        if (!featureEnabled) return NotificationSuppressionAction.IGNORE
        val cleanPkg = packageName?.trim()
        if (cleanPkg.isNullOrEmpty()) return NotificationSuppressionAction.IGNORE
        if (cleanPkg == ownPackageName) return NotificationSuppressionAction.IGNORE
        if (cleanPkg in BlockTarget.STATIC_EXCLUDED_SYSTEM_PACKAGES) {
            return NotificationSuppressionAction.IGNORE
        }
        if (isOngoing) return NotificationSuppressionAction.IGNORE

        val normalizedCategory = category?.trim()?.lowercase(Locale.ROOT)
        if (normalizedCategory != null && normalizedCategory in EXEMPT_CATEGORIES) {
            return NotificationSuppressionAction.IGNORE
        }

        if (cleanPkg !in currentlyBlockedFullAppPackages) {
            return NotificationSuppressionAction.IGNORE
        }

        return if (isGroupSummary) {
            NotificationSuppressionAction.SUPPRESS_SILENTLY
        } else {
            NotificationSuppressionAction.SUPPRESS_AND_RECORD
        }
    }

    /**
     * Resolves which selected full-app packages (`BlockTarget.GenericApp`) are currently blocked
     * by manual toggle, exhausted daily quota, active routine, or active Pomodoro.
     * Surgical-only feed blockers do not hide notifications for apps that remain usable.
     */
    fun resolveCurrentlyBlockedFullAppPackages(
        selectedAppPackages: Collection<String>,
        manualStates: Map<BlockTarget, Boolean>,
        focusEndEpochMs: Long,
        routines: List<Routine>,
        quotaExhaustedPackages: Set<String>,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ): Set<String> {
        if (selectedAppPackages.isEmpty()) return emptySet()
        val blocked = LinkedHashSet<String>()
        for (rawPkg in selectedAppPackages) {
            val target = BlockTarget.forAppPackage(rawPkg) ?: continue
            val isManual = manualStates[target] ?: target.defaultManualBlocked
            val decision = FocusScheduleEngine.evaluateBlock(
                target = target,
                isManualEnabled = isManual,
                focusEndEpochMs = focusEndEpochMs,
                routines = routines,
                isQuotaExhausted = target.packageName in quotaExhaustedPackages,
                nowEpochMs = nowEpochMs,
                nowDateTime = nowDateTime
            )
            if (decision.isBlocked) {
                blocked.add(target.packageName)
            }
        }
        return blocked
    }

    /**
     * Returns packages with pending deferred summaries that are now unlocked (or all pending packages
     * when the user turns the feature off, so nothing previously deferred is silently lost).
     */
    fun resolveUnlockedPendingPackages(
        pendingPackages: Collection<String>,
        currentlyBlockedFullAppPackages: Set<String>,
        featureEnabled: Boolean
    ): List<String> {
        if (pendingPackages.isEmpty()) return emptyList()
        if (!featureEnabled) return pendingPackages.distinct()
        return pendingPackages.filter { it !in currentlyBlockedFullAppPackages }.distinct()
    }

    /**
     * Computes the earliest delay in ms until any pending blocked package might unlock via a timer
     * (Pomodoro expiry, active routine end, or midnight daily-quota reset).
     * Returns `null` when no pending package has a timed unlock (e.g. purely manual blocks, which
     * wake up immediately via preference change listener).
     */
    fun computeEarliestUnlockDelayMs(
        pendingPackages: Collection<String>,
        manualStates: Map<BlockTarget, Boolean>,
        focusEndEpochMs: Long,
        routines: List<Routine>,
        quotaExhaustedPackages: Set<String>,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ): Long? {
        if (pendingPackages.isEmpty()) return null
        var earliestDelayMs: Long? = null
        fun consider(delayMs: Long) {
            val safe = delayMs.coerceAtLeast(1_000L)
            if (earliestDelayMs == null || safe < earliestDelayMs!!) {
                earliestDelayMs = safe
            }
        }

        val nextMidnight = nowDateTime.toLocalDate().plusDays(1).atStartOfDay()
        val untilMidnightMs = Duration.between(nowDateTime, nextMidnight).toMillis().coerceAtLeast(1_000L)

        for (pkg in pendingPackages) {
            val target = BlockTarget.forAppPackage(pkg) ?: continue
            val isManual = manualStates[target] ?: target.defaultManualBlocked
            val decision = FocusScheduleEngine.evaluateBlock(
                target = target,
                isManualEnabled = isManual,
                focusEndEpochMs = focusEndEpochMs,
                routines = routines,
                isQuotaExhausted = target.packageName in quotaExhaustedPackages,
                nowEpochMs = nowEpochMs,
                nowDateTime = nowDateTime
            )
            if (!decision.isBlocked) {
                return 0L
            }
            when (decision.reason) {
                BlockReasonType.POMODORO -> {
                    decision.remainingMs?.let { consider(it + 250L) }
                }

                BlockReasonType.ROUTINE -> {
                    decision.remainingMs?.let { consider(it + 250L) }
                }

                BlockReasonType.QUOTA_EXHAUSTED -> {
                    consider(untilMidnightMs + 250L)
                }

                BlockReasonType.MANUAL, null -> {
                    // Manual unlock is detected immediately via SharedPreferences listener.
                }
            }
        }
        return earliestDelayMs
    }

    /**
     * Normalizes a short local-only notification title for the deferred recap.
     * Drops blank titles or titles identical to the app name.
     */
    fun sanitizeTitle(rawTitle: CharSequence?, appLabel: String? = null): String? {
        val raw = rawTitle?.toString() ?: return null
        val collapsed = raw
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (collapsed.isEmpty()) return null
        if (!appLabel.isNullOrBlank() && collapsed.equals(appLabel.trim(), ignoreCase = true)) {
            return null
        }
        return if (collapsed.length <= MAX_TITLE_LENGTH) {
            collapsed
        } else {
            collapsed.substring(0, MAX_TITLE_LENGTH - 3).trimEnd() + "..."
        }
    }
}

/**
 * Local-only persistence for lightweight deferred notification summaries (app, count, timestamps,
 * optional latest title). Never stores message bodies and removes each entry immediately on delivery.
 */
class DeferredNotificationStore internal constructor(
    private val store: StatsStore
) {

    constructor(context: Context) : this(
        SharedPreferencesStatsStore(
            (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    @Synchronized
    fun recordSuppressed(
        packageName: String,
        appLabel: String,
        rawTitle: CharSequence?,
        timestampMs: Long = System.currentTimeMillis()
    ): DeferredAppNotificationSummary? {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return null

        val cleanLabel = appLabel.trim().ifEmpty {
            BlockTarget.forAppPackage(cleanPkg)?.fallbackDisplayName ?: cleanPkg
        }
        val safeTimestamp = timestampMs.coerceAtLeast(0L)
        val existingCount = store.getInt(countKey(cleanPkg), 0).coerceAtLeast(0)
        val updatedCount = (existingCount.toLong() + 1L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val existingFirst = store.getLong(firstTsKey(cleanPkg), 0L)
        val updatedFirst = if (existingFirst > 0L) minOf(existingFirst, safeTimestamp) else safeTimestamp
        val existingLast = store.getLong(lastTsKey(cleanPkg), 0L)
        val updatedLast = maxOf(existingLast, safeTimestamp)

        val sanitizedTitle = BlockedNotificationPolicy.sanitizeTitle(rawTitle, cleanLabel)
        val existingTitle = store.getString(titleKey(cleanPkg), null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val updatedTitle = sanitizedTitle ?: existingTitle

        val packages = LinkedHashSet(readPackageList())
        packages.add(cleanPkg)

        store.edit {
            putString(KEY_PENDING_PACKAGES, packages.joinToString(","))
            putString(labelKey(cleanPkg), cleanLabel)
            putInt(countKey(cleanPkg), updatedCount)
            putLong(firstTsKey(cleanPkg), updatedFirst)
            putLong(lastTsKey(cleanPkg), updatedLast)
            if (updatedTitle != null) {
                putString(titleKey(cleanPkg), updatedTitle)
            } else {
                remove(titleKey(cleanPkg))
            }
        }

        return DeferredAppNotificationSummary(
            packageName = cleanPkg,
            appLabel = cleanLabel,
            count = updatedCount,
            firstTimestampMs = updatedFirst,
            lastTimestampMs = updatedLast,
            latestTitle = updatedTitle
        )
    }

    @Synchronized
    fun getPendingSummary(packageName: String): DeferredAppNotificationSummary? {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return null
        val count = store.getInt(countKey(cleanPkg), 0)
        if (count <= 0) return null
        val label = store.getString(labelKey(cleanPkg), null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: BlockTarget.forAppPackage(cleanPkg)?.fallbackDisplayName
            ?: cleanPkg
        val firstTs = store.getLong(firstTsKey(cleanPkg), 0L).coerceAtLeast(0L)
        val lastTs = store.getLong(lastTsKey(cleanPkg), firstTs).coerceAtLeast(firstTs)
        val title = store.getString(titleKey(cleanPkg), null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return DeferredAppNotificationSummary(
            packageName = cleanPkg,
            appLabel = label,
            count = count,
            firstTimestampMs = firstTs,
            lastTimestampMs = lastTs,
            latestTitle = title
        )
    }

    @Synchronized
    fun getAllPendingSummaries(): List<DeferredAppNotificationSummary> {
        val packages = readPackageList()
        if (packages.isEmpty()) return emptyList()
        return packages.mapNotNull { getPendingSummary(it) }
            .sortedByDescending { it.lastTimestampMs }
    }

    @Synchronized
    fun consumeSummaries(packages: Collection<String>): List<DeferredAppNotificationSummary> {
        if (packages.isEmpty()) return emptyList()
        val toConsume = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (toConsume.isEmpty()) return emptyList()

        val remainingPackages = LinkedHashSet(readPackageList())
        val consumed = ArrayList<DeferredAppNotificationSummary>(toConsume.size)
        for (pkg in toConsume) {
            getPendingSummary(pkg)?.let { consumed.add(it) }
            remainingPackages.remove(pkg)
        }

        store.edit {
            if (remainingPackages.isEmpty()) {
                remove(KEY_PENDING_PACKAGES)
            } else {
                putString(KEY_PENDING_PACKAGES, remainingPackages.joinToString(","))
            }
            for (pkg in toConsume) {
                remove(labelKey(pkg))
                remove(countKey(pkg))
                remove(firstTsKey(pkg))
                remove(lastTsKey(pkg))
                remove(titleKey(pkg))
            }
        }
        return consumed.sortedByDescending { it.lastTimestampMs }
    }

    @Synchronized
    fun clearAll() {
        store.edit { clear() }
    }

    private fun readPackageList(): List<String> {
        val raw = store.getString(KEY_PENDING_PACKAGES, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    companion object {
        const val PREFS_NAME = "short_blocker_deferred_notifs"
        private const val KEY_PENDING_PACKAGES = "pending_packages"
        private const val PREFIX_LABEL = "label_"
        private const val PREFIX_COUNT = "count_"
        private const val PREFIX_FIRST_TS = "first_ts_"
        private const val PREFIX_LAST_TS = "last_ts_"
        private const val PREFIX_TITLE = "title_"

        private fun labelKey(pkg: String): String = "$PREFIX_LABEL$pkg"
        private fun countKey(pkg: String): String = "$PREFIX_COUNT$pkg"
        private fun firstTsKey(pkg: String): String = "$PREFIX_FIRST_TS$pkg"
        private fun lastTsKey(pkg: String): String = "$PREFIX_LAST_TS$pkg"
        private fun titleKey(pkg: String): String = "$PREFIX_TITLE$pkg"
    }
}
