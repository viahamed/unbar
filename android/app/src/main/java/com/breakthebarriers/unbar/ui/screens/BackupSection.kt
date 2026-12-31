package com.breakthebarriers.unbar.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.backup.BackupInvalidReason
import com.breakthebarriers.unbar.data.backup.BackupMessage
import com.breakthebarriers.unbar.data.backup.RestorePreview
import com.breakthebarriers.unbar.ui.components.AnimatedDialog
import com.breakthebarriers.unbar.ui.components.CompactFilledButton
import com.breakthebarriers.unbar.ui.components.CompactOutlinedButton
import com.breakthebarriers.unbar.ui.components.UnbarAlertDialog
import com.breakthebarriers.unbar.ui.components.primaryButtonColors
import com.breakthebarriers.unbar.ui.components.neutralTextButtonColors
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.StateFlow

/**
 * (next) Settings > Backup: save everything to a file (SAF
 * CreateDocument) or restore from one (SAF OpenDocument). The file is
 * checked before anything changes; the confirm dialog shows what it
 * holds. The logic lives in data/backup/BackupManager.
 */
@Composable
internal fun BackupSection(
    backupBusyFlow: StateFlow<Boolean>,
    backupFileName: () -> String,
    onWriteBackup: (Uri) -> Unit,
    onReadBackup: (Uri) -> Unit
) {
    val context = LocalContext.current
    val busy by backupBusyFlow.collectAsStateWithLifecycle()

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onWriteBackup(uri) }
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onReadBackup(uri) }

    fun noPicker() {
        Toast.makeText(context, context.getString(R.string.backup_no_picker), Toast.LENGTH_LONG).show()
    }

    SettingsCard(title = stringResource(R.string.section_backup)) {
        Text(
            text = stringResource(R.string.backup_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactFilledButton(
                text = stringResource(R.string.backup_create),
                icon = Icons.Rounded.Backup,
                containerColor = MaterialTheme.colorScheme.primary,
                enabled = !busy,
                onClick = {
                    try {
                        createLauncher.launch(backupFileName())
                    } catch (e: ActivityNotFoundException) {
                        noPicker()
                    }
                }
            )
            CompactOutlinedButton(
                text = stringResource(R.string.backup_restore),
                icon = Icons.Rounded.Restore,
                contentColor = MaterialTheme.colorScheme.primary,
                enabled = !busy,
                onClick = {
                    try {
 // .json is often labelled octet-stream or text by
 // file managers; the content is checked anyway.
                        openLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                    } catch (e: ActivityNotFoundException) {
                        noPicker()
                    }
                }
            )
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            }
        }
 // The "not in the file" note under the
 // buttons is gone: the Guide's Backup topic says it.
    }
}

/**
 * The Backup card's toast and restore confirm dialog. Lives at the top of
 * the Settings screen, outside the lazy list, so a result or the dialog
 * is never lost when the card scrolls out of view (or the activity is
 * recreated by a restored language/theme).
 */
@Composable
internal fun BackupRestoreHost(
    pendingRestoreFlow: StateFlow<RestorePreview?>,
    backupMessageFlow: StateFlow<BackupMessage?>,
    connectedFlow: StateFlow<Boolean>,
    onConfirmRestore: () -> Unit,
    onDismissRestore: () -> Unit,
    onConsumeMessage: () -> Unit
) {
    val context = LocalContext.current
    val message by backupMessageFlow.collectAsStateWithLifecycle()
    val pending by pendingRestoreFlow.collectAsStateWithLifecycle()
    val connected by connectedFlow.collectAsStateWithLifecycle()

 // One toast per result.
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        val text = when (m) {
            is BackupMessage.Saved -> context.getString(R.string.backup_saved, m.servers)
            BackupMessage.SaveFailed -> context.getString(R.string.backup_save_failed)
            is BackupMessage.Invalid -> context.getString(
                when (m.reason) {
                    BackupInvalidReason.TOO_LARGE -> R.string.backup_invalid_too_large
                    BackupInvalidReason.NEWER_SCHEMA -> R.string.backup_invalid_newer
                    BackupInvalidReason.MALFORMED -> R.string.backup_invalid_malformed
                    BackupInvalidReason.READ_FAILED -> R.string.backup_read_failed
                }
            )
            is BackupMessage.Restored -> {
                val base = context.getString(
                    R.string.backup_restored,
                    m.result.serversAdded,
                    m.result.serversSkipped,
                    m.result.subscriptionsAdded
                )
                if (m.reconnectNeeded) base + "\n" + context.getString(R.string.backup_restored_reconnect) else base
            }
            BackupMessage.RestoreFailed -> context.getString(R.string.backup_restore_failed)
        }
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        onConsumeMessage()
    }

 // Kept until the exit animation ends, so confirming (which clears
 // the pending restore at once) still animates the dialog out.
    var dialogPreview by remember { mutableStateOf<RestorePreview?>(null) }
    LaunchedEffect(pending) { if (pending != null) dialogPreview = pending }
    val preview = dialogPreview
    if (preview != null) {
        RestoreConfirmDialog(
            preview = preview,
            connected = connected,
            onConfirm = onConfirmRestore,
            onDismiss = {
                dialogPreview = null
                onDismissRestore()
            }
        )
    }
}

@Composable
private fun RestoreConfirmDialog(
    preview: RestorePreview,
    connected: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val confirmSource = remember { MutableInteractionSource() }
    val cancelSource = remember { MutableInteractionSource() }
    AnimatedDialog(onDismiss = onDismiss) { dismiss ->
        UnbarAlertDialog(
            warningIcon = true,
            onDismissRequest = dismiss,
            title = { Text(text = stringResource(R.string.backup_restore_title)) },
            text = {
                // No verticalScroll here: UnbarAlertDialog already
                // scrolls its text (max 420dp). A second scroll inside
                // it is measured with an unbounded height and crashes.
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val backup = preview.backup
                    if (backup.createdAtMs > 0L) {
                        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(backup.createdAtMs))
                        Text(
                            text = if (backup.appVersionName.isNotBlank()) {
                                stringResource(R.string.backup_restore_from_version, date, backup.appVersionName)
                            } else {
                                stringResource(R.string.backup_restore_from, date)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(InnerPanelRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CountRow(stringResource(R.string.backup_count_servers), preview.servers)
                            CountRow(stringResource(R.string.backup_count_subscriptions), preview.subscriptions)
                            if (preview.lists.customResolvers > 0) {
                                CountRow(stringResource(R.string.backup_count_custom), preview.lists.customResolvers)
                            }
                            if (preview.lists.importedResolvers > 0) {
                                CountRow(stringResource(R.string.backup_count_import), preview.lists.importedResolvers)
                            }
                            if (preview.lists.bypassDomains > 0) {
                                CountRow(stringResource(R.string.custom_bypass_list), preview.lists.bypassDomains)
                            }
                            if (preview.lists.perAppApps > 0) {
                                CountRow(stringResource(R.string.per_app_routing), preview.lists.perAppApps)
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.backup_restore_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (connected) {
                        Text(
                            text = stringResource(R.string.backup_restore_reconnect_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = UnbarButtonShape,
                    colors = primaryButtonColors(),
                    onClick = { confirm { onConfirm() } },
                    interactionSource = confirmSource,
                    modifier = Modifier.pressScale(confirmSource, 0.95f)
                ) {
                    Text(stringResource(R.string.backup_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = dismiss,
                    colors = neutralTextButtonColors(),
                    interactionSource = cancelSource,
                    modifier = Modifier.pressScale(cancelSource, 0.95f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun CountRow(label: String, value: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = localizedNumber(value),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
