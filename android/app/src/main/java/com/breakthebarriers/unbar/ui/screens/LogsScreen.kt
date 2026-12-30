package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.components.rememberAnnouncer
import com.breakthebarriers.unbar.ui.components.announceCopiedIfNeeded
import com.breakthebarriers.unbar.ui.theme.isHighContrast
import com.breakthebarriers.unbar.ui.theme.hcOutline
import androidx.compose.ui.semantics.heading
import com.breakthebarriers.unbar.ui.theme.brandText
import android.content.Intent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.logs.LogStore
import com.breakthebarriers.unbar.model.LogEntry
import com.breakthebarriers.unbar.model.LogLevel
import com.breakthebarriers.unbar.ui.components.BackIconButton
import com.breakthebarriers.unbar.ui.components.UnbarSwitch
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LogsScreen(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onExportText: () -> String,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val announce = rememberAnnouncer()
    val copiedText = stringResource(R.string.copied)
    val context = LocalContext.current
    val shareSource = remember { MutableInteractionSource() }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    var showDetails by remember { mutableStateOf(false) }
    val copySource = remember { MutableInteractionSource() }
    val clearSource = remember { MutableInteractionSource() }
    val detailsSource = remember { MutableInteractionSource() }
 // Display-time filter only: the periodic 20s path/stream lines
 // (tags "SoarPath" and "Streams") are hidden by default so they
 // cannot flood the buffer view. Copy/export still uses the full
 // buffer via onExportText() (LogStore.formatForExport).
    val displayedLogs = remember(logs, showDetails) {
        if (showDetails) logs
 // plus the merged "Stats" and "SoarStream" lines.
        else logs.filter { it.tag !in setOf("SoarPath", "Streams", "Stats", "SoarStream") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${stringResource(R.string.view_logs)} (${logs.size}/${LogStore.MAX_ENTRIES})", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    BackIconButton(onBack)
                },
                actions = {
 // Share the full log as text (same content as
 // Copy), so it can go straight to Telegram or mail.
                    IconButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Unbar logs")
                                putExtra(Intent.EXTRA_TEXT, onExportText())
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, null)) }
                        },
                        enabled = logs.isNotEmpty(),
                        interactionSource = shareSource,
                        modifier = Modifier.pressScale(shareSource, 0.85f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_logs), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(onExportText()))
                            announceCopiedIfNeeded(announce, copiedText)
                        },
                        interactionSource = copySource,
                        modifier = Modifier.pressScale(copySource, 0.85f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = onClear,
                        interactionSource = clearSource,
                        modifier = Modifier.pressScale(clearSource, 0.85f)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.clear), tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (logs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics(mergeDescendants = true) {}
                        .toggleable(
                            value = showDetails,
                            onValueChange = { showDetails = it },
                            role = Role.Switch,
                            interactionSource = detailsSource,
                            indication = null
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.logs_show_details),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
 // Switch model 2 blue (see
 // UnbarSwitch): ON = brand blue, OFF =
 // neutral grey by design.
                    UnbarSwitch(
                        checked = showDetails,
                        onCheckedChange = null,
                        modifier = Modifier.pressScale(detailsSource, 0.95f),
                        interactionSource = detailsSource,
                        interactive = false
                    )
                }
            }
            if (logs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.logs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayedLogs.asReversed(), key = { it.id }) { entry ->
                        val levelColor = when (entry.level) {
                        LogLevel.ERROR -> MaterialTheme.colorScheme.error
                        LogLevel.WARN -> MaterialTheme.colorScheme.secondary
                        LogLevel.INFO -> brandText(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surface)
                    }
                    Card(
                        // One TalkBack stop per log entry.
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement(tween(250))
                            .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius))
                            .semantics(mergeDescendants = true) {},
                        shape = RoundedCornerShape(OuterCardRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = timeFmt.format(Date(entry.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = entry.level.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = levelColor
                                )
                                Text(
                                    text = entry.tag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
