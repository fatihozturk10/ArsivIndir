package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.AudioFormatPreference
import com.example.core.EngineInitState
import com.example.core.SystemChecks
import com.example.core.VideoQualityPreference
import com.example.data.DownloadEntity
import com.example.data.UserSettings
import com.example.ui.components.AuroraStudioBackdrop
import com.example.ui.components.LuminousGlassCard
import com.example.ui.components.NextGenGradientButton
import com.example.ui.components.StorageCleanupBottomSheet
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: UserSettings,
    engineState: EngineInitState,
    isUpdatingYtDlp: Boolean,
    animationsEnabled: Boolean,
    onUpdateYtDlpClick: () -> Unit,
    onDefaultVideoQualitySelected: (VideoQualityPreference) -> Unit,
    onDefaultAudioFormatSelected: (AudioFormatPreference) -> Unit,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onReduceMotionChanged: (Boolean) -> Unit,
    onAutoDetectClipboardChanged: (Boolean) -> Unit,
    onAdBlockerEnabledChanged: (Boolean) -> Unit,
    completedDownloads: List<DownloadEntity> = emptyList(),
    onBulkDeleteCompleted: (List<DownloadEntity>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showStorageCleanupSheet by remember { mutableStateOf(false) }

    var hasSystemNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemNotificationPermission = granted
        if (granted) {
            onNotificationsEnabledChanged(true)
        }
    }

    val totalArchivedBytes = remember(completedDownloads) {
        completedDownloads.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }

    val installedVersion = when (engineState) {
        is EngineInitState.Ready -> engineState.ytDlpVersion
        EngineInitState.Initializing -> stringResource(R.string.engine_initializing)
        is EngineInitState.Failed -> stringResource(R.string.status_failed)
    }

    val lastCheckedText = remember(settings.lastYtDlpCheckMillis) {
        if (settings.lastYtDlpCheckMillis <= 0L) {
            null
        } else {
            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                .format(Date(settings.lastYtDlpCheckMillis))
        }
    }

    AuroraStudioBackdrop(
        animationsEnabled = animationsEnabled,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                horizontal = StudioSpacing.lg,
                vertical = StudioSpacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.lg)
        ) {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StudioTextPrimary
                )
            }

            // 1. Download Folder & Storage Cleanup
            item(key = "storage_group") {
                SettingsGroup(title = stringResource(R.string.settings_storage_section)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.md)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.xs)) {
                            Text(
                                text = stringResource(R.string.settings_storage_path_value),
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_storage_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                    SettingsThinDivider()
                    SettingsKeyValueRow(
                        label = stringResource(R.string.storage_cleanup_total_used),
                        value = if (totalArchivedBytes > 0L) {
                            "${SystemChecks.formatBytes(totalArchivedBytes)} (${completedDownloads.size})"
                        } else {
                            "0 MB"
                        }
                    )
                    NextGenGradientButton(
                        text = stringResource(R.string.storage_cleanup_open_action),
                        icon = Icons.Outlined.CleaningServices,
                        enabled = completedDownloads.isNotEmpty(),
                        animationsEnabled = animationsEnabled,
                        onClick = { showStorageCleanupSheet = true },
                        height = 50.dp,
                        testTag = "settings_storage_cleanup_button",
                        modifier = Modifier
                            .padding(horizontal = StudioSpacing.md)
                            .padding(bottom = StudioSpacing.md)
                    )
                }
            }

            // 2. Default Quality & Audio Format
            item(key = "quality_group") {
                SettingsGroup(title = stringResource(R.string.settings_quality_section)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_video_quality_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_video_quality_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            VideoQualityPreference.entries.forEach { pref ->
                                val selected = settings.defaultVideoQuality == pref
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .pressScaleHaptic(interaction, animationsEnabled)
                                        .clip(StudioCorners.chip)
                                        .background(if (selected) StudioAccentContainer else StudioElevatedSurface)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) StudioAccent else StudioBorder,
                                            shape = StudioCorners.chip
                                        )
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            role = Role.RadioButton,
                                            onClick = { onDefaultVideoQualitySelected(pref) }
                                        )
                                        .testTag("settings_quality_${pref.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pref.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) StudioAccent else StudioTextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    SettingsThinDivider()
                    SettingsAudioOptionRow(
                        label = stringResource(R.string.audio_m4a_label),
                        description = stringResource(R.string.audio_m4a_desc),
                        selected = settings.defaultAudioFormat == AudioFormatPreference.M4A,
                        animationsEnabled = animationsEnabled,
                        onClick = { onDefaultAudioFormatSelected(AudioFormatPreference.M4A) },
                        testTag = "settings_audio_m4a"
                    )
                    SettingsThinDivider()
                    SettingsAudioOptionRow(
                        label = stringResource(R.string.audio_mp3_label),
                        description = stringResource(R.string.audio_mp3_desc),
                        selected = settings.defaultAudioFormat == AudioFormatPreference.MP3,
                        animationsEnabled = animationsEnabled,
                        onClick = { onDefaultAudioFormatSelected(AudioFormatPreference.MP3) },
                        testTag = "settings_audio_mp3"
                    )
                }
            }

            // 3. Notifications & Reduce Motion
            item(key = "preferences_group") {
                SettingsGroup(title = stringResource(R.string.settings_preferences_section)) {
                    val notifDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasSystemNotificationPermission) {
                        stringResource(R.string.settings_notifications_denied_hint)
                    } else {
                        stringResource(R.string.settings_notifications_desc)
                    }
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Notifications,
                        label = stringResource(R.string.settings_notifications_label),
                        description = notifDesc,
                        checked = settings.notificationsEnabled && hasSystemNotificationPermission,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasSystemNotificationPermission) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onNotificationsEnabledChanged(wantEnabled)
                            }
                        },
                        testTag = "settings_notifications_switch"
                    )
                    SettingsThinDivider()
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Animation,
                        label = stringResource(R.string.settings_reduce_motion_label),
                        description = stringResource(R.string.settings_reduce_motion_desc),
                        checked = settings.reduceMotion,
                        onCheckedChange = onReduceMotionChanged,
                        testTag = "settings_reduce_motion_switch"
                    )
                }
            }

            // 4. Smart Tools (Clipboard + Browser Ad Blocker)
            item(key = "smart_group") {
                SettingsGroup(title = stringResource(R.string.settings_smart_section)) {
                    SettingsSwitchRow(
                        icon = Icons.Outlined.ContentPaste,
                        label = stringResource(R.string.settings_auto_clipboard_label),
                        description = stringResource(R.string.settings_auto_clipboard_desc),
                        checked = settings.autoDetectClipboard,
                        onCheckedChange = onAutoDetectClipboardChanged,
                        testTag = "settings_auto_clipboard_switch"
                    )
                    SettingsThinDivider()
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Shield,
                        label = stringResource(R.string.settings_adblock_label),
                        description = stringResource(R.string.settings_adblock_desc),
                        checked = settings.adBlockerEnabled,
                        onCheckedChange = onAdBlockerEnabledChanged,
                        testTag = "settings_adblock_switch"
                    )
                }
            }

            // 5. yt-dlp Version & Update
            item(key = "engine_group") {
                SettingsGroup(title = stringResource(R.string.settings_ytdlp_section)) {
                    SettingsKeyValueRow(
                        label = stringResource(R.string.settings_ytdlp_version_label),
                        value = installedVersion
                    )
                    SettingsThinDivider()
                    SettingsKeyValueRow(
                        label = stringResource(R.string.settings_ytdlp_channel_label),
                        value = stringResource(R.string.settings_ytdlp_channel_stable)
                    )
                    SettingsThinDivider()
                    SettingsKeyValueRow(
                        label = stringResource(R.string.settings_ytdlp_last_checked),
                        value = lastCheckedText ?: stringResource(R.string.settings_ytdlp_never_checked)
                    )
                    SettingsThinDivider()
                    NextGenGradientButton(
                        text = stringResource(
                            if (isUpdatingYtDlp) R.string.settings_updating_ytdlp else R.string.settings_update_ytdlp
                        ),
                        icon = Icons.Outlined.CloudDownload,
                        enabled = !isUpdatingYtDlp,
                        isLoading = isUpdatingYtDlp,
                        animationsEnabled = animationsEnabled,
                        onClick = onUpdateYtDlpClick,
                        height = 50.dp,
                        testTag = "update_ytdlp_button",
                        modifier = Modifier.padding(StudioSpacing.md)
                    )
                }
            }

            item(key = "bottom_space") {
                Spacer(modifier = Modifier.height(StudioSpacing.md))
            }
        }
    }

    if (showStorageCleanupSheet) {
        StorageCleanupBottomSheet(
            completedItems = completedDownloads,
            animationsEnabled = animationsEnabled,
            onBulkDelete = onBulkDeleteCompleted,
            onDismiss = { showStorageCleanupSheet = false }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = StudioTextSecondary,
            modifier = Modifier.padding(horizontal = StudioSpacing.xs)
        )
        LuminousGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = StudioCorners.card
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsThinDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = StudioBorder,
        modifier = Modifier.padding(horizontal = StudioSpacing.md)
    )
}

@Composable
private fun SettingsKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextSecondary
        )
        Text(
            text = value,
            style = StudioMonoLabel,
            color = StudioTextPrimary
        )
    }
}

@Composable
private fun SettingsAudioOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressScaleHaptic(interactionSource, animationsEnabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.sm)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = StudioAccent,
                unselectedColor = StudioTextSecondary
            )
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.sm)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.md)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) StudioAccent else StudioTextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioOnAccent,
                checkedTrackColor = StudioAccent,
                uncheckedThumbColor = StudioTextSecondary,
                uncheckedTrackColor = StudioElevatedSurface,
                uncheckedBorderColor = StudioBorder
            )
        )
    }
}
