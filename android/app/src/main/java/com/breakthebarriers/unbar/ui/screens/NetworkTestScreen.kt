package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.theme.isHighContrast
import com.breakthebarriers.unbar.ui.theme.hcOutline
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import com.breakthebarriers.unbar.ui.theme.brandText
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.datastore.NetworkSettingsStore
import com.breakthebarriers.unbar.data.datastore.normalizeMaxAnswer
import com.breakthebarriers.unbar.model.NetTestResult
import com.breakthebarriers.unbar.model.NetTestRow
import com.breakthebarriers.unbar.ui.components.BackIconButton
import com.breakthebarriers.unbar.ui.components.CompactFilledButton
import com.breakthebarriers.unbar.ui.components.CompactOutlinedButton
import com.breakthebarriers.unbar.ui.components.CompactTextButton
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius

/**
 * Network test: what gets through on the network the phone is on
 * (plain DNS, DNS reaching the server, a real tunnel handshake), with a
 * suggestion the user can save for this network only. Read-only until
 * the user taps "Use for this network". Colours (theme tokens, custom
 * colours included): main for good news and actions, the theme's error
 * (derived from the accent) for problems.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkTestScreen(
    result: NetTestResult?,
    savedForThisNetwork: NetworkSettingsStore.Entry?,
    onStart: () -> Boolean,
    onStop: () -> Unit,
    onUseForThisNetwork: (tcpOn: Boolean, maxAnswer: Int) -> Boolean,
    onForget: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var notStarted by remember { mutableStateOf(false) }
    var noNetwork by remember { mutableStateOf(false) }
    val running = result?.running == true
    val blue = brandText(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surface)
    val orange = MaterialTheme.colorScheme.error

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.network_test), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    BackIconButton(onBack)
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)
        ) {
            item(key = "intro") {
                NtCard {
                    Text(
                        text = stringResource(R.string.network_test_intro),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (running) {
                            CompactOutlinedButton(
                                text = stringResource(R.string.network_test_stop),
                                onClick = onStop
                            )
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        } else {
                            CompactFilledButton(
                                text = stringResource(R.string.network_test_start),
                                onClick = { notStarted = !onStart() }
                            )
                        }
                    }
                    if (running) {
                        val stage = when (result?.stage) {
                            1 -> R.string.network_test_stage_1
                            2 -> R.string.network_test_stage_2
                            else -> R.string.network_test_stage_3
                        }
                        // Each stage is read out as the test moves on.
                        Text(
                            stringResource(stage),
                            style = MaterialTheme.typography.bodySmall,
                            color = blue,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                    if (notStarted && !running) {
                        Text(stringResource(R.string.network_test_not_started), style = MaterialTheme.typography.bodySmall, color = orange)
                    }
                }
            }

            if (result != null && !running && result.stage > 0) {
                val s = result.summary
                item(key = "verdict") {
                    NtCard {
                        val (verdictRes, good) = when (s.verdict) {
                            "ok" -> R.string.network_test_verdict_ok to true
                            "tcp_only" -> R.string.network_test_verdict_tcp_only to true
                            "zone_blocked" -> R.string.network_test_verdict_zone_blocked to false
                            "dns_blocked" -> R.string.network_test_verdict_dns_blocked to false
                            else -> R.string.network_test_verdict_no_server to false
                        }
                        // The verdict is a heading and is read out when the
                        // test finishes.
                        Text(
                            text = stringResource(verdictRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (good) blue else orange,
                            modifier = Modifier.semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            }
                        )
                        Text(
                            text = stringResource(R.string.network_test_counts, s.tested, s.plainWorks, s.zoneReach, s.verified),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (s.poisoned > 0) {
                            Text(
                                text = stringResource(R.string.network_test_poisoned, s.poisoned, s.tested),
                                style = MaterialTheme.typography.bodySmall,
                                color = orange
                            )
                        }
                        Text(
                            text = stringResource(
                                when (s.directTcpState) {
                                    "works" -> R.string.network_test_direct_ok
                                    "unknown" -> R.string.network_test_direct_unknown
                                    // "blocked", and results from before directTcpState existed.
                                    else -> if (s.directTcp) R.string.network_test_direct_ok else R.string.network_test_direct_blocked
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = when (s.directTcpState) {
                                "works" -> blue
                                "unknown" -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> if (s.directTcp) blue else orange
                            }
                        )
                        if (s.onlyAaaa) {
                            Text(stringResource(R.string.network_test_only_aaaa), style = MaterialTheme.typography.bodySmall)
                        }
                        if (result.canceled) {
                            Text(stringResource(R.string.network_test_canceled), style = MaterialTheme.typography.bodySmall, color = orange)
                        }
                        if (s.hasRec) {
 // The app's TCP switch offers auto/on; "only" is shown and saved as on.
                            val tcpOn = s.recTcpMode == "on" || s.recTcpMode == "only"
 // Same normalization as every other stored
 // size, so what is shown, compared and
 // saved is the canonical value (legacy
 // 768/1024 -> 752/992, invalid -> Auto).
                            val recMaxAnswer = normalizeMaxAnswer(s.recMaxAnswer)
                            val tcpLabel = stringResource(if (tcpOn) R.string.network_test_tcp_on else R.string.network_test_tcp_auto)
                            val sizeLabel = if (recMaxAnswer == 0) stringResource(R.string.network_test_size_auto) else localizedNumber(recMaxAnswer)
                            Text(
                                text = stringResource(R.string.network_test_suggest, tcpLabel, sizeLabel),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            val alreadySaved = savedForThisNetwork?.let { it.tcpOn == tcpOn && it.maxAnswer == recMaxAnswer } == true
                            if (!alreadySaved) {
                                CompactFilledButton(
                                    text = stringResource(R.string.network_test_use),
                                    onClick = { noNetwork = !onUseForThisNetwork(tcpOn, recMaxAnswer) }
                                )
                            }
                            if (noNetwork) {
                                Text(stringResource(R.string.network_test_no_network), style = MaterialTheme.typography.bodySmall, color = orange)
                            }
                        }
                        CompactOutlinedButton(
                            text = stringResource(R.string.network_test_share),
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, result.report)
                                }
                                runCatching { context.startActivity(Intent.createChooser(send, null)) }
                            }
                        )
                        Text(
                            text = stringResource(R.string.network_test_report_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (savedForThisNetwork != null) {
                item(key = "saved") {
                    NtCard {
                        val e = savedForThisNetwork
                        val tcpLabel = stringResource(if (e.tcpOn) R.string.network_test_tcp_on else R.string.network_test_tcp_auto)
                        val sizeLabel = if (e.maxAnswer == 0) stringResource(R.string.network_test_size_auto) else localizedNumber(e.maxAnswer)
                        Text(stringResource(R.string.network_test_saved, tcpLabel, sizeLabel), style = MaterialTheme.typography.bodyMedium)
                        CompactTextButton(
                            text = stringResource(R.string.network_test_forget),
                            onClick = onForget,
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (result != null && result.rows.isNotEmpty()) {
                items(result.rows, key = { "row:" + it.resolver }) { row ->
                    NtRow(row, result.noServer)
                }
            }
            item(key = "bottom") { Column(modifier = Modifier.padding(bottom = 16.dp)) {} }
        }
    }
}

@Composable
private fun NtCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius)),
        shape = RoundedCornerShape(OuterCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

// One resolver: the address (always LTR), then plain DNS, reach to the
// server and the tunnel, each in the app's language. The card follows the
// app's direction, so in Persian it reads right to left like the rest.
@Composable
private fun NtRow(row: NetTestRow, noServer: Boolean) {
    val blue = brandText(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surface)
    val orange = MaterialTheme.colorScheme.error
    Card(
        // One TalkBack stop per resolver row.
        modifier = Modifier
            .fillMaxWidth()
            .hcOutline(isHighContrast(), RoundedCornerShape(InnerPanelRadius), 1.dp)
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(InnerPanelRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = row.resolver,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                }
                }
                if (row.system) {
                    Text(
                        text = "  " + stringResource(R.string.network_test_network_dns),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = stringResource(R.string.network_test_row_plain, ntStatus(row.plainUdp), ntStatus(row.plainTcp)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!noServer) {
                Text(
                    text = stringResource(R.string.network_test_row_server, ntStatus(row.zoneUdp), ntStatus(row.zoneTcp)) +
                        if (row.zoneAaaa.isNotEmpty()) stringResource(R.string.network_test_row_aaaa, ntStatus(row.zoneAaaa)) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (row.verified) {
                        stringResource(
                            R.string.network_test_row_tunnel,
                            row.transport.uppercase(),
                            row.recordType,
                            row.answerLimit,
                            row.tunnelRttMs
                        )
                    } else {
                        stringResource(R.string.network_test_row_tunnel_none)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.verified) blue else orange
                )
            }
        }
    }
}

// The core's per-query result codes, in the user's language.
@Composable
private fun ntStatus(code: String): String = when (code) {
    "ok" -> stringResource(R.string.network_test_st_ok)
    "timeout" -> stringResource(R.string.network_test_st_timeout)
    "refused" -> stringResource(R.string.network_test_st_refused)
    "servfail" -> stringResource(R.string.network_test_st_servfail)
    "" -> stringResource(R.string.network_test_st_none)
    else -> stringResource(R.string.network_test_st_error)
}
