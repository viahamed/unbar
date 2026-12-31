package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.components.rememberAnnouncer
import com.breakthebarriers.unbar.ui.components.announceCopiedIfNeeded
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.datastore.ShareCredentials
import com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge
import com.breakthebarriers.unbar.data.tunnel.ShareManager
import com.breakthebarriers.unbar.ui.components.CompactOutlinedButton
import com.breakthebarriers.unbar.ui.components.ShareProxyDialog
import com.breakthebarriers.unbar.ui.components.WarningBox
import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.theme.UnbarChipShape
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

@Composable
internal fun ShareSection(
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
    val announce = rememberAnnouncer()
    val copiedText = stringResource(R.string.copied)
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
 // Tidier card: status, address and
 // QR in one bordered box; Port as a compact box on its own
 // row (like the SOCKS port); the password switch without
 // its subtitle (the warning says it); a short warning in a
 // light orange box.
            val dotColor = when {
                error != null -> MaterialTheme.colorScheme.error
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
                        color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        // Share status changes (waiting, running, error)
                        // are read out.
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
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
                                onClick = { qrFor = a },
                                contentColor = MaterialTheme.colorScheme.primary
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
                    label = stringResource(R.string.share_port),
                    onFocusChanged = { portFocused = it }
                )
            }
 // The password may be turned off, for a hotspot
 // or Wi-Fi the user trusts: Android's and iOS's own Wi-Fi
 // proxy settings have no password field, so a protected share
 // can never work through the system proxy.
            SwitchRow(
                label = stringResource(R.string.share_require_auth),
                checked = state.requireAuth,
                onCheckedChange = onSetRequireAuth
            )
            if (!state.requireAuth) {
 // The app's warning style.
                WarningBox(
                    title = stringResource(R.string.share_no_auth_warning_title),
                    text = stringResource(R.string.share_no_auth_warning)
                )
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
 // Same copy affordance as an older build remembered-resolver
 // rows: ContentCopy icon, blue once copied.
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .plainClickable {
                                    clipboard.setText(AnnotatedString(passText))
                                    passCopied = true
                                    announceCopiedIfNeeded(announce, copiedText)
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

internal fun shareKindLabel(kind: ShareManager.Kind): Int = when (kind) {
    ShareManager.Kind.HOTSPOT -> R.string.share_kind_hotspot
    ShareManager.Kind.WIFI -> R.string.share_kind_wifi
    ShareManager.Kind.USB -> R.string.share_kind_usb
    ShareManager.Kind.BLUETOOTH -> R.string.share_kind_bluetooth
    ShareManager.Kind.ETHERNET -> R.string.share_kind_ethernet
    ShareManager.Kind.OTHER -> R.string.share_kind_other
}

// Short localized reason for a geo download failure, from the
// core's error code; the raw text is only in the log.
internal fun geoErrorRes(code: String): Int = when (code) {
    "timeout" -> R.string.geo_error_timeout
    "no_network" -> R.string.geo_error_no_network
    "blocked" -> R.string.geo_error_blocked
    "bad_file" -> R.string.geo_error_bad_file
    "storage" -> R.string.geo_error_storage
    else -> R.string.geo_error_unknown
}

// Geo lists are downloaded, not bundled: the app starts with
// only the .ir rule, fetches the lists once after the first connect,
// then only when the user taps Update. Polls the core every second
// while an update runs, every 5 s otherwise.
@Composable
internal fun GeoFilesRow(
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
                DateFormat.getDateInstance(DateFormat.MEDIUM)
                    .format(Date(i.updatedAtMs))
            )
        )
        else -> listOf(stringResource(R.string.geo_files_none))
    }
 // The button sits to the right of the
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // "Updating…" -> version/date is read out.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            if (i != null && !i.updating && i.error.isNotEmpty()) {
                WarningBox(
                    text = stringResource(R.string.geo_files_failed, stringResource(geoErrorRes(i.errorCode)))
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
