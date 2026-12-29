package com.breakthebarriers.unbar.ui

import com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.PowerManager
import android.util.Base64
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.backup.BackupManager
import com.breakthebarriers.unbar.data.backup.BackupMessage
import com.breakthebarriers.unbar.data.backup.BackupParseResult
import com.breakthebarriers.unbar.data.backup.RestorePreview
import com.breakthebarriers.unbar.data.datastore.normalizeMaxAnswer
import com.breakthebarriers.unbar.data.config.ConfigShareCodec
import com.breakthebarriers.unbar.data.config.ExportedUnbarConfig
import com.breakthebarriers.unbar.data.config.ServerValidation
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.db.SessionEntity
import com.breakthebarriers.unbar.data.db.SubscriptionEntity
import com.breakthebarriers.unbar.data.subscription.SubscriptionErrorKind
import com.breakthebarriers.unbar.data.subscription.SubscriptionFetchResult
import com.breakthebarriers.unbar.data.subscription.SubscriptionFetcher
import com.breakthebarriers.unbar.data.subscription.SubscriptionFetchOutput
import com.breakthebarriers.unbar.data.subscription.FetchedServerCandidate
import com.breakthebarriers.unbar.data.subscription.SubscriptionStatus
import com.breakthebarriers.unbar.data.tunnel.ResolverScanStatus
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DEFAULT_AUTO_FAILOVER
import com.breakthebarriers.unbar.model.DiscoveryMode
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.userResolvers
import com.breakthebarriers.unbar.model.InstalledAppInfo
import com.breakthebarriers.unbar.model.LogEntry
import com.breakthebarriers.unbar.model.PerAppRoutingMode
import com.breakthebarriers.unbar.model.ResolverMode
import com.breakthebarriers.unbar.model.SystemVpnProtection
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.model.TunnelUiSnapshot
import com.breakthebarriers.unbar.widget.UnbarWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.net.Uri
import com.breakthebarriers.unbar.data.datastore.NetworkSettingsStore
import java.net.URI

// (next) A launcher app shortcut that needs the UI (UnbarApp acts on it).
// Connect/Disconnect is handled by MainActivity itself (it owns the VPN
// permission flow).
enum class ShortcutRequest { SCAN_RESOLVERS, ADD_BY_QR }

class MainViewModel(application: Application) : AndroidViewModel(application) {

companion object {
 // Absolute bound: if the data never loads, dismiss the splash
 // anyway so the app can never hang on it.
    private const val SPLASH_TIMEOUT_MS = 5000L

 // Latched connection error, minimum visible time
 // (before-release #2): a bad public key / bad domain error
 // must stay on screen at least this long.
    private const val LATCHED_ERROR_MIN_MS = 5000L
}

private val container = (application as UnbarApplication).container
private val dao = container.dao
private val settingsRepo = container.settingsRepository
private val tunnelManager = container.tunnelManager
private val logStore = container.logStore

// Serializes settings writes that are then applied live (and the
// resolver-config writes): each write + fresh read + live apply is
// one atomic step, so a stale snapshot can never overwrite a field
// another tap just changed. See writeAndApplyLive().
private val settingsMutex = Mutex()

// Serializes active-server writes (manual pick, delete fix-up,
// Fastest result) so they land in tap order; selectionGeneration is
// bumped synchronously on every manual choice / Fastest-off, so a
// Fastest round that started earlier can tell it is stale before it
// saves anything.
private val selectionMutex = Mutex()
@Volatile private var selectionGeneration = 0L

// Bumped on every Fastest toggle tap; only the latest tap may start
// a Fastest round (an on->off->on burst must not start rounds for
// the superseded taps).
@Volatile private var autoSelectToggleGeneration = 0L

val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

// narrow derived flows so UnbarApp only subscribes
// to the theme at its root. A settings change must not recompose the
// whole Scaffold + NavHost — each destination collects the full
// settings (or the single field it needs) inside itself. StateFlow
// only re-emits when the mapped value actually changes, so a toggle
// that leaves the theme untouched never reaches the root.
val themeMode: StateFlow<AppThemeMode> = settings
    .map { it.themeMode }
    .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SettingsRepository.readThemeModeSync(application)
    )

// Same narrow-flow pattern for the language: the root
// needs it only to pick the UI font (Vazirmatn vs Inter).
val language: StateFlow<AppLanguage> = settings
    .map { it.language }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.SYSTEM)

val activeServerId: StateFlow<Long?> = settings
    .map { it.activeServerId }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

// Pick the fastest server on every connect (Servers screen).
val autoSelectOnConnect: StateFlow<Boolean> = settings
    .map { it.autoSelectOnConnect }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

// Automatic server switch, shown on the Servers screen.
// (next) Same shared default as the settings read (off).
val autoFailover: StateFlow<Boolean> = settings
    .map { it.autoFailover }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DEFAULT_AUTO_FAILOVER)

val servers: StateFlow<List<ServerEntity>> = dao.observeServers()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

val subscriptions: StateFlow<List<SubscriptionEntity>> = dao.observeSubscriptions()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

val autoUpdateSubscriptions: StateFlow<Boolean> = settingsRepo.autoUpdateSubscriptionsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

// Splash gate: true once BOTH the settings (DataStore) and the
// server list (Room) have emitted their first real value. The
// main UI must never appear with the default/empty data — that is
// the one-or-two-frame "jump" on cold start. Combines the raw
// flows (not the stateIn'd ones, whose initial values would make
// this true immediately) and starts eagerly so loading begins
// the moment the ViewModel exists.
// (next) Also waits for this start's upgrade run (UpgradeRunner), so
// the first frame never shows pre-migration settings.
val isReady: StateFlow<Boolean> = combine(
    settingsRepo.settingsFlow,
    dao.observeServers(),
    container.upgradeDone
) { _, _, upgraded -> upgraded }
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

// Splash gate: the system splash (held in MainActivity via
// core-splashscreen) dismisses when the data is ready; the 5s
// timeout dismisses it on its own if the data never arrives.
// There is no Compose splash and no minimum display time.
// On the normal path Home never shows with empty/default data
// (isReady is still required); the timeout only fires when the
// data can never load.
private val _splashTimedOut = MutableStateFlow(false)
val splashTimedOut: StateFlow<Boolean> = _splashTimedOut.asStateFlow()

// Splash gate: Home appears when the data is ready; the timeout
// dismisses the splash on its own if the data never arrives.
val showHome: StateFlow<Boolean> = combine(
    isReady, splashTimedOut
) { ready, timedOut ->
    ready || timedOut
}.stateIn(viewModelScope, SharingStarted.Eagerly, false)

private val _updatingSubscriptionIds = MutableStateFlow<Set<Long>>(emptySet())
val updatingSubscriptionIds: StateFlow<Set<Long>> = _updatingSubscriptionIds.asStateFlow()

private val _subscriptionStatus = MutableStateFlow<SubscriptionStatus?>(null)
val subscriptionStatus: StateFlow<SubscriptionStatus?> = _subscriptionStatus.asStateFlow()
// Only the most recently started refresh may publish the shared
// status line; an older refresh finishing late must not overwrite
// a newer one's result.
@Volatile private var subscriptionStatusGeneration = 0L

private val _clearSubscriptionUrl = MutableStateFlow(false)
val clearSubscriptionUrl: StateFlow<Boolean> = _clearSubscriptionUrl.asStateFlow()

// Cached off-main-thread reads for SettingsScreen so composition
// never stalls on Keystore AES-GCM decryption or system IPCs.
private val _socksPassword = MutableStateFlow("")
val socksPassword: StateFlow<String> = _socksPassword.asStateFlow()

private val _notificationsAllowed = MutableStateFlow(true)
val notificationsAllowed: StateFlow<Boolean> = _notificationsAllowed.asStateFlow()

private val _isIgnoringBattery = MutableStateFlow(false)
val isIgnoringBattery: StateFlow<Boolean> = _isIgnoringBattery.asStateFlow()

val resolverScanStatus: StateFlow<ResolverScanStatus> = tunnelManager.resolverScanStatus

// Latched connection error (before-release #2): the raw snapshot
// error is cleared by the 1s poll almost immediately, so Home
// shows this latched value instead — visible for at least 5s.
// Declared before init: the collector launched in init reads it.
private val _latchedError = MutableStateFlow<String?>(null)
val latchedError: StateFlow<String?> = _latchedError.asStateFlow()
private var latchedErrorClearJob: Job? = null

init {
    viewModelScope.launch(Dispatchers.IO) {
        _socksPassword.value = runCatching { settingsRepo.getSocksPassword() }.getOrDefault("")
    }
    refreshSystemStatuses()
    viewModelScope.launch {
        delay(SPLASH_TIMEOUT_MS)
        _splashTimedOut.value = true
    }
    viewModelScope.launch {
        val autoUpdate = runCatching { settingsRepo.autoUpdateSubscriptionsFlow.first() }
            .getOrDefault(false)
        if (autoUpdate) {
            refreshAllSubscriptionsOnOpen()
        }
    }

 // Connection error latch (before-release #2): the 1s snapshot
 // poll clears a connection error almost as soon as it appears,
 // so a bad public key / bad domain error vanished in ~1s.
 // Latch the error text here and keep it for at least 5s; a
 // successful connect clears it, and a newer error replaces
 // it (and restarts the 5s window).
    viewModelScope.launch {
        tunnelManager.snapshot.collect { snapshot ->
            when {
                snapshot.status == TunnelStatus.ERROR && !snapshot.errorMessage.isNullOrBlank() -> {
                    val message = snapshot.errorMessage
                    _latchedError.value = message
                    latchedErrorClearJob?.cancel()
                    latchedErrorClearJob = viewModelScope.launch {
                        delay(LATCHED_ERROR_MIN_MS)
                        if (_latchedError.value == message) {
                            _latchedError.value = null
                        }
                    }
                }
                snapshot.status == TunnelStatus.CONNECTED -> {
                    latchedErrorClearJob?.cancel()
                    _latchedError.value = null
                }
            }
        }
    }
}

fun refreshSystemStatuses() {
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        val notif = runCatching {
            NotificationManagerCompat.from(app).areNotificationsEnabled()
        }.getOrDefault(true)
        val battery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(app.packageName) ?: false
            }.getOrDefault(false)
        } else {
            true
        }
        _notificationsAllowed.value = notif
        _isIgnoringBattery.value = battery
    }
}

val tunnelSnapshot: StateFlow<TunnelUiSnapshot> = tunnelManager.snapshot

// Event-driven connected state for Settings' live DNS-size note.
// WhileSubscribed() with no timeout: when Settings leaves or the app
// goes to the background and its lifecycle-aware collector stops,
// this upstream mapping stops too; it never polls by itself.
val isTunnelConnected: StateFlow<Boolean> = tunnelManager.snapshot
    .map { it.status == TunnelStatus.CONNECTED }
    .distinctUntilChanged()
    .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(),
        tunnelManager.snapshot.value.status == TunnelStatus.CONNECTED
    )

// The display state (home pill, notification, widget,
// tile) — the single source, computed in TunnelManager.
val displayStatus: StateFlow<DisplayStatus> = tunnelManager.displayStatus

// Kill switch hold (Home's orange "traffic blocked" line) and
// Android's Always-on VPN state as read by the running service
// (Settings > Protection; null = unknown, nothing shown).
val killSwitchHolding: StateFlow<Boolean> = tunnelManager.killSwitchHolding
// The MTU Auto is using now (0: none), shown under MTU Auto.
val autoMtu: StateFlow<Int> = tunnelManager.autoMtu
// The MTU Auto measured for the next VPN connection (0: no network).
val measuredAutoMtu: StateFlow<Int> = tunnelManager.measuredAutoMtu
fun refreshMeasuredAutoMtu() = tunnelManager.refreshMeasuredAutoMtu()
val killSwitchReason: StateFlow<String?> = tunnelManager.killSwitchReason
val systemVpnProtection: StateFlow<SystemVpnProtection?> = tunnelManager.systemVpnProtection


val logs: StateFlow<List<LogEntry>> = logStore.logs

// Text scanned from a config QR code. The scanner sets it and pops
// back; ServersScreen consumes it into the Import dialog, then
// clears it so a stale value is never re-applied.
private val _scannedImportText = MutableStateFlow<String?>(null)
val scannedImportText: StateFlow<String?> = _scannedImportText.asStateFlow()

fun setScannedImportText(text: String) {
    _scannedImportText.value = text
}

fun consumeScannedImportText() {
    _scannedImportText.value = null
}

fun consumeClearSubscriptionUrl() {
    _clearSubscriptionUrl.value = false
}

fun clearSubscriptionError() {
    if (_subscriptionStatus.value is SubscriptionStatus.Error) {
        _subscriptionStatus.value = null
    }
}

// The day and month keys used to be
// read once when the ViewModel was made, so an app left open past
// midnight kept showing yesterday as Today (and last month as This
// month) while new usage went to the new day. They are re-read every
// 30 s now and the query follows the new key.
private fun dateKeyFlow(pattern: String) = kotlinx.coroutines.flow.flow {
    while (true) {
        emit(SimpleDateFormat(pattern, Locale.US).format(Date()))
        kotlinx.coroutines.delay(30_000L)
    }
}.distinctUntilChanged()

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
val dailyUsageBytes: StateFlow<Long> = dateKeyFlow("yyyy-MM-dd")
    .flatMapLatest { key -> dao.observeDailyUsage(key) }
    .map { (it?.bytesUp ?: 0L) + (it?.bytesDown ?: 0L) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
val monthlyUsageBytes: StateFlow<Long> = dateKeyFlow("yyyy-MM")
    .flatMapLatest { key -> dao.observeMonthlyUsage(key) }
    .map { it.bytesUp + it.bytesDown }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

private val _testingServerIds = MutableStateFlow<Set<Long>>(emptySet())
val testingServerIds: StateFlow<Set<Long>> = _testingServerIds.asStateFlow()

// Reference counts behind _testingServerIds: a manual test and a
// Fastest round (or a cancelled round and its replacement) can test
// the same server at once, and the first to finish must not clear
// the busy state of the other. Guarded by testingLock; every mark
// is paired with an unmark in a finally, so an error or a
// cancellation can never leave an id stuck.
private val testingLock = Any()
private val testingCounts = mutableMapOf<Long, Int>()

private fun markTesting(serverId: Long) {
    synchronized(testingLock) {
        testingCounts[serverId] = (testingCounts[serverId] ?: 0) + 1
        _testingServerIds.value = testingCounts.keys.toSet()
    }
}

// Marks only when nobody is testing this server yet (manual test
// button: a second tap while it runs is a no-op). Returns whether
// the mark was taken; the caller must unmark when it returns true.
private fun tryMarkTesting(serverId: Long): Boolean = synchronized(testingLock) {
    if (testingCounts.containsKey(serverId)) {
        false
    } else {
        testingCounts[serverId] = 1
        _testingServerIds.value = testingCounts.keys.toSet()
        true
    }
}

private fun unmarkTesting(serverId: Long) {
    synchronized(testingLock) {
        val count = (testingCounts[serverId] ?: 0) - 1
        if (count <= 0) testingCounts.remove(serverId) else testingCounts[serverId] = count
        _testingServerIds.value = testingCounts.keys.toSet()
    }
}

// the last ~30 finished sessions for the history
// screen, newest first.
val sessions: StateFlow<List<SessionEntity>> =
    dao.observeRecentSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

private val _isAutoSelecting = MutableStateFlow(false)
val isAutoSelecting: StateFlow<Boolean> = _isAutoSelecting.asStateFlow()
private var autoSelectJob: Job? = null
// Identifies the current Fastest round; a cancelled round's finally
// must not clear the busy state of the round that replaced it.
@Volatile private var autoSelectRunId = 0L

private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

private val _isLoadingApps = MutableStateFlow(false)
val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()
// True once a load finished (even with an empty result), so an
// empty list is not reloaded on every visit; a failed load leaves
// it false so the next visit retries.
@Volatile private var installedAppsLoaded = false

// A mode switch (switchMode) that disconnected the tunnel and is
// waiting to reconnect. modeSwitchGeneration is bumped by a manual
// connect/disconnect, which cancels the pending reconnect: the
// user's latest tap wins over the switch's delayed reconnect.
@Volatile private var modeSwitchGeneration = 0L
@Volatile private var modeSwitchInFlight = false

fun connect() {
    modeSwitchGeneration++
    tunnelManager.requestConnect()
}

fun disconnect() {
    modeSwitchGeneration++
    tunnelManager.requestDisconnect()
}

// Home visibility for the latency re-ping.
fun setHomeVisible(visible: Boolean) {
    tunnelManager.setHomeVisible(visible)
}

// live per-path stats for Settings > Path diagnostics.
// A Go Stats() call — the panel calls it off the main thread.
fun currentPathStats(): List<CoreTunnelBridge.SoarPathStat> =
    tunnelManager.bridge.pathStats()

fun testResolvers() {
    tunnelManager.testResolvers()
}

// (next) Settings Scan. [pendingCustomResolvers]: the Custom field's
// text when Custom is the mode — saved first (its 3s auto-save may not
// have run yet), and only then the scan starts, so the scan reads the
// new list and its results land in that list's pool, never the old one.
fun scanResolvers(pendingCustomResolvers: List<String>?) {
    viewModelScope.launch {
        if (pendingCustomResolvers != null) {
            settingsMutex.withLock {
                val current = settingsRepo.current()
                if (current.discoveryMode == DiscoveryMode.CUSTOM) {
                    settingsRepo.setResolverConfig(
                        current.discoveryEnabled,
                        DiscoveryMode.CUSTOM,
                        pendingCustomResolvers,
                        current.discoveryCountry
                    )
                }
            }
        } else {
 // Wait for any settings write already queued (an import
 // that has not landed yet) before the scan reads the list.
            settingsMutex.withLock { }
        }
        tunnelManager.testResolvers()
    }
}

// stop / pause / resume a running full resolver scan.
fun stopScan() {
    tunnelManager.stopScan()
}

fun pauseScan() {
    tunnelManager.pauseScan()
}

fun resumeScan() {
    tunnelManager.resumeScan()
}

fun selectServer(serverId: Long) {
 // A manual pick invalidates any Fastest round already running:
 // its result must not overwrite this choice when it finishes.
    selectionGeneration++
    viewModelScope.launch {
        selectionMutex.withLock {
            settingsRepo.setActiveServerId(serverId)
        }
        UnbarWidgetUpdater.update(getApplication())
    }
}

fun saveServer(existing: ServerEntity?, name: String, zone: String, publicKeyB64: String) {
    viewModelScope.launch {
        val cleanName = name.trim().ifBlank { zone.trim() }
        val cleanZone = zone.trim()
        val cleanKey = publicKeyB64.trim()
        if (cleanZone.isBlank() || cleanKey.isBlank()) return@launch

        if (existing == null) {
 // A new server is never saved straight from the
 // form: it is staged for "Add this server?" (zone and key
 // fingerprint shown), like an unbar:// link or a QR code.
            _pendingImport.value = PendingConfigImport(
                name = cleanName,
                zone = cleanZone,
                publicKeyB64 = cleanKey,
                keyFingerprint = keyFingerprintHex(cleanKey),
                resolvers = emptyList(),
                country = "",
                willChangeResolvers = false
            )
        } else {
 // Edit the row as it is now, not the snapshot the dialog
 // opened with (a subscription refresh may have replaced
 // its fields, or deleted it, in the meantime).
            val current = dao.getServerById(existing.id)
            if (current != null) {
                dao.updateServer(
                    current.copy(
                        name = cleanName,
                        zone = cleanZone,
                        publicKeyB64 = cleanKey
                    )
                )
                logStore.info("Servers", "Updated server $cleanName ($cleanZone)")
            }
        }
        UnbarWidgetUpdater.update(getApplication())
    }
}

fun deleteServer(server: ServerEntity) {
 // Deleting invalidates a running Fastest round too: it must not
 // save a selection (possibly this very server) afterwards.
    selectionGeneration++
    viewModelScope.launch {
        selectionMutex.withLock {
            dao.deleteServer(server)
 // Fresh read, not settings.value (may be stale).
            if (settingsRepo.current().activeServerId == server.id) {
                val remaining = dao.getAllServers()
                settingsRepo.setActiveServerId(remaining.firstOrNull()?.id)
            }
        }
        logStore.info("Servers", "Deleted server ${server.name}")
        UnbarWidgetUpdater.update(getApplication())
    }
}

fun testServer(server: ServerEntity) {
 // Mark synchronously, before launching: two quick taps (or a tap
 // while a Fastest round tests this server) start only one test.
    if (!tryMarkTesting(server.id)) return
    viewModelScope.launch {
        try {
            tunnelManager.testServer(server)
        } finally {
 // Error or cancellation: the busy state always clears.
            unmarkTesting(server.id)
        }
    }
}

fun autoSelectFastestServer() {
 // A round already running blocks a second one — unless it was
 // cancelled (Fastest turned off) and its finally has not run
 // yet: then this round replaces it, and the old finally must
 // not clear this round's busy state (runId check below).
    if (_isAutoSelecting.value && autoSelectJob?.isActive == true) return
    val runId = ++autoSelectRunId
    val generationAtStart = selectionGeneration
 // Mark busy synchronously so a second call in the same tap burst
 // cannot also start a round.
    _isAutoSelecting.value = true
    autoSelectJob = viewModelScope.launch {
        try {
 // Fastest OFF means no automatic selection, even if this
 // was queued just before the user turned it off. A manual
 // pick / delete / Fastest-off since the round started
 // (selectionGeneration moved) also cancels the selection.
            if (!settingsRepo.current().autoSelectOnConnect) return@launch
            if (selectionGeneration != generationAtStart) return@launch
            val list = dao.getAllServers()
            var bestId: Long? = null
            var bestRtt = Long.MAX_VALUE
            for (server in list) {
                currentCoroutineContext().ensureActive()
                if (!settingsRepo.current().autoSelectOnConnect) return@launch
                if (selectionGeneration != generationAtStart) return@launch
                markTesting(server.id)
                val res = try {
                    tunnelManager.testServer(server)
                } finally {
                    unmarkTesting(server.id)
                }
                currentCoroutineContext().ensureActive()
                res.onSuccess { (rtt, _) ->
                    if (rtt < bestRtt) {
                        bestRtt = rtt
                        bestId = server.id
                    }
                }
            }
 // Save only if nothing newer happened during the round:
 // Fastest still on, no manual pick/delete since it
 // started, and the winner still exists. The check and
 // the write are one step under the selection lock, so a
 // manual pick cannot slip between them and be
 // overwritten. Manual server tests never select.
            val winner = bestId
            if (winner != null) {
                val saved = selectionMutex.withLock {
                    if (selectionGeneration == generationAtStart &&
                        settingsRepo.current().autoSelectOnConnect &&
                        dao.getServerById(winner) != null
                    ) {
                        settingsRepo.setActiveServerId(winner)
                        true
                    } else {
                        false
                    }
                }
                if (saved) {
                    UnbarWidgetUpdater.update(getApplication())
                    logStore.info("Servers", "Auto-selected fastest server (id=$winner, ${bestRtt}ms)")
                }
            }
        } finally {
 // Error or cancellation: busy state always clears — but
 // only this round's; a replacement round keeps its own.
            if (autoSelectRunId == runId) {
                _isAutoSelecting.value = false
                autoSelectJob = null
            }
        }
    }
}

fun exportServerUri(server: ServerEntity): String {
    val current = settings.value
    val resolvers = if (current.discoveryEnabled && current.discoveryMode != DiscoveryMode.BUILTIN) {
        current.userResolvers()
    } else {
        emptyList()
    }
 // Strictly excludes SOCKS username/password
    return ConfigShareCodec.exportToUri(
        name = server.name,
        zone = server.zone,
        publicKeyB64 = server.publicKeyB64,
        resolverMode = ResolverMode.DISCOVERY,
        resolvers = resolvers,
        country = current.discoveryCountry
    )
}

// a parsed config awaiting the user's confirmation.
// Nothing is inserted or activated until confirmPendingImport()
// runs — a deep link, QR scan or pasted link only ever stages a
// pending import here, and the dialog (UnbarApp) shows it.
data class PendingConfigImport(
    val name: String,
    val zone: String,
    val publicKeyB64: String,
 /** Short SHA-256 fingerprint of the decoded public key (first 16 hex chars). */
    val keyFingerprint: String,
    val resolvers: List<String>,
    val country: String,
 /** True when confirming will replace the resolver list. */
    val willChangeResolvers: Boolean
)

private val _pendingImport = MutableStateFlow<PendingConfigImport?>(null)
val pendingImport: StateFlow<PendingConfigImport?> = _pendingImport.asStateFlow()

// An import that was rejected after parsing (e.g. a duplicate found
// against Room at confirm time, or a bad deep link). Shown once.
private val _importError = MutableStateFlow<String?>(null)
val importError: StateFlow<String?> = _importError.asStateFlow()

fun consumeImportError() {
    _importError.value = null
}

/** Short SHA-256 fingerprint of a base64 public key (first 16 hex chars). */
fun keyFingerprintHex(publicKeyB64: String): String {
    val bytes = runCatching {
        Base64.decode(publicKeyB64.trim(), Base64.DEFAULT)
    }.getOrNull() ?: return ""
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }.take(16)
}

private fun pendingImportOf(cfg: ExportedUnbarConfig): PendingConfigImport =
    PendingConfigImport(
        name = cfg.name.ifBlank { cfg.zone },
        zone = cfg.zone,
        publicKeyB64 = cfg.pubkey,
        keyFingerprint = keyFingerprintHex(cfg.pubkey),
        resolvers = cfg.resolvers,
        country = cfg.country,
        willChangeResolvers = cfg.resolvers.isNotEmpty()
    )

// Deep-link import (MainActivity, ACTION_VIEW only): parse, validate
// and stage the confirmation dialog. The duplicate check reads Room
// (dao) — NOT servers.value, which is still empty on a cold start
// (the import arrives in onCreate before Room has emitted), so a
// duplicate link could otherwise slip through. Nothing is inserted
// here; confirmPendingImport() does the insert after the user taps
// Add, and re-checks duplicates against Room there.
fun requestDeepLinkImport(raw: String) {
    viewModelScope.launch {
        val cfg = ConfigShareCodec.importFromString(raw).getOrElse {
            _importError.value = it.message ?: "Invalid config"
            return@launch
        }
        ServerValidation.validateEntry(emptyList(), null, cfg.zone, cfg.pubkey)?.let {
            _importError.value = it
            return@launch
        }
        if (ServerValidation.isDuplicate(dao.getAllServers(), null, cfg.zone, cfg.pubkey)) {
            _importError.value = "A server with this zone and key already exists"
            return@launch
        }
        _pendingImport.value = pendingImportOf(cfg)
    }
}

// The user confirmed the import dialog: insert the staged server.
// The duplicate check runs against Room again here — the list may
// have changed since the dialog was staged. The imported
// server becomes the active one (it does not connect by itself).
// Resolvers: the imported list becomes Custom ONLY when the config
// actually carries resolvers. When it carries none, the resolver
// settings are left completely untouched — the old code called
// setResolverConfig with an empty list for non-DISCOVERY modes,
// silently wiping the user's Custom list.
fun confirmPendingImport() {
    val pending = _pendingImport.value ?: return
    _pendingImport.value = null
    viewModelScope.launch {
        if (ServerValidation.isDuplicate(dao.getAllServers(), null, pending.zone, pending.publicKeyB64)) {
            _importError.value = "A server with this zone and key already exists"
            return@launch
        }
        val newId = dao.insertServer(
            ServerEntity(
                name = pending.name,
                zone = pending.zone,
                publicKeyB64 = pending.publicKeyB64
            )
        )
 // A confirmed server becomes the active one at
 // once, whatever the path (form, unbar:// link, QR), so it is
 // ready to connect or scan without picking it first.
        selectionGeneration++
        selectionMutex.withLock {
            settingsRepo.setActiveServerId(newId)
        }
        if (pending.resolvers.isNotEmpty()) {
            settingsMutex.withLock {
                settingsRepo.setResolverConfig(
                    discoveryEnabled = true,
                    mode = DiscoveryMode.CUSTOM,
                    customResolvers = pending.resolvers,
                    country = pending.country
                )
            }
        }
        UnbarWidgetUpdater.update(getApplication())
        logStore.info("Import", "Imported server ${pending.zone}")
    }
}

fun dismissPendingImport() {
    _pendingImport.value = null
}

fun importConfigString(raw: String): String? {
    val result = ConfigShareCodec.importFromString(raw)
    return result.fold(
        onSuccess = { cfg ->
 // (B5, an older build): validate the imported key + zone and
 // reject duplicates, the same as the add/edit dialog.
 // This synchronous check (servers.value) is only the
 // fast path for immediate feedback in the manual import
 // form — the authoritative duplicate check runs
 // against Room in confirmPendingImport(), so a
 // duplicate can never slip in through a stale/empty
 // in-memory list. Staging the confirmation dialog
 // here inserts nothing; the dialog's Add button does.
            ServerValidation.validateEntry(
                servers.value, null, cfg.zone, cfg.pubkey
            )?.let { return@fold it }
            _pendingImport.value = pendingImportOf(cfg)
            null
        },
        onFailure = { err ->
            err.message ?: "Invalid config"
        }
    )
}

// --- Subscriptions ---
fun setAutoUpdateSubscriptions(enabled: Boolean) {
    viewModelScope.launch {
        settingsRepo.setAutoUpdateSubscriptions(enabled)
    }
}

fun addOrUpdateSubscription(rawUrl: String) {
    val cleanUrl = rawUrl.trim()
    val urlErr = SubscriptionFetcher.validateHttpsUrl(cleanUrl)
    if (urlErr != null) {
        _subscriptionStatus.value = SubscriptionStatus.Error(urlErr)
        logStore.info("Subscription", "Rejected subscription URL ($urlErr)")
        return
    }

    viewModelScope.launch {
        val existing = dao.getSubscriptionByUrl(cleanUrl)
        if (existing != null) {
 // A link already added is just refreshed, as before.
            _clearSubscriptionUrl.value = true
            refreshSubscriptionInternal(existing)
            return@launch
        }
 // A new link is fetched first and NOTHING is saved:
 // the servers it carries are staged for the "Add this
 // subscription?" dialog, like an unbar:// link. Only the
 // dialog's Add saves the subscription and its servers.
        stageSubscriptionImport(cleanUrl)
    }
}

// A fetched subscription awaiting the user's confirmation.
data class PendingSubscriptionImport(
    val url: String,
    val host: String,
    val servers: List<FetchedServerCandidate>,
    val skippedCount: Int
)

private val _pendingSubscription = MutableStateFlow<PendingSubscriptionImport?>(null)
val pendingSubscription: StateFlow<PendingSubscriptionImport?> = _pendingSubscription.asStateFlow()

private suspend fun stageSubscriptionImport(cleanUrl: String) {
    val generation = ++subscriptionStatusGeneration
    _subscriptionStatus.value = SubscriptionStatus.Updating
    val fetchResult = try {
        withContext(Dispatchers.IO) { SubscriptionFetcher.fetch(cleanUrl) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SubscriptionFetchResult.Failure(SubscriptionErrorKind.NETWORK, e.message)
    }
    when (fetchResult) {
        is SubscriptionFetchResult.Failure -> {
            if (subscriptionStatusGeneration == generation) {
                _subscriptionStatus.value = SubscriptionStatus.Error(fetchResult.kind, fetchResult.detail)
            }
            logStore.info(
                "Subscription",
                "Failed to fetch new ${redactSubscriptionUrl(cleanUrl)}: ${fetchResult.kind} ${fetchResult.detail.orEmpty()}"
            )
        }
        is SubscriptionFetchResult.Success -> {
            val (accepted, skipped) = acceptCandidates(fetchResult.output, dao.getAllServers())
            if (accepted.isEmpty()) {
 // Nothing usable: say so on the Subscription page and
 // keep the link in the field.
                if (subscriptionStatusGeneration == generation) {
                    _subscriptionStatus.value = SubscriptionStatus.Error(SubscriptionErrorKind.INVALID_FORMAT)
                }
                return
            }
            if (subscriptionStatusGeneration == generation) {
                _subscriptionStatus.value = null
            }
            _pendingSubscription.value = PendingSubscriptionImport(
                url = cleanUrl,
                host = runCatching { URI(cleanUrl).host }.getOrNull().orEmpty().ifBlank { cleanUrl },
                servers = accepted,
                skippedCount = skipped
            )
 // Closes the Add sheet; the confirmation dialog takes over.
            _clearSubscriptionUrl.value = true
        }
    }
}

// Candidates that pass the same checks as a refresh (valid zone/key,
// no duplicate of a server already in the list or earlier in the feed).
private fun acceptCandidates(
    output: SubscriptionFetchOutput,
    existing: List<ServerEntity>
): Pair<List<FetchedServerCandidate>, Int> {
    val accepted = mutableListOf<FetchedServerCandidate>()
    val acceptedEntities = mutableListOf<ServerEntity>()
    var skipped = output.skippedDuringParse
    for (candidate in output.candidates) {
        val err = ServerValidation.validateEntry(
            servers = existing + acceptedEntities,
            excludeId = null,
            zone = candidate.zone,
            publicKeyB64 = candidate.publicKeyB64
        )
        if (err != null) {
            skipped++
        } else {
            accepted.add(candidate)
            acceptedEntities.add(
                ServerEntity(name = candidate.name, zone = candidate.zone, publicKeyB64 = candidate.publicKeyB64)
            )
        }
    }
    return accepted to skipped
}

// The user tapped Add in the subscription dialog: save the link and
// the staged servers. Duplicates are checked against Room again (the
// list may have changed). The first server becomes the active one.
fun confirmPendingSubscription() {
    val pending = _pendingSubscription.value ?: return
    _pendingSubscription.value = null
    viewModelScope.launch {
        if (dao.getSubscriptionByUrl(pending.url) != null) return@launch
        val (accepted, skipped) = acceptCandidates(
            SubscriptionFetchOutput(pending.servers, pending.skippedCount),
            dao.getAllServers()
        )
        val created = SubscriptionEntity(url = pending.url, lastUpdatedMs = null, serverCount = 0)
        val newId = dao.insertSubscription(created)
        val insertedIds = dao.replaceServersForSubscription(
            newId,
            accepted.map {
                ServerEntity(name = it.name, zone = it.zone, publicKeyB64 = it.publicKeyB64, subscriptionId = newId)
            }
        )
        dao.updateSubscription(
            created.copy(id = newId, lastUpdatedMs = System.currentTimeMillis(), serverCount = accepted.size)
        )
 // The subscription's first server becomes the
 // active one, ready to connect or scan.
        insertedIds.firstOrNull()?.let { firstId ->
            selectionGeneration++
            selectionMutex.withLock {
                settingsRepo.setActiveServerId(firstId)
            }
        }
        UnbarWidgetUpdater.update(getApplication())
        _subscriptionStatus.value = SubscriptionStatus.Updated(serverCount = accepted.size, skippedCount = skipped)
        logStore.info(
            "Subscription",
            "Added ${redactSubscriptionUrl(pending.url)}: ${accepted.size} servers, $skipped skipped"
        )
    }
}

fun dismissPendingSubscription() {
    _pendingSubscription.value = null
}

fun refreshSubscription(subscription: SubscriptionEntity) {
    viewModelScope.launch {
        refreshSubscriptionInternal(subscription)
    }
}

// Edits a subscription's URL in place: the same entity (same id) is
// updated, so its servers stay linked until the refresh replaces them
// by subscriptionId. A URL already owned by another subscription is
// rejected with an error and nothing is saved.
fun updateSubscriptionUrl(id: Long, rawUrl: String) {
    val cleanUrl = rawUrl.trim()
    val urlErr = SubscriptionFetcher.validateHttpsUrl(cleanUrl)
    if (urlErr != null) {
        _subscriptionStatus.value = SubscriptionStatus.Error(urlErr)
        logStore.info("Subscription", "Rejected subscription URL edit ($urlErr)")
        return
    }

    viewModelScope.launch {
        val existing = dao.getSubscriptionById(id) ?: return@launch
        val clash = dao.getSubscriptionByUrl(cleanUrl)
        if (clash != null && clash.id != id) {
            _subscriptionStatus.value = SubscriptionStatus.Error(SubscriptionErrorKind.INVALID_URL)
            logStore.info("Subscription", "Rejected subscription URL edit (URL already used)")
            return@launch
        }
        val updated = existing.copy(url = cleanUrl)
        dao.updateSubscription(updated)
        _clearSubscriptionUrl.value = true
        refreshSubscriptionInternal(updated)
    }
}

fun deleteSubscription(subscription: SubscriptionEntity) {
    selectionGeneration++
    viewModelScope.launch {
        val activeId = settingsRepo.current().activeServerId
        val activeBelongsToSub = if (activeId != null) {
            dao.getServerById(activeId)?.subscriptionId == subscription.id
        } else {
            false
        }
        dao.deleteSubscriptionAndServers(subscription)
        if (activeBelongsToSub) {
 // Only clear if it is still the active server — a manual
 // pick during the delete must not be overwritten.
            selectionMutex.withLock {
                if (settingsRepo.current().activeServerId == activeId) {
                    settingsRepo.setActiveServerId(null)
                }
            }
        }
        if (dao.getAllSubscriptions().isEmpty() && _subscriptionStatus.value !is SubscriptionStatus.Error) {
            _subscriptionStatus.value = null
        }
        UnbarWidgetUpdater.update(getApplication())
        logStore.info("Subscription", "Deleted subscription ${redactSubscriptionUrl(subscription.url)}")
    }
}

private suspend fun refreshAllSubscriptionsOnOpen() {
    val allSubs = runCatching { dao.getAllSubscriptions() }.getOrDefault(emptyList())
    if (allSubs.isEmpty()) return

    var lastError: SubscriptionStatus.Error? = null
    for (sub in allSubs) {
        val status = refreshSubscriptionInternal(sub)
        if (status is SubscriptionStatus.Error) {
            lastError = status
        }
    }
    if (lastError != null) {
        _subscriptionStatus.value = lastError
    }
}

private suspend fun refreshSubscriptionInternal(subscription: SubscriptionEntity): SubscriptionStatus {
 // Claim the id atomically: a second refresh of the same
 // subscription while one is running is a no-op, even if both
 // were launched in the same tap burst.
    val claimed = synchronized(_updatingSubscriptionIds) {
        if (subscription.id in _updatingSubscriptionIds.value) {
            false
        } else {
            _updatingSubscriptionIds.value = _updatingSubscriptionIds.value + subscription.id
            true
        }
    }
    if (!claimed) {
        return _subscriptionStatus.value ?: SubscriptionStatus.Updating
    }
    val statusGeneration = ++subscriptionStatusGeneration
    fun publishStatus(status: SubscriptionStatus) {
        if (subscriptionStatusGeneration == statusGeneration) {
            _subscriptionStatus.value = status
        }
    }
    publishStatus(SubscriptionStatus.Updating)

 // The URL can be edited while a fetch is in flight; the loop
 // discards a result fetched from the old URL and refetches the
 // new one instead of saving stale servers under it.
    var target = subscription
    try {
        while (true) {
            val fetchResult = withContext(Dispatchers.IO) {
                SubscriptionFetcher.fetch(target.url)
            }
            val currentSub = dao.getSubscriptionById(target.id)
            if (currentSub == null) {
 // Deleted while fetching: save nothing.
                val fallback = SubscriptionStatus.NeverUpdated
                publishStatus(fallback)
                return fallback
            }
            if (currentSub.url != target.url) {
                target = currentSub
                continue
            }

            when (fetchResult) {
                is SubscriptionFetchResult.Failure -> {
                    val err = SubscriptionStatus.Error(fetchResult.kind, fetchResult.detail)
                    publishStatus(err)
                    logStore.info(
                        "Subscription",
                        "Failed to update ${redactSubscriptionUrl(target.url)}: ${fetchResult.kind} ${fetchResult.detail.orEmpty()}"
                    )
                    return err
                }
                is SubscriptionFetchResult.Success -> {

                val existingOtherServers = dao.getAllServers()
                    .filter { it.subscriptionId != target.id }
                val accepted = mutableListOf<ServerEntity>()
                var skipped = fetchResult.output.skippedDuringParse

                for (candidate in fetchResult.output.candidates) {
                    val validationErr = ServerValidation.validateEntry(
                        servers = existingOtherServers + accepted,
                        excludeId = null,
                        zone = candidate.zone,
                        publicKeyB64 = candidate.publicKeyB64
                    )
                    if (validationErr != null) {
                        skipped++
                    } else {
                        accepted.add(
                            ServerEntity(
                                name = candidate.name,
                                zone = candidate.zone,
                                publicKeyB64 = candidate.publicKeyB64,
                                subscriptionId = target.id
                            )
                        )
                    }
                }

                val activeId = settingsRepo.current().activeServerId
                val activeServer = if (activeId != null) dao.getServerById(activeId) else null

                val insertedIds = dao.replaceServersForSubscription(target.id, accepted)
                val updatedSub = currentSub.copy(
                    lastUpdatedMs = System.currentTimeMillis(),
                    serverCount = accepted.size
                )
                dao.updateSubscription(updatedSub)

                if (activeServer != null && activeServer.subscriptionId == target.id) {
 // Remap only if the active server is still the
 // one from before the replace: a manual pick
 // during the refresh must not be overwritten.
                    selectionMutex.withLock {
                        if (settingsRepo.current().activeServerId == activeId) {
                            val matchIdx = accepted.indexOfFirst {
                                it.zone.trim() == activeServer.zone.trim() &&
                                    it.publicKeyB64.trim() == activeServer.publicKeyB64.trim()
                            }
                            if (matchIdx >= 0 && matchIdx < insertedIds.size) {
                                settingsRepo.setActiveServerId(insertedIds[matchIdx])
                            } else {
                                settingsRepo.setActiveServerId(null)
                            }
                        }
                    }
                }

                UnbarWidgetUpdater.update(getApplication())

                val updatedStatus = SubscriptionStatus.Updated(
                    serverCount = accepted.size,
                    skippedCount = skipped
                )
                publishStatus(updatedStatus)
                logStore.info(
                    "Subscription",
                    "Updated ${redactSubscriptionUrl(target.url)}: ${accepted.size} servers, $skipped skipped"
                )
                return updatedStatus
                }
            }
        }
    } catch (e: CancellationException) {
 // Never swallow cancellation into a fake network error.
        throw e
    } catch (e: Exception) {
        val err = SubscriptionStatus.Error(
            SubscriptionErrorKind.NETWORK,
            e.localizedMessage ?: e.javaClass.simpleName
        )
        publishStatus(err)
        return err
    } finally {
 // Error or cancellation: the busy state always clears.
        synchronized(_updatingSubscriptionIds) {
            _updatingSubscriptionIds.value = _updatingSubscriptionIds.value - subscription.id
        }
    }
}

// --- Settings mutators ---

// One live-applied setting change, atomically: the write, a FRESH
// read of the stored settings, and the live apply happen under one
// lock, in tap order. The old code applied
// settings.value.copy(field = newValue) — a snapshot that could be
// stale in every OTHER live field (bandwidth, geo bypass, answer
// size, scan transport, bypass list), so toggling one setting
// could silently re-apply another field's old value to the core.
// Reading current() after the write also means the applied values
// are the normalized/clamped stored ones, never the raw input.
private fun writeAndApplyLive(write: suspend () -> Unit) {
    viewModelScope.launch {
        settingsMutex.withLock {
            write()
            tunnelManager.applyLiveSettings(settingsRepo.current())
        }
    }
}

fun setConnectionMode(mode: ConnectionMode) {
    viewModelScope.launch { settingsRepo.setConnectionMode(mode) }
}

// mode switch from the status-card segmented control.
// Tapping the already-active segment is a no-op. While
// disconnected the mode is only stored (applies on next connect,
// like Settings). While connected/connecting it also reconnects
// in the new mode:
// 1. The mode is written to DataStore FIRST and awaited — the
// service reads settings fresh at connect time
// (settingsRepository.current()), so a fire-and-forget write
// could reconnect in the old mode.
// 2. Disconnect, then wait for the snapshot to report
// DISCONNECTED. The snapshot flips early by design (an older build:
// markDisconnected runs before the slow Go/bridge stops),
// so the flip alone does NOT mean teardown finished —
// disconnectAndStop's finally block still calls stopSelf()
// and closes the TUN fd after the stops drain (shared 5s
// budget). Reconnecting on the flip would be killed by
// that stopSelf/closeTun.
// 3. So the reconnect waits out the teardown: 6s past the
// flip (5s stop budget + 1s margin), then reconnects
// through onReconnect — the Activity's startConnectionFlow,
// so the VPN-permission gate still applies when switching
// into VPN mode. If the snapshot never flips (15s cap) the
// switch stays stored but no reconnect is attempted; if the
// user reconnected manually in the meantime (status no
// longer DISCONNECTED) the delayed reconnect is skipped.
fun switchMode(mode: ConnectionMode, onReconnect: () -> Unit) {
 // Capture the session generation: a manual connect/disconnect
 // after this tap bumps it and cancels the pending reconnect.
    val generation = modeSwitchGeneration
    val statusNow = tunnelSnapshot.value.status
 // A switch that is already disconnecting for an earlier tap
 // will reconnect in whatever mode is stored when it fires (the
 // service reads settings fresh), so a second tap during that
 // window only needs its mode written — it must not start a
 // second disconnect/reconnect cycle, and the first cycle must
 // not be cancelled or the tunnel would stay down.
    val joinInFlight = modeSwitchInFlight
    if (!joinInFlight &&
        (statusNow == TunnelStatus.CONNECTED || statusNow == TunnelStatus.CONNECTING)
    ) {
        modeSwitchInFlight = true
    }
    viewModelScope.launch {
        try {
 // Fresh read, not settings.value: tapping the segment
 // that is already active is a no-op only if it is
 // REALLY the stored mode.
            if (!joinInFlight && settingsRepo.current().connectionMode == mode) {
                return@launch
            }
            settingsRepo.setConnectionMode(mode)
            if (joinInFlight) return@launch
 // A manual connect/disconnect since the tap wins: store
 // the mode, but do not disconnect what the user just
 // started (or reconnect what they just stopped).
            if (modeSwitchGeneration != generation) return@launch
            val status = tunnelSnapshot.value.status
            if (status != TunnelStatus.CONNECTED && status != TunnelStatus.CONNECTING) {
                return@launch
            }
            modeSwitchInFlight = true
            tunnelManager.requestDisconnect()
            val disconnected = withTimeoutOrNull(15_000L) {
                tunnelSnapshot.first { it.status == TunnelStatus.DISCONNECTED }
            }
            if (disconnected == null) {
                logStore.warn("ModeSwitch", "Disconnect did not complete in 15s; mode switched to ${mode.name} but staying disconnected")
                return@launch
            }
 // Teardown still draining after the flip (see above).
            delay(6_000L)
 // Reconnect only if the user did not tap connect or
 // disconnect in the meantime (generation moved) and the
 // tunnel is still down.
            if (modeSwitchGeneration == generation &&
                tunnelSnapshot.value.status == TunnelStatus.DISCONNECTED
            ) {
                onReconnect()
            }
        } finally {
            if (!joinInFlight) modeSwitchInFlight = false
        }
    }
}

fun setResolverConfig(
    discoveryEnabled: Boolean,
    mode: DiscoveryMode,
    customResolvers: List<String>,
    country: String
) {
    viewModelScope.launch {
 // Serialized with the other settings writes, and compared
 // against the stored mode (settings.value can be stale), so
 // rapid mode switches clear scan results exactly on a real
 // change and land in tap order.
        settingsMutex.withLock {
 // a mode switch (Built-in <-> Custom)
 // clears the displayed scan results — they belong to
 // the other mode. A mere custom-list edit (same mode)
 // does not clear them.
            if (mode != settingsRepo.current().discoveryMode) {
                tunnelManager.clearScanResults()
            }
            settingsRepo.setResolverConfig(discoveryEnabled, mode, customResolvers, country)
        }
    }
}

// store a cleaned resolver file and switch to Import.
// Scan results belong to the previous list, so they are cleared.
fun importResolverList(entries: List<String>, fileName: String) {
    viewModelScope.launch {
        settingsMutex.withLock {
            tunnelManager.clearScanResults()
            settingsRepo.setImportedResolvers(entries, fileName, System.currentTimeMillis())
        }
    }
}

fun clearImportedResolvers() {
    viewModelScope.launch {
        settingsMutex.withLock {
            settingsRepo.clearImportedResolvers()
 // (next) the list's saved scan results go with it.
            tunnelManager.clearListModePools(DiscoveryMode.IMPORT)
        }
    }
}

// (next) Custom Clear: empty the Custom list and delete its saved scan
// results, like Import's Clear.
fun clearCustomResolvers() {
    viewModelScope.launch {
        settingsMutex.withLock {
            val current = settingsRepo.current()
            settingsRepo.setResolverConfig(
                current.discoveryEnabled,
                current.discoveryMode,
                emptyList(),
                current.discoveryCountry
            )
            tunnelManager.clearListModePools(DiscoveryMode.CUSTOM)
        }
    }
}

// Connection sharing over a hotspot / Wi-Fi.
val shareState = container.shareManager.state

fun setShareEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setShareEnabled(enabled) }
}

fun setSharePort(port: Int) {
    viewModelScope.launch { settingsRepo.setSharePort(port) }
}

fun setShareCredentials(username: String, password: String) {
    viewModelScope.launch { settingsRepo.setShareCredentials(username, password) }
}

// Whether sharing requires the username and password.
// Off means no password on hotspot and Wi-Fi alike; the Settings
// screen warns while it is off.
fun setShareRequireAuth(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setShareRequireAuth(enabled) }
}

fun setAutoFailover(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setAutoFailover(enabled) }
}

// Kill switch (Settings > Protection). The service reads it
// live at the next failure, so no reconnect is needed.
fun setKillSwitch(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setKillSwitch(enabled) }
}

// Psiphon inside Unbar (Settings/Home): saved and applied live
// under settingsMutex like every live-applied setting, so rapid
// taps (and a restore) apply in tap order and an older snapshot
// can never land after a newer one. While connected the Go core
// restarts its Psiphon controller; while disconnected the bridge
// cache carries it to the next connect, which also re-reads it.
// Toggles, not setters: the flip is read from the stored value
// inside the mutex, so a rapid double-tap (the second tap lands
// before the stored value reaches the switch) toggles twice
// instead of sending the same value twice and sticking on.
fun togglePsiphonEnabled() {
    viewModelScope.launch {
        settingsMutex.withLock {
            settingsRepo.setPsiphonEnabled(!settingsRepo.current().psiphonEnabled)
            applyPsiphonLive()
        }
    }
}

fun togglePsiphonShowOnHome() {
    viewModelScope.launch {
        settingsMutex.withLock {
            settingsRepo.setPsiphonShowOnHome(!settingsRepo.current().psiphonShowOnHome)
        }
    }
}

fun setPsiphonRegion(region: String) {
    viewModelScope.launch {
        settingsMutex.withLock {
            settingsRepo.setPsiphonRegion(region)
            applyPsiphonLive()
        }
    }
}

// Caller holds settingsMutex. Applies the just-saved choice to the
// bridge at once (cache + running tunnel) and submits the same
// snapshot to the live-settings drainer, whose latest-wins queue
// re-applies it after a reconnect that raced the tap.
private suspend fun applyPsiphonLive() {
    val current = settingsRepo.current()
    container.coreBridge.setPsiphon(
        current.psiphonEnabled,
        current.psiphonRegion,
        java.io.File(getApplication<Application>().filesDir, "psiphon").absolutePath
    )
    tunnelManager.applyLiveSettings(current)
 // Fresh stats now: the core already cleared the old exit IP and
 // moved to pending, so Home must not show the previous country's
 // exit or keep the PROTECTED pill until the next (up to 30 s)
 // idle tick.
    tunnelManager.wakeStatsLoop()
}

// Turning it on also picks the fastest server right away,
// unless a tunnel is up or starting (it must not swap mid-session).
fun setAutoSelectOnConnect(enabled: Boolean) {
 // Only the latest tap may start a round. Turning it off also
 // cancels a running round and invalidates its result at once,
 // before the write below even lands.
    val toggleGeneration = ++autoSelectToggleGeneration
    if (!enabled) {
        selectionGeneration++
        autoSelectJob?.cancel()
    }
    viewModelScope.launch {
        settingsRepo.setAutoSelectOnConnect(enabled)
        if (!enabled) {
 // Cancel again after the write: an "on" tap queued just
 // before this "off" may have started its round while
 // this write was in flight.
            autoSelectJob?.cancel()
            return@launch
        }
 // A later tap (off, or on again) supersedes this one.
        if (autoSelectToggleGeneration != toggleGeneration) return@launch
        if (!settingsRepo.current().autoSelectOnConnect) return@launch
        val status = tunnelManager.snapshot.value.status
        if (status != TunnelStatus.CONNECTED && status != TunnelStatus.CONNECTING) {
            autoSelectFastestServer()
        }
    }
}

fun setShowSpeedsInNotification(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setShowSpeedsInNotification(enabled) }
}

fun setDiagnosticLogsEnabled(enabled: Boolean) {
    viewModelScope.launch {
 // Serialized: a rapid on/off burst must leave the stored
 // value, the log store and the core all at the LAST tap,
 // not whichever coroutine resumed last.
        settingsMutex.withLock {
            settingsRepo.setDiagnosticLogsEnabled(enabled)
            logStore.enabled = enabled
 // the Go core's dial-error destinations
 // follow the same switch — off means Stats() carries no
 // destinations (see Tunnel.SetDiagnosticLogging).
            tunnelManager.bridge.setDiagnosticLogging(enabled)
        }
    }
}

fun setTcpMode(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setTcpMode(enabled) }
}

// resolver scan over UDP only or UDP + TCP. Saved, then
// handed to the Go core at once (next scan + background probe).
fun setScanUdpTcp(enabled: Boolean) {
    writeAndApplyLive { settingsRepo.setScanUdpTcp(enabled) }
}

fun setMtu(mtu: Int) {
 // MTU applies on next connect only — it is not a
 // live setting (see the label in SettingsScreen and the note
 // in TunnelManager.applyLiveSettings). No auto-reconnect here.
    viewModelScope.launch { settingsRepo.setMtu(mtu) }
}

fun setMaxAnswer(value: Int) {
 // writeAndApplyLive re-reads the stored (normalized) value, so
 // a legacy/invalid input can never reach the core raw.
    writeAndApplyLive { settingsRepo.setMaxAnswer(value) }
}

fun setSocksConfig(port: Int, username: String, password: String?) {
 // a half pair must never be persisted — a password
 // with an empty username, or a username with an empty
 // password: the Go core rejects both (StartSocks) and the
 // Settings screen blocks saving either, so this is the
 // backstop for any other caller: the stored pair is left
 // untouched and the in-memory copy is not updated to the
 // unsaved value.
    val passwordToSave =
        if (password != null && username.isBlank() != password.isBlank()) null else password
    viewModelScope.launch {
 // Serialized in tap order (the old IO launches could land
 // out of order), and the in-memory copy only moves once the
 // save actually succeeded.
        settingsMutex.withLock {
            withContext(Dispatchers.IO) {
                if (passwordToSave == null && password != null) {
 // Blocked half pair: save the port only, with
 // the stored username, so neither half lands.
                    settingsRepo.setSocksConfig(
                        port, settingsRepo.current().socksUsername, null
                    )
                } else {
                    settingsRepo.setSocksConfig(port, username, passwordToSave)
                }
            }
            if (passwordToSave != null) {
                _socksPassword.value = passwordToSave
            }
        }
    }
}

fun setBandwidthLimit(uploadBps: Long, downloadBps: Long) {
    writeAndApplyLive { settingsRepo.setBandwidthLimit(uploadBps, downloadBps) }
}

// Network test + settings saved per network.
val networkTest = tunnelManager.networkTest

fun startNetworkTest(): Boolean = tunnelManager.startNetworkTest()

fun stopNetworkTest() = tunnelManager.stopNetworkTest()

/** Settings saved for the network the phone is on now, or null. */
fun savedForThisNetwork(): NetworkSettingsStore.Entry? =
    tunnelManager.networkSettings.get(tunnelManager.currentNetworkKeyForTest())

val networkSettingsEntries = tunnelManager.networkSettings.entries

fun rememberForThisNetwork(tcpOn: Boolean, maxAnswer: Int): Boolean =
 // Normalized here too (the store also normalizes), so the log
 // line and the saved value agree on the canonical size.
    tunnelManager.rememberForThisNetwork(tcpOn, normalizeMaxAnswer(maxAnswer))

fun forgetForThisNetwork() = tunnelManager.forgetForThisNetwork()

// Geo files: polled by the Settings row while it is shown. The
// raw failure text goes to the log once per failure (keyed by its time);
// the row shows only a localized line for its code.
private var geoErrorLoggedAt = 0L

fun geoFilesInfo(): CoreTunnelBridge.GeoFilesInfo? {
    val info = container.coreBridge.geoFilesInfo()
    if (info != null && !info.updating && info.error.isNotEmpty() && info.errorAtMs != geoErrorLoggedAt) {
        geoErrorLoggedAt = info.errorAtMs
        logStore.warn("GeoFiles", "Update failed (${info.errorCode.ifEmpty { "unknown" }}): ${info.error}")
    }
    return info
}

fun updateGeoFiles(): Boolean = container.coreBridge.updateGeoFiles()

fun setIranGeoBypass(enabled: Boolean) {
    writeAndApplyLive { settingsRepo.setIranGeoBypass(enabled) }
}

fun setCustomBypassList(items: List<String>) {
    writeAndApplyLive { settingsRepo.setCustomBypassList(items) }
}

fun setPerAppRouting(mode: PerAppRoutingMode, packages: Set<String>) {
    viewModelScope.launch { settingsRepo.setPerAppRouting(mode, packages) }
}

fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { settingsRepo.setLanguage(language) }
}

fun setThemeMode(themeMode: AppThemeMode) {
 // Synchronous first: SharedPreferences commit + registering
 // the per-app night mode with Android, so even an immediate
 // force-stop/reopen gets a splash in the newly chosen theme.
 // DataStore (the settingsFlow source) follows in the launch.
    SettingsRepository.mirrorThemeMode(getApplication(), themeMode)
    viewModelScope.launch { settingsRepo.setThemeMode(themeMode) }
}

// --- (next) Backup & restore (Settings > Backup) ---

private val backupManager by lazy { BackupManager(dao, settingsRepo) }

// A parsed backup waiting for the user's yes in the confirm dialog.
private val _pendingRestore = MutableStateFlow<RestorePreview?>(null)
val pendingRestore: StateFlow<RestorePreview?> = _pendingRestore.asStateFlow()

// One-shot result for a toast; consumed by the Backup card.
private val _backupMessage = MutableStateFlow<BackupMessage?>(null)
val backupMessage: StateFlow<BackupMessage?> = _backupMessage.asStateFlow()

private val _backupBusy = MutableStateFlow(false)
val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

fun consumeBackupMessage() {
    _backupMessage.value = null
}

fun backupFileName(): String = BackupManager.defaultFileName()

fun writeBackup(uri: Uri) {
    if (_backupBusy.value) return
    _backupBusy.value = true
    viewModelScope.launch {
        _backupMessage.value = try {
            BackupMessage.Saved(backupManager.writeBackup(getApplication<Application>().contentResolver, uri))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStore.warn("Backup", "Save failed: ${e.javaClass.simpleName}")
            BackupMessage.SaveFailed
        } finally {
            _backupBusy.value = false
        }
    }
}

// Reads and checks the picked file; nothing changes until confirmRestore.
fun readBackup(uri: Uri) {
    if (_backupBusy.value) return
    _backupBusy.value = true
    viewModelScope.launch {
        try {
            when (val r = backupManager.readBackup(getApplication<Application>().contentResolver, uri)) {
                is BackupParseResult.Ok -> _pendingRestore.value = r.preview
                is BackupParseResult.Invalid -> _backupMessage.value = BackupMessage.Invalid(r.reason)
            }
        } finally {
            _backupBusy.value = false
        }
    }
}

fun dismissRestore() {
    _pendingRestore.value = null
}

// Restore after the user's yes. Runs under settingsMutex like every
// live-applied setting; while connected the restored settings go through
// the same live path as a Settings tap (applyLiveSettings: bandwidth,
// geo bypass, answer size, scan transport, bypass list). The rest (mode,
// resolvers, MTU, per-app, ...) applies on the next connect, which the
// result toast says. Auto switch / Fastest are only what the file holds
// (the user's own taps); a restore never starts a Fastest round.
fun confirmRestore() {
    val preview = _pendingRestore.value ?: return
    _pendingRestore.value = null
    if (_backupBusy.value) return
    _backupBusy.value = true
 // The selected server may change: a Fastest round already running
 // must not overwrite it.
    selectionGeneration++
    viewModelScope.launch {
        try {
            val result = settingsMutex.withLock {
                val r = backupManager.restore(preview.backup)
                val restored = settingsRepo.current()
                logStore.enabled = restored.diagnosticLogsEnabled
                tunnelManager.bridge.setDiagnosticLogging(restored.diagnosticLogsEnabled)
 // Psiphon like a Settings tap: the restored switch,
 // country and Show on Home apply at once — while
 // connected the core restarts its controller to match,
 // while disconnected the bridge cache carries it to the
 // next connect. (Show on Home itself is read from the
 // settings flow, so the Home row follows on its own.)
                container.coreBridge.setPsiphon(
                    restored.psiphonEnabled,
                    restored.psiphonRegion,
                    java.io.File(getApplication<Application>().filesDir, "psiphon").absolutePath
                )
                tunnelManager.applyLiveSettings(restored)
 // Restore cleared the SOCKS password (never in
 // the file): the Settings field must not keep showing
 // the pre-restore one.
                _socksPassword.value =
                    runCatching { settingsRepo.getSocksPassword() }.getOrDefault("")
                r
            }
            UnbarWidgetUpdater.update(getApplication())
            val status = tunnelSnapshot.value.status
            _backupMessage.value = BackupMessage.Restored(
                result,
                reconnectNeeded = status == TunnelStatus.CONNECTED || status == TunnelStatus.CONNECTING
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStore.warn("Backup", "Restore failed: ${e.javaClass.simpleName}")
            _backupMessage.value = BackupMessage.RestoreFailed
        } finally {
            _backupBusy.value = false
        }
    }
}

// --- (next) Launcher app shortcuts ---

private val _shortcutRequest = MutableStateFlow<ShortcutRequest?>(null)
val shortcutRequest: StateFlow<ShortcutRequest?> = _shortcutRequest.asStateFlow()

fun requestShortcut(request: ShortcutRequest) {
    _shortcutRequest.value = request
}

fun consumeShortcutRequest() {
    _shortcutRequest.value = null
}

// Waits (bounded) until [settings] holds the stored values, not its
// initial defaults: startConnectionFlow reads settings.value (VPN or
// Proxy), and on a cold start from a shortcut nothing may have collected
// it yet.
suspend fun awaitStoredSettings() {
    val stored = runCatching { settingsRepo.current() }.getOrNull() ?: return
    withTimeoutOrNull(2000L) { settings.first { it == stored } }
}

// Fresh Room read (the servers StateFlow may not be collected yet when a
// shortcut arrives on a cold start).
suspend fun hasServers(): Boolean =
    runCatching { dao.getAllServers().isNotEmpty() }.getOrDefault(false)

// "Scan resolvers" shortcut: the same scan as the Settings Scan button
// (nothing pending in the Custom field on a fresh open, so the saved
// list is scanned). Waits for the stored settings first. A scan that is
// already running is left alone (Settings just opens).
fun startShortcutScan() {
    viewModelScope.launch {
        withTimeoutOrNull(SPLASH_TIMEOUT_MS) { isReady.first { it } }
        if (tunnelManager.resolverScanStatus.value.scanRunning) return@launch
        scanResolvers(null)
    }
}

fun clearLogs() {
    logStore.clear()
}

fun exportLogsText(): String = logStore.formatForExport()

fun loadInstalledApps() {
    if (installedAppsLoaded || _isLoadingApps.value) return
 // Mark loading synchronously so a second call in the same
 // composition burst cannot start a duplicate load.
    _isLoadingApps.value = true
    viewModelScope.launch {
        try {
            val list = withContext(Dispatchers.IO) {
                val pm = getApplication<Application>().packageManager
                val selfPkg = getApplication<Application>().packageName
                pm.getInstalledApplications(0)
                    .asSequence()
                    .filter { it.packageName != selfPkg }
                    .map { appInfo ->
                        InstalledAppInfo(
                            packageName = appInfo.packageName,
                            label = pm.getApplicationLabel(appInfo).toString(),
                            isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        )
                    }
                    .sortedWith(compareBy<InstalledAppInfo> { it.isSystemApp }.thenBy { it.label.lowercase() })
                    .toList()
            }
            _installedApps.value = list
            installedAppsLoaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
 // Leave installedAppsLoaded false: the next visit
 // retries instead of showing an empty list forever.
            logStore.warn("PerApp", "Loading installed apps failed: ${e.message}")
        } finally {
 // Error or cancellation: the loading state always clears.
            _isLoadingApps.value = false
        }
    }
}

}

// Subscription URLs often carry an access token in the path or query,
// and users share their logs publicly, so logs get only
// scheme://host[:port]/… (no user info, path, query or fragment).
internal fun redactSubscriptionUrl(raw: String): String {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return "<subscription>"
    val scheme = uri.scheme
    val host = uri.host
    if (scheme.isNullOrEmpty() || host.isNullOrEmpty()) return "<subscription>"
    val port = if (uri.port != -1) ":${uri.port}" else ""
    return "$scheme://$host$port/\u2026"
}
