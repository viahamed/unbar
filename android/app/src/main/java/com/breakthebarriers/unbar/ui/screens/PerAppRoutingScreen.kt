package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.components.pressScale
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.breakthebarriers.unbar.ui.components.UnbarFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.model.InstalledAppInfo
import com.breakthebarriers.unbar.model.PerAppRoutingMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PerAppRoutingScreen(
    mode: PerAppRoutingMode,
    selectedPackages: Set<String>,
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    onLoadApps: () -> Unit,
    onUpdate: (PerAppRoutingMode, Set<String>) -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadApps() }

    var query by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }
    val backSource = remember { MutableInteractionSource() }

    val filtered = remember(apps, query, showSystemApps, selectedPackages) {
        apps.filter { app ->
            // (1.0.7) A selected app always shows, even a system app
            // with System off, so the selected group is complete.
            (showSystemApps || !app.isSystemApp || selectedPackages.contains(app.packageName)) &&
                (query.isBlank() ||
                    app.label.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true))
        }
    }
    // (1.0.7) Selected apps first, then a divider, then the rest; each
    // group keeps the list's own order.
    val selectedApps = remember(filtered, selectedPackages) { filtered.filter { selectedPackages.contains(it.packageName) } }
    val otherApps = remember(filtered, selectedPackages) { filtered.filterNot { selectedPackages.contains(it.packageName) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.per_app_routing)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        interactionSource = backSource,
                        modifier = Modifier.pressScale(backSource, 0.85f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) // (1.0.5-beta48)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UnbarFilterChip(
                    selected = mode == PerAppRoutingMode.ALLOW_ALL_EXCEPT,
                    onClick = { onUpdate(PerAppRoutingMode.ALLOW_ALL_EXCEPT, selectedPackages) },
                    label = { Text(stringResource(R.string.per_app_bypass_selected), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
                )
                UnbarFilterChip(
                    selected = mode == PerAppRoutingMode.ONLY_SELECTED,
                    onClick = { onUpdate(PerAppRoutingMode.ONLY_SELECTED, selectedPackages) },
                    label = { Text(stringResource(R.string.per_app_only_selected), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
                )
                UnbarFilterChip(
                    selected = showSystemApps,
                    onClick = { showSystemApps = !showSystemApps },
                    label = { Text(stringResource(R.string.per_app_system_apps), maxLines = 1, softWrap = false) } // (1.0.5-beta48)
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.per_app_search), maxLines = 1, softWrap = false) }, // (1.0.5-beta48)
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(selectedApps, key = { it.packageName }) { app ->
                        AppRow(app, true, Modifier.animateItemPlacement(tween(250))) { isChecked ->
                            onUpdate(mode, if (isChecked) selectedPackages + app.packageName else selectedPackages - app.packageName)
                        }
                    }
                    if (selectedApps.isNotEmpty() && otherApps.isNotEmpty()) {
                        item(key = "selected-divider") {
                            HorizontalDivider(
                                modifier = Modifier
                                    .animateItemPlacement(tween(250))
                                    .padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                    items(otherApps, key = { it.packageName }) { app ->
                        AppRow(app, false, Modifier.animateItemPlacement(tween(250))) { isChecked ->
                            onUpdate(mode, if (isChecked) selectedPackages + app.packageName else selectedPackages - app.packageName)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledAppInfo, checked: Boolean, modifier: Modifier, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {}
            .toggleable(
                value = checked,
                onValueChange = onToggle,
                role = Role.Checkbox,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = app.label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
