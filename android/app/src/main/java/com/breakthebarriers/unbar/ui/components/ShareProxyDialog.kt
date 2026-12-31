package com.breakthebarriers.unbar.ui.components

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.config.ConfigShareCodec
import com.breakthebarriers.unbar.data.tunnel.ShareManager
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape

/**
 * Connect another device to the shared proxy: a QR code for
 * Telegram (its own proxy link), one for SOCKS5 apps (socks5:// URI,
 * which v2rayNG, NekoBox and Shadowrocket import), and the plain
 * settings to type by hand (system Wi-Fi proxy, browsers).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareProxyDialog(
    state: ShareManager.State,
    address: ShareManager.Address,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val announce = rememberAnnouncer()
    val copiedText = stringResource(R.string.copied)
    var tab by remember { mutableStateOf(0) }
    val ip = address.ip
    val content = when (tab) {
        0 -> ShareManager.telegramLink(state, ip)
        1 -> ShareManager.socksUri(state, ip)
        else -> null
    }
    val qrBitmap = remember(content) {
        content?.let { runCatching { ConfigShareCodec.generateQrBitmap(it, 560) }.getOrNull() }
    }
    var copied by remember(content) { mutableStateOf(false) }
    val copySource = remember { MutableInteractionSource() }
    val closeSource = remember { MutableInteractionSource() }

    AnimatedDialog(onDismiss = onDismiss) { dismiss ->
        UnbarAlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.share_qr_title)) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UnbarFilterChip(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            label = { Text(stringResource(R.string.share_qr_telegram), maxLines = 1, softWrap = false) }
                        )
                        UnbarFilterChip(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            label = { Text(stringResource(R.string.share_qr_socks), maxLines = 1, softWrap = false) }
                        )
                        UnbarFilterChip(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            label = { Text(stringResource(R.string.share_qr_manual), maxLines = 1, softWrap = false) }
                        )
                    }
                    if (content != null && qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(InnerPanelRadius))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.share_qr_title),
                                modifier = Modifier.size(190.dp)
                            )
                        }
                        Text(
                            text = content,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ManualLine(stringResource(R.string.share_manual_type), "SOCKS5 / HTTP")
                            ManualLine(stringResource(R.string.share_manual_server), ip)
                            ManualLine(stringResource(R.string.share_port), state.port.toString())
                            if (state.requireAuth) {
                                ManualLine(stringResource(R.string.share_username), state.username)
                                ManualLine(stringResource(R.string.share_password), state.password)
                            }
                            Text(
                                text = stringResource(R.string.share_manual_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (content != null) {
                    Button(
                        shape = UnbarButtonShape,
                        colors = primaryButtonColors(),
                        onClick = {
                            clipboard.setText(AnnotatedString(content))
                            copied = true
                            announceCopiedIfNeeded(announce, copiedText)
                        },
                        interactionSource = copySource,
                        modifier = Modifier.pressScale(copySource, 0.95f)
                    ) {
                        val copyLabel = stringResource(R.string.copy)
                        val copiedLabel = stringResource(R.string.copied)
                        Text(
                            if (copied) "✓ $copyLabel" else copyLabel,
                            // TalkBack: "Copy" (+ "Copied" once done), never the tick glyph.
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = copyLabel
                                if (copied) stateDescription = copiedLabel
                            }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = dismiss,
                    colors = neutralTextButtonColors(),
                    interactionSource = closeSource,
                    modifier = Modifier.pressScale(closeSource, 0.95f)
                ) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun ManualLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            "\u2066$value\u2069",
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f)
        )
    }
}
