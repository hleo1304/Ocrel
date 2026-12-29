package com.shortblocker.app.service

import android.view.accessibility.AccessibilityEvent
import com.shortblocker.app.data.ActiveBlockDecision
import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.data.DailyLimitSchedule
import com.shortblocker.app.data.DailyQuotaPreferences
import com.shortblocker.app.data.Routine
import java.util.Locale

data class ServiceSubscriptionSpec(
    val packageNames: Array<String>,
    val eventTypes: Int,
    val subscribedTargets: Set<BlockTarget>,
    val hasAnyActiveProtection: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ServiceSubscriptionSpec) return false
        return packageNames.contentEquals(other.packageNames) &&
            eventTypes == other.eventTypes &&
            subscribedTargets == other.subscribedTargets &&
            hasAnyActiveProtection == other.hasAnyActiveProtection
    }

    override fun hashCode(): Int {
        var result = packageNames.contentHashCode()
        result = 31 * result + eventTypes
        result = 31 * result + subscribedTargets.hashCode()
        result = 31 * result + hasAnyActiveProtection.hashCode()
        return result
    }
}

enum class PackageEnforcementAction {
    BLOCK_FULL_APP,
    EVALUATE_SURGICAL
}

enum class TikTokFeedScreenState {
    /** Bottom nav bar is visible with Home (Accueil) or Friends (Amis) tab selected. */
    MAIN_FEED_TAB,
    /** Fullscreen video player opened without the bottom nav bar (e.g. from a DM conversation). */
    FULLSCREEN_VIDEO_OVERLAY,
    /** Allowed non-feed screen (Inbox/Messages, DM chat thread, Profile, Create, Settings). */
    ALLOWED_SCREEN
}

enum class SnapchatScreenState {
    /** Dedicated Spotlight tab is selected in the bottom navigation bar. */
    SPOTLIGHT_TAB,
    /** Fullscreen Spotlight overlay opened without bottom nav bar (e.g. shared link). */
    SPOTLIGHT_OVERLAY,
    /** Allowed Snapchat screen (Camera, Chat, Map, Stories, Snaps). */
    ALLOWED_SCREEN
}

enum class FacebookScreenState {
    /** Dedicated Reels tab is selected in Facebook's navigation bar. */
    REELS_TAB,
    /** Fullscreen Reels player is open on top of Facebook. */
    REELS_PLAYER,
    /** Allowed Facebook screen (News Feed, Groups, Marketplace, Notifications, Profile). */
    ALLOWED_SCREEN
}

/**
 * Centralized UI selectors, package identifiers, and pure matching helpers.
 */
object BlockerSelectors {

    const val PACKAGE_INSTAGRAM = BlockTarget.PACKAGE_INSTAGRAM
    const val PACKAGE_YOUTUBE = BlockTarget.PACKAGE_YOUTUBE
    const val PACKAGE_TIKTOK_MUSICAL = BlockTarget.PACKAGE_TIKTOK_MUSICAL
    const val PACKAGE_TIKTOK_TRILL = BlockTarget.PACKAGE_TIKTOK_TRILL
    const val PACKAGE_TIKTOK_GO = BlockTarget.PACKAGE_TIKTOK_GO
    val TIKTOK_PACKAGES: Set<String> = BlockTarget.TIKTOK_PACKAGES

    const val PACKAGE_SNAPCHAT = BlockTarget.PACKAGE_SNAPCHAT
    const val PACKAGE_FACEBOOK = BlockTarget.PACKAGE_FACEBOOK
    const val PACKAGE_FACEBOOK_LITE = BlockTarget.PACKAGE_FACEBOOK_LITE
    val FACEBOOK_PACKAGES: Set<String> = BlockTarget.FACEBOOK_PACKAGES

    const val PACKAGE_BRAWL_STARS = BlockTarget.PACKAGE_BRAWL_STARS
    const val PACKAGE_CLASH_OF_CLANS = BlockTarget.PACKAGE_CLASH_OF_CLANS
    const val PACKAGE_CLASH_ROYALE = BlockTarget.PACKAGE_CLASH_ROYALE

    /**
     * Non-existent sentinel package used when all switches are disabled.
     * Passing `null` or an empty array to `AccessibilityServiceInfo.packageNames`
     * causes Android's `AbstractAccessibilityServiceConnection` (`mPackageNames.isEmpty()`)
     * to listen to ALL packages on the device. Using a sentinel keeps system filtering strict.
     */
    const val IDLE_SENTINEL_PACKAGE = "com.shortblocker.app.idle"

    const val REDIRECT_COOLDOWN_MS = 550L
    const val SCROLL_DEBOUNCE_MS = 700L

    // -------------------------------------------------------------------------
    // Instagram Reels
    // -------------------------------------------------------------------------

    /**
     * Root container IDs present exclusively inside Instagram's vertical Reels player.
     * Kept minimal (root containers only) to minimize Binder IPC lookups per event.
     * Deliberately excludes `reels_tray` (the Stories bar on the Home feed).
     */
    val INSTAGRAM_REELS_VIEW_IDS = arrayOf(
        "$PACKAGE_INSTAGRAM:id/clips_viewer_view_pager",
        "$PACKAGE_INSTAGRAM:id/clips_viewer_view_pager2",
        "$PACKAGE_INSTAGRAM:id/clips_video_container",
        "$PACKAGE_INSTAGRAM:id/clips_swipe_refresh_container"
    )

    val INSTAGRAM_REELS_SCROLL_VIEW_IDS = setOf(
        "$PACKAGE_INSTAGRAM:id/clips_viewer_view_pager",
        "$PACKAGE_INSTAGRAM:id/clips_viewer_view_pager2",
        "$PACKAGE_INSTAGRAM:id/clips_video_container"
    )

    const val INSTAGRAM_REELS_TAB_ID = "$PACKAGE_INSTAGRAM:id/clips_tab"
    const val INSTAGRAM_TAB_BAR_ID = "$PACKAGE_INSTAGRAM:id/tab_bar"

    val INSTAGRAM_HOME_TAB_IDS = arrayOf(
        "$PACKAGE_INSTAGRAM:id/feed_tab"
    )

    val INSTAGRAM_HOME_DESCRIPTIONS = setOf(
        "home",
        "accueil",
        "startseite",
        "inicio",
        "página inicial"
    )

    private val INSTAGRAM_EXTERNAL_LINK_KEYWORDS = arrayOf(
        "urlhandler",
        "deeplink",
        "shorturl",
        "clipsviewer"
    )

    // -------------------------------------------------------------------------
    // YouTube Shorts & YouTube Videos
    // -------------------------------------------------------------------------

    /**
     * Root container IDs present exclusively inside YouTube's vertical Shorts player.
     */
    val YOUTUBE_SHORTS_VIEW_IDS = arrayOf(
        "$PACKAGE_YOUTUBE:id/reel_watch_player",
        "$PACKAGE_YOUTUBE:id/reel_recycler",
        "$PACKAGE_YOUTUBE:id/reel_player_page_container",
        "$PACKAGE_YOUTUBE:id/shorts_player_view_container"
    )

    val YOUTUBE_SHORTS_SCROLL_VIEW_IDS = setOf(
        "$PACKAGE_YOUTUBE:id/reel_recycler",
        "$PACKAGE_YOUTUBE:id/reel_watch_player",
        "$PACKAGE_YOUTUBE:id/reel_player_page_container"
    )

    /**
     * Player container IDs used by YouTube's standard (long-form) video watch player.
     */
    val YOUTUBE_WATCH_PLAYER_VIEW_IDS = arrayOf(
        "$PACKAGE_YOUTUBE:id/watch_player",
        "$PACKAGE_YOUTUBE:id/player_view",
        "$PACKAGE_YOUTUBE:id/watch_mdx_layout",
        "$PACKAGE_YOUTUBE:id/html5_video_player_view"
    )

    /**
     * Watch-page panel/control IDs visible during active standard video playback.
     */
    val YOUTUBE_WATCH_PANEL_VIEW_IDS = arrayOf(
        "$PACKAGE_YOUTUBE:id/watch_list",
        "$PACKAGE_YOUTUBE:id/watch_while_time_bar_view",
        "$PACKAGE_YOUTUBE:id/watch_metadata_panel",
        "$PACKAGE_YOUTUBE:id/player_control_play_pause_replay_button",
        "$PACKAGE_YOUTUBE:id/watch_player_overlay_container",
        "$PACKAGE_YOUTUBE:id/time_bar_current_time"
    )

    /**
     * Miniplayer container/control IDs visible when a YouTube video is minimized at the bottom.
     */
    val YOUTUBE_MINIPLAYER_VIEW_IDS = arrayOf(
        "$PACKAGE_YOUTUBE:id/miniplayer",
        "$PACKAGE_YOUTUBE:id/floaty_bar_controls_view",
        "$PACKAGE_YOUTUBE:id/modern_miniplayer_close",
        "$PACKAGE_YOUTUBE:id/modern_miniplayer_expand",
        "$PACKAGE_YOUTUBE:id/miniplayer_bar"
    )

    /**
     * Inline muted autoplay preview containers shown inside Home, Subscriptions, or Search feeds.
     */
    val YOUTUBE_INLINE_PREVIEW_VIEW_IDS = arrayOf(
        "$PACKAGE_YOUTUBE:id/inline_player_container",
        "$PACKAGE_YOUTUBE:id/inline_muted_controls",
        "$PACKAGE_YOUTUBE:id/inline_player_overlay",
        "$PACKAGE_YOUTUBE:id/inline_autoplay_controls"
    )

    const val YOUTUBE_PIVOT_BAR_ID = "$PACKAGE_YOUTUBE:id/pivot_bar"

    val YOUTUBE_SHORTS_DESCRIPTIONS = setOf("shorts")

    val YOUTUBE_HOME_DESCRIPTIONS = setOf(
        "home",
        "accueil",
        "start",
        "inicio",
        "início",
        "principal"
    )

    // -------------------------------------------------------------------------
    // TikTok Feed (Surgical)
    // Based on real UI dumps: tiktok_pour_toi, tiktok_amis, tiktok_dm_chat, tiktok_dm_video.
    // Bottom bar view IDs are obfuscated (e.g. q7i/q7a/q7_/q7b/q7c), so bottom tab detection
    // relies on localized FR/EN content-desc/text + isSelected + bottom-region bounds.
    // Fullscreen video player opened from DM has no bottom bar and exposes stable non-obfuscated
    // IDs: player_view, video_container_area, video_seek_bar, viewpager.
    // -------------------------------------------------------------------------

    const val TIKTOK_PLAYER_VIEW_SUFFIX = "player_view"
    const val TIKTOK_VIDEO_CONTAINER_AREA_SUFFIX = "video_container_area"
    const val TIKTOK_VIDEO_SEEK_BAR_SUFFIX = "video_seek_bar"
    const val TIKTOK_VIEWPAGER_SUFFIX = "viewpager"

    val TIKTOK_HOME_TAB_DESCRIPTIONS = setOf(
        "accueil",
        "home"
    )

    val TIKTOK_FRIENDS_TAB_DESCRIPTIONS = setOf(
        "amis",
        "friends",
        "now"
    )

    val TIKTOK_INBOX_TAB_DESCRIPTIONS = setOf(
        "messages",
        "inbox",
        "boîte de réception",
        "boite de reception"
    )

    val TIKTOK_PROFILE_TAB_DESCRIPTIONS = setOf(
        "profil",
        "profile",
        "moi",
        "me"
    )

    val TIKTOK_CREATE_TAB_DESCRIPTIONS = setOf(
        "créer",
        "creer",
        "create"
    )

    val TIKTOK_ALL_BOTTOM_TAB_DESCRIPTIONS: Set<String> = buildSet {
        addAll(TIKTOK_HOME_TAB_DESCRIPTIONS)
        addAll(TIKTOK_FRIENDS_TAB_DESCRIPTIONS)
        addAll(TIKTOK_INBOX_TAB_DESCRIPTIONS)
        addAll(TIKTOK_PROFILE_TAB_DESCRIPTIONS)
        addAll(TIKTOK_CREATE_TAB_DESCRIPTIONS)
    }

    val TIKTOK_SCROLL_VIEW_ID_KEYWORDS = setOf(
        "viewpager",
        "view_pager",
        "feed_pager",
        "vertical_view_pager",
        "pager"
    )

    private val TIKTOK_EXCLUDED_SCROLL_KEYWORDS = arrayOf(
        "comment",
        "reply",
        "chat",
        "search",
        "inbox",
        "message"
    )

    fun tikTokViewId(packageName: String, suffix: String): String = "$packageName:id/$suffix"

    // -------------------------------------------------------------------------
    // Snapchat Spotlight (Surgical)
    // Blocks only the Spotlight tab / Spotlight fullscreen feed while preserving
    // Camera, Chat, Stories, Map, and direct Snaps.
    // Deliberately avoids generic Opera player IDs used by friend Snaps and Stories.
    // -------------------------------------------------------------------------

    val SNAPCHAT_SPOTLIGHT_VIEW_IDS = arrayOf(
        "$PACKAGE_SNAPCHAT:id/spotlight_feed_container",
        "$PACKAGE_SNAPCHAT:id/spotlight_opera_view",
        "$PACKAGE_SNAPCHAT:id/spotlight_view_pager",
        "$PACKAGE_SNAPCHAT:id/spotlight_player_container",
        "$PACKAGE_SNAPCHAT:id/spotlight_snap_container"
    )

    val SNAPCHAT_SPOTLIGHT_SCROLL_VIEW_IDS = setOf(
        "$PACKAGE_SNAPCHAT:id/spotlight_view_pager",
        "$PACKAGE_SNAPCHAT:id/spotlight_feed_container",
        "$PACKAGE_SNAPCHAT:id/spotlight_opera_view"
    )

    val SNAPCHAT_NAV_BAR_IDS = arrayOf(
        "$PACKAGE_SNAPCHAT:id/ngs_hova_nav_container",
        "$PACKAGE_SNAPCHAT:id/hova_nav_container",
        "$PACKAGE_SNAPCHAT:id/nav_bar"
    )

    val SNAPCHAT_SPOTLIGHT_TAB_IDS = arrayOf(
        "$PACKAGE_SNAPCHAT:id/ngs_spotlight_icon_container",
        "$PACKAGE_SNAPCHAT:id/ngs_spotlight_tab",
        "$PACKAGE_SNAPCHAT:id/spotlight_tab"
    )

    val SNAPCHAT_CHAT_TAB_IDS = arrayOf(
        "$PACKAGE_SNAPCHAT:id/ngs_chat_icon_container",
        "$PACKAGE_SNAPCHAT:id/ngs_chat_tab",
        "$PACKAGE_SNAPCHAT:id/chat_tab"
    )

    val SNAPCHAT_CAMERA_TAB_IDS = arrayOf(
        "$PACKAGE_SNAPCHAT:id/ngs_camera_icon_container",
        "$PACKAGE_SNAPCHAT:id/ngs_camera_tab",
        "$PACKAGE_SNAPCHAT:id/camera_tab"
    )

    val SNAPCHAT_SPOTLIGHT_DESCRIPTIONS = setOf(
        "spotlight"
    )

    val SNAPCHAT_CHAT_DESCRIPTIONS = setOf(
        "chat",
        "discussions",
        "messages"
    )

    val SNAPCHAT_CAMERA_DESCRIPTIONS = setOf(
        "camera",
        "caméra",
        "appareil photo"
    )

    val SNAPCHAT_SAFE_TAB_DESCRIPTIONS: Set<String> = buildSet {
        addAll(SNAPCHAT_CHAT_DESCRIPTIONS)
        addAll(SNAPCHAT_CAMERA_DESCRIPTIONS)
        add("map")
        add("carte")
        add("snap map")
        add("stories")
        add("discover")
    }

    // -------------------------------------------------------------------------
    // Facebook Reels (Surgical)
    // Blocks only the fullscreen Facebook Reels viewer (and dedicated Reels tab if selected)
    // while keeping the News Feed, Groups, Marketplace, Notifications, and Profile accessible.
    // Ignores inline "Reels" horizontal shelves displayed inside the News Feed.
    // -------------------------------------------------------------------------

    val FACEBOOK_REELS_VIEW_ID_SUFFIXES = arrayOf(
        "reels_viewer_container",
        "reels_view_pager",
        "reels_viewer_pager",
        "fb_shorts_viewer_container",
        "fb_shorts_view_pager",
        "fb_shorts_viewer_fragment_container",
        "fb_shorts_video_container",
        "fb_shorts_unified_player",
        "reels_player_container"
    )

    val FACEBOOK_REELS_SCROLL_KEYWORDS = setOf(
        "reels_view_pager",
        "reels_viewer_pager",
        "fb_shorts_view_pager",
        "fb_shorts_viewer",
        "reels_viewer"
    )

    private val FACEBOOK_REELS_ACTIVITY_KEYWORDS = arrayOf(
        "fbshortsviewer",
        "reelsviewer",
        "fbshortsactivity",
        "reelsactivity",
        "fbshortshost"
    )

    val FACEBOOK_REELS_TAB_DESCRIPTIONS = setOf(
        "reels"
    )

    val FACEBOOK_HOME_TAB_DESCRIPTIONS = setOf(
        "home",
        "accueil",
        "news feed",
        "fil d'actualité",
        "fil d'actualite",
        "fil",
        "feed"
    )

    val FACEBOOK_MAIN_NAV_DESCRIPTIONS: Set<String> = buildSet {
        addAll(FACEBOOK_HOME_TAB_DESCRIPTIONS)
        add("friends")
        add("amis")
        add("notifications")
        add("menu")
        add("marketplace")
        add("video")
        add("vidéo")
        add("watch")
        add("groups")
        add("groupes")
        add("profile")
        add("profil")
    }

    val FACEBOOK_REELS_CREATE_DESCRIPTIONS = setOf(
        "create reel",
        "créer un reel",
        "creer un reel",
        "create a reel"
    )

    val FACEBOOK_REELS_PLAYER_ACTION_DESCRIPTIONS = setOf(
        "like",
        "j'aime",
        "comment",
        "commenter",
        "commentaires",
        "share",
        "partager",
        "audio",
        "original audio",
        "son original"
    )

    fun facebookViewIds(packageName: String, suffixes: Array<String>): Array<String> =
        Array(suffixes.size) { index -> "$packageName:id/${suffixes[index]}" }

    fun isTikTokPackage(packageName: String?): Boolean =
        packageName != null && packageName in TIKTOK_PACKAGES

    fun isSnapchatPackage(packageName: String?): Boolean =
        packageName == PACKAGE_SNAPCHAT

    fun isFacebookPackage(packageName: String?): Boolean =
        packageName != null && packageName in FACEBOOK_PACKAGES

    fun isGamePackage(packageName: String?): Boolean =
        packageName == PACKAGE_BRAWL_STARS ||
            packageName == PACKAGE_CLASH_OF_CLANS ||
            packageName == PACKAGE_CLASH_ROYALE

    /**
     * Deterministic priority rule for packages that support BOTH a full-app [BlockTarget.GenericApp]
     * (Instagram, TikTok, Snapchat, Facebook) and a surgical feed blocker:
     * - If the full-app target is selected and currently blocked (manual, quota, routine, or Pomodoro),
     *   full-app blocking wins immediately.
     * - Otherwise, surgical feed evaluation runs normally.
     */
    fun resolvePackageEnforcementAction(
        isFullAppSelected: Boolean,
        fullAppDecision: ActiveBlockDecision?
    ): PackageEnforcementAction =
        if (isFullAppSelected && fullAppDecision?.isBlocked == true) {
            PackageEnforcementAction.BLOCK_FULL_APP
        } else {
            PackageEnforcementAction.EVALUATE_SURGICAL
        }

    /**
     * Returns the built-in surgical feed target hosted by [packageName], or `null` for YouTube
     * (which hosts both Shorts and long Videos) and ordinary generic apps.
     */
    fun surgicalTargetForPackage(packageName: String?): BlockTarget? {
        if (packageName.isNullOrBlank()) return null
        return when {
            packageName == PACKAGE_INSTAGRAM -> BlockTarget.InstagramReels
            isTikTokPackage(packageName) -> BlockTarget.TikTok
            isSnapchatPackage(packageName) -> BlockTarget.SnapchatSpotlight
            isFacebookPackage(packageName) -> BlockTarget.FacebookReels
            else -> null
        }
    }

    /**
     * Resolves a package name to a single unambiguous [BlockTarget].
     * Returns `null` for [PACKAGE_YOUTUBE] because it hosts both [BlockTarget.YoutubeShorts]
     * and [BlockTarget.YoutubeVideos], which require UI hierarchy inspection to disambiguate.
     * For dual-capable packages (Instagram, TikTok, Snapchat, Facebook), returns the surgical
     * target by default; callers enforcing full-app priority should check [resolvePackageEnforcementAction]
     * with `BlockTarget.forAppPackage(packageName)` first.
     */
    fun resolveSinglePackageTarget(
        packageName: String?,
        selectedAppPackages: Set<String> = emptySet()
    ): BlockTarget? {
        if (packageName.isNullOrBlank()) return null
        surgicalTargetForPackage(packageName)?.let { return it }
        return when {
            packageName == PACKAGE_YOUTUBE -> null
            packageName in selectedAppPackages -> BlockTarget.forAppPackage(packageName)
            else -> null
        }
    }

    fun doesPackageMatchTarget(packageName: String?, target: BlockTarget): Boolean =
        packageName != null && packageName in target.packageNames

    /**
     * Legacy single-package mapping. For [PACKAGE_YOUTUBE], callers that distinguish Shorts
     * from long videos should use [resolveSinglePackageTarget] plus UI inspection.
     */
    fun targetForPackage(
        packageName: String?,
        selectedAppPackages: Set<String> = emptySet()
    ): BlockTarget? {
        resolveSinglePackageTarget(packageName, selectedAppPackages)?.let { return it }
        return when {
            packageName == PACKAGE_YOUTUBE -> BlockTarget.YoutubeShorts
            isGamePackage(packageName) -> BlockTarget.forAppPackage(packageName)
            else -> null
        }
    }

    /**
     * Pure classification of TikTok's current screen based on non-obfuscated UI signals:
     * 1. Bottom nav bar visible + Home (Accueil) or Friends (Amis) selected -> [TikTokFeedScreenState.MAIN_FEED_TAB]
     * 2. Bottom nav bar visible + Inbox/Profile/Create selected -> [TikTokFeedScreenState.ALLOWED_SCREEN]
     * 3. Bottom nav bar absent + fullscreen video player markers -> [TikTokFeedScreenState.FULLSCREEN_VIDEO_OVERLAY]
     * 4. Bottom nav bar absent + no video player (e.g. DM chat thread) -> [TikTokFeedScreenState.ALLOWED_SCREEN]
     *
     * Note: `:id/viewpager` also wraps TikTok's root `TabHost` on Inbox/Messages (`tiktok_dm_chat.xml`),
     * so `hasViewPager` alone never triggers blocking without a video player marker.
     */
    fun classifyTikTokScreenState(
        hasBottomNavBar: Boolean,
        isHomeTabSelected: Boolean,
        isFriendsTabSelected: Boolean,
        hasPlayerView: Boolean,
        hasVideoContainerArea: Boolean,
        hasVideoSeekBar: Boolean,
        hasViewPager: Boolean
    ): TikTokFeedScreenState {
        if (hasBottomNavBar) {
            return if (isHomeTabSelected || isFriendsTabSelected) {
                TikTokFeedScreenState.MAIN_FEED_TAB
            } else {
                TikTokFeedScreenState.ALLOWED_SCREEN
            }
        }
        val hasFullscreenVideoPlayer = hasPlayerView ||
            hasVideoContainerArea ||
            (hasVideoSeekBar && hasViewPager)
        return if (hasFullscreenVideoPlayer) {
            TikTokFeedScreenState.FULLSCREEN_VIDEO_OVERLAY
        } else {
            TikTokFeedScreenState.ALLOWED_SCREEN
        }
    }

    /**
     * Pure classification of Snapchat's current screen.
     * Preserves Camera, Chat, Map, Stories, and direct Snaps.
     */
    fun classifySnapchatScreenState(
        isSpotlightTabSelected: Boolean,
        isSafeTabSelected: Boolean,
        hasSpotlightContainer: Boolean
    ): SnapchatScreenState {
        if (isSpotlightTabSelected) return SnapchatScreenState.SPOTLIGHT_TAB
        if (isSafeTabSelected) return SnapchatScreenState.ALLOWED_SCREEN
        if (hasSpotlightContainer) return SnapchatScreenState.SPOTLIGHT_OVERLAY
        return SnapchatScreenState.ALLOWED_SCREEN
    }

    /**
     * Pure classification of Facebook's current screen.
     * Ignores inline Reels carousel shelves inside the News Feed while blocking the
     * dedicated Reels tab and fullscreen Reels player.
     */
    fun classifyFacebookScreenState(
        hasMainNavBar: Boolean,
        isReelsTabSelected: Boolean,
        hasReelsPlayerContainer: Boolean,
        isReelsViewerActivity: Boolean,
        hasFullscreenReelsOverlayMarkers: Boolean
    ): FacebookScreenState {
        if (hasMainNavBar) {
            if (isReelsTabSelected) return FacebookScreenState.REELS_TAB
            return if (hasReelsPlayerContainer) {
                FacebookScreenState.REELS_PLAYER
            } else {
                FacebookScreenState.ALLOWED_SCREEN
            }
        }
        return if (hasReelsPlayerContainer || isReelsViewerActivity || hasFullscreenReelsOverlayMarkers) {
            FacebookScreenState.REELS_PLAYER
        } else {
            FacebookScreenState.ALLOWED_SCREEN
        }
    }

    fun isFacebookReelsActivity(className: CharSequence?): Boolean {
        if (className.isNullOrEmpty()) return false
        val normalized = className.toString().lowercase(Locale.ROOT)
        return FACEBOOK_REELS_ACTIVITY_KEYWORDS.any { normalized.contains(it) }
    }

    /**
     * Returns true when a node's vertical bounds sit within the bottom navigation bar strip
     * (bottom 25% of the root window), avoiding false matches against top headers like "Messages" or "Amis".
     */
    fun isInBottomNavBarRegion(
        nodeTop: Int,
        nodeBottom: Int,
        rootTop: Int,
        rootHeight: Int
    ): Boolean {
        if (rootHeight <= 0 || nodeBottom <= nodeTop) return false
        val relativeTop = nodeTop - rootTop
        return relativeTop >= (rootHeight * 75) / 100
    }

    /**
     * Returns true when a YouTube watch player node lies in the upper half of the root window
     * (`playerTop < rootHeight / 2`) with width >= 50% and height >= 15% of root bounds.
     * A minimized miniplayer sits in the lower half (`playerTop >= rootHeight / 2`) with `pivot_bar` visible.
     */
    fun isExpandedWatchPlayerBounds(
        playerLeft: Int,
        playerTop: Int,
        playerRight: Int,
        playerBottom: Int,
        rootWidth: Int,
        rootHeight: Int
    ): Boolean {
        if (rootWidth <= 0 || rootHeight <= 0) return false
        if (playerRight <= 0 || playerBottom <= 0) return false
        if (playerLeft >= rootWidth || playerTop >= rootHeight) return false
        val playerWidth = (playerRight - playerLeft).toLong()
        val playerHeight = (playerBottom - playerTop).toLong()
        if (playerWidth <= 0L || playerHeight <= 0L) return false
        if (playerTop >= rootHeight / 2) return false
        return playerWidth * 100L >= rootWidth.toLong() * 50L &&
            playerHeight * 100L >= rootHeight.toLong() * 15L
    }

    /**
     * Pure predicate determining whether YouTube is displaying an expanded standard (long-form) video.
     * Never triggers on Shorts, minimized miniplayers, inline muted feed previews, or pivot-bar feeds.
     */
    fun isYoutubeLongVideoState(
        isShortsActive: Boolean,
        hasMiniplayerVisible: Boolean,
        hasInlinePreviewOnly: Boolean,
        hasWatchPlayerVisible: Boolean,
        hasWatchPanelVisible: Boolean,
        isPivotBarVisible: Boolean,
        isPlayerInUpperScreenWithWatchSize: Boolean
    ): Boolean {
        if (isShortsActive) return false
        if (hasMiniplayerVisible) return false
        if (hasInlinePreviewOnly) return false
        if (!hasWatchPlayerVisible) return false
        return if (isPivotBarVisible) {
            isPlayerInUpperScreenWithWatchSize && hasWatchPanelVisible
        } else {
            isPlayerInUpperScreenWithWatchSize || hasWatchPanelVisible
        }
    }

    fun isVideoFeedScrollEvent(
        target: BlockTarget,
        sourceViewId: String?,
        eventClassName: CharSequence?
    ): Boolean {
        if (!target.supportsScrolls) return false
        return when (target) {
            BlockTarget.InstagramReels -> if (sourceViewId != null) {
                sourceViewId in INSTAGRAM_REELS_SCROLL_VIEW_IDS
            } else {
                isVerticalPagerClassName(eventClassName)
            }

            BlockTarget.YoutubeShorts -> if (sourceViewId != null) {
                sourceViewId in YOUTUBE_SHORTS_SCROLL_VIEW_IDS
            } else {
                isVerticalPagerClassName(eventClassName)
            }

            BlockTarget.TikTok -> {
                val normalizedId = sourceViewId?.lowercase(Locale.ROOT)
                if (normalizedId != null &&
                    TIKTOK_EXCLUDED_SCROLL_KEYWORDS.any { normalizedId.contains(it) }
                ) {
                    return false
                }
                val idMatches = normalizedId != null &&
                    TIKTOK_SCROLL_VIEW_ID_KEYWORDS.any { normalizedId.contains(it) }
                idMatches || isVerticalPagerClassName(eventClassName)
            }

            BlockTarget.SnapchatSpotlight -> if (sourceViewId != null) {
                sourceViewId in SNAPCHAT_SPOTLIGHT_SCROLL_VIEW_IDS ||
                    sourceViewId.lowercase(Locale.ROOT).contains("spotlight")
            } else {
                isVerticalPagerClassName(eventClassName)
            }

            BlockTarget.FacebookReels -> if (sourceViewId != null) {
                val normalizedId = sourceViewId.lowercase(Locale.ROOT)
                FACEBOOK_REELS_SCROLL_KEYWORDS.any { normalizedId.contains(it) }
            } else {
                isVerticalPagerClassName(eventClassName)
            }

            BlockTarget.YoutubeVideos,
            is BlockTarget.GenericApp -> false
        }
    }

    private fun isVerticalPagerClassName(eventClassName: CharSequence?): Boolean {
        if (eventClassName.isNullOrEmpty()) return false
        val normalized = eventClassName.toString().lowercase(Locale.ROOT)
        return normalized.contains("viewpager") &&
            !normalized.contains("horizontal") &&
            !normalized.contains("tab")
    }

    /**
     * Builds the exact array of packages the `AccessibilityService` should subscribe to.
     * Never returns `null` or an empty array so Android never falls back to wildcard monitoring.
     */
    fun buildActivePackageNames(
        instagramEnabled: Boolean = true,
        youtubeEnabled: Boolean = true,
        tiktokEnabled: Boolean = true,
        snapchatEnabled: Boolean = false,
        facebookEnabled: Boolean = false,
        customAppPackages: Collection<String> = emptyList()
    ): Array<String> {
        val active = ArrayList<String>(8 + customAppPackages.size)
        val seen = HashSet<String>(8 + customAppPackages.size)
        fun addIfNew(pkg: String) {
            if (seen.add(pkg)) active.add(pkg)
        }
        if (instagramEnabled) addIfNew(PACKAGE_INSTAGRAM)
        if (youtubeEnabled) addIfNew(PACKAGE_YOUTUBE)
        if (tiktokEnabled) {
            for (pkg in TIKTOK_PACKAGES) {
                addIfNew(pkg)
            }
        }
        if (snapchatEnabled) addIfNew(PACKAGE_SNAPCHAT)
        if (facebookEnabled) {
            for (pkg in FACEBOOK_PACKAGES) {
                addIfNew(pkg)
            }
        }
        for (rawPkg in customAppPackages) {
            val clean = rawPkg.trim()
            if (BlockTarget.isValidPackageName(clean) && !BlockTarget.isExcludedPackage(clean)) {
                addIfNew(clean)
            }
        }
        return if (active.isEmpty()) {
            arrayOf(IDLE_SENTINEL_PACKAGE)
        } else {
            active.toTypedArray()
        }
    }

    /**
     * Computes minimal `AccessibilityEvent` mask required for the active toggles:
     * - `0` when all targets are disabled,
     * - `TYPE_WINDOW_STATE_CHANGED` only when solely custom full apps are active,
     * - `TYPE_WINDOW_STATE_CHANGED | TYPE_WINDOW_CONTENT_CHANGED` when any surgical target
     *   (Reels, Shorts, YouTube Videos, TikTok Feed, Snapchat Spotlight, Facebook Reels) is active,
     * - adds `TYPE_VIEW_SCROLLED` when scroll tracking is active on at least one scroll-capable
     *   short-video target (never for `YoutubeVideos` alone or generic apps).
     */
    fun buildActiveEventTypes(
        instagramReels: Boolean,
        youtubeShorts: Boolean,
        youtubeVideos: Boolean = false,
        tiktok: Boolean = false,
        snapchatSpotlight: Boolean = false,
        facebookReels: Boolean = false,
        anyCustomAppEnabled: Boolean = false,
        trackScrolls: Boolean = false
    ): Int {
        val anySurgical = instagramReels ||
            youtubeShorts ||
            youtubeVideos ||
            tiktok ||
            snapchatSpotlight ||
            facebookReels
        val anyScrollCapable = instagramReels ||
            youtubeShorts ||
            tiktok ||
            snapchatSpotlight ||
            facebookReels

        var mask = when {
            anySurgical ->
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

            anyCustomAppEnabled -> AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            else -> 0
        }
        if (trackScrolls && anyScrollCapable) {
            mask = mask or AccessibilityEvent.TYPE_VIEW_SCROLLED
        }
        return mask
    }

    /**
     * Resolves exact package and event subscriptions from current user configuration.
     * When [passiveStatsTracking] is false, targets with no manual block, no enabled routine,
     * no daily quota, and no active Pomodoro are unsubscribed completely for strict battery standby.
     */
    fun resolveServiceSubscription(
        selectedAppPackages: Collection<String>,
        manualStates: Map<BlockTarget, Boolean>,
        routines: List<Routine>,
        limitSchedules: Map<BlockTarget, DailyLimitSchedule>,
        pomodoroActive: Boolean,
        passiveStatsTracking: Boolean
    ): ServiceSubscriptionSpec {
        val activeRoutineTargets = HashSet<BlockTarget>()
        for (routine in routines) {
            if (routine.enabled && routine.isValid()) {
                activeRoutineTargets.addAll(routine.targets)
            }
        }

        fun isManualOn(target: BlockTarget): Boolean =
            manualStates[target] ?: target.defaultManualBlocked

        fun isFunctionallyActive(target: BlockTarget): Boolean =
            pomodoroActive ||
                isManualOn(target) ||
                target in activeRoutineTargets ||
                (limitSchedules[target]?.hasAnyLimit == true)

        val selectedAppTargets = selectedAppPackages.mapNotNull { BlockTarget.forAppPackage(it) }
        val allConfiguredTargets = BlockTarget.builtInSpecialTargets + selectedAppTargets
        val hasAnyActiveProtection = pomodoroActive ||
            allConfiguredTargets.any { target ->
                isManualOn(target) ||
                    target in activeRoutineTargets ||
                    (limitSchedules[target]?.hasAnyLimit == true)
            }

        val instaSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.InstagramReels)
        val ytShortsSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.YoutubeShorts)
        val ytVideosSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.YoutubeVideos)
        val tiktokSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.TikTok)
        val snapSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.SnapchatSpotlight)
        val fbSub = passiveStatsTracking || isFunctionallyActive(BlockTarget.FacebookReels)

        val subscribedCustomPackages = ArrayList<String>()
        val subscribedTargets = LinkedHashSet<BlockTarget>()
        if (instaSub) subscribedTargets.add(BlockTarget.InstagramReels)
        if (ytShortsSub) subscribedTargets.add(BlockTarget.YoutubeShorts)
        if (ytVideosSub) subscribedTargets.add(BlockTarget.YoutubeVideos)
        if (tiktokSub) subscribedTargets.add(BlockTarget.TikTok)
        if (snapSub) subscribedTargets.add(BlockTarget.SnapchatSpotlight)
        if (fbSub) subscribedTargets.add(BlockTarget.FacebookReels)

        for (appTarget in selectedAppTargets) {
            if (passiveStatsTracking || isFunctionallyActive(appTarget)) {
                subscribedCustomPackages.add(appTarget.packageName)
                subscribedTargets.add(appTarget)
            }
        }

        val trackScrolls = !pomodoroActive && (
            (instaSub && !isManualOn(BlockTarget.InstagramReels)) ||
                (ytShortsSub && !isManualOn(BlockTarget.YoutubeShorts)) ||
                (tiktokSub && !isManualOn(BlockTarget.TikTok)) ||
                (snapSub && !isManualOn(BlockTarget.SnapchatSpotlight)) ||
                (fbSub && !isManualOn(BlockTarget.FacebookReels))
            )

        val packageNames = buildActivePackageNames(
            instagramEnabled = instaSub,
            youtubeEnabled = ytShortsSub || ytVideosSub,
            tiktokEnabled = tiktokSub,
            snapchatEnabled = snapSub,
            facebookEnabled = fbSub,
            customAppPackages = subscribedCustomPackages
        )
        val eventTypes = buildActiveEventTypes(
            instagramReels = instaSub,
            youtubeShorts = ytShortsSub,
            youtubeVideos = ytVideosSub,
            tiktok = tiktokSub,
            snapchatSpotlight = snapSub,
            facebookReels = fbSub,
            anyCustomAppEnabled = subscribedCustomPackages.isNotEmpty(),
            trackScrolls = trackScrolls
        )

        return ServiceSubscriptionSpec(
            packageNames = packageNames,
            eventTypes = eventTypes,
            subscribedTargets = subscribedTargets,
            hasAnyActiveProtection = hasAnyActiveProtection
        )
    }

    /**
     * Keys written periodically during active sessions or app-picker caching that must NOT
     * trigger full service preference/filter re-syncs.
     */
    fun shouldIgnorePreferenceKey(key: String?): Boolean {
        if (key == null) return false
        return key.startsWith(DailyQuotaPreferences.PREFIX_CONSUMED_SECONDS) ||
            key.startsWith(BlockerPreferences.PREFIX_APP_LABEL)
    }

    fun hasWatchdogGraceExpired(
        graceStartedElapsedMs: Long,
        nowElapsedMs: Long,
        graceDurationMs: Long
    ): Boolean {
        if (graceStartedElapsedMs <= 0L) return false
        return (nowElapsedMs - graceStartedElapsedMs) >= graceDurationMs
    }

    /**
     * Caps the effective session flush timestamp at the earliest active grace marker so ghost
     * time spent in `com.android.systemui`, `rootInActiveWindow == null`, or transient non-target
     * states is never credited if the session ends during the grace window.
     */
    fun resolveEffectiveSessionEndElapsedMs(
        nowElapsedMs: Long,
        inactiveSinceElapsedMs: Long,
        systemUiOrNullSinceElapsedMs: Long
    ): Long {
        var effective = nowElapsedMs
        if (inactiveSinceElapsedMs in 1L until effective) {
            effective = inactiveSinceElapsedMs
        }
        if (systemUiOrNullSinceElapsedMs in 1L until effective) {
            effective = systemUiOrNullSinceElapsedMs
        }
        return effective
    }

    /**
     * Matches localized tab descriptions such as "Home, Tab 1 of 5" or "Accueil, onglet 1 sur 5"
     * while ignoring unrelated video titles such as "Home Alone" or "Shorts compilation".
     */
    fun matchesTabLabel(raw: CharSequence?, targets: Set<String>): Boolean {
        if (raw.isNullOrEmpty()) return false
        val text = raw.toString().trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return false
        var cutIndex = text.length
        for (i in text.indices) {
            val ch = text[i]
            if (ch == ',' || ch == '\u00B7' || ch == ':' || ch == '\n') {
                cutIndex = i
                break
            }
        }
        val primarySegment = text.substring(0, cutIndex).trim()
        return primarySegment in targets
    }

    fun isExternalLinkActivity(className: CharSequence?): Boolean {
        if (className.isNullOrEmpty()) return false
        val normalized = className.toString().lowercase(Locale.ROOT)
        return INSTAGRAM_EXTERNAL_LINK_KEYWORDS.any { normalized.contains(it) }
    }

    fun isInCooldown(
        nowElapsedMs: Long,
        lastRedirectElapsedMs: Long,
        cooldownMs: Long = REDIRECT_COOLDOWN_MS
    ): Boolean {
        if (lastRedirectElapsedMs <= 0L) return false
        val elapsed = nowElapsedMs - lastRedirectElapsedMs
        return elapsed in 0L until cooldownMs
    }
}
