package com.breakthebarriers.unbar.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.breakthebarriers.unbar.ui.theme.UnbarButtonShape
import com.breakthebarriers.unbar.ui.theme.UnbarBarShape
import com.breakthebarriers.unbar.ui.theme.TopBarBoxHeight
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import kotlin.math.absoluteValue
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.WindowInsets as LayoutWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.breakthebarriers.unbar.data.logs.CrashReporter
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.components.UnbarLogo
import com.breakthebarriers.unbar.ui.components.GuidePopover
import com.breakthebarriers.unbar.ui.components.SupportPopover
import com.breakthebarriers.unbar.ui.components.homeGuideGroups
import com.breakthebarriers.unbar.ui.components.serversGuideGroups
import com.breakthebarriers.unbar.ui.components.settingsGuideGroups
import com.breakthebarriers.unbar.ui.screens.AboutScreen
import com.breakthebarriers.unbar.ui.screens.HistoryScreen
import com.breakthebarriers.unbar.ui.screens.HomeScreen
import com.breakthebarriers.unbar.ui.screens.LogsScreen
import com.breakthebarriers.unbar.ui.screens.PerAppRoutingScreen
import com.breakthebarriers.unbar.ui.screens.NetworkTestScreen
import com.breakthebarriers.unbar.ui.screens.QrScannerScreen
import com.breakthebarriers.unbar.ui.screens.ServersScreen
import com.breakthebarriers.unbar.ui.screens.SettingsScreen
import com.breakthebarriers.unbar.ui.theme.UnbarCapsuleBlue
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import com.breakthebarriers.unbar.ui.theme.UnbarTheme

private object Routes {
    const val MAIN = "main" // (1.0.7-beta18) pager holding the four top-level pages
    const val HOME = "home"
    const val SERVERS = "servers"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val PER_APP = "per_app"
    const val LOGS = "logs"
    const val HISTORY = "history"
    const val QR_SCAN = "qr_scan"
    const val NETWORK_TEST = "network_test"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnbarApp(
    viewModel: MainViewModel,
    onRequestConnect: () -> Unit,
    splashTransition: SplashTransitionState = SplashTransitionState(active = false)
) {
    // (1.0.21, lag fix): the root subscribes ONLY to the theme. The
    // full settings used to be collected here, so EVERY settings change
    // (one switch toggle) recomposed the whole Scaffold + NavHost +
    // TopAppBar + capsule. Each destination now collects the settings
    // (or the single field) it needs inside itself, so a toggle only
    // recomposes the screen that shows it.
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    // (1.0.5-beta51): the logs shortcut in the Home top bar shows only
    // while Settings > logs is on. Only this one field is collected,
    // so other settings changes do not recompose the app shell.
    val diagnosticLogsEnabled by remember {
        viewModel.settings.map { it.diagnosticLogsEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.settings.value.diagnosticLogsEnabled)
    // (1.0.4, H1): a config import staged for confirmation (deep
    // link, QR scan or pasted link). The dialog below is the only
    // place it is accepted — nothing is inserted before the user
    // taps Add, and the server is never auto-activated.
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val pendingSubscription by viewModel.pendingSubscription.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    // No Compose splash: MainActivity holds the system splash
    // until viewModel.showHome, then animates its logo onto the
    // Home header logo (model 2) while this content fades in.
    // The header logo stays invisible until the splash logo lands
    // on it, so the lockup is never drawn twice.
    var capsuleExpanded by rememberSaveable { mutableStateOf(false) }
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

UnbarTheme(
    themeMode = themeMode,
    persian = when (language) {
        AppLanguage.PERSIAN -> true
        AppLanguage.ENGLISH -> false
        AppLanguage.SYSTEM -> java.util.Locale.getDefault().language == "fa"
    }
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // (1.0.7-beta18) The top-level pages share one pager under Routes.MAIN;
    // currentRoute is the page the pager shows there (the top bar, the tab
    // bar and the scroll fade key on it), else the drill-down's route.
    val tabRoutes = remember { listOf(Routes.HOME, Routes.SERVERS, Routes.SETTINGS, Routes.ABOUT) }
    val pagerState = rememberPagerState(pageCount = { tabRoutes.size })
    val pagerScope = rememberCoroutineScope()
    val navRoute = backStackEntry?.destination?.route ?: Routes.MAIN
    val currentRoute = if (navRoute == Routes.MAIN) tabRoutes[pagerState.currentPage] else navRoute
    BackHandler(enabled = navRoute == Routes.MAIN && pagerState.currentPage != 0) {
        pagerScope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(320, easing = FastOutSlowInEasing)) }
    }

    // (next) Launcher app shortcuts that open a page: back to the tab
    // pages first (a drill-down may be open), then Settings + the same
    // scan as its Scan button, or Servers + the QR scanner (a scanned
    // code lands on Servers, as from its own QR button). Runs after this
    // composition, so the NavHost graph below is already set.
    val shortcutRequest by viewModel.shortcutRequest.collectAsStateWithLifecycle()
    LaunchedEffect(shortcutRequest) {
        val request = shortcutRequest ?: return@LaunchedEffect
        // Consumed only at the end: clearing the request recomposes with
        // a new key, which would cancel this effect half-way.
        runCatching { navController.popBackStack(Routes.MAIN, inclusive = false) }
        when (request) {
            ShortcutRequest.SCAN_RESOLVERS -> {
                pagerState.scrollToPage(tabRoutes.indexOf(Routes.SETTINGS))
                viewModel.startShortcutScan()
            }
            ShortcutRequest.ADD_BY_QR -> {
                pagerState.scrollToPage(tabRoutes.indexOf(Routes.SERVERS))
                runCatching {
                    navController.navigate(Routes.QR_SCAN) { launchSingleTop = true }
                }
            }
        }
        viewModel.consumeShortcutRequest()
    }

    val topLevelRoutes = setOf(Routes.HOME, Routes.SERVERS, Routes.SETTINGS, Routes.ABOUT)
    val showChrome = currentRoute in topLevelRoutes
    // (1.0.7) While the page scrolls, the capsule (closed or open)
    // stays in place and fades smoothly to 40% so the content behind
    // it shows through; it stays visible and tappable. About 0.6 s
    // after the scroll stops (finger lifted and any fling over), or on
    // a screen change, it eases back to full.
    // (1.0.7-beta13) The fade no longer goes through composition state.
    // Before, flipping a Boolean at the start and end of every scroll
    // recomposed this whole function (Scaffold, top bar, NavHost) in the
    // middle of the scroll, which showed as a hitch right as the capsule
    // faded. Now the scroll connection animates an Animatable directly,
    // and only the capsule's graphicsLayer reads it (draw phase only).
    val capsuleScope = rememberCoroutineScope()
    val capsuleAlpha = remember { Animatable(1f) }
    val capsuleScroll = remember {
        object : NestedScrollConnection {
            var fadeJob: Job? = null
            var faded = false
            fun fadeTo(target: Float, delayMs: Long, ms: Int) {
                fadeJob?.cancel()
                fadeJob = capsuleScope.launch {
                    if (delayMs > 0) delay(delayMs)
                    capsuleAlpha.animateTo(target, tween(ms, easing = FastOutSlowInEasing))
                }
            }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (kotlin.math.abs(available.y) > 2f) {
                    if (!faded) {
                        faded = true
                        // fade out a little quicker than it comes back; both eased
                        fadeTo(0.4f, 0, 260)
                    }
                }
                return Offset.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                faded = false
                fadeTo(1f, 600, 380)
                return Velocity.Zero
            }
        }
    }
    // (1.0.7) Guide popover (design C): the book icon in the top bar of
    // Home, Servers and Settings opens it; switching page closes it.
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var guideRoute by rememberSaveable { mutableStateOf(Routes.HOME) }
    var guideAnchor by remember { mutableStateOf(Offset.Zero) }
    var tabBarTopPx by remember { mutableStateOf(0f) }
    LaunchedEffect(currentRoute) { guideOpen = false }
    // (1.0.7) Support Unbar: the About page's top-bar button opens the
    // same kind of popover (the donation card left the page).
    var supportOpen by rememberSaveable { mutableStateOf(false) }
    var supportAnchor by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(currentRoute) { supportOpen = false }
    LaunchedEffect(currentRoute) {
        capsuleScroll.fadeJob?.cancel()
        capsuleScroll.faded = false
        capsuleAlpha.snapTo(1f)
    }
    // (1.0.6) Original capsule behaviour: tapping the menu opens it
    // and it stays open across item picks and screen changes. Only
    // the X at the right of the items closes it.

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.graphicsLayer { alpha = splashTransition.contentAlpha },
        // (1.0.5-beta51): no bottom inset — the top-level screens run
        // behind the transparent navigation bar (the TopAppBar keeps
        // its own content below the status bar). Drill-down screens have
        // their own Scaffold, which still keeps clear of it.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (showChrome) {
                // (1.0.25): the TopAppBar's own container color animates
                // (~300ms) on a theme switch, so the bar sat as a stark
                // white/black band while the rest of the UI had already
                // flipped (the content reads colorScheme directly and
                // flips instantly). The background is now drawn by this
                // Box, which reads colorScheme.surface directly and
                // flips instantly too; the TopAppBar itself is
                // transparent, so its internal animation has nothing
                // visible to animate.
                // Edge fade: translucent, like Telegram — the
                // screens scroll behind it. The bar is surface at a
                // flat 82%; only a short 28dp smooth tail starts at
                // this Box's bottom (the actual header bottom), so
                // it ends just under the logo/title and does not
                // cover the Tutorial card. No blur.
                // (1.0.7) see-through top: no flat band any more. The
                // logo/title and the actions sit in their own opaque
                // capsules (like Hark), so behind them one smoothstep
                // fade runs from 55% at the screen top to clear 40dp
                // below the header; the content stays visible, washed out.
                val barColor = MaterialTheme.colorScheme.surface
                Box(
                    modifier = Modifier.drawBehind {
                        val total = size.height + EdgeFade.TOP_TAIL.toPx()
                        drawRect(
                            Brush.verticalGradient(
                                *EdgeFade.stops(barColor, EdgeFade::topAlpha),
                                startY = 0f,
                                endY = total
                            ),
                            size = Size(size.width, total)
                        )
                    }
                ) {
                    // (1.0.31): the Home top bar (logo + moon) stays LTR
                    // in every language — in Persian the bar must not
                    // mirror, so the logo stays left and the theme
                    // toggle stays right. Other routes keep the ambient
                    // direction, so their Persian titles stay right-aligned.
                    val topBarDirection = if (currentRoute == Routes.HOME) LayoutDirection.Ltr else LocalLayoutDirection.current
                    CompositionLocalProvider(LocalLayoutDirection provides topBarDirection) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        ),
                        title = {
                        AnimatedContent(
                            targetState = currentRoute,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(200)) + scaleIn(
                                    initialScale = 0.98f,
                                    animationSpec = tween(200)
                                )).togetherWith(fadeOut(animationSpec = tween(150)))
                            },
                            label = "topBarTitle"
                        ) { route ->
                            // (1.0.7) the title sits in its own opaque
                            // capsule, so it stays readable over the
                            // see-through top. It fades in with the
                            // header logo after the splash.
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        alpha = if (route == Routes.HOME) splashTransition.headerLogoAlpha else 1f
                                    }
                                    // (1.0.8-beta6) Every page: the title box is as tall
                                    // as the actions box beside it (52dp), both centred.
                                    .height(TopBarBoxHeight)
                                    .clip(UnbarBarShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                            when (route) {
                                // (1.0.5): Home shows the approved logo
                                // lockup (wordmark with "by Break The
                                // Barriers" under it), the same image as
                                // Splash and About — Hamed chose option B
                                // (2026-12-02) over the tagline beside it.
                                Routes.HOME -> UnbarLogo(
                                    modifier = Modifier
                                        .onGloballyPositioned { coordinates ->
                                            val pos = coordinates.positionInWindow()
                                            splashTransition.headerLogoBounds =
                                                androidx.compose.ui.geometry.Rect(
                                                    pos.x,
                                                    pos.y,
                                                    pos.x + coordinates.size.width,
                                                    pos.y + coordinates.size.height
                                                )
                                        },
                                    isDark = isDark,
                                    showTagline = true,
                                    iconSize = 42.dp
                                )
                                Routes.SERVERS -> Text(stringResource(R.string.servers_title))
                                Routes.SETTINGS -> Text(stringResource(R.string.settings_title))
                                Routes.ABOUT -> Text(stringResource(R.string.about_title))
                            }
                            } // title capsule
                        }
                    },
                    actions = {
                        // (1.0.7) Home: Guide + logs + theme in one capsule;
                        // Servers/Settings: the Guide icon alone.
                        val actionsKey = when (currentRoute) {
                            Routes.HOME -> 1
                            Routes.SERVERS, Routes.SETTINGS -> 2
                            Routes.ABOUT -> 3
                            else -> 0
                        }
                        AnimatedContent(
                            targetState = actionsKey,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(200))
                                    .togetherWith(fadeOut(animationSpec = tween(150)))
                            },
                            label = "topBarActions"
                        ) { key ->
                            val onHome = key == 1
                            if (key == 3) {
                                // (1.0.7) About: "Support Unbar" (orange heart +
                                // label) in its own capsule, like the Guide icon.
                                Row(
                                    modifier = Modifier
                                        // (1.0.8-beta6) 12dp + the bar's own 4dp: the
                                        // box's right edge lines up with the cards (16dp).
                                        .padding(end = 12.dp)
                                        .height(TopBarBoxHeight)
                                        .clip(UnbarBarShape)
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable { supportOpen = !supportOpen }
                                        .onGloballyPositioned { c ->
                                            val pos = c.positionInRoot()
                                            supportAnchor = Offset(
                                                pos.x + c.size.width / 2f,
                                                pos.y + c.size.height
                                            )
                                        }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = UnbarOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.donate_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            } else if (key != 0) {
                                // Debug shortcut (1.0.38): opens the logs
                                // screen, next to the theme toggle.
                                // (1.0.7) the actions sit in their own
                                // opaque capsule over the see-through top.
                                Row(
                                    modifier = Modifier
                                        // (1.0.8-beta6) 12dp + the bar's own 4dp: the
                                        // box's right edge lines up with the cards (16dp).
                                        .padding(end = 12.dp)
                                        .height(TopBarBoxHeight)
                                        .clip(UnbarBarShape)
                                        .background(MaterialTheme.colorScheme.surface),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // (1.0.7) Guide: opens the Guide popover
                                    // for this page (was a card on the page).
                                    IconButton(
                                        onClick = {
                                            guideRoute = currentRoute
                                            guideOpen = !guideOpen
                                        },
                                        modifier = Modifier.onGloballyPositioned { c ->
                                            val pos = c.positionInRoot()
                                            guideAnchor = Offset(
                                                pos.x + c.size.width / 2f,
                                                pos.y + c.size.height
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MenuBook,
                                            contentDescription = stringResource(R.string.guide_title),
                                            tint = UnbarOrange
                                        )
                                    }
                                    if (onHome) {
                                    // (1.0.5-beta51): only while logs are on in Settings.
                                    if (diagnosticLogsEnabled) {
                                        IconButton(
                                            onClick = {
                                                navController.navigate(Routes.LOGS)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BugReport,
                                                contentDescription = stringResource(R.string.view_logs),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.setThemeMode(
                                                if (isDark) AppThemeMode.LIGHT else AppThemeMode.DARK
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                            // (1.0.5-beta48) screen-reader label (invisible).
                                            contentDescription = stringResource(
                                                if (isDark) R.string.cd_theme_to_light else R.string.cd_theme_to_dark
                                            ),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    } // if (onHome)
                                }
                            }
                        }
                    }
                )
                } // CompositionLocalProvider (Home top bar LTR)
                }
            }
        }
    ) { innerPadding ->
        // (1.0.5-beta51): the content is NOT padded below the top bar
        // any more: the top-level screens scroll behind the
        // translucent bar (like Telegram) and start their content
        // LocalTopBarInset down instead.
        CompositionLocalProvider(
            LocalTopBarInset provides innerPadding.calculateTopPadding(),
            LocalCapsuleExpanded provides capsuleExpanded
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(capsuleScroll)
                // (1.0.6-beta10) Splash exit: the body rises a little
                // and settles from 97% while it fades in. Only the
                // body moves, never the top bar, so the header logo
                // bounds the splash logo lands on stay exact.
                .graphicsLayer {
                    scaleX = splashTransition.contentScale
                    scaleY = splashTransition.contentScale
                    translationY = splashTransition.contentOffsetY
                }
        ) {
            // (A1, 1.0.15): Material motion for navigation.
            // Top-level destinations fade through; drill-downs
            // slide+fade from the END side (RTL-aware: in Persian
            // the end side is the left). Pop is the reverse.
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val fadeThroughEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
                fadeIn(animationSpec = tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200))
            }
            val fadeThroughExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
                fadeOut(animationSpec = tween(150))
            }
            val drillEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
                slideInHorizontally(initialOffsetX = { if (isRtl) -it / 3 else it / 3 }) + fadeIn(animationSpec = tween(250))
            }
            val drillExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
                slideOutHorizontally(targetOffsetX = { if (isRtl) it / 3 else -it / 3 }) + fadeOut(animationSpec = tween(250))
            }
            val drillPopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
                slideInHorizontally(initialOffsetX = { if (isRtl) it / 3 else -it / 3 }) + fadeIn(animationSpec = tween(250))
            }
            val drillPopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
                slideOutHorizontally(targetOffsetX = { if (isRtl) -it / 3 else it / 3 }) + fadeOut(animationSpec = tween(250))
            }
            NavHost(
                navController = navController,
                startDestination = Routes.MAIN
            ) {
                composable(
                    route = Routes.MAIN,
                    enterTransition = fadeThroughEnter,
                    exitTransition = fadeThroughExit,
                    popEnterTransition = fadeThroughEnter,
                    popExitTransition = fadeThroughExit
                ) { mainEntry ->
                    // (1.0.7-beta18) The four top-level pages live in one
                    // horizontal pager: a finger swipe on the page or a tap
                    // on the tab bar slides them (RTL-mirrored), and each
                    // page fades with its distance from the centre, so the
                    // outgoing one fades out while the next fades in.
                    // (1.0.5-beta4, battery) Home is "visible" while this
                    // destination is STARTED and the pager rests on Home:
                    // the latency re-ping runs only then.
                    var mainStarted by remember { mutableStateOf(false) }
                    DisposableEffect(mainEntry) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> mainStarted = true
                                Lifecycle.Event.ON_STOP -> mainStarted = false
                                else -> Unit
                            }
                        }
                        mainEntry.lifecycle.addObserver(observer)
                        onDispose {
                            mainEntry.lifecycle.removeObserver(observer)
                            mainStarted = false
                            viewModel.setHomeVisible(false)
                        }
                    }
                    LaunchedEffect(mainStarted, pagerState.settledPage) {
                        viewModel.setHomeVisible(mainStarted && pagerState.settledPage == 0)
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1
                    ) { page ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val off = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                                    alpha = 1f - off.coerceIn(0f, 1f)
                                }
                        ) {
                            when (page) {
                                0 -> {
                                    val servers by viewModel.servers.collectAsStateWithLifecycle()
                                    // (1.0.21, lag fix): Home collects the settings
                                    // itself, inside its destination — a settings
                                    // change recomposes Home only, not the root.
                                    val settings by viewModel.settings.collectAsStateWithLifecycle()
                                    HomeScreen(
                                        snapshotFlow = viewModel.tunnelSnapshot,
                                        displayStatusFlow = viewModel.displayStatus,
                                        latchedErrorFlow = viewModel.latchedError,
                                        killSwitchHoldingFlow = viewModel.killSwitchHolding,
                                        killSwitchReasonFlow = viewModel.killSwitchReason,
                                        settings = settings,
                                        servers = servers,
                                        dailyUsageBytesFlow = viewModel.dailyUsageBytes,
                                        resolverScanStatusFlow = viewModel.resolverScanStatus,
                                        onScanResolvers = viewModel::testResolvers,
                                        onStopScan = viewModel::stopScan,
                                        onConnectClick = onRequestConnect,
                                        onDisconnectClick = { viewModel.disconnect() },
                                        // (1.0.52): the status-card mode switcher. The
                                        // reconnect goes through onRequestConnect (the
                                        // Activity's startConnectionFlow) so the VPN
                                        // -permission gate still applies when switching
                                        // into VPN mode.
                                        onSwitchMode = { mode -> viewModel.switchMode(mode, onRequestConnect) },
                                        onNavigateToServers = {
                                            pagerScope.launch {
                                                pagerState.animateScrollToPage(1, animationSpec = tween(320, easing = FastOutSlowInEasing))
                                            }
                                        }
                                    )
                                }
                                1 -> {
                                    val servers by viewModel.servers.collectAsStateWithLifecycle()
                                    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
                                    val subscriptionStatus by viewModel.subscriptionStatus.collectAsStateWithLifecycle()
                                    val updatingSubscriptionIds by viewModel.updatingSubscriptionIds.collectAsStateWithLifecycle()
                                    val autoUpdateSubscriptions by viewModel.autoUpdateSubscriptions.collectAsStateWithLifecycle()
                                    val clearSubscriptionUrl by viewModel.clearSubscriptionUrl.collectAsStateWithLifecycle()
                                    val testingIds by viewModel.testingServerIds.collectAsStateWithLifecycle()
                                    val isAutoSelecting by viewModel.isAutoSelecting.collectAsStateWithLifecycle()
                                    val scannedImportText by viewModel.scannedImportText.collectAsStateWithLifecycle()
                                    // (1.0.21, lag fix): Servers only needs the active
                                    // server id — a narrow derived flow, not the whole
                                    // settings object.
                                    val activeServerId by viewModel.activeServerId.collectAsStateWithLifecycle()
                                    val autoFailover by viewModel.autoFailover.collectAsStateWithLifecycle()
                                    val autoSelectOnConnect by viewModel.autoSelectOnConnect.collectAsStateWithLifecycle()
                                    ServersScreen(
                                        servers = servers,
                                        activeServerId = activeServerId,
                                        testingServerIds = testingIds,
                                        isAutoSelecting = isAutoSelecting,
                                        scannedImportText = scannedImportText,
                                        onConsumeScannedImportText = viewModel::consumeScannedImportText,
                                        onOpenQrScanner = { navController.navigate(Routes.QR_SCAN) },
                                        onSelectServer = viewModel::selectServer,
                                        onSaveServer = viewModel::saveServer,
                                        onDeleteServer = viewModel::deleteServer,
                                        onTestServer = viewModel::testServer,
                                        onAutoSelectFastest = viewModel::autoSelectFastestServer,
                                        onExportUri = viewModel::exportServerUri,
                                        onImportConfig = viewModel::importConfigString,
                                        subscriptions = subscriptions,
                                        subscriptionStatus = subscriptionStatus,
                                        updatingSubscriptionIds = updatingSubscriptionIds,
                                        autoUpdateSubscriptions = autoUpdateSubscriptions,
                                        clearSubscriptionUrl = clearSubscriptionUrl,
                                        onConsumeClearSubscriptionUrl = viewModel::consumeClearSubscriptionUrl,
                                        onAddOrUpdateSubscription = viewModel::addOrUpdateSubscription,
                                        onUpdateSubscriptionUrl = viewModel::updateSubscriptionUrl,
                                        onRefreshSubscription = viewModel::refreshSubscription,
                                        onDeleteSubscription = viewModel::deleteSubscription,
                                        onSetAutoUpdateSubscriptions = viewModel::setAutoUpdateSubscriptions,
                                        onClearSubscriptionError = viewModel::clearSubscriptionError,
                                        autoFailover = autoFailover,
                                        onSetAutoFailover = viewModel::setAutoFailover,
                                        autoSelectOnConnect = autoSelectOnConnect,
                                        onSetAutoSelectOnConnect = viewModel::setAutoSelectOnConnect
                                    )
                                }
                                2 -> {
                                    // (1.0.21, lag fix): Settings collects the settings
                                    // itself, inside its destination — a toggle
                                    // recomposes Settings only, not the root.
                                    val settings by viewModel.settings.collectAsStateWithLifecycle()
                                    SettingsScreen(
                                        settings = settings,
                                        socksPasswordFlow = viewModel.socksPassword,
                                        resolverScanStatusFlow = viewModel.resolverScanStatus,
                                        notificationsAllowedFlow = viewModel.notificationsAllowed,
                                        isIgnoringBatteryFlow = viewModel.isIgnoringBattery,
                                        systemVpnProtectionFlow = viewModel.systemVpnProtection,
                                        onSetKillSwitch = viewModel::setKillSwitch,
                                        onScanResolvers = viewModel::scanResolvers,
                                        onStopScan = viewModel::stopScan,
                                        onPauseScan = viewModel::pauseScan,
                                        onResumeScan = viewModel::resumeScan,
                                        onRefreshSystemStatuses = viewModel::refreshSystemStatuses,
                                        onSetConnectionMode = viewModel::setConnectionMode,
                                        onSetResolverConfig = viewModel::setResolverConfig,
                                        onImportResolverList = viewModel::importResolverList,
                                        onClearImportedResolvers = viewModel::clearImportedResolvers,
                                        onClearCustomResolvers = viewModel::clearCustomResolvers,
                                        onSetTcpMode = viewModel::setTcpMode,
                                        onSetScanUdpTcp = viewModel::setScanUdpTcp,
                                        onSetMtu = viewModel::setMtu,
                                        onSetMaxAnswer = viewModel::setMaxAnswer,
                                        onSetSocksConfig = viewModel::setSocksConfig,
                                        onSetBandwidthLimit = viewModel::setBandwidthLimit,
                                        onSetIranGeoBypass = viewModel::setIranGeoBypass,
                                        geoFilesInfo = viewModel::geoFilesInfo,
                                        onUpdateGeoFiles = viewModel::updateGeoFiles,
                                        onSetCustomBypassList = viewModel::setCustomBypassList,
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetShowSpeedsInNotification = viewModel::setShowSpeedsInNotification,
                                        shareStateFlow = viewModel.shareState,
                                        onSetShareEnabled = viewModel::setShareEnabled,
                                        onSetSharePort = viewModel::setSharePort,
                                        onSetShareCredentials = viewModel::setShareCredentials,
                                        onSetShareRequireAuth = viewModel::setShareRequireAuth,
                                        onSetDiagnosticLogsEnabled = viewModel::setDiagnosticLogsEnabled,
                                        onOpenPerAppRouting = { navController.navigate(Routes.PER_APP) },
                                        onOpenNetworkTest = { navController.navigate(Routes.NETWORK_TEST) },
                                        onOpenLogs = { navController.navigate(Routes.LOGS) },
                                        onOpenHistory = { navController.navigate(Routes.HISTORY) },
                                        pathStatsProvider = viewModel::currentPathStats,
                                        autoMtuFlow = viewModel.autoMtu,
                                        measuredAutoMtuFlow = viewModel.measuredAutoMtu,
                                        onRefreshAutoMtuMeasurement = viewModel::refreshMeasuredAutoMtu,
                                        connectedFlow = viewModel.isTunnelConnected,
                                        pendingRestoreFlow = viewModel.pendingRestore,
                                        backupMessageFlow = viewModel.backupMessage,
                                        backupBusyFlow = viewModel.backupBusy,
                                        backupFileName = viewModel::backupFileName,
                                        onWriteBackup = viewModel::writeBackup,
                                        onReadBackup = viewModel::readBackup,
                                        onConfirmRestore = viewModel::confirmRestore,
                                        onDismissRestore = viewModel::dismissRestore,
                                        onConsumeBackupMessage = viewModel::consumeBackupMessage
                                    )
                                }
                                else -> {
                                    AboutScreen(themeMode = themeMode)
                                }
                            }
                        }
                    }
                }

                composable(
                    route = Routes.PER_APP,
                    enterTransition = drillEnter,
                    exitTransition = drillExit,
                    popEnterTransition = drillPopEnter,
                    popExitTransition = drillPopExit
                ) {
                    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
                    // (1.0.21, lag fix): Per-app routing collects the
                    // settings itself, inside its destination.
                    val settings by viewModel.settings.collectAsStateWithLifecycle()
                    PerAppRoutingScreen(
                        mode = settings.perAppMode,
                        selectedPackages = settings.perAppPackages,
                        apps = installedApps,
                        isLoading = isLoadingApps,
                        onLoadApps = viewModel::loadInstalledApps,
                        onUpdate = viewModel::setPerAppRouting,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.NETWORK_TEST,
                    enterTransition = drillEnter,
                    exitTransition = drillExit,
                    popEnterTransition = drillPopEnter,
                    popExitTransition = drillPopExit
                ) {
                    // (1.0.5) Network test.
                    val result by viewModel.networkTest.collectAsStateWithLifecycle()
                    val saved by viewModel.networkSettingsEntries.collectAsStateWithLifecycle()
                    NetworkTestScreen(
                        result = result,
                        savedForThisNetwork = remember(saved, result) { viewModel.savedForThisNetwork() },
                        onStart = viewModel::startNetworkTest,
                        onStop = viewModel::stopNetworkTest,
                        onUseForThisNetwork = viewModel::rememberForThisNetwork,
                        onForget = viewModel::forgetForThisNetwork,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.LOGS,
                    enterTransition = drillEnter,
                    exitTransition = drillExit,
                    popEnterTransition = drillPopEnter,
                    popExitTransition = drillPopExit
                ) {
                    val logs by viewModel.logs.collectAsStateWithLifecycle()
                    // (1.0.5): clearing the log is not undoable, so it asks first.
                    var confirmClearLogs by remember { mutableStateOf(false) }
                    LogsScreen(
                        logs = logs,
                        onClear = { confirmClearLogs = true },
                        onExportText = viewModel::exportLogsText,
                        onBack = { navController.popBackStack() }
                    )
                    if (confirmClearLogs) {
                        AlertDialog(
                            onDismissRequest = { confirmClearLogs = false },
                            title = { Text(stringResource(R.string.clear_logs_title)) },
                            text = { Text(stringResource(R.string.clear_logs_message)) },
                            confirmButton = {
                                Button(shape = UnbarButtonShape, onClick = {
                                    confirmClearLogs = false
                                    viewModel.clearLogs()
                                }) {
                                    Text(stringResource(R.string.clear))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmClearLogs = false }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        )
                    }
                }

                composable(
                    route = Routes.HISTORY,
                    enterTransition = drillEnter,
                    exitTransition = drillExit,
                    popEnterTransition = drillPopEnter,
                    popExitTransition = drillPopExit
                ) {
                    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
                    val monthlyUsage by viewModel.monthlyUsageBytes.collectAsStateWithLifecycle()
                    HistoryScreen(
                        sessions = sessions,
                        monthlyUsageBytes = monthlyUsage,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.QR_SCAN,
                    enterTransition = drillEnter,
                    exitTransition = drillExit,
                    popEnterTransition = drillPopEnter,
                    popExitTransition = drillPopExit
                ) {
                    QrScannerScreen(
                        onScanned = { text ->
                            viewModel.setScannedImportText(text)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            if (showChrome) {
                // Edge fade, bottom edge: one smoothstep gradient
                // over the whole fade + navigation-bar height. Its
                // slope is zero where it starts and where it reaches
                // the flat 82%, so there is no seam line.
                // Drawn above the scrolling content but below the
                // capsule and the Servers FAB, so both keep their
                // own colours. Draw only: no pointer input, so
                // touches reach the content and controls.
                val fadeColor = MaterialTheme.colorScheme.background
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsBottomHeight(
                            LayoutWindowInsets.navigationBars
                                .add(LayoutWindowInsets(bottom = EdgeFade.BOTTOM_TAIL))
                        )
                        .drawBehind {
                            // (1.0.7) One smoothstep fade over the whole
                            // height (tail + navigation bar), with no flat
                            // band: the content stays visible, washed
                            // out, behind the capsule and the nav bar.
                            drawRect(
                                Brush.verticalGradient(
                                    *EdgeFade.stops(fadeColor, EdgeFade::bottomTailAlpha),
                                    startY = 0f,
                                    endY = size.height
                                )
                            )
                        }
                )
                // (1.0.7-beta18) Fixed see-through tab bar (Hark-style
                // text pill) in place of the capsule menu: always open,
                // no X; an orange see-through thumb slides to the page.
                FloatingTabBar(
                    // The thumb follows the pager while a finger drags it.
                    position = if (navRoute == Routes.MAIN) {
                        pagerState.currentPage + pagerState.currentPageOffsetFraction
                    } else {
                        tabRoutes.indexOf(currentRoute).coerceAtLeast(0).toFloat()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // (1.0.7) the Guide popover stops above it
                        .onGloballyPositioned { tabBarTopPx = it.positionInRoot().y }
                        // (1.0.7) faded while the page scrolls
                        .graphicsLayer { alpha = capsuleAlpha.value }
                        // (1.0.5-beta51): the app runs behind the
                        // transparent navigation bar; the capsule
                        // stays 16dp above it.
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    onNavigate = { route ->
                        val page = tabRoutes.indexOf(route).coerceAtLeast(0)
                        if (navRoute != Routes.MAIN) {
                            navController.popBackStack(Routes.MAIN, inclusive = false)
                        }
                        pagerScope.launch {
                            pagerState.animateScrollToPage(page, animationSpec = tween(320, easing = FastOutSlowInEasing))
                        }
                    }
                )
            }

            // (1.0.4, H1): import confirmation. Shown wherever the
            // app is — a deep link can arrive on any screen — and
            // only here is the staged server added, never
            // auto-activated. Dismissing (or Cancel) adds nothing.
            pendingImport?.let { pending ->
                AlertDialog(
                    onDismissRequest = { viewModel.dismissPendingImport() },
                    title = { Text(stringResource(R.string.import_confirm_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.import_confirm_server, pending.name))
                            Text(stringResource(R.string.import_confirm_zone, pending.zone))
                            Text(
                                text = stringResource(
                                    R.string.import_confirm_key_fingerprint,
                                    pending.keyFingerprint
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                            Text(
                                if (pending.willChangeResolvers) {
                                    stringResource(R.string.import_confirm_resolvers_change)
                                } else {
                                    stringResource(R.string.import_confirm_resolvers_unchanged)
                                }
                            )
                            Text(stringResource(R.string.import_confirm_not_activated))
                        }
                    },
                    confirmButton = {
                        Button(shape = UnbarButtonShape, onClick = { viewModel.confirmPendingImport() }) {
                            Text(stringResource(R.string.import_confirm_add))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissPendingImport() }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }

            // (1.0.8) New subscription link: confirm before anything
            // is saved, like an unbar:// link. Cancel saves nothing.
            pendingSubscription?.let { pending ->
                AlertDialog(
                    onDismissRequest = { viewModel.dismissPendingSubscription() },
                    title = { Text(stringResource(R.string.subscription_confirm_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.subscription_confirm_link, pending.host))
                            Text(
                                pluralStringResource(
                                    R.plurals.subscription_confirm_count,
                                    pending.servers.size,
                                    pending.servers.size
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                            // Every server with its zone and key fingerprint,
                            // as "Add this server?" shows them; a long list
                            // scrolls inside the dialog.
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pending.servers.forEach { srv ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = srv.name.ifBlank { srv.zone },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.import_confirm_zone, srv.zone),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.import_confirm_key_fingerprint,
                                                viewModel.keyFingerprintHex(srv.publicKeyB64)
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (pending.skippedCount > 0) {
                                Text(
                                    pluralStringResource(
                                        R.plurals.subscription_confirm_skipped,
                                        pending.skippedCount,
                                        pending.skippedCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(stringResource(R.string.import_confirm_resolvers_unchanged))
                            Text(stringResource(R.string.subscription_confirm_not_activated))
                        }
                    },
                    confirmButton = {
                        Button(shape = UnbarButtonShape, onClick = { viewModel.confirmPendingSubscription() }) {
                            Text(stringResource(R.string.subscription_confirm_add))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissPendingSubscription() }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }

            // (1.0.7) Local crash report from the last run, shown once.
            // Copy or Share hand it to the user; nothing is sent
            // automatically. Any button (or dismiss) deletes it.
            val crashContext = LocalContext.current
            val crashClipboard = LocalClipboardManager.current
            var crashReport by remember { mutableStateOf(CrashReporter.pending(crashContext)) }
            crashReport?.let { report ->
                val done = {
                    CrashReporter.clear(crashContext)
                    crashReport = null
                }
                AlertDialog(
                    onDismissRequest = done,
                    title = { Text(stringResource(R.string.crash_report_title)) },
                    text = { Text(stringResource(R.string.crash_report_body)) },
                    confirmButton = {
                        Button(shape = UnbarButtonShape, onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Unbar crash report")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            runCatching { crashContext.startActivity(Intent.createChooser(send, null)) }
                            done()
                        }) {
                            Text(stringResource(R.string.share_logs))
                        }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = {
                                crashClipboard.setText(AnnotatedString(report))
                                done()
                            }) {
                                Text(stringResource(R.string.copy))
                            }
                            TextButton(onClick = done) {
                                Text(stringResource(R.string.close))
                            }
                        }
                    }
                )
            }

            // An import rejected after staging (e.g. a duplicate
            // found against Room at confirm time, or a bad deep
            // link): show the reason once, then clear it.
            importError?.let { error ->
                AlertDialog(
                    onDismissRequest = { viewModel.consumeImportError() },
                    title = { Text(stringResource(R.string.import_error_title)) },
                    text = { Text(error) },
                    confirmButton = {
                        TextButton(onClick = { viewModel.consumeImportError() }) {
                            Text(stringResource(R.string.close))
                        }
                    }
                )
            }
        }
            } // LocalTopBarInset
    }

    // (1.0.7) the Guide popover sits above the whole Scaffold (top bar,
    // pages and tab bar), so its scrim dims everything behind it.
    GuidePopover(
        visible = guideOpen,
        groups = when (guideRoute) {
            Routes.SERVERS -> serversGuideGroups
            Routes.SETTINGS -> settingsGuideGroups
            else -> homeGuideGroups
        },
        anchor = guideAnchor,
        bottomLimitPx = tabBarTopPx,
        onDismiss = { guideOpen = false }
    )
    SupportPopover(
        visible = supportOpen,
        anchor = supportAnchor,
        bottomLimitPx = tabBarTopPx,
        onDismiss = { supportOpen = false }
    )
    } // Guide overlay Box

}

}

// Capsule colour: UnbarCapsuleBlue (ui/theme/Theme.kt), per theme.

// (1.0.7-beta18) The bottom tab bar: a fixed, see-through pill with the
// four top-level pages as text tabs (Hark-style). The selected tab sits on
// an orange see-through thumb that slides with the same 320 ms ease as the
// page slide. In Persian the order runs right to left (Home on the right):
// the Row and Modifier.offset both follow the layout direction.
@Composable
private fun FloatingTabBar(
    position: Float,
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit
) {
    // (1.0.7-beta21) design B: the old tab icons over their labels; the
    // selected tab gets an orange filled icon and an orange label, the
    // others outlined icons in onSurfaceVariant. (beta24: on a capsule.)
    val items = remember {
        listOf(
            Triple(Routes.HOME, R.string.nav_home, Icons.Rounded.Home to Icons.Outlined.Home),
            Triple(Routes.SERVERS, R.string.nav_servers, Icons.Rounded.Dns to Icons.Outlined.Dns),
            Triple(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings to Icons.Outlined.Settings),
            Triple(Routes.ABOUT, R.string.nav_about, Icons.Rounded.Info to Icons.Outlined.Info)
        )
    }
    val selectedIndex = kotlin.math.round(position).toInt().coerceIn(0, items.size - 1)
    // Labels must fit one line in a quarter of the bar: cap the font scale
    // for the bar only.
    val density = LocalDensity.current
    val barDensity = remember(density) {
        Density(density.density, density.fontScale.coerceAtMost(1.1f))
    }
    // (1.0.7-beta24) Readable over content: the bar sits on a capsule
    // shaped like the old open capsule menu (260x56dp, 16dp corners), in
    // the theme's surface colour (white in light, navy in dark) at 90%.
    // No orange pill: only the selected icon and label turn orange.
    val capsuleColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    CompositionLocalProvider(LocalDensity provides barDensity) {
        BoxWithConstraints(
            modifier = modifier
                .width(260.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(capsuleColor)
        ) {
            val tabWidth = maxWidth / items.size
            Row(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { index, (route, labelRes, icons) ->
                    val isSelected = index == selectedIndex
                    val near = (1f - kotlin.math.abs(position - index)).coerceIn(0f, 1f)
                    val tint = androidx.compose.ui.graphics.lerp(idleColor, UnbarOrange, near)
                    Column(
                        modifier = Modifier
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { onNavigate(route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // (beta24) The icon fills in as its tab is reached: the
                        // filled and outlined versions cross-fade with the
                        // pager position (Home's outline fills in, and so on).
                        Box(modifier = Modifier.size(22.dp)) {
                            Icon(
                                imageVector = icons.second,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer { alpha = 1f - near }
                            )
                            Icon(
                                imageVector = icons.first,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        alpha = near
                                        val k = 0.85f + 0.15f * near
                                        scaleX = k
                                        scaleY = k
                                    }
                            )
                        }
                        Text(
                            text = stringResource(labelRes),
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleMenuIcon(expanded: Boolean) {
    // White hamburger (3 lines; middle line shorter + shifted left),
    // turning into an X when expanded — the approved Model C icon.
    val glyph = com.breakthebarriers.unbar.ui.theme.onFill(UnbarCapsuleBlue)
    Canvas(modifier = Modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.6.dp.toPx()
        val white = glyph
        if (!expanded) {
            drawLine(white, Offset(w * 0.12f, h * 0.28f), Offset(w * 0.88f, h * 0.28f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(white, Offset(w * 0.12f, h * 0.50f), Offset(w * 0.62f, h * 0.50f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(white, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.88f, h * 0.72f), strokeWidth = stroke, cap = StrokeCap.Round)
        } else {
            val m = w * 0.20f
            drawLine(white, Offset(m, m), Offset(w - m, h - m), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(white, Offset(w - m, m), Offset(m, h - m), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

// (1.0.2): every item, selected or not, has the same box (icon,
// 2dp gap, one trimmed label line, the pill's insets), so the icons
// sit on one line, the block is centred in the capsule with equal
// space above and below, and nothing moves when the selection moves.
@Composable
private fun CapsuleMenuItem(icon: ImageVector, labelRes: Int, selected: Boolean) {
    Column(
        modifier = Modifier
            // Equal fixed square for every item, selected or not, so
            // the orange background never changes size with the label.
            .size(width = 53.dp, height = 46.dp)
            .background(
                if (selected) UnbarOrange else Color.Transparent,
                // Nested radius: capsule 16dp - 5dp inset = 11dp.
                RoundedCornerShape(11.dp)
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) com.breakthebarriers.unbar.ui.theme.onFill(UnbarOrange)
                else com.breakthebarriers.unbar.ui.theme.onFill(UnbarCapsuleBlue),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(labelRes),
            fontSize = 12.sp,
            lineHeight = 14.sp,
            // Glyphs centred in the line box and the extra leading
            // trimmed, so the label adds no uneven space below.
            style = LocalTextStyle.current.copy(
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            color = if (selected) com.breakthebarriers.unbar.ui.theme.onFill(UnbarOrange)
                else com.breakthebarriers.unbar.ui.theme.onFill(UnbarCapsuleBlue)
        )
    }
}

@Composable
private fun FloatingCapsuleMenu(
    currentRoute: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit
) {
    // (1.0.6) Original capsule behaviour restored, with the current
    // shape, height and transparency unchanged: open is 260dp wide
    // (slightly narrower) and 56dp tall at 92% opacity, closed is
    // still 56dp. The X close button sits at the physical right of
    // the items (4dp start inset + four equal 53dp items + 44dp X).
    // Picking an item, tapping outside, Back and screen changes do
    // not close it; only the X does. In Persian the item order stays
    // right-to-left (Home nearest the X); in English it is
    // left-to-right. The row itself is laid out LTR so the X is on
    // the physical right in both languages.
    val capsuleWidth by animateDpAsState(
        targetValue = if (expanded) 260.dp else 56.dp,
        animationSpec = tween(220),
        label = "capsuleMenuWidth"
    )
    val toggleWidth by animateDpAsState(
        targetValue = if (expanded) 44.dp else 56.dp,
        animationSpec = tween(220),
        label = "capsuleToggleWidth"
    )
    val items = remember {
        listOf(
            Triple(Routes.HOME, R.string.nav_home, Icons.Rounded.Home),
            Triple(Routes.SERVERS, R.string.nav_servers, Icons.Rounded.Dns),
            Triple(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings),
            Triple(Routes.ABOUT, R.string.nav_about, Icons.Rounded.Info)
        )
    }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val orderedItems = if (isRtl) items.reversed() else items
    // The capsule keeps its fixed size (260x56dp open), so its labels
    // cannot grow without bound: cap the effective font scale for
    // the capsule content only (dp sizes are untouched) so the
    // longest labels ("Settings" / "تنظیمات") always fit their
    // equal 53dp square on one line, with no ellipsis.
    val density = LocalDensity.current
    val capsuleDensity = remember(density) {
        Density(density.density, density.fontScale.coerceAtMost(1.1f))
    }
    val toggleDescription = stringResource(
        if (expanded) R.string.cd_close_menu else R.string.cd_open_menu
    )

    Surface(
        modifier = modifier
            .width(capsuleWidth)
            .height(56.dp),
        shape = RoundedCornerShape(16.dp),
        // (1.0.5-beta51): slightly see-through, so the screen shows
        // behind the capsule.
        color = UnbarCapsuleBlue.copy(alpha = 0.92f),
        // (1.0.5-beta52): no shadow. Android draws an elevation shadow
        // only around the edges of a see-through shape, so the middle
        // showed as a lighter rectangle through the 82% fill.
        shadowElevation = 0.dp
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Ltr,
            LocalDensity provides capsuleDensity
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(animationSpec = tween(180)),
                    exit = fadeOut(animationSpec = tween(120)),
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                ) {
                    Row(
                        modifier = Modifier
                            .requiredWidth(216.dp)
                            .fillMaxHeight()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        orderedItems.forEach { (route, labelRes, icon) ->
                            val isSelected = currentRoute == route
                            Box(
                                modifier = Modifier
                                    .width(53.dp)
                                    .fillMaxHeight()
                                    .semantics { selected = isSelected }
                                    .clickable(role = Role.Tab) { onNavigate(route) },
                                contentAlignment = Alignment.Center
                            ) {
                                CapsuleMenuItem(icon, labelRes, isSelected)
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(toggleWidth)
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .semantics { contentDescription = toggleDescription }
                        .clickable(role = Role.Button) { onExpandedChange(!expanded) },
                    contentAlignment = Alignment.Center
                ) {
                    CapsuleMenuIcon(expanded = expanded)
                }
            }
        }
    }
}
