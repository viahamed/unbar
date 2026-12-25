package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import com.breakthebarriers.unbar.ui.theme.onFill

/**
 * The app's one dialog style: an accent (orange / custom accent) frame
 * on every dialog, and — for warnings, errors and destructive or
 * security confirmations ([warningIcon]) — the two-layer Android
 * warning icon (main + accent, custom colours included), the same
 * icon WarningBox uses. Plain form/QR/picker dialogs keep the frame
 * without a misleading warning glyph.
 *
 * Button roles inside dialogs: normal confirm = main (the Material
 * default), delete/warning/add/share/backup = accent
 * ([accentButtonColors] / [accentTextButtonColors]), and
 * cancel/back/close/later = neutral ([neutralTextButtonColors]).
 */
@Composable
fun UnbarAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    warningIcon: Boolean = false,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.border(1.5.dp, UnbarOrange, MaterialTheme.shapes.extraLarge),
        dismissButton = dismissButton,
        icon = if (warningIcon) {
            {
                Icon(
                    imageVector = brandVectorResource(R.drawable.ic_warning),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(32.dp)
                )
            }
        } else {
            null
        },
        title = title,
        text = text,
        shape = MaterialTheme.shapes.extraLarge,
        properties = properties
    )
}

/** Cancel / back / close / later: neutral, never main or accent. */
@Composable
fun neutralTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Delete / warning text action: accent. */
@Composable
fun accentTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = UnbarOrange
)

/** Filled accent action (add, delete, share, backup): accent fill with
 * white/black text by the filled-button threshold. */
@Composable
fun accentButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = UnbarOrange,
    contentColor = onFill(UnbarOrange)
)
