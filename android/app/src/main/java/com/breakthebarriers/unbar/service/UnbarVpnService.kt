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
import com.breakthebarriers.unbar.data.upgrade.UpgradeRunner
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicLong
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

        // Lifecycle ownership (1.0.6). Every connect attempt, user
        // disconnect and service destroy takes a fresh, process-wide
        // generation. Async work (queued bridge/Go stops, teardown
        // coroutines, watchdog/network callbacks, an old service
        // instance's waiter threads) may only touch resources owned
        // by its own generation, so a fast disconnect/reconnect can
        // never have its fresh TUN/hev/Go session stopped, closed or
        // marked disconnected by the previous session's teardown.
        // Process-wide (companion), not per-instance: a recreated
        // service instance must not restart numbering at 1 while the
        // old instance's stop threads are still queued.
        private val generationCounter = AtomicLong(0L)
        @Volatile private var currentGeneration = 0L
        // Guards generation allocation + lifecycle state transitions.
        private val lifecycleLock = Any()
        // Serializes pipeline transitions (teardown of the previous
        // pipeline, then start of the next) across connect,
        // disconnect, watchdog, network-reconnect and offline-pause
        // work. Held only for the transition itself, never across
        // Fastest tests or kill-switch backoff sleeps.
        private val pipelineMutex = Mutex()
        // The hev bridge is a process-global native singleton with no
        // session handle, so ownership is tracked here: hevOwnerGeneration
        // is the generation that started it (0 = none / stopping), and
        // hevLock is held across native start AND native stop so a
        // queued stop can never interleave with a fresh start.
        private val hevLock = Any()
        private var hevOwnerGeneration = 0L // guarded by hevLock
    }

    // Clear lifecycle states. HOLDING = blackhole up, retrying with
    // backoff; PAUSED_OFFLINE = no underlying network, pipeline
    // stopped, blackhole held when the kill switch requires it.
    private enum class LifecycleState {
        IDLE, CONNECTING, CONNECTED, HOLDING, PAUSED_OFFLINE, DISCONNECTING, DESTROYED
    }

    private class SupersededException : Exception("superseded by a newer generation")
    private class PipelineBusyException(message: String) : Exception(message)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectJob: Job? = null
    private var disconnectJob: Job? = null
    @Volatile private var lifecycleState = LifecycleState.IDLE
    // Most recent onStartCommand startId, so a stale teardown can
    // stopSelf(startId) without stopping a newer connect command.
    @Volatile private var lastStartId = 0
    // Generation that owns the live pipeline resources (Go session,
    // hev, TUN) as a whole; 0 = no pipeline. The per-resource owners
    // below can differ briefly (e.g. blackhole carried over from the
    // previous generation while the next attempt connects).
    @Volatile private var pipelineOwnerGeneration = 0L
    @Volatile private var goOwnerGeneration = 0L
    @Volatile private var tunOwnerGeneration = 0L
    @Volatile private var blackholeOwnerGeneration = 0L
    // Underlying network captured by the running connect attempt, so
    // a network switch mid-connect is noticed instead of silently
    // riding the old network's MTU/resolver pool/settings.
    @Volatile private var attemptNetwork: Network? = null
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
    // never on a serviceScope coroutine thread — teardown
    // waits for it only up to a hard deadline and then proceeds
    // regardless, while the thread keeps stopping the bridge in the
    // background (or is abandoned when the service dies). Daemon so
    // it can never keep the process alive on its own.
    private val hevStopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "hev-stop").apply { isDaemon = true }
    }

    // Dedicated thread for stopping the Go core (FIX 1.0.13): the Go
    // stop (bridge.stop(owner) -> StopSocks/Stop) is a blocking call that
    // can hang while sessions drain, and withTimeout() cannot
    // interrupt a blocking Go/JNI call. The stop therefore runs on
    // THIS thread, never on a serviceScope coroutine thread or the
    // main thread — teardown waits for it only up to a
    // hard deadline and then proceeds regardless, while the thread
    // keeps stopping Go in the background (or is abandoned when the
    // service dies). Daemon so it can never keep the process alive
    // on its own. Same pattern as hevStopExecutor above.
    private val goStopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "go-stop").apply { isDaemon = true }
    }
    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null
    // Guards the tunInterface/blackholeInterface swaps (connect
    // assigns, teardown closes, the onDestroy waiter closes its own
    // captured fd) so a close can never race an assign. Lock order
    // is always lifecycleLock -> tunLock, never the reverse.
    private val tunLock = Any()
    // True when the desired state is "stopped" (user disconnect,
    // revoke, destroy). A connect attempt is current only while it
    // is the latest generation AND this is false.
    @Volatile private var userRequestedStop = false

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
    // (1.0.5) The kill switch only holds traffic once a session has
    // connected successfully at least once (user decision
    // 2026-12-02): a first connect that fails (wrong config, dead
    // server) ends with the error as before instead of blocking
    // the internet. (1.0.6) It is NOT reset by a manual reconnect
    // while a pipeline or blackhole is still up: that reset removed
    // prior protection when the reconnect then failed. It is reset
    // by a user disconnect/destroy, and by a manual connect that
    // starts from a clean idle state with nothing to protect.
    @Volatile
    private var protectionArmed = false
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
    // The selected UNDERLYING network: the non-VPN network the
    // tunnel's own traffic actually rides. Never our own TUN (or any
    // VPN), never an idle secondary network merely because it is
    // available. See recomputeUnderlyingNetwork().
    @Volatile private var underlyingNetwork: Network? = null
    private val networkLock = Any()
    // Snapshot (interface/DNS/gateway/MTU) of the selected network,
    // to notice same-network changes that stale the resolver pool,
    // per-network settings and MTU. Guarded by networkLock.
    private var underlyingLinkSnapshot: String? = null
    private var networkReconnectJob: Job? = null
    private var networkPauseJob: Job? = null
    // Offline pause (field test 1.0.0): when the last network is
    // lost the tunnel is STOPPED (not left up to fire queries
    // into the void) and resumed fresh when a network returns.
    // Written on the main thread (network callback) and read on
    // serviceScope threads (watchdog, pause job, connect job),
    // so it is volatile; the tunnel (re)start itself is still
    // serialized through startTunnel() / the pipeline mutex.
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

    private val container by lazy { (application as UnbarApplication).container }

    // (1.0.5-beta4, battery) Screen on/off. Registered for the
    // service's lifetime (dynamic: these broadcasts cannot be declared
    // in the manifest) and initialised from PowerManager.isInteractive.
    // TunnelManager slows the stats loop, latency ping and notification
    // with the screen off and forwards the state to the Go core.
    private var screenReceiver: BroadcastReceiver? = null


    // ---- Lifecycle generation helpers (1.0.6) ----

    // Allocate the next generation. Caller must hold lifecycleLock
    // and set userRequestedStop/lifecycleState in the same critical
    // section, so no async work can observe a half-made transition.
    private fun nextGenerationLocked(): Long {
        val generation = generationCounter.incrementAndGet()
        currentGeneration = generation
        return generation
    }

    // True while [generation] is the latest connect attempt and the
    // desired state is still "running". Every connect/watchdog/
    // network action re-checks this after any blocking call.
    private fun isCurrent(generation: Long): Boolean =
        generation != 0L && generation == currentGeneration && !userRequestedStop

    // True while [generation] is the latest lifecycle transition of
    // any kind (including disconnect/destroy). Teardown completion
    // (markDisconnected, stopForeground, stopSelf) is gated on this
    // so an old teardown cannot clobber a fresh session.
    private fun isLatest(generation: Long): Boolean =
        generation != 0L && generation == currentGeneration

    // Move to [state] only if [generation] is still the latest
    // transition. Returns false when superseded (caller must not
    // publish UI/notification state for its generation either).
    private fun setLifecycleState(generation: Long, state: LifecycleState): Boolean =
        synchronized(lifecycleLock) {
            if (generation != currentGeneration) return@synchronized false
            lifecycleState = state
            true
        }

    private fun hasBlackhole(): Boolean = synchronized(tunLock) { blackholeInterface != null }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        connectivityManager = getSystemService(ConnectivityManager::class.java)
        // Seed the underlying-network selection synchronously so the
        // first connect already uses the right network for MTU,
        // resolver pool, per-network settings and network DNS,
        // instead of waiting for the first callback.
        recomputeUnderlyingNetwork(trigger = null, lost = null, initial = true)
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
                disconnectAndStop(startId)
                return START_NOT_STICKY
            }
            ACTION_CONNECT, null, SERVICE_INTERFACE -> {
                // SERVICE_INTERFACE is sent by Android Always-On VPN;
                // a null intent is a sticky restart. Neither may
                // restart a session that is already connecting, up,
                // holding or paused — that would ride/tear down the
                // live pipeline for no reason. An explicit user
                // ACTION_CONNECT always starts a fresh generation
                // (its pipeline phase tears the old pipeline down
                // first, under the pipeline mutex).
                val systemRestart = intent?.action != ACTION_CONNECT
                synchronized(lifecycleLock) {
                    lastStartId = startId
                    if (systemRestart && !userRequestedStop &&
                        lifecycleState != LifecycleState.IDLE &&
                        lifecycleState != LifecycleState.DISCONNECTING &&
                        lifecycleState != LifecycleState.DESTROYED
                    ) {
                        return START_STICKY
                    }
                    userRequestedStop = false
                    // (1.0.5) A manual connect is the user's choice:
                    // drop any failover state and start from their
                    // server.
                    sessionServerId = null
                    failover.reset(-1L)
                    // (1.0.5) A fresh connect starts the kill-switch
                    // backoff from its first step again.
                    killSwitchRetries = 0
                    // (1.0.6) Fail-closed: only a connect from a
                    // clean idle state (no pipeline, no blackhole)
                    // resets kill-switch arming. A reconnect while
                    // connected/holding/paused keeps prior
                    // protection if this attempt then fails. A user
                    // disconnect already disarmed it synchronously.
                    if (pipelineOwnerGeneration == 0L && !hasBlackhole()) {
                        protectionArmed = false
                    }
                    // A user-initiated connect supersedes any offline
                    // pause (e.g. Connect tapped while paused).
                    networkPaused = false
                }
                startForegroundWithNotification(getString(R.string.status_connecting))
                startTunnel(pickFastest = true)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        container.logStore.warn(TAG, "VPN permission revoked by system or user")
        disconnectAndStop(lastStartId)
        super.onRevoke()
    }

    override fun onDestroy() {
        // New generation first: every async path of the old session
        // (connect job, watchdog, queued stops, waiter threads)
        // becomes stale at once and may only finish tearing down
        // resources it owns.
        val generation: Long
        val tunOwner: Long
        val goOwner: Long
        val capturedTun: ParcelFileDescriptor?
        val capturedBlackhole: ParcelFileDescriptor?
        synchronized(lifecycleLock) {
            generation = nextGenerationLocked()
            userRequestedStop = true
            lifecycleState = LifecycleState.DESTROYED
            networkPaused = false
            killSwitchHolding = false
            killSwitchWaiting = false
            protectionArmed = false
            tunOwner = tunOwnerGeneration
            goOwner = goOwnerGeneration
            synchronized(tunLock) {
                capturedTun = tunInterface
                tunInterface = null
                tunOwnerGeneration = 0L
                capturedBlackhole = blackholeInterface
                blackholeInterface = null
                blackholeOwnerGeneration = 0L
            }
            if (pipelineOwnerGeneration == tunOwner || pipelineOwnerGeneration == goOwner) {
                pipelineOwnerGeneration = 0L
            }
            goOwnerGeneration = 0L
        }
        watchdogJob?.cancel()
        connectJob?.cancel()
        disconnectJob?.cancel()
        notificationJob?.cancel()
        networkReconnectJob?.cancel()
        networkPauseJob?.cancel()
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
        // Stop the bridge FIRST (it owns the TUN fd in VPN mode), then
        // the Go core, then close the captured TUN fd — never the
        // reverse. (1.0.12/1.0.13) Fire-and-forget: onDestroy runs on
        // the main thread, so it must never wait on either stop.
        // (1.0.6) Both stops are owner-tagged: if a fresh session has
        // already started its own hev/Go (new service instance, same
        // process), these queued stops are no-ops for it.
        // (1.0.38, f): the TUN fd is NOT closed here. Closing it while
        // the bridge is still reading/writing it risks fd reuse. A
        // daemon waiter closes the CAPTURED fd (never whatever
        // tunInterface points at later) once the bridge reports
        // stopped, or after a bounded 5s grace.
        val hevFuture = submitHevStop(tunOwner)
        submitGoStop(goOwner)
        if (capturedTun != null) {
            Thread({
                awaitStopFuture(hevFuture, 5_000L, "Bridge")
                if (hevStillRunningFor(tunOwner)) {
                    container.logStore.warn(TAG, "Bridge still running after 5000ms grace; closing TUN anyway (fd-reuse risk)")
                }
                runCatching { capturedTun.close() }
            }, "tun-close-wait").apply { isDaemon = true }.start()
        }
        // (1.0.5) Kill switch: the service is going away, so its
        // blackhole goes with it (no bridge ever uses its fd). Only
        // the captured fd is closed; a fresh session's blackhole is
        // a different fd and is never touched here.
        runCatching { capturedBlackhole?.close() }
        runCatching { setUnderlyingNetworks(null) }
        // Only publish "disconnected" if no newer session has taken
        // over in the meantime.
        if (isLatest(generation)) {
            container.tunnelManager.markDisconnected()
        }
        serviceScope.cancel()
        hevStopExecutor.shutdown()
        goStopExecutor.shutdown()
        super.onDestroy()
    }

    private data class TeardownResult(val complete: Boolean, val holding: Boolean)

    // (1.0.6) Start one connect attempt as a new generation.
    // Returns the generation, or 0 when the desired state is
    // "stopped" (a stale watchdog/network trigger after a user
    // disconnect must never resurrect the tunnel).
    //
    // Single-flight: the previous connect/reconnect/pause jobs are
    // cancelled, but cancellation alone is not ownership — a job
    // blocked in a Go/JNI call keeps running. Ownership comes from
    // the generation checks after every blocking call plus the
    // pipeline mutex around the teardown/start transition, so a
    // superseded attempt can only ever tear down its own resources.
    // The disconnect job is deliberately NOT cancelled here: if a
    // reconnect races a disconnect teardown, both serialize on the
    // pipeline mutex and each only touches its own generation.
    private fun startTunnel(attempt: Int = 0, switchToServerId: Long? = null, pickFastest: Boolean = false): Long {
        var generation = 0L
        synchronized(lifecycleLock) {
            if (userRequestedStop) return 0L
            generation = nextGenerationLocked()
            container.tunnelManager.beginAutoMtuGeneration(generation)
            lifecycleState = LifecycleState.CONNECTING
            killSwitchWaiting = false
            if (switchToServerId != null) sessionServerId = switchToServerId
            val prevConnect = connectJob
            val prevReconnect = networkReconnectJob
            val prevPause = networkPauseJob
            prevConnect?.cancel()
            prevReconnect?.cancel()
            prevPause?.cancel()
            networkReconnectJob = null
            networkPauseJob = null
            connectJob = serviceScope.launch {
                runConnectAttempt(generation, attempt, switchToServerId, pickFastest, prevConnect, prevReconnect, prevPause)
            }
        }
        return generation
    }

    private suspend fun runConnectAttempt(
        generation: Long,
        attempt: Int,
        switchToServerId: Long?,
        pickFastest: Boolean,
        prevConnect: Job?,
        prevReconnect: Job?,
        prevPause: Job?
    ) {
        // Join cancelled predecessors, bounded: a job blocked in a
        // Go/JNI call cannot be interrupted and must never be waited
        // on forever. The pipeline mutex below is the real
        // serialization for the resource transition.
        withTimeoutOrNull(3_000L) { prevConnect?.join() }
        withTimeoutOrNull(1_000L) { prevReconnect?.join() }
        withTimeoutOrNull(1_000L) { prevPause?.join() }
        if (!isCurrent(generation)) return
        // Offline pause: a stale start (a watchdog / network
        // reconnect queued when the network died) must not start a
        // tunnel into a dead network. The resume path clears the
        // flag before calling startTunnel, so a live resume is
        // unaffected.
        if (networkPaused) {
            setLifecycleState(generation, LifecycleState.PAUSED_OFFLINE)
            return
        }
        // (next) A connect right after an update (tile, widget,
        // Always-on) must not run on pre-migration settings or the old
        // resolver pools: wait for this start's upgrade run (bounded).
        UpgradeRunner.awaitDone()
        if (!isCurrent(generation)) return
        val loadedSettings = container.settingsRepository.current()
        if (!isCurrent(generation)) return
        val servers = container.dao.getAllServers()
        // (1.0.5) A failover switch names its server; reconnects stay
        // on the session's server; otherwise the user's own.
        val sessionServer = sessionServerId?.let { id -> servers.firstOrNull { it.id == id } }
        if (sessionServerId != null && sessionServer == null) sessionServerId = null // deleted meanwhile
        // (1.0.5) "Fastest" on the Servers screen: a manual connect
        // first tests the saved servers and makes the fastest the
        // user's server. Never on reconnects or failover switches.
        // OFF means off: stored RTTs or an unhealthy active server
        // must never override the user's selected server. Fastest
        // runs OUTSIDE the pipeline mutex: the old tunnel (if any)
        // stays up and protected while it tests.
        var activeId = loadedSettings.activeServerId
        if (pickFastest && sessionServer == null && loadedSettings.autoSelectOnConnect && servers.size > 1) {
            selectServer(activeId, servers)?.let {
                if (isCurrent(generation)) {
                    container.tunnelManager.markConnecting(loadedSettings.connectionMode, it)
                }
            }
            val fastest = pickFastestServer(generation, servers)
            if (!isCurrent(generation)) return
            // Respect turning Fastest off while its tests run.
            if (fastest != null && container.settingsRepository.current().autoSelectOnConnect) {
                activeId = fastest.id
                container.logStore.info(TAG, "Connect: fastest server is ${fastest.name}")
            }
        }
        val server = sessionServer ?: selectServer(activeId, servers)
        if (server == null) {
            handleNoServer(generation, loadedSettings)
            return
        }
        if (!isCurrent(generation)) return
        if (sessionServer == null) {
            // The user's own server: record it (it may have been the
            // fallback first server) and tell the policy.
            container.settingsRepository.setActiveServerId(server.id)
            failover.setPreferred(server.id)
        }
        container.tunnelManager.markConnecting(loadedSettings.connectionMode, server)
        container.logStore.info(
            TAG,
            "Connecting in ${loadedSettings.connectionMode.name} mode to ${server.name} (${server.zone})"
        )

        var connected = false
        var failure: Throwable? = null
        var holdTraffic = false
        // Pipeline transition: serialized against every other
        // teardown/start. Retry/failover/hold decisions (and their
        // sleeps) happen after the mutex is released below.
        pipelineMutex.withLock {
            if (!isCurrent(generation)) return@withLock
            if (networkPaused) {
                setLifecycleState(generation, LifecycleState.PAUSED_OFFLINE)
                return@withLock
            }
            watchdogJob?.cancel()
            notificationJob?.cancel()
            watchdogJob = null
            notificationJob = null
            // Capture the underlying network for THIS attempt (MTU,
            // resolver pool, per-network settings, network DNS all
            // follow it). Recompute without firing change actions:
            // this attempt is already starting on the freshest
            // selection; a later switch is handled by the network
            // callback / the post-connect check below.
            val network = recomputeUnderlyingNetwork(trigger = null, lost = null, notify = false)
            if (network != attemptNetwork) {
                failover.onNetworkChanged(System.currentTimeMillis())
            }
            attemptNetwork = network
            // MTU Auto: mirror the selected underlying interface MTU
            // clamped to [1280, 1500]; manual values pass through.
            val effectiveMtu = resolveMtu(applicationContext, loadedSettings.mtu, network)
            if (loadedSettings.mtu == 0) {
                container.tunnelManager.setMeasuredAutoMtu(effectiveMtu)
                container.logStore.info(TAG, "MTU Auto resolved to $effectiveMtu")
            }
            val settings = loadedSettings.copy(mtu = effectiveMtu)
            lastSessionSettings = settings
            // (1.0.5-beta5, H6) A switch ends the old server's
            // history row here — before the new tunnel starts — so
            // the new server's bytes are never attributed to the old
            // one. Same-server reconnects keep the row open.
            if (switchToServerId != null) {
                container.tunnelManager.closeCurrentSession()
            }
            var claimedPipeline = false
            try {
                // (1.0.6) Never ride the previous session: tear its
                // pipeline down first (blackhole first when the kill
                // switch requires it). If it cannot be fully stopped
                // (wedged hev/Go), abort this attempt fail-closed
                // instead of starting on top of it.
                val previousOwner = pipelineOwnerGeneration
                if (previousOwner != generation) {
                    val teardown = teardownPipeline(
                        owner = previousOwner,
                        engageGeneration = generation,
                        settings = settings
                    )
                    holdTraffic = teardown.holding
                    if (!teardown.complete) {
                        throw PipelineBusyException(
                            "Previous tunnel is still stopping; not starting on top of it"
                        )
                    }
                }
                if (!isCurrent(generation)) throw SupersededException()
                val bridge = container.tunnelManager.bridge
                // Claim a Go session for this generation BEFORE the
                // pre-start setters, so they apply to this
                // generation's tunnel object and a queued stop for
                // an older generation can never stop it.
                bridge.beginSession(generation)
                goOwnerGeneration = generation
                pipelineOwnerGeneration = generation
                claimedPipeline = true
                // (1.0.3): per-network resolver memory — load this
                // network's own pool (else the global pool) before
                // the lists below are built from it.
                refreshNetworkResolverPool(network)
                if (!isCurrent(generation)) throw SupersededException()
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
                // (IPv4 and IPv6) used to join every session as extra
                // resolvers. Since Network mode they are used ONLY in
                // Network mode: there they are the whole explicit list
                // (resolveListForSettings, discovery off; the core drops
                // IPv6 ones when the phone has no IPv6 route), so they
                // are not also handed in as session-only resolvers —
                // that would keep them out of Network mode's own
                // per-network pool. Built-in / Custom / Import get none.
                // (1.0.6) Only the selected underlying network is read.
                bridge.setNetworkResolvers(emptyList(), emptyList())
                if (settings.discoveryMode == com.breakthebarriers.unbar.model.DiscoveryMode.NETWORK) {
                    val networkDns = network?.let { container.tunnelManager.networkDnsServers(it) }
                        ?: emptyList()
                    if (networkDns.isEmpty() || resolvers.isEmpty()) {
                        // Never let the core substitute the bundled list
                        // for an empty explicit list.
                        container.logStore.warn(TAG, "Network DNS mode: no network DNS available")
                        throw IllegalStateException("No network DNS available (Network mode)")
                    }
                    container.logStore.info(
                        TAG,
                        "Network DNS mode: ${networkDns.size} resolvers (${networkDns.count { it.startsWith("[") }} IPv6)"
                    )
                }

                // (1.0.4, H7): the Go core follows the Diagnostic
                // logs setting — off means no dial destinations in
                // Stats() (see Tunnel.SetDiagnosticLogging).
                bridge.setDiagnosticLogging(settings.diagnosticLogsEnabled)
                if (!isCurrent(generation)) throw SupersededException()
                // 1. Start the tunnel core (owner-tagged: false when
                // this generation no longer owns the Go session).
                if (!bridge.start(
                        owner = generation,
                        zone = server.zone,
                        serverKeyB64 = server.publicKeyB64,
                        resolvers = resolvers,
                        discoveryEnabled = discoveryEnabled,
                        country = settings.discoveryCountry,
                        tcpMode = effTcpMode
                    )
                ) throw SupersededException()
                // Hand the whole pool to the Go core so its
                // background 30s loop rotates over it from the first
                // tick (never the full 2,307). In Custom mode the
                // list is the user's own resolvers; in Built-in mode
                // with no memory the list is empty and the loop has
                // nothing to probe until a Test scan supplies one.
                container.tunnelManager.handProbeList(container.tunnelManager.probeListForSettings(settings))
                // (next) Custom / Import: this session's resolvers are saved
                // only into the pool of the list it connected with.
                container.tunnelManager.pinSessionPool(settings)
                // 2. Apply geo bypass & custom bypass domains before attaching TUN (Routing step 2)
                bridge.setGeoBypass(settings.iranGeoBypass)
                bridge.setBypassDomains(settings.customBypassList)
                bridge.setBandwidthLimit(settings.uploadLimitBps, settings.downloadLimitBps)
                if (!isCurrent(generation)) throw SupersededException()

                // 3. Configure mode-specific transport (Routing step 1 & 3)
                if (settings.connectionMode == ConnectionMode.VPN) {
                    // Establish + assign under lifecycleLock with the
                    // generation check inside: a stale attempt can
                    // never replace a fresh session's interface.
                    val pfd = establishTunOwned(generation, settings)
                        ?: throw IllegalStateException("VpnService.Builder.establish() returned null — check VPN permission")
                    // (1.0.5) Settings shows the size Auto picked.
                    container.tunnelManager.setAutoMtu(
                        if (loadedSettings.mtu == 0) settings.mtu else 0,
                        generation
                    )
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
                    if (!bridge.startSocks(generation, hevPort, hevUser, hevPass)) {
                        throw SupersededException()
                    }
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
                        runCatching { bridge.stopSocks(generation) }
                        throw IllegalStateException("Internal SOCKS5 proxy is not accepting on 127.0.0.1:$hevPort")
                    }
                    if (!isCurrent(generation)) throw SupersededException()
                    val hevResult = startHevOwned(
                        generation = generation,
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
                        runCatching { bridge.stopSocks(generation) }
                        throw hevResult.exceptionOrNull()
                            ?: RuntimeException("Tunnel bridge failed to start")
                    }
                    container.logStore.info(TAG, "Tunnel bridge started (SOCKS5 127.0.0.1:$hevPort, TUN fd=${pfd.fd})")
                } else {
                    val socksPass = container.settingsRepository.getSocksPassword()
                    if (!bridge.startSocks(generation, settings.socksPort, settings.socksUsername, socksPass)) {
                        throw SupersededException()
                    }
                    // (1.0.38, g): same fail-fast probe as VPN
                    // mode — a listener that never accepts must
                    // fail the connect now, not 20s later.
                    if (!bridge.verifySocksListening(settings.socksPort)) {
                        runCatching { bridge.stopSocks(generation) }
                        throw IllegalStateException("Local SOCKS5 proxy is not accepting on 127.0.0.1:${settings.socksPort}")
                    }
                    container.logStore.info(TAG, "Local SOCKS5 proxy listening on 127.0.0.1:${settings.socksPort}")
                }
                if (!isCurrent(generation)) throw SupersededException()

                // Resolve server IP for Model B status card — from
                // the Go core only (it resolves the zone through the
                // tunnel). No system-DNS fallback: a direct lookup
                // would leave the tunnel and leak the server zone.
                // Blank until Go resolves it; the stats loop fills
                // it in and the card shows just the name meanwhile.
                val stats = bridge.stats()
                val serverIp = stats.serverIp
                if (!isCurrent(generation)) throw SupersededException()

                container.tunnelManager.markConnected(settings.connectionMode, server, serverIp)
                protectionArmed = true
                // (1.0.5) Kill switch: the real tunnel is up (in VPN
                // mode its TUN already replaced any blackhole), so
                // the hold ends and the blackhole fd is released.
                killSwitchHolding = false
                killSwitchRetries = 0
                closeBlackholeUpTo(generation)
                setLifecycleState(generation, LifecycleState.CONNECTED)
                publishSystemVpnProtection()
                failover.onConnected(server.id, System.currentTimeMillis())
                // (1.0.5, F1) Notification shows the display-state
                // label (here: "Authenticating…" — the tunnel is up
                // but the server has not answered yet), never the
                // server IP (privacy). The IP stays on the Home
                // status card via markConnected.
                notifServerName = server.name.ifBlank { null }
                updateNotification(
                    getString(container.tunnelManager.displayStatus.value.stringRes()),
                    generation
                )
                container.logStore.info(TAG, if (serverIp.isBlank()) "Connected to ${server.zone}" else "Connected to ${server.zone} ($serverIp)")

                startNotificationUpdates(generation, settings)
                startWatchdog(generation, settings, server)
                connected = true
            } catch (e: SupersededException) {
                // Superseded by a newer connect or a user disconnect.
                // Tear down only what THIS generation claimed; the
                // previous pipeline (not yet claimed) is the fresh
                // attempt's / disconnect's to tear down. If a fresh
                // connect superseded us (desired state still running)
                // and our TUN had replaced the blackhole, re-engage
                // the blackhole for the fresh generation before
                // closing our TUN, so the handoff never leaks. A
                // user disconnect (desired stopped) never re-engages.
                if (claimedPipeline) {
                    val engageFor = if (!userRequestedStop) currentGeneration else null
                    // NonCancellable: a cancelled job's suspend calls
                    // would otherwise throw before its own pipeline
                    // is torn down.
                    withContext(NonCancellable) {
                        teardownPipeline(owner = generation, engageGeneration = engageFor, settings = settings)
                    }
                }
            } catch (e: PipelineBusyException) {
                // Previous pipeline could not be fully stopped (or
                // its TUN is being kept as the fail-closed blocker
                // because the blackhole could not be built). Do not
                // start on top of it; retry/hold below. If this
                // attempt had already claimed the pipeline (hev
                // reported busy after our TUN/Go started), tear that
                // claim down first, blackhole first.
                if (claimedPipeline) {
                    val teardown = withContext(NonCancellable) {
                        teardownPipeline(
                            owner = generation,
                            engageGeneration = if (!userRequestedStop) currentGeneration else null,
                            settings = settings
                        )
                    }
                    holdTraffic = teardown.holding
                }
                if (isCurrent(generation)) failure = e
                holdTraffic = holdTraffic || hasBlackhole() || hasTunInterface()
            } catch (e: Throwable) {
                // Cancellation of a superseded attempt is not a
                // connection failure and must not publish an error,
                // retry, or stop the service.
                val superseded = !isCurrent(generation)
                val teardown = withContext(NonCancellable) {
                    teardownPipeline(
                        owner = if (claimedPipeline) generation else pipelineOwnerGeneration,
                        engageGeneration = if (superseded) {
                            if (!userRequestedStop) currentGeneration else null
                        } else {
                            generation
                        },
                        settings = settings
                    )
                }
                holdTraffic = teardown.holding
                if (!superseded) failure = e
            }
        }

        if (connected) {
            // The underlying network switched while connecting: this
            // session's MTU/resolver pool/per-network settings belong
            // to the old network. Reconnect on the new one (or pause
            // if it vanished) instead of riding the stale session.
            val selected = underlyingNetwork
            if (isCurrent(generation) && selected != attemptNetwork) {
                if (selected == null) {
                    networkPaused = true
                    pauseTunnelForOffline(generation)
                } else {
                    scheduleNetworkReconnect(selected)
                }
            }
            return
        }
        val error = failure ?: return // superseded: nothing to publish
        if (!isCurrent(generation)) return
        container.logStore.error(TAG, "Connection failed: ${error.message ?: error.javaClass.simpleName}")
        // (1.0.38, c): retry once with backoff instead of failing
        // immediately — a transient failure (e.g. the SOCKS port
        // race above, or a slow first start) should not drop the
        // user to an error card at once. Only the first attempt
        // retries; the retry's own failure goes straight to the
        // error path below. The blackhole (when held) stays up
        // across the sleep; the pipeline mutex is not held.
        if (attempt == 0) {
            container.logStore.warn(TAG, "Retrying connect once in 3s")
            delay(3_000L)
            if (isCurrent(generation)) {
                startTunnel(attempt = 1)
            }
            return
        }
        // (1.0.5) The retry failed too: with failover on, try the
        // next saved server before giving up. Each server is tried
        // at most once per chain, so this ends.
        if (container.settingsRepository.current().autoFailover && servers.size > 1) {
            if (!isCurrent(generation)) return
            failover.onConnectFailed(server.id, System.currentTimeMillis())
            val next = pickFailoverServer(servers)
            if (next != null) {
                container.logStore.warn(TAG, "Connect to ${server.name} failed; switching to ${next.name}")
                startTunnel(attempt = 0, switchToServerId = next.id)
                return
            }
            container.logStore.warn(TAG, "Connect to ${server.name} failed; no other server left to try")
        }
        // (1.0.5) Kill switch: keep the blackhole and the foreground
        // service, and retry with backoff.
        if (holdTraffic && isCurrent(generation)) {
            holdTrafficAndRetry(generation, error.message ?: error.javaClass.simpleName)
            return
        }
        // Publish the final error atomically with the generation
        // check, so a disconnect that raced the failure handling
        // cannot have its disconnected state overwritten.
        synchronized(lifecycleLock) {
            if (!isCurrent(generation)) return
            container.tunnelManager.markError(error.message ?: "Connection failed")
            killSwitchHolding = false
            closeBlackholeUpTo(generation)
            lifecycleState = LifecycleState.IDLE
            stopForegroundCompat()
            stopSelf(lastStartId)
        }
    }

    // No server configured. (1.0.6) Fail-closed when prior
    // protection exists: if the kill switch is armed and the
    // blackhole is (or can be) up, keep it and the foreground
    // service instead of dropping protection because the server
    // list became empty; the user can add a server and connect, or
    // disconnect to release it. A first-ever connect with no server
    // keeps the old behaviour (error card, service stops).
    private suspend fun handleNoServer(generation: Long, settings: AppSettings) {
        val msg = getString(R.string.no_server_configured)
        pipelineMutex.withLock {
            if (!isCurrent(generation)) return@withLock
            watchdogJob?.cancel()
            notificationJob?.cancel()
            watchdogJob = null
            notificationJob = null
            val teardown = teardownPipeline(
                owner = pipelineOwnerGeneration,
                engageGeneration = generation,
                settings = settings
            )
            if (!isCurrent(generation)) return@withLock
            container.logStore.error(TAG, msg)
            if (teardown.holding) {
                killSwitchHolding = true
                killSwitchWaiting = false
                setLifecycleState(generation, LifecycleState.HOLDING)
                container.tunnelManager.markKillSwitchHolding(msg)
                updateNotification(getString(R.string.kill_switch_notif_blocked), generation)
                return@withLock
            }
            container.tunnelManager.markError(msg)
            killSwitchHolding = false
            closeBlackholeUpTo(generation)
            if (setLifecycleState(generation, LifecycleState.IDLE)) {
                stopForegroundCompat()
                stopSelf(lastStartId)
            }
        }
    }

    // Tear down the pipeline owned by [owner] — and only that
    // generation's resources. Caller must hold pipelineMutex.
    // Idempotent: a second call for the same owner finds nothing
    // owned and completes at once (a wedged stop is re-awaited via
    // the single-thread stop executors, which queue behind it).
    //
    // Fail-closed order: when [engageGeneration] is non-null and the
    // kill switch requires protection, the blackhole is established
    // BEFORE hev/Go/TUN are touched. If it cannot be built while a
    // TUN is still up, teardown aborts and keeps the TUN as the
    // blocker (complete=false) rather than leaking.
    private suspend fun teardownPipeline(
        owner: Long,
        engageGeneration: Long?,
        settings: AppSettings?,
        staleBeforeGeneration: Long? = null
    ): TeardownResult {
        // Every resource owned by a generation older than this
        // bound is stale and must be stopped before teardown can
        // complete; resources at or after it belong to a fresher
        // session and are never touched. The bound matters when
        // [owner] is 0 (clean start / service restart): the old
        // completion test `tunOwnerGeneration != owner` compared
        // 0 != 0 and reported a clean pipeline as "still stopping"
        // forever, so every VPN and SOCKS connect aborted. It also
        // covers orphans whose owner differs from [owner] (a wedged
        // hev/Go from an earlier generation, or state left behind
        // by a destroyed service instance in the same process).
        val bound = PipelineTeardown.bound(owner, engageGeneration, staleBeforeGeneration)
        var holding = false
        if (engageGeneration != null) {
            val required = killSwitchRequired(settings)
            holding = engageKillSwitch(engageGeneration, settings)
            val staleTunUp = hasTunInterface() &&
                (tunOwnerGeneration == 0L || tunOwnerGeneration < bound)
            if (required && !holding && staleTunUp) {
                container.logStore.warn(
                    TAG,
                    "Kill switch: blackhole could not be established; keeping the existing TUN up instead of leaking"
                )
                return TeardownResult(complete = false, holding = false)
            }
        }
        val tunTarget = tunOwnerGeneration.takeIf { PipelineTeardown.isStale(it, bound) }
        val hevOwner = synchronized(hevLock) { hevOwnerGeneration }
        val hevTarget = hevOwner.takeIf { PipelineTeardown.isStale(it, bound) }
        // An unowned but still-running bridge is a stale stop that
        // never finished (its owner flag is cleared before the
        // native stop runs). It must be stopped again, not ridden
        // over; submitHevStop re-checks ownership under hevLock at
        // execution time, so a fresh session's bridge is safe.
        val hevUnownedRunning = hevOwner == 0L && HevSocks5Tunnel.isRunning()
        val goTargets = buildSet {
            goOwnerGeneration.takeIf { PipelineTeardown.isStale(it, bound) }?.let(::add)
            addAll(container.tunnelManager.bridge.staleOwnersBefore(bound))
        }
        // (1.0.38, k): the stops run in parallel on their dedicated
        // threads within one shared 5s budget. Safe: Go Stop()
        // closes only its own SOCKS listener/client — its TUN
        // handle is nil on Android — and never touches the Android
        // TUN fd the bridge owns.
        val hevFuture = when {
            hevTarget != null -> submitHevStop(hevTarget)
            hevUnownedRunning -> submitHevStop(0L, forceUnownedRunning = true)
            else -> null
        }
        val goFutures = goTargets.map { submitGoStop(it) }
        val deadlineMs = System.currentTimeMillis() + 5_000L
        val hevStoppedInTime = awaitStopFuture(
            hevFuture, (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L), "Bridge"
        )
        var goStoppedInTime = true
        for (future in goFutures) {
            if (!awaitStopFuture(
                    future, (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L), "Go bridge"
                )
            ) {
                goStoppedInTime = false
            }
        }
        // A stale hev owner flag with the bridge already stopped is
        // just a leftover marker; clear it so it cannot block the
        // next start. A stale owner with the bridge still running
        // (or an unowned running bridge) is genuinely wedged.
        synchronized(hevLock) {
            if (PipelineTeardown.isStale(hevOwnerGeneration, bound) && !HevSocks5Tunnel.isRunning()) {
                hevOwnerGeneration = 0L
            }
        }
        val hevStopped = hevStoppedInTime && !staleHevRunning(bound)
        // The TUN fd is closed only once the bridge that owns it has
        // actually stopped (fd-reuse risk otherwise); a wedged
        // bridge keeps its TUN and teardown reports incomplete so
        // the next attempt retries instead of starting on top.
        if (hevStopped) {
            tunTarget?.let { closeTunOwned(it) }
        } else if (tunTarget != null) {
            container.logStore.warn(TAG, "Bridge still running; keeping its TUN fd open (fd-reuse risk)")
        }
        val goStopped = goStoppedInTime &&
            container.tunnelManager.bridge.staleOwnersBefore(bound).isEmpty()
        if (goStopped && PipelineTeardown.isStale(goOwnerGeneration, bound)) {
            goOwnerGeneration = 0L
        }
        val complete = PipelineTeardown.isComplete(
            hevStopped, goStopped, tunOwnerGeneration, bound
        )
        if (complete && PipelineTeardown.isStale(pipelineOwnerGeneration, bound)) {
            pipelineOwnerGeneration = 0L
        }
        return TeardownResult(complete = complete, holding = holding || hasBlackhole())
    }

    // True while a bridge owned by a generation older than [bound]
    // (or an unowned bridge left running by a stale stop) may
    // still be running. A bridge owned at or after [bound] is a
    // fresh session's; the stale instance is gone (singleton).
    private fun staleHevRunning(bound: Long): Boolean = synchronized(hevLock) {
        when {
            hevOwnerGeneration >= bound && hevOwnerGeneration != 0L -> false
            PipelineTeardown.isStale(hevOwnerGeneration, bound) -> HevSocks5Tunnel.isRunning()
            else -> HevSocks5Tunnel.isRunning()
        }
    }

    // True when the kill switch must hold traffic for a teardown of
    // a session with [settings]: armed by a prior successful
    // connect, VPN mode, and the live setting on (read live so the
    // switch applies without a reconnect).
    private suspend fun killSwitchRequired(settings: AppSettings?): Boolean {
        if (!protectionArmed) return false
        val session = settings ?: lastSessionSettings ?: return false
        if (session.connectionMode != ConnectionMode.VPN) return false
        val live = runCatching { container.settingsRepository.current() }.getOrNull() ?: return false
        return live.killSwitch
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
    // (1.0.6) Generation-owned and serialized on the pipeline
    // mutex like every other transition. Returns false when the
    // teardown was aborted fail-closed (blackhole could not be
    // built and the old TUN is being kept as the blocker) or the
    // watchdog generation was superseded; the watchdog then keeps
    // running and re-evaluates on its next tick instead of dying.
    private suspend fun switchServer(
        generation: Long,
        from: ServerEntity,
        to: ServerEntity,
        silentMs: Long
    ): Boolean {
        if (!isCurrent(generation)) return false
        container.logStore.warn(
            TAG,
            "Server ${from.name} silent for ${silentMs / 1000}s; switching to ${to.name}"
        )
        var started = false
        pipelineMutex.withLock {
            if (!isCurrent(generation)) return@withLock
            // Kill switch: blackhole first, so the switch never leaks.
            val teardown = teardownPipeline(
                owner = generation,
                engageGeneration = generation,
                settings = lastSessionSettings
            )
            if (!teardown.complete) {
                container.logStore.warn(TAG, "Server switch deferred: previous pipeline not fully stopped")
                return@withLock
            }
            if (!isCurrent(generation)) return@withLock
            notifServerName = to.name.ifBlank { null }
            lastFailoverNoticeAtMs = System.currentTimeMillis()
            updateNotification(getString(R.string.failover_switched, to.name), generation)
            started = startTunnel(switchToServerId = to.id) != 0L
        }
        return started
    }

    // Reconnect the same server after a watchdog verdict. Same
    // ownership/serialization contract as switchServer.
    private suspend fun reconnectSameServer(generation: Long, settings: AppSettings): Boolean {
        var started = false
        pipelineMutex.withLock {
            if (!isCurrent(generation)) return@withLock
            val teardown = teardownPipeline(
                owner = generation,
                engageGeneration = generation,
                settings = settings
            )
            if (!teardown.complete) {
                container.logStore.warn(TAG, "Reconnect deferred: previous pipeline not fully stopped")
                return@withLock
            }
            if (!isCurrent(generation)) return@withLock
            started = startTunnel() != 0L
        }
        return started
    }

    /**
     * Builds the Android TUN interface following the strict routing order:
     * 1. Per-app routing (and always excluding Unbar itself so outbound DNS does not loop into TUN)
     * 2. Iran geo bypass + custom bypass (handled inside core before tunneling)
     * 3. Tunnel
     */
    // Establish the TUN and claim it for [generation] atomically
    // with the generation check, under lifecycleLock. Android's
    // establish() replaces whatever VPN interface is current, so a
    // stale attempt must never reach it: either the establish
    // happens before a disconnect/reconnect bumps the generation
    // (and that transition then tears this TUN down), or the check
    // fails and nothing is established.
    private fun establishTunOwned(generation: Long, settings: AppSettings): ParcelFileDescriptor? {
        var oldTun: ParcelFileDescriptor? = null
        val pfd = synchronized(lifecycleLock) {
            if (!isCurrent(generation)) return null
            val established = newTunBuilder(settings).establish() ?: return null
            synchronized(tunLock) {
                oldTun = tunInterface
                tunInterface = established
                tunOwnerGeneration = generation
            }
            runCatching {
                setUnderlyingNetworks(underlyingNetwork?.let { arrayOf(it) })
            }
            established
        }
        // The previous pipeline was torn down before this attempt
        // claimed the pipeline, so an old TUN here is unexpected;
        // its interface has already been replaced by the new one.
        if (oldTun != null) {
            container.logStore.warn(TAG, "Established TUN replaced a previous TUN fd; closing the old fd")
            runCatching { oldTun?.close() }
        }
        return pfd
    }

    private fun hasTunInterface(): Boolean = synchronized(tunLock) { tunInterface != null }

    // Close the TUN only if [owner] still owns it. A stale teardown
    // can therefore never close a fresh session's TUN.
    private fun closeTunOwned(owner: Long) {
        val fd = synchronized(tunLock) {
            if (tunOwnerGeneration != owner) return
            val current = tunInterface
            tunInterface = null
            tunOwnerGeneration = 0L
            current
        }
        runCatching { fd?.close() }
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

    // (1.0.5) Kill switch: establish the blackhole interface for
    // [owner]. Same routes as the real TUN (newTunBuilder), but
    // nothing ever reads it: packets apps send into it are dropped
    // by the kernel, so nothing leaves the device outside the
    // tunnel. A new blackhole replaces the previous one (the old fd
    // is closed after the new interface is up).
    //
    // (1.0.6) Establish + claim are atomic with the ownership check
    // under lifecycleLock, exactly like establishTunOwned: the
    // blackhole is only established while [owner] is the latest
    // generation and the desired state is running, so it can never
    // appear after a user disconnect released protection, and a
    // disconnect that races it either captures and closes this fd
    // or prevents the establish entirely.
    private fun establishBlackholeOwned(owner: Long, settings: AppSettings): Boolean {
        var oldBlackhole: ParcelFileDescriptor? = null
        val established = synchronized(lifecycleLock) {
            if (userRequestedStop || owner != currentGeneration) return false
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
            synchronized(tunLock) {
                oldBlackhole = blackholeInterface
                blackholeInterface = pfd
                blackholeOwnerGeneration = owner
            }
            runCatching {
                setUnderlyingNetworks(underlyingNetwork?.let { arrayOf(it) })
            }
            true
        }
        if (established) {
            runCatching { oldBlackhole?.close() }
        }
        return established
    }

    // Close the blackhole only if it is owned by [owner] or an
    // older generation. A stale teardown/final-error path can
    // therefore never release a fresh session's protection.
    private fun closeBlackholeUpTo(owner: Long) {
        val fd = synchronized(lifecycleLock) {
            synchronized(tunLock) {
                if (blackholeOwnerGeneration == 0L || blackholeOwnerGeneration > owner) {
                    return
                }
                val current = blackholeInterface
                blackholeInterface = null
                blackholeOwnerGeneration = 0L
                current
            }
        }
        runCatching { fd?.close() }
    }

    // (1.0.5) Kill switch: if it is on (read live, so the switch
    // applies without a reconnect), protection is armed and the
    // session is in VPN mode, establish the blackhole for
    // [generation] and return true. Called BEFORE any teardown that
    // would leave the device without a VPN interface. Returns true
    // also when a blackhole is already up (traffic is held either
    // way), false when nothing is holding traffic.
    private suspend fun engageKillSwitch(generation: Long, settings: AppSettings?): Boolean {
        if (userRequestedStop) return false
        if (!protectionArmed) return hasBlackhole()
        val live = runCatching { container.settingsRepository.current() }.getOrNull()
            ?: return hasBlackhole()
        if (!live.killSwitch) return false
        val session = settings ?: lastSessionSettings ?: live
        if (session.connectionMode != ConnectionMode.VPN) return false
        if (userRequestedStop) return false
        return establishBlackholeOwned(generation, session) || hasBlackhole()
    }

    // (1.0.5) Kill switch hold, called from the failed connect job
    // with the blackhole already up: show "traffic blocked" (Home
    // and notification), wait the backoff step, then start a fresh
    // chain — the user's own server first and every saved server
    // again via failover. The sleep holds no pipeline mutex; a user
    // disconnect or a network-return retry supersedes it by
    // generation.
    private suspend fun holdTrafficAndRetry(generation: Long, reason: String) {
        if (!isCurrent(generation)) return
        val step = killSwitchRetries
        killSwitchRetries = step + 1
        val waitMs = KILL_SWITCH_BACKOFF_MS[step.coerceAtMost(KILL_SWITCH_BACKOFF_MS.size - 1)]
        killSwitchHolding = true
        if (!setLifecycleState(generation, LifecycleState.HOLDING)) return
        container.tunnelManager.markKillSwitchHolding(reason)
        publishSystemVpnProtection()
        updateNotification(getString(R.string.kill_switch_notif_blocked), generation)
        container.logStore.warn(TAG, "Kill switch: traffic blocked; retrying in ${waitMs / 1000}s")
        killSwitchWaiting = true
        try {
            delay(waitMs)
        } finally {
            if (isLatest(generation)) killSwitchWaiting = false
        }
        if (!isCurrent(generation)) return
        if (networkPaused) {
            setLifecycleState(generation, LifecycleState.PAUSED_OFFLINE)
            return
        }
        sessionServerId = null
        failover.reset(-1L)
        startTunnel(attempt = 1)
    }

    // (1.0.5) A network came back while the hold sleeps its backoff:
    // retry now instead of waiting. Never interrupts a running
    // connect attempt (only while killSwitchWaiting in HOLDING).
    private fun retryKillSwitchHoldNow() {
        if (!killSwitchHolding || !killSwitchWaiting || userRequestedStop || networkPaused) return
        if (lifecycleState != LifecycleState.HOLDING) return
        if (underlyingNetwork == null) return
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
    private fun startNotificationUpdates(generation: Long, settings: AppSettings) {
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
                if (!isActive || !isCurrent(generation)) return@collect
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
                    updateNotification(text, generation)
                }
            }
        }
    }

    private fun startWatchdog(generation: Long, settings: AppSettings, server: ServerEntity) {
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
            // (1.0.7-beta39) resolver health changes are gathered and logged as
            // one line at most once a minute: which went bad and which came back.
            val pendingDown = LinkedHashMap<String, String>()
            val pendingUp = LinkedHashSet<String>()
            var lastHealthLogMs = 0L
            // (1.0.7) when each path was first seen: a path that has not
            // answered yet is not called unhealthy in its first minute.
            val pathFirstSeenMs = HashMap<String, Long>()
            // (1.0.38, c): consecutive failed health checks —
            // teardown needs two in a row (see below).
            var consecutiveFailures = 0
            // (1.0.5-beta4, battery) When test() last ran (elapsed
            // realtime): with the screen off it runs every 60s, not on
            // every 20s tick. 0 = not yet, so the first tick tests.
            var lastHealthTestMs = 0L

            while (isActive && isCurrent(generation)) {
                delay(20_000L)
                if (!isCurrent(generation)) break
                // Re-derive the underlying network each tick as a
                // backstop: if its loss/switch was missed by the
                // callback, this fires the same pause/reconnect
                // handling instead of failover judging a dead
                // network as a dead server. Our own VPN is never
                // counted as an active underlying network.
                recomputeUnderlyingNetwork(trigger = null, lost = null)
                if (!isCurrent(generation)) break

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
                            // (1.0.7) The beta5 exception that kept every upload-sized
                            // stream (for watching Telegram upload parts) is gone; the
                            // core no longer produces Telegram-only "tg:" records.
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
                            // (1.0.7) the Telegram-upload investigation fields (light
                            // latency, slowBulk, leaderRots, upRate, collapseCap,
                            // abandonedUp, ackedUp/sentUp/retxUp, holeRepairs) are no
                            // longer logged; the counters stay in the core stats.
                            val summary = "summary: ${paths.size} paths, $healthy healthy, best window ${best?.window} @ ${best?.resolver}, $suspended suspended, dataAns=${first.dataAns} emptyAns=${first.emptyAns} downBytes=${first.downBytes} upBytes=${first.upBytes} liveQ=${first.liveQueries} wantQ=${first.wantQueries} backlog=${first.backlog} maxQ=${first.maxInflight} sizes=${paths.groupingBy { it.answerLimit }.eachCount().toSortedMap().entries.joinToString(",") { "${it.key}:${it.value}" }} trials=${paths.count { it.sizeTest > 0 }} rateCap=${paths.filter { it.rateCap > 0 }.map { it.rateCap }.let { if (it.isEmpty()) "-" else "${it.min()}-${it.max()}" }}"
                            if (summary != lastPathSummary) {
                                lastPathSummary = summary
                                container.logStore.info("SoarPath", summary)
                            }
                            val nowMs = System.currentTimeMillis()
                            // (1.0.7-beta39) the path list is short: every 2 minutes,
                            // only the 8 widest paths, plus how many are left out.
                            // (1.0.7-beta40) a resolver has one path per transport, so
                            // TCP paths carry a /tcp tag and health is tracked per path.
                            fun key(p: com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge.SoarPathStat) =
                                if (p.transport.equals("tcp", ignoreCase = true)) "${p.resolver}/tcp" else p.resolver
                            if (nowMs - lastPathListMs >= 120_000L) {
                                lastPathListMs = nowMs
                                val top = paths.sortedWith(compareByDescending<com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge.SoarPathStat> { !it.suspended && it.loss <= 0.5 && it.verified }.thenByDescending { it.window }).take(8)
                                val compact = top.joinToString(" | ") { p ->
                                    "${key(p)} w${p.window} l${"%.2f".format(java.util.Locale.US, p.loss)}"
                                }
                                val rest = paths.size - top.size
                                container.logStore.info("SoarPath", "top paths: $compact" + if (rest > 0) " (+$rest more)" else "")
                            }
                            // (1.0.7-beta39) resolvers flap in and out of "unhealthy";
                            // changes are collected and logged as one line at most
                            // once a minute ("down" with why, "back" when recovered),
                            // and a flap inside the minute cancels out.
                            paths.forEach { pathFirstSeenMs.getOrPut(key(it)) { nowMs } }
                            val unhealthyNow = paths.filter {
                                it.suspended || it.loss > 0.5 || it.window <= 1.0 ||
                                    (!it.verified && nowMs - (pathFirstSeenMs[key(it)] ?: nowMs) >= 60_000L)
                            }
                            val nowSet = unhealthyNow.map { key(it) }.toSet()
                            unhealthyNow.filter { key(it) !in unhealthyResolvers }.forEach { p ->
                                if (!pendingUp.remove(key(p))) {
                                    pendingDown[key(p)] = "${key(p)} " + when {
                                        p.suspended -> "suspended"
                                        !p.verified -> "unverified"
                                        else -> "loss=${"%.2f".format(java.util.Locale.US, p.loss)} rtt=${p.rttMs}ms"
                                    }
                                }
                            }
                            unhealthyResolvers.filter { it !in nowSet && paths.any { p -> key(p) == it } }.forEach { r ->
                                if (pendingDown.remove(r) == null) pendingUp.add(r)
                            }
                            unhealthyResolvers = nowSet
                            if ((pendingDown.isNotEmpty() || pendingUp.isNotEmpty()) && nowMs - lastHealthLogMs >= 60_000L) {
                                lastHealthLogMs = nowMs
                                fun <T> clip(xs: Collection<T>, f: (T) -> String) =
                                    xs.take(6).joinToString(", ", transform = f) + if (xs.size > 6) " (+${xs.size - 6})" else ""
                                val parts = mutableListOf("${paths.size - nowSet.size}/${paths.size} healthy")
                                if (pendingDown.isNotEmpty()) parts += "down: " + clip(pendingDown.values) { it }
                                if (pendingUp.isNotEmpty()) parts += "back: " + clip(pendingUp) { it }
                                container.logStore.info("SoarPath", "health " + parts.joinToString(" | "))
                                pendingDown.clear(); pendingUp.clear()
                            }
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
                if (isCurrent(generation) && container.settingsRepository.current().autoFailover) {
                    val s = snap.stats
                    val verdict = runCatching {
                        failover.evaluate(
                            System.currentTimeMillis(),
                            s.serverSilentMs,
                            s.resolverErrAgoMs,
                            hasUnderlyingNetwork() && !networkPaused
                        )
                    }.getOrDefault(core.Core.FailoverOK)
                    if (verdict != core.Core.FailoverOK) {
                        val servers = container.dao.getAllServers()
                        val next = if (verdict == core.Core.FailoverSwitch && servers.size > 1) {
                            pickFailoverServer(servers)
                        } else {
                            null
                        }
                        val started = if (next != null) {
                            switchServer(generation, server, next, s.serverSilentMs)
                        } else {
                            container.logStore.warn(
                                TAG,
                                "Server ${server.name} silent for ${s.serverSilentMs / 1000}s; reconnecting it" + (
                                    if (verdict == core.Core.FailoverSwitch) " (no other server available)" else "")
                            )
                            reconnectSameServer(generation, settings)
                        }
                        // Only retire this watchdog when a fresh
                        // attempt actually started (it brings its own
                        // watchdog). A fail-closed deferred teardown
                        // keeps this watchdog alive to re-evaluate.
                        if (started || !isCurrent(generation)) break
                        consecutiveFailures = 0
                        continue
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
                if (rtt < 0L && isCurrent(generation)) {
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
                    if (consecutiveFailures >= 2 && isCurrent(generation)) {
                        container.logStore.warn(TAG, "Tunnel health check failed twice; attempting auto-reconnect")
                        val started = reconnectSameServer(generation, settings)
                        if (started || !isCurrent(generation)) break
                        consecutiveFailures = 0
                    }
                } else {
                    consecutiveFailures = 0
                }
            }
        }
    }

    // User disconnect / revoke. The generation bump and state
    // transition happen synchronously under lifecycleLock, so from
    // this instant every async path of the old session is stale.
    // The teardown itself is a tracked job serialized on the
    // pipeline mutex and owner-tagged: if the user reconnects
    // before it runs, it can only stop/close the resources of the
    // session that was disconnected, and its completion
    // (markDisconnected/stopForeground/stopSelf) is suppressed
    // entirely once a newer generation exists.
    private fun disconnectAndStop(startId: Int) {
        val generation: Long
        val targetOwner: Long
        val targetBlackholeOwner: Long
        synchronized(lifecycleLock) {
            lastStartId = startId
            generation = nextGenerationLocked()
            container.tunnelManager.beginAutoMtuGeneration(generation)
            userRequestedStop = true
            lifecycleState = LifecycleState.DISCONNECTING
            // The session is over: a stale pause must not survive
            // into the next connect (its watchdog would skip every
            // health-check tick).
            networkPaused = false
            // (1.0.5) The user asked to stop: the kill switch lets
            // go. The blackhole fd is closed by the teardown below,
            // owner-tagged so a fresh session's blackhole (newer
            // owner) is never released by this disconnect.
            killSwitchHolding = false
            killSwitchWaiting = false
            protectionArmed = false
            targetOwner = pipelineOwnerGeneration
            targetBlackholeOwner = blackholeOwnerGeneration
        }
        watchdogJob?.cancel()
        connectJob?.cancel()
        notificationJob?.cancel()
        networkReconnectJob?.cancel()
        networkPauseJob?.cancel()
        networkReconnectJob = null
        networkPauseJob = null
        container.tunnelManager.markDisconnecting()
        // (1.0.44, P1-6a): un-gate the UI from the Go stop. The
        // stops below run on dedicated threads and the service
        // stops anyway, so the status card must show DISCONNECTED
        // at once instead of sitting on "Disconnecting..." for the
        // ~5s the Go stop takes to drain. markDisconnected() is
        // idempotent (it cancels the stats job, flushes usage once,
        // closes the history session once via
        // finishCurrentSession's null guard, and resets the
        // snapshot), so the teardown calling it again — only while
        // still the latest generation — is safe.
        container.tunnelManager.markDisconnected()
        disconnectJob?.cancel()
        disconnectJob = serviceScope.launch {
            pipelineMutex.withLock {
                // No blackhole engage: the user asked to stop.
                // Owner-tagged teardown: resources a fresh session
                // already claimed are not touched.
                teardownPipeline(
                    owner = targetOwner,
                    engageGeneration = null,
                    settings = null,
                    // Only generations older than this disconnect
                    // are stale; a reconnect that already claimed
                    // resources (newer generation) is never stopped
                    // by this teardown, even if it runs late.
                    staleBeforeGeneration = generation
                )
                closeBlackholeUpTo(targetBlackholeOwner)
                if (isLatest(generation)) {
                    runCatching { setUnderlyingNetworks(null) }
                    container.logStore.info(TAG, "Disconnected")
                    container.tunnelManager.markDisconnected()
                    if (setLifecycleState(generation, LifecycleState.IDLE)) {
                        stopForegroundCompat()
                        // stopSelf(startId): a newer connect command
                        // (higher startId, newer generation) is not
                        // stopped by this disconnect.
                        stopSelf(startId)
                    }
                }
            }
        }
    }

    // ---- Underlying-network tracking (1.0.6) ----
    //
    // The tunnel's own traffic rides ONE underlying network: the
    // system's default physical network. The old code watched every
    // INTERNET network and treated any newly available one (e.g.
    // idle cellular while Wi-Fi was in use) as a switch, and used
    // ConnectivityManager.activeNetwork as "has network" — which is
    // our own VPN while the tunnel is up, so losing the real
    // underlying network never paused and instead reconnected /
    // failed over uselessly.
    //
    // Selection rules, in order:
    //  1. Only eligible candidates count: INTERNET + NOT_VPN
    //     capability, no VPN transport, not restricted, and a real
    //     physical transport (Ethernet/Wi-Fi/cellular/Bluetooth/
    //     satellite). Our own TUN, another VPN, and virtual/idle
    //     interfaces are never the underlying network. (Android
    //     allows one active VPN per profile, so establishing ours
    //     replaces another VPN rather than tunnelling over it; the
    //     physical network under it is the correct underlying.)
    //  2. If the system's active (default) network is an eligible
    //     candidate, it wins — it is authoritative. This covers
    //     proxy mode and the moments before/after the TUN is up.
    //  3. While our VPN is the default, the active network is the
    //     VPN itself, so the previously selected underlying network
    //     is retained while it stays eligible. It is only replaced
    //     by a validated candidate that is clearly preferred
    //     (previous unvalidated, or a higher-preference transport:
    //     Ethernet > Wi-Fi > cellular), or when it is lost. An idle
    //     secondary network merely becoming available therefore
    //     never triggers a reconnect, MTU change, resolver-pool
    //     switch or per-network-settings switch.
    //  4. With no previous selection (e.g. service recreated while
    //     a VPN interface is already default), the best candidate
    //     by validated, then transport preference, then unmetered
    //     is chosen.
    //
    // Every change of the selected network drives the same actions:
    // resolver-pool/per-network-settings refresh, failover policy
    // notification, setUnderlyingNetworks() for the live TUN/
    // blackhole, offline pause on total loss, resume on return,
    // kill-switch hold retry, and a debounced reconnect when the
    // tunnel is up (or superseding a connect attempt that captured
    // the old network).

    private data class UnderlyingCandidate(
        val network: Network,
        val validated: Boolean,
        val transportRank: Int,
        val metered: Boolean
    )

    private fun underlyingCandidate(cm: ConnectivityManager, network: Network): UnderlyingCandidate? {
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)) return null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED)) return null
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
        val transportRank = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 4
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 3
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 2
            caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) -> 2
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> 1
            else -> 0
        }
        // No physical transport: a virtual/idle interface, never the
        // network the tunnel rides.
        if (transportRank == 0) return null
        return UnderlyingCandidate(
            network = network,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            transportRank = transportRank,
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        )
    }

    private fun shouldSwitchUnderlying(
        previous: UnderlyingCandidate,
        best: UnderlyingCandidate
    ): Boolean =
        best.network != previous.network && best.validated &&
            (!previous.validated || best.transportRank > previous.transportRank)

    // Interface/DNS/gateway/MTU fingerprint of the selected network,
    // so a same-network change (new gateway/DNS after a DHCP or
    // captive-portal transition) refreshes the resolver pool and
    // per-network settings instead of riding stale values.
    private fun underlyingLinkSnapshot(cm: ConnectivityManager, network: Network): String? {
        val props = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: return null
        val dns = props.dnsServers.mapNotNull { it.hostAddress }.sorted().joinToString(",")
        val gateways = runCatching {
            props.routes
                .filter { it.isDefaultRoute }
                .mapNotNull { it.gateway?.hostAddress }
                .sorted()
                .joinToString(",")
        }.getOrDefault("")
        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) props.mtu else 0
        return "${props.interfaceName}|$mtu|$dns|$gateways|${props.domains.orEmpty()}"
    }

    // Re-derive the selected underlying network and, unless
    // suppressed, fire the change actions. Returns the selection.
    // [trigger] is the callback's network (included even if
    // allNetworks has not caught up); [lost] is excluded even if
    // allNetworks still lists it.
    private fun recomputeUnderlyingNetwork(
        trigger: Network?,
        lost: Network?,
        initial: Boolean = false,
        notify: Boolean = true
    ): Network? {
        val cm = connectivityManager ?: return underlyingNetwork
        var previous: Network?
        var selected: Network?
        var linkChangedOnly = false
        synchronized(networkLock) {
            previous = underlyingNetwork
            val networks = LinkedHashSet<Network>()
            runCatching { cm.allNetworks.forEach { networks.add(it) } }
            if (trigger != null && trigger != lost) networks.add(trigger)
            if (previous != null && previous != lost) networks.add(previous!!)
            val candidates = networks
                .filter { it != lost }
                .mapNotNull { underlyingCandidate(cm, it) }
            val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { cm.activeNetwork }.getOrNull()
            } else {
                null
            }
            val activeCandidate = candidates.firstOrNull { it.network == active }
            val previousCandidate = candidates.firstOrNull { it.network == previous }
            val best = candidates.maxWithOrNull(
                compareBy<UnderlyingCandidate> { it.validated }
                    .thenBy { it.transportRank }
                    .thenBy { !it.metered }
            )
            selected = when {
                activeCandidate != null -> activeCandidate.network
                previousCandidate != null &&
                    (best == null || !shouldSwitchUnderlying(previousCandidate, best)) ->
                    previous
                else -> best?.network
            }
            underlyingNetwork = selected
            val snapshot = selected?.let { underlyingLinkSnapshot(cm, it) }
            linkChangedOnly = selected != null && selected == previous &&
                underlyingLinkSnapshot != null && snapshot != underlyingLinkSnapshot
            underlyingLinkSnapshot = snapshot
            // Publish the measured Auto MTU for this selection on
            // every recompute (available/lost/capabilities/link
            // change), inside the lock so rapid callbacks cannot
            // publish out of order. This is the next-connection
            // value; the applied value only changes at connect.
            container.tunnelManager.setMeasuredAutoMtu(
                selected?.let { resolveMtu(applicationContext, 0, it) } ?: 0
            )
        }
        if (notify && !initial && (selected != previous || linkChangedOnly)) {
            onUnderlyingNetworkChanged(previous, selected, linkChangedOnly)
        }
        return selected
    }

    private fun onUnderlyingNetworkChanged(
        previous: Network?,
        selected: Network?,
        linkChangedOnly: Boolean
    ) {
        // Resolver memory / per-network settings follow the selected
        // network (null = global pool).
        serviceScope.launch { refreshNetworkResolverPool(selected) }
        failover.onNetworkChanged(System.currentTimeMillis())
        // Tell Android which network the live TUN/blackhole rides,
        // so system accounting/default-network logic stays correct.
        if (hasTunInterface() || hasBlackhole()) {
            runCatching { setUnderlyingNetworks(selected?.let { arrayOf(it) }) }
        }
        if (userRequestedStop) return
        when (lifecycleState) {
            LifecycleState.IDLE,
            LifecycleState.DISCONNECTING,
            LifecycleState.DESTROYED -> return
            else -> Unit
        }
        if (selected == null) {
            // Total loss of the underlying network. Pause instead of
            // leaving the tunnel up firing DNS queries into the void
            // (field test 1.0.0: Streams 400/256) or failing over to
            // another server on a dead network. Our own VPN being
            // the active network no longer masks this.
            if (lifecycleState == LifecycleState.CONNECTED ||
                lifecycleState == LifecycleState.CONNECTING ||
                lifecycleState == LifecycleState.HOLDING
            ) {
                container.logStore.info(TAG, "Underlying network lost; pausing tunnel until a network returns")
                networkPaused = true
                networkReconnectJob?.cancel()
                networkReconnectJob = null
                pauseTunnelForOffline(currentGeneration)
            }
            return
        }
        val wasPaused = networkPaused
        networkPaused = false
        if (wasPaused || lifecycleState == LifecycleState.PAUSED_OFFLINE) {
            container.logStore.info(TAG, "Underlying network available; resuming paused tunnel")
            startTunnel()
            return
        }
        if (lifecycleState == LifecycleState.HOLDING) {
            retryKillSwitchHoldNow()
            return
        }
        if (lifecycleState == LifecycleState.CONNECTED &&
            (previous != selected || linkChangedOnly)
        ) {
            container.logStore.info(TAG, "Underlying network changed; reconnecting tunnel")
            scheduleNetworkReconnect(selected, force = linkChangedOnly)
            return
        }
        if (lifecycleState == LifecycleState.CONNECTING && attemptNetwork != selected) {
            // The running attempt captured the old network's MTU/
            // pool/settings; the debounced reconnect supersedes it
            // (or reconnects right after it connects).
            scheduleNetworkReconnect(selected)
        }
    }

    // (1.0.15, C2): network-change auto-reconnect, reworked in
    // 1.0.6 to track the selected underlying network (above)
    // instead of every INTERNET network. The request explicitly
    // requires NOT_VPN; capabilities/link-properties changes are
    // watched too, because validation and gateway/DNS changes are
    // what move the system's default between physical networks.
    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                recomputeUnderlyingNetwork(trigger = network, lost = null)
            }

            override fun onLost(network: Network) {
                recomputeUnderlyingNetwork(trigger = null, lost = network)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                recomputeUnderlyingNetwork(trigger = network, lost = null)
            }

            override fun onLinkPropertiesChanged(network: Network, props: android.net.LinkProperties) {
                recomputeUnderlyingNetwork(trigger = network, lost = null)
            }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    // (1.0.3): per-network resolver memory. The key is the carrier
    // MCC-MNC on cellular or a hash of the gateway / IPv6 prefix on
    // Wi-Fi (never the SSID: no location permission), null -> the
    // global pool. (1.0.6) Only the selected underlying network is
    // keyed; with none selected the global pool is used — never a
    // scan that could pick an idle secondary network.
    private suspend fun refreshNetworkResolverPool(network: Network?) {
        // A superseded refresh (rapid network flaps launch several)
        // must not move the pool key back to an older network. The
        // connect path refreshes synchronously for its captured
        // network, which is the selection at that moment.
        if (network != underlyingNetwork) return
        val key = network?.let {
            runCatching { NetworkIdentity.keyFor(applicationContext, it) }.getOrNull()
        }
        container.tunnelManager.onUnderlyingNetworkChanged(key, network)
    }

    // Debounced reconnect onto [expected] (2s lets the network
    // settle and collapses rapid flaps). Generation- and
    // selection-checked after the delay: a newer attempt, a user
    // disconnect, an offline pause, or another network switch all
    // supersede it.
    private fun scheduleNetworkReconnect(expected: Network, force: Boolean = false) {
        val generationAtSchedule = currentGeneration
        networkReconnectJob?.cancel()
        networkReconnectJob = serviceScope.launch {
            delay(2_000L)
            if (userRequestedStop || networkPaused) return@launch
            if (underlyingNetwork != expected) return@launch
            when (lifecycleState) {
                LifecycleState.CONNECTED -> {
                    if (generationAtSchedule != currentGeneration) return@launch
                    // Already connected on this network (the attempt
                    // captured it after the switch was noticed):
                    // nothing to redo unless forced by a same-network
                    // link-properties change.
                    if (!force && attemptNetwork == expected) return@launch
                    val settings = lastSessionSettings ?: return@launch
                    reconnectSameServer(generationAtSchedule, settings)
                }
                LifecycleState.CONNECTING -> {
                    if (attemptNetwork != expected) startTunnel()
                }
                LifecycleState.HOLDING -> retryKillSwitchHoldNow()
                LifecycleState.PAUSED_OFFLINE -> startTunnel()
                else -> Unit
            }
        }
    }

    // Offline pause (field test 1.0.0): stop the pipeline (blackhole
    // first when the kill switch requires it) but do NOT disconnect
    // the service — it stays alive to resume when an underlying
    // network returns. (1.0.6) Generation-owned and serialized on
    // the pipeline mutex: a resume (new generation) that races the
    // pause either supersedes it before it acquires the mutex, or
    // its fresh attempt tears the paused pipeline down itself.
    // If the blackhole cannot be built, teardown keeps the TUN up
    // as the blocker and the pause still completes fail-closed.
    private fun pauseTunnelForOffline(generation: Long) {
        networkPauseJob?.cancel()
        networkPauseJob = serviceScope.launch {
            pipelineMutex.withLock {
                if (!isCurrent(generation) || !networkPaused) return@withLock
                if (underlyingNetwork != null) return@withLock
                val teardown = teardownPipeline(
                    owner = pipelineOwnerGeneration,
                    engageGeneration = generation,
                    settings = lastSessionSettings
                )
                if (!isCurrent(generation) || !networkPaused) return@withLock
                if (!setLifecycleState(generation, LifecycleState.PAUSED_OFFLINE)) return@withLock
                if (teardown.holding || hasBlackhole() || hasTunInterface()) {
                    // Resume (network return -> startTunnel) ends the
                    // hold; no backoff loop while offline.
                    killSwitchHolding = true
                    container.tunnelManager.markKillSwitchHolding(null)
                    updateNotification(getString(R.string.kill_switch_notif_blocked), generation)
                } else {
                    killSwitchHolding = false
                    container.tunnelManager.markDisconnected()
                }
                container.logStore.info(TAG, "Tunnel paused: no underlying network; will resume when one returns")
            }
        }
    }

    // True only when a selected underlying (non-VPN) network is
    // still eligible. Never our own VPN: failover must not judge a
    // dead underlying network as a dead server.
    private fun hasUnderlyingNetwork(): Boolean {
        val cm = connectivityManager ?: return false
        val selected = underlyingNetwork ?: return false
        return underlyingCandidate(cm, selected) != null
    }

    // (1.0.5) Tests each server in turn (parallel probes fight over the
    // resolvers) and returns the one with the lowest round trip, or
    // null when none answered.
    private suspend fun pickFastestServer(generation: Long, servers: List<ServerEntity>): ServerEntity? {
        var best: ServerEntity? = null
        var bestRtt = Long.MAX_VALUE
        for (candidate in servers) {
            if (!isCurrent(generation)) return null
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

    // ---- Owner-tagged hev/Go start & stop (1.0.6) ----
    //
    // hev is a process-global native singleton and the Go bridge is
    // an application singleton; neither stop is inherently scoped
    // to a session. Scoping is enforced here:
    //  - hev start/stop both hold hevLock across the native call,
    //    and the stop task re-checks hevOwnerGeneration under that
    //    lock at execution time. A queued stop for an old
    //    generation is therefore a no-op once a fresh generation
    //    owns the bridge, and can never interleave with its start.
    //  - Go stops carry the generation to CoreTunnelBridge.stop(),
    //    which only stops that generation's tunnel object (a fresh
    //    generation gets its own object via beginSession()).
    //  - Both stops still run on their dedicated single-thread
    //    executors (FIX 1.0.12/1.0.13: blocking JNI/Go calls that
    //    withTimeout() cannot interrupt), and callers wait only up
    //    to a hard deadline. A wedged stop stays queued/running on
    //    its executor; the next teardown re-awaits behind it and
    //    reports incomplete instead of starting on top.

    // Start hev for [generation]. Fails (rather than stopping
    // whatever is running, as HevSocks5Tunnel.start would) when a
    // previous generation's bridge is still up: the caller treats
    // that as a busy pipeline and retries fail-closed.
    private fun startHevOwned(
        generation: Long,
        tunFd: ParcelFileDescriptor,
        socksAddress: String,
        socksPort: Int,
        socksUsername: String?,
        socksPassword: String?,
        mtu: Int,
        ipv4Address: String,
        logFilePath: String?
    ): Result<Unit> = synchronized(hevLock) {
        if (!isCurrent(generation)) {
            return@synchronized Result.failure(SupersededException())
        }
        if (hevOwnerGeneration != 0L && hevOwnerGeneration != generation) {
            return@synchronized Result.failure(
                PipelineBusyException("Tunnel bridge still owned by a previous session")
            )
        }
        if (HevSocks5Tunnel.isRunning()) {
            return@synchronized Result.failure(
                PipelineBusyException("Tunnel bridge still running from a previous session")
            )
        }
        val result = HevSocks5Tunnel.start(
            tunFd = tunFd,
            socksAddress = socksAddress,
            socksPort = socksPort,
            socksUsername = socksUsername,
            socksPassword = socksPassword,
            mtu = mtu,
            ipv4Address = ipv4Address,
            logFilePath = logFilePath
        )
        if (result.isSuccess) {
            hevOwnerGeneration = generation
        }
        result
    }

    // True while the bridge instance started by [owner] may still
    // be running. If a different generation owns the bridge now,
    // the old instance is gone (singleton) and this is false.
    private fun hevStillRunningFor(owner: Long): Boolean = synchronized(hevLock) {
        if (hevOwnerGeneration != 0L && hevOwnerGeneration != owner) {
            false
        } else {
            HevSocks5Tunnel.isRunning()
        }
    }

    // Submit the bridge stop for [owner] to its dedicated thread
    // without waiting. The ownership re-check happens under hevLock
    // at execution time, not submit time.
    private fun submitHevStop(owner: Long, forceUnownedRunning: Boolean = false): Future<*>? {
        if (owner == 0L && !forceUnownedRunning) return null
        return try {
            hevStopExecutor.submit {
                synchronized(hevLock) {
                    // Re-checked under hevLock at execution time:
                    // stop only this owner's bridge, or — when
                    // forced — an unowned bridge still running
                    // after a stale stop. A fresh session's bridge
                    // always has its owner set by the time this
                    // lock is free (start holds hevLock across the
                    // native start and the owner assignment), so it
                    // can never be stopped here.
                    if (hevOwnerGeneration == owner && owner != 0L ||
                        forceUnownedRunning && hevOwnerGeneration == 0L &&
                        HevSocks5Tunnel.isRunning()
                    ) {
                        hevOwnerGeneration = 0L
                        runCatching { HevSocks5Tunnel.stop() }
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    // Submit the Go stop for [owner] to its dedicated thread
    // without waiting. CoreTunnelBridge.stop(owner) is a no-op for
    // any other generation's tunnel object.
    private fun submitGoStop(owner: Long): Future<*>? {
        if (owner == 0L) return null
        return try {
            goStopExecutor.submit { runCatching { container.tunnelManager.bridge.stop(owner) } }
        } catch (_: Exception) {
            null
        }
    }

    // Wait at most timeoutMs for a stop submitted to a dedicated
    // thread, then return REGARDLESS (true = stopped in time). A
    // blocking JNI/Go call cannot be interrupted, so the deadline
    // is enforced by waiting, not by cancelling.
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

    // Publish a notification only for the latest generation, so a
    // stale watchdog/hold/connect path cannot overwrite a fresh
    // session's notification.
    private fun updateNotification(statusText: String, generation: Long = currentGeneration) {
        if (!isLatest(generation)) return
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

// MTU Auto: resolve the MTU setting to the effective value used
// for the TUN interface and the hev bridge. A manual value
// (1280/1400/1500) is used as-is. Auto (0) mirrors the selected
// underlying physical interface MTU, clamped to [1280, 1500]:
// 1280 is the IPv6 minimum and 1500 the usual Ethernet/Wi-Fi
// ceiling. No encapsulation overhead is subtracted: inner IP
// packets are terminated by the local stack and their TCP streams
// are carried through the DNS tunnel, so an inner packet is never
// wrapped in an outer IP/UDP/DNS packet. The outer DNS answer
// size is a separate setting, probed per resolver path. Auto
// falls back to 1280 when the selected interface MTU cannot be
// read. This is the local interface MTU, not a measured
// end-to-end path MTU.
//
// (1.0.6) Only the selected underlying network is measured — the
// same selection that drives the resolver pool and per-network
// settings. The old scan of every network / every interface could
// pick an idle secondary NIC (or, before that, our own TUN) and
// size the tunnel for a network it does not ride.
internal const val MTU_AUTO_FALLBACK = 1280
private const val READ_MTU_TAG = "ReadInterfaceMtu"

internal fun resolveAutoMtu(ifaceMtu: Int?): Int =
    (ifaceMtu ?: MTU_AUTO_FALLBACK).coerceIn(1280, 1500)

internal fun resolveMtu(
    context: android.content.Context,
    mtuSetting: Int,
    underlyingNetwork: Network?
): Int {
    if (mtuSetting != 0) return mtuSetting
    return resolveAutoMtu(readInterfaceMtu(context, underlyingNetwork))
}

private fun readInterfaceMtu(context: android.content.Context, network: Network?): Int? {
    if (network == null) {
        Log.w(READ_MTU_TAG, "No underlying network selected; caller falls back to $MTU_AUTO_FALLBACK")
        return null
    }
    return runCatching {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching null
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching null
        // Defensive: the selection already excludes VPN/virtual
        // networks, but never measure one if it slips through —
        // measuring our own TUN would ratchet Auto to the previous
        // TUN MTU instead of the physical interface.
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@runCatching null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@runCatching null
        val props = cm.getLinkProperties(network) ?: return@runCatching null
        val name = props.interfaceName
        if (!name.isNullOrBlank() &&
            (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("dummy"))
        ) return@runCatching null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mtu = props.mtu
            if (mtu > 0) {
                Log.i(READ_MTU_TAG, "Underlying network MTU $mtu via LinkProperties")
                return@runCatching mtu
            }
        }
        if (!name.isNullOrBlank()) {
            val mtu = java.net.NetworkInterface.getByName(name)?.mtu ?: 0
            if (mtu > 0) {
                Log.i(READ_MTU_TAG, "Underlying network interface $name MTU $mtu")
                return@runCatching mtu
            }
            Log.w(READ_MTU_TAG, "Underlying network interface $name reports no MTU")
        }
        null
    }.getOrNull()
}
