package com.shortblocker.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.shortblocker.app.MainActivity
import com.shortblocker.app.R
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.data.DeferredAppNotificationSummary
import java.util.Locale

/**
 * Posts clean, grouped local recap notifications when previously blocked apps unlock.
 */
object DeferredNotificationDelivery {

    const val CHANNEL_ID = "short_blocker_deferred_notifications"
    const val GROUP_KEY = "com.shortblocker.app.DEFERRED_RECAP_GROUP"
    private const val SUMMARY_NOTIFICATION_ID = 2000
    private const val BASE_APP_NOTIFICATION_ID = 2100

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        val localized = createLocalizedContext(context)
        val channel = NotificationChannel(
            CHANNEL_ID,
            localized.getString(R.string.notification_channel_deferred_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localized.getString(R.string.notification_channel_deferred_description)
            setShowBadge(true)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    fun deliverSummaries(
        context: Context,
        summaries: List<DeferredAppNotificationSummary>
    ): Boolean {
        if (summaries.isEmpty()) return false
        if (!hasNotificationPermission(context)) {
            return false
        }

        ensureChannel(context)
        val localized = createLocalizedContext(context)
        val manager = NotificationManagerCompat.from(context)
        var postedAny = false

        for (summary in summaries) {
            val contentIntent = buildTapIntent(context, summary.packageName)
            val bodyText = formatSummaryBody(localized, summary)
            val notificationId = notificationIdForPackage(summary.packageName)

            val notification = NotificationCompat.Builder(localized, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_short_blocker)
                .setContentTitle(summary.appLabel)
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setWhen(summary.lastTimestampMs.takeIf { it > 0L } ?: System.currentTimeMillis())
                .setShowWhen(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setGroup(GROUP_KEY)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(contentIntent)
                .build()

            try {
                manager.notify(notificationId, notification)
                postedAny = true
            } catch (_: SecurityException) {
                return false
            }
        }

        if (postedAny && summaries.size >= 2) {
            val totalCount = summaries.sumOf { it.count }
            val inboxStyle = NotificationCompat.InboxStyle()
            for (summary in summaries.take(5)) {
                inboxStyle.addLine("${summary.appLabel}: ${formatSummaryBody(localized, summary)}")
            }
            val summaryNotification = NotificationCompat.Builder(localized, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_short_blocker)
                .setContentTitle(localized.getString(R.string.notification_deferred_group_title))
                .setContentText(
                    localized.getString(
                        R.string.notification_deferred_group_body_format,
                        totalCount,
                        summaries.size
                    )
                )
                .setStyle(inboxStyle)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setGroup(GROUP_KEY)
                .setGroupSummary(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(buildOpenAppIntent(context, SUMMARY_NOTIFICATION_ID))
                .build()

            try {
                manager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
            } catch (_: SecurityException) {
                // Individual notifications were already posted.
            }
        }

        return postedAny
    }

    internal fun formatSummaryBody(
        localized: Context,
        summary: DeferredAppNotificationSummary
    ): String {
        val title = summary.latestTitle?.takeIf { it.isNotBlank() }
        return when {
            summary.count <= 1 && title != null ->
                localized.getString(R.string.notification_deferred_one_with_title_format, title)

            summary.count <= 1 ->
                localized.getString(R.string.notification_deferred_one)

            title != null ->
                localized.getString(
                    R.string.notification_deferred_many_with_title_format,
                    summary.count,
                    title
                )

            else ->
                localized.getString(R.string.notification_deferred_many_format, summary.count)
        }
    }

    private fun notificationIdForPackage(packageName: String): Int =
        BASE_APP_NOTIFICATION_ID + (packageName.hashCode() and 0x7FFF)

    private fun buildTapIntent(context: Context, targetPackage: String): PendingIntent {
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(targetPackage)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        }.getOrNull()
        val requestCode = notificationIdForPackage(targetPackage)
        return if (launchIntent != null) {
            PendingIntent.getActivity(
                context,
                requestCode,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            buildOpenAppIntent(context, requestCode)
        }
    }

    private fun buildOpenAppIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createLocalizedContext(context: Context): Context {
        val overrideLang = BlockerPreferences(context).getLanguageOverride()
        if (overrideLang != BlockerPreferences.LANG_FR && overrideLang != BlockerPreferences.LANG_EN) {
            return context
        }
        val locale = Locale.forLanguageTag(overrideLang)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
