package com.shortblocker.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.shortblocker.app.R
import com.shortblocker.app.data.ActiveBlockDecision
import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.data.BlockerStatsPreferences
import com.shortblocker.app.data.DailyQuotaPreferences
import com.shortblocker.app.data.FocusScheduleEngine
import com.shortblocker.app.data.FocusSchedulePreferences
import com.shortblocker.app.data.Routine
import com.shortblocker.app.data.SessionTimeAccumulator
import java.lang.ref.WeakReference
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Low-overhead [AccessibilityService] for blocking, quota enforcement, and session/scroll stats:
 * - Restricts `serviceInfo.packageNames` strictly to built-in and user-selected target packages (never null or wildcard).
 * - Blocks enabled generic apps and TikTok on `TYPE_WINDOW_STATE_CHANGED` via `GLOBAL_ACTION_HOME`.
 * - Intercepts Instagram Reels and YouTube Shorts using context-aware navigation
 *   (in-place Home tab switch on dedicated tabs vs `GLOBAL_ACTION_BACK` on stacked players),
 *   and intercepts YouTube standard (long-form) videos independently via `GLOBAL_ACTION_BACK`.
 * - Tracks unblocked active sessions with an exact quota expiry timer and a 5s watchdog
 *   active only while a session is running.
 */
class ShortBlockerAccessibilityService : AccessibilityService() {

    private data class ActiveSession(
        val target: BlockTarget,
        val packageName: String,
        var lastFlushedElapsedMs: Long,
        var lastObservedDate: LocalDate,
        var inactiveSinceElapsedMs: Long = 0L,
        var systemUiOrNullSinceElapsedMs: Long = 0L
    )

    private lateinit var preferences: BlockerPreferences
    private lateinit var statsPreferences: BlockerStatsPreferences
    private lateinit var focusPreferences: FocusSchedulePreferences
    private lateinit var quotaPreferences: DailyQuotaPreferences

    @Volatile
    private var selectedAppPackages: Set<String> = emptySet()

    @Volatile
    private var manualStates: Map<BlockTarget, Boolean> = emptyMap()

    @Volatile
    private var focusEndEpochMs = 0L

    @Volatile
    private var routines: List<Routine> = emptyList()

    @Volatile
    private var subscribedTargets: Set<BlockTarget> = emptySet()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeToast: Toast? = null
    private val sessionAlertPlanner = SessionAlertPlanner()

    private val lastRedirectElapsedByTarget = HashMap<BlockTarget, Long>()
    private val lastScrollElapsedByTarget = HashMap<BlockTarget, Long>()
    private val sessionTimeAccumulator = SessionTimeAccumulator()

    private var lastInstagramActivityClass: String? = null
    private var sawInstagramNonReelsScreen = false
    private var consecutiveInstagramBackAttempts = 0
    private var consecutiveYoutubeBackAttempts = 0
    private var lastFacebookActivityClass: String? = null

    private var activeSession: ActiveSession? = null
    private var isFlushingOrHandlingExpiry = false
    private var isScreenOffReceiverRegistered = false

    @Volatile
    private var isServiceConnected = false

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (!isServiceConnected) return@OnSharedPreferenceChangeListener
            if (BlockerSelectors.shouldIgnorePreferenceKey(key)) return@OnSharedPreferenceChangeListener
            if (Looper.myLooper() == Looper.getMainLooper()) {
                syncPreferencesAndServiceFilter()
            } else {
                mainHandler.post {
                    if (isServiceConnected) {
                        syncPreferencesAndServiceFilter()
                    }
                }
            }
        }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isServiceConnected) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> flushAndEndSession()
                Intent.ACTION_USER_PRESENT -> handleUserPresent()
            }
        }
    }

    private val pomodoroExpiryRunnable: Runnable = Runnable {
        if (!isServiceConnected) return@Runnable
        val now = System.currentTimeMillis()
        val endEpochMs = focusEndEpochMs
        if (endEpochMs > 0L && now >= endEpochMs) {
            focusEndEpochMs = 0L
            if (::focusPreferences.isInitialized) {
                focusPreferences.stopPomodoro()
            }
            syncPreferencesAndServiceFilter()
        } else if (endEpochMs > now) {
            schedulePomodoroExpiry(endEpochMs, now)
        }
    }

    private val quotaExpiryRunnable: Runnable = Runnable {
        if (!isServiceConnected) return@Runnable
        val session = activeSession ?: return@Runnable
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager != null && !powerManager.isInteractive) {
            flushAndEndSession()
            return@Runnable
        }
        isFlushingOrHandlingExpiry = true
        try {
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val nowDateTime = LocalDateTime.now()
            val nowEpochMs = System.currentTimeMillis()
            val today = nowDateTime.toLocalDate()
            val effectiveElapsedMs = BlockerSelectors.resolveEffectiveSessionEndElapsedMs(
                nowElapsedMs = nowElapsedMs,
                inactiveSinceElapsedMs = session.inactiveSinceElapsedMs,
                systemUiOrNullSinceElapsedMs = session.systemUiOrNullSinceElapsedMs
            )
            val trimmedGraceMs = (nowElapsedMs - effectiveElapsedMs).coerceAtLeast(0L)
            val effectiveEpochMs = (nowEpochMs - trimmedGraceMs).coerceAtLeast(0L)
            flushSessionElapsed(session, effectiveElapsedMs, nowDateTime, effectiveEpochMs)
            if (!::quotaPreferences.isInitialized) {
                clearActiveSessionOnly()
                return@Runnable
            }
            if (!quotaPreferences.isQuotaExhausted(session.target, today)) {
                session.lastObservedDate = today
                if (trimmedGraceMs > 0L) {
                    mainHandler.postDelayed(quotaExpiryRunnable, WATCHDOG_INTERVAL_MS)
                } else {
                    scheduleSessionTimers(session, nowElapsedMs, nowDateTime, nowEpochMs)
                }
                return@Runnable
            }

            clearActiveSessionOnly()
            val decision = evaluateTargetBlock(session.target, nowDateTime = nowDateTime)
            if (!decision.isBlocked) return@Runnable

            val root = rootInActiveWindow
            if (root == null) {
                if (!session.target.isSurgical) {
                    executeGlobalAppBlockWithoutRoot(session.target, decision, nowElapsedMs)
                }
                return@Runnable
            }
            try {
                val currentPkg = root.packageName?.toString()
                if (currentPkg == null) {
                    if (!session.target.isSurgical) {
                        executeGlobalAppBlockWithoutRoot(session.target, decision, nowElapsedMs)
                    }
                    return@Runnable
                }
                if (!isStillInTargetSession(session.target, currentPkg, root)) {
                    return@Runnable
                }
                executeBlockFromForeground(session.target, root, decision)
            } finally {
                root.safeRecycle()
            }
        } finally {
            isFlushingOrHandlingExpiry = false
        }
    }

    private val preWarningRunnable = Runnable {
        if (!isServiceConnected) return@Runnable
        val session = activeSession ?: return@Runnable
        if (session.target.supportsScrolls) return@Runnable
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowDateTime = LocalDateTime.now()
        val nowEpochMs = System.currentTimeMillis()
        val deadline = computeNearestSessionDeadline(session, nowElapsedMs, nowDateTime) ?: return@Runnable
        if (!SessionAlertPlanner.isPreWarningDue(deadline)) {
            schedulePreWarningForSession(session, nowElapsedMs, nowDateTime, nowEpochMs)
            return@Runnable
        }
        val deadlineEpochMs = nowEpochMs + deadline.remainingMs
        if (!sessionAlertPlanner.shouldFirePreWarning(session.target.key, deadline.kind, deadlineEpochMs)) {
            return@Runnable
        }
        val localized = createLocalizedContext()
        val targetLabel = session.target.getDisplayName(localized)
        val message = when (deadline.kind) {
            SessionAlertPlanner.DeadlineKind.QUOTA ->
                localized.getString(R.string.blocker_toast_prewarning_quota_format, targetLabel)

            SessionAlertPlanner.DeadlineKind.ROUTINE ->
                localized.getString(R.string.blocker_toast_prewarning_routine_format, targetLabel)
        }
        showTextToast(message, localized)
        sessionAlertPlanner.recordPreWarningFired(
            targetKey = session.target.key,
            kind = deadline.kind,
            deadlineEpochMs = deadlineEpochMs,
            nowElapsedMs = nowElapsedMs
        )
    }

    private val milestoneRunnable = Runnable {
        if (!isServiceConnected) return@Runnable
        val session = activeSession ?: return@Runnable
        if (!session.target.supportsScrolls || !::quotaPreferences.isInitialized) return@Runnable
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowDateTime = LocalDateTime.now()
        val today = nowDateTime.toLocalDate()
        flushSessionElapsed(session, nowElapsedMs, nowDateTime)

        val limitMinutes = quotaPreferences.getDailyLimitMinutes(session.target, today.dayOfWeek)
        val remainingQuotaMs = computeEffectiveRemainingQuotaMs(session, nowElapsedMs, nowDateTime)
        if (limitMinutes > 0 && remainingQuotaMs != null && remainingQuotaMs > 0L) {
            val limitMs = limitMinutes.toLong() * 60_000L
            val due = sessionAlertPlanner.consumeDueMilestone(
                date = today,
                targetKey = session.target.key,
                limitMs = limitMs,
                remainingMs = remainingQuotaMs,
                nowElapsedMs = nowElapsedMs
            )
            if (due != null) {
                val localized = createLocalizedContext()
                val targetLabel = session.target.getDisplayName(localized)
                val formattedRemaining = FocusScheduleEngine.formatRemainingDuration(
                    context = localized,
                    remainingMs = due.thresholdRemainingMs
                )
                val message = localized.getString(
                    R.string.blocker_toast_milestone_format,
                    targetLabel,
                    formattedRemaining,
                    due.percent
                )
                showTextToast(message, localized)
                sessionAlertPlanner.recordToastShown(session.target.key, nowElapsedMs)
            }
            scheduleMilestoneForSession(session, nowElapsedMs, nowDateTime)
        }
    }

    private val sessionWatchdogRunnable = Runnable {
        if (!isServiceConnected) return@Runnable
        val session = activeSession ?: return@Runnable
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager != null && !powerManager.isInteractive) {
            flushAndEndSession()
            return@Runnable
        }

        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowDateTime = LocalDateTime.now()
        val today = nowDateTime.toLocalDate()
        val dayChanged = today != session.lastObservedDate
        val shouldPeriodicFlush =
            (nowElapsedMs - session.lastFlushedElapsedMs) >= PERIODIC_FLUSH_INTERVAL_MS

        val root = rootInActiveWindow
        if (root == null) {
            val decision = evaluateTargetBlock(session.target, nowDateTime = nowDateTime)
            if (decision.isBlocked) {
                flushAndEndSession()
                if (!session.target.isSurgical) {
                    executeGlobalAppBlockWithoutRoot(session.target, decision, nowElapsedMs)
                }
            } else {
                handleBoundedNullOrSystemUiGrace(session, nowElapsedMs, nowDateTime)
            }
            return@Runnable
        }

        try {
            val currentPkg = root.packageName?.toString()
            if (currentPkg == SYSTEM_UI_PACKAGE) {
                val decision = evaluateTargetBlock(session.target, nowDateTime = nowDateTime)
                if (decision.isBlocked) {
                    flushAndEndSession()
                } else {
                    handleBoundedNullOrSystemUiGrace(session, nowElapsedMs, nowDateTime)
                }
                return@Runnable
            }

            session.systemUiOrNullSinceElapsedMs = 0L

            val stillInTarget =
                currentPkg != null && isStillInTargetSession(session.target, currentPkg, root)

            // Full-app priority check during an active surgical session: if a full-app block
            // (e.g. routine, quota, Pomodoro) just became active on the same package, enforce it immediately.
            if (currentPkg != null && session.target.isSurgical && currentPkg in selectedAppPackages) {
                val fullAppTarget = BlockTarget.forAppPackage(currentPkg)
                if (fullAppTarget != null) {
                    val fullDecision = evaluateTargetBlock(fullAppTarget, nowDateTime = nowDateTime)
                    if (BlockerSelectors.resolvePackageEnforcementAction(true, fullDecision) ==
                        PackageEnforcementAction.BLOCK_FULL_APP
                    ) {
                        flushAndEndSession()
                        executeBlockFromForeground(fullAppTarget, root, fullDecision)
                        return@Runnable
                    }
                }
            }

            if (!stillInTarget) {
                val sameSurgicalApp = currentPkg == session.packageName && session.target.isSurgical
                val confirmedNonTarget = sameSurgicalApp && when (session.target) {
                    BlockTarget.InstagramReels -> isConfirmedNonInstagramReelsScreen(root)
                    BlockTarget.YoutubeShorts ->
                        isConfirmedNonYoutubeVideoScreen(root, isYoutubeShortsTabSelected(root)) ||
                            isYoutubeLongVideoActive(root, shortsAlreadyCheckedFalse = true)

                    BlockTarget.YoutubeVideos ->
                        isYoutubeShortsActive(root) ||
                            isConfirmedNonYoutubeVideoScreen(root, isShortsTabSelected = false)

                    BlockTarget.TikTok ->
                        inspectTikTokScreen(root, currentPkg ?: session.packageName) ==
                            TikTokFeedScreenState.ALLOWED_SCREEN

                    BlockTarget.SnapchatSpotlight ->
                        inspectSnapchatScreen(root) == SnapchatScreenState.ALLOWED_SCREEN

                    BlockTarget.FacebookReels ->
                        inspectFacebookScreen(root, currentPkg ?: session.packageName) ==
                            FacebookScreenState.ALLOWED_SCREEN

                    is BlockTarget.GenericApp -> false
                }
                if (sameSurgicalApp && !confirmedNonTarget) {
                    if (session.inactiveSinceElapsedMs == 0L) {
                        session.inactiveSinceElapsedMs = nowElapsedMs
                    }
                    if ((nowElapsedMs - session.inactiveSinceElapsedMs) >= TRANSIENT_INACTIVE_GRACE_MS) {
                        val inactiveSince = session.inactiveSinceElapsedMs
                        val elapsedSinceInactive = (nowElapsedMs - inactiveSince).coerceAtLeast(0L)
                        val endEpochMs = (System.currentTimeMillis() - elapsedSinceInactive).coerceAtLeast(0L)
                        clearActiveSessionOnly()
                        flushSessionElapsed(
                            session = session,
                            nowElapsedMs = inactiveSince,
                            nowDateTime = nowDateTime,
                            nowEpochMs = endEpochMs
                        )
                        return@Runnable
                    }
                    scheduleWatchdog()
                    return@Runnable
                }
                flushAndEndSession()
                return@Runnable
            }
            session.inactiveSinceElapsedMs = 0L

            if (dayChanged || shouldPeriodicFlush) {
                flushSessionElapsed(session, nowElapsedMs, nowDateTime)
                if (dayChanged) {
                    session.lastObservedDate = today
                    scheduleSessionTimers(session, nowElapsedMs, nowDateTime)
                }
            }

            val decision = evaluateTargetBlock(session.target, nowDateTime = nowDateTime)
            if (decision.isBlocked) {
                flushAndEndSession()
                executeBlockFromForeground(session.target, root, decision)
                return@Runnable
            }

            scheduleWatchdog()
        } finally {
            root.safeRecycle()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        unregisterPrefListener()
        unregisterScreenOffReceiver()
        preferences = BlockerPreferences(this)
        statsPreferences = BlockerStatsPreferences(this)
        focusPreferences = FocusSchedulePreferences(this)
        quotaPreferences = DailyQuotaPreferences(this)
        preferences.registerListener(preferenceListener)
        focusPreferences.registerListener(preferenceListener)
        quotaPreferences.registerListener(preferenceListener)
        registerScreenOffReceiver()
        isServiceConnected = true
        activeInstanceRef.set(WeakReference(this))
        syncPreferencesAndServiceFilter()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanupOnTeardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanupOnTeardown()
        super.onDestroy()
    }

    private fun handleBoundedNullOrSystemUiGrace(
        session: ActiveSession,
        nowElapsedMs: Long,
        nowDateTime: LocalDateTime
    ) {
        if (session.systemUiOrNullSinceElapsedMs == 0L) {
            session.systemUiOrNullSinceElapsedMs = nowElapsedMs
            scheduleWatchdog()
            return
        }
        if (BlockerSelectors.hasWatchdogGraceExpired(
                graceStartedElapsedMs = session.systemUiOrNullSinceElapsedMs,
                nowElapsedMs = nowElapsedMs,
                graceDurationMs = SYSTEM_UI_OR_NULL_GRACE_MS
            )
        ) {
            val graceStart = session.systemUiOrNullSinceElapsedMs
            val elapsedSinceGraceStart = (nowElapsedMs - graceStart).coerceAtLeast(0L)
            val endEpochMs = (System.currentTimeMillis() - elapsedSinceGraceStart).coerceAtLeast(0L)
            clearActiveSessionOnly()
            flushSessionElapsed(
                session = session,
                nowElapsedMs = graceStart,
                nowDateTime = nowDateTime,
                nowEpochMs = endEpochMs
            )
            return
        }
        scheduleWatchdog()
    }

    private fun cleanupOnTeardown() {
        isServiceConnected = false
        val currentRef = activeInstanceRef.get()
        if (currentRef?.get() === this) {
            activeInstanceRef.compareAndSet(currentRef, null)
        }
        flushAndEndSession()
        if (::statsPreferences.isInitialized) {
            statsPreferences.recordProtectionState(isProtectionActive = false)
        }
        sessionTimeAccumulator.clear()
        sessionAlertPlanner.reset()
        unregisterPrefListener()
        unregisterScreenOffReceiver()
        clearPendingToast()
        mainHandler.removeCallbacksAndMessages(null)
        lastInstagramActivityClass = null
        sawInstagramNonReelsScreen = false
        consecutiveInstagramBackAttempts = 0
        consecutiveYoutubeBackAttempts = 0
        lastFacebookActivityClass = null
        lastRedirectElapsedByTarget.clear()
        lastScrollElapsedByTarget.clear()
        selectedAppPackages = emptySet()
        manualStates = emptyMap()
        subscribedTargets = emptySet()
    }

    private fun registerScreenOffReceiver() {
        if (isScreenOffReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenOffReceiverRegistered = true
    }

    private fun unregisterScreenOffReceiver() {
        if (!isScreenOffReceiverRegistered) return
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered.
        } finally {
            isScreenOffReceiverRegistered = false
        }
    }

    private fun unregisterPrefListener() {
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

    override fun onInterrupt() {
        // Nothing to interrupt.
    }

    /**
     * Updates cached flags, keeps `serviceInfo.packageNames` strictly bounded to target packages,
     * toggles scroll event delivery, and updates the active quota timer if a session is running.
     */
    private fun syncPreferencesAndServiceFilter() {
        if (!::preferences.isInitialized) return

        val loadedSelectedList = preferences.getSelectedAppPackages()
        val loadedSelectedSet = loadedSelectedList.toSet()
        val activeTargets = BlockTarget.builtInSpecialTargets +
            loadedSelectedList.mapNotNull { BlockTarget.forAppPackage(it) }
        val loadedManualStates = preferences.getAllManualStates(activeTargets)
        val passiveStatsTracking = preferences.isPassiveStatsTrackingEnabled()

        selectedAppPackages = loadedSelectedSet
        manualStates = loadedManualStates

        val loadedRoutines = if (::focusPreferences.isInitialized) {
            focusEndEpochMs = focusPreferences.getFocusEndEpochMs()
            focusPreferences.getRoutines()
        } else {
            focusEndEpochMs = 0L
            emptyList()
        }
        routines = loadedRoutines

        val loadedLimitSchedules = if (::quotaPreferences.isInitialized) {
            quotaPreferences.getAllLimitSchedules(activeTargets)
        } else {
            emptyMap()
        }

        val nowEpochMs = System.currentTimeMillis()
        if (focusEndEpochMs > 0L && nowEpochMs >= focusEndEpochMs) {
            focusEndEpochMs = 0L
            if (::focusPreferences.isInitialized) {
                focusPreferences.stopPomodoro()
            }
        }
        val pomodoroActive = focusEndEpochMs > nowEpochMs
        mainHandler.removeCallbacks(pomodoroExpiryRunnable)
        if (pomodoroActive) {
            schedulePomodoroExpiry(focusEndEpochMs, nowEpochMs)
        }
        val subscription = BlockerSelectors.resolveServiceSubscription(
            selectedAppPackages = loadedSelectedList,
            manualStates = loadedManualStates,
            routines = loadedRoutines,
            limitSchedules = loadedLimitSchedules,
            pomodoroActive = pomodoroActive,
            passiveStatsTracking = passiveStatsTracking
        )
        subscribedTargets = subscription.subscribedTargets

        if (::statsPreferences.isInitialized) {
            statsPreferences.recordProtectionState(
                isProtectionActive = subscription.hasAnyActiveProtection,
                nowEpochMs = nowEpochMs
            )
        }

        val currentTarget = activeSession?.target
        if (currentTarget != null &&
            ((currentTarget is BlockTarget.GenericApp && currentTarget.packageName !in loadedSelectedSet) ||
                currentTarget !in subscription.subscribedTargets)
        ) {
            flushAndEndSession()
        }

        if (!isFlushingOrHandlingExpiry) {
            val currentSession = activeSession
            if (currentSession != null) {
                scheduleSessionTimers(currentSession)
            } else {
                cancelSessionAlertRunnables()
            }
        }

        val info = serviceInfo ?: return
        val desiredPackages = subscription.packageNames
        val desiredEventTypes = subscription.eventTypes
        val desiredFlags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS

        val currentPackages = info.packageNames
        if (currentPackages == null ||
            !currentPackages.contentEquals(desiredPackages) ||
            info.eventTypes != desiredEventTypes ||
            info.flags != desiredFlags
        ) {
            info.packageNames = desiredPackages
            info.eventTypes = desiredEventTypes
            info.flags = desiredFlags
            serviceInfo = info
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !isServiceConnected) return

        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        val packageName = event.packageName?.toString() ?: return

        val currentSession = activeSession
        if (currentSession != null &&
            eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            !isTransientWidgetClass(event.className) &&
            !BlockerSelectors.doesPackageMatchTarget(packageName, currentSession.target)
        ) {
            flushAndEndSession()
        }

        // 1. Deterministic full-app priority for any selected app (including Instagram, TikTok, Snapchat, Facebook).
        val isFullAppSelected = packageName in selectedAppPackages
        val fullAppTarget = if (isFullAppSelected) BlockTarget.forAppPackage(packageName) else null
        if (fullAppTarget != null) {
            val fullAppDecision = evaluateTargetBlock(fullAppTarget)
            if (BlockerSelectors.resolvePackageEnforcementAction(true, fullAppDecision) ==
                PackageEnforcementAction.BLOCK_FULL_APP
            ) {
                handleBlockedFullAppEvent(eventType, packageName, event.className, event.contentChangeTypes, fullAppTarget, fullAppDecision)
                return
            }
        }

        // 2. Surgical TikTok Feed (Accueil, Amis, and fullscreen DM video overlays).
        if (BlockerSelectors.isTikTokPackage(packageName)) {
            handleTikTokEvent(event, eventType, packageName, fullAppTarget)
            return
        }

        // 3. Surgical Instagram Reels.
        if (packageName == BlockerSelectors.PACKAGE_INSTAGRAM) {
            handleInstagramEvent(event, eventType, packageName, fullAppTarget)
            return
        }

        // 4. Surgical Snapchat Spotlight.
        if (BlockerSelectors.isSnapchatPackage(packageName)) {
            handleSnapchatEvent(event, eventType, packageName, fullAppTarget)
            return
        }

        // 5. Surgical Facebook Reels.
        if (BlockerSelectors.isFacebookPackage(packageName)) {
            handleFacebookEvent(event, eventType, packageName, fullAppTarget)
            return
        }

        // 6. YouTube (Shorts and standard long-form videos handled independently).
        if (packageName == BlockerSelectors.PACKAGE_YOUTUBE) {
            handleYoutubeEvent(event, eventType, packageName)
            return
        }

        // 7. Standard generic apps (session tracking when unblocked).
        if (fullAppTarget != null) {
            handleUnblockedGenericAppEvent(eventType, packageName, event.className, fullAppTarget)
        }
    }

    private fun handleUserPresent() {
        if (!isServiceConnected) return
        val root = rootInActiveWindow ?: return
        try {
            val currentPkg = root.packageName?.toString() ?: return
            if (currentPkg in selectedAppPackages) {
                val fullAppTarget = BlockTarget.forAppPackage(currentPkg)
                if (fullAppTarget != null) {
                    val fullDecision = evaluateTargetBlock(fullAppTarget)
                    if (BlockerSelectors.resolvePackageEnforcementAction(true, fullDecision) ==
                        PackageEnforcementAction.BLOCK_FULL_APP
                    ) {
                        flushAndEndSession()
                        val now = SystemClock.elapsedRealtime()
                        if (!isTargetInCooldown(fullAppTarget, now)) {
                            executeBlockFromForeground(fullAppTarget, root, fullDecision)
                        }
                        return
                    }
                }
            }
            val target = resolveActiveForegroundTarget(currentPkg, root) ?: return
            val decision = evaluateTargetBlock(target)
            if (decision.isBlocked) {
                flushAndEndSession()
                val now = SystemClock.elapsedRealtime()
                if (!isTargetInCooldown(target, now)) {
                    executeBlockFromForeground(target, root, decision)
                }
            } else if (target in subscribedTargets) {
                startOrContinueSession(target, currentPkg)
            }
        } finally {
            root.safeRecycle()
        }
    }

    private fun resolveActiveForegroundTarget(
        currentPackage: String,
        root: AccessibilityNodeInfo
    ): BlockTarget? {
        if (currentPackage == BlockerSelectors.PACKAGE_YOUTUBE) {
            return when {
                isYoutubeShortsActive(root) -> BlockTarget.YoutubeShorts
                isYoutubeLongVideoActive(root, shortsAlreadyCheckedFalse = true) -> BlockTarget.YoutubeVideos
                else -> null
            }
        }
        val surgical = BlockerSelectors.surgicalTargetForPackage(currentPackage)
        if (surgical != null && isStillInTargetSession(surgical, currentPackage, root)) {
            return surgical
        }
        if (currentPackage in selectedAppPackages) {
            return BlockTarget.forAppPackage(currentPackage)
        }
        return null
    }

    private fun handleBlockedFullAppEvent(
        eventType: Int,
        packageName: String,
        className: CharSequence?,
        contentChangeTypes: Int,
        appTarget: BlockTarget.GenericApp,
        decision: ActiveBlockDecision
    ) {
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isTransientWidgetClass(className)) return
            flushAndEndSession()
            val now = SystemClock.elapsedRealtime()
            if (isTargetInCooldown(appTarget, now)) return
            markTargetRedirect(appTarget, now)
            performGlobalAction(GLOBAL_ACTION_HOME)
            recordBlockSafely(appTarget)
            showBriefBlockToast(appTarget, decision)
            return
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (isIgnorableContentTick(contentChangeTypes, className)) return
            val now = SystemClock.elapsedRealtime()
            if (isTargetInCooldown(appTarget, now)) return
            val root = rootInActiveWindow ?: return
            try {
                if (root.packageName?.toString() != packageName) return
                flushAndEndSession()
                markTargetRedirect(appTarget, now)
                performGlobalAction(GLOBAL_ACTION_HOME)
                recordBlockSafely(appTarget)
                showBriefBlockToast(appTarget, decision)
            } finally {
                root.safeRecycle()
            }
        }
    }

    private fun handleUnblockedGenericAppEvent(
        eventType: Int,
        packageName: String,
        className: CharSequence?,
        appTarget: BlockTarget.GenericApp
    ) {
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (isTransientWidgetClass(className)) return
        if (appTarget in subscribedTargets) {
            startOrContinueSession(appTarget, packageName)
        }
    }

    private fun maybeStartCompanionFullAppSession(
        fullAppTarget: BlockTarget.GenericApp?,
        packageName: String
    ) {
        if (fullAppTarget != null && fullAppTarget in subscribedTargets) {
            startOrContinueSession(fullAppTarget, packageName)
        }
    }

    private fun handleTikTokEvent(
        event: AccessibilityEvent,
        eventType: Int,
        packageName: String,
        fullAppTarget: BlockTarget.GenericApp?
    ) {
        val target = BlockTarget.TikTok
        val decision = evaluateTargetBlock(target)

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (!decision.isBlocked && target in subscribedTargets) {
                handleVideoScrollEvent(event, target, packageName)
            }
            return
        }

        val className = event.className
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            isIgnorableContentTick(event.contentChangeTypes, className)
        ) {
            return
        }

        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != packageName) return
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val screenState = inspectTikTokScreen(root, packageName)

            if (screenState != TikTokFeedScreenState.ALLOWED_SCREEN) {
                if (decision.isBlocked) {
                    if (activeSession?.target == target) {
                        flushAndEndSession()
                    }
                    if (!isTargetInCooldown(target, nowElapsedMs)) {
                        markTargetRedirect(target, nowElapsedMs)
                        performTikTokFeedBlock(root, screenState, decision)
                    }
                } else if (target in subscribedTargets) {
                    startOrContinueSession(target, packageName)
                    activeSession?.takeIf { it.target == target }?.inactiveSinceElapsedMs = 0L
                } else {
                    maybeStartCompanionFullAppSession(fullAppTarget, packageName)
                }
                return
            }

            // Allowed screen (Messages/Inbox, DM conversation chat, Profile, Create)
            val current = activeSession
            if (current != null && current.target == target) {
                flushAndEndSession()
            }
            maybeStartCompanionFullAppSession(fullAppTarget, packageName)
        } finally {
            root.safeRecycle()
        }
    }

    private fun handleInstagramEvent(
        event: AccessibilityEvent,
        eventType: Int,
        packageName: String,
        fullAppTarget: BlockTarget.GenericApp?
    ) {
        val target = BlockTarget.InstagramReels
        val decision = evaluateTargetBlock(target)

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (!decision.isBlocked && target in subscribedTargets) {
                handleVideoScrollEvent(event, target, packageName)
            }
            return
        }

        val className = event.className
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            isIgnorableContentTick(event.contentChangeTypes, className)
        ) {
            return
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (!className.isNullOrEmpty() && !isTransientWidgetClass(className)) {
                lastInstagramActivityClass = className.toString()
            }
        }

        if (decision.isBlocked) {
            val now = SystemClock.elapsedRealtime()
            if (isTargetInCooldown(target, now)) return
            val root = rootInActiveWindow ?: return
            try {
                if (root.packageName?.toString() != packageName) return
                val wasBlocked = handleInstagramBlocked(root, now, decision)
                if (!wasBlocked) {
                    maybeStartCompanionFullAppSession(fullAppTarget, packageName)
                }
            } finally {
                root.safeRecycle()
            }
            return
        }

        if (target !in subscribedTargets) {
            if (activeSession?.target == target) {
                flushAndEndSession()
            }
            maybeStartCompanionFullAppSession(fullAppTarget, packageName)
            return
        }

        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != packageName) return
            val nowElapsedMs = SystemClock.elapsedRealtime()
            if (isInstagramReelsActive(root)) {
                startOrContinueSession(target, packageName)
                activeSession?.takeIf { it.target == target }?.inactiveSinceElapsedMs = 0L
            } else {
                val current = activeSession
                if (current != null && current.target == target) {
                    val confirmedLeave =
                        (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                            !isTransientWidgetClass(className)) ||
                            isConfirmedNonInstagramReelsScreen(root)
                    handleInactiveSurgicalSession(
                        current = current,
                        confirmedLeave = confirmedLeave,
                        nowElapsedMs = nowElapsedMs,
                        onConfirmedLeave = { markInstagramNonReelsScreen(root) }
                    )
                } else {
                    markInstagramNonReelsScreen(root)
                }
                if (activeSession == null) {
                    maybeStartCompanionFullAppSession(fullAppTarget, packageName)
                }
            }
        } finally {
            root.safeRecycle()
        }
    }

    private fun handleSnapchatEvent(
        event: AccessibilityEvent,
        eventType: Int,
        packageName: String,
        fullAppTarget: BlockTarget.GenericApp?
    ) {
        val target = BlockTarget.SnapchatSpotlight
        val decision = evaluateTargetBlock(target)

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (!decision.isBlocked && target in subscribedTargets) {
                handleVideoScrollEvent(event, target, packageName)
            }
            return
        }

        val className = event.className
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            isIgnorableContentTick(event.contentChangeTypes, className)
        ) {
            return
        }

        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != packageName) return
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val screenState = inspectSnapchatScreen(root)

            if (screenState != SnapchatScreenState.ALLOWED_SCREEN) {
                if (decision.isBlocked) {
                    if (activeSession?.target == target) {
                        flushAndEndSession()
                    }
                    if (!isTargetInCooldown(target, nowElapsedMs)) {
                        markTargetRedirect(target, nowElapsedMs)
                        performSnapchatSpotlightBlock(root, screenState, decision)
                    }
                } else if (target in subscribedTargets) {
                    startOrContinueSession(target, packageName)
                    activeSession?.takeIf { it.target == target }?.inactiveSinceElapsedMs = 0L
                } else {
                    maybeStartCompanionFullAppSession(fullAppTarget, packageName)
                }
                return
            }

            val current = activeSession
            if (current != null && current.target == target) {
                flushAndEndSession()
            }
            maybeStartCompanionFullAppSession(fullAppTarget, packageName)
        } finally {
            root.safeRecycle()
        }
    }

    private fun handleFacebookEvent(
        event: AccessibilityEvent,
        eventType: Int,
        packageName: String,
        fullAppTarget: BlockTarget.GenericApp?
    ) {
        val target = BlockTarget.FacebookReels
        val decision = evaluateTargetBlock(target)

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (!decision.isBlocked && target in subscribedTargets) {
                handleVideoScrollEvent(event, target, packageName)
            }
            return
        }

        val className = event.className
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            isIgnorableContentTick(event.contentChangeTypes, className)
        ) {
            return
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            !className.isNullOrEmpty() &&
            !isTransientWidgetClass(className)
        ) {
            lastFacebookActivityClass = className.toString()
        }

        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != packageName) return
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val screenState = inspectFacebookScreen(root, packageName)

            if (screenState != FacebookScreenState.ALLOWED_SCREEN) {
                if (decision.isBlocked) {
                    if (activeSession?.target == target) {
                        flushAndEndSession()
                    }
                    if (!isTargetInCooldown(target, nowElapsedMs)) {
                        markTargetRedirect(target, nowElapsedMs)
                        performFacebookReelsBlock(root, screenState, decision)
                    }
                } else if (target in subscribedTargets) {
                    startOrContinueSession(target, packageName)
                    activeSession?.takeIf { it.target == target }?.inactiveSinceElapsedMs = 0L
                } else {
                    maybeStartCompanionFullAppSession(fullAppTarget, packageName)
                }
                return
            }

            val current = activeSession
            if (current != null && current.target == target) {
                val confirmedLeave =
                    eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                        !isTransientWidgetClass(className)
                handleInactiveSurgicalSession(
                    current = current,
                    confirmedLeave = confirmedLeave,
                    nowElapsedMs = nowElapsedMs
                )
            }
            if (activeSession == null) {
                maybeStartCompanionFullAppSession(fullAppTarget, packageName)
            }
        } finally {
            root.safeRecycle()
        }
    }

    private fun handleYoutubeEvent(
        event: AccessibilityEvent,
        eventType: Int,
        packageName: String
    ) {
        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val shortsDecision = evaluateTargetBlock(BlockTarget.YoutubeShorts)
            if (!shortsDecision.isBlocked && BlockTarget.YoutubeShorts in subscribedTargets) {
                handleVideoScrollEvent(event, BlockTarget.YoutubeShorts, packageName)
            }
            return
        }

        val className = event.className
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            isIgnorableContentTick(event.contentChangeTypes, className)
        ) {
            return
        }

        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != packageName) return

            val isShortsTabSelected = isYoutubeShortsTabSelected(root)
            val isShortsActive = isShortsTabSelected ||
                hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_SHORTS_VIEW_IDS)
            val nowElapsedMs = SystemClock.elapsedRealtime()

            if (isShortsActive) {
                if (activeSession?.target == BlockTarget.YoutubeVideos) {
                    flushAndEndSession()
                }
                val shortsDecision = evaluateTargetBlock(BlockTarget.YoutubeShorts)
                if (shortsDecision.isBlocked) {
                    if (activeSession?.target == BlockTarget.YoutubeShorts) {
                        flushAndEndSession()
                    }
                    if (!isTargetInCooldown(BlockTarget.YoutubeShorts, nowElapsedMs)) {
                        markTargetRedirect(BlockTarget.YoutubeShorts, nowElapsedMs)
                        performYoutubeShortsBlock(root, isShortsTabSelected, shortsDecision)
                    }
                } else if (BlockTarget.YoutubeShorts in subscribedTargets) {
                    startOrContinueSession(BlockTarget.YoutubeShorts, packageName)
                    activeSession?.takeIf { it.target == BlockTarget.YoutubeShorts }?.inactiveSinceElapsedMs = 0L
                }
                return
            }

            consecutiveYoutubeBackAttempts = 0

            val isLongVideoActive = isYoutubeLongVideoActive(root, shortsAlreadyCheckedFalse = true)
            if (isLongVideoActive) {
                if (activeSession?.target == BlockTarget.YoutubeShorts) {
                    flushAndEndSession()
                }
                val videosDecision = evaluateTargetBlock(BlockTarget.YoutubeVideos)
                if (videosDecision.isBlocked) {
                    if (activeSession?.target == BlockTarget.YoutubeVideos) {
                        flushAndEndSession()
                    }
                    if (!isTargetInCooldown(BlockTarget.YoutubeVideos, nowElapsedMs)) {
                        markTargetRedirect(BlockTarget.YoutubeVideos, nowElapsedMs)
                        performYoutubeVideoBlock(videosDecision)
                    }
                } else if (BlockTarget.YoutubeVideos in subscribedTargets) {
                    startOrContinueSession(BlockTarget.YoutubeVideos, packageName)
                    activeSession?.takeIf { it.target == BlockTarget.YoutubeVideos }?.inactiveSinceElapsedMs = 0L
                }
                return
            }

            val current = activeSession
            if (current != null &&
                (current.target == BlockTarget.YoutubeShorts ||
                    current.target == BlockTarget.YoutubeVideos)
            ) {
                val confirmedLeave =
                    (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                        !isTransientWidgetClass(className)) ||
                        isConfirmedNonYoutubeVideoScreen(root, isShortsTabSelected)
                handleInactiveSurgicalSession(
                    current = current,
                    confirmedLeave = confirmedLeave,
                    nowElapsedMs = nowElapsedMs
                )
            }
        } finally {
            root.safeRecycle()
        }
    }

    private fun handleInactiveSurgicalSession(
        current: ActiveSession,
        confirmedLeave: Boolean,
        nowElapsedMs: Long,
        onConfirmedLeave: () -> Unit = {}
    ) {
        if (confirmedLeave) {
            onConfirmedLeave()
            flushAndEndSession()
        } else if (current.inactiveSinceElapsedMs == 0L) {
            current.inactiveSinceElapsedMs = nowElapsedMs
        } else if ((nowElapsedMs - current.inactiveSinceElapsedMs) >= TRANSIENT_INACTIVE_GRACE_MS) {
            val inactiveSince = current.inactiveSinceElapsedMs
            val elapsedSinceInactive = (nowElapsedMs - inactiveSince).coerceAtLeast(0L)
            val endEpochMs = (System.currentTimeMillis() - elapsedSinceInactive).coerceAtLeast(0L)
            clearActiveSessionOnly()
            flushSessionElapsed(
                session = current,
                nowElapsedMs = inactiveSince,
                nowDateTime = LocalDateTime.now(),
                nowEpochMs = endEpochMs
            )
        }
    }

    private fun handleVideoScrollEvent(
        event: AccessibilityEvent,
        target: BlockTarget,
        packageName: String
    ) {
        val sourceViewId = event.source?.let { s ->
            try {
                s.viewIdResourceName
            } finally {
                s.safeRecycle()
            }
        }
        if (!BlockerSelectors.isVideoFeedScrollEvent(target, sourceViewId, event.className)) {
            return
        }
        if (activeSession?.target != target) {
            if (!isShortPlayerVisibleInRoot(packageName, target)) {
                return
            }
        }

        val now = SystemClock.elapsedRealtime()
        val lastScrollElapsed = lastScrollElapsedByTarget[target] ?: 0L
        if (lastScrollElapsed > 0L && (now - lastScrollElapsed) in 0L until BlockerSelectors.SCROLL_DEBOUNCE_MS) {
            return
        }
        lastScrollElapsedByTarget[target] = now

        val nowDateTime = LocalDateTime.now()
        val nowEpochMs = System.currentTimeMillis()
        if (::statsPreferences.isInitialized) {
            statsPreferences.recordScroll(
                target = target,
                count = 1,
                date = nowDateTime.toLocalDate(),
                hourOfDay = nowDateTime.hour,
                nowEpochMs = nowEpochMs
            )
        }
        startOrContinueSession(target, packageName)
        val current = activeSession
        if (current != null && current.target == target) {
            current.inactiveSinceElapsedMs = 0L
            if ((now - current.lastFlushedElapsedMs) >= SCROLL_FLUSH_MIN_INTERVAL_MS) {
                flushSessionElapsed(current, now, nowDateTime, nowEpochMs)
                scheduleSessionTimers(current, now, nowDateTime, nowEpochMs)
            }
        }
    }

    private fun isShortPlayerVisibleInRoot(packageName: String, target: BlockTarget): Boolean {
        val root = rootInActiveWindow ?: return false
        try {
            if (root.packageName?.toString() != packageName) return false
            return when (target) {
                BlockTarget.InstagramReels -> isInstagramReelsActive(root)
                BlockTarget.YoutubeShorts -> isYoutubeShortsActive(root)
                BlockTarget.TikTok ->
                    inspectTikTokScreen(root, packageName) != TikTokFeedScreenState.ALLOWED_SCREEN

                BlockTarget.SnapchatSpotlight ->
                    inspectSnapchatScreen(root) != SnapchatScreenState.ALLOWED_SCREEN

                BlockTarget.FacebookReels ->
                    inspectFacebookScreen(root, packageName) != FacebookScreenState.ALLOWED_SCREEN

                BlockTarget.YoutubeVideos,
                is BlockTarget.GenericApp -> false
            }
        } finally {
            root.safeRecycle()
        }
    }

    private fun schedulePomodoroExpiry(endEpochMs: Long, nowEpochMs: Long) {
        mainHandler.removeCallbacks(pomodoroExpiryRunnable)
        val delayMs = (endEpochMs - nowEpochMs).coerceAtLeast(1L)
        mainHandler.postDelayed(pomodoroExpiryRunnable, delayMs)
    }

    private fun startOrContinueSession(target: BlockTarget, packageName: String) {
        val existing = activeSession
        if (existing != null && existing.target == target) {
            if (existing.systemUiOrNullSinceElapsedMs > 0L) {
                existing.systemUiOrNullSinceElapsedMs = 0L
                scheduleSessionTimers(existing)
            }
            return
        }
        if (existing != null) {
            flushAndEndSession()
        }
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowDateTime = LocalDateTime.now()
        val nowEpochMs = System.currentTimeMillis()
        val newSession = ActiveSession(
            target = target,
            packageName = packageName,
            lastFlushedElapsedMs = nowElapsedMs,
            lastObservedDate = nowDateTime.toLocalDate()
        )
        activeSession = newSession
        maybeAnnounceOpeningAndPrimeMilestones(newSession, nowElapsedMs, nowDateTime)
        scheduleWatchdog()
        scheduleSessionTimers(newSession, nowElapsedMs, nowDateTime, nowEpochMs)
    }

    private fun flushAndEndSession() {
        val session = activeSession ?: run {
            cancelSessionAlertRunnables()
            mainHandler.removeCallbacks(sessionWatchdogRunnable)
            return
        }
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowDateTime = LocalDateTime.now()
        val nowEpochMs = System.currentTimeMillis()
        val effectiveEndElapsedMs = BlockerSelectors.resolveEffectiveSessionEndElapsedMs(
            nowElapsedMs = nowElapsedMs,
            inactiveSinceElapsedMs = session.inactiveSinceElapsedMs,
            systemUiOrNullSinceElapsedMs = session.systemUiOrNullSinceElapsedMs
        )
        val trimmedGraceMs = (nowElapsedMs - effectiveEndElapsedMs).coerceAtLeast(0L)
        val effectiveEpochMs = (nowEpochMs - trimmedGraceMs).coerceAtLeast(0L)
        clearActiveSessionOnly()
        flushSessionElapsed(
            session = session,
            nowElapsedMs = effectiveEndElapsedMs,
            nowDateTime = nowDateTime,
            nowEpochMs = effectiveEpochMs
        )
    }

    private fun clearActiveSessionOnly() {
        activeSession = null
        cancelSessionAlertRunnables()
        mainHandler.removeCallbacks(sessionWatchdogRunnable)
    }

    private fun cancelSessionAlertRunnables() {
        mainHandler.removeCallbacks(quotaExpiryRunnable)
        mainHandler.removeCallbacks(preWarningRunnable)
        mainHandler.removeCallbacks(milestoneRunnable)
    }

    private fun flushSessionElapsed(
        session: ActiveSession,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowDateTime: LocalDateTime = LocalDateTime.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val deltaMs = (nowElapsedMs - session.lastFlushedElapsedMs).coerceAtLeast(0L)
        session.lastFlushedElapsedMs = nowElapsedMs
        val deltaSeconds = sessionTimeAccumulator.addElapsedMs(session.target, deltaMs)
        if (deltaSeconds <= 0) return

        val remainderMs = sessionTimeAccumulator.pendingMs(session.target)
        val endWallMs = (nowEpochMs - remainderMs).coerceAtLeast(0L)

        val currentToday = nowDateTime.toLocalDate()
        val slices = FocusScheduleEngine.splitElapsedSecondsAcrossBoundaries(
            endEpochMs = endWallMs,
            totalSeconds = deltaSeconds
        )

        val wasFlushing = isFlushingOrHandlingExpiry
        isFlushingOrHandlingExpiry = true
        val companionFullApp = if (session.target.isSurgical && session.packageName in selectedAppPackages) {
            BlockTarget.forAppPackage(session.packageName)
        } else {
            null
        }
        try {
            for (slice in slices) {
                if (::quotaPreferences.isInitialized && !slice.date.isBefore(currentToday)) {
                    quotaPreferences.addConsumedSeconds(
                        target = session.target,
                        deltaSeconds = slice.seconds,
                        today = slice.date
                    )
                    if (companionFullApp != null &&
                        quotaPreferences.getDailyLimitMinutes(companionFullApp, slice.date.dayOfWeek) > 0
                    ) {
                        quotaPreferences.addConsumedSeconds(
                            target = companionFullApp,
                            deltaSeconds = slice.seconds,
                            today = slice.date
                        )
                    }
                }
                if (::statsPreferences.isInitialized) {
                    statsPreferences.recordTimeSeconds(
                        target = session.target,
                        deltaSeconds = slice.seconds,
                        date = slice.date,
                        hourOfDay = slice.hourOfDay,
                        nowEpochMs = nowEpochMs
                    )
                }
            }
            session.lastObservedDate = currentToday
        } finally {
            isFlushingOrHandlingExpiry = wasFlushing
        }
    }

    private fun scheduleSessionTimers(
        session: ActiveSession,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowDateTime: LocalDateTime = LocalDateTime.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        cancelSessionAlertRunnables()
        scheduleQuotaExpiryForSession(session, nowElapsedMs, nowDateTime)
        if (session.target.supportsScrolls) {
            scheduleMilestoneForSession(session, nowElapsedMs, nowDateTime)
        } else {
            schedulePreWarningForSession(session, nowElapsedMs, nowDateTime, nowEpochMs)
        }
    }

    private fun scheduleQuotaExpiryForSession(
        session: ActiveSession,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ) {
        mainHandler.removeCallbacks(quotaExpiryRunnable)
        if (!::quotaPreferences.isInitialized) return
        val today = nowDateTime.toLocalDate()
        val remainingQuotaMs = quotaPreferences.getRemainingQuotaMs(session.target, today) ?: return
        val unflushedMs = ((nowElapsedMs - session.lastFlushedElapsedMs).coerceAtLeast(0L)) +
            sessionTimeAccumulator.pendingMs(session.target)
        val quotaDelayMs = (remainingQuotaMs - unflushedMs).coerceAtLeast(0L)
        val nextMidnight = today.plusDays(1).atStartOfDay()
        val untilMidnightMs = Duration.between(nowDateTime, nextMidnight).toMillis().coerceAtLeast(1L)
        val delayMs = minOf(quotaDelayMs, untilMidnightMs)
        mainHandler.postDelayed(quotaExpiryRunnable, delayMs)
    }

    private fun schedulePreWarningForSession(
        session: ActiveSession,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowDateTime: LocalDateTime = LocalDateTime.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        mainHandler.removeCallbacks(preWarningRunnable)
        if (session.target.supportsScrolls) return
        val deadline = computeNearestSessionDeadline(session, nowElapsedMs, nowDateTime) ?: return
        val preWarning = SessionAlertPlanner.computePreWarning(deadline) ?: return
        val deadlineEpochMs = nowEpochMs + preWarning.deadlineRemainingMs
        if (!sessionAlertPlanner.shouldFirePreWarning(session.target.key, preWarning.kind, deadlineEpochMs)) {
            return
        }
        val nextMidnight = nowDateTime.toLocalDate().plusDays(1).atStartOfDay()
        val untilMidnightMs = Duration.between(nowDateTime, nextMidnight).toMillis().coerceAtLeast(1L)
        if (preWarning.delayMs < untilMidnightMs) {
            mainHandler.postDelayed(preWarningRunnable, preWarning.delayMs)
        }
    }

    private fun scheduleMilestoneForSession(
        session: ActiveSession,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ) {
        mainHandler.removeCallbacks(milestoneRunnable)
        if (!session.target.supportsScrolls || !::quotaPreferences.isInitialized) return
        val today = nowDateTime.toLocalDate()
        val limitMinutes = quotaPreferences.getDailyLimitMinutes(session.target, today.dayOfWeek)
        if (limitMinutes <= 0) return
        val remainingQuotaMs = computeEffectiveRemainingQuotaMs(session, nowElapsedMs, nowDateTime) ?: return
        if (remainingQuotaMs <= 0L) return
        val limitMs = limitMinutes.toLong() * 60_000L
        val next = sessionAlertPlanner.nextMilestone(today, session.target.key, limitMs, remainingQuotaMs)
            ?: return
        val nextMidnight = today.plusDays(1).atStartOfDay()
        val untilMidnightMs = Duration.between(nowDateTime, nextMidnight).toMillis().coerceAtLeast(1L)
        if (next.delayMs < untilMidnightMs) {
            mainHandler.postDelayed(milestoneRunnable, next.delayMs)
        }
    }

    private fun computeEffectiveRemainingQuotaMs(
        session: ActiveSession,
        nowElapsedMs: Long,
        nowDateTime: LocalDateTime
    ): Long? {
        if (!::quotaPreferences.isInitialized) return null
        val remainingQuotaMs = quotaPreferences.getRemainingQuotaMs(
            target = session.target,
            today = nowDateTime.toLocalDate()
        ) ?: return null
        val unflushedMs = ((nowElapsedMs - session.lastFlushedElapsedMs).coerceAtLeast(0L)) +
            sessionTimeAccumulator.pendingMs(session.target)
        return (remainingQuotaMs - unflushedMs).coerceAtLeast(0L)
    }

    private fun computeNearestSessionDeadline(
        session: ActiveSession,
        nowElapsedMs: Long,
        nowDateTime: LocalDateTime
    ): SessionAlertPlanner.Deadline? {
        val remainingQuotaMs = computeEffectiveRemainingQuotaMs(session, nowElapsedMs, nowDateTime)
        val nextLock = FocusScheduleEngine.findNextLockTime(session.target, routines, nowDateTime)
        val msUntilRoutine = SessionAlertPlanner.msUntilRoutineLockToday(nowDateTime, nextLock)
        return SessionAlertPlanner.nearestDeadline(remainingQuotaMs, msUntilRoutine)
    }

    private fun maybeAnnounceOpeningAndPrimeMilestones(
        session: ActiveSession,
        nowElapsedMs: Long,
        nowDateTime: LocalDateTime
    ) {
        val today = nowDateTime.toLocalDate()
        val remainingQuotaMs = computeEffectiveRemainingQuotaMs(session, nowElapsedMs, nowDateTime)
        if (session.target.supportsScrolls && ::quotaPreferences.isInitialized && remainingQuotaMs != null) {
            val limitMinutes = quotaPreferences.getDailyLimitMinutes(session.target, today.dayOfWeek)
            if (limitMinutes > 0) {
                sessionAlertPlanner.primeMilestones(
                    date = today,
                    targetKey = session.target.key,
                    limitMs = limitMinutes.toLong() * 60_000L,
                    remainingMs = remainingQuotaMs
                )
            }
        }

        val nextLock = FocusScheduleEngine.findNextLockTime(session.target, routines, nowDateTime)
        val msUntilRoutine = SessionAlertPlanner.msUntilRoutineLockToday(nowDateTime, nextLock)
        val deadline = SessionAlertPlanner.nearestDeadline(remainingQuotaMs, msUntilRoutine) ?: return
        if (!sessionAlertPlanner.canAnnounceOpening(session.target.key, nowElapsedMs)) return

        val localized = createLocalizedContext()
        val targetLabel = session.target.getDisplayName(localized)
        val formattedDuration = FocusScheduleEngine.formatRemainingDuration(localized, deadline.remainingMs)
        val message = when (deadline.kind) {
            SessionAlertPlanner.DeadlineKind.QUOTA ->
                localized.getString(
                    R.string.blocker_toast_opening_quota_format,
                    targetLabel,
                    formattedDuration
                )

            SessionAlertPlanner.DeadlineKind.ROUTINE -> {
                val lockTime = nextLock ?: nowDateTime.plusNanos(deadline.remainingMs * 1_000_000L)
                localized.getString(
                    R.string.blocker_toast_opening_routine_format,
                    targetLabel,
                    lockTime.hour,
                    lockTime.minute,
                    formattedDuration
                )
            }
        }
        showTextToast(message, localized)
        sessionAlertPlanner.recordOpeningShown(session.target.key, nowElapsedMs)
    }

    private fun executeGlobalAppBlockWithoutRoot(
        target: BlockTarget,
        decision: ActiveBlockDecision,
        nowElapsedMs: Long
    ) {
        markTargetRedirect(target, nowElapsedMs)
        performGlobalAction(GLOBAL_ACTION_HOME)
        recordBlockSafely(target)
        showBriefBlockToast(target, decision)
    }

    private fun scheduleWatchdog() {
        mainHandler.removeCallbacks(sessionWatchdogRunnable)
        if (activeSession != null) {
            mainHandler.postDelayed(sessionWatchdogRunnable, WATCHDOG_INTERVAL_MS)
        }
    }

    private fun isStillInTargetSession(
        target: BlockTarget,
        currentPackage: String,
        root: AccessibilityNodeInfo
    ): Boolean = when (target) {
        BlockTarget.InstagramReels ->
            currentPackage == BlockerSelectors.PACKAGE_INSTAGRAM && isInstagramReelsActive(root)

        BlockTarget.YoutubeShorts ->
            currentPackage == BlockerSelectors.PACKAGE_YOUTUBE && isYoutubeShortsActive(root)

        BlockTarget.YoutubeVideos ->
            currentPackage == BlockerSelectors.PACKAGE_YOUTUBE && isYoutubeLongVideoActive(root)

        BlockTarget.TikTok ->
            BlockerSelectors.isTikTokPackage(currentPackage) &&
                inspectTikTokScreen(root, currentPackage) != TikTokFeedScreenState.ALLOWED_SCREEN

        BlockTarget.SnapchatSpotlight ->
            BlockerSelectors.isSnapchatPackage(currentPackage) &&
                inspectSnapchatScreen(root) != SnapchatScreenState.ALLOWED_SCREEN

        BlockTarget.FacebookReels ->
            BlockerSelectors.isFacebookPackage(currentPackage) &&
                inspectFacebookScreen(root, currentPackage) != FacebookScreenState.ALLOWED_SCREEN

        is BlockTarget.GenericApp ->
            currentPackage in selectedAppPackages && currentPackage == target.packageName
    }

    private fun executeBlockFromForeground(
        target: BlockTarget,
        root: AccessibilityNodeInfo,
        decision: ActiveBlockDecision
    ) {
        val now = SystemClock.elapsedRealtime()
        markTargetRedirect(target, now)
        when (target) {
            BlockTarget.InstagramReels -> {
                val isReelsTabSelected = isNodeSelectedAndVisible(root, BlockerSelectors.INSTAGRAM_REELS_TAB_ID)
                performInstagramBlock(root, isReelsTabSelected, decision)
            }

            BlockTarget.YoutubeShorts -> {
                val isShortsTabSelected = isYoutubeShortsTabSelected(root)
                performYoutubeShortsBlock(root, isShortsTabSelected, decision)
            }

            BlockTarget.YoutubeVideos -> {
                performYoutubeVideoBlock(decision)
            }

            BlockTarget.TikTok -> {
                val pkg = root.packageName?.toString() ?: BlockerSelectors.PACKAGE_TIKTOK_MUSICAL
                val state = inspectTikTokScreen(root, pkg)
                performTikTokFeedBlock(root, state, decision)
            }

            BlockTarget.SnapchatSpotlight -> {
                val state = inspectSnapchatScreen(root)
                performSnapchatSpotlightBlock(root, state, decision)
            }

            BlockTarget.FacebookReels -> {
                val pkg = root.packageName?.toString() ?: BlockerSelectors.PACKAGE_FACEBOOK
                val state = inspectFacebookScreen(root, pkg)
                performFacebookReelsBlock(root, state, decision)
            }

            is BlockTarget.GenericApp -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                recordBlockSafely(target)
                showBriefBlockToast(target, decision)
            }
        }
    }

    private fun isTargetInCooldown(target: BlockTarget, nowElapsedMs: Long): Boolean =
        BlockerSelectors.isInCooldown(nowElapsedMs, lastRedirectElapsedByTarget[target] ?: 0L)

    private fun markTargetRedirect(target: BlockTarget, nowElapsedMs: Long) {
        lastRedirectElapsedByTarget[target] = nowElapsedMs
    }

    private fun isManualEnabled(target: BlockTarget): Boolean =
        manualStates[target] ?: target.defaultManualBlocked

    private fun evaluateTargetBlock(
        target: BlockTarget,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ): ActiveBlockDecision {
        val endEpochMs = focusEndEpochMs
        if (endEpochMs > 0L && nowEpochMs >= endEpochMs) {
            focusEndEpochMs = 0L
            if (::focusPreferences.isInitialized) {
                focusPreferences.stopPomodoro()
            }
            syncPreferencesAndServiceFilter()
        }
        val quotaExhausted = if (::quotaPreferences.isInitialized) {
            quotaPreferences.isQuotaExhausted(target, nowDateTime.toLocalDate())
        } else {
            false
        }
        return FocusScheduleEngine.evaluateBlock(
            target = target,
            isManualEnabled = isManualEnabled(target),
            focusEndEpochMs = focusEndEpochMs,
            routines = routines,
            isQuotaExhausted = quotaExhausted,
            nowEpochMs = nowEpochMs,
            nowDateTime = nowDateTime
        )
    }

    private fun createLocalizedContext(): Context {
        val overrideLang = if (::preferences.isInitialized) {
            preferences.getLanguageOverride()
        } else {
            null
        }
        if (overrideLang != BlockerPreferences.LANG_FR && overrideLang != BlockerPreferences.LANG_EN) {
            return this
        }
        val locale = Locale.forLanguageTag(overrideLang)
        val config = Configuration(resources.configuration)
        config.setLocale(locale)
        return createConfigurationContext(config)
    }

    private fun showBriefBlockToast(target: BlockTarget, decision: ActiveBlockDecision) {
        if (!isServiceConnected) return
        val localized = createLocalizedContext()
        val message = FocusScheduleEngine.formatBlockToastMessage(
            context = localized,
            targetLabel = target.getDisplayName(localized),
            decision = decision
        )
        sessionAlertPlanner.recordToastShown(target.key, SystemClock.elapsedRealtime())
        showTextToast(message, localized)
    }

    private fun showTextToast(message: String, localizedContext: Context = createLocalizedContext()) {
        if (!isServiceConnected) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            activeToast?.cancel()
            activeToast = Toast.makeText(localizedContext, message, Toast.LENGTH_SHORT).also {
                it.show()
            }
        } else {
            mainHandler.post {
                if (!isServiceConnected) return@post
                activeToast?.cancel()
                activeToast = Toast.makeText(localizedContext, message, Toast.LENGTH_SHORT).also {
                    it.show()
                }
            }
        }
    }

    private fun clearPendingToast() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            activeToast?.cancel()
            activeToast = null
        } else {
            val done = CountDownLatch(1)
            val posted = mainHandler.post {
                try {
                    activeToast?.cancel()
                    activeToast = null
                } finally {
                    done.countDown()
                }
            }
            if (posted) {
                try {
                    done.await(200L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }
    }

    private fun recordBlockSafely(
        target: BlockTarget,
        nowDateTime: LocalDateTime = LocalDateTime.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (::statsPreferences.isInitialized) {
            statsPreferences.recordBlock(
                target = target,
                date = nowDateTime.toLocalDate(),
                hourOfDay = nowDateTime.hour,
                nowEpochMs = nowEpochMs
            )
        }
    }

    private fun isTransientWidgetClass(className: CharSequence?): Boolean {
        if (className.isNullOrEmpty()) return false
        val name = className.toString()
        return name.startsWith("android.widget.") || name.startsWith("android.view.")
    }

    /**
     * Skips timeline/caption ticks (SeekBar, ProgressBar, pure text-only mutations)
     * that cannot represent opening or leaving a Reels or Shorts player.
     */
    private fun isIgnorableContentTick(contentChangeTypes: Int, className: CharSequence?): Boolean {
        if (className == "android.widget.ProgressBar" || className == "android.widget.SeekBar") {
            return true
        }
        return contentChangeTypes == AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT
    }

    private fun isInstagramReelsActive(root: AccessibilityNodeInfo): Boolean =
        isNodeSelectedAndVisible(root, BlockerSelectors.INSTAGRAM_REELS_TAB_ID) ||
            hasAnyVisibleNodeWithId(root, BlockerSelectors.INSTAGRAM_REELS_VIEW_IDS)

    private fun isConfirmedNonInstagramReelsScreen(root: AccessibilityNodeInfo): Boolean =
        BlockerSelectors.INSTAGRAM_HOME_TAB_IDS.any { isNodeSelectedAndVisible(root, it) } ||
            (hasAnyVisibleNodeWithId(root, INSTAGRAM_REELS_TAB_IDS) &&
                !isNodeSelectedAndVisible(root, BlockerSelectors.INSTAGRAM_REELS_TAB_ID))

    private fun isConfirmedNonYoutubeVideoScreen(
        root: AccessibilityNodeInfo,
        isShortsTabSelected: Boolean
    ): Boolean =
        hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_MINIPLAYER_VIEW_IDS) ||
            (hasAnyVisibleNodeWithId(root, YOUTUBE_PIVOT_BAR_IDS) &&
                !isShortsTabSelected &&
                !hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_WATCH_PLAYER_VIEW_IDS))

    private fun markInstagramNonReelsScreen(root: AccessibilityNodeInfo) {
        sawInstagramNonReelsScreen = true
        consecutiveInstagramBackAttempts = 0
        if (hasAnyVisibleNodeWithId(root, BlockerSelectors.INSTAGRAM_HOME_TAB_IDS)) {
            lastInstagramActivityClass = null
        }
    }

    private fun handleInstagramBlocked(
        root: AccessibilityNodeInfo,
        now: Long,
        decision: ActiveBlockDecision
    ): Boolean {
        val isReelsTabSelected = isNodeSelectedAndVisible(root, BlockerSelectors.INSTAGRAM_REELS_TAB_ID)
        val isReelsActive = isReelsTabSelected ||
            hasAnyVisibleNodeWithId(root, BlockerSelectors.INSTAGRAM_REELS_VIEW_IDS)

        if (!isReelsActive) {
            markInstagramNonReelsScreen(root)
            if (activeSession?.target == BlockTarget.INSTAGRAM_REELS) {
                flushAndEndSession()
            }
            return false
        }

        if (activeSession?.target == BlockTarget.INSTAGRAM_REELS) {
            flushAndEndSession()
        }
        markTargetRedirect(BlockTarget.INSTAGRAM_REELS, now)
        performInstagramBlock(root, isReelsTabSelected, decision)
        return true
    }

    private fun performInstagramBlock(
        root: AccessibilityNodeInfo,
        isReelsTabSelected: Boolean,
        decision: ActiveBlockDecision
    ) {
        // Case 1: Dedicated Reels tab selected -> switch to Home tab in-place (zero flash).
        if (isReelsTabSelected) {
            consecutiveInstagramBackAttempts = 0
            if (!tryClickInstagramHomeTab(root)) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            recordBlockSafely(BlockTarget.INSTAGRAM_REELS)
            showBriefBlockToast(BlockTarget.INSTAGRAM_REELS, decision)
            return
        }

        // Case 2: Cold external deep link -> click Home tab if present, else jump to Home with NO_ANIMATION.
        val isExternalEntry =
            BlockerSelectors.isExternalLinkActivity(lastInstagramActivityClass) ||
                !sawInstagramNonReelsScreen
        if (isExternalEntry) {
            consecutiveInstagramBackAttempts = 0
            if (!tryClickInstagramHomeTab(root) && !tryRelaunchInstagramHome()) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            recordBlockSafely(BlockTarget.INSTAGRAM_REELS)
            showBriefBlockToast(BlockTarget.INSTAGRAM_REELS, decision)
            return
        }

        // Case 3: Stacked Reel opened from Feed, Explore, or DM -> pop overlay cleanly via BACK first.
        if (consecutiveInstagramBackAttempts == 0) {
            consecutiveInstagramBackAttempts = 1
            performGlobalAction(GLOBAL_ACTION_BACK)
            recordBlockSafely(BlockTarget.INSTAGRAM_REELS)
            showBriefBlockToast(BlockTarget.INSTAGRAM_REELS, decision)
            return
        }

        consecutiveInstagramBackAttempts = 0
        if (!tryClickInstagramHomeTab(root) && !tryRelaunchInstagramHome()) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun tryClickInstagramHomeTab(root: AccessibilityNodeInfo): Boolean {
        for (homeId in BlockerSelectors.INSTAGRAM_HOME_TAB_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(homeId)
            if (nodes.isNotEmpty()) {
                try {
                    for (i in nodes.indices) {
                        val node = nodes[i]
                        if (node.isVisibleToUser && !node.isSelected && clickSelfOrClickableAncestor(node)) {
                            return true
                        }
                    }
                } finally {
                    nodes.recycleAll()
                }
            }
        }

        val tabBars = root.findAccessibilityNodeInfosByViewId(BlockerSelectors.INSTAGRAM_TAB_BAR_ID)
        if (tabBars.isNotEmpty()) {
            try {
                for (i in tabBars.indices) {
                    if (clickMatchingTabInSubtree(tabBars[i], BlockerSelectors.INSTAGRAM_HOME_DESCRIPTIONS)) {
                        return true
                    }
                }
            } finally {
                tabBars.recycleAll()
            }
        }
        return false
    }

    private fun tryRelaunchInstagramHome(): Boolean {
        val launchIntent = packageManager.getLaunchIntentForPackage(BlockerSelectors.PACKAGE_INSTAGRAM)
            ?: return false
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION
        )
        return try {
            startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isYoutubeShortsActive(root: AccessibilityNodeInfo): Boolean =
        isYoutubeShortsTabSelected(root) ||
            hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_SHORTS_VIEW_IDS)

    private fun isYoutubeLongVideoActive(
        root: AccessibilityNodeInfo,
        shortsAlreadyCheckedFalse: Boolean = false
    ): Boolean {
        val isShortsActive = if (shortsAlreadyCheckedFalse) false else isYoutubeShortsActive(root)
        if (isShortsActive) return false

        val hasMiniplayerVisible = hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_MINIPLAYER_VIEW_IDS)
        if (hasMiniplayerVisible) return false
        val isPivotBarVisible = hasAnyVisibleNodeWithId(root, YOUTUBE_PIVOT_BAR_IDS)

        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        val rootWidth = rootBounds.width()
        val rootHeight = rootBounds.height()

        var hasWatchPlayerVisible = false
        var isPlayerInUpperScreenWithWatchSize = false
        val playerBounds = Rect()
        for (viewId in BlockerSelectors.YOUTUBE_WATCH_PLAYER_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.isEmpty()) continue
            try {
                for (i in nodes.indices) {
                    val node = nodes[i]
                    if (!node.isVisibleToUser) continue
                    hasWatchPlayerVisible = true
                    node.getBoundsInScreen(playerBounds)
                    if (BlockerSelectors.isExpandedWatchPlayerBounds(
                            playerLeft = playerBounds.left - rootBounds.left,
                            playerTop = playerBounds.top - rootBounds.top,
                            playerRight = playerBounds.right - rootBounds.left,
                            playerBottom = playerBounds.bottom - rootBounds.top,
                            rootWidth = rootWidth,
                            rootHeight = rootHeight
                        )
                    ) {
                        isPlayerInUpperScreenWithWatchSize = true
                        break
                    }
                }
            } finally {
                nodes.recycleAll()
            }
            if (isPlayerInUpperScreenWithWatchSize) break
        }

        if (!hasWatchPlayerVisible) return false

        val hasWatchPanelVisible = hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_WATCH_PANEL_VIEW_IDS)
        val hasInlinePreviewVisible = hasAnyVisibleNodeWithId(root, BlockerSelectors.YOUTUBE_INLINE_PREVIEW_VIEW_IDS)
        val hasInlinePreviewOnly = hasInlinePreviewVisible && !hasWatchPanelVisible

        return BlockerSelectors.isYoutubeLongVideoState(
            isShortsActive = false,
            hasMiniplayerVisible = false,
            hasInlinePreviewOnly = hasInlinePreviewOnly,
            hasWatchPlayerVisible = hasWatchPlayerVisible,
            hasWatchPanelVisible = hasWatchPanelVisible,
            isPivotBarVisible = isPivotBarVisible,
            isPlayerInUpperScreenWithWatchSize = isPlayerInUpperScreenWithWatchSize
        )
    }

    private fun performYoutubeVideoBlock(decision: ActiveBlockDecision) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        recordBlockSafely(BlockTarget.YoutubeVideos)
        showBriefBlockToast(BlockTarget.YoutubeVideos, decision)
    }

    private fun performYoutubeShortsBlock(
        root: AccessibilityNodeInfo,
        isShortsTabSelected: Boolean,
        decision: ActiveBlockDecision
    ) {
        // Case 1: Dedicated Shorts tab selected in bottom pivot bar -> click Home tab in-place.
        if (isShortsTabSelected) {
            consecutiveYoutubeBackAttempts = 0
            if (!tryClickYoutubeHomeTab(root)) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            recordBlockSafely(BlockTarget.YOUTUBE_SHORTS)
            showBriefBlockToast(BlockTarget.YOUTUBE_SHORTS, decision)
            return
        }

        // Case 2: Short opened from Feed, Search, or external link -> pop player immediately via BACK.
        if (consecutiveYoutubeBackAttempts == 0) {
            consecutiveYoutubeBackAttempts = 1
            performGlobalAction(GLOBAL_ACTION_BACK)
            recordBlockSafely(BlockTarget.YOUTUBE_SHORTS)
            showBriefBlockToast(BlockTarget.YOUTUBE_SHORTS, decision)
            return
        }

        consecutiveYoutubeBackAttempts = 0
        if (!tryClickYoutubeHomeTab(root)) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun isYoutubeShortsTabSelected(root: AccessibilityNodeInfo): Boolean {
        val pivotBars = root.findAccessibilityNodeInfosByViewId(BlockerSelectors.YOUTUBE_PIVOT_BAR_ID)
        if (pivotBars.isEmpty()) return false
        try {
            for (i in pivotBars.indices) {
                if (hasSelectedTabInSubtree(pivotBars[i], BlockerSelectors.YOUTUBE_SHORTS_DESCRIPTIONS)) {
                    return true
                }
            }
            return false
        } finally {
            pivotBars.recycleAll()
        }
    }

    private fun tryClickYoutubeHomeTab(root: AccessibilityNodeInfo): Boolean {
        val pivotBars = root.findAccessibilityNodeInfosByViewId(BlockerSelectors.YOUTUBE_PIVOT_BAR_ID)
        if (pivotBars.isEmpty()) return false
        try {
            for (i in pivotBars.indices) {
                if (clickMatchingTabInSubtree(pivotBars[i], BlockerSelectors.YOUTUBE_HOME_DESCRIPTIONS)) {
                    return true
                }
            }
            return false
        } finally {
            pivotBars.recycleAll()
        }
    }

    // -------------------------------------------------------------------------
    // TikTok Feed surgical detection & blocking
    // -------------------------------------------------------------------------

    private data class TikTokBottomNavScan(
        var bottomTabsFound: Int = 0,
        var isHomeTabSelected: Boolean = false,
        var isFriendsTabSelected: Boolean = false,
        var visitedNodes: Int = 0
    )

    private fun inspectTikTokScreen(
        root: AccessibilityNodeInfo,
        packageName: String
    ): TikTokFeedScreenState {
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        val scan = TikTokBottomNavScan()
        scanTikTokBottomNav(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            remainingDepth = MAX_TIKTOK_NAV_DEPTH,
            scan = scan,
            reusableBounds = Rect()
        )
        val hasBottomNavBar = scan.bottomTabsFound >= 2
        if (hasBottomNavBar) {
            return BlockerSelectors.classifyTikTokScreenState(
                hasBottomNavBar = true,
                isHomeTabSelected = scan.isHomeTabSelected,
                isFriendsTabSelected = scan.isFriendsTabSelected,
                hasPlayerView = false,
                hasVideoContainerArea = false,
                hasVideoSeekBar = false,
                hasViewPager = false
            )
        }

        val hasPlayerView = hasVisibleNodeWithId(
            root,
            BlockerSelectors.tikTokViewId(packageName, BlockerSelectors.TIKTOK_PLAYER_VIEW_SUFFIX)
        )
        val hasVideoContainerArea = hasVisibleNodeWithId(
            root,
            BlockerSelectors.tikTokViewId(packageName, BlockerSelectors.TIKTOK_VIDEO_CONTAINER_AREA_SUFFIX)
        )
        val hasVideoSeekBar = hasVisibleNodeWithId(
            root,
            BlockerSelectors.tikTokViewId(packageName, BlockerSelectors.TIKTOK_VIDEO_SEEK_BAR_SUFFIX)
        )
        val hasViewPager = hasVisibleNodeWithId(
            root,
            BlockerSelectors.tikTokViewId(packageName, BlockerSelectors.TIKTOK_VIEWPAGER_SUFFIX)
        )

        return BlockerSelectors.classifyTikTokScreenState(
            hasBottomNavBar = false,
            isHomeTabSelected = false,
            isFriendsTabSelected = false,
            hasPlayerView = hasPlayerView,
            hasVideoContainerArea = hasVideoContainerArea,
            hasVideoSeekBar = hasVideoSeekBar,
            hasViewPager = hasViewPager
        )
    }

    private fun scanTikTokBottomNav(
        node: AccessibilityNodeInfo,
        rootTop: Int,
        rootHeight: Int,
        remainingDepth: Int,
        scan: TikTokBottomNavScan,
        reusableBounds: Rect
    ) {
        if (remainingDepth <= 0 || scan.visitedNodes >= MAX_TIKTOK_SCAN_NODES) return
        if (!node.isVisibleToUser) return
        scan.visitedNodes += 1

        val viewId = node.viewIdResourceName
        if (viewId != null && (
                viewId.endsWith(":id/tab_content") ||
                    viewId.endsWith(":id/viewpager_container") ||
                    viewId.endsWith(":id/widget_container")
                )
        ) {
            return
        }

        node.getBoundsInScreen(reusableBounds)
        if (rootHeight > 0 && reusableBounds.bottom < rootTop + (rootHeight * 75) / 100) {
            return
        }

        val inBottomStrip = BlockerSelectors.isInBottomNavBarRegion(
            nodeTop = reusableBounds.top,
            nodeBottom = reusableBounds.bottom,
            rootTop = rootTop,
            rootHeight = rootHeight
        )
        if (inBottomStrip && node.isClickable) {
            val matchedLabel = resolveNodeOrDirectChildTabLabel(node)
            if (matchedLabel != null &&
                BlockerSelectors.matchesTabLabel(matchedLabel, BlockerSelectors.TIKTOK_ALL_BOTTOM_TAB_DESCRIPTIONS)
            ) {
                scan.bottomTabsFound += 1
                val selected = node.isSelected || hasSelectedDirectChild(node)
                if (selected) {
                    if (BlockerSelectors.matchesTabLabel(matchedLabel, BlockerSelectors.TIKTOK_HOME_TAB_DESCRIPTIONS)) {
                        scan.isHomeTabSelected = true
                    } else if (BlockerSelectors.matchesTabLabel(matchedLabel, BlockerSelectors.TIKTOK_FRIENDS_TAB_DESCRIPTIONS)) {
                        scan.isFriendsTabSelected = true
                    }
                }
                return
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (scan.visitedNodes >= MAX_TIKTOK_SCAN_NODES) return
            val child = node.getChild(i) ?: continue
            try {
                scanTikTokBottomNav(
                    node = child,
                    rootTop = rootTop,
                    rootHeight = rootHeight,
                    remainingDepth = remainingDepth - 1,
                    scan = scan,
                    reusableBounds = reusableBounds
                )
            } finally {
                child.safeRecycle()
            }
        }
    }

    private fun performTikTokFeedBlock(
        root: AccessibilityNodeInfo,
        screenState: TikTokFeedScreenState,
        decision: ActiveBlockDecision
    ) {
        when (screenState) {
            TikTokFeedScreenState.MAIN_FEED_TAB -> {
                val switched = tryClickTikTokBottomTab(root, BlockerSelectors.TIKTOK_INBOX_TAB_DESCRIPTIONS) ||
                    tryClickTikTokBottomTab(root, BlockerSelectors.TIKTOK_PROFILE_TAB_DESCRIPTIONS)
                if (!switched) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }

            TikTokFeedScreenState.FULLSCREEN_VIDEO_OVERLAY -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }

            TikTokFeedScreenState.ALLOWED_SCREEN -> return
        }
        recordBlockSafely(BlockTarget.TikTok)
        showBriefBlockToast(BlockTarget.TikTok, decision)
    }

    private fun tryClickTikTokBottomTab(
        root: AccessibilityNodeInfo,
        targetDescriptions: Set<String>
    ): Boolean {
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        return clickBottomStripTab(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            targetDescriptions = targetDescriptions,
            remainingDepth = MAX_TIKTOK_NAV_DEPTH,
            skipTikTokContentSubtrees = true,
            budget = intArrayOf(MAX_TIKTOK_SCAN_NODES),
            reusableBounds = Rect()
        )
    }

    // -------------------------------------------------------------------------
    // Snapchat Spotlight surgical detection & blocking
    // -------------------------------------------------------------------------

    private fun inspectSnapchatScreen(root: AccessibilityNodeInfo): SnapchatScreenState {
        val isSpotlightTabSelected =
            BlockerSelectors.SNAPCHAT_SPOTLIGHT_TAB_IDS.any { isNodeSelectedAndVisible(root, it) } ||
                hasSelectedTabInContainers(
                    root,
                    BlockerSelectors.SNAPCHAT_NAV_BAR_IDS,
                    BlockerSelectors.SNAPCHAT_SPOTLIGHT_DESCRIPTIONS
                ) ||
                hasSelectedBottomStripTab(root, BlockerSelectors.SNAPCHAT_SPOTLIGHT_DESCRIPTIONS)

        val isSafeTabSelected =
            BlockerSelectors.SNAPCHAT_CHAT_TAB_IDS.any { isNodeSelectedAndVisible(root, it) } ||
                BlockerSelectors.SNAPCHAT_CAMERA_TAB_IDS.any { isNodeSelectedAndVisible(root, it) } ||
                hasSelectedTabInContainers(
                    root,
                    BlockerSelectors.SNAPCHAT_NAV_BAR_IDS,
                    BlockerSelectors.SNAPCHAT_SAFE_TAB_DESCRIPTIONS
                ) ||
                hasSelectedBottomStripTab(root, BlockerSelectors.SNAPCHAT_SAFE_TAB_DESCRIPTIONS)

        val hasSpotlightContainer = hasAnyVisibleNodeWithId(root, BlockerSelectors.SNAPCHAT_SPOTLIGHT_VIEW_IDS)

        return BlockerSelectors.classifySnapchatScreenState(
            isSpotlightTabSelected = isSpotlightTabSelected,
            isSafeTabSelected = isSafeTabSelected,
            hasSpotlightContainer = hasSpotlightContainer
        )
    }

    private fun performSnapchatSpotlightBlock(
        root: AccessibilityNodeInfo,
        screenState: SnapchatScreenState,
        decision: ActiveBlockDecision
    ) {
        when (screenState) {
            SnapchatScreenState.SPOTLIGHT_TAB -> {
                val switched = tryClickSnapchatTab(
                    root,
                    BlockerSelectors.SNAPCHAT_CHAT_TAB_IDS,
                    BlockerSelectors.SNAPCHAT_CHAT_DESCRIPTIONS
                ) || tryClickSnapchatTab(
                    root,
                    BlockerSelectors.SNAPCHAT_CAMERA_TAB_IDS,
                    BlockerSelectors.SNAPCHAT_CAMERA_DESCRIPTIONS
                )
                if (!switched) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }

            SnapchatScreenState.SPOTLIGHT_OVERLAY -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }

            SnapchatScreenState.ALLOWED_SCREEN -> return
        }
        recordBlockSafely(BlockTarget.SnapchatSpotlight)
        showBriefBlockToast(BlockTarget.SnapchatSpotlight, decision)
    }

    private fun tryClickSnapchatTab(
        root: AccessibilityNodeInfo,
        tabIds: Array<String>,
        descriptions: Set<String>
    ): Boolean {
        for (tabId in tabIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(tabId)
            if (nodes.isEmpty()) continue
            try {
                for (i in nodes.indices) {
                    val node = nodes[i]
                    if (node.isVisibleToUser && !node.isSelected && clickSelfOrClickableAncestor(node)) {
                        return true
                    }
                }
            } finally {
                nodes.recycleAll()
            }
        }
        for (navBarId in BlockerSelectors.SNAPCHAT_NAV_BAR_IDS) {
            val navBars = root.findAccessibilityNodeInfosByViewId(navBarId)
            if (navBars.isEmpty()) continue
            try {
                for (i in navBars.indices) {
                    if (clickMatchingTabInSubtree(navBars[i], descriptions)) {
                        return true
                    }
                }
            } finally {
                navBars.recycleAll()
            }
        }
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        return clickBottomStripTab(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            targetDescriptions = descriptions,
            remainingDepth = MAX_GENERIC_NAV_DEPTH,
            skipTikTokContentSubtrees = false,
            budget = intArrayOf(MAX_GENERIC_SCAN_NODES),
            reusableBounds = Rect()
        )
    }

    // -------------------------------------------------------------------------
    // Facebook Reels surgical detection & blocking
    // -------------------------------------------------------------------------

    private data class FacebookScreenScan(
        var mainNavTabsFound: Int = 0,
        var isReelsTabSelected: Boolean = false,
        var hasReelsLabel: Boolean = false,
        var hasCreateReelButton: Boolean = false,
        var playerActionMatches: Int = 0,
        var visitedNodes: Int = 0
    )

    private fun inspectFacebookScreen(
        root: AccessibilityNodeInfo,
        packageName: String
    ): FacebookScreenState {
        val reelsIds = BlockerSelectors.facebookViewIds(
            packageName,
            BlockerSelectors.FACEBOOK_REELS_VIEW_ID_SUFFIXES
        )
        val hasReelsPlayerContainer = hasAnyVisibleNodeWithId(root, reelsIds)
        val isReelsViewerActivity = BlockerSelectors.isFacebookReelsActivity(lastFacebookActivityClass)

        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        val scan = FacebookScreenScan()
        scanFacebookTree(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            remainingDepth = MAX_GENERIC_NAV_DEPTH,
            scan = scan,
            reusableBounds = Rect()
        )

        val hasMainNavBar = scan.mainNavTabsFound >= 2
        val hasFullscreenReelsOverlayMarkers =
            !hasMainNavBar && scan.hasReelsLabel &&
                (scan.hasCreateReelButton || scan.playerActionMatches >= 2)

        return BlockerSelectors.classifyFacebookScreenState(
            hasMainNavBar = hasMainNavBar,
            isReelsTabSelected = scan.isReelsTabSelected,
            hasReelsPlayerContainer = hasReelsPlayerContainer,
            isReelsViewerActivity = isReelsViewerActivity,
            hasFullscreenReelsOverlayMarkers = hasFullscreenReelsOverlayMarkers
        )
    }

    private fun scanFacebookTree(
        node: AccessibilityNodeInfo,
        rootTop: Int,
        rootHeight: Int,
        remainingDepth: Int,
        scan: FacebookScreenScan,
        reusableBounds: Rect
    ) {
        if (remainingDepth <= 0 || scan.visitedNodes >= MAX_FACEBOOK_SCAN_NODES) return
        if (!node.isVisibleToUser) return
        scan.visitedNodes += 1

        node.getBoundsInScreen(reusableBounds)
        val inEdgeNavStrip = rootHeight > 0 && reusableBounds.bottom > reusableBounds.top && (
            (reusableBounds.bottom - rootTop) <= (rootHeight * 22) / 100 ||
                BlockerSelectors.isInBottomNavBarRegion(
                    nodeTop = reusableBounds.top,
                    nodeBottom = reusableBounds.bottom,
                    rootTop = rootTop,
                    rootHeight = rootHeight
                )
            )

        val cd = node.contentDescription
        val text = node.text

        if (inEdgeNavStrip && (node.isClickable || node.isSelected)) {
            val isMainNav = BlockerSelectors.matchesTabLabel(cd, BlockerSelectors.FACEBOOK_MAIN_NAV_DESCRIPTIONS) ||
                BlockerSelectors.matchesTabLabel(text, BlockerSelectors.FACEBOOK_MAIN_NAV_DESCRIPTIONS)
            if (isMainNav) {
                scan.mainNavTabsFound += 1
            } else if (BlockerSelectors.matchesTabLabel(cd, BlockerSelectors.FACEBOOK_REELS_TAB_DESCRIPTIONS) ||
                BlockerSelectors.matchesTabLabel(text, BlockerSelectors.FACEBOOK_REELS_TAB_DESCRIPTIONS)
            ) {
                if (node.isSelected) {
                    scan.isReelsTabSelected = true
                }
            }
        }

        if (BlockerSelectors.matchesTabLabel(cd, BlockerSelectors.FACEBOOK_REELS_TAB_DESCRIPTIONS) ||
            BlockerSelectors.matchesTabLabel(text, BlockerSelectors.FACEBOOK_REELS_TAB_DESCRIPTIONS)
        ) {
            scan.hasReelsLabel = true
        }
        if (BlockerSelectors.matchesTabLabel(cd, BlockerSelectors.FACEBOOK_REELS_CREATE_DESCRIPTIONS) ||
            BlockerSelectors.matchesTabLabel(text, BlockerSelectors.FACEBOOK_REELS_CREATE_DESCRIPTIONS)
        ) {
            scan.hasCreateReelButton = true
        }
        if (node.isClickable && (
                BlockerSelectors.matchesTabLabel(cd, BlockerSelectors.FACEBOOK_REELS_PLAYER_ACTION_DESCRIPTIONS) ||
                    BlockerSelectors.matchesTabLabel(text, BlockerSelectors.FACEBOOK_REELS_PLAYER_ACTION_DESCRIPTIONS)
                )
        ) {
            scan.playerActionMatches += 1
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (scan.visitedNodes >= MAX_FACEBOOK_SCAN_NODES) return
            val child = node.getChild(i) ?: continue
            try {
                scanFacebookTree(
                    node = child,
                    rootTop = rootTop,
                    rootHeight = rootHeight,
                    remainingDepth = remainingDepth - 1,
                    scan = scan,
                    reusableBounds = reusableBounds
                )
            } finally {
                child.safeRecycle()
            }
        }
    }

    private fun performFacebookReelsBlock(
        root: AccessibilityNodeInfo,
        screenState: FacebookScreenState,
        decision: ActiveBlockDecision
    ) {
        when (screenState) {
            FacebookScreenState.REELS_TAB -> {
                if (!tryClickFacebookHomeTab(root)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }

            FacebookScreenState.REELS_PLAYER -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }

            FacebookScreenState.ALLOWED_SCREEN -> return
        }
        recordBlockSafely(BlockTarget.FacebookReels)
        showBriefBlockToast(BlockTarget.FacebookReels, decision)
    }

    private fun tryClickFacebookHomeTab(root: AccessibilityNodeInfo): Boolean {
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        return clickEdgeNavTab(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            targetDescriptions = BlockerSelectors.FACEBOOK_HOME_TAB_DESCRIPTIONS,
            remainingDepth = MAX_GENERIC_NAV_DEPTH,
            budget = intArrayOf(MAX_GENERIC_SCAN_NODES),
            reusableBounds = Rect()
        )
    }

    // -------------------------------------------------------------------------
    // Shared bounded navigation helpers
    // -------------------------------------------------------------------------

    private fun hasVisibleNodeWithId(root: AccessibilityNodeInfo, viewId: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
        if (nodes.isEmpty()) return false
        try {
            for (i in nodes.indices) {
                if (nodes[i].isVisibleToUser) return true
            }
            return false
        } finally {
            nodes.recycleAll()
        }
    }

    private fun hasSelectedTabInContainers(
        root: AccessibilityNodeInfo,
        containerIds: Array<String>,
        targets: Set<String>
    ): Boolean {
        for (containerId in containerIds) {
            val containers = root.findAccessibilityNodeInfosByViewId(containerId)
            if (containers.isEmpty()) continue
            try {
                for (i in containers.indices) {
                    if (hasSelectedTabInSubtree(containers[i], targets)) return true
                }
            } finally {
                containers.recycleAll()
            }
        }
        return false
    }

    private fun hasSelectedBottomStripTab(
        root: AccessibilityNodeInfo,
        targetDescriptions: Set<String>
    ): Boolean {
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        return findSelectedBottomStripTab(
            node = root,
            rootTop = rootBounds.top,
            rootHeight = rootBounds.height(),
            targetDescriptions = targetDescriptions,
            remainingDepth = MAX_GENERIC_NAV_DEPTH,
            budget = intArrayOf(MAX_GENERIC_SCAN_NODES),
            reusableBounds = Rect()
        )
    }

    private fun findSelectedBottomStripTab(
        node: AccessibilityNodeInfo,
        rootTop: Int,
        rootHeight: Int,
        targetDescriptions: Set<String>,
        remainingDepth: Int,
        budget: IntArray,
        reusableBounds: Rect
    ): Boolean {
        if (remainingDepth <= 0 || budget[0] <= 0 || !node.isVisibleToUser) return false
        budget[0] -= 1

        node.getBoundsInScreen(reusableBounds)
        if (rootHeight > 0 && reusableBounds.bottom < rootTop + (rootHeight * 75) / 100) {
            return false
        }

        val inBottomStrip = BlockerSelectors.isInBottomNavBarRegion(
            nodeTop = reusableBounds.top,
            nodeBottom = reusableBounds.bottom,
            rootTop = rootTop,
            rootHeight = rootHeight
        )
        if (inBottomStrip && (node.isSelected || hasSelectedDirectChild(node))) {
            val label = resolveNodeOrDirectChildTabLabel(node)
            if (label != null && BlockerSelectors.matchesTabLabel(label, targetDescriptions)) {
                return true
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (budget[0] <= 0) return false
            val child = node.getChild(i) ?: continue
            try {
                if (findSelectedBottomStripTab(
                        node = child,
                        rootTop = rootTop,
                        rootHeight = rootHeight,
                        targetDescriptions = targetDescriptions,
                        remainingDepth = remainingDepth - 1,
                        budget = budget,
                        reusableBounds = reusableBounds
                    )
                ) {
                    return true
                }
            } finally {
                child.safeRecycle()
            }
        }
        return false
    }

    private fun clickBottomStripTab(
        node: AccessibilityNodeInfo,
        rootTop: Int,
        rootHeight: Int,
        targetDescriptions: Set<String>,
        remainingDepth: Int,
        skipTikTokContentSubtrees: Boolean,
        budget: IntArray,
        reusableBounds: Rect
    ): Boolean {
        if (remainingDepth <= 0 || budget[0] <= 0 || !node.isVisibleToUser) return false
        budget[0] -= 1

        if (skipTikTokContentSubtrees) {
            val viewId = node.viewIdResourceName
            if (viewId != null && (
                    viewId.endsWith(":id/tab_content") ||
                        viewId.endsWith(":id/viewpager_container") ||
                        viewId.endsWith(":id/widget_container")
                    )
            ) {
                return false
            }
        }

        node.getBoundsInScreen(reusableBounds)
        if (rootHeight > 0 && reusableBounds.bottom < rootTop + (rootHeight * 75) / 100) {
            return false
        }

        val inBottomStrip = BlockerSelectors.isInBottomNavBarRegion(
            nodeTop = reusableBounds.top,
            nodeBottom = reusableBounds.bottom,
            rootTop = rootTop,
            rootHeight = rootHeight
        )
        if (inBottomStrip && !node.isSelected) {
            val label = resolveNodeOrDirectChildTabLabel(node)
            if (label != null &&
                BlockerSelectors.matchesTabLabel(label, targetDescriptions) &&
                clickSelfOrClickableAncestor(node)
            ) {
                return true
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (budget[0] <= 0) return false
            val child = node.getChild(i) ?: continue
            try {
                if (clickBottomStripTab(
                        node = child,
                        rootTop = rootTop,
                        rootHeight = rootHeight,
                        targetDescriptions = targetDescriptions,
                        remainingDepth = remainingDepth - 1,
                        skipTikTokContentSubtrees = skipTikTokContentSubtrees,
                        budget = budget,
                        reusableBounds = reusableBounds
                    )
                ) {
                    return true
                }
            } finally {
                child.safeRecycle()
            }
        }
        return false
    }

    private fun clickEdgeNavTab(
        node: AccessibilityNodeInfo,
        rootTop: Int,
        rootHeight: Int,
        targetDescriptions: Set<String>,
        remainingDepth: Int,
        budget: IntArray,
        reusableBounds: Rect
    ): Boolean {
        if (remainingDepth <= 0 || budget[0] <= 0 || !node.isVisibleToUser) return false
        budget[0] -= 1

        node.getBoundsInScreen(reusableBounds)
        val inEdgeNavStrip = rootHeight > 0 && reusableBounds.bottom > reusableBounds.top && (
            (reusableBounds.bottom - rootTop) <= (rootHeight * 22) / 100 ||
                BlockerSelectors.isInBottomNavBarRegion(
                    nodeTop = reusableBounds.top,
                    nodeBottom = reusableBounds.bottom,
                    rootTop = rootTop,
                    rootHeight = rootHeight
                )
            )
        if (inEdgeNavStrip && !node.isSelected) {
            val label = resolveNodeOrDirectChildTabLabel(node)
            if (label != null &&
                BlockerSelectors.matchesTabLabel(label, targetDescriptions) &&
                clickSelfOrClickableAncestor(node)
            ) {
                return true
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (budget[0] <= 0) return false
            val child = node.getChild(i) ?: continue
            try {
                if (clickEdgeNavTab(
                        node = child,
                        rootTop = rootTop,
                        rootHeight = rootHeight,
                        targetDescriptions = targetDescriptions,
                        remainingDepth = remainingDepth - 1,
                        budget = budget,
                        reusableBounds = reusableBounds
                    )
                ) {
                    return true
                }
            } finally {
                child.safeRecycle()
            }
        }
        return false
    }

    private fun resolveNodeOrDirectChildTabLabel(node: AccessibilityNodeInfo): CharSequence? {
        node.contentDescription?.takeIf { it.isNotBlank() }?.let { return it }
        node.text?.takeIf { it.isNotBlank() }?.let { return it }
        val count = minOf(node.childCount, 4)
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            try {
                child.contentDescription?.takeIf { it.isNotBlank() }?.let { return it }
                child.text?.takeIf { it.isNotBlank() }?.let { return it }
            } finally {
                child.safeRecycle()
            }
        }
        return null
    }

    private fun hasSelectedDirectChild(node: AccessibilityNodeInfo): Boolean {
        val count = minOf(node.childCount, 4)
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            try {
                if (child.isSelected) return true
            } finally {
                child.safeRecycle()
            }
        }
        return false
    }

    private fun hasAnyVisibleNodeWithId(root: AccessibilityNodeInfo, viewIds: Array<String>): Boolean {
        for (viewId in viewIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.isEmpty()) continue
            try {
                for (i in nodes.indices) {
                    if (nodes[i].isVisibleToUser) return true
                }
            } finally {
                nodes.recycleAll()
            }
        }
        return false
    }

    private fun isNodeSelectedAndVisible(root: AccessibilityNodeInfo, viewId: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
        if (nodes.isEmpty()) return false
        try {
            for (i in nodes.indices) {
                val node = nodes[i]
                if (node.isVisibleToUser && node.isSelected) return true
            }
            return false
        } finally {
            nodes.recycleAll()
        }
    }

    private fun hasSelectedTabInSubtree(
        container: AccessibilityNodeInfo,
        targets: Set<String>
    ): Boolean = anyDescendant(container, MAX_TAB_TREE_DEPTH) { node ->
        node.isVisibleToUser &&
            node.isSelected &&
            (BlockerSelectors.matchesTabLabel(node.contentDescription, targets) ||
                BlockerSelectors.matchesTabLabel(node.text, targets))
    }

    private fun clickMatchingTabInSubtree(
        container: AccessibilityNodeInfo,
        targets: Set<String>
    ): Boolean = anyDescendant(container, MAX_TAB_TREE_DEPTH) { node ->
        if (!node.isVisibleToUser || node.isSelected) {
            false
        } else {
            val matches = BlockerSelectors.matchesTabLabel(node.contentDescription, targets) ||
                BlockerSelectors.matchesTabLabel(node.text, targets)
            matches && clickSelfOrClickableAncestor(node)
        }
    }

    /**
     * Zero-allocation depth-bounded recursive search.
     * Lazily fetches children (Home tab is typically index 0) and recycles every child in `finally`.
     */
    private fun anyDescendant(
        parent: AccessibilityNodeInfo,
        remainingDepth: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        if (remainingDepth <= 0) return false
        val count = parent.childCount
        for (i in 0 until count) {
            val child = parent.getChild(i) ?: continue
            try {
                if (predicate(child) || anyDescendant(child, remainingDepth - 1, predicate)) {
                    return true
                }
            } finally {
                child.safeRecycle()
            }
        }
        return false
    }

    private fun clickSelfOrClickableAncestor(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable) {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        var current = node.parent
        var depth = 0
        try {
            while (current != null && depth < MAX_ANCESTOR_DEPTH) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                val next = current.parent
                current.safeRecycle()
                current = next
                depth++
            }
            return false
        } finally {
            current?.safeRecycle()
        }
    }

    private fun List<AccessibilityNodeInfo>.recycleAll() {
        for (i in indices) {
            this[i].safeRecycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun AccessibilityNodeInfo.safeRecycle() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                recycle()
            } catch (_: IllegalStateException) {
                // Already recycled by framework.
            }
        }
    }

    private fun flushActiveSessionFromUi() {
        if (!isServiceConnected) return
        flushAndEndSession()
    }

    companion object {
        private const val MAX_TAB_TREE_DEPTH = 4
        private const val MAX_ANCESTOR_DEPTH = 4
        private const val MAX_TIKTOK_NAV_DEPTH = 14
        private const val MAX_TIKTOK_SCAN_NODES = 120
        private const val MAX_GENERIC_NAV_DEPTH = 12
        private const val MAX_GENERIC_SCAN_NODES = 140
        private const val MAX_FACEBOOK_SCAN_NODES = 180
        private const val WATCHDOG_INTERVAL_MS = 5_000L
        private const val PERIODIC_FLUSH_INTERVAL_MS = 5_000L
        private const val SCROLL_FLUSH_MIN_INTERVAL_MS = 2_000L
        private const val TRANSIENT_INACTIVE_GRACE_MS = 2_500L
        private const val SYSTEM_UI_OR_NULL_GRACE_MS = 10_000L
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private val YOUTUBE_PIVOT_BAR_IDS = arrayOf(BlockerSelectors.YOUTUBE_PIVOT_BAR_ID)
        private val INSTAGRAM_REELS_TAB_IDS = arrayOf(BlockerSelectors.INSTAGRAM_REELS_TAB_ID)

        private val activeInstanceRef =
            AtomicReference<WeakReference<ShortBlockerAccessibilityService>?>(null)

        fun flushActiveSessionIfRunning() {
            val instance = activeInstanceRef.get()?.get() ?: return
            if (!instance.isServiceConnected) return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                instance.flushActiveSessionFromUi()
                return
            }
            val done = CountDownLatch(1)
            val posted = instance.mainHandler.post {
                try {
                    instance.flushActiveSessionFromUi()
                } finally {
                    done.countDown()
                }
            }
            if (posted) {
                try {
                    done.await(200L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }
    }
}
