package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape
import com.breakthebarriers.unbar.ui.theme.UnbarChipShape
import androidx.compose.material3.Surface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import com.breakthebarriers.unbar.ui.components.scaleOnPress
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.components.UnbarSwitch
import com.breakthebarriers.unbar.ui.components.CompactOutlinedButton
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.breakthebarriers.unbar.ui.LocalTopBarInset
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.breakthebarriers.unbar.ui.components.UnbarFilterChip
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.breakthebarriers.unbar.BuildConfig
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.datastore.MANUAL_MAX_ANSWER_OPTIONS
import com.breakthebarriers.unbar.data.datastore.RememberedResolver
import com.breakthebarriers.unbar.data.datastore.ResolverHealthStore
import com.breakthebarriers.unbar.data.datastore.droppedResolverTokens
import com.breakthebarriers.unbar.data.datastore.expandedResolverCount
import com.breakthebarriers.unbar.data.datastore.normalizeResolvers
import com.breakthebarriers.unbar.data.datastore.oversizeResolverRanges
import com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge
import com.breakthebarriers.unbar.data.tunnel.ResolverScanStatus
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DiscoveryMode
import com.breakthebarriers.unbar.model.SystemVpnProtection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.breakthebarriers.unbar.data.tunnel.ShareManager
import com.breakthebarriers.unbar.data.datastore.ShareCredentials
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.breakthebarriers.unbar.ui.components.ShareProxyDialog

@Composable
fun SettingsScreen(
    settings: AppSettings,
    socksPasswordFlow: StateFlow<String>,
    resolverScanStatusFlow: StateFlow<ResolverScanStatus>,
    notificationsAllowedFlow: StateFlow<Boolean>,
    isIgnoringBatteryFlow: StateFlow<Boolean>,
    // (1.0.5) Protection: Android's Always-on VPN state (null = unknown,
    // shown as nothing) and the Kill switch toggle.
    systemVpnProtectionFlow: StateFlow<SystemVpnProtection?>,
    onSetKillSwitch: (Boolean) -> Unit,
    // (next) Scan: the Custom field's pending list (Custom mode), else null.
    onScanResolvers: (List<String>?) -> Unit,
    onStopScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onRefreshSystemStatuses: () -> Unit,
    onSetConnectionMode: (ConnectionMode) -> Unit,
    onSetResolverConfig: (Boolean, DiscoveryMode, List<String>, String) -> Unit,
    onImportResolverList: (List<String>, String) -> Unit,
    onClearImportedResolvers: () -> Unit,
    // (next) Custom Clear: empties the list and its saved scan results.
    onClearCustomResolvers: () -> Unit,
    onSetTcpMode: (Boolean) -> Unit,
    onSetMtu: (Int) -> Unit,
    onSetMaxAnswer: (Int) -> Unit,
    // (1.0.3): resolver scan over UDP only / UDP + TCP.
    onSetScanUdpTcp: (Boolean) -> Unit = {},
    onSetSocksConfig: (Int, String, String?) -> Unit,
    onSetBandwidthLimit: (Long, Long) -> Unit,
    onSetIranGeoBypass: (Boolean) -> Unit,
    // (1.0.5) Downloaded geo lists: state and the Update button.
    geoFilesInfo: () -> CoreTunnelBridge.GeoFilesInfo? = { null },
    onUpdateGeoFiles: () -> Boolean = { false },
    onSetCustomBypassList: (List<String>) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetShowSpeedsInNotification: (Boolean) -> Unit,
    shareStateFlow: StateFlow<ShareManager.State>,
    onSetShareEnabled: (Boolean) -> Unit,
    onSetSharePort: (Int) -> Unit,
    onSetShareCredentials: (String, String) -> Unit,
    onSetShareRequireAuth: (Boolean) -> Unit,
    onSetDiagnosticLogsEnabled: (Boolean) -> Unit,
    onOpenPerAppRouting: () -> Unit,
    // (1.0.5) Network test screen.
    onOpenNetworkTest: () -> Unit = {},
    onOpenLogs: () -> Unit,
    onOpenHistory: () -> Unit,
    // (1.0.3): live per-path stats for the Path diagnostics panel.
    // Called off the main thread (it is a Go Stats() call).
    pathStatsProvider: () -> List<CoreTunnelBridge.SoarPathStat> = { emptyList() },
    // (1.0.5) The MTU Auto is using in the running VPN session (0: none).
    autoMtuFlow: StateFlow<Int> = MutableStateFlow(0),
    // The MTU Auto measured for the next VPN connection (0: none).
    measuredAutoMtuFlow: StateFlow<Int> = MutableStateFlow(0),
    onRefreshAutoMtuMeasurement: () -> Unit = {},
    // Event-driven tunnel state; gates the live DNS-size note so it
    // never polls while disconnected.
    connectedFlow: StateFlow<Boolean> = MutableStateFlow(false),
    // (next) Backup & restore card (BackupSection).
    pendingRestoreFlow: StateFlow<com.breakthebarriers.unbar.data.backup.RestorePreview?> = MutableStateFlow(null),
    backupMessageFlow: StateFlow<com.breakthebarriers.unbar.data.backup.BackupMessage?> = MutableStateFlow(null),
    backupBusyFlow: StateFlow<Boolean> = MutableStateFlow(false),
    backupFileName: () -> String = { "unbar-backup.json" },
    onWriteBackup: (Uri) -> Unit = {},
    onReadBackup: (Uri) -> Unit = {},
    onConfirmRestore: () -> Unit = {},
    onDismissRestore: () -> Unit = {},
    onConsumeBackupMessage: () -> Unit = {}
) {
    val context = LocalContext.current
    val autoMtuInUse by autoMtuFlow.collectAsStateWithLifecycle()
    val measuredAutoMtu by measuredAutoMtuFlow.collectAsStateWithLifecycle()
    // Refresh the measured Auto MTU when Settings opens/resumes.
    // Event-driven only: no polling, no background wakeups.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, onRefreshAutoMtuMeasurement) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshAutoMtuMeasurement()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val connected by connectedFlow.collectAsStateWithLifecycle()
    val initialSocksPassword by socksPasswordFlow.collectAsStateWithLifecycle()

    // (next) Backup: result toast + restore confirm dialog, outside the
    // lazy list so neither is lost when the card scrolls away.
    BackupRestoreHost(
        pendingRestoreFlow = pendingRestoreFlow,
        backupMessageFlow = backupMessageFlow,
        connectedFlow = connectedFlow,
        onConfirmRestore = onConfirmRestore,
        onDismissRestore = onDismissRestore,
        onConsumeMessage = onConsumeBackupMessage
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // (1.0.5-beta51): starts below the translucent top bar.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp + LocalTopBarInset.current, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // (1.0.7) the Guide opens from the book icon in the top bar
        // (GuidePopover); its topics are settingsGuideGroups.
        // (1.0.8, user 2026-12-23) Order: Connection, Resolvers,
        // Protection, Routing, Proxy, Share, Bandwidth, Appearance,
        // Backup, Diagnostics — everyday settings first, the Guide
        // (settingsGuideGroups) follows the same order.
        // 1. Connection Mode
        item(key = "connection") {
            ConnectionSection(
                connectionMode = settings.connectionMode,
                tcpMode = settings.tcpMode,
                mtu = settings.mtu,
                maxAnswer = settings.maxAnswer,
                onSetConnectionMode = onSetConnectionMode,
                onSetTcpMode = onSetTcpMode,
                onSetMtu = onSetMtu,
                onSetMaxAnswer = onSetMaxAnswer,
                onOpenNetworkTest = onOpenNetworkTest,
                pathStatsProvider = pathStatsProvider,
                autoMtuInUse = autoMtuInUse,
                measuredAutoMtu = measuredAutoMtu,
                connected = connected
            )
        }

        // 2. Resolvers (moved above Protection: they go with the
        // connection settings, user 2026-12-23). — Built-in or Custom only. No on/off toggle,
        // no country field, no Save button: the built-in list is
        // always the internal Iranian resolvers, Custom is only the
        // field's resolvers, and every change saves immediately.
        item(key = "resolvers") {
            ResolversSection(
                discoveryMode = settings.discoveryMode,
                customResolversJoined = settings.customResolvers.joinToString(","),
                importedResolvers = settings.importedResolvers,
                importFileName = settings.importFileName,
                importedAtMs = settings.importedAtMs,
                resolverScanStatusFlow = resolverScanStatusFlow,
                onSetResolverConfig = onSetResolverConfig,
                onImportResolverList = onImportResolverList,
                onClearImportedResolvers = onClearImportedResolvers,
                onClearCustomResolvers = onClearCustomResolvers,
                onScanResolvers = onScanResolvers,
                onStopScan = onStopScan,
                onPauseScan = onPauseScan,
                onResumeScan = onResumeScan,
                scanUdpTcp = settings.scanUdpTcp,
                onSetScanUdpTcp = onSetScanUdpTcp
            )
        }

        // 1b. (1.0.5) Protection: Android's Always-on VPN (a system
        // setting — apps cannot turn it on) and Unbar's Kill switch.
        item(key = "protection") {
            ProtectionSection(
                killSwitch = settings.killSwitch,
                systemVpnProtectionFlow = systemVpnProtectionFlow,
                onSetKillSwitch = onSetKillSwitch
            )
        }

        // 5. Routing (Order: Per-app -> Iran geo bypass -> Tunnel)
        item(key = "routing") {
            RoutingSection(
                iranGeoBypass = settings.iranGeoBypass,
                customBypassListJoined = settings.customBypassList.joinToString("\n"),
                connectionMode = settings.connectionMode,
                perAppPackagesCount = settings.perAppPackages.size,
                onSetIranGeoBypass = onSetIranGeoBypass,
                geoFilesInfo = geoFilesInfo,
                onUpdateGeoFiles = onUpdateGeoFiles,
                onSetCustomBypassList = onSetCustomBypassList,
                onOpenPerAppRouting = onOpenPerAppRouting
            )
        }

        // 3. Local SOCKS Proxy Settings (Encrypted Password in Keystore)
        item(key = "proxy") {
            ProxySection(
                socksPort = settings.socksPort,
                socksUsername = settings.socksUsername,
                initialSocksPassword = initialSocksPassword,
                onSetSocksConfig = onSetSocksConfig
            )
        }

        // 3b. (1.0.5) Share the connection over a hotspot / Wi-Fi.
        item(key = "share") {
            ShareSection(
                stateFlow = shareStateFlow,
                onSetEnabled = onSetShareEnabled,
                onSetPort = onSetSharePort,
                onSetCredentials = onSetShareCredentials,
                onSetRequireAuth = onSetShareRequireAuth
            )
        }

        // 4. Bandwidth Limits (KB/s in the UI, bytes/sec stored, 0 = unlimited)
        item(key = "bandwidth") {
            BandwidthSection(
                uploadLimitBps = settings.uploadLimitBps,
                downloadLimitBps = settings.downloadLimitBps,
                onSetBandwidthLimit = onSetBandwidthLimit
            )
        }

        // 6. Language & Theme Appearance
        item(key = "appearance") {
            AppearanceSection(
                language = settings.language,
                themeMode = settings.themeMode,
                onSetLanguage = onSetLanguage,
                onSetThemeMode = onSetThemeMode
            )
        }

    // 8. (next) Backup & restore: everything to a file and back.
    item(key = "backup") {
        BackupSection(
            backupBusyFlow = backupBusyFlow,
            backupFileName = backupFileName,
            onWriteBackup = onWriteBackup,
            onReadBackup = onReadBackup
        )
    }

    // 7. System & Diagnostics
    item(key = "diagnostics") {
        SystemDiagnosticsSection(
            context = context,
            showSpeedsInNotification = settings.showSpeedsInNotification,
            diagnosticLogsEnabled = settings.diagnosticLogsEnabled,
            notificationsAllowedFlow = notificationsAllowedFlow,
            isIgnoringBatteryFlow = isIgnoringBatteryFlow,
            onRefreshSystemStatuses = onRefreshSystemStatuses,
            onSetShowSpeedsInNotification = onSetShowSpeedsInNotification,
            onSetDiagnosticLogsEnabled = onSetDiagnosticLogsEnabled,
            onOpenLogs = onOpenLogs,
            onOpenHistory = onOpenHistory,
            pathStatsProvider = pathStatsProvider
        )
    }

    item(key = "bottom_spacer") {
        Spacer(modifier = Modifier.height(68.dp))
        // (1.0.5-beta51): plus the navigation bar, which the screen now runs behind.
        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
    }
}

// (1.0.21): each Settings section is its own composable with narrow,
// stable params, so a toggle re-executes only its own section —
// Compose skips every section whose params did not change. The
// top-level SettingsScreen stays thin: it only collects the flows
// and passes one field at a time down.

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionSection(
    connectionMode: ConnectionMode,
    tcpMode: Boolean,
    mtu: Int,
    maxAnswer: Int,
    onSetConnectionMode: (ConnectionMode) -> Unit,
    onSetTcpMode: (Boolean) -> Unit,
    onSetMtu: (Int) -> Unit,
    onSetMaxAnswer: (Int) -> Unit,
    onOpenNetworkTest: () -> Unit,
    pathStatsProvider: () -> List<CoreTunnelBridge.SoarPathStat> = { emptyList() },
    autoMtuInUse: Int = 0,
    measuredAutoMtu: Int = 0,
    connected: Boolean = false
) {
    val vpnSource = remember { MutableInteractionSource() }
    val socksSource = remember { MutableInteractionSource() }
    SettingsCard(title = stringResource(R.string.section_connection)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UnbarFilterChip(
                selected = connectionMode == ConnectionMode.VPN,
                onClick = { onSetConnectionMode(ConnectionMode.VPN) },
                label = { Text(stringResource(R.string.mode_vpn), maxLines = 1, softWrap = false) },
                // (1.0.8-beta6) blue when chosen, like Back up (user).
                selectedColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                interactionSource = vpnSource,
                modifier = Modifier.pressScale(vpnSource, 0.95f)
            )
            UnbarFilterChip(
                selected = connectionMode == ConnectionMode.SOCKS,
                onClick = { onSetConnectionMode(ConnectionMode.SOCKS) },
                label = { Text(stringResource(R.string.mode_socks), maxLines = 1, softWrap = false) },
                // Proxy (SOCKS) mode stays orange when chosen, like Proxy on Home;
                // only VPN mode is blue (user, 2026-12-23).
                selectedColor = UnbarOrange,
                selectedLabelColor = Color.White,
                interactionSource = socksSource,
                modifier = Modifier.pressScale(socksSource, 0.95f)
            )
        }
        SwitchRow(
            label = stringResource(R.string.tcp_mode_label),
            subtitle = stringResource(R.string.tcp_mode_explanation),
            checked = tcpMode,
            onCheckedChange = onSetTcpMode
        )
        // MTU (VPN mode only): the inner TUN packet size (not the
        // outer DNS answer size). Auto (default) mirrors the
        // underlying interface MTU, clamped to 1280..1500; 1280 is
        // the safe IPv6 minimum. Saves immediately on tap (no Save
        // button), applies on next connect.
        Text(
            text = stringResource(R.string.mtu_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        // FlowRow, like the DNS answer-size chips below: on a narrow
        // screen or at a large font size the four chips wrap onto a
        // second line instead of squeezing/clipping.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnbarFilterChip(
                selected = mtu == 0,
                onClick = { onSetMtu(0) },
                label = { Text(stringResource(R.string.mtu_auto), maxLines = 1, softWrap = false) }
            )
            listOf(1280, 1400, 1500).forEach { value ->
                UnbarFilterChip(
                    selected = mtu == value,
                    onClick = { onSetMtu(value) },
                    label = { Text(localizedNumber(value)) }
                )
            }
        }
        // Live MTU under Auto, like the DNS answer size: the value
        // actually applied to the running VPN session, and — when it
        // differs, or while disconnected/in Proxy mode — the value
        // measured for the next connection. Never a stale/static
        // number presented as the one in use.
        // (1.0.6-beta13) Only the value in use on a live VPN session;
        // the "measured for the next connection" line is gone.
        if (mtu == 0) {
            val (appliedToShow, _) =
                autoMtuDisplayValues(autoMtuInUse, measuredAutoMtu)
            if (appliedToShow > 0) {
                Text(
                    text = stringResource(R.string.mtu_live, appliedToShow),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = stringResource(R.string.mtu_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // (1.0.5): one "applies on next connect" line at the end of the section covers mode, TCP, MTU and DNS answer size.
        // DNS answer size (1.0.28): the cap on how much downstream
        // data one DNS answer may carry. Auto probes from 512 up to
        // 1232 bytes; manual 1232 starts at the top size (guarded
        // fallback if large answers drop); smaller manual values cap
        // it lower. Saves immediately on tap (no Save button),
        // applies on next connect.
        Text(
            text = stringResource(R.string.dns_answer_size_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        // (Before-release #1): FlowRow, not Row — on narrow
        // screens (Mi 9) the 5 chips did not fit and the last one
        // ("1232") was squeezed until its text broke over two
        // lines. FlowRow wraps the overflow chip cleanly onto a
        // second line instead.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnbarFilterChip(
                selected = maxAnswer == 0,
                onClick = { onSetMaxAnswer(0) },
                label = { Text(stringResource(R.string.dns_answer_size_auto), maxLines = 1, softWrap = false) }
            )
            // Selectable chips: Auto / 512 / 1232. A stored size that
            // is not one of them (legacy 752/992, or a network-test
            // exact class size such as 1136) gets its own selected
            // chip, so the existing choice stays visible and is not
            // silently changed; tapping another chip removes it.
            val answerOptions = if (maxAnswer != 0 && maxAnswer !in MANUAL_MAX_ANSWER_OPTIONS)
                (MANUAL_MAX_ANSWER_OPTIONS + maxAnswer).sorted() else MANUAL_MAX_ANSWER_OPTIONS
            answerOptions.forEach { value ->
                UnbarFilterChip(
                    selected = maxAnswer == value,
                    onClick = { onSetMaxAnswer(value) },
                    label = { Text(localizedNumber(value)) }
                )
            }
        }
        // (1.0.5) Live size under Auto: what Soar has proven so far.
        if (maxAnswer == 0) {
            LiveAnswerSizeNote(connected = connected, pathStatsProvider = pathStatsProvider)
        }
        Text(
            text = stringResource(R.string.dns_answer_size_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // (Hygiene, 1.0.15): mode + TCP also apply on reconnect.
        Text(
            text = stringResource(R.string.applies_on_reconnect),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // (1.0.5) What gets through on this network (read-only test).
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        NavigationRow(
            label = stringResource(R.string.network_test),
            subtitle = stringResource(R.string.network_test_explanation),
            onClick = onOpenNetworkTest
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResolversSection(
    discoveryMode: DiscoveryMode,
    customResolversJoined: String,
    importedResolvers: List<String>,
    importFileName: String,
    importedAtMs: Long,
    resolverScanStatusFlow: StateFlow<ResolverScanStatus>,
    onSetResolverConfig: (Boolean, DiscoveryMode, List<String>, String) -> Unit,
    onImportResolverList: (List<String>, String) -> Unit,
    onClearImportedResolvers: () -> Unit,
    onClearCustomResolvers: () -> Unit,
    onScanResolvers: (List<String>?) -> Unit,
    onStopScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    scanUdpTcp: Boolean = false,
    onSetScanUdpTcp: (Boolean) -> Unit = {}
) {
    // Custom resolvers field: the text the user types. Normalized
    // (comma-separated, :53 added, stray symbols stripped) and saved
    // automatically 3s after the user stops typing — there is no Save
    // button in the Resolvers section. The 3s window (not 700ms) gives
    // room to type a whole resolver; and while the field is focused the
    // text is NEVER rewritten — the old code re-set the text on every
    // debounce, which moved the caret and made typing impossible.
    // Normalization is applied to the saved value immediately, and to
    // the visible text only once focus is lost.
    var customText by remember { mutableStateOf(customResolversJoined) }
    var customFocused by remember { mutableStateOf(false) }
    // (next) Custom "View list" toggle, like Import's.
    var showCustomList by remember { mutableStateOf(false) }

    // Keep the field in sync if the saved list changes elsewhere
    // (e.g. a config import), without clobbering an in-progress edit.
    LaunchedEffect(customResolversJoined) {
        val saved = customResolversJoined
        if (!customFocused && normalizeResolvers(customText).joinToString(",") != saved) {
            customText = saved
        }
    }

    // Debounced auto-normalize + auto-save for the Custom field.
    // 3s after the last keystroke (typing resets the clock); the
    // field is never rewritten while the user is actively typing.
    // Discovery is always on and the country is always IR now, so
    // those two arguments are fixed (1.0.16).
    // Keyed on discoveryMode too: switching mode inside the 3s
    // window restarts the debounce, so the pending save can never
    // fire with the OLD mode and revert the user's switch.
    LaunchedEffect(customText, discoveryMode) {
        delay(3000)
        val normalized = normalizeResolvers(customText)
        val joined = normalized.joinToString(",")
        if (!customFocused && joined != customText) customText = joined
        if (joined != customResolversJoined) {
            onSetResolverConfig(
                true,
                discoveryMode,
                normalized,
                "IR"
            )
        }
    }

    // When the field loses focus, show the normalized form of what was
    // typed (adds :53, strips symbols) without waiting for the debounce.
    // This only formats the typed text — it never reverts to the saved
    // value, so it cannot clobber an edit whose save is still pending.
    LaunchedEffect(customFocused) {
        if (!customFocused) {
            val joined = normalizeResolvers(customText).joinToString(",")
            if (joined != customText) customText = joined
        }
    }

    SettingsCard(title = stringResource(R.string.section_resolvers)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UnbarFilterChip(
                selected = discoveryMode == DiscoveryMode.BUILTIN,
                onClick = {
                    onSetResolverConfig(
                        true,
                        DiscoveryMode.BUILTIN,
                        normalizeResolvers(customText),
                        "IR"
                    )
                },
                label = { Text(stringResource(R.string.discovery_builtin), maxLines = 1, softWrap = false) }
            )
            UnbarFilterChip(
                selected = discoveryMode == DiscoveryMode.CUSTOM,
                onClick = {
                    onSetResolverConfig(
                        true,
                        DiscoveryMode.CUSTOM,
                        normalizeResolvers(customText),
                        "IR"
                    )
                },
                label = { Text(stringResource(R.string.discovery_custom), maxLines = 1, softWrap = false) }
            )
            // (1.0.2): Import — a resolver list loaded from a .txt
            // file, kept separately from the Custom field.
            UnbarFilterChip(
                selected = discoveryMode == DiscoveryMode.IMPORT,
                onClick = {
                    onSetResolverConfig(
                        true,
                        DiscoveryMode.IMPORT,
                        normalizeResolvers(customText),
                        "IR"
                    )
                },
                label = { Text(stringResource(R.string.discovery_import), maxLines = 1, softWrap = false) }
            )
            // Network: only the current network's own DNS servers
            // (Wi-Fi or mobile); the Custom and Import lists are kept.
            UnbarFilterChip(
                selected = discoveryMode == DiscoveryMode.NETWORK,
                onClick = {
                    onSetResolverConfig(
                        true,
                        DiscoveryMode.NETWORK,
                        normalizeResolvers(customText),
                        "IR"
                    )
                },
                label = { Text(stringResource(R.string.discovery_network), maxLines = 1, softWrap = false) }
            )
        }

        if (discoveryMode == DiscoveryMode.CUSTOM) {
            OutlinedTextField(
                value = customText,
                onValueChange = { customText = it },
                label = { Text(stringResource(R.string.custom_resolvers_label), maxLines = 1, softWrap = false) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { customFocused = it.isFocused }
            )
            // (next) Clear, like Import's: empties the Custom list and
            // deletes its saved scan results. Same style (orange
            // outlined) and label as Import's Clear.
            // (next) View list, like Import's: shows the entries of the
            // Custom list (normalized, one per line), first 200 only.
            val customEntries = remember(customText) { normalizeResolvers(customText) }
            // (1.0.8-beta2) The count (EXPANDED addresses, 1.0.33: a /24
            // shows 256) shares one row with View list and Clear.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.custom_resolvers_count, expandedResolverCount(customText)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (customText.isNotBlank() || customResolversJoined.isNotEmpty()) {
                    if (customEntries.isNotEmpty()) {
                        CompactOutlinedButton(
                            text = stringResource(if (showCustomList) R.string.import_hide_list else R.string.import_view_list),
                            onClick = { showCustomList = !showCustomList }
                        )
                    }
                    CompactOutlinedButton(
                        text = stringResource(R.string.import_clear),
                        onClick = {
                            customText = ""
                            showCustomList = false
                            onClearCustomResolvers()
                        },
                        contentColor = UnbarOrange
                    )
                }
            }
            if (showCustomList && customEntries.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(InnerPanelRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            customEntries.take(200).forEach {
                                Text(text = it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                            }
                            if (customEntries.size > 200) {
                                Text(
                                    text = stringResource(R.string.import_list_more, customEntries.size - 200),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            // (B5, 1.0.15): warn about dropped entries (hostnames,
            // malformed addresses) instead of silently ignoring them.
            val dropped = droppedResolverTokens(customText)
            if (dropped.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.custom_resolvers_ignored,
                        dropped.joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange
                )
            }
            // (1.0.33): warn about ranges too large to scan
            // (>4096 addresses, prefix < /20) — the core skips
            // them, so say so instead of letting the scan run
            // on nothing.
            val oversize = oversizeResolverRanges(customText)
            if (oversize.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.custom_resolvers_range_too_large,
                        oversize.joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange
                )
            }
            // (1.0.8-beta2) Format and CIDR notes as one paragraph.
            Text(
                text = stringResource(R.string.custom_resolvers_format_note) + " " +
                    stringResource(R.string.custom_resolvers_cidr_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (discoveryMode == DiscoveryMode.IMPORT) {
            ResolverImportBlock(
                importedResolvers = importedResolvers,
                importFileName = importFileName,
                importedAtMs = importedAtMs,
                onImport = onImportResolverList,
                onClear = onClearImportedResolvers
            )
        } else if (discoveryMode == DiscoveryMode.NETWORK) {
            Text(
                text = stringResource(R.string.discovery_network_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // No network (or one without DNS servers): say so — Network
            // mode never falls back to the built-in list. Re-checked
            // when the underlying network changes.
            val netKey by ResolverHealthStore.currentNetworkKey.collectAsStateWithLifecycle()
            val appContext = LocalContext.current.applicationContext
            val hasNetworkDns by produceState(initialValue = true, netKey) {
                value = withContext(Dispatchers.Default) { networkHasDns(appContext) }
            }
            if (!hasNetworkDns) {
                Text(
                    text = stringResource(R.string.discovery_network_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange
                )
            }
        } else {
            Text(
                text = stringResource(R.string.discovery_builtin_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ResolversHealthSection(
            discoveryMode = discoveryMode,
            resolverScanStatusFlow = resolverScanStatusFlow,
            // (next) Custom: the field's text goes with the Scan tap, so
            // a list typed within the 3s auto-save window is saved
            // before the scan reads it.
            onTestResolvers = {
                onScanResolvers(
                    if (discoveryMode == DiscoveryMode.CUSTOM) normalizeResolvers(customText) else null
                )
            },
            onStopScan = onStopScan,
            onPauseScan = onPauseScan,
            onResumeScan = onResumeScan,
            scanUdpTcp = scanUdpTcp,
            onSetScanUdpTcp = onSetScanUdpTcp,
            // (1.0.3): the list the core will expand (Custom /
            // Import only), for the CheckResolverList summary.
            resolverListCsv = when (discoveryMode) {
                DiscoveryMode.CUSTOM -> customResolversJoined
                DiscoveryMode.IMPORT -> importedResolvers.joinToString(",")
                DiscoveryMode.BUILTIN, DiscoveryMode.NETWORK -> ""
            }
        )

        // (Hygiene, 1.0.15): resolver changes apply on reconnect.
        Text(
            text = stringResource(R.string.applies_on_reconnect),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val SOCKS_AUTH_ANIM_MS = 250

// Network mode: whether a non-VPN network with internet lists any DNS
// server (the same networks TunnelManager.networkDnsServers reads).
private fun networkHasDns(context: android.content.Context): Boolean = runCatching {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
    cm.allNetworks.any { n ->
        val caps = cm.getNetworkCapabilities(n) ?: return@any false
        !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            cm.getLinkProperties(n)?.dnsServers.orEmpty().isNotEmpty()
    }
}.getOrDefault(true)

@Composable
private fun ProxySection(
    socksPort: Int,
    socksUsername: String,
    initialSocksPassword: String,
    onSetSocksConfig: (Int, String, String?) -> Unit
) {
    var socksPortText by remember(socksPort) { mutableStateOf(socksPort.toString()) }
    var socksUserText by remember(socksUsername) { mutableStateOf(socksUsername) }
    var socksPassText by remember(initialSocksPassword) { mutableStateOf(initialSocksPassword) }
    var socksFocused by remember { mutableStateOf(false) }
    // (1.0.5-beta51) Auth switch starts on when credentials are saved.
    var socksAuthOn by remember(socksUsername, initialSocksPassword) {
        mutableStateOf(socksUsername.isNotBlank() || initialSocksPassword.isNotBlank())
    }

    // Local SOCKS5 proxy: NO Save button — each field saves
    // automatically 5s after the user stops typing, exactly like the
    // Resolvers section. The save itself never touches the text
    // field, so it cannot move the caret; only the port
    // normalization (on focus loss) rewrites the visible text, and
    // only while the field is not focused.
    LaunchedEffect(socksPortText, socksUserText, socksPassText) {
        delay(5000)
        val port = socksPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: 1080
        // (1.0.4, M1): a password with an empty username is never
        // saved — the Go core rejects it and the proxy would
        // otherwise run with no authentication while looking
        // protected. The warning below tells the user how to fix
        // it (add a username, or clear the password).
        if (socksPassText.isNotBlank() && socksUserText.isBlank()) return@LaunchedEffect
        // (1.0.5-beta52) Switched off: the switch's own effect saves.
        if (!socksAuthOn && (socksUserText.isNotEmpty() || socksPassText.isNotEmpty())) return@LaunchedEffect
        if (port != socksPort ||
            socksUserText != socksUsername ||
            socksPassText != initialSocksPassword
        ) {
            onSetSocksConfig(port, socksUserText, socksPassText)
        }
    }
    // Normalize the port when the field loses focus ("80" -> "1080").
    LaunchedEffect(socksFocused) {
        if (!socksFocused) {
            val port = socksPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: 1080
            if (port.toString() != socksPortText) socksPortText = port.toString()
        }
    }

    SettingsCard(title = stringResource(R.string.section_proxy)) {
        // Port: label on the left, a small box on the right, the same
        // compact box as the bandwidth limits (user, 2026-12-23).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.socks_port_short), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.socks_port_default),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CompactNumberBox(
                value = socksPortText,
                onValueChange = { socksPortText = it.filter(Char::isDigit).take(5) },
                onFocusChanged = { socksFocused = it }
            )
        }
        // (1.0.5-beta51) Authentication is opt-in behind a switch. Off =
        // no username/password (fields hidden, credentials cleared and
        // saved at once). On = the two fields slide in below.
        SwitchRow(
            label = stringResource(R.string.socks_auth_label),
            subtitle = stringResource(R.string.socks_auth_subtitle),
            checked = socksAuthOn,
            onCheckedChange = { on -> socksAuthOn = on }
        )
        // (1.0.5-beta52): clearing and saving the credentials waits
        // until the fields have finished folding away. Doing it in the
        // same frame emptied the fields mid-animation and recomposed
        // the whole Settings screen through the saved-settings flow,
        // which made the page jerk instead of sliding up.
        LaunchedEffect(socksAuthOn) {
            if (!socksAuthOn && (socksUserText.isNotEmpty() || socksPassText.isNotEmpty())) {
                delay(SOCKS_AUTH_ANIM_MS.toLong() + 50)
                socksUserText = ""
                socksPassText = ""
                if (socksUsername.isNotEmpty() || initialSocksPassword.isNotEmpty()) {
                    val port = socksPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: 1080
                    onSetSocksConfig(port, "", "")
                }
            }
        }
        AnimatedVisibility(
            visible = socksAuthOn,
            enter = expandVertically(tween(SOCKS_AUTH_ANIM_MS, easing = FastOutSlowInEasing)) +
                fadeIn(tween(SOCKS_AUTH_ANIM_MS)),
            exit = shrinkVertically(tween(SOCKS_AUTH_ANIM_MS, easing = FastOutSlowInEasing)) +
                fadeOut(tween(SOCKS_AUTH_ANIM_MS / 2))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = socksUserText,
                    onValueChange = { socksUserText = it },
                    label = { Text(stringResource(R.string.socks_username_label), maxLines = 1, softWrap = false) }, // (1.0.5-beta48)
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { socksFocused = it.isFocused }
                )
                OutlinedTextField(
                    value = socksPassText,
                    onValueChange = { socksPassText = it },
                    label = { Text(stringResource(R.string.socks_password_label), maxLines = 1, softWrap = false) }, // (1.0.5-beta48)
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { socksFocused = it.isFocused }
                )
                // (1.0.4, M1): a password without a username is ignored —
                // the proxy would run unauthenticated.
                if (socksPassText.isNotBlank() && socksUserText.isBlank()) {
                    Text(
                        text = stringResource(R.string.socks_password_needs_username),
                        style = MaterialTheme.typography.bodySmall,
                        color = UnbarOrange
                    )
                }
            }
        }
    }
}

@Composable
private fun BandwidthSection(
    uploadLimitBps: Long,
    downloadLimitBps: Long,
    onSetBandwidthLimit: (Long, Long) -> Unit
) {
    // Bandwidth limits are entered in KB/s (1.0.38, matching iOS),
    // while the stored/applied value stays bytes/sec (x1024, same
    // factor iOS uses). A stored byte value that is not a multiple
    // of 1024 displays rounded down and re-saves as an exact
    // multiple — self-correcting.
    var upLimitText by remember(uploadLimitBps) { mutableStateOf((uploadLimitBps / 1024L).toString()) }
    var downLimitText by remember(downloadLimitBps) { mutableStateOf((downloadLimitBps / 1024L).toString()) }

    // Bandwidth limits: NO Save button — each saves automatically
    // 5s after the user stops typing, exactly like the other fields.
    LaunchedEffect(upLimitText, downLimitText) {
        delay(5000)
        val up = (upLimitText.toLongOrNull() ?: 0L) * 1024L
        val down = (downLimitText.toLongOrNull() ?: 0L) * 1024L
        if (up != uploadLimitBps || down != downloadLimitBps) {
            onSetBandwidthLimit(up, down)
        }
    }

    SettingsCard(title = stringResource(R.string.section_bandwidth)) {
        // Upload and download on one line in small boxes, like the
        // SOCKS port (user, 2026-12-23).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.speed_upload), style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.width(8.dp))
            CompactNumberBox(
                value = upLimitText,
                onValueChange = { upLimitText = it.filter(Char::isDigit).take(6) }
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(stringResource(R.string.speed_download), style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.width(8.dp))
            CompactNumberBox(
                value = downLimitText,
                onValueChange = { downLimitText = it.filter(Char::isDigit).take(6) }
            )
        }
        Text(
            text = stringResource(R.string.bandwidth_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Small numeric box (80 x 40dp, chip corners) for short values such as
// the SOCKS port and the bandwidth limits.
@Composable
private fun CompactNumberBox(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        ),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .width(80.dp)
            .height(40.dp)
            .onFocusChanged { focused = it.isFocused; onFocusChanged(it.isFocused) },
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        UnbarChipShape
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { inner() }
        }
    )
}

@Composable
private fun RoutingSection(
    iranGeoBypass: Boolean,
    customBypassListJoined: String,
    connectionMode: ConnectionMode,
    perAppPackagesCount: Int,
    onSetIranGeoBypass: (Boolean) -> Unit,
    geoFilesInfo: () -> CoreTunnelBridge.GeoFilesInfo?,
    onUpdateGeoFiles: () -> Boolean,
    onSetCustomBypassList: (List<String>) -> Unit,
    onOpenPerAppRouting: () -> Unit
) {
    var customBypassText by remember(customBypassListJoined) {
        mutableStateOf(customBypassListJoined)
    }
    var customBypassFocused by remember { mutableStateOf(false) }

    // Custom bypass list: NO Save button — saves automatically 5s
    // after the user stops typing, exactly like the other fields.
    LaunchedEffect(customBypassText) {
        delay(5000)
        val parsed = parseLines(customBypassText)
        if (parsed.joinToString("\n") != customBypassListJoined) {
            onSetCustomBypassList(parsed)
        }
    }
    // Clean up the visible list when the field loses focus (drop empty
    // lines, trim, de-duplicate) — same as the Custom resolvers field.
    LaunchedEffect(customBypassFocused) {
        if (!customBypassFocused) {
            val joined = parseLines(customBypassText).joinToString("\n")
            if (joined != customBypassText) customBypassText = joined
        }
    }

    SettingsCard(title = stringResource(R.string.section_routing)) {
        SwitchRow(
            label = stringResource(R.string.iran_geo_bypass),
            checked = iranGeoBypass,
            onCheckedChange = onSetIranGeoBypass
        )
        // The cost of this being on, in plain words,
        // shown with the switch — not buried in a doc.
        Text(
            text = stringResource(R.string.iran_geo_bypass_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        GeoFilesRow(geoFilesInfo = geoFilesInfo, onUpdateGeoFiles = onUpdateGeoFiles)

        // (1.0.8, user 2026-12-23) Slimmer: one line high when empty
        // (grows to 4 lines), same compact border as the number boxes,
        // the name as a placeholder and the hint as a small line below.
        androidx.compose.foundation.text.BasicTextField(
            value = customBypassText,
            onValueChange = { customBypassText = it },
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { customBypassFocused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .border(
                            if (customBypassFocused) 2.dp else 1.dp,
                            if (customBypassFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            UnbarChipShape
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (customBypassText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.custom_bypass_list),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
            }
        )
        Text(
            text = stringResource(R.string.custom_bypass_list_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // VPN-mode-only controls: Per-app routing. (Kill switch
        // and Always-on VPN live in the Protection section, 1.0.5.)
        if (connectionMode == ConnectionMode.VPN) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            NavigationRow(
                label = "${stringResource(R.string.per_app_routing)} ($perAppPackagesCount)",
                subtitle = stringResource(R.string.per_app_routing_explanation),
                onClick = onOpenPerAppRouting
            )
        }
    }
}

// (1.0.5) Protection. Always-on VPN is Android's own setting: an app
// cannot turn it on, so the row explains it and opens the system VPN
// settings. Its current state is shown only when the running service
// could read it (API 29+, connected); otherwise nothing is shown.
// The Kill switch is Unbar's own (VPN mode): see UnbarVpnService.
@Composable
private fun ProtectionSection(
    killSwitch: Boolean,
    systemVpnProtectionFlow: StateFlow<SystemVpnProtection?>,
    onSetKillSwitch: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val systemVpn by systemVpnProtectionFlow.collectAsStateWithLifecycle()

    SettingsCard(title = stringResource(R.string.section_protection)) {
        // Title + subtitle stacked with no gap, exactly like SwitchRow's
        // text column (the card's 10dp spacing is between rows only).
        // Open VPN settings sits beside the text, on one line, so the
        // card is shorter (user, 2026-12-23).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.always_on_label),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.always_on_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CompactOutlinedButton(
                text = stringResource(R.string.always_on_open_settings),
                onClick = { openVpnSettings(context) }
            )
        }
        val status = systemVpn
        if (status != null) {
            ProtectionStatusLine(
                label = stringResource(R.string.always_on_status_always_on),
                on = status.alwaysOn
            )
            ProtectionStatusLine(
                label = stringResource(R.string.always_on_status_lockdown),
                on = status.lockdown
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        SwitchRow(
            label = stringResource(R.string.kill_switch_label),
            subtitle = stringResource(R.string.kill_switch_explanation),
            checked = killSwitch,
            onCheckedChange = onSetKillSwitch
        )
    }
}

// One "label: On/Off" line of the Always-on status — blue when on,
// grey when off (never red/green).
@Composable
private fun ProtectionStatusLine(label: String, on: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(if (on) R.string.protection_state_on else R.string.protection_state_off),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSection(
    language: AppLanguage,
    themeMode: AppThemeMode,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit
) {
    SettingsCard(title = stringResource(R.string.section_appearance)) {
        // (1.0.8-beta6) Sub-headings share one style (bodyMedium SemiBold),
        // like MTU and DNS answer size.
        Text("Language / زبان", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UnbarFilterChip(
                selected = language == AppLanguage.SYSTEM,
                onClick = { onSetLanguage(AppLanguage.SYSTEM) },
                // (1.0.8, user 2026-12-23) System (follows the phone) is blue;
                // a manual choice (English, Farsi, Light, Dark) is orange.
                selectedColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                label = { Text(stringResource(R.string.option_system), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
            )
            UnbarFilterChip(
                selected = language == AppLanguage.ENGLISH,
                onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                label = { Text("English", maxLines = 1, softWrap = false) }
            )
            UnbarFilterChip(
                selected = language == AppLanguage.PERSIAN,
                onClick = { onSetLanguage(AppLanguage.PERSIAN) },
                label = { Text("فارسی", maxLines = 1, softWrap = false) }
            )
        }

        Text(stringResource(R.string.theme_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) // (1.0.8-beta6)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UnbarFilterChip(
                selected = themeMode == AppThemeMode.SYSTEM,
                onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                // (1.0.8, user 2026-12-23) System blue, manual choices orange.
                selectedColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                label = { Text(stringResource(R.string.option_system), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
            )
            UnbarFilterChip(
                selected = themeMode == AppThemeMode.LIGHT,
                onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                label = { Text(stringResource(R.string.theme_light), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
            )
            UnbarFilterChip(
                selected = themeMode == AppThemeMode.DARK,
                onClick = { onSetThemeMode(AppThemeMode.DARK) },
                label = { Text(stringResource(R.string.theme_dark), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
            )
        }

        // (1.0.8) Colors: Unbar or the user's own pair.
        ColorsSubsection()
    }
}

// Scan action buttons (see ResolversHealthSection). Internal so
// the layout regression test can render this row on its own.
@Composable
internal fun ResolverScanActions(
    testing: Boolean,
    scanPaused: Boolean,
    // (next) Stop / Pause / Resume only on the tab whose scan runs.
    showControls: Boolean = testing,
    onTestResolvers: () -> Unit,
    onStopScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit
) {
    // (1.0.32): Stop / Pause / Resume sit next to Test while a scan
    // runs. Test is disabled while testing; Stop cancels the scan
    // (partial results kept); Pause holds it and Resume continues
    // it — the button flips between Pause and Resume from the
    // scanPaused flag, so only one of the two is ever shown.
    // (1.0.6-beta6, approved tight preview): content-fit buttons,
    // 32dp high visually, 13sp semibold, 10dp horizontal padding,
    // 16dp radius and 8dp gaps, centred in 48dp touch targets.
    // Labels stay one line and ellipsize only when a narrow width
    // and very large font leave no room.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactOutlinedButton(
            text = stringResource(R.string.test_resolvers),
            onClick = onTestResolvers,
            enabled = !testing
        )
        if (testing && showControls) {
            CompactOutlinedButton(
                text = stringResource(R.string.stop_scan),
                onClick = onStopScan
            )
            if (scanPaused) {
                CompactOutlinedButton(
                    text = stringResource(R.string.resume_scan),
                    onClick = onResumeScan
                )
            } else {
                CompactOutlinedButton(
                    text = stringResource(R.string.pause_scan),
                    onClick = onPauseScan
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResolversHealthSection(
    discoveryMode: DiscoveryMode,
    resolverScanStatusFlow: StateFlow<ResolverScanStatus>,
    onTestResolvers: () -> Unit,
    onStopScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    scanUdpTcp: Boolean = false,
    onSetScanUdpTcp: (Boolean) -> Unit = {},
    resolverListCsv: String = ""
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // (1.0.5-beta51): each mode shows its own pool — Custom and
    // Import keep the resolvers a scan verified from their list, in
    // the same box as Built-in. A new list is a new (empty) pool.
    // Network mode: that network's own pool, re-picked when the
    // underlying network changes.
    val currentNetKey by ResolverHealthStore.currentNetworkKey.collectAsStateWithLifecycle()
    val poolNetKey = if (discoveryMode == DiscoveryMode.NETWORK) currentNetKey else null
    val healthStore = remember(context.applicationContext, discoveryMode, resolverListCsv, poolNetKey) {
        ResolverHealthStore.forMode(
            context.applicationContext,
            discoveryMode,
            if (discoveryMode == DiscoveryMode.BUILTIN || discoveryMode == DiscoveryMode.NETWORK) emptyList() else resolverListCsv.split(","),
            poolNetKey
        )
    }
    val scanStatus by resolverScanStatusFlow.collectAsStateWithLifecycle()
    val remembered by healthStore.entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val sortedRemembered = remember(remembered) { remembered.sortedBy { ResolverHealthStore.qualityScoreMs(it.rttMs, it.loss ?: 0.0) } }

    var isTesting by remember { mutableStateOf(false) }
    val udpSource = remember { MutableInteractionSource() }
    val udpTcpSource = remember { MutableInteractionSource() }
    LaunchedEffect(scanStatus.scanRunning) {
        if (!scanStatus.scanRunning) isTesting = false
    }

    // (next, 1.0.8-beta2) Scan results belong to the tab (pool) that
    // was scanned. `testing` (any scan running) only locks the
    // transport chips and the Scan button; the stepper, Stop/Pause and
    // the live box show only on the scanned tab (scanOwnerId), and a
    // finished scan only on its own tab (lastScan). A tab never scanned
    // in this app session shows neither the stepper nor an empty box.
    val testing = isTesting || scanStatus.scanRunning
    val ownerId = scanStatus.scanOwnerId
    val testingHere = scanStatus.scanRunning && (ownerId == healthStore.id || (ownerId == null && isTesting))
    val lastScan = scanStatus.lastScans.values.firstOrNull { it.ownerId == healthStore.id }
    val scanCompleted = !testingHere && lastScan != null
    // (next, user 2026-12-22 23:12) The stepper shows while this tab's
    // scan runs and after it finished; the saved box only after it
    // finished. Nothing before the tab's first scan.
    val showStepper = testingHere || scanCompleted

    // (1.0.8-beta2, approved preview v9) One row: the Scan capsule
    // (orange, text only; Stop while this tab's scan runs) and the
    // UDP / UDP + TCP selector (UDP blue, UDP + TCP orange when
    // chosen). While the scan runs the selector gives way to a
    // "Scanning over ..." line; there is no Pause. A scan running for
    // another tab disables Scan and the selector here.
    ScanCapsuleRow(
        running = testingHere,
        enabled = !testing || testingHere,
        scanUdpTcp = scanUdpTcp,
        onScan = {
            isTesting = true
            onTestResolvers()
        },
        onStop = onStopScan,
        onSetScanUdpTcp = onSetScanUdpTcp
    )

    // Home-style horizontal stepper with the count under each step:
    // live while this tab's scan runs, final once it finished.
    if (showStepper) {
        val done = if (testingHere) null else lastScan
        ScanStepperRow(
            testing = testingHere,
            scanCompleted = scanCompleted,
            testedResolvers = done?.testedResolvers ?: scanStatus.testedResolvers,
            totalResolvers = done?.totalResolvers ?: scanStatus.totalResolvers,
            respondingResolvers = done?.respondingResolvers ?: scanStatus.respondingResolvers,
            verifiedCount = done?.scanVerifiedCount ?: scanStatus.scanVerifiedCount,
            savedCount = sortedRemembered.size
        )
    }

    // (1.0.3): pre-scan check of the Custom / Import list with the
    // core's own expansion (Core.CheckResolverList, no tunnel needed):
    // how many resolvers will be used and what is left out (ranges
    // wider than /20 skipped, 5000 cap). Runs off the main thread and
    // re-runs when the list changes. Null (older .aar, empty list or
    // Built-in) shows nothing. The core's warning lines are English
    // and name the exact ranges, so they are shown LTR as details
    // under the localized summary.
    val listCheck by produceState<CoreTunnelBridge.ResolverListCheck?>(null, resolverListCsv, discoveryMode) {
        value = if (discoveryMode == DiscoveryMode.BUILTIN || resolverListCsv.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) { CoreTunnelBridge.checkResolverList(resolverListCsv) }
        }
    }
    listCheck?.let { check ->
        Text(
            text = stringResource(R.string.resolver_list_check_count, check.count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (check.dropped > 0) {
            Text(
                text = stringResource(R.string.resolver_list_check_dropped, check.dropped),
                style = MaterialTheme.typography.bodySmall,
                color = UnbarOrange
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column {
                    check.warnings.take(5).forEach { w ->
                        Text(
                            text = w,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // (1.0.3): the core reports resolver-list entries it could not
    // use — CIDR ranges larger than /20 are skipped and the expanded
    // list is capped at 5000 (Stats() "resolverListDropped"). Shown
    // in Custom / Import mode only (Built-in never trips it), and
    // only when the pre-scan check above is unavailable (it already
    // says the same thing).
    if (discoveryMode != DiscoveryMode.BUILTIN && discoveryMode != DiscoveryMode.NETWORK &&
        scanStatus.resolverListDropped > 0 && listCheck == null
    ) {
        Text(
            text = stringResource(R.string.resolver_list_trimmed_warning, scanStatus.resolverListDropped),
            style = MaterialTheme.typography.bodySmall,
            color = UnbarOrange
        )
    }

// (1.0.8-beta2) The box shows only after this tab's own scan finished,
// so it is the saved pool alone (no live merge).
val boxEntries = sortedRemembered
if (scanCompleted) {
    Card(
        shape = RoundedCornerShape(InnerPanelRadius),
        // (1.0.7) thin blue outline so the panel edge is visible.
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        // (1.0.8-beta2) Title and Copy all sit inside the card's header;
        // the "and N more" count and the spread note are its footer.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.remembered_resolvers_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            CompactOutlinedButton(
                text = stringResource(R.string.copy_all_resolvers, boxEntries.size),
                onClick = {
                    clipboard.setText(
                        AnnotatedString(boxEntries.joinToString(", ") { it.addr })
                    )
                },
                enabled = boxEntries.isNotEmpty()
            )
        }
        // (1.0.53): shows the SEED_COUNT best remembered resolvers
        // (by quality score); the rest is counted in the footer and
        // the whole pool is still copied by "Copy all".
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // (1.0.7-beta19): exactly 5 visible rows; the rest scrolls.
                .height(RememberedRowHeight * 5 + 12.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (boxEntries.isEmpty()) {
                Text(
                    text = stringResource(R.string.custom_pool_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            boxEntries.take(ResolverHealthStore.SEED_COUNT).forEach { entry ->
                RememberedResolverRow(addr = entry.addr, rttMs = entry.rttMs, transport = entry.transport)
            }
        }
        if (boxEntries.isNotEmpty()) {
            val more = boxEntries.size - ResolverHealthStore.SEED_COUNT
            Text(
                text = if (more > 0) {
                    stringResource(R.string.resolvers_box_footer_more, more)
                } else {
                    stringResource(R.string.resolvers_box_footer)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp, top = 2.dp)
            )
        }
    }
}

}

// (1.0.8-beta2, approved preview v9) The Scan capsule and the transport
// selector in one row. The capsule is text only: "Scan", or "Stop"
// while this tab's scan runs. UDP chosen = blue, UDP + TCP = orange
// (the same colours as the UDP / TCP tags in the saved list). While the
// scan runs the selector is replaced by a one-line status; the running
// scan keeps its transport. No Pause: a scan is short.
@Composable
private fun ScanCapsuleRow(
    running: Boolean,
    enabled: Boolean,
    scanUdpTcp: Boolean,
    onScan: () -> Unit,
    onStop: () -> Unit,
    onSetScanUdpTcp: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val stopBg = UnbarOrange.copy(alpha = 0.16f)
        Surface(
            // Same size as the resolver chips above (32dp, 8dp corners).
            shape = UnbarChipShape,
            color = if (running) stopBg else UnbarOrange,
            border = if (running) BorderStroke(1.dp, UnbarOrange.copy(alpha = 0.45f)) else null,
            modifier = Modifier
                .height(32.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .scaleOnPress(enabled = enabled, onClick = if (running) onStop else onScan)
        ) {
            Box(
                modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(if (running) R.string.scan_capsule_stop else R.string.scan_capsule_scan),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (running) UnbarOrange else Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        if (running) {
            Text(
                text = stringResource(
                    R.string.scan_running_over,
                    stringResource(if (scanUdpTcp) R.string.scan_over_udp_tcp else R.string.scan_over_udp)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
            TransportSegment(
                udpTcp = scanUdpTcp,
                enabled = enabled,
                onSelect = onSetScanUdpTcp
            )
        }
    }
}

@Composable
private fun TransportSegment(udpTcp: Boolean, enabled: Boolean, onSelect: (Boolean) -> Unit) {
    // (1.0.8-beta2 fix) The whole capsule springs on a press, like the
    // other capsules: pressScale sits first in the chain, so the outline
    // and the coloured half scale with the text. The halves take the
    // tap with a plain clickable (no second scale, no ripple).
    val segSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScale(segSource, 0.95f, enabled = enabled)
            // Same size as the resolver chips above (32dp, 8dp corners), user 2026-12-23.
            .height(32.dp)
            .clip(UnbarChipShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, UnbarChipShape)
            .alpha(if (enabled) 1f else 0.45f)
    ) {
        listOf(false, true).forEach { value ->
            val selected = value == udpTcp
            val bg = when {
                !selected -> Color.Transparent
                value -> UnbarOrange
                // UDP: same blue and text as VPN mode (user, 2026-12-23).
                else -> MaterialTheme.colorScheme.primary
            }
            val fg = when {
                !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                value -> Color.White
                else -> MaterialTheme.colorScheme.onPrimary
            }
            Box(
                modifier = Modifier
                    .background(bg)
                    .clickable(
                        interactionSource = segSource,
                        indication = null,
                        enabled = enabled && !selected,
                        role = Role.Button,
                        onClick = { onSelect(value) }
                    )
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(if (value) R.string.scan_over_udp_tcp else R.string.scan_over_udp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

// (1.0.8-beta2) The Home scan card's horizontal stepper (same nodes and
// filling lines), with each step's count under it. Stage logic as the
// old vertical stepper (1.0.36): stage 1 done when tested reaches total,
// stage 2 active while vetting, all done once the scan finished.
@Composable
private fun ScanStepperRow(
    testing: Boolean,
    scanCompleted: Boolean,
    testedResolvers: Int,
    totalResolvers: Int,
    respondingResolvers: Int,
    verifiedCount: Int,
    savedCount: Int
) {
    val stage1Done = scanCompleted || (totalResolvers > 0 && testedResolvers >= totalResolvers)
    val stage1 = when {
        stage1Done -> ScanStepState.DONE
        testing -> ScanStepState.ACTIVE
        else -> ScanStepState.PENDING
    }
    val stage2 = when {
        scanCompleted -> ScanStepState.DONE
        stage1Done && testing -> ScanStepState.ACTIVE
        else -> ScanStepState.PENDING
    }
    val stage3 = if (scanCompleted) ScanStepState.DONE else ScanStepState.PENDING
    val fill1Target = when {
        stage1Done -> 1f
        testing && totalResolvers > 0 -> (testedResolvers.toFloat() / totalResolvers).coerceIn(0f, 1f)
        else -> 0f
    }
    val fill1 by animateFloatAsState(targetValue = fill1Target, animationSpec = tween(300), label = "settingsScanFill1")
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ScanStepNode(stage1)
            ScanStepConnector(modifier = Modifier.weight(1f), fill = fill1, indeterminate = false)
            ScanStepNode(stage2)
            ScanStepConnector(
                modifier = Modifier.weight(1f),
                fill = if (stage3 == ScanStepState.DONE) 1f else 0f,
                indeterminate = stage2 == ScanStepState.ACTIVE
            )
            ScanStepNode(stage3)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            ScanStepCount(R.string.scan_step_answering, respondingResolvers.toString(), Alignment.Start, Modifier.weight(1f))
            ScanStepCount(R.string.scan_step_verified, verifiedCount.toString(), Alignment.CenterHorizontally, Modifier.weight(1f))
            ScanStepCount(
                R.string.scan_step_saved,
                if (scanCompleted) savedCount.toString() else "—",
                Alignment.End,
                Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ScanStepCount(label: Int, value: String, align: Alignment.Horizontal, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = align) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

// B1 scan stepper, minimal style (approved 2026-11-20): the 3 real
// scan stages as a delicate vertical timeline — a 1dp line, tiny
// markers (9dp hollow blue dot pending, 13dp orange check done,
// 12dp orange spinner active), no card behind the timeline, compact
// text and airy spacing. Stage 1 is the long live part (tested /
// total + responding); stage 2 vets next (up to 30s) with a LIVE
// verified count, then stage 3 lands when the scan completes. A
// completed stage gets an ORANGE checkmark — blue (#0B4F9E) and
// orange (#FF7A1A) only, no other success colour anywhere in this
// UI. (1.0.36): stages follow real progress — stage 1 goes DONE
// as soon as tested reaches total, stage 2 is ACTIVE during
// vetting with its live count.
private enum class ScanStageState { PENDING, ACTIVE, DONE }

@Composable
private fun ResolverScanStepper(
    testing: Boolean,
    scanCompleted: Boolean,
    testedResolvers: Int,
    totalResolvers: Int,
    respondingResolvers: Int,
    verifiedCount: Int,
    savedCount: Int
) {
    // (1.0.36): per-stage states follow REAL progress, not just
    // "scan running / scan done" — the 1.0.35 field report was
    // that the scan looked stuck on stage 1 (spinner) and then
    // suddenly jumped to all-done with the verified count.
    // Stage 1 is DONE as soon as tested reaches total (stage 1
    // finished), even while the scan still runs (stage 2
    // vetting). Stage 2 is ACTIVE while stage 1 is done and the
    // scan still runs — its count is live now (the Go core
    // publishes scanVerified on every vet poll). Stages 2 and 3
    // are DONE once the scan completes. All PENDING before any
    // scan.
    val stage1Done = scanCompleted ||
        (totalResolvers > 0 && testedResolvers >= totalResolvers)
    val stage1State = when {
        stage1Done -> ScanStageState.DONE
        testing -> ScanStageState.ACTIVE
        else -> ScanStageState.PENDING
    }
    val stage2State = when {
        scanCompleted -> ScanStageState.DONE
        stage1Done && testing -> ScanStageState.ACTIVE
        else -> ScanStageState.PENDING
    }
    val stage3State = if (scanCompleted) ScanStageState.DONE else ScanStageState.PENDING
    Column(modifier = Modifier.fillMaxWidth()) {
        ScanStageRow(
            state = stage1State,
            name = stringResource(R.string.scan_stage_screening),
            stats = listOf(
                stringResource(R.string.scan_tested, testedResolvers, totalResolvers),
                stringResource(R.string.resolvers_responding, respondingResolvers)
            ),
            isLast = false
        )
        ScanStageRow(
            state = stage2State,
            name = stringResource(R.string.scan_stage_handshake),
            stats = listOf(
                stringResource(R.string.resolvers_verified, verifiedCount)
            ),
            isLast = false
        )
        ScanStageRow(
            state = stage3State,
            name = stringResource(R.string.scan_stage_ranking),
            // The saved count is only meaningful once the scan
            // has landed; before that the remembered list is
            // still the previous scan's.
            stats = if (scanCompleted) {
                listOf(stringResource(R.string.scan_saved, savedCount))
            } else {
                emptyList()
            },
            isLast = true
        )
    }
}

@Composable
private fun ScanStageRow(
    state: ScanStageState,
    name: String,
    stats: List<String>,
    isLast: Boolean
) {
    // Minimal timeline: a 1dp line and tiny markers centred in a
    // 13dp column (the largest marker, the check, is 13dp). No
    // card behind the stepper — it floats on the section surface.
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(13.dp).fillMaxHeight()
        ) {
            Box(
                modifier = Modifier.size(13.dp),
                contentAlignment = Alignment.Center
            ) {
                when (state) {
                    ScanStageState.DONE -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = UnbarOrange,
                        modifier = Modifier.size(13.dp)
                    )
                    ScanStageState.ACTIVE -> CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = UnbarOrange
                    )
                    ScanStageState.PENDING -> Box(
                        modifier = Modifier
                            .size(9.dp)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape)
                    )
                }
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .weight(1f)
                        .heightIn(min = 24.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                )
            }
        }
        Column(
            modifier = Modifier.padding(start = 10.dp, bottom = 16.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (state == ScanStageState.PENDING) FontWeight.Normal else FontWeight.Medium,
                color = if (state == ScanStageState.PENDING) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            stats.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SystemDiagnosticsSection(
    context: Context,
    showSpeedsInNotification: Boolean,
    diagnosticLogsEnabled: Boolean,
    notificationsAllowedFlow: StateFlow<Boolean>,
    isIgnoringBatteryFlow: StateFlow<Boolean>,
    onRefreshSystemStatuses: () -> Unit,
    onSetShowSpeedsInNotification: (Boolean) -> Unit,
    onSetDiagnosticLogsEnabled: (Boolean) -> Unit,
    onOpenLogs: () -> Unit,
    onOpenHistory: () -> Unit,
    pathStatsProvider: () -> List<CoreTunnelBridge.SoarPathStat>
) {
    val notificationsAllowed by notificationsAllowedFlow.collectAsStateWithLifecycle()
    val isIgnoringBattery by isIgnoringBatteryFlow.collectAsStateWithLifecycle()
    var pendingStatusRefresh by remember { mutableStateOf(false) }

val lifecycleOwner = LocalLifecycleOwner.current
DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            if (pendingStatusRefresh) {
                pendingStatusRefresh = false
                onRefreshSystemStatuses()
            }
        }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
}

SettingsCard(title = stringResource(R.string.section_diagnostics)) {
    SwitchRow(
        label = stringResource(R.string.speeds_in_notification),
        checked = showSpeedsInNotification,
        onCheckedChange = onSetShowSpeedsInNotification
    )
    HorizontalDivider()
    NavigationRow(
        label = if (notificationsAllowed) {
            "${stringResource(R.string.notification_permission)} (${stringResource(R.string.status_allowed)})"
        } else {
            "${stringResource(R.string.notification_permission)} (${stringResource(R.string.status_not_allowed)})"
        },
        onClick = {
            pendingStatusRefresh = true
            openNotificationSettings(context)
        }
    )
    HorizontalDivider()
    NavigationRow(
        label = if (isIgnoringBattery) {
            "${stringResource(R.string.battery_optimization)} (${stringResource(R.string.status_exempted)})"
        } else {
            stringResource(R.string.battery_optimization)
        },
        onClick = {
            pendingStatusRefresh = true
            openBatteryOptimizationSettings(context)
        }
    )
    HorizontalDivider()
    SwitchRow(
        label = stringResource(R.string.diagnostic_logs),
        subtitle = stringResource(R.string.diagnostic_logs_note),
        checked = diagnosticLogsEnabled,
        onCheckedChange = onSetDiagnosticLogsEnabled
    )
    HorizontalDivider()
    NavigationRow(
        label = stringResource(R.string.view_logs),
        onClick = onOpenLogs
    )
    HorizontalDivider()
    // (1.0.15, C8): connection history — last ~30 sessions.
    NavigationRow(
        label = stringResource(R.string.history_title),
        onClick = onOpenHistory
    )
    HorizontalDivider()
    // (1.0.3): Path diagnostics — live per-path state of the tunnel.
    PathDiagnosticsPanel(pathStatsProvider = pathStatsProvider)
}
}

// (1.0.3) Path diagnostics: the Go core's Stats() "pathStats" array
// (soar.PathStat, parsed by CoreTunnelBridge) shown per path — state,
// transport, RTT, loss, window, answer limit and query-name length —
// with a Copy button for bug reports. Collapsed by default; while
// open it re-reads the stats every 3 s (off the main thread). Nested
// radius: the 24dp outer card with 16dp padding holds 8dp inner
// panels. Numbers and IPs are forced LTR so the Persian layout never
// mirrors them.
private fun pathStateRes(p: CoreTunnelBridge.SoarPathStat): Int = when {
    p.suspended -> R.string.path_state_suspended
    !p.verified -> R.string.path_state_unverified
    p.healthy -> R.string.path_state_healthy
    else -> R.string.path_state_degraded
}

private fun pathDiagnosticsReport(paths: List<CoreTunnelBridge.SoarPathStat>): String {
    if (paths.isEmpty()) return "Unbar ${BuildConfig.VERSION_NAME} path diagnostics: no paths"
    val header = "Unbar ${BuildConfig.VERSION_NAME} path diagnostics: ${paths.size} paths, " +
        "${paths.count { it.healthy }} healthy"
    val lines = paths.map { p ->
        val state = when {
            p.suspended -> "suspended"
            !p.verified -> "unverified"
            p.healthy -> "healthy"
            else -> "degraded"
        }
        "${p.resolver} state=$state transport=${p.transport} rtt=${p.rttMs}ms " +
            "loss=${"%.2f".format(java.util.Locale.US, p.loss)} window=${"%.1f".format(java.util.Locale.US, p.window)} " +
            "answer_limit=${p.answerLimit} name_len=${p.nameLen} inflight=${p.inflight}"
    }
    return (listOf(header) + lines).joinToString("\n")
}

// (1.0.5) A number in the app language's digits (Persian digits in
// fa), for chip labels that are not built from a string resource.
@Composable
internal fun localizedNumber(value: Int): String =
    String.format(LocalConfiguration.current.locales[0], "%d", value)

// Auto sizes each resolver path on its own, starting at 512 and
// trying larger classes up to 1232. Show only the largest size
// actually proven on a verified, non-suspended path; a larger size
// still being tested is never shown, so the note stays on the last
// proven size (512 at first) until that larger size is proven.
//
// Battery: the proven size has no event of its own in the core, so
// this reads it once when the note becomes visible and then every
// 10 s — but only while connected AND this Settings destination is
// RESUMED. repeatOnLifecycle cancels the delay/read loop as soon as
// the user leaves Settings or backgrounds the app (the navigation
// entry's lifecycle drops below RESUMED), and the connected gate
// stops it on disconnect, so there are no periodic wakeups in any
// of those states. Returning/resuming reads once immediately.
internal const val LIVE_ANSWER_SIZE_REFRESH_MS = 10_000L

internal fun liveAnswerLimit(paths: List<CoreTunnelBridge.SoarPathStat>): Int =
    paths.filter { it.verified && !it.suspended && it.answerLimit > 0 }
        .maxOfOrNull { it.answerLimit } ?: 0

@Composable
internal fun LiveAnswerSizeNote(
    connected: Boolean,
    pathStatsProvider: () -> List<CoreTunnelBridge.SoarPathStat>
) {
    var limit by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(connected, lifecycleOwner) {
        if (!connected) {
            limit = 0
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                limit = withContext(Dispatchers.IO) {
                    runCatching { liveAnswerLimit(pathStatsProvider()) }.getOrDefault(0)
                }
                delay(LIVE_ANSWER_SIZE_REFRESH_MS)
            }
        }
    }
    if (connected && limit > 0) {
        Text(
            text = stringResource(R.string.dns_answer_size_live, limit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun PathDiagnosticsPanel(
    pathStatsProvider: () -> List<CoreTunnelBridge.SoarPathStat>
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    var paths by remember { mutableStateOf<List<CoreTunnelBridge.SoarPathStat>>(emptyList()) }
    val headerSource = remember { MutableInteractionSource() }
    val headerPress = remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(expanded, lifecycleOwner) {
        if (!expanded) return@LaunchedEffect
        // Poll only while Settings is RESUMED (as LiveAnswerSizeNote).
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                paths = withContext(Dispatchers.IO) {
                    runCatching { pathStatsProvider() }.getOrDefault(emptyList())
                }
                delay(3_000L)
            }
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .plainClickable(
                    // (1.0.5) No grey press box on expand headers;
                    // the chevron turning is the feedback.
                    interactionSource = headerSource,
                    pressState = headerPress
                ) { expanded = !expanded }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.path_diag_title),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.path_diag_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.pressScale(headerPress, 0.85f)
            )
        }
        if (expanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (paths.isEmpty()) {
                        stringResource(R.string.path_diag_empty)
                    } else {
                        stringResource(R.string.path_diag_summary, paths.size, paths.count { it.healthy })
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                CompactOutlinedButton(
                    text = stringResource(R.string.copy),
                    icon = Icons.Rounded.ContentCopy,
                    onClick = {
                        clipboard.setText(AnnotatedString(pathDiagnosticsReport(paths)))
                        Toast.makeText(context, context.getString(R.string.path_diag_copied), Toast.LENGTH_SHORT).show()
                    }
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                paths.forEach { p -> PathDiagnosticsRow(p) }
            }
        }
    }
}

@Composable
private fun PathDiagnosticsRow(p: CoreTunnelBridge.SoarPathStat) {
    val stateColor = when {
        p.suspended || !p.verified -> UnbarOrange
        p.healthy -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(InnerPanelRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = p.resolver.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                }
                Text(
                    text = stringResource(pathStateRes(p)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = stateColor
                )
            }
            val loss = "%.0f%%".format(java.util.Locale.US, p.loss * 100.0)
            val window = "%.1f".format(java.util.Locale.US, p.window)
            PathMetricLine(
                stringResource(R.string.path_diag_transport) to p.transport.ifBlank { "—" },
                stringResource(R.string.path_diag_rtt) to "${p.rttMs} ms",
                stringResource(R.string.path_diag_loss) to loss
            )
            PathMetricLine(
                stringResource(R.string.path_diag_window) to window,
                stringResource(R.string.path_diag_answer_limit) to "${p.answerLimit}",
                stringResource(R.string.path_diag_name_len) to "${p.nameLen}"
            )
        }
    }
}

@Composable
private fun PathMetricLine(vararg items: Pair<String, String>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        items.forEach { (label, value) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    // (1.0.2) nested-radius rule: outer = inner + padding.
    // 24dp card, 16dp padding -> 8dp panels and fields inside.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OuterCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable private fun SwitchRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val switchSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {}
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                interactionSource = switchSource,
                indication = null
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // (1.0.5-beta13) Switch model 2 blue (see UnbarSwitch):
        // ON = brand-blue track + white thumb; OFF = neutral grey
        // track with a grey border and a white thumb, by design.
        // Fixed 21dp thumb in both states — the M3 Switch shrinks
        // its thumb when off, which read as a bug.
        UnbarSwitch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.pressScale(switchSource, 0.95f),
            interactionSource = switchSource,
            interactive = false
        )
    }
}

@Composable
private fun NavigationRow(
    label: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val navSource = remember { MutableInteractionSource() }
    val rowPress = remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .plainClickable(onClick = onClick, interactionSource = navSource, pressState = rowPress)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.pressScale(rowPress, 0.85f)
        )
    }
}

// (1.0.16, item 4, Model A): one remembered healthy resolver. The IP is monospace with the ":53" dimmed beside it; the copy icon copies the full "IP:53" (same pattern as AboutScreen's CopyableAddressRow). The ping is shown small, after the address.
// The row is numbers + an IP (mathematical, left-to-right): forced LTR so the
// Persian RTL locale neither mirrors the row nor reverses the IP octets.
// (1.0.7-beta19) Row pitch of the saved working resolvers list.
private val RememberedRowHeight = 32.dp

@Composable private fun RememberedResolverRow(addr: String, rttMs: Int, transport: String = "") {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val copySource = remember { MutableInteractionSource() }
    val ip = addr.substringBeforeLast(':')
    val port = addr.substringAfterLast(':', "")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().height(RememberedRowHeight),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = ip,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                )
                if (port.isNotEmpty()) {
                    Text(
                        text = ":$port",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // (1.0.3): transport tag between ip:port and the ping.
                // Unknown (entries saved before 1.0.3) -> no tag.
                TransportTag(transport)
                Text(
                    text = "  $rttMs ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = RememberedRowHeight)
                    .plainClickable(interactionSource = copySource) {
                        clipboard.setText(AnnotatedString(addr))
                        copied = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.copy),
                    tint = if (copied) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .pressScale(copySource, 0.85f)
                )
            }
        }
    }
}

// (1.0.3): small transport label on a remembered resolver row:
// "UDP" in blue and "TCP" in orange; in "UDP·TCP" each part keeps
// its own colour and the dot stays neutral. Text only, with no
// background pill.
@Composable private fun TransportTag(transport: String) {
    val t = transport.lowercase().replace(" ", "")
    val blue = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val label = when (t) {
        "udp" -> buildAnnotatedString {
            withStyle(SpanStyle(color = blue)) { append("UDP") }
        }
        "tcp" -> buildAnnotatedString {
            withStyle(SpanStyle(color = UnbarOrange)) { append("TCP") }
        }
        "udp+tcp", "tcp+udp" -> buildAnnotatedString {
            withStyle(SpanStyle(color = blue)) { append("UDP") }
            withStyle(SpanStyle(color = neutral)) { append("·") }
            withStyle(SpanStyle(color = UnbarOrange)) { append("TCP") }
        }
        else -> return
    }
    Text(
        text = label,
        modifier = Modifier.padding(start = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1
    )
}

private fun parseLines(raw: String): List<String> = raw.split('\n', ',').map { it.trim()
}.filter { it.isNotEmpty() }.distinct()

private fun openBatteryOptimizationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }.onFailure {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

// (1.0.5) Android's VPN settings, where the user turns on Always-on
// VPN and "Block connections without VPN" for Unbar (gear icon).
// ACTION_VPN_SETTINGS is API 24+; older releases use the legacy
// action. Falls back to the main Settings screen.
private fun openVpnSettings(context: Context) {
    val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        Settings.ACTION_VPN_SETTINGS
    } else {
        "android.net.vpn.SETTINGS"
    }
    val opened = runCatching { context.startActivity(Intent(action)) }.isSuccess
    if (!opened) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
}

private fun openNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openAppDetailsSettings(context)
        }
    } else {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    context.startActivity(intent)
}

// (1.0.5) Share the connection with other devices on the phone's hotspot
// or Wi-Fi. Lives in Settings only (not Home). The proxy itself runs in
// ShareManager while Unbar is connected.
@Composable
private fun ShareSection(
    stateFlow: StateFlow<ShareManager.State>,
    onSetEnabled: (Boolean) -> Unit,
    onSetPort: (Int) -> Unit,
    onSetCredentials: (String, String) -> Unit,
    onSetRequireAuth: (Boolean) -> Unit
) {
    val state by stateFlow.collectAsStateWithLifecycle()
    // Username and password: typed by the user, autosaved 5 s after
    // typing stops (same as every other field). The install's random
    // password arrives through the remember keys on first start.
    var userText by remember(state.username) { mutableStateOf(state.username) }
    var passText by remember(state.password) { mutableStateOf(state.password) }
    val userOk = ShareCredentials.validUsername(userText)
    val passOk = ShareCredentials.validPassword(passText)
    LaunchedEffect(userText, passText) {
        delay(5000)
        if (userOk && passOk && (userText != state.username || passText != state.password)) {
            onSetCredentials(userText, passText)
        }
    }
    val clipboard = LocalClipboardManager.current
    var passCopied by remember(passText) { mutableStateOf(false) }
    var portText by remember(state.port) { mutableStateOf(state.port.toString()) }
    var portFocused by remember { mutableStateOf(false) }
    var qrFor by remember { mutableStateOf<ShareManager.Address?>(null) }

    // Same autosave as the proxy port: 5 s after typing stops.
    LaunchedEffect(portText) {
        delay(5000)
        val port = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: return@LaunchedEffect
        if (port != state.port) onSetPort(port)
    }
    LaunchedEffect(portFocused) {
        if (!portFocused) {
            val port = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: state.port
            if (port.toString() != portText) portText = port.toString()
        }
    }

    SettingsCard(title = stringResource(R.string.share_section)) {
        SwitchRow(
            label = stringResource(R.string.share_enable),
            subtitle = stringResource(R.string.share_enable_sub),
            checked = state.enabled,
            onCheckedChange = onSetEnabled
        )
        if (state.enabled) {
            val error = state.error
            val status = when {
                error != null -> stringResource(R.string.share_error, error)
                !state.running -> stringResource(R.string.share_waiting_connect)
                state.addresses.isEmpty() -> stringResource(R.string.share_no_lan)
                else -> stringResource(R.string.share_running, state.clients)
            }
            // (1.0.8, user 2026-12-23) Tidier card: status, address and
            // QR in one bordered box; Port as a compact box on its own
            // row (like the SOCKS port); the password switch without
            // its subtitle (the warning says it); a short warning in a
            // light orange box.
            val dotColor = when {
                error != null -> UnbarOrange
                state.running && state.addresses.isNotEmpty() -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, UnbarChipShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(dotColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error != null) UnbarOrange else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.running) {
                    state.addresses.forEach { a ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (state.addresses.size > 1) {
                                    Text(
                                        text = stringResource(shareKindLabel(a.kind)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${a.ip}:${state.port}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                                )
                            }
                            CompactOutlinedButton(
                                text = stringResource(R.string.share_show_qr),
                                onClick = { qrFor = a }
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.share_port),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                CompactNumberBox(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    onFocusChanged = { portFocused = it }
                )
            }
            // (1.0.5-beta9) The password may be turned off, for a hotspot
            // or Wi-Fi the user trusts: Android's and iOS's own Wi-Fi
            // proxy settings have no password field, so a protected share
            // can never work through the system proxy.
            SwitchRow(
                label = stringResource(R.string.share_require_auth),
                checked = state.requireAuth,
                onCheckedChange = onSetRequireAuth
            )
            if (!state.requireAuth) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(UnbarOrange.copy(alpha = 0.12f), UnbarChipShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_warning),
                        contentDescription = null,
                        tint = UnbarOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.share_no_auth_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (state.requireAuth) {
                OutlinedTextField(
                    value = userText,
                    onValueChange = { userText = it.trim().take(ShareCredentials.MAX_LEN) },
                    label = { Text(stringResource(R.string.share_username), maxLines = 1, softWrap = false) },
                    isError = !userOk,
                    supportingText = if (!userOk) {
                        { Text(stringResource(R.string.share_username_invalid)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                // Shown in clear on purpose: it is typed into other devices
                // and already appears in the QR code.
                OutlinedTextField(
                    value = passText,
                    onValueChange = { passText = it.filterNot(Char::isWhitespace).take(ShareCredentials.MAX_LEN) },
                    label = { Text(stringResource(R.string.share_password), maxLines = 1, softWrap = false) },
                    isError = !passOk,
                    supportingText = if (!passOk) {
                        { Text(stringResource(R.string.share_password_invalid, ShareCredentials.MIN_PASSWORD)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
                    // Same copy affordance as the 1.0.4 remembered-resolver
                    // rows: ContentCopy icon, blue once copied.
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .plainClickable {
                                    clipboard.setText(AnnotatedString(passText))
                                    passCopied = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy),
                                tint = if (passCopied) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    qrFor?.let { a -> ShareProxyDialog(state = state, address = a, onDismiss = { qrFor = null }) }
}

private fun shareKindLabel(kind: ShareManager.Kind): Int = when (kind) {
    ShareManager.Kind.HOTSPOT -> R.string.share_kind_hotspot
    ShareManager.Kind.WIFI -> R.string.share_kind_wifi
    ShareManager.Kind.USB -> R.string.share_kind_usb
    ShareManager.Kind.BLUETOOTH -> R.string.share_kind_bluetooth
    ShareManager.Kind.ETHERNET -> R.string.share_kind_ethernet
    ShareManager.Kind.OTHER -> R.string.share_kind_other
}

// (1.0.5) Short localized reason for a geo download failure, from the
// core's error code; the raw text is only in the log.
private fun geoErrorRes(code: String): Int = when (code) {
    "timeout" -> R.string.geo_error_timeout
    "no_network" -> R.string.geo_error_no_network
    "blocked" -> R.string.geo_error_blocked
    "bad_file" -> R.string.geo_error_bad_file
    "storage" -> R.string.geo_error_storage
    else -> R.string.geo_error_unknown
}

// (1.0.5) Geo lists are downloaded, not bundled: the app starts with
// only the .ir rule, fetches the lists once after the first connect,
// then only when the user taps Update. Polls the core every second
// while an update runs, every 5 s otherwise.
@Composable
private fun GeoFilesRow(
    geoFilesInfo: () -> CoreTunnelBridge.GeoFilesInfo?,
    onUpdateGeoFiles: () -> Boolean
) {
    // geoFilesInfo() is a JNI call + JSON parse behind the bridge's
    // @Synchronized ensureCreated(): never on the main thread, never
    // during composition (start from null), and only while Settings is
    // RESUMED (not while the app is in the background or this
    // destination is stopped).
    var info by remember { mutableStateOf<CoreTunnelBridge.GeoFilesInfo?>(null) }
    var kick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(kick, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val fresh = withContext(Dispatchers.IO) {
                    runCatching { geoFilesInfo() }.getOrNull()
                }
                info = fresh
                delay(if (fresh?.updating == true) 1000L else 5000L)
            }
        }
    }
    val i = info
    // One block: version and date of the lists on their own lines, then
    // the button. Before the first download, one line says why it's empty.
    val lines: List<String> = when {
        i == null -> emptyList()
        i.updating -> listOf(stringResource(R.string.geo_files_updating))
        i.loaded -> listOf(
            stringResource(R.string.geo_files_version, i.version.ifEmpty { "-" }),
            stringResource(
                R.string.geo_files_updated,
                java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                    .format(java.util.Date(i.updatedAtMs))
            )
        )
        else -> listOf(stringResource(R.string.geo_files_none))
    }
    // (1.0.8, user 2026-12-23) The button sits to the right of the
    // version and date lines, on the same row.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (i != null && !i.updating && i.error.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.geo_files_failed, stringResource(geoErrorRes(i.errorCode))),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnbarOrange
                )
            }
        }
        CompactOutlinedButton(
            text = stringResource(R.string.geo_files_update),
            enabled = i?.updating != true,
            onClick = {
                onUpdateGeoFiles()
                kick++
            }
        )
    }
}

// Which Auto MTU values Settings shows: the applied value (running
// VPN session) and the measured next-connection value, the latter
// only when there is no applied value or it differs from it.
internal fun autoMtuDisplayValues(applied: Int, measured: Int): Pair<Int, Int> {
    val appliedToShow = if (applied > 0) applied else 0
    val nextToShow = if (measured > 0 && measured != appliedToShow) measured else 0
    return appliedToShow to nextToShow
}
