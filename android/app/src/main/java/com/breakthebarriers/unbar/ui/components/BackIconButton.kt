package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.breakthebarriers.unbar.R

@Composable
fun BackIconButton(onBack: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick = onBack,
        interactionSource = source,
        modifier = Modifier.pressScale(source, 0.85f)
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.back)
        )
    }
}
