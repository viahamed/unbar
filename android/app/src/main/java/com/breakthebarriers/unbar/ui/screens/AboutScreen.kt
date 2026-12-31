package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.ReportCapsuleScroll
import com.breakthebarriers.unbar.ui.theme.isHighContrast
import com.breakthebarriers.unbar.ui.theme.hcText
import com.breakthebarriers.unbar.ui.theme.hcOutline
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.breakthebarriers.unbar.BuildConfig
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.data.update.AppUpdateChecker
import com.breakthebarriers.unbar.data.update.ReleaseInfo
import com.breakthebarriers.unbar.data.update.UpdateCheckResult
import com.breakthebarriers.unbar.data.update.UpdateFailureKind
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.LocalTopBarInset
import com.breakthebarriers.unbar.ui.components.AnimatedDialog
import com.breakthebarriers.unbar.ui.components.UnbarAlertDialog
import com.breakthebarriers.unbar.ui.components.UnbarLogo
import com.breakthebarriers.unbar.ui.components.neutralTextButtonColors
import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.HeroCardRadius
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape
import com.breakthebarriers.unbar.ui.theme.UnbarChipShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// About: two cards on the surface.
// 1. Hero card (AboutHeroCard, layout "D" since an older build): Unbar lockup |
// BTB mark, the tagline with an orange accent bar, and pill chips
// for the app version, the Soar core version and the licence.
// 2. Links card: Website, Telegram channel, Source code (icon tile +
// title + subtitle + chevron, with dividers), and last Check for
// update (moved here from Settings; hidden in F-Droid builds).
// Support Unbar (donation addresses) is a top-bar button that opens a
// popover like the Guide, see SupportPopover.kt.
// Nested radius: 24dp cards / 16dp padding / 8dp inner.
private const val WEBSITE_URL = "https://unbar.cc"
private const val TELEGRAM_CHANNEL_URL = "https://t.me/Unbarapp"
private const val SOURCE_URL = "https://github.com/viahamed/unbar"


@Composable
fun AboutScreen(themeMode: AppThemeMode) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current

    val aboutScroll = rememberScrollState()
    ReportCapsuleScroll(aboutScroll)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(aboutScroll)
 // starts below the translucent top bar.
            .padding(top = LocalTopBarInset.current)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AboutHeroCard(context = context, isDark = isDark)
        AboutLinksCard(context = context, isDark = isDark)
        Spacer(modifier = Modifier.height(96.dp))
 // plus the navigation bar, which the screen now runs behind.
        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/**
 * Resources for the IN-APP theme, not the system one: the app's own
 * Light/Dark choice does not change the `-night` resource qualifier, so
 * drawable-night/ variants (btb_logo, about_app_icon) are resolved from
 * a configuration context with the matching night bit.
 */
@Composable
private fun themedVectorPainter(context: Context, isDark: Boolean, @DrawableRes resId: Int): Painter {
    val res = remember(context, isDark) {
        val cfg = Configuration(context.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        context.createConfigurationContext(cfg).resources
    }
    val vector = remember(res, resId) { ImageVector.vectorResource(null, res, resId) }
    return rememberVectorPainter(vector)
}

private fun appVersionName(context: Context): String {
    return runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
}

// Hero "D" (mockup ): one card on the surface.
// - Logo row: Unbar lockup (wordmark + "by Break The Barriers") | thin
// vertical rule | BTB mark (on a white tile in dark).
// - Full-width divider.
// - Tagline block with a 3dp orange accent bar at the start: the two
// hero lines in onSurface, the "refuse to be cut off" line muted.
// - Two chips: "App <versionName> · Psiphon · GPL-3.0" (the app
// and Psiphon share the licence, written once) and
// "Soar v0.2.7 · Apache-2.0".
// Replaces the blue tagline band and the three-column facts strip.
private const val SOAR_CORE_VERSION = "v0.2.7"

@Composable
private fun AboutHeroCard(context: Context, isDark: Boolean) {
    val versionName = remember(context) { appVersionName(context) }
    val divider = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HeroCardRadius))
            .background(MaterialTheme.colorScheme.surface)
            .hcOutline(isHighContrast(), RoundedCornerShape(HeroCardRadius))
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
 // Logo row keeps LTR order in RTL too (Unbar first, then BTB).
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnbarLogo(isDark = isDark, showTagline = true, iconSize = 50.dp)
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .width(1.dp)
                        .height(70.dp)
                        .background(divider)
                )
                val btb = @Composable {
                    Image(
                        painter = themedVectorPainter(context, false, R.drawable.btb_logo),
                        contentDescription = stringResource(R.string.cd_btb_logo),
                        modifier = Modifier
                            .height(if (isDark) 60.dp else 70.dp)
                            .aspectRatio(538f / 734f),
                        contentScale = ContentScale.Fit
                    )
                }
                if (isDark) {
 // The blue BTB mark is faint on the dark surface: white tile.
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                    ) { btb() }
                } else {
                    btb()
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = divider)
 // Tagline with the orange accent bar on the leading edge.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.secondary)
            )
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text(
                    text = stringResource(R.string.about_line_2),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = stringResource(R.string.about_line_3),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
            }
        }
 // Two chips, one per line. Only the Latin version argument is
 // isolated LTR (U+2066..U+2069), so in Persian the label word
 // still reads first, on the right.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HeroChip(stringResource(R.string.about_chip_app_psiphon, "\u2066$versionName\u2069"))
            HeroChip(stringResource(R.string.about_chip_soar, "\u2066$SOAR_CORE_VERSION\u2069"))
        }
    }
}

@Composable
private fun HeroChip(text: String) {
    Box(
        modifier = Modifier
            .clip(UnbarChipShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
 // The caller isolates the Latin version argument; the label
 // itself follows the paragraph direction.
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun AboutCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OuterCardRadius))
            .background(MaterialTheme.colorScheme.surface)
            .hcOutline(isHighContrast(), RoundedCornerShape(OuterCardRadius))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun AboutLinksCard(context: Context, isDark: Boolean) {
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    AboutCard {
        AboutLinkRow(
            icon = { Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(20.dp)) },
            title = stringResource(R.string.about_link_website),
            subtitle = "unbar.cc",
            onClick = { open(WEBSITE_URL) }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline)
        AboutLinkRow(
            icon = {
                Icon(
                    painterResource(R.drawable.ic_about_telegram),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            title = stringResource(R.string.about_link_telegram),
            subtitle = "@Unbarapp",
            onClick = { open(TELEGRAM_CHANNEL_URL) }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline)
        AboutLinkRow(
            icon = {
                Icon(
                    painterResource(R.drawable.ic_about_github),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            title = stringResource(R.string.about_link_source),
            subtitle = "github.com/viahamed/unbar",
            onClick = { open(SOURCE_URL) }
        )
 // (next) Check for update, the last row (moved from Settings).
 // Hidden in F-Droid builds (-Pfdroid), where F-Droid itself
 // delivers updates.
        if (BuildConfig.UPDATE_CHECK) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline)
            AboutUpdateRow(context = context, isDark = isDark)
        }
    }
}

// Up-to-date state of the Check for update row: the subtitle and the
// trailing check mark in the main colour (success = main, no green).

// Check for update (moved from Settings > System & diagnostics in
// next): one tap checks GitHub Releases for a newer build. While a check
// runs the row is disabled and shows a spinner instead of the chevron.
// The subtitle shows the current version, and "You're on the latest
// version." (with a check mark) after a check found none. A newer
// release opens the update dialog (Download / Later); the download, the
// install-permission round trip and the SHA-256 / package / version
// check before install are unchanged from Settings.
@Composable
private fun AboutUpdateRow(context: Context, isDark: Boolean) {
    val versionName = remember(context) { appVersionName(context) }
    val okColor = hcText(MaterialTheme.colorScheme.primary)

 // Check-for-update state: whether a check is running, whether the
 // last check found this version up to date, the release an
 // available update offers (shown in the dialog), a release whose
 // download waits for the install permission, and the DownloadManager
 // id + expected release of a download in progress. The id is bound
 // to that release: the completion receiver only installs after
 // verifying the file against the same release (hash + package +
 // version), never a stale file that happens to share the name.
    var updateChecking by remember { mutableStateOf(false) }
    var upToDate by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf<ReleaseInfo?>(null) }
    val updateDownloadSource = remember { MutableInteractionSource() }
    val updateLaterSource = remember { MutableInteractionSource() }
    var pendingUpdateDownload by remember { mutableStateOf<ReleaseInfo?>(null) }
    var pendingDownloadId by remember { mutableStateOf(-1L) }
    var pendingRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    val updateScope = rememberCoroutineScope()

    fun showUpdateToast(resId: Int, long: Boolean = false) {
        Toast.makeText(
            context,
            context.getString(resId),
            if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        ).show()
    }

 // One check per tap, no retries: the result is a toast (and the
 // up-to-date subtitle), or the update dialog when a newer release
 // exists.
    fun startUpdateCheck() {
        if (updateChecking) return
        updateChecking = true
        updateScope.launch {
            val result = try {
                AppUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            } finally {
 // Error or cancellation: the row must not stay
 // stuck in its checking state.
                updateChecking = false
            }
            upToDate = result is UpdateCheckResult.UpToDate
            when (result) {
                is UpdateCheckResult.UpToDate -> showUpdateToast(R.string.update_latest)
                is UpdateCheckResult.Failed -> showUpdateToast(
                    when (result.kind) {
                        UpdateFailureKind.NO_APK -> R.string.update_no_apk
                        UpdateFailureKind.NO_HASH -> R.string.update_no_hash
                        else -> R.string.update_check_failed
                    },
                    long = true
                )
                is UpdateCheckResult.Available -> updateDialog = result.release
            }
        }
    }

 // Download (or install, when the APK is already on disk — but
 // only after it verifies against this release's hash, package
 // and version; a stale or tampered file is deleted, never
 // installed). The install permission comes first: without it the
 // installer cannot open, so the release is remembered and the
 // download starts when the user comes back from system settings
 // (see the ON_RESUME observer below).
    fun startUpdateDownload(release: ReleaseInfo) {
        if (!AppUpdateChecker.canInstallUnknownApps(context)) {
            pendingUpdateDownload = release
            showUpdateToast(R.string.update_allow_install, long = true)
            AppUpdateChecker.openInstallUnknownAppsSettings(context)
            return
        }
 // The APK hash check runs on Dispatchers.IO (inside
 // installDownloadedApkAsync); the rest stays on Main.
        updateScope.launch {
            if (AppUpdateChecker.installDownloadedApkAsync(context, release)) return@launch
            val id = AppUpdateChecker.enqueueDownload(context, release)
            if (id == -1L) {
                showUpdateToast(R.string.update_download_failed, long = true)
                return@launch
            }
            pendingDownloadId = id
            pendingRelease = release
            showUpdateToast(R.string.update_downloading)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pending = pendingUpdateDownload
                if (pending != null && AppUpdateChecker.canInstallUnknownApps(context)) {
                    pendingUpdateDownload = null
                    startUpdateDownload(pending)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

 // When a download started here finishes, open the installer for
 // it — or say so when the download itself failed. (If the user
 // left About meanwhile, the row is gone and so is this receiver;
 // the finished APK stays on disk and the next Download tap
 // verifies it against the release before installing it.)
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == -1L || id != pendingDownloadId) return
                pendingDownloadId = -1L
 // bound to the expected release — the
 // install verifies the file's SHA-256, package and
 // version against it first, and deletes the file
 // instead of installing it when the check fails.
                val release = pendingRelease
                pendingRelease = null
 // The DownloadManager query and the APK hash check run
 // on Dispatchers.IO; the installer and toasts on Main.
                updateScope.launch {
                    val downloaded = release != null && withContext(Dispatchers.IO) {
                        AppUpdateChecker.isDownloadSuccessful(c, id)
                    }
                    if (release != null && downloaded) {
                        if (!AppUpdateChecker.installDownloadedApkAsync(c, release)) {
                            Toast.makeText(
                                c,
                                c.getString(R.string.update_hash_mismatch),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            c,
                            c.getString(R.string.update_download_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
 // EXPORTED on purpose: ACTION_DOWNLOAD_COMPLETE is sent by
 // DownloadProvider (neither this app's uid nor the system
 // uid), so a NOT_EXPORTED receiver never gets it (dropped on
 // API 33+; permission-guarded below that). Any other sender
 // is harmless: the id must match the download started here,
 // and the APK is verified against the release before install.
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

 // Spinner while a check runs, a check mark once up to date, else
 // the usual chevron (null).
    val trailing: (@Composable () -> Unit)? = when {
        updateChecking -> {
            {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        }
        upToDate -> {
            {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = okColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        else -> null
    }
    AboutLinkRow(
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp)) },
        title = stringResource(R.string.update_check),
 // Persian text with the Latin version isolated LTR, so the
 // label reads first in Persian.
        subtitle = if (upToDate) {
            stringResource(R.string.update_latest)
        } else {
            stringResource(R.string.update_current_version, "\u2066$versionName\u2069")
        },
        subtitleIsLatin = false,
        subtitleColor = if (upToDate) okColor else null,
        enabled = !updateChecking,
        onClick = { startUpdateCheck() },
        trailing = trailing,
        // "You're on the latest version" is read out after a check.
        liveUpdates = true
    )

 // A newer release is available: its version + notes, with
 // Download / Later. The notes scroll when they are long.
    val release = updateDialog
    if (release != null) {
        AnimatedDialog(onDismiss = { updateDialog = null }) { dismiss ->
            UnbarAlertDialog(
                onDismissRequest = dismiss,
                title = { Text(text = stringResource(R.string.update_available_title)) },
                text = {
                    // No verticalScroll here: UnbarAlertDialog already
                    // scrolls its text (max 420dp). A second scroll inside
                    // it is measured with an unbounded height and crashed
                    // 1.1.0 as soon as an update was found.
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.update_available_body, release.version),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (release.notes.isNotBlank()) {
                            Text(
                                text = release.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        shape = UnbarButtonShape,
                        onClick = {
 // once per open.
                            confirm { startUpdateDownload(release) }
                        },
                        interactionSource = updateDownloadSource,
                        modifier = Modifier.pressScale(updateDownloadSource, 0.95f)
                    ) {
                        Text(stringResource(R.string.update_download))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = dismiss,
                        colors = neutralTextButtonColors(),
                        interactionSource = updateLaterSource,
                        modifier = Modifier.pressScale(updateLaterSource, 0.95f)
                    ) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }
    }
}

@Composable
private fun AboutLinkRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
 // (next) For the Check for update row: a localized subtitle (not a
 // Latin handle/URL), an optional colour, a disabled state while a
 // check runs, and a trailing widget in place of the chevron.
    subtitleIsLatin: Boolean = true,
    subtitleColor: Color? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    liveUpdates: Boolean = false
) {
    val linkSource = remember { MutableInteractionSource() }
    val linkPress = remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(InnerPanelRadius))
            .then(if (liveUpdates) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .plainClickable(enabled = enabled, onClick = onClick, interactionSource = linkSource, pressState = linkPress),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(InnerPanelRadius))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.primary
            ) {
                icon()
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
 // Handles/URLs are Latin: shown LTR, but start-aligned in
 // the screen's direction (right in Persian), like the mockup.
            Text(
                text = if (subtitleIsLatin) "\u2066$subtitle\u2069" else subtitle,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp).pressScale(linkPress, 0.85f)
            )
        }
    }
}
