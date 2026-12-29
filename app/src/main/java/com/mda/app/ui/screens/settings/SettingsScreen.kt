package com.mda.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mda.app.BuildConfig
import com.mda.app.ui.components.MdaPrimaryButton
import com.mda.app.ui.components.MdaSecondaryButton
import com.mda.app.ui.components.MdaTextField
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.SettingCard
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            PageHeader(title = "Settings")
        }

        if (!state.error.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = state.error.orEmpty(),
                    isError = true,
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        if (!state.infoMessage.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = state.infoMessage.orEmpty(),
                    isError = false,
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        // Feed daily refresh
        item {
            SettingCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Feed daily refresh",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Feeds are refreshed once per day at a single global time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MdaTextField(
                        value = state.refreshTimeDraft,
                        onValueChange = viewModel::updateRefreshTimeDraft,
                        placeholder = "03:00",
                        modifier = Modifier.weight(1f),
                    )
                    MdaPrimaryButton(
                        text = "Save time",
                        enabled = !state.isSaving,
                        onClick = viewModel::saveRefreshTime,
                        modifier = Modifier.width(116.dp),
                    )
                }
            }
        }

        // Use dark theme
        item {
            SettingToggleCard(
                title = "Use dark theme",
                description = "Use this option if it feels more comfortable for you.",
                checked = darkEnabled,
                onCheckedChange = { checked ->
                    viewModel.setThemeMode(if (checked) ThemeMode.Dark else ThemeMode.Light)
                },
            )
        }

        // Use SOCKS5 proxy
        item {
            val proxy = state.proxyStatus
            val desc = buildString {
                append("Turn on if direct connection update fails.")
                if (proxy != null && !proxy.externalIp.isNullOrBlank()) {
                    append("\nCurrent IP: ${proxy.externalIp}")
                    if (!proxy.country.isNullOrBlank()) append(" (${proxy.country})")
                }
                if (proxy != null && !proxy.error.isNullOrBlank()) {
                    append("\n${proxy.error}")
                }
            }
            SettingToggleCard(
                title = "Use SOCKS5 proxy",
                description = desc,
                checked = state.settings.proxyEnabled,
                enabled = state.settings.proxyConfigured && !state.isSaving,
                onCheckedChange = viewModel::toggleProxy,
            )
        }

        // Use mini player
        item {
            SettingToggleCard(
                title = "Use mini player",
                description = "Control playback from any screen with compact player.",
                checked = useMiniPlayer,
                onCheckedChange = viewModel::setUseMiniPlayer,
            )
        }

        // Export OPML
        item {
            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Export OPML",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Download the current subscription list as an OPML file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MdaPrimaryButton(
                        text = "Export OPML",
                        enabled = !state.isSaving,
                        onClick = { exportLauncher.launch("mda-subscriptions.opml") },
                    )
                }
            }
        }

        // Server & Account
        item {
            SettingCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Server & Account",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Server: ${BuildConfig.MDA_BASE_URL}\nServer build: ${state.settings.appBuild ?: "dev"}\nAndroid app: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MdaSecondaryButton(
                    text = "Log out",
                    destructive = true,
                    onClick = viewModel::logout,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.background,
                    uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                ),
            )
        }
    }
}
