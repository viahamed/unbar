package com.breakthebarriers.unbar.ui.components

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import kotlinx.coroutines.delay

// (1.0.7) Support Unbar (user's request 2026-12-21): the donation card left
// the About page. A "Support Unbar" button (orange heart + label) in the
// About top bar opens this popover, the same card the Guide opens: it grows
// from the button, scrolls inside, and closes on an outside tap, Back or a
// page change. Inside: the note (selectable) and the USDT · BEP20 and TON
// addresses in full, each selectable and with its own copy button.
private const val USDT_BEP20_ADDRESS = "0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b"
private const val TON_ADDRESS = "UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5"

@Composable
fun SupportPopover(
    visible: Boolean,
    anchor: Offset,
    bottomLimitPx: Float,
    onDismiss: () -> Unit
) {
    AnchoredPopover(
        visible = visible,
        icon = Icons.Rounded.Favorite,
        title = stringResource(R.string.donate_title),
        anchor = anchor,
        bottomLimitPx = bottomLimitPx,
        onDismiss = onDismiss
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        SelectionContainer {
            Text(
                text = stringResource(R.string.donate_text),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DonationAddress(label = stringResource(R.string.donate_usdt_bep20), address = USDT_BEP20_ADDRESS)
        DonationAddress(label = stringResource(R.string.donate_ton), address = TON_ADDRESS)
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun DonationAddress(label: String, address: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val copySource = remember { MutableInteractionSource() }
    val copyPress = remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500L)
            copied = false
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Start
    )
    Spacer(modifier = Modifier.height(6.dp))
    // Address + copy button stay LTR in Persian too (the address is
    // Latin; the copy button sits after it, as in the mockup).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(InnerPanelRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Long-press selects the address too; the button copies it whole.
                SelectionContainer {
                Text(
                    text = address,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(InnerPanelRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .semantics(mergeDescendants = true) {}
                    .plainClickable(interactionSource = copySource, pressState = copyPress) {
                        clipboard.setText(AnnotatedString(address))
                        copied = true
                        // Android 13+ shows its own clipboard
                        // confirmation; older versions get a toast.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.copy),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp).pressScale(copyPress, 0.85f)
                )
            }
        }
    }
}
