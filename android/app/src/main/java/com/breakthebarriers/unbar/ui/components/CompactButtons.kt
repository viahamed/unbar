package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakthebarriers.unbar.ui.theme.hcAlpha
import com.breakthebarriers.unbar.ui.theme.onFill

// Approved compact action buttons content-fit width,
// 32dp visual height, 13sp semibold, 10dp horizontal padding,
// 16dp radius, centred in a 48dp touch target. The outer box
// owns the click and merged button semantics; the inner box
// keeps the exact outline/fill, colours and press scale. A
// plain Material button at 32dp would report only its visual
// bounds to accessibility/touch.
@Composable
fun CompactOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color? = null,
    borderColor: Color? = null
) {
    val color = contentColor ?: MaterialTheme.colorScheme.primary
    val border = borderColor ?: MaterialTheme.colorScheme.outline
    CompactButtonShell(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        contentColor = if (enabled) color
        else MaterialTheme.colorScheme.onSurface.copy(alpha = hcAlpha(0.38f)),
        containerColor = Color.Transparent,
        borderColor = if (enabled) border
        else border.copy(alpha = hcAlpha(0.12f))
    )
}

@Composable
fun CompactFilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color? = null,
    contentColor: Color? = null
) {
 // Filled buttons: main by default; an explicit container (accent)
 // takes white/black text by the 0.179 luminance split (onFill).
    val container = containerColor ?: MaterialTheme.colorScheme.primary
    val content = contentColor
        ?: if (containerColor == null) MaterialTheme.colorScheme.onPrimary
        else onFill(containerColor)
    CompactButtonShell(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        contentColor = if (enabled) content
        else MaterialTheme.colorScheme.onSurface.copy(alpha = hcAlpha(0.38f)),
        containerColor = if (enabled) container
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        borderColor = Color.Transparent
    )
}

@Composable
fun CompactTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color? = null
) {
    val color = contentColor ?: MaterialTheme.colorScheme.primary
    CompactButtonShell(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        contentColor = if (enabled) color
        else MaterialTheme.colorScheme.onSurface.copy(alpha = hcAlpha(0.38f)),
        containerColor = Color.Transparent,
        borderColor = Color.Transparent
    )
}

@Composable
private fun CompactButtonShell(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    contentColor: Color,
    containerColor: Color,
    borderColor: Color
) {
    val pressed = remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(48.dp)
            .semantics(mergeDescendants = true) {}
            .plainClickable(
                enabled = enabled,
                pressState = pressed,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .pressScale(pressed, 0.95f, enabled = enabled)
                .clip(RoundedCornerShape(10.dp))
                .background(containerColor)
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
