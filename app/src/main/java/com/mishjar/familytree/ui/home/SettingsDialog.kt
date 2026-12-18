package com.mishjar.familytree.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.mishjar.familytree.BuildConfig
import com.mishjar.familytree.R
import com.mishjar.familytree.data.DateUtils
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkFaint
import com.mishjar.familytree.ui.theme.InkMuted
import com.mishjar.familytree.update.UpdateState

@Composable
fun SettingsDialog(
    autoCheck: Boolean,
    updateState: UpdateState,
    onToggleAutoCheck: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GoldSoft.copy(alpha = 0.6f),
                    ) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = DeepGreen,
                            modifier = Modifier.padding(10.dp).size(26.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = stringResource(R.string.update_current_version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = Gold,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.update_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = GoldSoft.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, Gold.copy(alpha = 0.22f)),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.update_auto_check),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Ink,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.update_auto_check_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Switch(checked = autoCheck, onCheckedChange = onToggleAutoCheck)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onCheckNow,
                    enabled = !updateState.checking,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                ) {
                    if (updateState.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CardCream,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_checking))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_check_now), fontWeight = FontWeight.Bold)
                    }
                }

                UpdateStatus(state = updateState, onDownload = onDownload, onInstall = onInstall)

                if (updateState.lastCheckAt > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.update_last_checked,
                            DateUtils.shortDate(updateState.lastCheckAt),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkFaint,
                    )
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.update_repo, BuildConfig.UPDATE_REPO),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkFaint,
                    )
                }

                Spacer(Modifier.height(14.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.close), color = InkMuted)
                }
            }
        }
    }
}

@Composable
private fun UpdateStatus(state: UpdateState, onDownload: () -> Unit, onInstall: () -> Unit) {
    val release = state.release
    when {
        release != null -> {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GoldSoft.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Gold.copy(alpha = 0.3f)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.update_available_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepGreen,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.update_available_message, release.version),
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink,
                    )
                    if (release.notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = release.notes.lines().take(5).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (state.downloading) {
                        Text(
                            text = stringResource(R.string.update_downloading, state.downloadProgress),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (state.downloadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = DeepGreen,
                            trackColor = GoldSoft,
                        )
                    } else if (state.downloadedApkPath != null) {
                        Text(
                            text = stringResource(R.string.update_downloaded),
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepGreen,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onInstall,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                        ) {
                            Icon(Icons.Outlined.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_install), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_download), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (state.downloadError) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (release.apkUrl.isNullOrBlank()) stringResource(R.string.update_no_apk)
                            else stringResource(R.string.update_download_failed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        state.upToDate && state.manual -> {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.update_up_to_date),
                style = MaterialTheme.typography.bodySmall,
                color = DeepGreen,
            )
        }
        state.error && state.manual -> {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.update_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

