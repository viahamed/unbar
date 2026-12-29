package com.breakthebarriers.unbar

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.db.UnbarDatabase
import com.breakthebarriers.unbar.data.logs.CrashReporter
import com.breakthebarriers.unbar.data.logs.LogStore
import com.breakthebarriers.unbar.data.security.SocksPasswordStore
import com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge
import com.breakthebarriers.unbar.data.tunnel.ShareManager
import com.breakthebarriers.unbar.data.tunnel.TunnelManager
import com.breakthebarriers.unbar.data.upgrade.UpgradeRunner
import com.breakthebarriers.unbar.model.LogLevel
import com.breakthebarriers.unbar.tunnel.HevSocks5Tunnel
import com.breakthebarriers.unbar.tunnel.HevStallCounter
import com.breakthebarriers.unbar.ui.theme.UnbarPalette
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: UnbarApplication) {
    val logStore = LogStore()
    val passwordStore = SocksPasswordStore(application)
    val settingsRepository = SettingsRepository(application, passwordStore)
    val database = UnbarDatabase.getInstance(application)
    val dao = database.unbarDao()
    val coreBridge = CoreTunnelBridge().apply {
        failureLog = { message -> logStore.error("CoreTunnelBridge", message) }
    }
    val tunnelManager = TunnelManager(
        context = application,
        settingsRepo = settingsRepository,
        dao = dao,
        logStore = logStore,
        bridge = coreBridge
    )
 // Connection sharing over a hotspot / Wi-Fi.
    val shareManager = ShareManager(
        context = application,
        settingsRepo = settingsRepository,
        tunnelManager = tunnelManager,
        bridge = coreBridge,
        logStore = logStore
    )

 // (next) True once this start's upgrade run (UpgradeRunner) has
 // finished. The splash gate and the VPN connect path wait for it,
 // so nothing acts on pre-migration settings or caches.
    val upgradeDone: StateFlow<Boolean> get() = UpgradeRunner.done
}

// minSdk 21: the platform loads every dex natively, so a plain
// Application (no MultiDexApplication) is enough.
class UnbarApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
 // Local crash report: installed first, so a crash in
 // the rest of start-up is caught too. Nothing is ever sent.
        CrashReporter.install(this)
 // (next) Versioned upgrades: decide fresh install vs existing
 // install from the files on disk BEFORE anything below reads or
 // seeds stored data (the theme mirror right below would).
        val startInfo = UpgradeRunner.prepare(this)
 // The previous run was another build (the update just
 // installed): its Go crash / crash report belongs to that
 // build, not this one. Dropped before collectGoCrash below
 // would stamp an old Go crash with this version.
        if (startInfo.previousRunOtherVersion) {
            CrashReporter.dropReportsFromOtherVersions(this)
        }
 // Register/migrate the stored Light/Dark/System choice with
 // Android itself, so the next cold-start system splash is
 // already in the app theme from its first frame.
        SettingsRepository.applyStoredThemeModeToSystem(this)
 // The user's custom colours, before any screen or widget draws.
        UnbarPalette.load(this)
        ForegroundTracker.register(this)
        container = AppContainer(this)
        CrashReporter.recentLogs = { container.logStore.formatForExport() }
 // A Go crash from the last run becomes the pending report now
 // (a tiny file), so the UI sees it on its first frame.
        CrashReporter.collectGoCrash(this)
 // The connected stats loop ticks every
 // 10s while nobody watches; the app coming to the foreground
 // wakes it so the UI gets fresh numbers at once.
        ForegroundTracker.onForegroundChanged = { foreground ->
            if (foreground) container.tunnelManager.wakeStatsLoop()
        }
 // Geo lists live in app storage, downloaded after install.
        container.coreBridge.setGeoDir(File(filesDir, "geo").absolutePath)
 // Route bridge lifecycle/failure messages into the in-app
 // diagnostic log (not just logcat), so a bridge failure is
 // visible on the Logs screen. LogStore drops INFO/WARN when
 // diagnostic logging is off, but ERROR is always kept.
        HevSocks5Tunnel.logSink = { level, message ->
            when (level) {
                LogLevel.INFO -> container.logStore.info("HevSocks5Tunnel", message)
 // splice_f EAGAIN fires up to once a second
 // during any upload stall and filled the 500-line buffer.
 // Count it here; the 20s Stats tick writes one summary.
                LogLevel.WARN -> if (message.contains("splice_f EAGAIN")) {
                    HevStallCounter.record(message)
                } else {
                    container.logStore.warn("HevSocks5Tunnel", message)
                }
                LogLevel.ERROR -> container.logStore.error("HevSocks5Tunnel", message)
            }
        }
 // Apply the saved diagnostic-logging switch before anything logs.
        CoroutineScope(Dispatchers.IO).launch {
 // (next) The upgrade steps run first, before anything acts
 // on settings (the old per-start migrations of Iran geo
 // bypass, answer size and per-network 512 now live there
 // and run once). Never throws; marks upgradeDone at the end.
            UpgradeRunner.run(this@UnbarApplication, container)
 // A SOCKS username saved without a password (1.0.9 upgrade, or a
 // lost encrypted password) is refused by the core: clear the
 // lone half once here instead of failing proxy-mode connects.
            runCatching {
                if (container.settingsRepository.repairSocksHalfPair()) {
                    container.logStore.info("Settings", "Cleared an incomplete SOCKS login (username or password missing)")
                }
            }
 // (next) Language/theme mirrors follow DataStore now that it
 // has loaded (repairs a mirror stuck on SYSTEM by an old
 // timeout seed; cheap no-op when they already agree).
            runCatching { container.settingsRepository.resyncAppearanceMirrors() }
 // Read the switch before the crash file below, so
 // early start-up lines are not dropped as disabled. (Splash
 // diagnostics no longer use LogStore at all:
 // MainActivity.splashLog writes them, and splash errors
 // too, to logcat only, on purpose.)
 // Captured before the settings read: if the user
 // toggles Psiphon while this startup read is in flight,
 // the toggle's apply wins and this older snapshot is
 // skipped instead of overwriting it.
            val psiphonGeneration = container.coreBridge.psiphonGeneration()
            runCatching { container.settingsRepository.settingsFlow.first() }.getOrNull()?.let {
                container.logStore.enabled = it.diagnosticLogsEnabled
 // the Go core follows the same switch.
                container.coreBridge.setDiagnosticLogging(it.diagnosticLogsEnabled)
                container.coreBridge.setPsiphonIfUnchanged(
                    psiphonGeneration,
                    it.psiphonEnabled,
                    it.psiphonRegion,
                    File(filesDir, "psiphon").absolutePath
                )
            }
 // Point the Go runtime's crash output at the file
 // again (this truncates it; the last run's Go crash was
 // already collected above, before this coroutine).
            runCatching {
                core.Core.setCrashFile(CrashReporter.goCrashFile(this@UnbarApplication).absolutePath)
            }
        }
 // no WorkManager health worker is scheduled
 // on cold start anymore. The periodic worker reconnected
 // without stopping the old tunnel first, so it could kill a
 // tunnel instead of reviving it; network-change auto-reconnect
 // (in the VPN service) replaces it. The in-service watchdog
 // (20s bridge test) is the health check that stays. Room's
 // getInstance above is just a builder — the database opens
 // lazily on first query (background thread), so nothing else
 // here does main-thread disk I/O.
    }
}

// minimal foreground tracking for the silent background
// re-scan — true while any activity is started. No new dependency:
// plain ActivityLifecycleCallbacks on the Application. Callbacks
// run on the main thread; the flag is volatile for cross-thread
// reads from the TunnelManager's IO scope.
object ForegroundTracker : Application.ActivityLifecycleCallbacks {
    @Volatile
    var isForeground: Boolean = false
        private set
    private var startedCount = 0
 // called on the main thread when isForeground flips.
    @Volatile
    var onForegroundChanged: ((Boolean) -> Unit)? = null

    fun register(app: Application) {
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        startedCount++
        val was = isForeground
        isForeground = true
        if (!was) onForegroundChanged?.invoke(true)
    }

    override fun onActivityStopped(activity: Activity) {
        startedCount = (startedCount - 1).coerceAtLeast(0)
        if (startedCount == 0 && isForeground) {
            isForeground = false
            onForegroundChanged?.invoke(false)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
