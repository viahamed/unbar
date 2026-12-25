package com.breakthebarriers.unbar.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.config.ServerValidation
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.db.SubscriptionEntity
import com.breakthebarriers.unbar.data.subscription.SubscriptionErrorKind
import com.breakthebarriers.unbar.data.subscription.SubscriptionStatus
import com.breakthebarriers.unbar.ui.components.AnimatedDialog
import com.breakthebarriers.unbar.ui.components.ImportConfigForm
import com.breakthebarriers.unbar.ui.components.UnbarAlertDialog
import com.breakthebarriers.unbar.ui.components.UnbarSwitch
import com.breakthebarriers.unbar.ui.components.WarningBox
import com.breakthebarriers.unbar.ui.components.accentButtonColors
import com.breakthebarriers.unbar.ui.components.neutralTextButtonColors
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape
import com.breakthebarriers.unbar.ui.theme.UnbarChipShape
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import com.breakthebarriers.unbar.ui.theme.onFill
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AddSheet(
    page: AddSheetPage,
    onPageChange: (AddSheetPage) -> Unit,
    importPrefill: String,
    onImportConfig: (String) -> String?,
    onOpenQrScanner: () -> Unit,
    servers: List<ServerEntity>,
    onSaveServer: (ServerEntity?, String, String, String) -> Unit,
    subscriptionUrl: String,
    onSubscriptionUrlChange: (String) -> Unit,
    subscriptions: List<SubscriptionEntity>,
    subscriptionStatus: SubscriptionStatus?,
    isUpdatingSubscription: Boolean,
    onAddOrUpdateSubscription: () -> Unit,
    editingSubscriptionId: Long?,
    onUpdateSubscriptionUrl: (Long) -> Unit,
    onDismiss: () -> Unit
) {
 // (A4, an older build): scale+fade enter/exit instead of popping in/out.
    AnimatedDialog(onDismiss = onDismiss) { dismiss ->
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(OuterCardRadius),
                border = BorderStroke(1.5.dp, UnbarOrange),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 640.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.add_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    when (page) {
                        AddSheetPage.Cards -> {
                            AddSheetCard(
                                icon = Icons.Rounded.QrCodeScanner,
                                titleRes = R.string.import_config,
                                subtitleRes = R.string.add_card_import_subtitle,
                                onClick = { onPageChange(AddSheetPage.Import) }
                            )
                            AddSheetCard(
                                icon = Icons.Rounded.Edit,
                                titleRes = R.string.add_server_cta,
                                subtitleRes = R.string.add_card_server_subtitle,
                                onClick = { onPageChange(AddSheetPage.Manual) }
                            )
                            AddSheetCard(
                                icon = Icons.Rounded.Link,
                                titleRes = R.string.subscription_title,
                                subtitleRes = R.string.add_card_subscription_subtitle,
                                onClick = { onPageChange(AddSheetPage.Subscription) }
                            )
                        }
                        AddSheetPage.Import -> {
                            AddSheetBackButton(onClick = { onPageChange(AddSheetPage.Cards) })
                            ImportConfigForm(
                                initialText = importPrefill,
 // ignore a second tap during the exit animation.
                                onImport = { raw -> if (isClosing) null else onImportConfig(raw) },
                                onScanQr = {
 // Close the sheet first so the
 // scanner opens cleanly; the
 // scanned value re-opens the sheet
 // on the Import page pre-filled.
 // once per open.
                                    confirm { onOpenQrScanner() }
                                },
                                onDismiss = dismiss
                            )
                        }
                        AddSheetPage.Manual -> {
                            AddSheetBackButton(onClick = { onPageChange(AddSheetPage.Cards) })
                            ServerEditorForm(
                                initial = null,
                                existingServers = servers,
                                onSave = { name, zone, key ->
 // once per open.
                                    if (!isClosing) onSaveServer(null, name, zone, key)
                                },
                                onDismiss = dismiss
                            )
                        }
                        AddSheetPage.Subscription -> {
                            AddSheetBackButton(onClick = { onPageChange(AddSheetPage.Cards) })
                            SubscriptionAddForm(
                                url = subscriptionUrl,
                                onUrlChange = onSubscriptionUrlChange,
                                subscriptions = subscriptions,
                                subscriptionStatus = subscriptionStatus,
                                isUpdating = isUpdatingSubscription,
                                onAddOrUpdate = onAddOrUpdateSubscription,
                                editingSubscriptionId = editingSubscriptionId,
                                onUpdateSubscription = onUpdateSubscriptionUrl,
                                onDismiss = dismiss
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddSheetBackButton(onClick: () -> Unit) {
    val backSource = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        colors = neutralTextButtonColors(),
        interactionSource = backSource,
        modifier = Modifier.pressScale(backSource, 0.95f)
    ) {
        Text(text = (if (LocalLayoutDirection.current == LayoutDirection.Rtl) "› " else "‹ ") + stringResource(R.string.back), maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun AddSheetCard(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(InnerPanelRadius),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = UnbarOrange,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun SubscriptionAddForm(
    url: String,
    onUrlChange: (String) -> Unit,
    subscriptions: List<SubscriptionEntity>,
    subscriptionStatus: SubscriptionStatus?,
    isUpdating: Boolean,
    onAddOrUpdate: () -> Unit,
    editingSubscriptionId: Long?,
    onUpdateSubscription: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val pasteSource = remember { MutableInteractionSource() }
    val addSource = remember { MutableInteractionSource() }
    val cancelSource = remember { MutableInteractionSource() }
 // In edit mode the action updates the existing subscription by id
 // (its servers stay linked); otherwise it adds a new subscription.
    val submit: () -> Unit = {
        val id = editingSubscriptionId
        if (id != null) {
            onUpdateSubscription(id)
        } else {
            onAddOrUpdate()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            label = { Text(stringResource(R.string.subscription_url_label), maxLines = 1, softWrap = false) },
            placeholder = { Text("https://...") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    keyboardController?.hide()
                    submit()
                }
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                shape = UnbarButtonShape,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = UnbarOrange),
                onClick = {
                    val pasted = clipboardManager.getText()?.text?.trim().orEmpty()
                    if (pasted.isNotEmpty()) {
                        onUrlChange(pasted)
                    }
                },
                interactionSource = pasteSource,
                modifier = Modifier.weight(1f).pressScale(pasteSource, 0.95f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.subscription_paste),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                shape = UnbarButtonShape,
                onClick = {
                    keyboardController?.hide()
                    submit()
                },
                enabled = url.isNotBlank() && !isUpdating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = UnbarOrange,
                    contentColor = onFill(UnbarOrange)
                ),
                interactionSource = addSource,
                modifier = Modifier.weight(1f).pressScale(addSource, 0.95f, enabled = url.isNotBlank() && !isUpdating)
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(
                        if (editingSubscriptionId != null) R.string.save else R.string.add_action
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        SubscriptionStatusLine(
            status = effectiveSubscriptionStatus(subscriptionStatus, subscriptions)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onDismiss,
                colors = neutralTextButtonColors(),
                interactionSource = cancelSource,
                modifier = Modifier.pressScale(cancelSource, 0.95f)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

internal fun effectiveSubscriptionStatus(
    subscriptionStatus: SubscriptionStatus?,
    subscriptions: List<SubscriptionEntity>
): SubscriptionStatus {
    if (subscriptionStatus != null) {
        return subscriptionStatus
    }
    val latest = subscriptions
        .filter { it.lastUpdatedMs != null }
        .maxByOrNull { it.lastUpdatedMs ?: 0L }
    return if (latest != null) {
        SubscriptionStatus.Updated(serverCount = latest.serverCount, skippedCount = 0)
    } else {
        SubscriptionStatus.NeverUpdated
    }
}

@Composable
internal fun SubscriptionCard(
    subscriptions: List<SubscriptionEntity>,
    subscriptionStatus: SubscriptionStatus?,
    isUpdating: Boolean,
    autoUpdateSubscriptions: Boolean,
    onSetAutoUpdate: (Boolean) -> Unit
) {
    val status = effectiveSubscriptionStatus(subscriptionStatus, subscriptions)
    val autoUpdateSource = remember { MutableInteractionSource() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OuterCardRadius),
        border = BorderStroke(1.5.dp, UnbarOrange),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
 // Header: icon + "Subscription" + status pill in one
 // row. The title never shrinks; the status takes what is left
 // on the right and ellipsizes at 320dp / large font.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_subscription),
                    contentDescription = null,
                    tint = UnbarOrange,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.subscription_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    SubscriptionStatusTrailing(status = status)
                }
            }

            if (status is SubscriptionStatus.Error) {
                WarningBox(
                    text = subscriptionErrorMessage(status)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .semantics(mergeDescendants = true) {}
                    .toggleable(
                        value = autoUpdateSubscriptions,
                        onValueChange = onSetAutoUpdate,
                        role = Role.Switch,
                        interactionSource = autoUpdateSource,
                        indication = null
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.subscription_auto_update),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
 // Switch model 2 blue (see
 // UnbarSwitch): ON = brand blue, OFF = neutral
 // grey by design.
                UnbarSwitch(
                    checked = autoUpdateSubscriptions,
                    onCheckedChange = null,
                    modifier = Modifier.pressScale(autoUpdateSource, 0.95f),
                    interactionSource = autoUpdateSource,
                    interactive = false
                )
            }

        }
    }
}

// The status at the right of the subscription banner header (V1):
// Updated is an orange pill with the server count; Updating a small
// spinner + text; NeverUpdated muted text. Error is rendered as its
// own row below the header (too long for the header slot).
@Composable
internal fun SubscriptionStatusTrailing(status: SubscriptionStatus) {
    when (status) {
        SubscriptionStatus.NeverUpdated -> {
            Text(
                text = stringResource(R.string.subscription_never_updated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        SubscriptionStatus.Updating -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = UnbarOrange
                )
                Text(
                    text = stringResource(R.string.subscription_updating),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
        is SubscriptionStatus.Updated -> {
            Surface(
                color = UnbarOrange,
 // 8dp like the other chips, not a capsule.
                shape = UnbarChipShape
            ) {
                Text(
                    text = pluralStringResource(R.plurals.subscription_status_pill, status.serverCount, status.serverCount),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = onFill(UnbarOrange),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        is SubscriptionStatus.Error -> {
 // Rendered below the header; nothing in the trailing slot.
        }
    }
}

// The error message for a subscription status, shared by the banner
// card and the add-form status line.
@Composable
internal fun subscriptionErrorMessage(status: SubscriptionStatus.Error): String {
    return when (status.kind) {
        SubscriptionErrorKind.EMPTY_URL -> stringResource(R.string.subscription_error_empty_url)
        SubscriptionErrorKind.HTTP_SCHEME -> stringResource(R.string.subscription_error_http_scheme)
        SubscriptionErrorKind.NON_HTTPS_SCHEME -> stringResource(R.string.subscription_error_https_only)
        SubscriptionErrorKind.INVALID_URL -> stringResource(R.string.subscription_error_invalid_url)
        SubscriptionErrorKind.HTTP_STATUS -> stringResource(
            R.string.subscription_error_http_status,
            status.detail.orEmpty()
        )
        SubscriptionErrorKind.INVALID_FORMAT -> stringResource(R.string.subscription_error_invalid_format)
        SubscriptionErrorKind.NETWORK -> stringResource(
            R.string.subscription_error_network,
            status.detail.orEmpty()
        )
    }
}

@Composable
internal fun SubscriptionStatusLine(status: SubscriptionStatus) {
    when (status) {
        SubscriptionStatus.NeverUpdated -> {
            Text(
                text = stringResource(R.string.subscription_never_updated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SubscriptionStatus.Updating -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = UnbarOrange
                )
                Text(
                    text = stringResource(R.string.subscription_updating),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        is SubscriptionStatus.Updated -> {
            val message = if (status.skippedCount > 0) {
                stringResource(
                    R.string.subscription_status_updated_skipped,
                    status.serverCount,
                    status.skippedCount
                )
            } else {
                stringResource(R.string.subscription_status_updated, status.serverCount)
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
        is SubscriptionStatus.Error -> {
            WarningBox(
                text = subscriptionErrorMessage(status)
            )
        }
    }
}

@Composable
internal fun SubscriptionRowCard(
    subscription: SubscriptionEntity,
    isUpdating: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowRefreshSource = remember { MutableInteractionSource() }
    val rowEditSource = remember { MutableInteractionSource() }
    val rowDeleteSource = remember { MutableInteractionSource() }
    val updatedText = if (subscription.lastUpdatedMs != null) {
        val formatted = remember(subscription.lastUpdatedMs) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
                .format(Date(subscription.lastUpdatedMs))
        }
        stringResource(R.string.subscription_last_updated, formatted)
    } else {
        stringResource(R.string.subscription_never_updated)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OuterCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "\u2066${subscription.url}\u2069",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
 // Only "Last updated: …" (user, : the server count
 // is not needed and made the line wrap untidily).
                Text(
                    text = updatedText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isUpdating,
                    interactionSource = rowRefreshSource,
                    modifier = Modifier.pressScale(rowRefreshSource, 0.85f, enabled = !isUpdating)
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = UnbarOrange
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.subscription_refresh),
                            tint = UnbarOrange
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    interactionSource = rowEditSource,
                    modifier = Modifier.pressScale(rowEditSource, 0.85f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.edit),
                        tint = UnbarOrange
                    )
                }
                IconButton(
                    onClick = onDelete,
                    interactionSource = rowDeleteSource,
                    modifier = Modifier.pressScale(rowDeleteSource, 0.85f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = UnbarOrange
                    )
                }
            }
        }
    }
}

@Composable
internal fun ServerEditorDialog(
    initial: ServerEntity?,
    existingServers: List<ServerEntity>,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
 // (A4, an older build): scale+fade enter/exit instead of popping in/out.
    AnimatedDialog(onDismiss = onDismiss) { dismiss ->
        UnbarAlertDialog(
            onDismissRequest = dismiss,
            title = {
                Text(if (initial == null) stringResource(R.string.add_server_cta) else stringResource(R.string.edit))
            },
            text = {
                ServerEditorForm(
                    initial = initial,
                    existingServers = existingServers,
 // once per open.
                    onSave = { name, zone, key -> if (!isClosing) onSave(name, zone, key) },
                    onDismiss = dismiss
                )
            },
            confirmButton = {},
            dismissButton = {}
        )
    }
}

@Composable
internal fun ServerEditorForm(
    initial: ServerEntity?,
    existingServers: List<ServerEntity>,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var zone by remember(initial) { mutableStateOf(initial?.zone ?: "") }
    var pubKey by remember(initial) { mutableStateOf(initial?.publicKeyB64 ?: "") }
    val editorCancelSource = remember { MutableInteractionSource() }
    val editorSaveSource = remember { MutableInteractionSource() }
 // (B5, an older build): entry validation — the key must be a 32-byte
 // Ed25519 base64 key, the zone a hostname, and the pair must not
 // duplicate another server. Invalid entries stay open with the
 // error shown instead of saving a server that can never connect.
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.server_name), maxLines = 1, softWrap = false) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = zone,
            onValueChange = { zone = it; errorText = null },
            label = { Text(stringResource(R.string.server_zone), maxLines = 1, softWrap = false) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pubKey,
            onValueChange = { pubKey = it; errorText = null },
            label = { Text(stringResource(R.string.server_pubkey), maxLines = 1, softWrap = false) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorText != null) {
            WarningBox(text = errorText!!)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onDismiss,
                colors = neutralTextButtonColors(),
                interactionSource = editorCancelSource,
                modifier = Modifier.pressScale(editorCancelSource, 0.95f)
            ) {
                Text(stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                shape = UnbarButtonShape,
                colors = accentButtonColors(),
                onClick = {
                    val err = ServerValidation.validateEntry(
                        existingServers, initial?.id, zone, pubKey
                    )
                    if (err != null) {
                        errorText = err
                    } else {
                        onSave(name, zone, pubKey)
                        onDismiss()
                    }
                },
                enabled = zone.isNotBlank() && pubKey.isNotBlank(),
                interactionSource = editorSaveSource,
                modifier = Modifier.pressScale(editorSaveSource, 0.95f, enabled = zone.isNotBlank() && pubKey.isNotBlank())
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
internal fun ChipLabel(
    selected: Boolean,
    busy: Boolean,
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current
            )
            selected -> Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            else -> Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = LocalTextStyle.current.copy(letterSpacing = 0.sp),
            maxLines = 1,
            overflow = TextOverflow.Visible,
            modifier = Modifier.padding(horizontal = 1.dp)
        )
    }
}
