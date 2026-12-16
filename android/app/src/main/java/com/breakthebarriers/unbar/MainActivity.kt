package com.breakthebarriers.unbar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.ui.MainViewModel
import com.breakthebarriers.unbar.ui.UnbarApp
import com.breakthebarriers.unbar.ui.theme.UnbarDarkBg
import com.breakthebarriers.unbar.ui.theme.UnbarLightBg
import java.util.Locale

class MainActivity : AppCompatActivity() {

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
        super.onCreate(savedInstanceState)
        // (1.0.6) No system-splash exit animation: the OEM fade/scale
        // drew a second, offset copy of the lockup over the Compose
        // splash (the visible flicker/ghost in beta4). Removing the
        // system splash the moment it would exit leaves only the
        // identical Compose splash underneath.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        // The Compose splash (SplashScreen, shown by UnbarApp)
        // stays until the app data is ready (showHome); the 5s
        // timeout inside showHome is the safety net, so the splash
        // can never hang. The branded windowBackground (see
        // themes.xml) covers the window before the first frame, so
        // there is no white flash.
        handleIncomingUri(intent)
        // (1.0.5-beta51): edge to edge. The navigation bar (Android's
        // home / back buttons) is transparent, like Telegram: the app
        // draws behind it. The status bar is transparent too, with
        // the same fade (see the root Box below).
        applySystemBars(dark = isSystemDarkNow())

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
                var splashFinished by rememberSaveable { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.ime)
                ) {
                    UnbarApp(
                        viewModel = viewModel,
                        onRequestConnect = { startConnectionFlow() },
                        onSplashFinished = { splashFinished = true }
                    )
                    // The bar fades use the main-screen background, which
                    // differs slightly from the splash background; drawing
                    // them over the splash made pale bands at the top and
                    // bottom during the handoff.
                    if (splashFinished) {
                    // A soft fade behind the navigation bar, from the
                    // app background (bottom) to clear (top), so the
                    // buttons stay readable over content. Draw only:
                    // it takes no touches, so taps reach the app.
                    val fadeColor = if (appDark) UnbarDarkBg else UnbarLightBg
                    // The same fade at the top, behind the status bar:
                    // app background at the top edge to clear below it.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .windowInsetsTopHeight(WindowInsets.statusBars.add(WindowInsets(top = 16.dp)))
                            .background(
                                Brush.verticalGradient(
                                    0f to fadeColor.copy(alpha = 0.92f),
                                    0.55f to fadeColor.copy(alpha = 0.55f),
                                    1f to fadeColor.copy(alpha = 0f)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsBottomHeight(WindowInsets.navigationBars.add(WindowInsets(bottom = 16.dp)))
                            .background(
                                Brush.verticalGradient(
                                    0f to fadeColor.copy(alpha = 0f),
                                    0.45f to fadeColor.copy(alpha = 0.55f),
                                    1f to fadeColor.copy(alpha = 0.92f)
                                )
                            )
                    )
                    }
                }
            }
        }
    }

    private fun isSystemDarkNow(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    // Transparent status and navigation bars. dark = the app theme is
    // dark, so the bar icons are light. Android 10+ would otherwise
    // lay a grey contrast scrim over the 3-button navigation bar, so
    // that is turned off too.
    private fun applySystemBars(dark: Boolean) {
        val t = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingUri(intent)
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
