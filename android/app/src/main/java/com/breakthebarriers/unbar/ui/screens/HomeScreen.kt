package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.ReportCapsuleScroll
import android.os.Build

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.tunnel.ResolverScanStatus
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.DisplayStatusTone
import com.breakthebarriers.unbar.model.TunnelStats
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.model.TunnelUiSnapshot
import com.breakthebarriers.unbar.model.stringRes
import com.breakthebarriers.unbar.model.tone
import com.breakthebarriers.unbar.ui.LocalTopBarInset
import com.breakthebarriers.unbar.ui.components.brandVectorResource
import com.breakthebarriers.unbar.ui.components.formatBytes
import com.breakthebarriers.unbar.ui.components.UnbarSwitch
import com.breakthebarriers.unbar.ui.components.formatElapsed
import com.breakthebarriers.unbar.ui.components.formatSpeedBps
import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.components.pressObserver
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.components.scaleOnPress
import com.breakthebarriers.unbar.ui.theme.HeroCardRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.StatCardRadius
import com.breakthebarriers.unbar.ui.theme.UnbarChipShape
import com.breakthebarriers.unbar.ui.theme.brandText
import com.breakthebarriers.unbar.ui.theme.hcAlpha
import com.breakthebarriers.unbar.ui.theme.hcOutline
import com.breakthebarriers.unbar.ui.theme.isHighContrast
import com.breakthebarriers.unbar.ui.components.spokenValue
import com.breakthebarriers.unbar.ui.theme.onFill
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    snapshotFlow: StateFlow<TunnelUiSnapshot>,
 // The display state for the status pill — the single
 // source (TunnelManager.displayStatus), NOT derived here.
    displayStatusFlow: StateFlow<DisplayStatus>,
    latchedErrorFlow: StateFlow<String?>,
 // Kill switch hold: traffic is blocked while the service
 // reconnects; the reason is the last failed attempt (may be null).
    killSwitchHoldingFlow: StateFlow<Boolean>,
    killSwitchReasonFlow: StateFlow<String?>,
    settings: AppSettings,
    servers: List<ServerEntity>,
    dailyUsageBytesFlow: StateFlow<Long>,
    resolverScanStatusFlow: StateFlow<ResolverScanStatus>,
    onScanResolvers: () -> Unit,
    onStopScan: () -> Unit = {},
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onSwitchMode: (ConnectionMode) -> Unit,
    onNavigateToServers: () -> Unit,
    onTogglePsiphonEnabled: () -> Unit = {},
    onSetPsiphonRegion: (String) -> Unit = {}
) {
 // Stats tick every second. The frame of Home reads a
 // copy of the snapshot with the live counters stripped (only the
 // server country stays), so only the stats cards recompose each tick.
    val snapshotState = snapshotFlow.collectAsStateWithLifecycle()
    val snapshot by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            val full = snapshotState.value
            full.copy(
                stats = TunnelStats(
                    serverCountry = full.stats.serverCountry,
                    psiphonEnabled = full.stats.psiphonEnabled,
                    psiphonConnected = full.stats.psiphonConnected,
                    psiphonRunning = full.stats.psiphonRunning,
                    psiphonExitIp = full.stats.psiphonExitIp,
                    psiphonExitCountry = full.stats.psiphonExitCountry
                )
            )
        }
    }
    val latchedError by latchedErrorFlow.collectAsStateWithLifecycle()
 // The pill reads the display state directly. The frame
 // snapshot above strips the live stats (only the country stays),
 // so the pill must NOT derive from it — serverSilentMs /
 // serverEverAuth never reach it.
    val displayStatus by displayStatusFlow.collectAsStateWithLifecycle()
    val killSwitchHolding by killSwitchHoldingFlow.collectAsStateWithLifecycle()
    val killSwitchReason by killSwitchReasonFlow.collectAsStateWithLifecycle()
    val scanStatus by resolverScanStatusFlow.collectAsStateWithLifecycle()
    val activeServer = remember(servers, settings.activeServerId) {
        servers.firstOrNull { it.id == settings.activeServerId } ?: servers.firstOrNull()
    }

val isConnected = snapshot.status == TunnelStatus.CONNECTED
val isBusy = snapshot.status == TunnelStatus.CONNECTING || snapshot.status == TunnelStatus.DISCONNECTING

val homeScroll = rememberScrollState()
ReportCapsuleScroll(homeScroll)
Column(
    modifier = Modifier
        .fillMaxSize()
        .verticalScroll(homeScroll)
 // starts below the translucent top bar.
        .padding(top = LocalTopBarInset.current)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
) {
 // the Guide opens from the book icon in the top bar
 // (GuidePopover); its topics are homeGuideGroups in GuideContent.kt.
 // Model B Status Card
 // (A2, an older build): the card color and elevation animate (300ms)
 // on connect/disconnect/error instead of snapping.
 // the theme surface is NOT animated. The error
 // color (pale orange) still animates 300ms, but the surface
 // is read directly from the theme, so a light/dark switch
 // flips it instantly like the rest of the UI instead of
 // flashing white/black for 300ms while the animation
 // catches up.
 // the connected card no longer turns blue —
 // it stays surface (white) in both states; the state is
 // shown by the Connect/Disconnect word in the footer.
 // Animate only the error tint's strength, never the
 // colour itself: animating toward colorScheme.surface made the card
 // fade for 300 ms after a light/dark switch while everything else
 // flipped at once. surface is read fresh each frame, so a theme
 // change lands on the same frame as the rest of the app.
    val errorTint by animateFloatAsState(
        targetValue = if (snapshot.status == TunnelStatus.ERROR) 1f else 0f,
        animationSpec = tween(300),
        label = "statusCardTint"
    )
    val surface = MaterialTheme.colorScheme.surface
    val statusColor = lerp(surface, MaterialTheme.colorScheme.errorContainer, errorTint)
    val cardColor = if (snapshot.status == TunnelStatus.CONNECTED ||
        snapshot.status == TunnelStatus.ERROR
    ) {
        statusColor
    } else {
        MaterialTheme.colorScheme.surface
    }
 // the card stays light in every state, so the
 // content color is always onSurface — the state is shown by the
 // Connect/Disconnect word in the footer, not by color.
    val cardContentColor = MaterialTheme.colorScheme.onSurface
    val cardElevation by animateDpAsState(
        targetValue = if (isConnected) 6.dp else 2.dp,
        animationSpec = tween(300),
        label = "statusCardElevation"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hcOutline(isHighContrast(), RoundedCornerShape(HeroCardRadius)),
        shape = RoundedCornerShape(HeroCardRadius),
        colors = CardDefaults.cardColors(containerColor = cardColor, contentColor = cardContentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
 // No status line: the "You are
 // protected" text and its icon are gone — the card
 // shows only the server name on its own line, then
 // the IP with the country code as a small pill. No
 // flags anywhere in the app. The VPN/Proxy switch sits
 // in the footer row, on the end side (model 1).
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                    if (activeServer != null) {
 // The tag sits on the PHYSICAL
 // right in both languages, in the SAME row as
 // the server name: after the name in LTR,
 // before the name in RTL. A Row lays its
 // children out in layout-direction order, so
 // the tag is placed before the name for RTL
 // and after it otherwise. The name takes the
 // remaining width (ellipsised) so a long name
 // can never push the tag off the card; the tag
 // itself is ~23px tall (12sp, 3x9 padding),
 // the same height as the name line, so the
 // card size does not change. The country pill
 // below stays as it is.
                        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        Row(
                            // TalkBack reads the server name, then its
                            // status, in both languages (in RTL the tag is
                            // laid out first).
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { isTraversalGroup = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isRtl) {
                                StatusPill(displayStatus)
                            }
                            Text(
                                text = activeServer.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
 // The name MUST fill the remaining width
 // (weight(1f), fill = true): that is what
 // pushes the tag to the far right edge of
 // the row. weight(1f, fill = false) left
 // the tag glued to the name (an older build bug).
                                modifier = Modifier.weight(1f)
                            )
                            if (!isRtl) {
                                StatusPill(displayStatus)
                            }
                        }
                        // Psiphon exit IP + country only while the
                        // setting is on AND Psiphon is connected:
                        // gating on the core's enabled flag alone
                        // showed a stale exit after a drop, and
                        // gating on the setting alone would show
                        // it before Psiphon connects. While Psiphon
                        // is on but not connected, no IP row (never
                        // the Unbar server's — traffic is held, that
                        // is not the exit). No Psiphon tag beside
                        // the IP: the Psiphon row in this card says it.
                        val psiphonOn = settings.psiphonEnabled &&
                            snapshot.stats.psiphonConnected
                        val exitIp = when {
                            psiphonOn -> snapshot.stats.psiphonExitIp
                            settings.psiphonEnabled -> ""
                            else -> snapshot.connectedServerIp
                        }
                        if (isConnected && exitIp.isNotBlank()) {
 // one soft chip: the country's full
 // name in the app language, a dot, then the
 // IP muted (no monospace, no flag).
                            val country = if (psiphonOn) snapshot.stats.psiphonExitCountry
                                else snapshot.stats.serverCountry
                            val appLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) LocalConfiguration.current.locales[0] else @Suppress("DEPRECATION") LocalConfiguration.current.locale
                            val countryName = remember(country, appLocale) {
                                if (country.length == 2) {
                                    Locale("", country.uppercase())
                                        .getDisplayCountry(appLocale)
                                        .takeIf { it.isNotBlank() && !it.equals(country, ignoreCase = true) }
                                        ?: country.uppercase()
                                } else ""
                            }
                            // One TalkBack phrase: "Germany, IP address 1.2.3.4".
                            val ipSpoken = stringResource(R.string.a11y_ip_address, exitIp)
                            val chipSpoken = if (countryName.isNotEmpty()) {
                                stringResource(R.string.a11y_label_value, countryName, ipSpoken)
                            } else {
                                ipSpoken
                            }
                            Surface(
                                shape = UnbarChipShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clearAndSetSemantics { contentDescription = chipSpoken }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (countryName.isNotEmpty()) {
                                        Text(
                                            text = countryName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Text(
                                            text = "\u00B7",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }
 // IP stays left-to-right in Persian too.
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = exitIp,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }


 // Connection time lives in the stats grid below (as its
 // own card), not in the status card — the card shows only
 // the server name and its IP.
 // Kill switch hold: a steady orange line (never
 // red/green) while traffic is blocked and the service
 // retries; the last failure reason sits small under it.
 // Orange = the theme's error token (same as the latched
 // error line below; #F7853A, the logo orange, in both themes). Radius
 // Radius 10 = hero 30 - 20 card padding (nested-radius
 // rule, like the VPN/Proxy switch).
            if (killSwitchHolding && snapshot.status != TunnelStatus.CONNECTED) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    // Read out as it appears, as one phrase.
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GppBad,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.kill_switch_home_blocked),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        val reason = killSwitchReason
                        if (!reason.isNullOrBlank()) {
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
 // Latched connection error (before-release #2): the
 // raw snapshot error is cleared by the 1s poll, so
 // this latched value is shown instead — visible for at
 // least 5s, until a successful connect or a newer error.
 // (Local val: latchedError is a delegated property, so
 // Kotlin cannot smart-cast it after the null check.)
            val error = latchedError
            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    // A connection error is read out as it appears.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
 // the big Connect button is
 // gone — the card footer connects/disconnects. The footer
 // is orange on the light card in both states (an older build:
 // the connected card no longer turns blue), dark on the
 // pale-orange error card. The divider is a hairline.
 // the footer row now holds Disconnect
 // on the start side and the VPN/Proxy switch on the end side.
        val footerColor = when (snapshot.status) {
            TunnelStatus.ERROR -> MaterialTheme.colorScheme.onSurface
 // Connect/Disconnect is the card's primary action: MAIN (the
 // custom main when set), kept readable as text on the card.
            else -> brandText(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surface)
        }
        val footerDividerColor = MaterialTheme.colorScheme.surfaceVariant
        Divider(
            color = footerDividerColor,
            thickness = 1.dp,
            modifier = Modifier.padding(top = 8.dp)
        )
 // Compact middle row: the Connect action keeps its 48dp touch
 // height, so 4dp above/below is enough breathing room.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .heightIn(min = 48.dp)
                    .alpha(if (servers.isNotEmpty() || isConnected || isBusy) 1f else hcAlpha(0.4f))
                    // Connect -> Establishing… -> Disconnect is read out.
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .scaleOnPress(
                    enabled = servers.isNotEmpty() || isConnected || isBusy,
                    onClick = {
                        if (isConnected || isBusy) onDisconnectClick() else onConnectClick()
                    }
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = isBusy,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(200)) + scaleIn(initialScale = 0.9f, animationSpec = tween(200)))
                            .togetherWith(fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.9f, animationSpec = tween(200)))
                    },
                    label = "statusFooterContent"
                ) { busy ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = footerColor
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (snapshot.status == TunnelStatus.CONNECTING) {
                                    stringResource(R.string.status_connecting)
                                } else {
                                    stringResource(R.string.status_disconnecting)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = footerColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                tint = footerColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isConnected) stringResource(R.string.disconnect) else stringResource(R.string.connect),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = footerColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
 // Mode switcher the static badge is now a
 // compact segmented control in the footer row — VPN |
 // Proxy. Short labels only: the full "VPN Mode" /
 // "SOCKS Mode" strings do not fit here. Same height
 // as the old badge (labelSmall, 2.dp track + 3.dp
 // segment padding); the server name flexes. The
 // active segment is filled blue (VPN) / orange
 // (Proxy); the inactive one is plain text and is the
 // only tappable part — tapping the active segment
 // does nothing. While connected the tap also
 // reconnects in the new mode (MainViewModel
 // .switchMode); while disconnected it only stores
 // the mode for the next connect.
 // the hero stays light when connected,
 // so the VPN segment uses primary in both states
 // (before, on the blue hero, it used the lighter blue
 // while connected so it would not vanish into the card).
 // the press spring is on the whole switch,
 // track and both segments, not on the tapped label alone
 // (the inactive label has no fill, so only its text used
 // to shrink).
            val modeSwitchPress = remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .pressScale(modeSwitchPress, 0.95f)
                    .pressObserver(modeSwitchPress),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(modifier = Modifier.padding(2.dp).selectableGroup()) {
                    ModeSegment(
                        label = stringResource(R.string.mode_short_vpn),
                        active = settings.connectionMode == ConnectionMode.VPN,
                        activeColor = MaterialTheme.colorScheme.primary,
                        isConnected = isConnected,
                        onClick = { onSwitchMode(ConnectionMode.VPN) }
                    )
                    ModeSegment(
                        label = stringResource(R.string.mode_short_proxy),
                        active = settings.connectionMode == ConnectionMode.SOCKS,
                        activeColor = MaterialTheme.colorScheme.secondary,
                        isConnected = isConnected,
                        onClick = { onSwitchMode(ConnectionMode.SOCKS) }
                    )
                }
            }
        }
        if (settings.psiphonShowOnHome) {
            Divider(
                color = footerDividerColor,
                thickness = 1.dp
            )
            PsiphonHomeRow(
                enabled = settings.psiphonEnabled,
                region = settings.psiphonRegion,
                knownRegions = settings.psiphonKnownRegions,
 // Tunnel-side condition only: the row ANDs it
 // with the switch's optimistic state, so the spinner
 // follows the tap at once instead of waiting for the
 // stored value to round-trip (and stops at once on off).
                connecting = (isConnected || snapshot.status == TunnelStatus.CONNECTING) &&
                    !snapshot.stats.psiphonConnected,
                onToggleEnabled = onTogglePsiphonEnabled,
                onSetRegion = onSetPsiphonRegion
            )
        }
    }

 // Prompt if user has not configured any server yet (no default
 // server ships with Unbar). Same surface card as the rest of
 // Home; the warning is carried by the two-tone warning icon
 // (no background disc) and the filled orange action, not by a
 // brown/orange-tinted card.
 // An orange outline (no fill), like the
 // Share card's no-password warning.
    if (servers.isEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(OuterCardRadius),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            val addServerCta: @Composable () -> Unit = {
                Box(
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        contentColor = onFill(MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.scaleOnPress(onClick = onNavigateToServers)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_server_cta),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            BoxWithConstraints {
 // At narrow width / large font the CTA starved the
 // warning text into a tall thin column: stack it
 // under the text instead. Normal size unchanged.
                val stacked = maxWidth < 340.dp || LocalDensity.current.fontScale > 1.15f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = brandVectorResource(R.drawable.ic_warning),
                            contentDescription = stringResource(R.string.a11y_warning),
                            tint = Color.Unspecified,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.no_server_configured),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (!stacked) addServerCta()
                    }
                    if (stacked) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) { addServerCta() }
                    }
                }
            }
        }
    }

 // Live Stats Grid (Model B Cards)
    HomeStatsGrid(
        snapshotState = snapshotState,
        isConnected = isConnected,
        scanStatus = scanStatus,
        onScanResolvers = onScanResolvers,
        onStopScan = onStopScan,
        dailyUsageBytesFlow = dailyUsageBytesFlow
    )

 // Reserve space at the bottom so the floating capsule menu
 // never covers the last stats row.
    Spacer(modifier = Modifier.height(68.dp))
 // plus the navigation bar, which the screen now runs behind.
    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
}

}

// Psiphon on Home (Hamed 2026-12-28, model 2 compact): one
// 44dp-minimum row inside the connection card, under a divider, no
// background strip. One side «سایفون»/Psiphon + switch,
// opposite the country selector: the same soft chip + chevron
// as Settings (PsiphonCountrySelector), no coloured/orange
// frame; off = grey and disabled. While Psiphon connects,
// a small spinner takes the chevron's place, so the row never grows. Hidden completely
// when Show on Home is off in Settings. The switch is optimistic
// (flips on the tap, before the stored value round-trips) and the
// ViewModel toggles inside its mutex, so a rapid double-tap
// turns it on and back off instead of sticking on.
@Composable
private fun PsiphonHomeRow(
    enabled: Boolean,
    region: String, // "" = Auto (fastest)
    knownRegions: List<String>,
    connecting: Boolean,
    onToggleEnabled: () -> Unit,
    onSetRegion: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var optimisticEnabled by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(enabled, optimisticEnabled) {
        if (optimisticEnabled == enabled) {
            optimisticEnabled = null
        } else if (optimisticEnabled != null) {
 // The stored value never caught up (toggle
 // superseded, restore landed meanwhile): do not let the
 // optimistic state override the truth forever.
            delay(2_000L)
            optimisticEnabled = null
        }
    }
    val shownEnabled = optimisticEnabled ?: enabled
    val autoLabel = stringResource(R.string.psiphon_auto)
    val title = stringResource(R.string.psiphon_title)
    val regionLabel = if (region.isEmpty()) autoLabel else psiphonCountryName(region)
    val selectorDescription =
        stringResource(R.string.psiphon_exit_country) + ": " + regionLabel
    val selectorState = stringResource(
        if (menuOpen) R.string.state_expanded else R.string.state_collapsed
    )
 // The dropdown opens scrolled to the selected country (Auto is
 // the first row), not always at the top of a 24-country list. The
 // selected row reports its MEASURED top (rows grow with the font
 // scale, so no fixed row height is assumed); the scroll clamps
 // itself at the end of the list.
    val menuScroll = rememberScrollState()
    var selectedRowTop by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(menuOpen) {
        if (!menuOpen) selectedRowTop = null
    }
    LaunchedEffect(menuOpen, selectedRowTop) {
        val top = selectedRowTop
        if (menuOpen && top != null) {
            menuScroll.scrollTo(top)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
 // The switch beside it carries the title as its label (with its
 // on/off state); reading the title twice was noise for TalkBack.
            modifier = Modifier.clearAndSetSemantics { }
        )
 // Compact row: the switch control scales 0.95 (texts
 // never scale), its 48dp touch box centred in the row.
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 44.dp)
                .heightIn(min = 44.dp),
            contentAlignment = Alignment.Center
        ) {
            val switchSource = remember { MutableInteractionSource() }
            UnbarSwitch(
                checked = shownEnabled,
                onCheckedChange = {
                    optimisticEnabled = it
                    onToggleEnabled()
                },
                modifier = Modifier
                    .requiredSize(48.dp)
                    .graphicsLayer(scaleX = 0.95f, scaleY = 0.95f)
                    .pressScale(switchSource, 0.95f)
                    .semantics { contentDescription = title },
                interactionSource = switchSource
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Box {
            val selectorPress = remember { mutableStateOf(false) }
            PsiphonCountrySelector(
                label = regionLabel,
                enabled = shownEnabled,
                expanded = menuOpen,
                connecting = connecting && shownEnabled,
                pressState = selectorPress,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .semantics {
                        contentDescription = selectorDescription
                        stateDescription = selectorState
                    }
                    .plainClickable(
                        enabled = shownEnabled,
                        pressState = selectorPress
                    ) { menuOpen = true }
            )
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.hcOutline(isHighContrast(), MaterialTheme.shapes.extraSmall)
            ) {
                Column(
                    modifier = Modifier
                        .width(280.dp)
                        .heightIn(max = 380.dp)
                        .verticalScroll(menuScroll)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    PsiphonRegionList(
                        region = region,
                        knownRegions = knownRegions,
                        onSetRegion = {
                            menuOpen = false
                            onSetRegion(it)
                        },
                        onSelectedRowTop = { selectedRowTop = it }
                    )
                }
            }
        }
    }
}

// The stats rows in their own restartable scope: they
// read the full snapshot State here, so the once-a-second stats tick
// recomposes only these cards, not the whole Home screen. Emitted
// straight into Home's Column, so spacing and layout are unchanged.
@Composable
private fun HomeStatsGrid(
    snapshotState: State<TunnelUiSnapshot>,
    isConnected: Boolean,
    scanStatus: ResolverScanStatus,
    onScanResolvers: () -> Unit,
    onStopScan: () -> Unit,
    dailyUsageBytesFlow: StateFlow<Long>
) {
    val full = snapshotState.value
    val stats = full.stats
    val connectedSinceMs = full.connectedSinceMs
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.ArrowDownward,
            iconTint = MaterialTheme.colorScheme.primary,
            label = stringResource(R.string.speed_download),
            value = formatSpeedBps(stats.speedDownBps)
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.ArrowUpward,
            iconTint = MaterialTheme.colorScheme.secondary,
            label = stringResource(R.string.speed_upload),
            value = formatSpeedBps(stats.speedUpBps)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = brandVectorResource(R.drawable.ic_stat_speed),
            iconTint = Color.Unspecified,
            label = stringResource(R.string.latency_label),
            value = if (stats.latencyMs > 0L) "\u200E${stats.latencyMs} ms" else "—"
        )
        QualityStatCard(
            modifier = Modifier.weight(1f),
            isConnected = isConnected,
            qualityScore = stats.qualityScore
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = brandVectorResource(R.drawable.ic_stat_dns),
            iconTint = Color.Unspecified,
            label = stringResource(R.string.resolver_health_label),
 // the LIVE traffic-spreading count —
 // Soar-verified paths that are not suspended. While
 // connecting it climbs 0 → N; disconnected shows "—".
 // The old "below 16 → re-run Scan" signal is gone.
            value = if (isConnected) "${stats.healthyResolvers}" else "—"
        )
        ScanResolversCard(
            modifier = Modifier.weight(1f),
            scanStatus = scanStatus,
            onScanResolvers = onScanResolvers,
            onStopScan = onStopScan
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DailyUsageStatCard(
            modifier = Modifier.weight(1f),
            dailyUsageBytesFlow = dailyUsageBytesFlow
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = brandVectorResource(R.drawable.ic_stat_storage),
            iconTint = Color.Unspecified,
            label = stringResource(R.string.session_total_label),
            value = if (isConnected) {
                formatBytes(stats.bytesUpSession + stats.bytesDownSession)
            } else {
                "—"
            }
        )
    }

 // session totals — total bytes this session and
 // the live stream count — next to the existing IP/country/
 // latency. After an older build–an older build stall saga, "is data
 // actually flowing?" is the question every user asks; the
 // totals and stream count answer it at a glance. The totals
 // are accumulated across watchdog reconnects (TunnelManager).
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
 // Connection time replaces the monthly-usage card: how long
 // the current session has been up, isolated into its own
 // composable so the 1s timer never recomposes the rest of Home.
        ConnectionTimeStatCard(
            modifier = Modifier.weight(1f),
            isConnected = isConnected,
            connectedSinceMs = connectedSinceMs
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = brandVectorResource(R.drawable.ic_stat_swap_horiz),
            iconTint = Color.Unspecified,
            label = stringResource(R.string.streams_label),
            value = if (isConnected) {
                if (stats.maxStreams > 0) {
                    "${stats.activeStreams}/${stats.maxStreams}"
                } else {
                    "${stats.activeStreams}"
                }
            } else {
                "—"
            }
        )
    }
}

// All ten Home stat cards share ONE fixed height (an older build,
// compact Home), so every card in the grid is the same size and
// all five rows fit above the capsule menu. 74dp at default font
// size. When the system font is enlarged the height grows with
// the tallest content any card can hold, so nothing clips (the
// Redmi 15C value-digit clipping, ):
// simple card: 10+10 padding + 16sp label + 8 gap + 24sp value
// scan card: 10+10 padding + pill row (16sp + 6) + 6 gap + 18 nodes
// quality: at most the simple card
@Composable
private fun statCardHeight(): Dp {
 // 12dp top and bottom (was 10dp with the content
 // hugging the top and ~18dp empty under it); content is centred.
 // simple card: 12+12 padding + 16sp label + 8 gap + 22sp value = 70dp
 // scan card: 12+12 padding + pill row (16sp + 6) + 6 gap + 18 nodes
    val f = LocalDensity.current.fontScale
    val simple = 32f + 38f * f
    val scan = 54f + 16f * f
    return maxOf(70f, simple, scan).dp
}

@Composable
private fun DailyUsageStatCard(
    modifier: Modifier = Modifier,
    dailyUsageBytesFlow: StateFlow<Long>
) {
    val dailyUsageBytes by dailyUsageBytesFlow.collectAsStateWithLifecycle()
    StatCard(
        modifier = modifier,
        icon = brandVectorResource(R.drawable.ic_stat_data_usage),
        iconTint = Color.Unspecified,
        label = stringResource(R.string.usage_daily),
        value = formatBytes(dailyUsageBytes)
    )
}

@Composable
private fun ConnectionTimeStatCard(
    modifier: Modifier = Modifier,
    isConnected: Boolean,
    connectedSinceMs: Long?
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(isConnected, connectedSinceMs, lifecycleOwner) {
        if (!isConnected) return@LaunchedEffect
 // 1 Hz only while Home is at least STARTED: no wakeups with the
 // app in the background or this destination stopped.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    StatCard(
        modifier = modifier,
        icon = brandVectorResource(R.drawable.ic_stat_timer),
        iconTint = Color.Unspecified,
        label = stringResource(R.string.connection_time_label),
        value = if (isConnected) formatElapsed(connectedSinceMs, nowMs) else "—"
    )
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    // TalkBack reads the tile as one phrase: "Upload, 0 bytes per
    // second" (units spelled out), not "Upload", "0", "B/s".
    val spoken = stringResource(R.string.a11y_label_value, label, spokenValue(value))
    Card(
        modifier = modifier
            .height(statCardHeight())
            .hcOutline(isHighContrast(), RoundedCornerShape(StatCardRadius))
            .clearAndSetSemantics { contentDescription = spoken },
        shape = RoundedCornerShape(StatCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
 // 8dp: the value sits 4dp lower under its label.
 // the label and value are centred in the tile.
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
 // Style B: the number large and bold, its unit
 // small and grey beside it, so the eye lands on the value.
            val (number, unit) = splitStatValue(value)
 // smaller values, so a card is no taller connected
 // (number) than disconnected ("—"): 17sp, 15sp at large font scale.
            val valueSp = if (LocalDensity.current.fontScale > 1.15f) 15.sp else 17.sp
            val unitColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            Text(
                text = buildAnnotatedString {
                    append("\u200E")
                    withStyle(SpanStyle(fontSize = valueSp, fontWeight = FontWeight.Bold)) { append(number) }
                    if (unit.isNotEmpty()) {
                        withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = unitColor)) {
                            append(" $unit")
                        }
                    }
                },
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 22.sp),
                maxLines = 1
            )
        }
    }
}

// splitStatValue splits a Home stat value into its number
// and unit: "1.2 MB/s" -> ("1.2", "MB/s"), "412 ms" -> ("412", "ms"),
// "39/128" -> ("39", "/128"). A value with no unit ("01:42:07", "—", a
// count) comes back whole.
internal fun splitStatValue(raw: String): Pair<String, String> {
    val v = raw.replace("\u200E", "").trim()
    val space = v.lastIndexOf(' ')
    if (space > 0) return v.substring(0, space) to v.substring(space + 1)
    val slash = v.indexOf('/')
    if (slash > 0 && v.substring(0, slash).all { it.isDigit() }) {
        return v.substring(0, slash) to v.substring(slash)
    }
    return v to ""
}

// Connection quality card: same card shell as StatCard, but the
// value is the quality WORD (large, bold, orange) + the score
// ("92 / 100"). No progress bar — the word + score are the
// whole content. Compact inside: 12dp vertical padding, 10dp gap,
// titleMedium word (slightly smaller than a headline) — the card
// fits the shared 78dp height. Disconnected (or no live verified
// path yet): "—" like the other cards.
@Composable
private fun QualityStatCard(
    modifier: Modifier = Modifier,
    isConnected: Boolean,
    qualityScore: Int
) {
    val qualityLabel = stringResource(R.string.connection_quality_label)
    val noQuality = !isConnected || qualityScore < 0
    val litBars = if (noQuality) 0 else qualityBars(qualityScore)
    val qualityWord = stringResource(
        when (litBars) {
            5 -> R.string.a11y_quality_excellent
            4 -> R.string.a11y_quality_good
            3 -> R.string.a11y_quality_fair
            else -> R.string.a11y_quality_poor
        }
    )
    val qualitySpoken = stringResource(
        R.string.a11y_label_value,
        qualityLabel,
        if (noQuality) stringResource(R.string.a11y_no_value)
        else stringResource(R.string.a11y_quality_value, qualityWord, litBars)
    )
    val hc = isHighContrast()
    Card(
        modifier = modifier
            .height(statCardHeight())
            .hcOutline(hc, RoundedCornerShape(StatCardRadius))
            .clearAndSetSemantics { contentDescription = qualitySpoken },
        shape = RoundedCornerShape(StatCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
 // centred like StatCard; with the bars the
 // weighted spacer below takes the free space instead.
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = brandVectorResource(R.drawable.ic_stat_signal_bars),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.connection_quality_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
 // The bars sit centred in the space
 // under the title, level with the Resolvers steps. The "—"
 // placeholder stays top-aligned like every other card's dash.
            val showDash = !isConnected || qualityScore < 0
            if (showDash) {
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                Spacer(modifier = Modifier.weight(1f).heightIn(min = 6.dp))
            }
            if (showDash) {
 // Same size/line height as the "—" placeholder in
 // StatCard (20sp bold, 26sp line), so the dash is
 // identical across every Home card when disconnected.
                Text(
                    text = "—",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        lineHeight = 22.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            } else {
 // Five-segment quality bar (design 3): lit segments =
 // quality level (5 Excellent, 4 Good, 3 Fair, 2/1 Poor).
 // No word, no number — the bar alone shows the quality.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val lit = qualityBars(qualityScore)
                    repeat(5) { index ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (index < lit) MaterialTheme.colorScheme.primary // quality/success = main
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                // High contrast: unlit bars get a grey
                                // outline so they stay visible (>= 3:1).
                                .then(
                                    if (hc && index >= lit) Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(8.dp)
                                    ) else Modifier
                                )
                        )
                    }
                }
            }
            if (!showDash) Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun qualityBars(score: Int): Int = when {
    score >= 80 -> 5
    score >= 60 -> 4
    score >= 40 -> 3
    score >= 20 -> 2
    else -> 1
}

// Scan-resolvers card same card shell as
// StatCard. Top row: magnifier icon + label + the Scan pill,
// which becomes Stop while a scan runs so the scan can be
// stopped completely from Home. Below it a horizontal
// 3-stage stepper grey
// hollow ring = pending, orange ring + dot on a soft halo =
// active, orange filled circle with a white check = done; the
// lines between them fill orange as the scan moves on.
// NO text under the bar — just the button and the stepper.
// Compact inside to fit the shared 78dp height.
internal enum class ScanStepState { PENDING, ACTIVE, DONE }

@Composable
private fun ScanResolversCard(
    modifier: Modifier = Modifier,
    scanStatus: ResolverScanStatus,
    onScanResolvers: () -> Unit,
    onStopScan: () -> Unit
) {
    val running = scanStatus.scanRunning
 // Stage states mirror the Settings stepper stage 1
 // is DONE as soon as tested reaches total, stage 2 is ACTIVE
 // while stage 1 is done and the scan still runs, stages 2 and
 // 3 are DONE once the scan completes. All PENDING before any
 // scan.
    val scanCompleted = !running && (
        scanStatus.testedResolvers > 0 ||
            scanStatus.respondingResolvers > 0 ||
            scanStatus.verifiedCount > 0 ||
            scanStatus.scanVerifiedCount > 0
        )
    val stage1Done = scanCompleted ||
        (scanStatus.totalResolvers > 0 && scanStatus.testedResolvers >= scanStatus.totalResolvers)
    val stage1State = when {
        stage1Done -> ScanStepState.DONE
        running -> ScanStepState.ACTIVE
        else -> ScanStepState.PENDING
    }
    val stage2State = when {
        scanCompleted -> ScanStepState.DONE
        stage1Done && running -> ScanStepState.ACTIVE
        else -> ScanStepState.PENDING
    }
    val stage3State = if (scanCompleted) ScanStepState.DONE else ScanStepState.PENDING
 // The first line fills
 // with stage 1's real progress (tested / total); the second
 // shows a moving segment while stage 2 runs (it has no total)
 // and fills once the scan completes.
    val connector1Target = when {
        stage1Done -> 1f
        running && scanStatus.totalResolvers > 0 ->
            (scanStatus.testedResolvers.toFloat() / scanStatus.totalResolvers).coerceIn(0f, 1f)
        else -> 0f
    }
    val connector1Fill by animateFloatAsState(
        targetValue = connector1Target,
        animationSpec = tween(300),
        label = "scanConnector1"
    )
    val scanStepSpoken = scanStageSpoken(stage1State, stage2State, stage3State)
    val scanProgressLabel = stringResource(R.string.a11y_scan_progress)
    Card(
        modifier = modifier
            .height(statCardHeight())
            .hcOutline(isHighContrast(), RoundedCornerShape(StatCardRadius)),
        shape = RoundedCornerShape(StatCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val scanPill: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.scaleOnPress(
                        onClick = if (running) onStopScan else onScanResolvers
                    )
                ) {
                    // Scan -> Stop changes only the word: same colour,
                    // shape and size. Both labels are laid out, the
                    // inactive one invisible, so the pill keeps the
                    // wider label's width in both states.
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        listOf(R.string.test_resolvers_button, R.string.stop_scan).forEach { label ->
                            val current = (label == R.string.stop_scan) == running
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = onFill(MaterialTheme.colorScheme.primary),
                                maxLines = 1,
                                softWrap = false,
                                modifier = if (current) {
                                    Modifier
                                } else {
                                    Modifier.alpha(0f).clearAndSetSemantics {}
                                }
                            )
                        }
                    }
                }
            }
 // At large font / on a narrow phone the label and pill
 // no longer share one line ("Resolvers" broke mid-word
 // in the 1.3 render): stack the pill under the label
 // instead of squeezing either. Normal size unchanged.

 // Do NOT use BoxWithConstraints here: this card sits in
 // an IntrinsicSize.Max stats row, and Compose throws
 // IllegalStateException when an intrinsic measurement
 // reaches a SubcomposeLayout (the an older build startup crash:
 // splash, then exit before Home). Derive the same card
 // inner width from the window instead: Home has 16dp
 // padding on each side, the row gap is 12dp, this card
 // is half the remaining width, and its own horizontal
 // padding is 14dp on each side.
            val cardInnerWidth =
                ((LocalConfiguration.current.screenWidthDp - 32 - 12) / 2f - 28).dp
 // The pill stays on the title row even at
 // enlarged font; the label ellipsizes instead. Stack only
 // on a truly narrow card.
            val stacked = cardInnerWidth < 120.dp
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = brandVectorResource(R.drawable.ic_stat_magnifier_check),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_resolvers_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!stacked) scanPill()
                }
                if (stacked) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        scanPill()
                    }
                }
            }
 // The step row sits in the space
 // left under the title row instead of hugging it.
 // a little lower than centred: 3/4 of the free
 // space above the row, 1/4 below.
            Spacer(modifier = Modifier.weight(1.5f).heightIn(min = 6.dp))
            Row(
                // TalkBack: "Scan progress, Step 1 of 3: testing
                // resolvers"; a new stage is
                // read out as it starts.
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {
                        contentDescription = scanProgressLabel
                        stateDescription = scanStepSpoken
                        liveRegion = LiveRegionMode.Polite
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScanStepNode(stage1State)
                ScanStepConnector(
                    modifier = Modifier.weight(1f),
                    fill = connector1Fill,
                    indeterminate = false
                )
                ScanStepNode(stage2State)
                ScanStepConnector(
                    modifier = Modifier.weight(1f),
                    fill = if (stage3State == ScanStepState.DONE) 1f else 0f,
                    indeterminate = stage2State == ScanStepState.ACTIVE
                )
                ScanStepNode(stage3State)
            }
            Spacer(modifier = Modifier.weight(0.5f))
        }
    }
}

// Step nodes: pending = hollow grey
// ring, active = orange ring with an orange centre dot on a soft
// orange halo, done = filled orange with a white check.
@Composable
internal fun ScanStepNode(state: ScanStepState) {
 // Scan progress follows the scan action: MAIN.
    val stepColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier.size(18.dp),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            ScanStepState.DONE -> Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(stepColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = onFill(stepColor),
                    modifier = Modifier.size(10.dp)
                )
            }
            ScanStepState.ACTIVE -> Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(stepColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(2.5.dp, stepColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(stepColor)
                    )
                }
            }
            ScanStepState.PENDING -> Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        2.dp,
                        // High contrast: a visible grey ring (>= 3:1).
                        if (isHighContrast()) MaterialTheme.colorScheme.outlineVariant
                        else MaterialTheme.colorScheme.surfaceVariant,
                        CircleShape
                    )
            )
        }
    }
}

// The line between two nodes: a grey
// track with a main-colour (logo blue) fill from the start side
// (mirrored in RTL), or, while the step has no measurable progress,
// a main-colour segment sliding along it. Drawn with drawBehind, not
// BoxWithConstraints: this card sits in an IntrinsicSize.Max row
// (see the an older build crash note above).
@Composable
internal fun ScanStepConnector(
    modifier: Modifier,
    fill: Float,
    indeterminate: Boolean
) {
    val track = if (isHighContrast()) MaterialTheme.colorScheme.outlineVariant
        else MaterialTheme.colorScheme.surfaceVariant
    val fillColor = MaterialTheme.colorScheme.primary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide = if (indeterminate) {
        val transition = rememberInfiniteTransition(label = "scanConnectorSlide")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "scanConnectorSlideValue"
        ).value
    } else 0f
    Box(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .height(3.dp)
            .drawBehind {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = track, cornerRadius = r)
                val w = size.width
                fun seg(from: Float, to: Float, color: Color) {
                    val a = from.coerceIn(0f, w)
                    val b = to.coerceIn(0f, w)
                    if (b <= a) return
                    val left = if (rtl) w - b else a
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, 0f),
                        size = Size(b - a, size.height),
                        cornerRadius = r
                    )
                }
                if (fill > 0f) seg(0f, w * fill, fillColor)
                if (indeterminate) {
                    val len = w * 0.35f
                    val start = -len + (w + len) * slide
                    // Exact main colour (was 45% alpha: a washed-out blue).
                    seg(start, start + len, fillColor)
                }
            }
    )
}

// one half of the status-card mode switcher. The active
// segment is filled with the mode color (blue for VPN, orange for
// Proxy) and is not clickable; the inactive segment is plain text
// and is the tap target. Inactive text is dimmed when connected
// (white 70% on the translucent track) so the two states read
// apart at a glance.
// The fill is a composition-observed animated colour
// (same pattern as UnbarSwitch's track): it always follows `active`
// and can never go stale across the mode toggle. The chain is
// structurally stable — the press handling is applied
// unconditionally with enabled = !active. Before, the chain ended
// with .then(if (active) Modifier else Modifier.scaleOnPress(...)),
// which inserted/removed a composed modifier node exactly when the
// fill had to change; the broken an older build shot (Proxy active per its
// white text, zero orange pixels in the pill) is that toggle going
// stale — the text, a direct argument, updated in the same
// composition while the background node did not. The target shots
// prove the fill mechanism itself works, so the order is KEPT:
// first-listed is outermost, so clip (first) rounds the fill,
// background fills the whole segment incl. the padding (the padding
// is inside it), and scaleOnPress covers padding + text, so the
// whole segment incl. its rim is tappable. The active text is dark
// navy on the light-blue fill (white on it is ~2.75:1) and white on
// the brand-blue and orange fills.
@Composable
private fun ModeSegment(
    label: String,
    active: Boolean,
    activeColor: Color,
    isConnected: Boolean,
    onClick: () -> Unit
) {
 // Animate the fill's strength, not the colour, so a
 // light/dark switch (primary changes) repaints on the same frame.
    val fillAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(200),
        label = "modeSegmentFill"
    )
    val fillColor = activeColor.copy(alpha = activeColor.alpha * fillAlpha)
 // The segments are small (~100dp wide), so
 // the standard 0.95 press scale is invisible on a quick tap
 // (~2px at partial spring travel, masked by the instant mode
 // flip on release). Small elements use 0.85 — the same reason
 // chevrons and icon-only buttons use 0.85.
 // scaleOnPress MUST be outermost (first):
 // its graphicsLayer scales only what sits inside it, and
 // with background listed before it the fill stayed full-size
 // while only the text shrank — the pill never scaled as a
 // unit. Now clip + fill + text are all inside the scale, so
 // the whole button shrinks together. The padding is still
 // inside the clickable, so the rim stays tappable.
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
 // the switch around it springs on press,
 // so the segment itself is a plain tap target.
            .semantics { selected = active }
            .selectable(
                selected = active,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .background(fillColor)
            .size(width = 48.dp, height = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (active) {
                onFill(activeColor)
            } else {
 // the inactive label is dark in every
 // state; white-70% on the light track was unreadable
 // while connected.
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

// Status tag, v4 shaped like the
// mode-switch key below — a rounded rect (8dp corners), NOT a fully
// round pill — and solid brand colours with white/black text (0.179 split), the same in
// both themes (like the Proxy segment), so the tag never changes
// shape or colour when the state changes, only its label:
// Protected bg main #1A5BAA / text white (L~0.106).
// Attention bg accent #F7853A / text black (L~0.37).
// Grey light bg #E9F0F8 (= surfaceContainerHigh) / text #5B6B82
// (= onSurfaceVariant); dark bg #202B3A / text #8FA0B6.
// ~23px tall (12sp, 3x9 padding), same row as the server name.
// Only brand blue/orange + greys, never red/green.
@Composable
private fun StatusPill(displayStatus: DisplayStatus) {
    val (bgColor, textColor) = when (displayStatus.tone) {
 // Theme tokens: the tag is the theme's main/accent (custom
 // colours included), white/black text by onFill — the same
 // treatment as the mode-switch segments.
        DisplayStatusTone.BLUE -> MaterialTheme.colorScheme.primary to
            onFill(MaterialTheme.colorScheme.primary)
        // High contrast: "attention" stays a logo-orange fill with black
        // text (8.4:1); the accent role itself is black in that theme.
        DisplayStatusTone.ORANGE -> if (isHighContrast()) {
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.secondary to onFill(MaterialTheme.colorScheme.secondary)
        }
        DisplayStatusTone.GREY -> MaterialTheme.colorScheme.surfaceContainerHigh to
            MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        // Read after the server name (in RTL too); a status change
        // (Connecting… -> Protected) is read out.
        modifier = Modifier.semantics {
            traversalIndex = 1f
            liveRegion = LiveRegionMode.Polite
        }
    ) {
        Text(
            text = stringResource(displayStatus.stringRes()),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

// The scan stepper as one spoken stage (TalkBack only).
@Composable
internal fun scanStageSpoken(
    stage1: ScanStepState,
    stage2: ScanStepState,
    stage3: ScanStepState
): String = stringResource(
    when {
        stage3 == ScanStepState.DONE -> R.string.a11y_scan_done
        stage2 == ScanStepState.ACTIVE -> R.string.a11y_scan_verifying
        stage1 == ScanStepState.ACTIVE -> R.string.a11y_scan_testing
        stage1 == ScanStepState.DONE -> R.string.a11y_scan_verifying
        else -> R.string.a11y_scan_idle
    }
)
