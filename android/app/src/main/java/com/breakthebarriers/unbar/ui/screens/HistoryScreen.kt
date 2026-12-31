package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.components.spokenValue
import com.breakthebarriers.unbar.ui.theme.isHighContrast
import com.breakthebarriers.unbar.ui.theme.hcOutline
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.text.format.DateFormat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.db.SessionEntity
import com.breakthebarriers.unbar.ui.components.BackIconButton
import com.breakthebarriers.unbar.ui.components.formatBytes
import com.breakthebarriers.unbar.ui.components.formatElapsed
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// connection history — the last ~30 sessions, kept
// locally. Each row shows when it ran, which server it used, how
// long it lasted and how much data it moved, so a slow or stalled
// server is visible the next day. The monthly total above the list
// closes the B4 gap: monthly usage was computed but never shown.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    sessions: List<SessionEntity>,
    monthlyUsageBytes: Long,
    onBack: () -> Unit
) {
 // Month names and digits follow the app language
 // (Persian in fa) instead of always English.
    val dateFmt = remember {
        val loc = Locale.getDefault()
        SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, "MMMd HHmm"), loc)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    BackIconButton(onBack)
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
 // Monthly total (B4): the usage already recorded in
 // usage_daily, summed for this month.
            // "Monthly usage, 1.2 gigabytes" as one phrase.
            val monthlySpoken = stringResource(
                R.string.a11y_label_value,
                stringResource(R.string.usage_monthly),
                spokenValue(formatBytes(monthlyUsageBytes))
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius))
                    .clearAndSetSemantics { contentDescription = monthlySpoken },
                shape = RoundedCornerShape(OuterCardRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DataUsage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.usage_monthly),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = formatBytes(monthlyUsageBytes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (sessions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        // One phrase per session: server, date, zone,
                        // duration and data in words.
                        val durationSpoken = spokenValue(
                            formatElapsed(session.startedAtMs, session.startedAtMs + session.durationMs)
                        )
                        val bytesSpoken = spokenValue(formatBytes(session.bytesUp + session.bytesDown))
                        val sessionSpoken = listOf(
                            session.serverName,
                            dateFmt.format(Date(session.startedAtMs)),
                            session.serverZone,
                            durationSpoken,
                            bytesSpoken
                        ).filter { it.isNotBlank() }.joinToString(", ")
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItemPlacement(tween(250))
                                .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius))
                                .clearAndSetSemantics { contentDescription = sessionSpoken },
                            shape = RoundedCornerShape(OuterCardRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = session.serverName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = dateFmt.format(Date(session.startedAtMs)),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = session.serverZone,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        text = formatElapsed(
                                            session.startedAtMs,
                                            session.startedAtMs + session.durationMs
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = formatBytes(session.bytesUp + session.bytesDown),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }
}
