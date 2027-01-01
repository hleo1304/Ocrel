package com.shortblocker.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shortblocker.app.R
import com.shortblocker.app.data.AppThemeMode
import com.shortblocker.app.data.BlockTarget
import com.shortblocker.app.data.BlockerSectionId
import com.shortblocker.app.data.FocusSectionId
import com.shortblocker.app.data.MainTabId
import com.shortblocker.app.ui.theme.LocalShortBlockerThemeTokens
import com.shortblocker.app.ui.theme.colorSchemeFor
import com.shortblocker.app.ui.theme.themeTokensFor

@Composable
fun ThemesScreen(
    currentTheme: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    SettingsFullScreenScaffold(
        title = stringResource(R.string.settings_themes_row),
        onClose = onClose,
        modifier = modifier
    ) {
        ThemePickerGrid(
            currentTheme = currentTheme,
            onSelectTheme = onSelectTheme
        )
    }
}

@Composable
fun DisplaySettingsScreen(
    visibleSpecialTargets: List<BlockTarget>,
    installedSelectedAppTargets: List<BlockTarget.GenericApp>,
    bulkToggleExcludedKeys: Set<String>,
    statsHiddenTargetKeys: Set<String>,
    blockerSectionOrder: List<BlockerSectionId>,
    focusSectionOrder: List<FocusSectionId>,
    onSaveBulkToggleExcludedKeys: (Set<String>) -> Unit,
    onToggleStatsTargetVisibility: (BlockTarget, Boolean) -> Unit,
    onUpdateBlockerSectionOrder: (List<BlockerSectionId>) -> Unit,
    onUpdateFocusSectionOrder: (List<FocusSectionId>) -> Unit,
    onUpdateSpecialTargetOrder: (List<BlockTarget>) -> Unit,
    onUpdateAppCardOrder: (List<BlockTarget.GenericApp>) -> Unit,
    onResetDefaults: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    var selectedTab by remember { mutableStateOf(MainTabId.BLOCKER) }
    var showBulkSettingsDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    val allActiveTargets = remember(visibleSpecialTargets, installedSelectedAppTargets) {
        visibleSpecialTargets + installedSelectedAppTargets
    }

    SettingsFullScreenScaffold(
        title = stringResource(R.string.settings_display_row),
        onClose = onClose,
        modifier = modifier
    ) {
        DisplayTabSegmentedSelector(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it }
        )

        when (selectedTab) {
            MainTabId.BLOCKER -> {
                SettingsSectionGroup(title = stringResource(R.string.display_section_quick_toggle)) {
                    SettingsNavRow(
                        title = stringResource(R.string.display_quick_toggle_row),
                        onClick = { showBulkSettingsDialog = true }
                    )
                }

                ReorderableListCard(
                    title = stringResource(R.string.custom_order_blocker_sections),
                    items = blockerSectionOrder,
                    labelFor = { section ->
                        when (section) {
                            BlockerSectionId.SPECIAL_TARGETS ->
                                stringResource(R.string.custom_section_blocker_special)
                            BlockerSectionId.APPS ->
                                stringResource(R.string.custom_section_blocker_apps)
                        }
                    },
                    onMove = { from, to ->
                        onUpdateBlockerSectionOrder(moveItem(blockerSectionOrder, from, to))
                    }
                )

                if (visibleSpecialTargets.size > 1) {
                    ReorderableListCard(
                        title = stringResource(R.string.custom_order_special_targets),
                        items = visibleSpecialTargets,
                        labelFor = { target ->
                            remember(target, configuration) { target.getDisplayName(context) }
                        },
                        leadingIcon = { target ->
                            val cd = remember(target, configuration) {
                                targetContentDescription(context, target)
                            }
                            MonochromeTargetIcon(
                                target = target,
                                contentDescription = cd,
                                tintForVector = colors.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onMove = { from, to ->
                            onUpdateSpecialTargetOrder(moveItem(visibleSpecialTargets, from, to))
                        }
                    )
                }

                if (installedSelectedAppTargets.size > 1) {
                    ReorderableListCard(
                        title = stringResource(R.string.custom_order_app_cards),
                        items = installedSelectedAppTargets,
                        labelFor = { target ->
                            remember(target, configuration) { target.getDisplayName(context) }
                        },
                        leadingIcon = { target ->
                            val cd = remember(target, configuration) {
                                targetContentDescription(context, target)
                            }
                            MonochromeTargetIcon(
                                target = target,
                                contentDescription = cd,
                                tintForVector = colors.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onMove = { from, to ->
                            onUpdateAppCardOrder(moveItem(installedSelectedAppTargets, from, to))
                        }
                    )
                }
            }

            MainTabId.STATS -> {
                if (allActiveTargets.isNotEmpty()) {
                    SettingsSectionGroup(title = stringResource(R.string.display_section_stats_apps)) {
                        allActiveTargets.forEachIndexed { index, target ->
                            val visibleInStats = target.key !in statsHiddenTargetKeys
                            val targetName = remember(target, configuration) {
                                target.getDisplayName(context)
                            }
                            val targetCd = remember(target, configuration) {
                                targetContentDescription(context, target)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    MonochromeTargetIcon(
                                        target = target,
                                        contentDescription = targetCd,
                                        tintForVector = colors.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = targetName,
                                        color = colors.onSurface,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Switch(
                                    checked = visibleInStats,
                                    onCheckedChange = { checked ->
                                        onToggleStatsTargetVisibility(target, checked)
                                    },
                                    colors = monochromeSwitchColors()
                                )
                            }
                            if (index < allActiveTargets.lastIndex) {
                                MonochromeDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }
                    }
                }
            }

            MainTabId.FOCUS -> {
                ReorderableListCard(
                    title = stringResource(R.string.custom_order_focus_sections),
                    items = focusSectionOrder,
                    labelFor = { section ->
                        when (section) {
                            FocusSectionId.ROUTINES ->
                                stringResource(R.string.custom_section_focus_routines)
                            FocusSectionId.DAILY_LIMITS ->
                                stringResource(R.string.custom_section_focus_limits)
                            FocusSectionId.POMODORO ->
                                stringResource(R.string.custom_section_focus_pomodoro)
                        }
                    },
                    onMove = { from, to ->
                        onUpdateFocusSectionOrder(moveItem(focusSectionOrder, from, to))
                    }
                )
            }
        }

        Button(
            onClick = { showResetConfirmDialog = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.cardCornerRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.surface,
                contentColor = colors.onSurface
            ),
            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            elevation = null
        ) {
            Text(
                text = stringResource(R.string.custom_reset_button),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showBulkSettingsDialog) {
        BulkToggleSettingsDialog(
            allTargets = allActiveTargets,
            excludedKeys = bulkToggleExcludedKeys,
            onSave = { updatedExcluded ->
                onSaveBulkToggleExcludedKeys(updatedExcluded)
                showBulkSettingsDialog = false
            },
            onDismiss = { showBulkSettingsDialog = false }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            shape = RoundedCornerShape(tokens.cardCornerRadius),
            title = {
                Text(
                    text = stringResource(R.string.custom_reset_dialog_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.custom_reset_dialog_message),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetDefaults()
                    },
                    shape = RoundedCornerShape(tokens.controlCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.destructive,
                        contentColor = tokens.onDestructive
                    ),
                    elevation = null
                ) {
                    Text(
                        text = stringResource(R.string.stats_reset_confirm),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirmDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
                ) {
                    Text(
                        text = stringResource(R.string.stats_reset_cancel),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        )
    }
}

@Composable
private fun DisplayTabSegmentedSelector(
    selectedTab: MainTabId,
    onSelectTab: (MainTabId) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    val tabs = listOf(
        MainTabId.BLOCKER to stringResource(R.string.tab_blocker),
        MainTabId.STATS to stringResource(R.string.tab_stats),
        MainTabId.FOCUS to stringResource(R.string.tab_focus)
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.controlCornerRadius + 2.dp),
        color = colors.surface,
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor)
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { (tab, label) ->
                    val selected = tab == selectedTab
                    Surface(
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        shape = RoundedCornerShape(tokens.controlCornerRadius),
                        color = if (selected) colors.primary else Color.Transparent
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePickerGrid(
    currentTheme: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit
) {
    // Snapshot the active theme when entering Customization so tapping another card
    // never causes the layout to jump under the user's finger.
    val featuredTheme = remember { currentTheme }
    val remainingRows = remember(featuredTheme) {
        AppThemeMode.entries.filter { it != featuredTheme }.chunked(2)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ThemePreviewCard(
            mode = featuredTheme,
            selected = featuredTheme == currentTheme,
            onClick = { onSelectTheme(featuredTheme) },
            modifier = Modifier.fillMaxWidth()
        )
        remainingRows.forEach { rowModes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowModes.forEach { mode ->
                    ThemePreviewCard(
                        mode = mode,
                        selected = mode == currentTheme,
                        onClick = { onSelectTheme(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ThemePreviewCard(
    mode: AppThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    val label = when (mode) {
        AppThemeMode.E_INK_PAPER -> stringResource(R.string.custom_theme_e_ink_paper)
        AppThemeMode.PURE_LIGHT -> stringResource(R.string.custom_theme_pure_light)
        AppThemeMode.OLED_DARK -> stringResource(R.string.custom_theme_oled_dark)
        AppThemeMode.SAGE_CREAM -> stringResource(R.string.custom_theme_sage_cream)
        AppThemeMode.DUSTY_ROSE -> stringResource(R.string.custom_theme_dusty_rose)
        AppThemeMode.INK_IVORY -> stringResource(R.string.custom_theme_ink_ivory)
        AppThemeMode.ESPRESSO_SAND -> stringResource(R.string.custom_theme_espresso_sand)
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = colors.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else tokens.cardBorderWidth,
            color = if (selected) colors.primary else tokens.cardBorderColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            ThemeMiniUiPreview(mode = mode)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    color = colors.onSurface,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.custom_theme_selected_badge),
                            color = colors.onPrimary,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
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

@Composable
internal fun ThemeMiniUiPreview(mode: AppThemeMode) {
    val previewColors = remember(mode) { colorSchemeFor(mode) }
    val previewTokens = remember(mode) { themeTokensFor(mode) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(previewColors.background)
            .border(1.dp, previewTokens.cardBorderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Mini top header & active tab pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(previewColors.onBackground)
            )
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(previewColors.primary)
            )
        }

        // Mini detached card with text lines & active switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(previewColors.surface)
                .border(0.75.dp, previewTokens.cardBorderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(previewColors.onSurface)
                )
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(previewColors.onSurfaceVariant.copy(alpha = 0.55f))
                )
            }
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(11.dp)
                    .clip(CircleShape)
                    .background(previewColors.primary)
                    .padding(1.5.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(previewColors.onPrimary)
                )
            }
        }

        // Mini 5-bar stats chart
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val heights = listOf(0.4f, 0.72f, 0.52f, 1f, 0.65f)
            heights.forEachIndexed { idx, frac ->
                val barColor = when (idx) {
                    0 -> previewTokens.chartTrackColor
                    3 -> previewTokens.chartBarColor
                    else -> previewTokens.chartBarSecondaryColor
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((14f * frac).dp)
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun <T> ReorderableListCard(
    title: String,
    items: List<T>,
    labelFor: @Composable (T) -> String,
    leadingIcon: (@Composable (T) -> Unit)? = null,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalShortBlockerThemeTokens.current
    val moveUpCd = stringResource(R.string.custom_move_up_cd)
    val moveDownCd = stringResource(R.string.custom_move_down_cd)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = colors.surface,
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            MonochromeDivider()

            items.forEachIndexed { index, item ->
                val canMoveUp = index > 0
                val canMoveDown = index < items.lastIndex

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (leadingIcon != null) {
                            leadingIcon(item)
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = labelFor(item),
                            color = colors.onSurface,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OrderArrowButton(
                            up = true,
                            enabled = canMoveUp,
                            contentDescription = moveUpCd,
                            onClick = { onMove(index, index - 1) }
                        )
                        OrderArrowButton(
                            up = false,
                            enabled = canMoveDown,
                            contentDescription = moveDownCd,
                            onClick = { onMove(index, index + 1) }
                        )
                    }
                }

                if (index < items.lastIndex) {
                    MonochromeDivider(modifier = Modifier.padding(horizontal = 14.dp))
                }
            }
        }
    }
}

@Composable
private fun OrderArrowButton(
    up: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (enabled) colors.outline else colors.outlineVariant
    val arrowTint = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f)

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .size(32.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(14.dp)) {
                val strokeWidth = 1.6.dp.toPx()
                val path = Path()
                if (up) {
                    path.moveTo(size.width * 0.2f, size.height * 0.65f)
                    path.lineTo(size.width * 0.5f, size.height * 0.35f)
                    path.lineTo(size.width * 0.8f, size.height * 0.65f)
                } else {
                    path.moveTo(size.width * 0.2f, size.height * 0.35f)
                    path.lineTo(size.width * 0.5f, size.height * 0.65f)
                    path.lineTo(size.width * 0.8f, size.height * 0.35f)
                }
                drawPath(
                    path = path,
                    color = arrowTint,
                    style = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

private fun <T> moveItem(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
        return list
    }
    val mutable = list.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}
