package com.example.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.diagnostics.DiagnosticsState
import com.example.diagnostics.FilterInitStatus
import com.example.diagnostics.OriginStatus
import com.example.settings.FilterSettings
import com.example.ui.components.CalmSectionCard
import com.example.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: FilterSettings,
    diagnostics: DiagnosticsState,
    statusMessage: String?,
    onConsumeStatusMessage: () -> Unit,
    onFilteringEnabledChanged: (Boolean) -> Unit,
    onHideNavChanged: (Boolean) -> Unit,
    onHideCardsChanged: (Boolean) -> Unit,
    onBlockRoutesChanged: (Boolean) -> Unit,
    onShowNoticeChanged: (Boolean) -> Unit,
    onReloadInstagram: () -> Unit,
    onClearCache: (String) -> Unit,
    onClearCookiesAndSession: (String) -> Unit,
    onOpenPrivacy: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearSessionDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val cacheClearedSnackbar = stringResource(R.string.settings_cache_cleared_snackbar)
    val sessionClearedSnackbar = stringResource(R.string.settings_session_cleared_snackbar)

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            snackbarHostState.showSnackbar(statusMessage)
            onConsumeStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Reels filtering enabled/disabled + sub-controls
                CalmSectionCard {
                    FilterSwitchRow(
                        title = stringResource(R.string.settings_master_title),
                        description = stringResource(R.string.settings_master_desc),
                        checked = settings.filteringEnabled,
                        onCheckedChange = onFilteringEnabledChanged,
                        switchTag = "switch_filtering_enabled",
                    )

                    if (settings.filteringEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(R.string.settings_filters_advanced_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        FilterSwitchRow(
                            title = stringResource(R.string.settings_hide_nav_title),
                            description = stringResource(R.string.settings_hide_nav_desc),
                            checked = settings.hideReelsNavigation,
                            onCheckedChange = onHideNavChanged,
                            switchTag = "switch_hide_navigation",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilterSwitchRow(
                            title = stringResource(R.string.settings_hide_cards_title),
                            description = stringResource(R.string.settings_hide_cards_desc),
                            checked = settings.hideReelsCards,
                            onCheckedChange = onHideCardsChanged,
                            switchTag = "switch_hide_cards",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilterSwitchRow(
                            title = stringResource(R.string.settings_block_routes_title),
                            description = stringResource(R.string.settings_block_routes_desc),
                            checked = settings.blockDirectReelsRoutes,
                            onCheckedChange = onBlockRoutesChanged,
                            switchTag = "switch_block_routes",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilterSwitchRow(
                            title = stringResource(R.string.settings_show_notice_title),
                            description = stringResource(R.string.settings_show_notice_desc),
                            checked = settings.showBlockedNotice,
                            onCheckedChange = onShowNoticeChanged,
                            switchTag = "switch_show_notice",
                        )
                    }
                }

                // 2. Filtering status
                CalmSectionCard {
                    Text(
                        text = stringResource(R.string.settings_status_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    val (pillText, pillIcon, pillColors) = when {
                        !settings.hasAnyFilterEnabled -> Triple(
                            stringResource(R.string.settings_status_paused),
                            Icons.Outlined.PauseCircle,
                            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        diagnostics.filterInitStatus is FilterInitStatus.Failed -> Triple(
                            stringResource(R.string.settings_status_warning),
                            Icons.Outlined.WarningAmber,
                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        diagnostics.filterInitStatus is FilterInitStatus.DocumentStartActive ||
                            diagnostics.filterInitStatus is FilterInitStatus.FallbackEvaluateActive -> Triple(
                            stringResource(R.string.settings_status_active),
                            Icons.Outlined.CheckCircle,
                            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        else -> Triple(
                            stringResource(R.string.settings_status_not_loaded),
                            Icons.Outlined.Info,
                            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    StatusPill(
                        text = pillText,
                        containerColor = pillColors.first,
                        contentColor = pillColors.second,
                        icon = pillIcon,
                        modifier = Modifier.testTag("settings_filtering_status"),
                    )

                    val originLabel = when (val origin = diagnostics.originStatus) {
                        is OriginStatus.AllowedInstagram -> "Origin: https://${origin.host}"
                        is OriginStatus.BlockedOrExternal -> "Origin: outside allow-list"
                        is OriginStatus.NotActive -> "Origin: waiting for Instagram session"
                    }
                    val engineDetail = when (val init = diagnostics.filterInitStatus) {
                        is FilterInitStatus.DocumentStartActive -> "Injection: document-start (v${diagnostics.filterEngineVersion.ifBlank { "1.1.0" }})"
                        is FilterInitStatus.FallbackEvaluateActive -> "Injection: page-finish fallback"
                        is FilterInitStatus.Failed -> "Engine note: ${init.reason}"
                        is FilterInitStatus.NotStarted -> "Engine: idle until Instagram loads"
                    }
                    Text(
                        text = "$originLabel\n$engineDetail\nHidden elements (session): ${diagnostics.sessionHiddenElementsCount}  |  Redirected routes: ${diagnostics.sessionRedirectedRoutesCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 3, 4, 5. Reload Instagram, Clear cache, Clear cookies/session
                CalmSectionCard {
                    Text(
                        text = stringResource(R.string.settings_actions_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Button(
                        onClick = onReloadInstagram,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_reload_button"),
                    ) {
                        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_reload_instagram))
                    }

                    OutlinedButton(
                        onClick = { onClearCache(cacheClearedSnackbar) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_clear_cache_button"),
                    ) {
                        Icon(imageVector = Icons.Outlined.Cached, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_clear_cache))
                    }
                    Text(
                        text = stringResource(R.string.settings_clear_cache_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedButton(
                        onClick = { showClearSessionDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clear_data_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(imageVector = Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_clear_cookies))
                    }
                    Text(
                        text = stringResource(R.string.settings_clear_cookies_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 6, 7, 8. Privacy information, About ReelLess, App version
                CalmSectionCard {
                    Text(
                        text = stringResource(R.string.settings_info_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("settings_privacy_button")
                            .clickable(onClick = onOpenPrivacy)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_privacy_row),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(R.string.settings_privacy_row_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = stringResource(R.string.settings_about_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_about_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_version_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("settings_app_version"),
                        )
                    }
                }
            }
        }
    }

    if (showClearSessionDialog) {
        AlertDialog(
            onDismissRequest = { showClearSessionDialog = false },
            modifier = Modifier.testTag("clear_data_dialog"),
            title = { Text(stringResource(R.string.settings_clear_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSessionDialog = false
                        onClearCookiesAndSession(sessionClearedSnackbar)
                    },
                    modifier = Modifier.testTag("confirm_clear_data_button"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_dialog_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSessionDialog = false }) {
                    Text(stringResource(R.string.settings_clear_dialog_cancel))
                }
            },
        )
    }
}

@Composable
private fun FilterSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.testTag(switchTag),
        )
    }
}
