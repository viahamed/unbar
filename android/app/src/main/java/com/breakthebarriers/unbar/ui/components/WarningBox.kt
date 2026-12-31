package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R

/**
 * The app's one warning style: the ic_warning icon aligned with the
 * first line, an optional bold title, and the body below it, inside a
 * box with an accent outline and no fill. Used for every warning and
 * error message in the app (the Share no-password warning was the
 * model).
 */
@Composable
fun WarningBox(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
 // Accessibility: true for a message that appears as the result of an
 // action (a failed import, a save error), so TalkBack reads it out as
 // it appears. Semantics only; nothing on screen changes.
    live: Boolean = false
) {
    val warningWord = stringResource(R.string.a11y_warning)
    val spoken = listOfNotNull(warningWord, title, text).joinToString(", ")
    Row(
        modifier = modifier
 // One TalkBack stop: "Warning, <title>, <text>".
            .clearAndSetSemantics {
                contentDescription = spoken
                if (live) liveRegion = LiveRegionMode.Polite
            }
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = brandVectorResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(24.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
