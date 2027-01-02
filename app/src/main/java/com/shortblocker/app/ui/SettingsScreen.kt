package com.shortblocker.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shortblocker.app.R
import com.shortblocker.app.data.BlockerPreferences
import com.shortblocker.app.ui.theme.LocalShortBlockerThemeTokens

enum class SettingsRoute {
    ROOT,
    THEMES,
    DISPLAY,
    LOCAL_DATA
}

@Composable
fun SettingsScreen(
    isServiceEnabled: Boolean,
    hideBlockedNotifications: Boolean,
    isNotificationAccessEnabled: Boolean,
    currentLanguage: String,
    currentVersionName: String,
    onOpenThemes: () -> Unit,
    onOpenDisplay: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleHideBlockedNotifications: (Boolean) -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenLocalData: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onShowChangelog: () -> Unit,
    onSendFeedback: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current

    SettingsFullScreenScaffold(
        title = stringResource(R.string.settings_dialog_title),
        onClose = onClose,
        modifier = modifier
    ) {
        if (!isServiceEnabled) {
            SettingsHighlightBanner(
                title = stringResource(R.string.blocker_service_inactive_title),
                subtitle = stringResource(R.string.settings_service_inactive_banner_sub),
                actionLabel = stringResource(R.string.action_activate),
                onAction = onOpenAccessibilitySettings
            )
        }

        // Section: Appearance
        SettingsSectionGroup(title = stringResource(R.string.settings_section_appearance)) {
            SettingsNavRow(
                title = stringResource(R.string.settings_themes_row),
                onClick = onOpenThemes
            )
            MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
            SettingsNavRow(
                title = stringResource(R.string.settings_display_row),
                onClick = onOpenDisplay
            )
        }

        // Section: General
        SettingsSectionGroup(title = stringResource(R.string.settings_section_general)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_language_label),
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                CompactLanguageToggle(
                    currentLanguage = currentLanguage,
                    onSelectLanguage = onSelectLanguage
                )
            }
            MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
            SettingsNavRow(
                title = stringResource(R.string.service_status_label),
                trailing = {
                    val activeDotColor = Color(0xFF2E6B47)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isServiceEnabled) activeDotColor else Color.Transparent)
                                .border(
                                    width = 1.4.dp,
                                    color = if (isServiceEnabled) activeDotColor else tokens.destructive,
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = stringResource(
                                if (isServiceEnabled) R.string.status_active else R.string.status_inactive
                            ),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        SettingsChevronRightIcon(
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                },
                onClick = onOpenAccessibilitySettings
            )
            MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleHideBlockedNotifications(!hideBlockedNotifications) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_blocked_notifs_label),
                            color = colors.onSurface,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(
                                when {
                                    !hideBlockedNotifications -> R.string.settings_blocked_notifs_status_off
                                    isNotificationAccessEnabled -> R.string.settings_blocked_notifs_status_active
                                    else -> R.string.settings_blocked_notifs_status_permission_needed
                                }
                            ),
                            color = if (hideBlockedNotifications && !isNotificationAccessEnabled) {
                                tokens.destructive
                            } else {
                                colors.onSurfaceVariant
                            },
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Switch(
                        checked = hideBlockedNotifications,
                        onCheckedChange = onToggleHideBlockedNotifications,
                        colors = monochromeSwitchColors()
                    )
                }

                if (hideBlockedNotifications) {
                    Button(
                        onClick = onOpenNotificationAccessSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(tokens.controlCornerRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNotificationAccessEnabled) Color.Transparent else colors.primary,
                            contentColor = if (isNotificationAccessEnabled) colors.onSurface else colors.onPrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isNotificationAccessEnabled) colors.outline else colors.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        elevation = null
                    ) {
                        Text(
                            text = stringResource(
                                if (isNotificationAccessEnabled) {
                                    R.string.action_settings
                                } else {
                                    R.string.settings_blocked_notifs_allow_action
                                }
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Section: Data & privacy
        SettingsSectionGroup(title = stringResource(R.string.settings_section_data_privacy)) {
            SettingsNavRow(
                title = stringResource(R.string.settings_local_data_row),
                onClick = onOpenLocalData
            )
            MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
            SettingsNavRow(
                title = stringResource(R.string.settings_privacy_policy_row),
                trailing = {
                    SettingsExternalLinkIcon(
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onOpenPrivacyPolicy
            )
        }

        // Section: About
        SettingsSectionGroup(title = stringResource(R.string.settings_section_about)) {
            SettingsNavRow(
                title = stringResource(R.string.settings_whats_new_action),
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        )
                        Text(
                            text = stringResource(R.string.version_offline_format, currentVersionName),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = tokens.numberFontFamily,
                            maxLines = 1,
                            softWrap = false
                        )
                        SettingsChevronRightIcon(
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                },
                onClick = onShowChangelog
            )
            MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
            SettingsNavRow(
                title = stringResource(R.string.settings_feedback_action),
                trailing = {
                    SettingsExternalLinkIcon(
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onSendFeedback
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "${stringResource(R.string.app_name)}  ${stringResource(R.string.version_offline_format, currentVersionName)}",
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )
    }
}

@Composable
fun LocalDataScreen(
    passiveStatsTracking: Boolean,
    onTogglePassiveStatsTracking: (Boolean) -> Unit,
    onRequestResetStats: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current

    SettingsFullScreenScaffold(
        title = stringResource(R.string.settings_local_data_row),
        onClose = onClose,
        modifier = modifier
    ) {
        SettingsSectionGroup(title = stringResource(R.string.settings_local_data_section_tracking)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onTogglePassiveStatsTracking(!passiveStatsTracking) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_passive_tracking_title),
                        color = colors.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.settings_passive_tracking_subtitle),
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Switch(
                    checked = passiveStatsTracking,
                    onCheckedChange = onTogglePassiveStatsTracking,
                    colors = monochromeSwitchColors()
                )
            }
        }

        SettingsSectionGroup(title = stringResource(R.string.settings_local_data_section_reset)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_reset_stats_description),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Button(
                    onClick = onRequestResetStats,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.controlCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = tokens.destructive
                    ),
                    border = BorderStroke(1.dp, tokens.destructive.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                    elevation = null
                ) {
                    Text(
                        text = stringResource(R.string.settings_reset_stats_button),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsFullScreenScaffold(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val closeCd = stringResource(R.string.action_close)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Final)
                    }
                }
            },
        color = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier
                        .size(36.dp)
                        .semantics { contentDescription = closeCd }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        SettingsBackArrowIcon(
                            tint = colors.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    color = colors.onBackground,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MonochromeDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                content()
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SettingsHighlightBanner(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = colors.surfaceVariant,
        border = BorderStroke(tokens.cardEmphasisBorderWidth, colors.primary.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.height(34.dp),
                    shape = RoundedCornerShape(tokens.controlCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    elevation = null
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsSectionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.cardCornerRadius),
            color = colors.surface,
            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = colors.onSurface,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        if (trailing != null) {
            trailing()
        } else {
            SettingsChevronRightIcon(
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun CompactLanguageToggle(
    currentLanguage: String,
    onSelectLanguage: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    val options = listOf(
        BlockerPreferences.LANG_FR to "FR",
        BlockerPreferences.LANG_EN to "EN"
    )
    Surface(
        shape = RoundedCornerShape(tokens.controlCornerRadius),
        color = colors.background,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Row(
                modifier = Modifier.padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { (code, label) ->
                    val selected = currentLanguage.equals(code, ignoreCase = true)
                    Surface(
                        onClick = { onSelectLanguage(code) },
                        shape = RoundedCornerShape((tokens.controlCornerRadius - 2.dp).coerceAtLeast(4.dp)),
                        color = if (selected) colors.primary else Color.Transparent
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsBackArrowIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.8.dp.toPx()
        val midY = size.height / 2f
        val leftX = size.width * 0.2f
        val rightX = size.width * 0.82f

        drawLine(
            color = tint,
            start = Offset(rightX, midY),
            end = Offset(leftX, midY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        val headPath = Path().apply {
            moveTo(size.width * 0.48f, size.height * 0.22f)
            lineTo(leftX, midY)
            lineTo(size.width * 0.48f, size.height * 0.78f)
        }
        drawPath(
            path = headPath,
            color = tint,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
internal fun SettingsChevronRightIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.7.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.35f, size.height * 0.2f)
            lineTo(size.width * 0.68f, size.height * 0.5f)
            lineTo(size.width * 0.35f, size.height * 0.8f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
internal fun SettingsExternalLinkIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.6.dp.toPx()
        val boxPath = Path().apply {
            moveTo(size.width * 0.55f, size.height * 0.2f)
            lineTo(size.width * 0.2f, size.height * 0.2f)
            lineTo(size.width * 0.2f, size.height * 0.8f)
            lineTo(size.width * 0.8f, size.height * 0.8f)
            lineTo(size.width * 0.8f, size.height * 0.45f)
        }
        drawPath(
            path = boxPath,
            color = tint,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.46f, size.height * 0.54f),
            end = Offset(size.width * 0.84f, size.height * 0.16f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        val arrowPath = Path().apply {
            moveTo(size.width * 0.58f, size.height * 0.16f)
            lineTo(size.width * 0.84f, size.height * 0.16f)
            lineTo(size.width * 0.84f, size.height * 0.42f)
        }
        drawPath(
            path = arrowPath,
            color = tint,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
