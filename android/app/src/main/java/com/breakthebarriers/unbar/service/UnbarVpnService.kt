package com.breakthebarriers.unbar.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.breakthebarriers.unbar.MainActivity
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.data.datastore.NetworkIdentity
import com.breakthebarriers.unbar.data.datastore.ResolverHealthStore
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.PerAppRoutingMode
import com.breakthebarriers.unbar.model.SystemVpnProtection
import com.breakthebarriers.unbar.model.isProblem
import com.breakthebarriers.unbar.model.stringRes
import com.breakthebarriers.unbar.tunnel.HevSocks5Tunnel
import com.breakthebarriers.unbar.tunnel.HevStallCounter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class UnbarVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.breakthebarriers.unbar.action.CONNECT"
        const val ACTION_DISCONNECT = "com.breakthebarriers.unbar.action.DISCONNECT"
        private const val CHANNEL_ID = "unbar_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "UnbarVpnService"

        // (1.0.5) Kill switch retry backoff while traffic is held:
        // 5s, 10s, 20s, then every 30s until the tunnel is back or
        // the user disconnects.
        private val KILL_SWITCH_BACKOFF_MS = longArrayOf(5_000L, 10_000L, 20_000L, 30_000L)

        // Internal SOCKS bridge credentials (1.0.4, H6): the bridge
        // is only reachable on loopback, but any local app can reach
        // loopback — so each session gets a fresh random 128-bit
        // username AND password and a random ephemeral port (never
        // the old fixed 18080), passed to the Go core and the bridge
        // in-process only, never stored and never logged. A fixed
        // username is a known quantity, so it adds nothing; a random
        // one means an attacker must guess both halves.
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectJob: Job? = null
    private var watchdogJob: Job? = null
    private var notificationJob: Job? = null
    // (1.0.5) The connected server's display name, shown as the
    // notification title (speeds go on the line under it). Only the name
    // the user gave the server, never its IP or zone. Null = app name.
    @Volatile private var notifServerName: String? = null
    // (1.0.5, F1) The text the foreground notification is actually
    // showing: every updateNotification write records it, so the
    // notification collector only notifies on a real change — including
    // after a direct write from the failover / kill-switch paths.
    @Volatile private var lastNotificationText: String? = null
    // (1.0.5, F1) When the failover notice ("Switched to …") was last
    // shown; the collector leaves it alone for 10s.
    @Volatile private var lastFailoverNoticeAtMs = 0L

    // Dedicated thread for stopping the bridge (FIX 1.0.12): nativeStop() is
    // a JNI call that can block indefinitely when the bridge's threads are
    // stuck on stalled streams, and withTimeout() cannot interrupt
    // a blocking JNI call. The stop therefore runs on THIS thread,
    // never on a serviceScope coroutine thread — disconnectAndStop()
    // waits for it only up to a hard deadline and then proceeds
    // regardless, while the thread keeps stopping the bridge in the
    // background (or is abandoned when the service dies). Daemon so
    // it can never keep the process alive on its own.
    private val hevStopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "hev-stop").apply { isDaemon = true }
    }

    // Dedicated thread for stopping the Go core (FIX 1.0.13): the Go
    // stop (bridge.stop() -> StopSocks/Stop) is a blocking call that
    // can hang while sessions drain, and withTimeout() cannot
    // interrupt a blocking Go/JNI call. The stop therefore runs on
    // THIS thread, never on a serviceScope coroutine thread or the
    // main thread — disconnectAndStop() waits for it only up to a
    // hard deadline and then proceeds regardless, while the thread
    // keeps stopping Go in the background (or is abandoned when the
    // service dies). Daemon so it can never keep the process alive
    // on its own. Same pattern as hevStopExecutor above.
    private val goStopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "go-stop").apply { isDaemon = true }
    }
    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null
    // Guards the tunInterface swap (connect assigns, teardown
    // closes, and the onDestroy waiter closes from its own
    // thread) so a close can never race an assign.
    private val tunLock = Any()
    // (1.0.38, b): single-flight guard for startTunnel() — the
    // cancel/launch swap happens under this lock so two triggers
    // (watchdog + network callback) cannot interleave it.
    private val startGuard = Any()
    private var userRequestedStop = false

    // (1.0.5) Kill switch. When the tunnel fails and the user has
    // NOT asked to disconnect, a "blackhole" VPN interface (routes
    // 0.0.0.0/0 and ::/0, never read) is established so apps cannot
    // go direct, and the connect is retried with backoff. Android
    // lets establish() be called again: the newest interface replaces
    // the old one, so the blackhole is always established BEFORE the
    // old pipeline is torn down, and the next real TUN replaces it.
    // The blackhole fd is guarded by tunLock like tunInterface.
    private var blackholeInterface: ParcelFileDescriptor? = null
    // True while traffic is held and the service is retrying.
    @Volatile
    private var killSwitchHolding = false
    // True only while the hold is sleeping its backoff, so a network
    // that comes back can retry at once without cancelling a connect
    // attempt that is still running.
    @Volatile
    private var killSwitchWaiting = false
    @Volatile
    private var killSwitchRetries = 0
    // (1.0.5) The kill switch only holds traffic once this session
    // has connected successfully at least once (user decision
    // 2026-12-02): a first connect that fails (wrong config, dead
    // server) ends with the error as before instead of blocking
    // the internet. Reset on every user connect.
    @Volatile
    private var sessionEverConnected = false
    // The effective settings (MTU resolved) of the last connect, used
    // to build the blackhole outside startTunnel (network reconnect,
    // offline pause): same per-app routing as the real TUN.
    @Volatile
    private var lastSessionSettings: AppSettings? = null

    // (1.0.15, C2): auto-reconnect on network change. A DNS tunnel
    // is more fragile across Wi-Fi <-> mobile handoffs than a normal
    // VPN, so the service watches the underlying network and
    // re-establishes the tunnel when it changes, instead of waiting
    // for the 20s watchdog health check to fail. This REPLACES the
    // deleted TunnelHealthWorker (B3) — it is not a second reconnect
    // mechanism. The reconnect reuses the watchdog's stop/start
    // order (bridge -> Go -> TUN, then startTunnel).
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var currentNetwork: Network? = null
    private var networkReconnectJob: Job? = null
    private var networkPauseJob: Job? = null
    // Offline pause (field test 1.0.0): when the last network is
    // lost the tunnel is STOPPED (not left up to fire queries
    // into the void) and resumed fresh when a network returns.
    // Written on the main thread (network callback) and read on
    // serviceScope threads (watchdog, pause job, connect job),
    // so it is volatile; the tunnel (re)start itself is still
    // serialized through startTunnel() / startGuard.
    @Volatile
    private var networkPaused = false

    // (1.0.5) Automatic server failover. The policy (core/failover.go,
    // shared with iOS and unit-tested in Go) judges the server from
    // the Go core's liveness signals and picks the next server; this
    // service only feeds it events and acts on its verdicts.
    // sessionServerId is the server this session runs on after a
    // switch: reconnects (watchdog, network change) stay on it, and
    // the user's own choice (activeServerId) is never overwritten, so
    // the next manual connect starts from the user's server again.
    private val failover = core.Core.newFailoverPolicy()
    @Volatile
    private var sessionServerId: Long? = null
    private var isTunnelUp = false

    private val container by lazy { (application as UnbarApplication).container }

    // (1.0.5-beta4, battery) Screen on/off. Registered for the
    // service's lifetime (dynamic: these broadcasts cannot be declared
    // in the manifest) and initialised from PowerManager.isInteractive.
    // TunnelManager slows the stats loop, latency ping and notification
    // with the screen off and forwards the state to the Go core.
    private var screenReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        connectivityManager = getSystemService(ConnectivityManager::class.java)
        registerNetworkCallback()
        registerScreenReceiver()
    }

    private fun registerScreenReceiver() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        container.tunnelManager.setScreenOn(pm?.isInteractive ?: true)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> container.tunnelManager.setScreenOn(true)
                    Intent.ACTION_SCREEN_OFF -> container.tunnelManager.setScreenOn(false)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiver = receiver
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                userRequestedStop = true
                disconnectAndStop()
                return START_NOT_STICKY
            }
            ACTION_CONNECT, null, SERVICE_INTERFACE -> {
                // SERVICE_INTERFACE is sent by Android Always-On VPN
                userRequestedStop = false
                // (1.0.5) A manual connect is the user's choice: drop
                // any failover state and start from their server.
                sessionServerId = null
                failover.reset(-1L)
                // (1.0.5) A fresh connect starts the kill-switch
                // backoff from its first step again.
                killSwitchRetries = 0
                sessionEverConnected = false
                // A user-initiated connect supersedes any offline
                // pause (e.g. Connect tapped while paused).
                networkPaused = false
                startForegroundWithNotification(getString(R.string.status_connecting))
                startTunnel(pickFastest = true)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        userRequestedStop = true
        container.logStore.warn(TAG, "VPN permission revoked by system or user")
        disconnectAndStop()
        super.onRevoke()
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        connectJob?.cancel()
        notificationJob?.cancel()
        networkReconnectJob?.cancel()
        isTunnelUp = false
        // (1.0.15, C2): unregister the network callback.
        runCatching {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        }
        networkCallback = null
        // (1.0.5-beta4): the screen receiver goes with the service; with
        // no service nothing slows down, so the state goes back to on.
        runCatching { screenReceiver?.let { unregisterReceiver(it) } }
        screenReceiver = null
        container.tunnelManager.setScreenOn(true)
        // Stop the bridge FIRST (it owns the TUN fd in VPN mode), then the Go
        // core, then close the platform TUN fd — never the reverse.
        // (1.0.12/1.0.13) Fire-and-forget: onDestroy runs on the main
        // thread, so it must never wait on either stop — both stops
        // are submitted to their dedicated threads and finish in the
        // background.
        // (1.0.38, f): the TUN fd is NOT closed here. Closing it
        // while the bridge is still reading/writing it risks fd
        // reuse (Android can hand that fd number to another
        // file/socket and the bridge writes into the wrong
        // object). A daemon waiter closes it once the bridge
        // reports stopped, or after a bounded 5s grace. The old
        // code closed the fd immediately, on the theory that it
        // unblocks a stuck bridge — a stuck bridge holding a
        // closed, reused fd number is worse than a stuck bridge.
        stopHevTunnelAsync()
        stopGoBridgeAsync()
        Thread({
            closeTunInterfaceWhenStopped(5_000L)
        }, "tun-close-wait").apply { isDaemon = true }.start()
        // (1.0.5) Kill switch: the service is going away, so the
        // blackhole goes with it (no bridge ever uses its fd).
        killSwitchHolding = false
        killSwitchWaiting = false
        closeBlackhole()
        container.tunnelManager.markDisconnected()
        serviceScope.cancel()
        hevStopExecutor.shutdown()
        goStopExecutor.shutdown()
        super.onDestroy()
    }

    // (1.0.38, b): single-flight guard. Only one connect attempt
    // runs at a time: a new startTunnel() cancels the previous
    // connect job AND any pending network reconnect (the old code
    // cancelled connectJob/watchdogJob/notificationJob but never
    // networkReconnectJob, so a pending reconnect could fire
    // mid-connect), then the new job joins the cancelled
    // predecessors — bounded, because a job blocked in a Go/JNI
    // call cannot be interrupted and must never be waited on
    // forever — before doing any work. The cancel/launch swap is
    // under startGuard so two triggers (watchdog + network
    // callback) cannot interleave it. A user disconnect issued
    // while a reconnect was pending still wins: the new job
    // returns at once when userRequestedStop is set (the trigger
    // sites check it too — this is the backstop).
    private fun startTunnel(attempt: Int = 0, switchToServerId: Long? = null, pickFastest: Boolean = false) {
        val prevConnect: Job?
        val prevReconnect: Job?
        val prevPause: Job?
        synchronized(startGuard) {
            prevConnect = connectJob
            prevReconnect = networkReconnectJob
            prevPause = networkPauseJob
            prevConnect?.cancel()
            prevReconnect?.cancel()
            prevPause?.cancel()
            networkReconnectJob = null
            networkPauseJob = null
            connectJob = serviceScope.launch {
            withTimeoutOrNull(3_000L) { prevConnect?.join() }
            withTimeoutOrNull(1_000L) { prevReconnect?.join() }
            withTimeoutOrNull(1_000L) { prevPause?.join() }
            if (userRequestedStop) return@launch
            // Offline pause: a stale start (a watchdog / network
            // reconnect that was already queued when the network
            // died) must not start a tunnel into a dead network.
            // The resume path clears the flag before calling
            // here, so a live resume is unaffected.
            if (networkPaused) return@launch
            watchdogJob?.cancel()
            notificationJob?.cancel()
            withTimeoutOrNull(1_000L) { watchdogJob?.join() }
            withTimeoutOrNull(1_000L) { notificationJob?.join() }
            if (userRequestedStop) return@launch
            val loadedSettings = container.settingsRepository.current()
            // MTU Auto (1.0.34): resolve Auto (0) to the measured
            // effective MTU before anything uses it (TUN, hev,
            // Go core). A manual value passes through unchanged.
            val effectiveMtu = resolveMtu(applicationContext, loadedSettings.mtu)
            if (loadedSettings.mtu == 0) {
                container.logStore.info(TAG, "MTU Auto resolved to $effectiveMtu")
            }
            val settings = loadedSettings.copy(mtu = effectiveMtu)
            lastSessionSettings = settings
            val servers = container.dao.getAllServers()
            // (1.0.5) A failover switch names its server; reconnects
            // stay on the session's server; otherwise the user's own.
            // (1.0.5-beta5, H6) A switch ends the old server's history
            // row here — before the new tunnel starts — so the new
            // server's bytes are never attributed to the old one. A
            // same-server reconnect (switchToServerId == null) keeps
            // the row open; a failed connect that never opened one is
            // a no-op. markKillSwitchHolding already closed the row
            // in the hold path, so this is idempotent there.
            if (switchToServerId != null) {
                sessionServerId = switchToServerId
                container.tunnelManager.closeCurrentSession()
            }
            val sessionServer = sessionServerId?.let { id -> servers.firstOrNull { it.id == id } }
            if (sessionServerId != null && sessionServer == null) sessionServerId = null // deleted meanwhile
            // (1.0.5) "Fastest" on the Servers screen: a manual connect
            // first tests the saved servers and makes the fastest the
            // user's server. Never on reconnects or failover switches.
            // (1.0.5-beta8): when the stored setting is OFF, still
            // auto-test ONLY when the stored results say it is worth
            // it — shouldAutoSelectFastest below. The setting itself
            // is never persisted (no setAutoSelectOnConnect call):
            // this is a one-connect decision from stored RTTs.
            var activeId = settings.activeServerId
            val autoSelectWorthIt = !settings.autoSelectOnConnect &&
                servers.size > 1 && shouldAutoSelectFastest(servers, activeId)
            if (pickFastest && sessionServer == null && (settings.autoSelectOnConnect || autoSelectWorthIt) && servers.size > 1) {
                if (autoSelectWorthIt) {
                    container.logStore.info(TAG, "Connect: auto-testing servers (setting off: wide stored RTT spread or active server unhealthy)")
                }
                selectServer(activeId, servers)?.let {
                    container.tunnelManager.markConnecting(settings.connectionMode, it)
                }
                val fastest = pickFastestServer(servers)
                if (userRequestedStop) return@launch
                if (fastest != null) {
                    activeId = fastest.id
                    container.logStore.info(TAG, "Connect: fastest server is ${fastest.name}")
                }
            }
            val server = sessionServer ?: selectServer(activeId, servers)

            if (server == null) {
                val msg = getString(R.string.no_server_configured)
                container.logStore.error(TAG, msg)
                container.tunnelManager.markError(msg)
                // (1.0.5) A config error is never held by the kill
                // switch: nothing to retry. Drop any blackhole.
                killSwitchHolding = false
                closeBlackhole()
                stopSelf()
                return@launch
            }

            if (sessionServer == null) {
                // The user's own server: record it (it may have been
                // the fallback first server) and tell the policy.
                container.settingsRepository.setActiveServerId(server.id)
                failover.setPreferred(server.id)
            }
            container.tunnelManager.markConnecting(settings.connectionMode, server)
            container.logStore.info(
                TAG,
                "Connecting in ${settings.connectionMode.name} mode to ${server.name} (${server.zone})"
            )

            try {
                val bridge = container.tunnelManager.bridge
                // (1.0.3): per-network resolver memory — load this
                // network's own pool (else the global pool) before
                // the lists below are built from it.
                refreshNetworkResolverPool(currentNetwork)
                // (1.0.5): settings the user saved for THIS network from a
                // network test override TCP mode and answer size for this
                // connect only; other networks use the global Settings.
                val saved = container.tunnelManager.networkSettings.get(
                    com.breakthebarriers.unbar.data.datastore.ResolverHealthStore.currentNetworkKey.value
                )
                val effTcpMode = saved?.tcpOn ?: settings.tcpMode
                val effMaxAnswer = saved?.maxAnswer ?: settings.maxAnswer
                if (saved != null) {
                    container.logStore.info(
                        TAG,
                        "Using settings saved for this network: TCP ${if (effTcpMode) "on" else "auto"}, answer ${if (effMaxAnswer == 0) "auto" else effMaxAnswer}"
                    )
                }
                val resolvers = container.tunnelManager.resolveListForSettings(settings)
                val discoveryEnabled = container.tunnelManager.isDiscoveryEnabled(settings)

                // DNS answer-size cap (1.0.28): must be stored on the
                // Go tunnel BEFORE start() — Start() reads it when
                // building the client config. Applies on next connect.
                bridge.setMaxAnswer(effMaxAnswer)
                // (1.0.3): the background pool probe uses the scan
                // transport too (a TCP-only resolver kept by a
                // UDP + TCP scan must not be evicted by UDP probes).
                bridge.setScanTransport(settings.scanUdpTcp)

                // (1.0.53): the rest of the pool goes as Discovery
                // candidates — also before start(), for the same
                // reason. Custom mode has no pool: empty.
                bridge.setDiscoveryCandidates(container.tunnelManager.candidateListForSettings(settings))
                // (1.0.5-beta51): Custom / Import start from their own
                // verified pool like Built-in; the rest of the list is
                // vetted as candidates. Empty in Built-in or with no pool.
                bridge.setUserCandidates(container.tunnelManager.userCandidatesForSettings(settings))

                // (2026-12-04): the underlying network's own DNS servers
                // (IPv4 and IPv6) as extra resolvers for THIS session —
                // also before start(). The ones a network test on this
                // network found carrying the tunnel go first. The core
                // keeps them out of the stored pool (session-only) and
                // drops IPv6 ones when the phone has no IPv6 route. A
                // network change reconnects, so this follows the network.
                val networkDns = container.tunnelManager.networkDnsServers(currentNetwork)
                val networkDnsOk = container.tunnelManager.networkSettings.networkDnsOk(
                    com.breakthebarriers.unbar.data.datastore.ResolverHealthStore.currentNetworkKey.value
                )
                bridge.setNetworkResolvers(networkDns, networkDns.filter { it in networkDnsOk })
                if (networkDns.isNotEmpty()) {
                    container.logStore.info(
                        TAG,
                        "Network DNS added for this session: ${networkDns.size} (${networkDns.count { it.startsWith("[") }} IPv6, ${networkDns.count { it in networkDnsOk }} tested OK)"
                    )
                }

                // (1.0.4, H7): the Go core follows the Diagnostic
                // logs setting — off means no dial destinations in
                // Stats() (see Tunnel.SetDiagnosticLogging).
                bridge.setDiagnosticLogging(settings.diagnosticLogsEnabled)
                // 1. Start the tunnel core
                bridge.start(
                    zone = server.zone,
                    serverKeyB64 = server.publicKeyB64,
                    resolvers = resolvers,
                    discoveryEnabled = discoveryEnabled,
                    country = settings.discoveryCountry,
                    tcpMode = effTcpMode
                )
                // Hand the whole pool to the Go core so its
                // background 30s loop rotates over it from the first
                // tick (never the full 2,307). In Custom mode the
                // list is the user's own resolvers; in Built-in mode
                // with no memory the list is empty and the loop has
                // nothing to probe until a Test scan supplies one.
                container.tunnelManager.handProbeList(container.tunnelManager.probeListForSettings(settings))
                // 2. Apply geo bypass & custom bypass domains before attaching TUN (Routing step 2)
                bridge.setGeoBypass(settings.iranGeoBypass)
                bridge.setBypassDomains(settings.customBypassList)
                bridge.setBandwidthLimit(settings.uploadLimitBps, settings.downloadLimitBps)

                // 3. Configure mode-specific transport (Routing step 1 & 3)
                if (settings.connectionMode == ConnectionMode.VPN) {
                    val pfd = establishTun(settings)
                        ?: throw IllegalStateException("VpnService.Builder.establish() returned null — check VPN permission")
                    synchronized(tunLock) { tunInterface = pfd }
                    // (1.0.5) Settings shows the size Auto picked.
                    container.tunnelManager.setAutoMtu(if (loadedSettings.mtu == 0) settings.mtu else 0)
                    // VPN mode: the tunnel bridge (lwIP) owns the TUN fd
                    // and forwards traffic to the Go SOCKS5 proxy on
                    // loopback. The Go tunstack is NOT used here — it
                    // is the iOS data plane (see core/tunstack.go).
                    // MTU: the TUN interface (Builder.setMtu below)
                    // and the bridge (mtu below) both use settings.mtu.
                    // (1.0.4, H6): the internal bridge gets a fresh
                    // random 128-bit username and password and a
                    // random ephemeral port every session — never the
                    // old fixed 18080 with no credentials, which any
                    // local app could use as an open proxy through
                    // the tunnel. The credentials live only in this
                    // call's locals (passed in-process to the Go core
                    // and the bridge below); they are never stored or
                    // logged.
                    val (hevPort, hevUser, hevPass) = newInternalSocksSession()
                    bridge.startSocks(hevPort, hevUser, hevPass)
                    // (1.0.38, g): fail fast — verify the loopback
                    // SOCKS listener is actually accepting before
                    // the bridge is started on top of it.
                    // ServerSocket(0) only proves the port was free a
                    // moment ago (TOCTOU), and startSocks() throws
                    // on a Go listen error but cannot prove the
                    // listener accepts. Without this probe a dead
                    // SOCKS backend only surfaces in the watchdog
                    // 20s later.
                    if (!bridge.verifySocksListening(hevPort)) {
                        runCatching { bridge.stopSocks() }
                        throw IllegalStateException("Internal SOCKS5 proxy is not accepting on 127.0.0.1:$hevPort")
                    }
                    val hevResult = HevSocks5Tunnel.start(
                        tunFd = pfd,
                        socksAddress = "127.0.0.1",
                        socksPort = hevPort,
                        socksUsername = hevUser,
                        socksPassword = hevPass,
                        mtu = settings.mtu,
                        ipv4Address = "10.0.0.2",
                        // Bridge C-log file (1.0.14): the bridge writes its own
                        // diagnostic logs here; the tailer feeds them
                        // into LogStore. Fresh file per session.
                        // (1.0.5-beta4, battery) Only with diagnostic logs on:
                        // the tailer's lines are WARN, which LogStore drops
                        // when they are off, so the file and the 1.5s tailer
                        // were wasted work. Toggling applies on the next connect.
                        logFilePath = if (settings.diagnosticLogsEnabled) {
                            java.io.File(filesDir, "hev.log").absolutePath
                        } else {
                            null
                        }
                    )
                    if (hevResult.isFailure) {
                        runCatching { bridge.stopSocks() }
                        throw hevResult.exceptionOrNull()
                            ?: RuntimeException("Tunnel bridge failed to start")
                    }
                    container.logStore.info(TAG, "Tunnel bridge started (SOCKS5 127.0.0.1:$hevPort, TUN fd=${pfd.fd})")
                } else {
                    val socksPass = container.settingsRepository.getSocksPassword()
                    bridge.startSocks(settings.socksPort, settings.socksUsername, socksPass)
                    // (1.0.38, g): same fail-fast probe as VPN
                    // mode — a listener that never accepts must
                    // fail the connect now, not 20s later.
                    if (!bridge.verifySocksListening(settings.socksPort)) {
                        runCatching { bridge.stopSocks() }
                        throw IllegalStateException("Local SOCKS5 proxy is not accepting on 127.0.0.1:${settings.socksPort}")
                    }
                    container.logStore.info(TAG, "Local SOCKS5 proxy listening on 127.0.0.1:${settings.socksPort}")
                }

                // Resolve server IP for Model B status card — from
                // the Go core only (it resolves the zone through the
                // tunnel). No system-DNS fallback: a direct lookup
                // would leave the tunnel and leak the server zone.
                // Blank until Go resolves it; the stats loop fills
                // it in and the card shows just the name meanwhile.
                val stats = bridge.stats()
                val serverIp = stats.serverIp

                container.tunnelManager.markConnected(settings.connectionMode, server, serverIp)
                isTunnelUp = true
                sessionEverConnected = true
                // (1.0.5) Kill switch: the real tunnel is up (in VPN
                // mode its TUN already replaced any blackhole), so
                // the hold ends and the blackhole fd is released.
                killSwitchHolding = false
                killSwitchRetries = 0
                closeBlackhole()
                publishSystemVpnProtection()
                failover.onConnected(server.id, System.currentTimeMillis())
                // (1.0.5, F1) Notification shows the display-state
                // label (here: "Authenticating…" — the tunnel is up
                // but the server has not answered yet), never the
                // server IP (privacy). The IP stays on the Home
                // status card via markConnected.
                notifServerName = server.name.ifBlank { null }
                updateNotification(getString(container.tunnelManager.displayStatus.value.stringRes()))
                container.logStore.info(TAG, if (serverIp.isBlank()) "Connected to ${server.zone}" else "Connected to ${server.zone} ($serverIp)")

                startNotificationUpdates(settings)
                startWatchdog(settings, server)
            } catch (e: Throwable) {
                // A cancelled job (superseded by a newer connect,
                // or a user disconnect) owns no teardown here —
                // the superseding/disconnect path does it.
                if (!isActive) return@launch
                container.logStore.error(TAG, "Connection failed: ${e.message ?: e.javaClass.simpleName}")
                // (1.0.5) Kill switch: hold all traffic in a blackhole
                // interface BEFORE the teardown below closes the real
                // TUN, so apps never go direct while Unbar retries.
                // Off (or SOCKS mode, or the blackhole cannot be
                // built): the old behaviour — full teardown, and the
                // error card if no retry/failover is left.
                val holdTraffic = !userRequestedStop && engageKillSwitch(settings)
                // Stop the bridge first: it owns the TUN fd. (A no-op if the bridge
                // never started.)
                stopHevTunnel()
                stopGoBridge()
                closeTunInterfaceWhenStopped()
                // (1.0.38, c): retry once with backoff instead of
                // failing immediately — a transient failure (e.g.
                // the SOCKS port race above, or a slow first
                // start) should not drop the user to an error
                // card at once. Only the first attempt retries;
                // the retry's own failure goes straight to the
                // error path below. No retry after a user stop.
                if (attempt == 0 && !userRequestedStop) {
                    container.logStore.warn(TAG, "Retrying connect once in 3s")
                    delay(3_000L)
                    if (!userRequestedStop) {
                        startTunnel(attempt = 1)
                    }
                    return@launch
                }
                // (1.0.5) The retry failed too: with failover on, try
                // the next saved server before giving up. Each server
                // is tried at most once per chain, so this ends.
                if (!userRequestedStop && container.settingsRepository.current().autoFailover && servers.size > 1) {
                    failover.onConnectFailed(server.id, System.currentTimeMillis())
                    val next = pickFailoverServer(servers)
                    if (next != null) {
                        container.logStore.warn(TAG, "Connect to ${server.name} failed; switching to ${next.name}")
                        startTunnel(attempt = 0, switchToServerId = next.id)
                        return@launch
                    }
                    container.logStore.warn(TAG, "Connect to ${server.name} failed; no other server left to try")
                }
                // (1.0.5) Kill switch: keep the blackhole and the
                // foreground service, and retry with backoff.
                if (holdTraffic && !userRequestedStop) {
                    holdTrafficAndRetry(e.message ?: e.javaClass.simpleName)
                    return@launch
                }
                container.tunnelManager.markError(e.message ?: "Connection failed")
                killSwitchHolding = false
                closeBlackhole()
                stopForegroundCompat()
                stopSelf()
            }
            }
        }
    }

    // (1.0.5) The policy's pick among the saved servers (null: none left).
    private fun pickFailoverServer(servers: List<ServerEntity>): ServerEntity? {
        val candidates = buildJsonArray {
            servers.forEach { s ->
                add(buildJsonObject {
                    put("id", JsonPrimitive(s.id))
                    put("healthy", s.lastHealthy?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("latencyMs", s.lastLatencyMs?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("testedAtMs", JsonPrimitive(s.lastTestedAtMs ?: 0L))
                })
            }
        }.toString()
        val id = runCatching { failover.next(candidates, System.currentTimeMillis()) }.getOrDefault(-1L)
        return servers.firstOrNull { it.id == id }
    }

    // (1.0.5) Tear the tunnel down and start it on another server.
    // Same stop/start order as the watchdog's reconnect.
    // (1.0.5) suspend: it reads the kill switch setting before the
    // teardown (called only from the watchdog coroutine).
    private suspend fun switchServer(from: ServerEntity, to: ServerEntity, silentMs: Long) {
        container.logStore.warn(
            TAG,
            "Server ${from.name} silent for ${silentMs / 1000}s; switching to ${to.name}"
        )
        notifServerName = to.name.ifBlank { null }
        lastFailoverNoticeAtMs = System.currentTimeMillis()
        updateNotification(getString(R.string.failover_switched, to.name))
        // Kill switch: blackhole first, so the switch never leaks.
        engageKillSwitch(lastSessionSettings)
        stopHevTunnel()
        stopGoBridge()
        closeTunInterfaceWhenStopped()
        startTunnel(switchToServerId = to.id)
    }

    /**
     * Builds the Android TUN interface following the strict routing order:
     * 1. Per-app routing (and always excluding Unbar itself so outbound DNS does not loop into TUN)
     * 2. Iran geo bypass + custom bypass (handled inside core before tunneling)
     * 3. Tunnel
     */
    private fun establishTun(settings: AppSettings): ParcelFileDescriptor? {
        return newTunBuilder(settings).establish()
    }

    // The TUN configuration shared by the real interface and the kill
    // switch blackhole (1.0.5): same addresses, routes (0.0.0.0/0 and
    // ::/0), DNS and per-app routing, so the blackhole blocks exactly
    // the apps the tunnel would carry — and never Unbar itself, whose
    // own DNS queries must reach the network to reconnect. Throws for
    // "Only selected apps" with no app selected (see below).
    private fun newTunBuilder(settings: AppSettings): Builder {
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .setMtu(settings.mtu)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            // IPv6 (1.0.15, B1): without an IPv6 address + route,
            // IPv6 traffic left the tunnel on IPv6 networks (the bridge
            // was already configured ipv6 fd00::1, but the TUN had
            // no IPv6 address so Android never routed IPv6 into
            // it). fd00::2 is the TUN's own address in the bridge's ULA
            // prefix; ::/0 routes all IPv6 through the tunnel.
            .addAddress("fd00::2", 128)
            .addRoute("::", 0)
            // DNS goes to a plain public resolver (8.8.8.8): fake
            // DNS is OFF in 1.0.10, so the bridge no longer answers DNS
            // itself. The Go core intercepts all port-53 queries
            // regardless of destination and forwards them through
            // the DNS tunnel (FWD_UDP / DNS-via-DoH in VPN mode;
            // UDP ASSOCIATE for SOCKS-mode clients), so no
            // DNS ever leaves the tunnel unprotected.
            .addDnsServer("8.8.8.8")
            // Non-blocking TUN fd (1.0.13): the bridge never sets
            // O_NONBLOCK on the fd itself, so its blocking mode
            // comes entirely from this Builder call.
            .setBlocking(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        // Step 1: Per-app routing
        when (settings.perAppMode) {
            PerAppRoutingMode.ALLOW_ALL_EXCEPT -> {
                // Always exclude Unbar itself so the tunnel client's outbound DNS queries bypass TUN
                runCatching { builder.addDisallowedApplication(packageName) }
                settings.perAppPackages.forEach { pkg ->
                    if (pkg != packageName) {
                        runCatching { builder.addDisallowedApplication(pkg) }
                            .onFailure { container.logStore.warn(TAG, "Could not disallow $pkg: ${it.message}") }
                    }
                }
            }
            PerAppRoutingMode.ONLY_SELECTED -> {
                // (1.0.15, B2): with zero apps selected the old code
                // only disallowed Unbar itself — but with no
                // addAllowedApplication call Android routes ALL apps
                // through the TUN, inverting the mode to allow-all.
                // Refuse to connect instead: the user must pick at
                // least one app (or switch modes). The exception
                // surfaces as a clear error on the status card.
                if (settings.perAppPackages.isEmpty()) {
                    throw IllegalStateException(
                        "No apps selected for \"Only selected apps\" mode — " +
                        "select at least one app, or switch to \"All except selected\""
                    )
                }
                settings.perAppPackages.forEach { pkg ->
                    if (pkg != packageName) {
                        runCatching { builder.addAllowedApplication(pkg) }
                            .onFailure { container.logStore.warn(TAG, "Could not allow $pkg: ${it.message}") }
                    }
                }
            }
        }

        return builder
    }

    // (1.0.5) Kill switch: establish the blackhole interface. Same
    // routes as the real TUN (newTunBuilder), but nothing ever reads
    // it: packets apps send into it are dropped by the kernel, so
    // nothing leaves the device outside the tunnel. A new blackhole
    // replaces the previous one (the old fd is closed after the new
    // interface is up). Returns false when it could not be built.
    private fun establishBlackhole(settings: AppSettings): Boolean {
        val pfd: ParcelFileDescriptor? = try {
            val mtu = if (settings.mtu > 0) settings.mtu else MTU_AUTO_FALLBACK
            newTunBuilder(settings.copy(mtu = mtu)).establish()
        } catch (e: Exception) {
            container.logStore.warn(TAG, "Kill switch: could not block traffic: ${e.message ?: e.javaClass.simpleName}")
            null
        }
        if (pfd == null) {
            container.logStore.warn(TAG, "Kill switch: blackhole interface not established")
            return false
        }
        val old = synchronized(tunLock) {
            val previous = blackholeInterface
            blackholeInterface = pfd
            previous
        }
        runCatching { old?.close() }
        return true
    }

    private fun closeBlackhole() {
        val old = synchronized(tunLock) {
            val previous = blackholeInterface
            blackholeInterface = null
            previous
        }
        runCatching { old?.close() }
    }

    // (1.0.5) Kill switch: if it is on (read live, so the switch
    // applies without a reconnect) and the session is in VPN mode,
    // establish the blackhole and return true. Called BEFORE any
    // teardown that would leave the device without a VPN interface.
    // `settings` is the session's effective settings when known.
    private suspend fun engageKillSwitch(settings: AppSettings?): Boolean {
        if (userRequestedStop) return false
        if (!sessionEverConnected) return false
        val live = runCatching { container.settingsRepository.current() }.getOrNull() ?: return false
        if (!live.killSwitch) return false
        val session = settings ?: lastSessionSettings ?: live
        if (session.connectionMode != ConnectionMode.VPN) return false
        if (userRequestedStop) return false
        return establishBlackhole(session)
    }

    // (1.0.5) Kill switch hold, called from the failed connect job
    // with the blackhole already up: show "traffic blocked" (Home
    // and notification), wait the backoff step, then start a fresh
    // chain — the user's own server first and every saved server
    // again via failover. A user disconnect cancels the wait.
    private suspend fun holdTrafficAndRetry(reason: String) {
        val step = killSwitchRetries
        killSwitchRetries = step + 1
        val waitMs = KILL_SWITCH_BACKOFF_MS[step.coerceAtMost(KILL_SWITCH_BACKOFF_MS.size - 1)]
        killSwitchHolding = true
        // The network callbacks must not schedule reconnects of a
        // tunnel that is not up; the hold retries on its own.
        isTunnelUp = false
        container.tunnelManager.markKillSwitchHolding(reason)
        publishSystemVpnProtection()
        updateNotification(getString(R.string.kill_switch_notif_blocked))
        container.logStore.warn(TAG, "Kill switch: traffic blocked; retrying in ${waitMs / 1000}s")
        killSwitchWaiting = true
        try {
            delay(waitMs)
        } finally {
            killSwitchWaiting = false
        }
        if (userRequestedStop) return
        sessionServerId = null
        failover.reset(-1L)
        startTunnel(attempt = 1)
    }

    // (1.0.5) A network came back while the hold sleeps its backoff:
    // retry now instead of waiting. Never interrupts a running
    // connect attempt (only while killSwitchWaiting).
    private fun retryKillSwitchHoldNow() {
        if (!killSwitchHolding || !killSwitchWaiting || userRequestedStop || networkPaused) return
        container.logStore.info(TAG, "Network available; retrying the blocked tunnel now")
        killSwitchRetries = 0
        sessionServerId = null
        failover.reset(-1L)
        startTunnel(attempt = 1)
    }

    // (1.0.5) Publish Android's Always-on VPN / lockdown state for
    // this app (only readable inside the running VpnService, API 29+).
    // Below API 29 nothing is published (null): Settings shows no
    // status rather than a wrong one.
    private fun publishSystemVpnProtection() {
        val value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { SystemVpnProtection(alwaysOn = isAlwaysOn, lockdown = isLockdownEnabled) }.getOrNull()
        } else {
            null
        }
        container.tunnelManager.setSystemVpnProtection(value)
    }

    // (1.0.5, F1) Keeps the foreground notification's text live from
    // the ONE display-state source (TunnelManager.displayStatus),
    // refreshed by the stats loop. The notification itself is mandatory
    // while the VPN runs, so there is no toggle to hide it.
    //
    // Text, in order:
    //   - kill-switch hold: the existing "Reconnecting… traffic blocked
    //     until reconnected" line (unchanged — the pill on the card
    //     already says "Reconnecting…").
    //   - a problem state (server not responding / traffic blocked):
    //     the pill label — speeds would lie while the server is not
    //     answering, so they are not shown then.
    //   - healthy + speeds switch on: the live speeds (unchanged).
    //   - healthy + speeds switch off: the pill label ("Protected" /
    //     "Proxy ready" / "Authenticating…") instead of the old fixed
    //     "You are protected." — that claim was the F1 lie.
    // The 10s failover guard keeps the "Server not answering. Switched
    // to …" line visible after a switch, like iOS's 10s notice window.
    private fun startNotificationUpdates(settings: AppSettings) {
        notificationJob?.cancel()
        notificationJob = serviceScope.launch {
            // (1.0.38, e-iii): only notify when the shown text actually
            // changes — the snapshot ticks every 1.5s and every notify()
            // rebuilds the notification, even when the displayed speeds
            // are identical. Compared against lastNotificationText (the
            // text actually shown, including direct writes from the
            // failover / kill-switch paths), not a local copy, so a
            // transient message is never mistaken for the current text.
            // (1.0.5-beta4, battery) No updates while the screen is off
            // (nobody sees them); when it turns back on the combine
            // re-emits and the notification is refreshed once at once.
            combine(
                container.tunnelManager.displayStatus,
                container.tunnelManager.snapshot,
                container.tunnelManager.screenOn
            ) { display, snap, on -> Triple(display, snap, on) }.collect { (display, snap, on) ->
                if (!isActive || userRequestedStop) return@collect
                if (!on) {
                    lastNotificationText = null
                    return@collect
                }
                // Failover notice (10s): let "Switched to …" stand.
                if (System.currentTimeMillis() - lastFailoverNoticeAtMs < 10_000L) return@collect
                val text = when {
                    display == DisplayStatus.RECONNECTING ->
                        getString(R.string.kill_switch_notif_blocked)
                    display.isProblem ->
                        getString(display.stringRes())
                    settings.showSpeedsInNotification -> {
                        val up = com.breakthebarriers.unbar.ui.components.formatSpeedBps(snap.stats.speedUpBps)
                        val down = com.breakthebarriers.unbar.ui.components.formatSpeedBps(snap.stats.speedDownBps)
                        // No server IP here: the notification must never show
                        // it (privacy). The IP stays on the Home status card.
                        // (1.0.5) Server name is the title; this line under it
                        // carries only the speeds, upload first (like v2rayNG).
                        "↑ $up   ↓ $down"
                    }
                    else -> getString(display.stringRes())
                }
                if (text != lastNotificationText) {
                    updateNotification(text)
                }
            }
        }
    }

    private fun startWatchdog(settings: AppSettings, server: ServerEntity) {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            // Data-plane health check (diagnostic only): in VPN mode the
            // tunnel can report CONNECTED while no data reaches apps
            // (e.g. the bridge data plane is stalled and DNS never
            // answers). The Go stats are cumulative session bytes, so
            // capture the baseline at connect and compare on each tick.
            // Detection only — this never disconnects or reconnects;
            // it just makes the silent failure visible in the app's
            // diagnostic log, where it was previously invisible.
            //
            // DIAGNOSTIC (1.0.6): download-only. The earlier total
            // (up+down) check missed the failure: upload flows (apps
            // send requests, ~1.8 KB/s) while download stays 0
            // (nothing comes back), so total bytes increase and the
            // check never fires. Comparing DOWNLOAD bytes only
            // catches exactly that: requests go out, responses never
            // arrive. (A truly idle user also shows download 0, so
            // the message says "may be blocked".)
            val baselineDownBytes = runCatching {
                container.tunnelManager.bridge.stats().bytesDownSession
            }.getOrDefault(0L)
            var noDataErrorLogged = false
            // DIAGNOSTIC (1.0.12): one-time latches for the pipe
            // stall warnings and the geoip failure line, so the
            // watchdog logs each exactly once per session.
            var pipeStallUpLogged = false
            var pipeStallDownLogged = false
            var geoErrorLogged = false
            // DIAGNOSTIC (1.0.14, D1): one-time latch for the
            // "pathStats unavailable" note, so a missing/empty
            // pathStats does not spam the log every 20s.
            var soarPathUnavailableLogged = false
            var lastStatsLine = ""
            var lastPathSummary = ""
            var lastPathListMs = 0L
            var unhealthyResolvers: Set<String> = emptySet()
            // (1.0.38, c): consecutive failed health checks —
            // teardown needs two in a row (see below).
            var consecutiveFailures = 0
            // (1.0.5-beta4, battery) When test() last ran (elapsed
            // realtime): with the screen off it runs every 60s, not on
            // every 20s tick. 0 = not yet, so the first tick tests.
            var lastHealthTestMs = 0L

            while (isActive && !userRequestedStop) {
                delay(20_000L)

                // Offline pause: while paused the bridge is
                // stopped, so the health check below would fail
                // on every tick and the two-failure teardown
                // would fire a reconnect into a dead network.
                // Skip the whole tick (the diagnostics too —
                // they would only log a stopped bridge) and
                // drop any stale failure count, so a single
                // blip right after resume cannot tear the fresh
                // tunnel down at once.
                if (networkPaused) {
                    consecutiveFailures = 0
                    continue
                }

                // (1.0.38, d): ONE Stats() fetch per tick, parsed
                // once — Go/Pipe/geo/path values below all derive
                // from this snapshot instead of each re-calling
                // bridge.stats() and re-parsing the JSON.
                val snap = container.tunnelManager.bridge.statsSnapshot()

                // First tick is ~20s after connect. If VPN mode is up
                // and download bytes have not increased since connect,
                // log an ERROR once so the Logs screen shows it.
                if (!noDataErrorLogged && settings.connectionMode == ConnectionMode.VPN) {
                    val currentDownBytes = snap.stats.bytesDownSession
                    if (currentDownBytes <= baselineDownBytes) {
                        container.logStore.error(TAG, "VPN connected but no data flowing — DNS/data plane may be blocked")
                        noDataErrorLogged = true
                    }
                }

                // DIAGNOSTIC (1.0.6): log the bridge's own tx/rx every 20s
                // so the fault can be localized. Bridge rx=0 and Go
                // down=0 -> the fault is before the bridge (tunnel/server
                // side). Bridge rx increments only after a successful
                // write into the TUN, so rx>0 means the bytes WERE
                // delivered into the TUN; if the app still gets
                // nothing, the fault is downstream of the bridge's write
                // (TUN/app side), not in the bridge. getStats() is null
                // when the bridge is not running (e.g. SOCKS mode), so this
                // is a no-op there.
                // (1.0.5-beta4, battery) The HevStats / GoStats /
                // PipeStats / SoarPath dumps are built only with
                // diagnostic logs on: LogStore drops INFO/WARN when they
                // are off, but the strings (a ~2.4 KB per-path line among
                // them) were still built every 20s.
                // (1.0.5-beta48) Log diet: the buffer holds 500 lines, and the
                // 20s dumps (4 stats lines, a ~2.4 KB path line, per-resolver
                // lines, peer-reset streams, hev EAGAIN spam) pushed the
                // connect / error lines out within minutes. Now:
                //  - one "Stats" line per tick (bridge + Go + pipe + streams
                //    + hev stall count), skipped when nothing moved;
                //  - SoarPath summary per tick only when it changed; the
                //    full path list every 2 min; a per-resolver detail line
                //    only when a resolver turns unhealthy (and one line when
                //    it recovers);
                //  - SoarStream only for streams that ended with data still
                //    unacked or via a watchdog / app abort — plain peer
                //    resets with nothing pending are dropped.
                // Every counter the old lines had is still in the log.
                if (settings.connectionMode == ConnectionMode.VPN && container.logStore.enabled) {
                    runCatching {
                        val s = snap.stats
                        val hs = HevSocks5Tunnel.getStats()
                        val bridge = if (hs != null) {
                            "bridge tx=${hs.txBytes} rx=${hs.rxBytes} pkts=${hs.txPackets}/${hs.rxPackets} udpRej=${hs.udpRejectBytes}B/${hs.udpRejectPackets} tcp dup=${hs.dupSeg} oow=${hs.oowSeg} drop=${hs.dropNoPcb}/${hs.dropErrMem}/${hs.dropOther}"
                        } else "bridge -"
                        val streams = if (s.maxStreams > 0) "${s.activeStreams}/${s.maxStreams}" else "${s.activeStreams}"
                        val core = "streams=$streams | $bridge | go up=${s.bytesUpSession} down=${s.bytesDownSession} wireUp=${s.wireUpSession} wireDown=${s.wireDownSession} | pipe up=${s.socksUpSession} down=${s.socksDownSession} udpDrop=${s.udpDropped}"
                        val stall = HevStallCounter.drain()
                        if (core != lastStatsLine || stall != null) {
                            lastStatsLine = core
                            container.logStore.info("Stats", if (stall != null) "$core | eagain=$stall" else core)
                        }
                        if (s.pipeStallUp && !pipeStallUpLogged) {
                            container.logStore.warn(TAG, "PipeStall up: no pipe progress for >10s while a connection is open")
                            pipeStallUpLogged = true
                        }
                        if (s.pipeStallDown && !pipeStallDownLogged) {
                            container.logStore.warn(TAG, "PipeStall down: no pipe progress for >10s while a connection is open")
                            pipeStallDownLogged = true
                        }
                    }
                    runCatching {
                        container.tunnelManager.bridge.drainStreamLog().forEach { rec ->
                            // (1.0.5-beta48) Hide only a plain peer reset: the stream's
                            // first end must be the peer reset itself. A watchdog end
                            // that later also saw a reset (unacked=0) stays visible.
                            val routine = rec.contains("first=abort:soar: stream reset by peer@") &&
                                rec.contains("unacked=0")
                            if (!routine) container.logStore.info("SoarStream", rec)
                        }
                    }
                    runCatching {
                        val paths = snap.paths
                        if (paths.isEmpty()) {
                            if (!soarPathUnavailableLogged) {
                                container.logStore.info("SoarPath", "pathStats unavailable")
                                soarPathUnavailableLogged = true
                            }
                        } else {
                            val healthy = paths.count { it.healthy }
                            val suspended = paths.count { it.suspended }
                            val best = paths.maxByOrNull { it.window }
                            val first = paths.first()
                            val summary = "summary: ${paths.size} paths, $healthy healthy, best window ${best?.window} @ ${best?.resolver}, $suspended suspended, dataAns=${first.dataAns} emptyAns=${first.emptyAns} downBytes=${first.downBytes} upBytes=${first.upBytes} liveQ=${first.liveQueries} wantQ=${first.wantQueries} backlog=${first.backlog} maxQ=${first.maxInflight}"
                            if (summary != lastPathSummary) {
                                lastPathSummary = summary
                                container.logStore.info("SoarPath", summary)
                            }
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastPathListMs >= 120_000L) {
                                lastPathListMs = nowMs
                                val compact = paths.joinToString(" | ") { p ->
                                    "${p.resolver} w${p.window} l${"%.2f".format(java.util.Locale.US, p.loss)} s${p.succ}/l${p.late}/n${p.never}/e${p.expired} nl=${p.nameLen}"
                                }
                                container.logStore.info("SoarPath", "paths: $compact")
                            }
                            val unhealthyNow = paths.filter { it.suspended || it.loss > 0.5 || it.window <= 1.0 || !it.verified }
                            val nowSet = unhealthyNow.map { it.resolver }.toSet()
                            unhealthyNow.filter { it.resolver !in unhealthyResolvers }.forEach { p ->
                                container.logStore.info(
                                    "SoarPath",
                                    "unhealthy resolver=${p.resolver} transport=${p.transport} verified=${p.verified} suspended=${p.suspended} rtt=${p.rttMs}ms loss=${"%.2f".format(java.util.Locale.US, p.loss)} window=${p.window} name_len=${p.nameLen} answer_limit=${p.answerLimit} succ=${p.succ} late=${p.late} exp=${p.expired} never=${p.never} held=${p.heldMeanMs}/${p.heldMaxMs}ms"
                                )
                            }
                            val recovered = unhealthyResolvers.filter { it !in nowSet && paths.any { p -> p.resolver == it } }
                            if (recovered.isNotEmpty()) {
                                container.logStore.info("SoarPath", "recovered: ${recovered.joinToString(", ")}")
                            }
                            unhealthyResolvers = nowSet
                        }
                    }
                }

                // DIAGNOSTIC (1.0.12): the country lookup records
                // its failure reason in Stats() (geoError) when both
                // geoip services fail. Log it once so the missing
                // country tag has a visible cause instead of a blank.
                if (!geoErrorLogged) {
                    val s = snap.stats
                    if (s.geoError.isNotBlank()) {
                        container.logStore.warn(TAG, "GeoIP country lookup failed: ${s.geoError}")
                        geoErrorLogged = true
                    }
                }

                // (1.0.5) Server failover: the policy judges the
                // server's liveness (authenticated answers, not the
                // local dial test() below, which succeeds on a dead
                // server once a session exists). Read the setting
                // live so the switch applies without a reconnect.
                if (!userRequestedStop && container.settingsRepository.current().autoFailover) {
                    val s = snap.stats
                    val verdict = runCatching {
                        failover.evaluate(
                            System.currentTimeMillis(),
                            s.serverSilentMs,
                            s.resolverErrAgoMs,
                            hasActiveNetwork() && !networkPaused
                        )
                    }.getOrDefault(core.Core.FailoverOK)
                    if (verdict != core.Core.FailoverOK) {
                        val servers = container.dao.getAllServers()
                        val next = if (verdict == core.Core.FailoverSwitch && servers.size > 1) {
                            pickFailoverServer(servers)
                        } else {
                            null
                        }
                        if (next != null) {
                            switchServer(server, next, s.serverSilentMs)
                        } else {
                            container.logStore.warn(
                                TAG,
                                "Server ${server.name} silent for ${s.serverSilentMs / 1000}s; reconnecting it" + (
                                    if (verdict == core.Core.FailoverSwitch) " (no other server available)" else "")
                            )
                            // Kill switch: blackhole first (1.0.5).
                            engageKillSwitch(settings)
                            stopHevTunnel()
                            stopGoBridge()
                            closeTunInterfaceWhenStopped()
                            startTunnel()
                        }
                        break
                    }
                }

                // (1.0.38, c): two consecutive failures before a
                // teardown. test() returns -1 on a failed dial and
                // never throws for one — the old code ignored the
                // return value and treated every call as healthy
                // unless it threw, so the check could never fire.
                // A single failure re-tests once after a 5s delay:
                // a transient blip must not tear the tunnel down.
                // The "no download bytes" diagnostic above stays
                // the fast stall signal — it only logs, it never
                // disconnects.
                // (1.0.5-beta4, battery) Screen off: test() at most every
                // 60s (each is a tunnel dial and a short busy-poll burst).
                // Failover above keeps its own 20s liveness check.
                val testNowMs = SystemClock.elapsedRealtime()
                if (!container.tunnelManager.isScreenOn && lastHealthTestMs != 0L &&
                    testNowMs - lastHealthTestMs < 60_000L
                ) {
                    continue
                }
                lastHealthTestMs = testNowMs
                val rtt = runCatching { container.tunnelManager.bridge.test() }.getOrDefault(-1L)
                if (rtt < 0L && !userRequestedStop) {
                    consecutiveFailures++
                    if (consecutiveFailures < 2) {
                        container.logStore.warn(TAG, "Tunnel health check failed (attempt $consecutiveFailures/2); re-testing in 5s")
                        delay(5_000L)
                        val retryRtt = runCatching { container.tunnelManager.bridge.test() }.getOrDefault(-1L)
                        if (retryRtt >= 0L) {
                            consecutiveFailures = 0
                        } else {
                            consecutiveFailures++
                        }
                    }
                    if (consecutiveFailures >= 2 && !userRequestedStop) {
                        container.logStore.warn(TAG, "Tunnel health check failed twice; attempting auto-reconnect")
                        // Kill switch: blackhole first (1.0.5).
                        engageKillSwitch(settings)
                        stopHevTunnel()
                        stopGoBridge()
                        closeTunInterfaceWhenStopped()
                        startTunnel()
                        break
                    }
                } else {
                    consecutiveFailures = 0
                }
            }
        }
    }

    private fun disconnectAndStop() {
        watchdogJob?.cancel()
        connectJob?.cancel()
        notificationJob?.cancel()
        networkReconnectJob?.cancel()
        networkPauseJob?.cancel()
        networkPauseJob = null
        // The session is over: a stale pause must not survive
        // into the next connect (its watchdog would skip every
        // health-check tick).
        networkPaused = false
        isTunnelUp = false
        // (1.0.5) The user asked to stop: the kill switch lets go.
        // The blackhole fd is closed with the TUN in the finally.
        killSwitchHolding = false
        killSwitchWaiting = false
        container.tunnelManager.markDisconnecting()
        // (1.0.44, P1-6a): un-gate the UI from the Go stop. The
        // stops below run on dedicated threads and the service
        // stops anyway, so the status card must show
        // DISCONNECTED at once instead of sitting on
        // "Disconnecting..." for the ~5s the Go stop takes to
        // drain. markDisconnected() is idempotent (it cancels
        // the stats job, flushes usage once, closes the history
        // session once via finishCurrentSession's null guard,
        // and resets the snapshot), so the finally block below
        // calling it again is safe.
        container.tunnelManager.markDisconnected()
        serviceScope.launch {
            // (1.0.38, k): the two stops run IN PARALLEL on their
            // dedicated threads within a single shared 5s budget.
            // Sequential stops took up to 10s, not the 5-6s the
            // old comment claimed. Safe: Go Stop() closes only
            // its own SOCKS listener/client — its TUN handle is
            // nil on Android — and never touches the Android TUN
            // fd the bridge owns, so it does not depend on the
            // bridge being fully stopped first; the bridge's
            // in-flight SOCKS dials simply fail once the Go
            // listener closes. Start ordering (Go, then bridge)
            // is unchanged. A blocking JNI/Go call cannot be
            // interrupted by withTimeout(), so the deadline is
            // enforced by WAITING on different threads, not by
            // cancelling this coroutine. The finally block ALWAYS
            // runs.
            try {
                val hevFuture = submitHevStop()
                val goFuture = submitGoStop()
                val deadlineMs = System.currentTimeMillis() + 5_000L
                awaitStopFuture(hevFuture, (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L), "Bridge")
                awaitStopFuture(goFuture, (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L), "Go bridge")
                container.logStore.info(TAG, "Disconnected")
            } finally {
                closeTunInterfaceWhenStopped()
                closeBlackhole()
                container.tunnelManager.markDisconnected()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    // (1.0.15, C2): network-change auto-reconnect. The callback is
    // registered once in onCreate and lives for the service lifetime;
    // it only acts while the tunnel is up. A new network (Wi-Fi ->
    // mobile or the reverse) re-establishes the tunnel on it; a lost
    // network reconnects only if another network is already up
    // (otherwise the watchdog's 20s health check catches a dead
    // tunnel). The 2s delay lets the new network settle and collapses
    // rapid flaps into a single reconnect.
    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onNetworkAvailable(network)
            }

            override fun onLost(network: Network) {
                onNetworkLost(network)
            }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    // (1.0.3): per-network resolver memory. The key is the carrier
    // MCC-MNC on cellular or a hash of the gateway / IPv6 prefix on
    // Wi-Fi (never the SSID: no location permission), null -> the
    // global pool. The NetworkRequest above has NOT_VPN by default,
    // so `network` is always the underlying network, never our own
    // tunnel.
    private suspend fun refreshNetworkResolverPool(network: Network?) {
        val key = runCatching {
            if (network != null) {
                NetworkIdentity.keyFor(applicationContext, network)
            } else {
                NetworkIdentity.currentKey(applicationContext)
            }
        }.getOrNull()
        container.tunnelManager.onUnderlyingNetworkChanged(key)
    }

    private fun onNetworkAvailable(network: Network) {
        // Resume after an offline pause FIRST: the branch below
        // would swallow this (currentNetwork is null after the
        // loss), so the paused case is handled here. The flag is
        // cleared synchronously, before startTunnel(), so the
        // pause job aborts at its next check instead of tearing
        // down the fresh tunnel.
        if (networkPaused) {
            currentNetwork = network
            // (1.0.3): resolver memory follows the network in use.
            serviceScope.launch { refreshNetworkResolverPool(network) }
            networkPaused = false
            failover.onNetworkChanged(System.currentTimeMillis())
            if (userRequestedStop) return
            container.logStore.info(TAG, "Network available; resuming paused tunnel")
            startTunnel()
            return
        }
        // First network seen (or after a loss): just record it — the
        // tunnel is already on this network, no reconnect needed.
        if (currentNetwork == null) {
            currentNetwork = network
            // (1.0.3): resolver memory follows the network in use.
            serviceScope.launch { refreshNetworkResolverPool(network) }
            // (1.0.5) Kill switch hold: a network is back, retry now.
            retryKillSwitchHoldNow()
            return
        }
        if (network == currentNetwork) return
        // A different network became available while connected: the
        // tunnel is bound to the old one, so re-establish it.
        currentNetwork = network
        serviceScope.launch { refreshNetworkResolverPool(network) }
        failover.onNetworkChanged(System.currentTimeMillis())
        // (1.0.5) Kill switch hold: a new network, retry now.
        retryKillSwitchHoldNow()
        if (!isTunnelUp || userRequestedStop) return
        container.logStore.info(TAG, "Network changed; reconnecting tunnel")
        scheduleNetworkReconnect()
    }

    private fun onNetworkLost(network: Network) {
        if (network != currentNetwork) return
        currentNetwork = null
        failover.onNetworkChanged(System.currentTimeMillis())
        if (!isTunnelUp || userRequestedStop) return
        if (hasActiveNetwork()) {
            container.logStore.info(TAG, "Network lost; reconnecting tunnel")
            scheduleNetworkReconnect()
            return
        }
        // Total loss: no other network is up. The old code did
        // nothing here, so the tunnel stayed up and the Go core
        // kept firing DNS queries into the void — every query
        // expired, paths suspended, and app connections piled
        // past the stream cap (field test 1.0.0: Streams 400/256).
        // Pause instead: stop the tunnel now (no new streams)
        // and resume fresh when a network returns.
        networkPaused = true
        container.logStore.info(TAG, "Network lost; pausing tunnel until a network returns")
        networkReconnectJob?.cancel()
        networkReconnectJob = null
        pauseTunnelForOffline()
    }

    private fun scheduleNetworkReconnect() {
        networkReconnectJob?.cancel()
        networkReconnectJob = serviceScope.launch {
            delay(2000L)
            if (!isTunnelUp || userRequestedStop) return@launch
            if (!hasActiveNetwork()) return@launch
            // (1.0.5) Kill switch: blackhole first, so the handoff
            // never leaks; the new TUN replaces it.
            engageKillSwitch(lastSessionSettings)
            // Same stop/start order as the watchdog's reconnect.
            stopHevTunnel()
            stopGoBridge()
            closeTunInterfaceWhenStopped()
            startTunnel()
        }
    }

    // Offline pause (field test 1.0.0): stop the tunnel the same
    // way the watchdog teardown does (bridge -> Go -> TUN; in
    // SOCKS mode the bridge stop is a no-op and there is no TUN,
    // so only the Go-bridge stop applies), but do NOT restart it
    // and do NOT disconnect the service — it stays alive to
    // resume on the next onNetworkAvailable. Runs on
    // serviceScope, never on the callback thread: the stops
    // block up to 5s each and the callback runs on the main
    // thread. The flag is re-checked after every blocking stop:
    // a resume clears it synchronously, and the job must then
    // abort instead of tearing down the fresh tunnel. The final
    // markDisconnected() is what moves the status card (and
    // tile/widget) from "protected" to disconnected — the
    // service-local isTunnelUp flag alone does not reach the UI.
    // Its side effects are the price of that: the history
    // session closes (resume opens a new one) and a thin/stale
    // pool may trigger one background re-scan, which finds
    // nothing while offline and cannot wipe the pool (the scan
    // merge keeps existing entries).
    private fun pauseTunnelForOffline() {
        networkPauseJob?.cancel()
        networkPauseJob = serviceScope.launch {
            if (!networkPaused || userRequestedStop) return@launch
            // (1.0.5) Kill switch: hold traffic while paused, so
            // apps cannot go direct the moment a network returns
            // (before the resume has rebuilt the tunnel).
            val holdTraffic = engageKillSwitch(lastSessionSettings)
            if (!networkPaused || userRequestedStop) return@launch
            stopHevTunnel()
            if (!networkPaused || userRequestedStop) return@launch
            stopGoBridge()
            if (!networkPaused || userRequestedStop) return@launch
            closeTunInterfaceWhenStopped()
            if (!networkPaused || userRequestedStop) return@launch
            isTunnelUp = false
            if (holdTraffic) {
                // Resume (onNetworkAvailable -> startTunnel) ends
                // the hold; no backoff loop while offline.
                killSwitchHolding = true
                container.tunnelManager.markKillSwitchHolding(null)
                updateNotification(getString(R.string.kill_switch_notif_blocked))
            } else {
                container.tunnelManager.markDisconnected()
            }
            container.logStore.info(TAG, "Tunnel paused: no network; will resume when one returns")
        }
    }

    private fun hasActiveNetwork(): Boolean {
        val cm = connectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            cm.activeNetwork != null
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    // (1.0.5-beta8): narrow trigger for auto-testing servers on a
    // manual connect when the stored auto-select setting is OFF.
    // True only when (a) at least two servers have fresh (<= 7
    // days, STALE_AFTER_MS) stored RTTs with a wide spread — the
    // best under half the worst, or a spread over 500 ms — so
    // picking the fastest actually matters; or (b) the active
    // server's last test failed (lastHealthy == false), so staying
    // on it is a bad default. Stored RTTs only — no probe runs
    // here; the probe round itself (pickFastestServer, one
    // testServer per server) is what this gates, so the cost stays
    // bounded to connects where the stored data says it pays.
    private fun shouldAutoSelectFastest(servers: List<ServerEntity>, activeId: Long?): Boolean {
        val nowMs = System.currentTimeMillis()
        val freshRtts = servers.mapNotNull { server ->
            val rtt = server.lastLatencyMs
            val testedAt = server.lastTestedAtMs
            if (rtt != null && rtt > 0L && testedAt != null &&
                nowMs - testedAt < ResolverHealthStore.STALE_AFTER_MS
            ) {
                rtt
            } else {
                null
            }
        }
        if (freshRtts.size >= 2) {
            val best = freshRtts.min()
            val worst = freshRtts.max()
            if (best * 2L < worst || worst - best > 500L) return true
        }
        val active = activeId?.let { id -> servers.firstOrNull { it.id == id } }
        if (active?.lastHealthy == false) return true
        return false
    }

    // (1.0.5) Tests each server in turn (parallel probes fight over the
    // resolvers) and returns the one with the lowest round trip, or
    // null when none answered.
    private suspend fun pickFastestServer(servers: List<ServerEntity>): ServerEntity? {
        var best: ServerEntity? = null
        var bestRtt = Long.MAX_VALUE
        for (candidate in servers) {
            if (userRequestedStop) return null
            container.tunnelManager.testServer(candidate).onSuccess { (rtt, _) ->
                if (rtt < bestRtt) {
                    bestRtt = rtt
                    best = candidate
                }
            }
        }
        return best
    }

    private fun selectServer(activeId: Long?, servers: List<ServerEntity>): ServerEntity? {
        if (servers.isEmpty()) return null
        return activeId?.let { id -> servers.firstOrNull { it.id == id } } ?: servers.first()
    }

    private fun closeTunInterface() {
        synchronized(tunLock) {
            runCatching { tunInterface?.close() }
            tunInterface = null
        }
    }

    // (1.0.38, f): poll until the bridge reports stopped,
    // bounded. Closing the TUN fd while the bridge is still
    // reading/writing it risks fd reuse: Android can hand that
    // fd number to another file/socket and the bridge then
    // writes into the wrong object.
    private fun waitHevStopped(timeoutMs: Long): Boolean {
        val deadlineMs = System.currentTimeMillis() + timeoutMs
        while (HevSocks5Tunnel.isRunning()) {
            if (System.currentTimeMillis() >= deadlineMs) return false
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        return true
    }

    // Close the TUN fd only once the bridge has stopped (or
    // after a bounded grace — a disconnect must still finish
    // even if the bridge is wedged, but then the fd-reuse risk
    // is logged instead of silently accepted).
    private fun closeTunInterfaceWhenStopped(timeoutMs: Long = 2_000L) {
        if (!waitHevStopped(timeoutMs)) {
            container.logStore.warn(TAG, "Bridge still running after ${timeoutMs}ms grace; closing TUN anyway (fd-reuse risk)")
        }
        closeTunInterface()
    }

    // Stop the tunnel bridge if it is running. Must be called BEFORE
    // bridge.stop() and closeTunInterface(): the bridge owns the TUN fd and
    // talks to the Go SOCKS5 backend. A no-op when the bridge never started.
    //
    // FIX (1.0.12): the stop runs on a DEDICATED background thread
    // (hevStopExecutor), never on the caller's thread. nativeStop()
    // is a JNI call that can block indefinitely when the bridge's threads
    // are stuck on stalled streams, and withTimeout() cannot
    // interrupt a blocking JNI call — so waiting for it on the
    // caller's thread would hang the caller forever. Here this
    // function waits at most timeoutMs for the stop thread and then
    // returns REGARDLESS; the stop thread keeps stopping the bridge in the
    // background (or is abandoned when the service dies). Returns
    // true when the stop finished within the deadline.
    private fun stopHevTunnel(timeoutMs: Long = 5_000L): Boolean {
        return awaitStopFuture(submitHevStop(), timeoutMs, "Bridge")
    }

    // Submit the bridge stop to its dedicated thread without
    // waiting — the shared submit step behind stopHevTunnel()
    // and the parallel stops in disconnectAndStop().
    private fun submitHevStop(): Future<*>? {
        return try {
            hevStopExecutor.submit { runCatching { HevSocks5Tunnel.stop() } }
        } catch (_: Exception) {
            null
        }
    }

    // Wait at most timeoutMs for a stop submitted to a dedicated
    // thread, then return REGARDLESS (true = stopped in time).
    // A blocking JNI/Go call cannot be interrupted, so the
    // deadline is enforced by waiting, not by cancelling.
    private fun awaitStopFuture(future: Future<*>?, timeoutMs: Long, label: String): Boolean {
        val f = future ?: return true
        return try {
            f.get(timeoutMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            true
        } catch (_: TimeoutException) {
            container.logStore.warn(TAG, "$label stop still running after ${timeoutMs}ms; proceeding anyway")
            false
        } catch (_: Exception) {
            // ExecutionException / InterruptedException: the stop
            // failed or was interrupted; proceed regardless.
            false
        }
    }

    // Stop the Go core (SOCKS5 + tunstack + tunnel client) via
    // CoreTunnelBridge. In the sequential teardown paths it runs
    // AFTER stopHevTunnel() and BEFORE closeTunInterface();
    // disconnectAndStop() runs the two stops in parallel instead
    // (verified independent — see its comment).
    //
    // FIX (1.0.13): the stop runs on a DEDICATED background thread
    // (goStopExecutor), never on the caller's thread — same reason as
    // the bridge stop above: bridge.stop() is a blocking Go/JNI call
    // that can hang while sessions drain, and withTimeout() cannot
    // interrupt it. This function waits at most timeoutMs for the
    // stop thread and then returns REGARDLESS; the stop thread keeps
    // stopping Go in the background (or is abandoned when the
    // service dies). Returns true when the stop finished within
    // the deadline.
    private fun stopGoBridge(timeoutMs: Long = 5_000L): Boolean {
        return awaitStopFuture(submitGoStop(), timeoutMs, "Go bridge")
    }

    // Submit the Go stop to its dedicated thread without waiting
    // — the shared submit step behind stopGoBridge() and the
    // parallel stops in disconnectAndStop().
    private fun submitGoStop(): Future<*>? {
        return try {
            goStopExecutor.submit { runCatching { container.tunnelManager.bridge.stop() } }
        } catch (_: Exception) {
            null
        }
    }

    // Fire-and-forget Go stop for teardown paths that must never
    // block (onDestroy runs on the main thread): submit and return
    // at once. The stop thread finishes in the background.
    private fun stopGoBridgeAsync() {
        try {
            goStopExecutor.submit { runCatching { container.tunnelManager.bridge.stop() } }
        } catch (_: Exception) {
            // Executor shut down already; nothing to stop.
        }
    }

    // Fire-and-forget bridge stop for teardown paths that must never
    // block (onDestroy runs on the main thread): submit and return
    // at once. The stop thread finishes in the background; the TUN
    // fd is closed later by the onDestroy waiter thread, once the
    // bridge reports stopped (see onDestroy).
    private fun stopHevTunnelAsync() {
        try {
            hevStopExecutor.submit { runCatching { HevSocks5Tunnel.stop() } }
        } catch (_: Exception) {
            // Executor shut down already; nothing to stop.
        }
    }

    // (1.0.4, H6): a fresh internal SOCKS session — an OS-assigned
    // ephemeral port (never a fixed port another app can guess) and
    // a fresh random 128-bit username AND password from SecureRandom,
    // Base64url-encoded (22 chars, no padding). The fallback
    // (ServerSocket(0) failing) picks a random port in the ephemeral
    // range instead of a fixed one. Replaces findFreePort's fixed
    // 18080 scan. The port is only used between the bridge and the
    // Go core on 127.0.0.1.
    private fun newInternalSocksSession(): Triple<Int, String, String> {
        val port = runCatching {
            java.net.ServerSocket(0).use { it.localPort }
        }.getOrNull()?.takeIf { it > 0 }
            ?: (49152 + SecureRandom().nextInt(16384))
        return Triple(port, randomBase64Url(16), randomBase64Url(16))
    }

    // Random bytes, Base64url-encoded (22 chars for 16 bytes, no
    // padding) — safe in a SOCKS5 username/password (RFC 1929
    // allows 1-255 bytes each; Base64url uses only letters, digits,
    // '-' and '_').
    private fun randomBase64Url(bytes: Int): String {
        val raw = ByteArray(bytes)
        SecureRandom().nextBytes(raw)
        return Base64.encodeToString(
            raw,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, UnbarVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_ub)
            .setContentTitle(notifServerName ?: getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.disconnect), disconnectIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundWithNotification(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        lastNotificationText = statusText
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun stopForegroundCompat() {
        notifServerName = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }
}

// MTU Auto (1.0.34): resolve the MTU setting to the effective
// value used for the TUN interface, the hev bridge and the Go
// tunstack. A manual value (1280/1400/1500) is used as-is.
// Auto (0) measures the active network interface MTU and
// subtracts the tunnel encapsulation overhead (IP + UDP + DNS
// framing), so the TUN MTU fits the real path instead of
// guessing; it falls back to 1280 (the safe value) when the
// interface MTU cannot be read.
internal const val MTU_AUTO_OVERHEAD = 200
internal const val MTU_AUTO_FALLBACK = 1280
private const val READ_MTU_TAG = "ReadInterfaceMtu"

internal fun resolveMtu(context: android.content.Context, mtuSetting: Int): Int {
    if (mtuSetting != 0) return mtuSetting
    val ifaceMtu = readInterfaceMtu(context)
    val effective = if (ifaceMtu != null) ifaceMtu - MTU_AUTO_OVERHEAD else MTU_AUTO_FALLBACK
    return effective.coerceIn(1280, 1500)
}

private fun readInterfaceMtu(context: android.content.Context): Int? {
    // Preferred: the ACTIVE network's interface — its MTU from
    // LinkProperties (API 29+), else its interface name resolved
    // via NetworkInterface. The chosen interface + MTU are
    // logged so a wrong Auto value is diagnosable.
    runCatching {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork ?: return@runCatching null
        val props = cm.getLinkProperties(network) ?: return@runCatching null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mtu = props.mtu
            if (mtu > 0) {
                Log.i(READ_MTU_TAG, "Active network MTU $mtu via LinkProperties")
                return mtu
            }
        }
        val name = props.interfaceName
        if (!name.isNullOrBlank()) {
            val mtu = java.net.NetworkInterface.getByName(name)?.mtu ?: 0
            if (mtu > 0) {
                Log.i(READ_MTU_TAG, "Active network interface $name MTU $mtu")
                return mtu
            }
            Log.w(READ_MTU_TAG, "Active network interface $name reports no MTU; falling back to interface scan")
        }
    }
    // Last resort only: enumerate interfaces for the first usable
    // (up, non-loopback, non-virtual) one with a positive MTU.
    // Tunnel/dummy interfaces are skipped explicitly — with a VPN
    // up, the scan could otherwise pick the TUN itself (or a
    // dummy) and measure the tunnel instead of the real path.
    runCatching {
        val ifaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return null
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            val name = iface.name
            if (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("dummy")) continue
            if (iface.isUp && !iface.isLoopback && !iface.isVirtual) {
                val mtu = iface.mtu
                if (mtu > 0) {
                    Log.i(READ_MTU_TAG, "Fallback interface $name MTU $mtu")
                    return mtu
                }
            }
        }
    }
    Log.w(READ_MTU_TAG, "No interface MTU found; caller falls back to $MTU_AUTO_FALLBACK")
    return null
}
