package com.breakthebarriers.unbar.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import com.breakthebarriers.unbar.ui.ReportCapsuleScroll
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.db.SubscriptionEntity
import com.breakthebarriers.unbar.data.subscription.SubscriptionStatus
import com.breakthebarriers.unbar.ui.LocalTopBarInset
import com.breakthebarriers.unbar.ui.components.ExportConfigDialog
import com.breakthebarriers.unbar.ui.components.UnbarAlertDialog
import com.breakthebarriers.unbar.ui.components.UnbarFilterChip
import com.breakthebarriers.unbar.ui.components.destructiveTextButtonColors
import com.breakthebarriers.unbar.ui.components.brandVectorResource
import com.breakthebarriers.unbar.ui.components.neutralTextButtonColors
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.onFill
import com.breakthebarriers.unbar.ui.theme.hcAlpha
import com.breakthebarriers.unbar.ui.theme.hcText
import com.breakthebarriers.unbar.ui.theme.isHighContrast

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ServersScreen(
    servers: List<ServerEntity>,
    activeServerId: Long?,
    testingServerIds: Set<Long>,
    isAutoSelecting: Boolean,
    scannedImportText: String?,
    onConsumeScannedImportText: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onSelectServer: (Long) -> Unit,
    onSaveServer: (ServerEntity?, String, String, String) -> Unit,
    onDeleteServer: (ServerEntity) -> Unit,
    onTestServer: (ServerEntity) -> Unit,
    onAutoSelectFastest: () -> Unit,
    onExportUri: (ServerEntity) -> String,
    onImportConfig: (String) -> String?,
    subscriptions: List<SubscriptionEntity>,
    subscriptionStatus: SubscriptionStatus?,
    updatingSubscriptionIds: Set<Long>,
    autoUpdateSubscriptions: Boolean,
    clearSubscriptionUrl: Boolean,
    onConsumeClearSubscriptionUrl: () -> Unit,
    onAddOrUpdateSubscription: (String) -> Unit,
    onUpdateSubscriptionUrl: (Long, String) -> Unit,
    onRefreshSubscription: (SubscriptionEntity) -> Unit,
    onDeleteSubscription: (SubscriptionEntity) -> Unit,
    onSetAutoUpdateSubscriptions: (Boolean) -> Unit,
    onClearSubscriptionError: () -> Unit,
    autoFailover: Boolean,
    onSetAutoFailover: (Boolean) -> Unit,
    autoSelectOnConnect: Boolean,
    onSetAutoSelectOnConnect: (Boolean) -> Unit
) {
    var editingServer by remember { mutableStateOf<ServerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
 // Server / subscription waiting for the user to
 // confirm deletion (null: no dialog). Nothing is deleted until
 // the dialog's Delete is tapped.
    var serverPendingDelete by remember { mutableStateOf<ServerEntity?>(null) }
    var subscriptionPendingDelete by remember { mutableStateOf<SubscriptionEntity?>(null) }
    var addSheetPage by remember { mutableStateOf(AddSheetPage.Cards) }
    var exportingServer by remember { mutableStateOf<ServerEntity?>(null) }
 // Text pre-filled into the Import page of the Add sheet (from a
 // scanned QR code).
    var importPrefill by remember { mutableStateOf("") }
 // URL typed into the Subscription page of the Add sheet.
    var subscriptionUrl by remember { mutableStateOf("") }
 // Id of the subscription being edited in the Add sheet, or null
 // when the sheet is adding a new one. Set by the pencil on a
 // subscription row; cleared when the sheet dismisses.
    var editingSubscriptionId by remember { mutableStateOf<Long?>(null) }
 // Press sources for the FAB and the two delete dialogs below.
    val deleteConfirmSource = remember { MutableInteractionSource() }
    val deleteCancelSource = remember { MutableInteractionSource() }
    val subDeleteConfirmSource = remember { MutableInteractionSource() }
    val subDeleteCancelSource = remember { MutableInteractionSource() }

 // When the QR scanner returns a value, feed it into the Import
 // page of the Add sheet and open it there, then clear the shared
 // value.
    LaunchedEffect(scannedImportText) {
        if (scannedImportText != null) {
 // A scanned code always ends in a confirmation,
 // like an unbar:// link. A subscription link (HTTPS) is
 // fetched at once: the Subscription page shows the progress
 // and closes when "Add this subscription?" appears (it stays
 // open with the error if the fetch fails). A config is
 // staged for "Add this server?" straight away; only a config
 // that does not parse opens the Import page with the error.
            val scanned = scannedImportText.trim()
            if (scanned.startsWith("https://", ignoreCase = true)) {
                subscriptionUrl = scanned
                editingSubscriptionId = null
                addSheetPage = AddSheetPage.Subscription
                onAddOrUpdateSubscription(scanned)
            } else {
                val importErr = onImportConfig(scanned)
                if (importErr == null) {
                    onConsumeScannedImportText()
                    return@LaunchedEffect
                }
                importPrefill = scannedImportText
                addSheetPage = AddSheetPage.Import
            }
            showAddSheet = true
            onConsumeScannedImportText()
        }
    }

    LaunchedEffect(clearSubscriptionUrl) {
        if (clearSubscriptionUrl) {
            subscriptionUrl = ""
 // A link that was fetched (new: the confirmation
 // dialog takes over) or refreshed closes the Add sheet;
 // only an error keeps the Subscription page open.
            showAddSheet = false
            editingSubscriptionId = null
            onConsumeClearSubscriptionUrl()
        }
    }

 // Adding a server is the orange + in the Fastest row at the top
 // of the list; there is no bottom FAB.
    Scaffold { _ ->
 // (Before-release #4): no .padding(innerPadding) here —
 // the parent Scaffold in UnbarApp already places this
 // content below the TopAppBar; applying the inner
 // Scaffold's padding again double-counted the status bar
 // and pushed the first card ~24dp too low. The LazyColumn's
 // own contentPadding (12dp) is the top gap.
        val serversList = rememberLazyListState()
        ReportCapsuleScroll(serversList)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            state = serversList,
 // starts below the translucent top bar.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp + LocalTopBarInset.current, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
 // the Guide opens from the book icon in the top bar
 // (GuidePopover); its topics are serversGuideGroups.
 // Fastest | Auto switch | + at the top of the list,
 // above the Subscription card. The orange + opens the
 // same Add sheet the old bottom FAB opened.
            item(key = "server_actions") {
                ServerAutoToggleChips(
                    autoSelectOnConnect = autoSelectOnConnect,
                    isAutoSelecting = isAutoSelecting,
                    onSetAutoSelectOnConnect = onSetAutoSelectOnConnect,
                    autoFailover = autoFailover,
                    onSetAutoFailover = onSetAutoFailover,
                    onAddServer = {
                        addSheetPage = AddSheetPage.Cards
                        showAddSheet = true
                    }
                )
            }

 // The subscription section only exists once at least one
 // subscription has been added; with an empty list nothing
 // is rendered for subscriptions at all.
            if (subscriptions.isNotEmpty()) {
                item(key = "subscription_card") {
                    SubscriptionCard(
                        subscriptions = subscriptions,
                        subscriptionStatus = subscriptionStatus,
                        updatingSubscriptionIds = updatingSubscriptionIds,
                        autoUpdateSubscriptions = autoUpdateSubscriptions,
                        onSetAutoUpdate = onSetAutoUpdateSubscriptions,
                        onRefresh = onRefreshSubscription,
                        onEdit = { subscription ->
                            subscriptionUrl = subscription.url
                            editingSubscriptionId = subscription.id
                            addSheetPage = AddSheetPage.Subscription
                            showAddSheet = true
                        },
                        onDelete = { subscription -> subscriptionPendingDelete = subscription }
                    )
                }
            }

            if (servers.isEmpty()) {
                item(key = "servers_empty") {
 // Orange
 // outline (no fill) and the warning icon, like Home's
 // no-server card and the Share warning.
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(OuterCardRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(22.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = brandVectorResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.a11y_warning),
                                tint = Color.Unspecified,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.servers_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.servers_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(servers, key = { "srv_${it.id}" }) { server ->
                    val isSelected = server.id == activeServerId
                    val isTesting = testingServerIds.contains(server.id)
                    // TalkBack: the card's own buttons are also offered
                    // as actions on the card (swipe up/down), so a server
                    // can be tested, shared, edited or deleted from it.
                    val actionTest = stringResource(R.string.test)
                    val actionExport = stringResource(R.string.export_config)
                    val actionEdit = stringResource(R.string.edit)
                    val actionDelete = stringResource(R.string.delete)
                    val hc = isHighContrast()

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement(tween(250))
                            .semantics {
                                customActions = listOfNotNull(
                                    if (!isTesting) CustomAccessibilityAction(actionTest) { onTestServer(server); true } else null,
                                    CustomAccessibilityAction(actionExport) { exportingServer = server; true },
                                    CustomAccessibilityAction(actionEdit) {
                                        editingServer = server
                                        showAddDialog = true
                                        true
                                    },
                                    CustomAccessibilityAction(actionDelete) { serverPendingDelete = server; true }
                                )
                            }
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton
                            ) { onSelectServer(server.id) },
                        shape = RoundedCornerShape(OuterCardRadius),
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            else if (hc) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                            else null,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
 // Selection dot (V1): filled
 // with the theme primary when
 // selected, hollow grey
 // otherwise — replaces the
 // checkmark icon.
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                                .border(
                                                    1.5.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = server.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (server.subscriptionId != null) {
                                            Surface(
 // solid orange, white text.
                                                color = MaterialTheme.colorScheme.secondary,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.subscription_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = onFill(MaterialTheme.colorScheme.secondary),
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

 // Health / latency the ms is
 // the live generate_204 ping while Home is
 // visible (persisted every 5 min); before
 // any live ping it is the connect-time dial
 // value, labelled "(dial)" so it is never
 // mistaken for a real RTT. Healthy +
 // measured shows as a light-blue pill (V1).
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    when {
                                        isTesting -> CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        server.lastHealthy == true && server.lastLatencyMs != null -> {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
 // LRM prefix: "145 ms" must not flip to "ms 145" in the Persian RTL locale.
                                                Text(
                                                    text = "\u200E${server.lastLatencyMs} ms",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = hcText(MaterialTheme.colorScheme.primary),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    maxLines = 1
                                                )
                                            }
                                            if (server.lastLatencyProbe == "dial") {
                                                Text(
                                                    text = stringResource(R.string.latency_probe_dial),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        server.lastHealthy == false -> Text(
                                            text = stringResource(R.string.server_unreachable),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(4.dp))
                            val testSource = remember { MutableInteractionSource() }
                            val exportSource = remember { MutableInteractionSource() }
                            val editSource = remember { MutableInteractionSource() }
                            val deleteSource = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onTestServer(server) },
                                    enabled = !isTesting,
                                    interactionSource = testSource,
                                    modifier = Modifier.pressScale(testSource, 0.85f, enabled = !isTesting)
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.test), tint = if (isTesting) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = hcAlpha(0.38f)) else MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { exportingServer = server },
                                    interactionSource = exportSource,
                                    modifier = Modifier.pressScale(exportSource, 0.85f)
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = stringResource(R.string.export_config), tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        editingServer = server
                                        showAddDialog = true
                                    },
                                    interactionSource = editSource,
                                    modifier = Modifier.pressScale(editSource, 0.85f)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit), tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { serverPendingDelete = server },
                                    interactionSource = deleteSource,
                                    modifier = Modifier.pressScale(deleteSource, 0.85f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
 // plus the navigation bar, which the screen now runs behind.
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }

    if (showAddDialog) {
        ServerEditorDialog(
            initial = editingServer,
            existingServers = servers,
            onSave = { name, zone, key ->
                onSaveServer(editingServer, name, zone, key)
 // (A4): do NOT set showAddDialog = false here — the
 // dialog's animated dismiss calls onDismiss after
 // the exit animation plays.
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showAddSheet) {
        AddSheet(
            page = addSheetPage,
            onPageChange = { addSheetPage = it },
            importPrefill = importPrefill,
            onImportConfig = onImportConfig,
            onOpenQrScanner = onOpenQrScanner,
            servers = servers,
            onSaveServer = onSaveServer,
            subscriptionUrl = subscriptionUrl,
            onSubscriptionUrlChange = {
                subscriptionUrl = it
                onClearSubscriptionError()
            },
            subscriptions = subscriptions,
            subscriptionStatus = subscriptionStatus,
            isUpdatingSubscription = updatingSubscriptionIds.isNotEmpty() ||
                subscriptionStatus is SubscriptionStatus.Updating,
            onAddOrUpdateSubscription = { onAddOrUpdateSubscription(subscriptionUrl) },
            editingSubscriptionId = editingSubscriptionId,
            onUpdateSubscriptionUrl = { id -> onUpdateSubscriptionUrl(id, subscriptionUrl) },
            onDismiss = {
                showAddSheet = false
                importPrefill = ""
                editingSubscriptionId = null
            }
        )
    }

    exportingServer?.let { server ->
        ExportConfigDialog(
            serverName = server.name,
            exportUri = onExportUri(server),
            subscriptionUrl = server.subscriptionId?.let { sid ->
                subscriptions.firstOrNull { it.id == sid }?.url
            },
            onDismiss = { exportingServer = null }
        )
    }

 // Delete confirmations. The server dialog names
 // the server and says what happens to the active server (the
 // ViewModel silently moves activeServerId to the first remaining
 // server, or to none); the subscription dialog names the URL and
 // the number of servers that go with it, and says so when the
 // active server belongs to it.
    serverPendingDelete?.let { server ->
        val nextActive = servers.firstOrNull { it.id != server.id }
        UnbarAlertDialog(
            warningIcon = true,
            onDismissRequest = { serverPendingDelete = null },
            title = { Text(stringResource(R.string.delete_server_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_server_message, server.name))
                    if (server.id == activeServerId) {
                        Text(
                            if (nextActive != null) {
                                stringResource(R.string.delete_server_active_switch, nextActive.name)
                            } else {
                                stringResource(R.string.delete_server_active_last)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        serverPendingDelete = null
                        onDeleteServer(server)
                    },
                    colors = destructiveTextButtonColors(),
                    interactionSource = deleteConfirmSource,
                    modifier = Modifier.pressScale(deleteConfirmSource, 0.95f)
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { serverPendingDelete = null },
                    colors = neutralTextButtonColors(),
                    interactionSource = deleteCancelSource,
                    modifier = Modifier.pressScale(deleteCancelSource, 0.95f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    subscriptionPendingDelete?.let { subscription ->
        val activeBelongsToSubscription = servers.any {
            it.subscriptionId == subscription.id && it.id == activeServerId
        }
        UnbarAlertDialog(
            warningIcon = true,
            onDismissRequest = { subscriptionPendingDelete = null },
            title = { Text(stringResource(R.string.delete_subscription_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.delete_subscription_message,
                            subscription.url,
                            subscription.serverCount
                        )
                    )
                    if (activeBelongsToSubscription) {
                        Text(stringResource(R.string.delete_subscription_active_note))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        subscriptionPendingDelete = null
                        onDeleteSubscription(subscription)
                    },
                    colors = destructiveTextButtonColors(),
                    interactionSource = subDeleteConfirmSource,
                    modifier = Modifier.pressScale(subDeleteConfirmSource, 0.95f)
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { subscriptionPendingDelete = null },
                    colors = neutralTextButtonColors(),
                    interactionSource = subDeleteCancelSource,
                    modifier = Modifier.pressScale(subDeleteCancelSource, 0.95f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

internal enum class AddSheetPage { Cards, Import, Manual, Subscription }

// Two toggle chips, side by side, in the app's own chip
// style (like VPN / SOCKS in Settings). "Fastest" picks the
// fastest server on every connect (and once right away when
// turned on); "Auto switch" is the automatic server switch.
// Their explanations live in the tutorial. Selected fill = theme
// primary (#1A5BAA light / #6E9FDB dark, like an older build
// switches), onPrimary label (6.73:1 light / 6.10:1 dark);
// unselected and shape (8dp) are an older build UnbarFilterChip
// defaults. Internal so the layout regression test can render
// this row on its own.

// restore the exact an older build
// always-side-by-side row — equal halves, 10dp gap, 32dp visual
// height, 8dp corners, 16dp icon and 4dp icon-to-label gap.
// The short Persian label («سریع‌ترین») plus the tighter gap
// keep check/icon + label inside the half without ellipsis.
// Material's minimum interactive size keeps the touch target at
// least 48dp high. The row never stacks.
@Composable
internal fun ServerAutoToggleChips(
    autoSelectOnConnect: Boolean,
    isAutoSelecting: Boolean,
    onSetAutoSelectOnConnect: (Boolean) -> Unit,
    autoFailover: Boolean,
    onSetAutoFailover: (Boolean) -> Unit,
    onAddServer: () -> Unit = {}
) {
    // The 32dp row is fixed geometry: cap label scaling like the
    // capsule bar so large system fonts cannot clip the labels.
    val density = LocalDensity.current
    val chipDensity = remember(density) {
        Density(density.density, density.fontScale.coerceAtMost(1.0f))
    }
    CompositionLocalProvider(LocalDensity provides chipDensity) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ServerToggleChip(
            selected = autoSelectOnConnect,
            onClick = { onSetAutoSelectOnConnect(!autoSelectOnConnect) },
            modifier = Modifier.weight(1f)
        ) {
            ChipLabel(
                selected = autoSelectOnConnect,
                busy = isAutoSelecting,
                icon = Icons.Rounded.AutoFixHigh,
                text = stringResource(R.string.auto_select_short)
            )
        }
        ServerToggleChip(
            selected = autoFailover,
            onClick = { onSetAutoFailover(!autoFailover) },
            modifier = Modifier.weight(1f)
        ) {
            ChipLabel(
                selected = autoFailover,
                busy = false,
                icon = Icons.Rounded.SwapHoriz,
                text = stringResource(R.string.auto_failover_short)
            )
        }
 // Orange + (approved row): 40dp wide, 32dp high, 8dp
 // corners, 10dp gap from Auto switch; the touch target is
 // 48dp high. Mirrors with the row in Persian (RTL).
        val addSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(48.dp)
                .pressScale(addSource, 0.95f)
                .clickable(
                    interactionSource = addSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onAddServer
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(width = 40.dp, height = 32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.add_server),
                        tint = onFill(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
    }
    }

@Composable
private fun ServerToggleChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val container = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .pressScale(source, 0.95f)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Checkbox,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = container,
            contentColor = content,
            shape = RoundedCornerShape(8.dp),
            border = if (selected) null else BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides content,
                    LocalTextStyle provides MaterialTheme.typography.labelLarge
                ) {
                    label()
                }
            }
        }
    }
}
