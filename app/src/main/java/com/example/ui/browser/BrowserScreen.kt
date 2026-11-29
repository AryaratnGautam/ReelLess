package com.example.ui.browser

import android.content.Context
import android.content.Intent
import android.view.View
import android.webkit.WebView
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.BrowserError
import com.example.browser.BrowserUiState
import com.example.browser.BrowserViewModel
import com.example.browser.InstagramNavigationPolicy

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.deliverFileChooserResult(uri?.let { arrayOf(it) })
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        viewModel.deliverFileChooserResult(
            if (uris.isEmpty()) null else uris.toTypedArray()
        )
    }

    LaunchedEffect(uiState.pendingFileChooser) {
        val req = uiState.pendingFileChooser ?: return@LaunchedEffect
        runCatching {
            if (req.allowMultiple) {
                multiFileLauncher.launch(req.mimeTypes)
            } else {
                singleFileLauncher.launch(req.mimeTypes)
            }
        }.onFailure {
            viewModel.deliverFileChooserResult(null)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushCookies()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = uiState.canGoBack) {
        viewModel.onNavigateBack()
    }

    BrowserScreenContent(
        uiState = uiState,
        onRetryClick = viewModel::onRetry,
        onOpenSettings = onOpenSettings,
        onDismissBlockedNotice = viewModel::dismissBlockedNotice,
        onConfirmExternalUrl = { url ->
            viewModel.dismissExternalUrlDialog()
            launchExternalBrowser(context, url)
        },
        onDismissExternalUrl = viewModel::dismissExternalUrlDialog,
        onOpenInstagramExternalFallback = {
            launchExternalBrowser(context, InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
        },
        webViewFactory = { ctx ->
            viewModel.attachWebView(ctx) ?: View(ctx)
        },
        webViewRelease = { view ->
            if (view is WebView) {
                viewModel.detachWebView(view)
            }
        },
        modifier = modifier,
    )
}

@Composable
fun BrowserScreenContent(
    uiState: BrowserUiState,
    onRetryClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBlockedNotice: () -> Unit,
    onConfirmExternalUrl: (String) -> Unit,
    onDismissExternalUrl: () -> Unit,
    onOpenInstagramExternalFallback: () -> Unit,
    webViewFactory: (Context) -> View,
    webViewRelease: (View) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.navigationBars)
                        .union(WindowInsets.ime)
                ),
        ) {
            if (uiState.error != null) {
                BrowserErrorState(
                    error = uiState.error,
                    onRetry = onRetryClick,
                    onOpenSettings = onOpenSettings,
                    onOpenExternal = onOpenInstagramExternalFallback,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                AndroidView(
                    factory = webViewFactory,
                    onRelease = webViewRelease,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("instagram_webview"),
                )
            }

            if (uiState.isLoading && uiState.error == null) {
                LinearProgressIndicator(
                    progress = { (uiState.loadingProgress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(2.dp)
                        .testTag("browser_loading_bar"),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = uiState.rendererUnresponsive && uiState.error == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    NoticeBanner(
                        icon = Icons.Outlined.WarningAmber,
                        text = stringResource(R.string.browser_renderer_unresponsive),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        testTag = "renderer_unresponsive_banner",
                        actionText = stringResource(R.string.browser_error_retry),
                        onAction = onRetryClick,
                    )
                }

                AnimatedVisibility(
                    visible = uiState.filterWarning && uiState.error == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    NoticeBanner(
                        icon = Icons.Outlined.WarningAmber,
                        text = stringResource(R.string.browser_filter_warning),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        testTag = "filter_warning_banner",
                        actionText = stringResource(R.string.browser_error_settings),
                        onAction = onOpenSettings,
                    )
                }

                AnimatedVisibility(
                    visible = uiState.showBlockedNoticeBanner,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        modifier = Modifier.testTag("blocked_reels_notice"),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        tonalElevation = 4.dp,
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.browser_blocked_notice),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            IconButton(
                                onClick = onDismissBlockedNotice,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_dismiss),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Discreet floating Settings trigger positioned above Instagram's bottom nav bar
            // so the screen stays chrome-free while Settings remains deliberately accessible.
            Surface(
                onClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 72.dp)
                    .size(48.dp)
                    .testTag("open_settings_button"),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 3.dp,
                shadowElevation = 3.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_settings),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    val externalUrl = uiState.pendingExternalUrl
    if (externalUrl != null) {
        AlertDialog(
            onDismissRequest = onDismissExternalUrl,
            modifier = Modifier.testTag("external_link_dialog"),
            title = {
                Text(text = stringResource(R.string.browser_external_dialog_title))
            },
            text = {
                Text(text = stringResource(R.string.browser_external_dialog_body))
            },
            confirmButton = {
                Button(onClick = { onConfirmExternalUrl(externalUrl) }) {
                    Text(stringResource(R.string.browser_external_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissExternalUrl) {
                    Text(stringResource(R.string.browser_external_dialog_cancel))
                }
            },
        )
    }
}

@Composable
private fun NoticeBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) {
                Text(actionText)
            }
        }
    }
}

@Composable
private fun BrowserErrorState(
    error: BrowserError,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val detailText = when (error) {
        is BrowserError.NetworkOrPage -> error.message
        is BrowserError.Timeout -> stringResource(R.string.browser_error_timeout)
        is BrowserError.WebViewInitFailed -> stringResource(R.string.browser_error_webview_init)
        is BrowserError.RendererCrashed -> stringResource(R.string.browser_error_renderer_crashed)
    }

    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .padding(24.dp)
            .testTag("browser_error_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(44.dp),
        )
        Text(
            text = stringResource(R.string.browser_error_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = detailText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.browser_login_limit_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("browser_retry_button"),
        ) {
            Text(stringResource(R.string.browser_error_retry))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.browser_error_settings))
            }
            OutlinedButton(
                onClick = onOpenExternal,
                modifier = Modifier.weight(1.4f),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.browser_open_external),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun launchExternalBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
