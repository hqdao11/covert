package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UserPreferences
import com.example.ui.components.HairlineCard
import com.example.ui.components.MonoOutlinedButton
import com.example.ui.components.MonoSectionHeader
import com.example.ui.components.MonoSelectableChip
import com.example.ui.theme.SansFont
import com.example.ui.theme.ThemeMode
import com.example.util.FileUtils

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    cacheSizeBytes: Long,
    onThemeChange: (ThemeMode) -> Unit,
    onDefaultImageQualityChange: (Int) -> Unit,
    onDefaultMp3BitrateChange: (Int) -> Unit,
    onAutoSaveChange: (Boolean) -> Unit,
    onQuickNotificationChange: (Boolean) -> Unit,
    onAddQuickTile: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Appearance
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonoSectionHeader(title = stringResource(R.string.settings_appearance))
                    HairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonoSelectableChip(
                                    label = stringResource(R.string.theme_dark),
                                    selected = prefs.themeMode == ThemeMode.DARK,
                                    onClick = { onThemeChange(ThemeMode.DARK) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_dark_chip")
                                )
                                MonoSelectableChip(
                                    label = stringResource(R.string.theme_light),
                                    selected = prefs.themeMode == ThemeMode.LIGHT,
                                    onClick = { onThemeChange(ThemeMode.LIGHT) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_light_chip")
                                )
                                MonoSelectableChip(
                                    label = stringResource(R.string.theme_system),
                                    selected = prefs.themeMode == ThemeMode.SYSTEM,
                                    onClick = { onThemeChange(ThemeMode.SYSTEM) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_system_chip")
                                )
                            }
                        }
                    }
                }
            }

            // Defaults
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonoSectionHeader(title = stringResource(R.string.settings_defaults))
                    HairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Default image quality
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.opt_quality),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${prefs.defaultImageQuality}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = SansFont,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = prefs.defaultImageQuality.toFloat(),
                                    onValueChange = { onDefaultImageQualityChange(it.toInt()) },
                                    valueRange = 20f..100f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.testTag("settings_quality_slider")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            // Default MP3 bitrate
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.opt_bitrate),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(96, 128, 192, 256).forEach { kbps ->
                                        MonoSelectableChip(
                                            label = "${kbps}",
                                            selected = prefs.defaultMp3Bitrate == kbps,
                                            onClick = { onDefaultMp3BitrateChange(kbps) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            // Auto save switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_auto_save),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.settings_auto_save_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = prefs.autoSaveToDevice,
                                    onCheckedChange = onAutoSaveChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.testTag("settings_autosave_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Notification bar shortcuts
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonoSectionHeader(title = stringResource(R.string.settings_shortcut_section))
                    HairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_pin_notification),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.settings_pin_notification_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = prefs.quickNotificationEnabled,
                                    onCheckedChange = onQuickNotificationChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.testTag("settings_pin_notif_switch")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_add_qs_tile),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.settings_add_qs_tile_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                MonoOutlinedButton(
                                    text = stringResource(R.string.settings_add_qs_button),
                                    onClick = onAddQuickTile,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("settings_add_qs_tile_button")
                                )
                            }
                        }
                    }
                }
            }

            // Storage
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonoSectionHeader(title = stringResource(R.string.settings_storage))
                    HairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_clear_cache),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = FileUtils.formatFileSize(cacheSizeBytes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = SansFont),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MonoOutlinedButton(
                                text = stringResource(R.string.confirm_button),
                                onClick = onClearCache,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CleaningServices,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("settings_clear_cache_button")
                            )
                        }
                    }
                }
            }

            // About
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonoSectionHeader(title = stringResource(R.string.settings_about))
                    HairlineCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_about_card"),
                        onClick = {
                            runCatching {
                                uriHandler.openUri("https://github.com/hqdao11/covert")
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Phiên Bản 1.2.2 - by Hoàng Quang Đạo",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
