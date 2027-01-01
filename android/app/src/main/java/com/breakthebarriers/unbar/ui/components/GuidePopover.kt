package com.breakthebarriers.unbar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.hcOutline
import com.breakthebarriers.unbar.ui.theme.isHighContrast

// Guide popover (design C, user's choice ). The Guide no
// longer sits as an accordion card at the top of Home, Servers and Settings;
// the book icon in the top bar opens this card instead. It grows out of the
// icon (scale 0.6 -> 1 from the icon's x, 350 ms ease out, with a fade),
// a small caret points at the icon, and it reaches down to just above the
// bottom tab bar, scrolling inside when the topics are long. A tap outside,
// Back, or switching page closes it (250 ms). Topics expand one paragraph
// at a time, as before; they start collapsed on every open.

// anchor: bottom-centre of the book icon, in root coordinates (px).
// bottomLimitPx: root y (px) the card must stay above (top of the tab bar).
@Composable
fun GuidePopover(
    visible: Boolean,
    groups: List<TutorialGroup>,
    anchor: Offset,
    bottomLimitPx: Float,
    onDismiss: () -> Unit
) {
    AnchoredPopover(
        visible = visible,
        icon = Icons.Rounded.MenuBook,
        title = stringResource(R.string.guide_title),
        anchor = anchor,
        bottomLimitPx = bottomLimitPx,
        onDismiss = onDismiss
    ) {
        for (group in groups) {
            val groupTitleRes = group.titleRes
            if (groupTitleRes != null) {
                Text(
                    text = stringResource(groupTitleRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() }
                )
            }
            for (topic in group.topics) {
                TutorialTopicRow(topic = topic)
            }
        }
    }
}

// The card the Guide opens, shared with Support Unbar on About:
// grows out of its top-bar button, caret at the button, scrolls inside,
// closes on an outside tap, Back or a page change.
@Composable
fun AnchoredPopover(
    visible: Boolean,
    icon: ImageVector,
    title: String,
    anchor: Offset,
    bottomLimitPx: Float,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(enabled = visible) { onDismiss() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(220))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
    }
    // One transition state drives the card; the full-screen box below
    // exists only while the card is open or still animating out.
    // 1.1.3: it used to stay composed while closed. Its semantics
    // (isTraversalGroup/traversalIndex) count as important for
    // accessibility, so Compose treated this empty full-screen box as
    // covering everything under it and pruned the whole app from
    // TalkBack and uiautomator (empty tree on 1.1.1/1.1.2).
    val cardState = remember { MutableTransitionState(false) }
    cardState.targetState = visible
    if (!cardState.currentState && !cardState.targetState) return
    // TalkBack: the open popover is read first (before the page
    // behind it, which UnbarApp hides from TalkBack while it is open).
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                isTraversalGroup = true
                traversalIndex = -1f
            }
    ) {
        val density = LocalDensity.current
        val side = 16.dp
        val sidePx = with(density) { side.toPx() }
        val widthPx = constraints.maxWidth - 2 * sidePx
        val caretXPx = (anchor.x - sidePx).coerceIn(28f * density.density, widthPx - 28f * density.density)
        val pivotX = if (widthPx > 0f) (caretXPx / widthPx).coerceIn(0f, 1f) else 0.5f
        val topDp = with(density) { (anchor.y + 2.dp.toPx()).toDp() }
        val limit = if (bottomLimitPx > 0f) bottomLimitPx else constraints.maxHeight.toFloat()
        val bottomDp = with(density) { (constraints.maxHeight - limit).coerceAtLeast(0f).toDp() } + 10.dp
        val origin = TransformOrigin(pivotX, 0f)
        AnimatedVisibility(
            visibleState = cardState,
            enter = fadeIn(tween(220)) + scaleIn(
                initialScale = 0.6f,
                transformOrigin = origin,
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ),
            exit = fadeOut(tween(200)) + scaleOut(
                targetScale = 0.6f,
                transformOrigin = origin,
                animationSpec = tween(250, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier
                .padding(start = side, end = side, top = topDp, bottom = bottomDp)
        ) {
            val surface = MaterialTheme.colorScheme.surface
            Column(
                modifier = Modifier
                    .fillMaxWidth()
 // taps inside the card must not reach the scrim
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
 // caret pointing up at the book icon
                Canvas(modifier = Modifier.fillMaxWidth().height(9.dp)) {
                    val half = 9.dp.toPx()
                    val p = Path().apply {
                        moveTo(caretXPx - half, size.height + 1f)
                        lineTo(caretXPx, 0f)
                        lineTo(caretXPx + half, size.height + 1f)
                        close()
                    }
                    drawPath(p, surface)
                }
                val closeLabel = stringResource(R.string.close)
                Surface(
                    shape = RoundedCornerShape(OuterCardRadius),
                    color = surface,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius))
 // TalkBack announces the popover by its title when it
 // opens; Close is a custom action (the scrim tap and
 // Back are not reachable by swipe navigation).
                        .semantics {
                            paneTitle = title
                            customActions = listOf(
                                CustomAccessibilityAction(closeLabel) { onDismiss(); true }
                            )
                        }
                ) {
                    val scroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .verticalScroll(scroll)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 2.dp, bottom = 4.dp)
                                .semantics(mergeDescendants = true) { heading() }
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        content()
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
