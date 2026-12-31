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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.config.ConfigShareCodec
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class) // FilterChip on older Material3
@Composable
fun ExportConfigDialog(
    serverName: String,
    exportUri: String,
 // the server's subscription link, when it came from
 // one. The dialog then has two modes: the config itself, or the
 // subscription link as a QR, so another phone can add the whole
 // subscription by scanning instead of typing the link.
    subscriptionUrl: String? = null,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val announce = rememberAnnouncer()
    val copiedText = stringResource(R.string.copied)
    var showSubscription by remember { mutableStateOf(false) }
    val shownText = if (showSubscription && subscriptionUrl != null) subscriptionUrl else exportUri
    val qrBitmap = remember(shownText) {
        runCatching { ConfigShareCodec.generateQrBitmap(shownText, 560) }.getOrNull()
    }
    var copied by remember(shownText) { mutableStateOf(false) }
    val copySource = remember { MutableInteractionSource() }
    val closeSource = remember { MutableInteractionSource() }

 // (A4, an older build): scale+fade enter/exit instead of popping in/out.
    AnimatedDialog(onDismiss = onDismiss) { dismiss ->
        UnbarAlertDialog(
            onDismissRequest = dismiss,
            title = {
                Text(text = "${stringResource(R.string.export_config)}: $serverName")
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (subscriptionUrl != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UnbarFilterChip(
                                selected = !showSubscription,
                                onClick = { showSubscription = false },
                                label = { Text(stringResource(R.string.qr_mode_config), maxLines = 1, softWrap = false) }
                            )
                            UnbarFilterChip(
                                selected = showSubscription,
                                onClick = { showSubscription = true },
                                label = { Text(stringResource(R.string.subscription_url_label), maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    if (qrBitmap != null) {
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
                                contentDescription = stringResource(
                                    if (showSubscription) R.string.cd_subscription_qr else R.string.cd_config_qr
                                ),
                                modifier = Modifier.size(190.dp)
                            )
                        }
                    }
                    Text(
                        text = shownText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            if (showSubscription) R.string.subscription_qr_note else R.string.export_security_note
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            confirmButton = {
                Button(
                    shape = UnbarButtonShape,
                    colors = primaryButtonColors(),
                    onClick = {
                        clipboard.setText(AnnotatedString(shownText))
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
            },
            dismissButton = {
                TextButton(
                    onClick = dismiss,
                    colors = neutralTextButtonColors(),
                    interactionSource = closeSource,
                    modifier = Modifier.pressScale(closeSource, 0.95f)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

@Composable
fun ImportConfigForm(
    initialText: String = "",
    onImport: (String) -> String?,
    onScanQr: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawText by remember(initialText) { mutableStateOf(initialText) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val scanSource = remember { MutableInteractionSource() }
    val pasteSource = remember { MutableInteractionSource() }
    val cancelSource = remember { MutableInteractionSource() }
    val importSource = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.import_paste_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = rawText,
            onValueChange = {
                rawText = it
                errorText = null
            },
            label = { Text(stringResource(R.string.import_field_label), maxLines = 1, softWrap = false) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 5
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                shape = UnbarButtonShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                onClick = onScanQr,
                interactionSource = scanSource,
                modifier = Modifier.weight(1f).pressScale(scanSource, 0.95f)
            ) {
                Icon(
                    Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.scan_qr_code), maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                shape = UnbarButtonShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                onClick = {
                    clipboard.getText()?.text?.let {
                        rawText = it
                        errorText = null
                    }
                },
                interactionSource = pasteSource,
                modifier = Modifier.weight(1f).pressScale(pasteSource, 0.95f)
            ) {
                Text(stringResource(R.string.subscription_paste), maxLines = 1, softWrap = false)
            }
        }
        if (errorText != null) {
            Spacer(modifier = Modifier.height(2.dp))
            WarningBox(text = errorText!!, live = true)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onDismiss,
                colors = neutralTextButtonColors(),
                interactionSource = cancelSource,
                modifier = Modifier.pressScale(cancelSource, 0.95f)
            ) {
                Text(stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                shape = UnbarButtonShape,
                colors = primaryButtonColors(),
                onClick = {
                    val err = onImport(rawText)
                    if (err == null) onDismiss() else errorText = err
                },
                enabled = rawText.isNotBlank(),
                interactionSource = importSource,
                modifier = Modifier.pressScale(importSource, 0.95f, enabled = rawText.isNotBlank())
            ) {
 // This button imports the pasted/scanned config — it is
 // an action, not a settings Save (the app has no Save
 // buttons: every setting auto-saves).
                Text(stringResource(R.string.import_config))
            }
        }
    }
}
