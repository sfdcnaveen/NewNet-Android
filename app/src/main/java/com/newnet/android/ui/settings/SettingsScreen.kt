package com.newnet.android.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.BuildConfig
import com.newnet.android.R
import com.newnet.android.core.update.AppUpdateChecker
import com.newnet.android.ui.components.SectionHeader
import com.newnet.android.ui.theme.ThemeMode
import com.newnet.android.ui.update.AppUpdateViewModel

/**
 * Minimal Settings screen:
 * - No explanatory paragraphs or filler helper text.
 * - Errors appear only when an error actually occurs.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updateViewModel: AppUpdateViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "appearance_header") {
            SectionHeader(title = stringResource(R.string.settings_section_appearance))
        }

        item(key = "appearance_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                ThemeMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            ToggleButton(
                                checked = state.settings.themeMode == mode,
                                onCheckedChange = { if (it) viewModel.setThemeMode(mode) },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    stringResource(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> R.string.settings_theme_system
                                            ThemeMode.LIGHT -> R.string.settings_theme_light
                                            ThemeMode.DARK -> R.string.settings_theme_dark
                                        },
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val dynamicColorLabel = stringResource(R.string.settings_dynamic_color)
                            Text(dynamicColorLabel, style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = state.settings.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                modifier = Modifier.semantics { contentDescription = dynamicColorLabel },
                            )
                        }
                    }
                }
            }
        }

        item(key = "keep_awake_header") {
            SectionHeader(title = stringResource(R.string.settings_section_keep_awake))
        }

        item(key = "keep_awake_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Coffee,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val disableOnLockCd = stringResource(R.string.settings_keep_awake_disable_on_lock_cd)
                    Text(
                        text = stringResource(R.string.settings_keep_awake_disable_on_lock),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.settings.keepAwakeDisableOnLock,
                        onCheckedChange = viewModel::setKeepAwakeDisableOnLock,
                        modifier = Modifier.semantics { contentDescription = disableOnLockCd },
                    )
                }
            }
        }

        item(key = "updates_header") {
            SectionHeader(title = stringResource(R.string.settings_section_updates))
        }

        item(key = "updates_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (updateState.availableUpdate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppUpdateChecker.normalizeVersionLabel(BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val subtitle = when {
                                !updateState.isOnline && !updateState.downloading -> stringResource(R.string.status_no_internet)
                                updateState.downloading -> stringResource(R.string.update_downloading_percent, (updateState.progress * 100).toInt())
                                !updateState.status.isNullOrBlank() -> updateState.status.orEmpty()
                                else -> null
                            }
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        when {
                            updateState.checking || updateState.downloading -> {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                            }
                            updateState.availableUpdate != null -> {
                                Button(
                                    onClick = updateViewModel::showDialog,
                                    enabled = updateState.isOnline,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(R.string.action_update))
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = updateViewModel::checkManually,
                                    enabled = updateState.isOnline,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(R.string.action_check))
                                }
                            }
                        }
                    }

                    if (updateState.downloading) {
                        LinearWavyProgressIndicator(
                            progress = { updateState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (updateState.isOnline && !updateState.error.isNullOrBlank()) {
                        Text(
                            text = updateState.error.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        item(key = "about_header") {
            SectionHeader(title = stringResource(R.string.settings_section_about))
        }

        item(key = "about_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://naveenkumarpasupuleti.vercel.app")),
                                )
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_website), maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            val mailUri = Uri.parse(
                                "mailto:naveenkumarpasupuleti@duck.com?subject=${Uri.encode("NewNet-Android feedback")}",
                            )
                            val emailIntent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
                                putExtra(Intent.EXTRA_EMAIL, arrayOf("naveenkumarpasupuleti@duck.com"))
                                putExtra(Intent.EXTRA_SUBJECT, "NewNet-Android feedback")
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(emailIntent, "Feedback"))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_feedback), maxLines = 1)
                    }
                }
            }
        }
    }
}
