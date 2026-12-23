package com.breakthebarriers.unbar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.animation.ValueAnimator
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.view.animation.PathInterpolator
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.ui.MainViewModel
import com.breakthebarriers.unbar.ui.ShortcutRequest
import com.breakthebarriers.unbar.ui.SplashTransitionGeometry
import com.breakthebarriers.unbar.ui.SplashTransitionState
import com.breakthebarriers.unbar.ui.UnbarApp
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// (next) Launcher app shortcuts (res/xml/shortcuts.xml). The launcher
// starts MainActivity explicitly with one of these actions.
internal object AppShortcuts {
    const val ACTION_TOGGLE = "com.breakthebarriers.unbar.action.SHORTCUT_TOGGLE"
    const val ACTION_SCAN = "com.breakthebarriers.unbar.action.SHORTCUT_SCAN"
    const val ACTION_QR = "com.breakthebarriers.unbar.action.SHORTCUT_QR"
}

class MainActivity : AppCompatActivity() {

    private companion object {
        // ~100ms at 60Hz: enough for Home's first layout pass.
        const val MAX_HEADER_WAIT_FRAMES = 6
        const val SPLASH_LISTENER_GRACE_MS = 400L
    }

    private val viewModel: MainViewModel by viewModels()

    // The language applied in attachBaseContext on this launch. The
    // LaunchedEffect below only calls setApplicationLocales when the
    // stored language CHANGES while the app is running (user picks a
    // language in Settings) — never on cold start. Comparing against
    // AppCompatDelegate.getApplicationLocales() on first composition
    // was the race that recreated the activity on cold start (the
    // DataStore read could lag behind attachBaseContext), producing
    // the ~0.5s solid black flash.
    private var appliedLanguage: AppLanguage? = null

    // Main-thread handler for the splash watchdog and the 3 s
    // invalidate; its callbacks are dropped in onDestroy so they can
    // never run on a destroyed activity.
    private val splashHandler = Handler(Looper.getMainLooper())


    // Apply the stored app language BEFORE the activity is created.
    // The LaunchedEffect in onCreate applies the language via
    // AppCompatDelegate.setApplicationLocales, which recreates a
    // running activity — on cold start that recreation is the ~0.5s
    // solid black flash (nothing is drawn while the activity is torn
    // down and rebuilt) and it also destroys the first activity
    // instance before the splash ever draws, so the logo + spinner
    // are never seen. By applying the locale here, up-front:
    //  - setApplicationLocales is called while no activity is running
    //    yet, so nothing is recreated;
    //  - the stored locales already match the target when the
    //    LaunchedEffect runs, so it does not call setApplicationLocales
    //    again (its `!=` check is false);
    //  - the base context is wrapped so the activity's resources use
    //    the right locale from the very first frame.
    // The LaunchedEffect stays as-is for RUNTIME language changes
    // (user picks a language in Settings while the app is running —
    // a recreation there is expected and acceptable).
    override fun attachBaseContext(newBase: Context) {
        val language = SettingsRepository.readLanguageSync(newBase)
        appliedLanguage = language
        val targetLocales = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            AppLanguage.ENGLISH -> LocaleListCompat.forLanguageTags("en")
            AppLanguage.PERSIAN -> LocaleListCompat.forLanguageTags("fa")
        }
        if (AppCompatDelegate.getApplicationLocales() != targetLocales) {
            AppCompatDelegate.setApplicationLocales(targetLocales)
        }
        val wrapped = if (targetLocales.isEmpty) {
            newBase
        } else {
            val locale = targetLocales[0]
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            newBase.createConfigurationContext(config)
        }
        super.attachBaseContext(wrapped)
    }

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            viewModel.connect()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        proceedWithConnection()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The ONLY splash is the system splash, held by AndroidX
        // core-splashscreen until the first Home frame is ready
        // (viewModel.showHome: settings + servers loaded). There
        // is no Compose splash/logo/spinner underneath to redraw:
        // beta7 video frames showed system splash -> launcher for
        // one frame -> black -> Compose splash, because the
        // framework splash exited before Compose painted and a
        // pre-draw hold cannot keep it up. The keep-on-screen
        // condition is the structural fix. Safety cap 3s so the
        // splash can never hang; showHome itself also times out.
        // Forced light/dark picks the matching starting theme
        // before install, so background/logo never flip.
        val forcedDark = when (SettingsRepository.readThemeModeSync(this)) {
            AppThemeMode.SYSTEM -> isSystemDarkNow()
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
        }
        setTheme(
            if (forcedDark) R.style.Theme_Unbar_StartingDark
            else R.style.Theme_Unbar_StartingLight
        )
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !viewModel.showHome.value &&
                SystemClock.uptimeMillis() - splashStartMs < 3000L
        }
        // Model 2 exit: the splash logo shrinks/moves onto the
        // exact Home header logo (~550ms) while Home fades in.
        // Only on a fresh launch; a recreated activity (language
        // change) shows Home directly with no transition.
        val splashTransition = SplashTransitionState(active = savedInstanceState == null)
        if (savedInstanceState == null) {
            var exitFired = false
            splashScreen.setOnExitAnimationListener { provider ->
                exitFired = true
                runSplashExitSafe(provider, splashTransition, forcedDark)
            }
            // (1.0.7) Some phones (battery saver on Xiaomi/HyperOS, some
            // launch paths) never show the system splash, so its exit
            // listener never fires and Home stayed invisible until the
            // 4 s safety. Once Home is ready and its header measured,
            // give the listener a short grace, then reveal Home at once.
            val main = splashHandler
            val startMs = SystemClock.uptimeMillis()
            var readyAtMs = 0L
            val watch = object : Runnable {
                override fun run() {
                    if (exitFired || splashTransition.finished) return
                    val now = SystemClock.uptimeMillis()
                    if (readyAtMs == 0L && viewModel.showHome.value &&
                        splashTransition.headerLogoBounds != null) readyAtMs = now
                    val graceOver = readyAtMs != 0L && now - readyAtMs >= SPLASH_LISTENER_GRACE_MS
                    if (graceOver || now - startMs >= 4000L) {
                        val saver = runCatching {
                            (getSystemService(POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
                        }.getOrDefault(false)
                        splashLog(
                            "exit listener never fired (no system splash); own logo exit after " +
                                "${now - startMs} ms, powerSave=$saver api=${Build.VERSION.SDK_INT}"
                        )
                        // (1.0.7-beta33) Same logo glide without the system
                        // splash: an overlay drawn exactly like the launch
                        // window (logo 148x64dp, 30dp above centre) runs the
                        // same animation onto the Home header.
                        runCatching { runOwnSplashExit(splashTransition, forcedDark) }
                            .onFailure {
                                splashLog("own exit failed: ${it.javaClass.simpleName}: ${it.message}", error = true)
                                if (!splashTransition.finished) splashTransition.finish()
                            }
                        return
                    }
                    main.postDelayed(this, 50)
                }
            }
            main.postDelayed(watch, 50)
        } else {
            splashScreen.setOnExitAnimationListener { removeSplash(it) }
        }
        super.onCreate(savedInstanceState)
        // Wake a frame at the safety cap so the condition is
        // re-evaluated even if nothing recomposes.
        splashHandler.postDelayed(
            { window.decorView.invalidate() }, 3050
        )
        // A deep link is imported once: not again when the activity is
        // recreated (language change, rotation, process restore), and
        // not when the user relaunches the task from Recents, which
        // replays the original VIEW intent.
        val fromHistory = ((intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !fromHistory) {
            handleIncomingUri(intent)
            // (next) Same once-only rule for an app shortcut: a
            // recreation or a relaunch from Recents (which replays the
            // shortcut's intent) must not toggle or scan again.
            handleShortcut(intent)
        }
        // (1.0.5-beta51): edge to edge. The navigation bar (Android's
        // home / back buttons) is transparent, like Telegram: the app
        // draws behind it. The status bar is transparent too, with
        // the same fade (see the root Box below).
        applySystemBars(dark = forcedDark)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val appDark = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            // The navigation bar's button colour follows the app's own
            // theme (light buttons on the dark theme, dark on light),
            // not the system's, so the buttons stay readable when the
            // app theme differs from the system theme.
            DisposableEffect(appDark) {
                applySystemBars(dark = appDark)
                onDispose {}
            }

            LaunchedEffect(settings.language) {
                // Only a genuine runtime change recreates the activity.
                // On cold start settings.language already equals the
                // language applied in attachBaseContext, so this is a
                // no-op and the activity is never recreated.
                if (appliedLanguage != null && settings.language != appliedLanguage) {
                    val targetLocales = when (settings.language) {
                        AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
                        AppLanguage.ENGLISH -> LocaleListCompat.forLanguageTags("en")
                        AppLanguage.PERSIAN -> LocaleListCompat.forLanguageTags("fa")
                    }
                    AppCompatDelegate.setApplicationLocales(targetLocales)
                    appliedLanguage = settings.language
                }
            }

            val isRtl = when (settings.language) {
                AppLanguage.PERSIAN -> true
                AppLanguage.ENGLISH -> false
                AppLanguage.SYSTEM -> Locale.getDefault().language == "fa"
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                // (1.0.5-beta51): both system bars are transparent and
                // the app runs behind them, like Telegram. Each top bar
                // (Material TopAppBar) still keeps its content below
                // the status bar. The ime padding keeps text fields
                // above the keyboard (edge to edge turns off the
                // window's own resize).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.ime)
                ) {
                    // Edge fade lives in UnbarApp (top bar flat 82%
                    // + short 28dp tail; bottom smooth tail below the
                    // capsule), so no second system-bar fade is
                    // drawn here — it would darken the bars twice.
                    UnbarApp(
                        viewModel = viewModel,
                        onRequestConnect = { startConnectionFlow() },
                        splashTransition = splashTransition
                    )
                }
            }
        }
    }

    // (1.0.7) Splash diagnostics go to logcat only: they are no use to
    // the people reading the in-app Logs screen, so they no longer
    // reach it (user's request 2026-12-21).
    private fun splashLog(message: String, error: Boolean = false) {
        if (error) android.util.Log.e("UnbarSplash", message) else android.util.Log.i("UnbarSplash", message)
    }

    // (1.0.7) Any failure in the custom exit animation must never
    // close the app: drop the splash and show Home instead.
    private fun runSplashExitSafe(
        provider: androidx.core.splashscreen.SplashScreenViewProvider,
        transition: SplashTransitionState,
        dark: Boolean,
        attempt: Int = 0
    ) {
        try {
            runSplashExit(provider, transition, dark, attempt)
        } catch (e: Exception) {
            android.util.Log.w("UnbarSplash", "exit animation failed", e)
            splashLog("exit failed: ${e.javaClass.simpleName}: ${e.message}", error = true)
            runCatching { removeSplash(provider) }
            runCatching { if (!transition.finished) transition.finish() }
        }
    }

    private fun runSplashExit(
        provider: androidx.core.splashscreen.SplashScreenViewProvider,
        transition: SplashTransitionState,
        dark: Boolean,
        attempt: Int = 0
    ) {
        val splashView = provider.view
        animateSplashExit(
            splashView = splashView,
            iconProvider = { runCatching { provider.iconView }.getOrNull() },
            transition = transition,
            dark = dark,
            attempt = attempt,
            retry = { next -> runSplashExitSafe(provider, transition, dark, next) },
            remove = { removeSplash(provider) }
        )
    }

    // (1.0.7-beta33) No system splash (the exit listener never fired):
    // put up an overlay that looks exactly like the launch window, then
    // run the same logo glide on it.
    private fun runOwnSplashExit(transition: SplashTransitionState, dark: Boolean) {
        val decor = window.decorView as android.view.ViewGroup
        val d = resources.displayMetrics.density
        val overlay = android.widget.FrameLayout(this).apply {
            setBackgroundColor(if (dark) 0xFF101722.toInt() else 0xFFF6F9FD.toInt())
            isClickable = true
        }
        val logo = android.widget.ImageView(this).apply {
            setImageResource(if (dark) R.drawable.unbar_logo_dark else R.drawable.unbar_logo_light)
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
        }
        overlay.addView(
            logo,
            android.widget.FrameLayout.LayoutParams(
                (148 * d).toInt(), (64 * d).toInt(), android.view.Gravity.CENTER
            ).apply { bottomMargin = (60 * d).toInt() }
        )
        decor.addView(
            overlay,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        var gone = false
        val remove = {
            if (!gone) {
                gone = true
                runCatching { decor.removeView(overlay) }
                applySystemBars(barsDark)
            }
        }
        fun start(attempt: Int) {
            try {
                animateSplashExit(
                    splashView = overlay,
                    iconProvider = { logo },
                    transition = transition,
                    dark = dark,
                    attempt = attempt,
                    retry = { next -> start(next) },
                    remove = remove
                )
            } catch (e: Exception) {
                splashLog("own exit failed: ${e.javaClass.simpleName}: ${e.message}", error = true)
                remove()
                if (!transition.finished) transition.finish()
            }
        }
        // Lay the overlay out first so the logo has its window position.
        overlay.post { start(0) }
    }

    private fun animateSplashExit(
        splashView: android.view.View,
        iconProvider: () -> android.view.View?,
        transition: SplashTransitionState,
        dark: Boolean,
        attempt: Int,
        retry: (Int) -> Unit,
        remove: () -> Unit
    ) {
        // (1.0.7) core-splashscreen 1.0.1 reads the platform icon view
        // with a non-null check: on Android 12+ phones whose system
        // splash has no icon view (some OEM launchers, launches from a
        // notification or a shortcut) the getter threw a
        // NullPointerException and the app closed on launch.
        val iconView: android.view.View? = iconProvider()
        val header = transition.headerLogoBounds
        // The exit can fire before Home's header has been laid out
        // (bounds still null) -> it used to fall back to a plain
        // fade with no logo travel. Wait a few frames for it.
        if (header == null && iconView != null && attempt < MAX_HEADER_WAIT_FRAMES) {
            splashView.postOnAnimation { retry(attempt + 1) }
            return
        }
        val reducedMotion = try {
            Settings.Global.getFloat(
                contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) == 0f
        } catch (e: Exception) {
            false
        }
        val iconLocation = IntArray(2)
        iconView?.getLocationInWindow(iconLocation)
        val landing = if (!reducedMotion && iconView != null && header != null) {
            val iconLeft = iconLocation[0].toFloat()
            val iconTop = iconLocation[1].toFloat()
            // Measure the real drawn lockup; fall back to the 288dp
            // canvas assumption only if it cannot be measured.
            measureDrawnLogo(iconView, iconLeft, iconTop)?.let { logo ->
                SplashTransitionGeometry.landingFromLogo(logo, iconLeft, iconTop, header)
            } ?: SplashTransitionGeometry.landing(
                iconLeft = iconLeft,
                iconTop = iconTop,
                iconWidth = iconView.width.toFloat(),
                iconHeight = iconView.height.toFloat(),
                header = header
            )
        } else null
        // Diagnostics: which branch ran (logcat only).
        val diag = "exit api=${Build.VERSION.SDK_INT} icon=${iconView?.javaClass?.simpleName}" +
            " ${iconView?.width}x${iconView?.height} header=$header attempt=$attempt" +
            " reducedMotion=$reducedMotion landing=${landing != null}"
        splashLog(diag)
        // Fade only the splash background; the icon keeps travelling.
        val bgColor = if (dark) 0xFF101722.toInt() else 0xFFF6F9FD.toInt()
        val background = ColorDrawable(bgColor)
        splashView.background = background
        if (landing != null && iconView != null) {
            iconView.pivotX = landing.pivotX
            iconView.pivotY = landing.pivotY
        }
        val rise = if (reducedMotion) 0f
            else SplashTransitionGeometry.ENTRY_RISE_DP * resources.displayMetrics.density
        if (!reducedMotion) {
            transition.contentScale = SplashTransitionGeometry.ENTRY_SCALE_FROM
            transition.contentOffsetY = rise
        }
        var removed = false
        fun finish() {
            if (removed) return
            removed = true
            // Swap in the same frame: header logo appears exactly
            // where the splash logo landed, then splash is removed.
            transition.finish()
            remove()
        }
        val duration = if (landing != null) {
            SplashTransitionGeometry.DURATION_MS
        } else {
            SplashTransitionGeometry.REDUCED_MOTION_DURATION_MS
        }
        ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            // Emphasized decelerate: quick start, long gentle settle.
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                background.alpha = ((1f - f) * 255).toInt().coerceIn(0, 255)
                transition.contentAlpha =
                    if (landing != null) SplashTransitionGeometry.contentAlpha(f) else f
                if (!reducedMotion) {
                    transition.contentScale = SplashTransitionGeometry.entryScale(f)
                    transition.contentOffsetY = rise * (1f - f)
                }
                if (landing != null && iconView != null) {
                    val scale = 1f + (landing.scale - 1f) * f
                    iconView.scaleX = scale
                    iconView.scaleY = scale
                    iconView.translationX = landing.translationX * f
                    iconView.translationY = landing.translationY * f
                } else if (iconView != null) {
                    // No landing (header not measurable): fade the
                    // logo out with the splash instead of popping.
                    iconView.alpha = 1f - f
                }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = finish()
                override fun onAnimationCancel(animation: android.animation.Animator) = finish()
            })
            start()
        }
    }

    /**
     * Visible pixel bounds of the splash lockup, in window
     * coordinates. Renders the icon view once into a small bitmap
     * and scans alpha, so it is correct whatever size/mask the
     * system or OEM renderer used for the 288dp canvas.
     */
    private fun measureDrawnLogo(
        iconView: android.view.View,
        iconLeft: Float,
        iconTop: Float
    ): androidx.compose.ui.geometry.Rect? {
        val w = iconView.width
        val h = iconView.height
        if (w <= 0 || h <= 0) return null
        return try {
            // Half resolution is plenty for a bounds scan.
            val s = 0.5f
            val bw = (w * s).toInt().coerceAtLeast(1)
            val bh = (h * s).toInt().coerceAtLeast(1)
            val bitmap = android.graphics.Bitmap.createBitmap(
                bw, bh, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bitmap)
            canvas.scale(s, s)
            iconView.draw(canvas)
            val pixels = IntArray(bw * bh)
            bitmap.getPixels(pixels, 0, bw, 0, 0, bw, bh)
            bitmap.recycle()
            var minX = bw; var minY = bh; var maxX = -1; var maxY = -1
            for (y in 0 until bh) {
                val row = y * bw
                for (x in 0 until bw) {
                    if ((pixels[row + x] ushr 24) > 24) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < 0) return null
            androidx.compose.ui.geometry.Rect(
                iconLeft + minX / s,
                iconTop + minY / s,
                iconLeft + (maxX + 1) / s,
                iconTop + (maxY + 1) / s
            )
        } catch (e: Throwable) {
            null
        }
    }

    private fun isSystemDarkNow(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    // Transparent status and navigation bars. dark = the app theme is
    // dark, so the bar icons are light. Android 10+ would otherwise
    // lay a grey contrast scrim over the 3-button navigation bar, so
    // that is turned off too.
    // (1.0.7) The theme the bars were last set for, so they can be set
    // again once the splash is gone.
    private var barsDark = false

    // (1.0.7) Removing the splash makes Android restore the system bar
    // colours of the window theme (#F6F9FD / #101722, opaque), which
    // overwrote the transparent bars set in onCreate: on a cold start
    // the top and bottom bars stayed solid until the theme was switched
    // (that re-runs applySystemBars). Set them again right after the
    // removal, and once more on the next frame in case the platform
    // applies its restore late.
    private fun removeSplash(provider: androidx.core.splashscreen.SplashScreenViewProvider) {
        try {
            provider.remove()
        } finally {
            applySystemBars(barsDark)
            window.decorView.post { applySystemBars(barsDark) }
        }
    }

    private fun applySystemBars(dark: Boolean) {
        barsDark = dark
        val t = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }

    override fun onDestroy() {
        splashHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingUri(intent)
        handleShortcut(intent)
    }

    // (next) Launcher app shortcuts. Unknown actions are ignored.
    //  - Connect/Disconnect: like the Home button. Connected or busy
    //    (connecting / disconnecting) -> disconnect; otherwise connect
    //    with the current selection through startConnectionFlow, so the
    //    notification and VPN permission flows run as usual. With no
    //    server saved, Home (which offers Add server) is all it shows.
    //  - Scan resolvers / Add with QR: handed to the UI (UnbarApp).
    // Waits for the stored settings and servers (isReady) first, so the
    // decision never reads defaults (e.g. VPN mode for a Proxy user).
    private fun handleShortcut(intent: Intent?) {
        when (intent?.action) {
            AppShortcuts.ACTION_TOGGLE -> lifecycleScope.launch {
                withTimeoutOrNull(5000L) { viewModel.isReady.first { it } }
                viewModel.awaitStoredSettings()
                val status = viewModel.tunnelSnapshot.value.status
                if (status == TunnelStatus.CONNECTED ||
                    status == TunnelStatus.CONNECTING ||
                    status == TunnelStatus.DISCONNECTING
                ) {
                    viewModel.disconnect()
                } else if (viewModel.hasServers()) {
                    startConnectionFlow()
                }
            }
            AppShortcuts.ACTION_SCAN -> viewModel.requestShortcut(ShortcutRequest.SCAN_RESOLVERS)
            AppShortcuts.ACTION_QR -> viewModel.requestShortcut(ShortcutRequest.ADD_BY_QR)
            else -> Unit
        }
    }

    private fun handleIncomingUri(intent: Intent?) {
        // (1.0.4, H1): only an explicit ACTION_VIEW deep link is an
        // import — any other intent carrying an unbar:// string
        // (e.g. a VIEW-less intent another app fires at us) is
        // ignored, so a link cannot silently import a server.
        if (intent?.action != Intent.ACTION_VIEW) return
        val dataString = intent.dataString ?: return
        if (dataString.startsWith("unbar://", ignoreCase = true)) {
            viewModel.requestDeepLinkImport(dataString)
        }
    }

    private fun startConnectionFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        proceedWithConnection()
    }

    private fun proceedWithConnection() {
        if (viewModel.settings.value.connectionMode == ConnectionMode.VPN) {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                vpnConsentLauncher.launch(prepareIntent)
                return
            }
        }
        viewModel.connect()
    }
}
