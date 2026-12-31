package com.mda.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mda.app.ui.components.MdaButton
import com.mda.app.ui.components.MdaInput
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.MdaSwitch
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.SettingItem
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.theme.ThemeMode
import com.mda.app.ui.theme.isDark

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
) {
    val state by viewModel.uiState.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val useMiniPlayer by viewModel.useMiniPlayer.collectAsState()
    val context = LocalContext.current
    val darkEnabled = themeMode.isDark(isSystemInDarkTheme())

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/xml"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportOpml(context, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(title = "Settings")

        if (state.isLoading) {
            MdaStatusBanner(
                message = "Loading settings",
                type = StatusBannerType.Loading,
            )
        }

        if (!state.error.isNullOrBlank()) {
            MdaStatusBanner(
                message = state.error.orEmpty(),
                type = StatusBannerType.Error,
                onDismiss = viewModel::dismissBanner,
            )
        }

        if (!state.infoMessage.isNullOrBlank()) {
            MdaStatusBanner(
                message = state.infoMessage.orEmpty(),
                type = StatusBannerType.Info,
                onDismiss = viewModel::dismissBanner,
            )
        }

        SettingItem(
            title = "Feed daily refresh",
            description = "Feeds are refreshed once per day at a single global time.",
            showAction = false,
            content = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MdaInput(
                        value = state.refreshTimeDraft,
                        onValueChange = viewModel::updateRefreshTimeDraft,
                        placeholder = "03:00",
                        modifier = Modifier.weight(1f),
                    )
                    MdaButton(
                        text = "Save time",
                        primary = true,
                        height = 36.dp,
                        radius = 8.dp,
                        enabled = !state.isSaving,
                        onClick = viewModel::saveRefreshTime,
                        modifier = Modifier.widthIn(min = 116.dp),
                    )
                }
            },
        )

        SettingItem(
            title = "Use dark theme",
            description = "Use this option if it feels more comfortable for you.",
            action = {
                MdaSwitch(
                    checked = darkEnabled,
                    contentDescription = "Use dark theme",
                    onCheckedChange = { checked ->
                        viewModel.setThemeMode(if (checked) ThemeMode.Dark else ThemeMode.Light)
                    },
                )
            },
        )

        val (proxyDescription, isProxyError) = formatProxyDescription(
            proxyConfigured = state.settings.proxyConfigured,
            proxyEnabled = state.settings.proxyEnabled,
            proxyStatus = state.proxyStatus,
        )
        SettingItem(
            title = "Use SOCKS5 proxy",
            description = proxyDescription,
            descriptionColor = if (isProxyError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            action = {
                MdaSwitch(
                    checked = state.settings.proxyEnabled,
                    enabled = state.settings.proxyConfigured && !state.isSaving,
                    contentDescription = "Use SOCKS5 proxy",
                    onCheckedChange = viewModel::toggleProxy,
                )
            },
        )

        SettingItem(
            title = "Use mini player",
            description = "Control playback from any screen with compact player.",
            action = {
                MdaSwitch(
                    checked = useMiniPlayer,
                    contentDescription = "Use mini player",
                    onCheckedChange = viewModel::setUseMiniPlayer,
                )
            },
        )

        SettingItem(
            title = "Export OPML",
            description = "Download the current subscription list as an OPML file.",
            action = {
                MdaButton(
                    text = "Export OPML",
                    primary = true,
                    height = 36.dp,
                    radius = 6.dp,
                    enabled = !state.isSaving,
                    onClick = { exportLauncher.launch("mda-subscriptions.opml") },
                    modifier = Modifier.widthIn(min = 115.dp),
                )
            },
        )

        SettingItem(
            title = "Session",
            description = "End the current session",
            action = {
                MdaButton(
                    text = "Log out",
                    primary = false,
                    height = 32.dp,
                    radius = 6.dp,
                    elevation = 0.dp,
                    onClick = viewModel::logout,
                    modifier = Modifier.widthIn(min = 113.dp),
                )
            },
        )

        Text(
            text = "Current app build: ${state.settings.appBuild ?: "dev"}",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun formatProxyDescription(
    proxyConfigured: Boolean,
    proxyEnabled: Boolean,
    proxyStatus: com.mda.app.data.model.ProxyRuntimeStatus?,
): Pair<String, Boolean> {
    if (!proxyConfigured) {
        return "Proxy runtime configuration is not available." to false
    }
    if (!proxyEnabled || proxyStatus?.status == "off") {
        return "Turn on if direct connection update fails." to false
    }
    if (proxyStatus?.status == "ok") {
        val details = buildList {
            proxyStatus.externalIp?.takeIf { it.isNotBlank() }?.let { add("Current IP: $it") }
            proxyStatus.country?.takeIf { it.isNotBlank() }?.let { add("Geo: $it") }
        }
        return if (details.isEmpty()) {
            "Proxy is on" to false
        } else {
            details.joinToString("\n") to false
        }
    }
    if (proxyStatus?.status == "error") {
        return "Information is unavailable due to an error." to true
    }
    return "Checking proxy status..." to false
}
