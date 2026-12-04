package ua.rienquunreve.svitlyk.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ua.rienquunreve.svitlyk.BuildConfig
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.data.prefs.Settings
import ua.rienquunreve.svitlyk.data.prefs.ThemeMode
import ua.rienquunreve.svitlyk.data.update.UpdateCheckResult
import ua.rienquunreve.svitlyk.data.update.UpdateChecker
import ua.rienquunreve.svitlyk.domain.backup.BackupPresets
import ua.rienquunreve.svitlyk.ui.UpdateUiState
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    isRefreshing: Boolean,
    updateState: UpdateUiState,
    onThemeMode: (ThemeMode) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onNotificationsEnabled: (Boolean) -> Unit,
    onLeadMinutes: (Int) -> Unit,
    onNotifyPowerBack: (Boolean) -> Unit,
    onNotifyPossible: (Boolean) -> Unit,
    onLiveCountdownEnabled: (Boolean) -> Unit,
    onRefreshNotifications: () -> Unit,
    onRefreshIntervalMinutes: (Int) -> Unit,
    onRefreshNow: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenBackupCalculator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic

    fun checkNotifGranted(): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

    var notifGranted by remember { mutableStateOf(checkNotifGranted()) }

    // Re-check permission if the user returns from system settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = checkNotifGranted()
                if (nowGranted && !notifGranted) {
                    onRefreshNotifications()
                }
                notifGranted = nowGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
        if (granted) onNotificationsEnabled(true)
    }

    val liveNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
        if (granted) onLiveCountdownEnabled(true)
    }

    val currentLang = remember(context.resources.configuration.locales) {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val tag = if (!appLocales.isEmpty) appLocales[0]?.language else Format.locale(context).language
        when (tag) {
            "en" -> "en"
            "ru" -> "ru"
            else -> "uk"
        }
    }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun openNotificationSettings() {
        runCatching {
            val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
            }
            context.startActivity(intent)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        // Appearance section
        item(key = "appearance") {
            SettingsCard(title = stringResource(R.string.settings_section_appearance)) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to R.string.settings_theme_system,
                        ThemeMode.LIGHT to R.string.settings_theme_light,
                        ThemeMode.DARK to R.string.settings_theme_dark,
                    ).forEach { (mode, labelRes) ->
                        ChoiceChip(
                            label = stringResource(labelRes),
                            selected = settings.themeMode == mode,
                            onClick = { onThemeMode(mode) },
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.line)
                    Spacer(Modifier.height(6.dp))
                    SwitchRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_desc),
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColor,
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "uk" to R.string.lang_uk,
                        "en" to R.string.lang_en,
                        "ru" to R.string.lang_ru,
                    ).forEach { (tag, labelRes) ->
                        ChoiceChip(
                            label = stringResource(labelRes),
                            selected = currentLang == tag,
                            onClick = {
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags(tag),
                                )
                                onRefreshNotifications()
                            },
                        )
                    }
                }
            }
        }

        // Backup power calculator section
        item(key = "backup") {
            val locale = Format.locale(context)
            val stationName = BackupPresets.displayName(settings.backupProfile, locale)
            val safeCapacityWh = if (settings.backupProfile.capacityWh.isFinite()) {
                settings.backupProfile.capacityWh.coerceAtLeast(0.0).roundToInt()
            } else {
                0
            }
            val capacityLabel = stringResource(R.string.backup_wh_value, safeCapacityWh.toString())
            val chargePercent = settings.backupProfile.currentChargePercent.coerceIn(0, 100)
            val summaryLine = "$stationName · $capacityLabel · $chargePercent%"

            SettingsCard(title = stringResource(R.string.settings_section_backup)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenBackupCalculator)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.backup_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_backup_calculator_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.muted,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = summaryLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.backup_banner_open_cd),
                        tint = semantic.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Notifications section
        item(key = "notifications") {
            SettingsCard(title = stringResource(R.string.settings_section_notifications)) {
                if (Build.VERSION.SDK_INT >= 33 && !notifGranted) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.powerMaybeContainer,
                        border = BorderStroke(1.dp, semantic.line),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = semantic.onPowerMaybeContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.settings_notif_permission_needed),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.onPowerMaybeContainer,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.settings_notif_permission_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onPowerMaybeContainer.copy(alpha = 0.85f),
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(stringResource(R.string.settings_notif_grant))
                                }
                                OutlinedButton(
                                    onClick = { openNotificationSettings() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, semantic.line),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(stringResource(R.string.settings_notif_open_settings))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                SwitchRow(
                    title = stringResource(R.string.settings_notif_enable),
                    subtitle = stringResource(R.string.settings_notif_enable_desc),
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= 33 && !notifGranted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onNotificationsEnabled(enabled)
                    },
                )

                if (settings.notificationsEnabled) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = semantic.line)
                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.settings_lead_time),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            15 to R.string.lead_15m,
                            30 to R.string.lead_30m,
                            60 to R.string.lead_60m,
                        ).forEach { (min, labelRes) ->
                            ChoiceChip(
                                label = stringResource(labelRes),
                                selected = settings.leadMinutes == min,
                                onClick = { onLeadMinutes(min) },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = semantic.line)
                    Spacer(Modifier.height(6.dp))

                    SwitchRow(
                        title = stringResource(R.string.settings_notify_back),
                        subtitle = stringResource(R.string.settings_notify_back_desc),
                        checked = settings.notifyPowerBack,
                        onCheckedChange = onNotifyPowerBack,
                    )

                    Spacer(Modifier.height(4.dp))

                    SwitchRow(
                        title = stringResource(R.string.settings_notify_possible),
                        subtitle = stringResource(R.string.settings_notify_possible_desc),
                        checked = settings.notifyPossible,
                        onCheckedChange = onNotifyPossible,
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(6.dp))

                SwitchRow(
                    title = stringResource(R.string.settings_live_countdown),
                    subtitle = stringResource(R.string.settings_live_countdown_desc),
                    checked = settings.liveCountdownEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= 33 && !notifGranted) {
                            liveNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onLiveCountdownEnabled(enabled)
                        }
                    },
                )

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.settings_alarm_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.muted,
                )
            }
        }

        // Sync section
        item(key = "sync") {
            SettingsCard(title = stringResource(R.string.settings_section_sync)) {
                Text(
                    text = stringResource(R.string.settings_refresh_interval),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        30 to R.string.interval_30m,
                        60 to R.string.interval_1h,
                        120 to R.string.interval_2h,
                        240 to R.string.interval_4h,
                    ).forEach { (min, labelRes) ->
                        ChoiceChip(
                            label = stringResource(labelRes),
                            selected = settings.refreshIntervalMinutes == min,
                            onClick = { onRefreshIntervalMinutes(min) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRefreshNow,
                    enabled = !isRefreshing,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, semantic.line),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_refresh_now))
                }
            }
        }

        // About section
        item(key = "about") {
            SettingsCard(title = stringResource(R.string.settings_section_about)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.settings_version, "v${BuildConfig.VERSION_NAME}")} · ${stringResource(R.string.settings_about_tagline)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.muted,
                )
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = semantic.line)

                // Check for updates action
                val isCheckingUpdate = updateState is UpdateUiState.Checking
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isCheckingUpdate, onClick = onCheckUpdates)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (isCheckingUpdate) {
                            stringResource(R.string.settings_checking_updates)
                        } else {
                            stringResource(R.string.settings_check_updates)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }

                if (updateState is UpdateUiState.Done) {
                    when (val result = updateState.result) {
                        is UpdateCheckResult.UpdateAvailable -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = semantic.powerOnContainer,
                                border = BorderStroke(1.dp, semantic.powerOn.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_update_available, result.latestVersion),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semantic.onPowerOnContainer,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { openUrl(result.apkDownloadUrl ?: result.releaseUrl) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.settings_update_download))
                                        }
                                        if (result.apkDownloadUrl != null) {
                                            OutlinedButton(
                                                onClick = { openUrl(result.releaseUrl) },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, semantic.line),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Text(stringResource(R.string.settings_update_open_release))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        is UpdateCheckResult.UpToDate -> {
                            Text(
                                text = stringResource(R.string.settings_update_up_to_date),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.powerOn,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                        UpdateCheckResult.NoReleaseYet -> {
                            Text(
                                text = stringResource(R.string.settings_update_no_release),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.muted,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                        is UpdateCheckResult.NetworkError -> {
                            Text(
                                text = stringResource(R.string.settings_update_network_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = semantic.line)
                LinkRow(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.settings_website),
                    onClick = { openUrl("https://rienquunreve.com") },
                )
                HorizontalDivider(color = semantic.line)
                LinkRow(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.settings_github),
                    onClick = { openUrl(UpdateChecker.REPO_URL) },
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = semantic.muted,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, semantic.line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.background,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = semantic.line,
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
        ),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.muted,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = semantic.muted,
            modifier = Modifier.size(16.dp),
        )
    }
}
