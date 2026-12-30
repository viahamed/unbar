package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.theme.onFill

/**
 * The app's one dialog style, compact: accent frame on every dialog,
 * two-layer warning icon for warnings/errors/destructive actions.
 * Tight 20dp padding, 26dp icon beside the title, content-fit
 * height (scrolls only when long), compact buttons row.
 * Button roles: confirm = MAIN, delete = ERROR (accent-derived),
 * cancel/back/close = neutral.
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
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Surface(
            modifier = modifier
                .widthIn(min = 280.dp, max = 360.dp)
                .fillMaxWidth()
                .border(1.5.dp, MaterialTheme.colorScheme.secondary, MaterialTheme.shapes.extraLarge),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                if (warningIcon || title != null) {
 // The dialog title is a heading (TalkBack heading navigation).
                    Row(
                        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (warningIcon) {
                            Icon(
                                imageVector = brandVectorResource(R.drawable.ic_warning),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.size(10.dp))
                        }
                        if (title != null) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.titleMedium
                            ) { title() }
                        }
                    }
                }
                if (text != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) { text() }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}

/** Cancel / back / close / later: neutral, never main or accent. */
@Composable
fun neutralTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Delete / destructive text action: the theme's error colour. */
@Composable
fun destructiveTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = MaterialTheme.colorScheme.error
)

/** Filled destructive action: error fill, white/black text. */
@Composable
fun destructiveButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.error,
    contentColor = onFill(MaterialTheme.colorScheme.error)
)

/** Filled primary action: MAIN fill, white/black text. */
@Composable
fun primaryButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.primary,
    contentColor = onFill(MaterialTheme.colorScheme.primary)
)
