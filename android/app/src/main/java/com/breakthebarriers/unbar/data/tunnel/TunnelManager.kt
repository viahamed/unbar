package com.breakthebarriers.unbar.data.tunnel

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import com.breakthebarriers.unbar.ForegroundTracker
import com.breakthebarriers.unbar.data.datastore.NetworkIdentity
import com.breakthebarriers.unbar.data.datastore.NetworkSettingsStore
import com.breakthebarriers.unbar.data.datastore.RememberedResolver
import com.breakthebarriers.unbar.data.datastore.ResolverHealthStore
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.datastore.normalizeResolvers
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.db.SessionEntity
import com.breakthebarriers.unbar.data.db.UnbarDao
import com.breakthebarriers.unbar.data.db.UsageEntity
import com.breakthebarriers.unbar.data.logs.LogStore
import com.breakthebarriers.unbar.data.upgrade.UpgradeRunner
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DiscoveryMode
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.DisplayStatusTracker
import com.breakthebarriers.unbar.model.NetTestResult
import com.breakthebarriers.unbar.model.SystemVpnProtection
import com.breakthebarriers.unbar.model.TunnelStats
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.model.TunnelUiSnapshot
import com.breakthebarriers.unbar.model.VerifiedResolver
import com.breakthebarriers.unbar.model.userResolvers
import com.breakthebarriers.unbar.service.UnbarTileService
import com.breakthebarriers.unbar.service.UnbarVpnService
import com.breakthebarriers.unbar.service.resolveMtu
import com.breakthebarriers.unbar.tunnel.HevSocks5Tunnel
import com.breakthebarriers.unbar.widget.UnbarWidgetUpdater
import java.net.Inet6Address
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import java.io.File

// a silent background re-scan runs when the pool has
// fewer fresh entries than the ladder threshold (32-64, see
// maybeBackgroundRescan), or has not been refreshed in
// STALE_AFTER_MS (7 days).
// (an older build review fix S5): the healthy floor (32) keeps a
// bench of 8 candidates above the SEED_COUNT (24), so the pool
// can decay 32 -> 24 and Discovery still has candidates to
// refill Want 24. The middle rung is BACKGROUND_RESCAN_LOW_FRESH.
private const val BACKGROUND_RESCAN_MIN_FRESH = 32
// (an older build review fix S5): the middle ladder rung — a pool
// below this is "low" and re-scans sooner. 48 = SEED_COUNT (24)
// + a 24-entry bench.
private const val BACKGROUND_RESCAN_LOW_FRESH = 48

// the stats loop writes the resolver pool to
// DataStore at most this often (see syncVerifiedResolvers).
private const val POOL_WRITE_MIN_INTERVAL_MS = 30_000L

// The in-memory pool cache is re-read from disk at most this
// long after it was loaded/merged, even on the same network:
// without an expiry a long-lived process kept serving entries
// past their 7-day freshness (load() filters stale entries,
// the cache never did). The entry-age expiry below can cut
// this shorter.
private const val POOL_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

// How long the selected Psiphon region must stay missing from the
// core's completed reports before the dead-region fallback resets
// it to Auto (see the stats loop): one early or partial report must
// not clear a valid choice.
private const val PSIPHON_DEAD_REGION_CONFIRM_MS = 20_000L

// Port class tag the core appends to a Psiphon exit refusal in the
// dial-error ring, e.g. "psiphon socks: connect refused (5) [port=https]".
private val PSIPHON_PORT_CLASS_RE = Regex("\\[port=([a-z]+)]")

data class ResolverScanStatus(
    val scanRunning: Boolean = false,
    val scanPaused: Boolean = false,
    val respondingResolvers: Int = 0,
    val verifiedCount: Int = 0,
 // the last scan's OWN Soar-vetted count (stage 2),
 // from the scan itself — not the live client's paths. This
 // is what the stepper's stage 2 shows.
    val scanVerifiedCount: Int = 0,
    val testedResolvers: Int = 0,
    val totalResolvers: Int = 0,
 // addresses the core left out of the resolver list
 // (ranges larger than /20 skipped, or the 5000 cap). 0 = none.
    val resolverListDropped: Int = 0,
 // (next) the running scan's own Soar-verified resolvers, live, so
 // the saved-resolvers box fills while a scan runs (every mode).
    val scanVerifiedResolvers: List<VerifiedResolver> = emptyList(),
 // (next) Pool id of the list / mode the running manual scan is for
 // (ResolverHealthStore.id), null when no manual scan runs. Settings
 // shows the live stepper only on that tab.
    val scanOwnerId: String? = null,
 // (next) The last finished manual scan of each tab kind, with the
 // pool id it belongs to. Each tab shows only its own finished scan.
    val lastScans: Map<String, CompletedScan> = emptyMap()
)

/** (next) Final counts of a finished manual scan and the pool it was for. */
data class CompletedScan(
    val ownerId: String,
    val testedResolvers: Int,
    val totalResolvers: Int,
    val respondingResolvers: Int,
    val scanVerifiedCount: Int
)

class TunnelManager( private val context: Context, private val settingsRepo:
SettingsRepository, private val dao: UnbarDao, private val logStore: LogStore,
val bridge: CoreTunnelBridge ) { private val scope =
CoroutineScope(SupervisorJob() + Dispatchers.IO)

private val _snapshot = MutableStateFlow(TunnelUiSnapshot())
val snapshot: StateFlow<TunnelUiSnapshot> = _snapshot.asStateFlow()

// The DISPLAY state — the single source every surface
// (home pill, notification, widget, tile) reads. NOT gated by
// statsChangedMaterially: the stats loop feeds it the fresh stats
// directly each tick, so a growing serverSilentMs flips the pill
// even when the snapshot itself does not emit. Updated from the
// mark* transitions and from every stats-loop tick (refreshDisplayStatus).
private val displayStatusTracker = DisplayStatusTracker()
private val _displayStatus = MutableStateFlow(DisplayStatus.DISCONNECTED)
val displayStatus: StateFlow<DisplayStatus> = _displayStatus.asStateFlow()

// Psiphon pending stretch (enabled but not connected): when it
// began (elapsedRealtime), for which region, and the core's
// cumulative attempt count just before it. The stats loop stamps
// psiphonPendingMs/psiphonPendingAttempts from these so the pill
// (DisplayStatus rule 7) and the Settings status can tell a
// normal connect from a long retry. Process-wide, so a watchdog
// reconnect does not restart the clock; cleared when Psiphon
// connects, is switched off, or the session ends for good.
@Volatile
private var psiphonPendingSinceMs = 0L
@Volatile
private var psiphonPendingRegion: String? = null
@Volatile
private var psiphonPendingBaseAttempts = 0

private fun clearPsiphonPending() {
    psiphonPendingSinceMs = 0L
    psiphonPendingRegion = null
    psiphonPendingBaseAttempts = 0
}

// Stamps the pending fields onto one stats tick. A region change
// starts a fresh stretch (the user picked a new exit; its clock
// is not the old country's). The attempt baseline counts the
// attempt already running (or just failed into backoff) as the
// stretch's first; a core restart resets the cumulative count,
// which shows up as attempts below the baseline and re-bases.
private fun withPsiphonPending(stats: TunnelStats): TunnelStats {
    if (!stats.psiphonEnabled || stats.psiphonConnected) {
        clearPsiphonPending()
        return stats
    }
    val nowMs = SystemClock.elapsedRealtime()
    if (psiphonPendingSinceMs == 0L || psiphonPendingRegion != stats.psiphonRegion) {
        psiphonPendingSinceMs = nowMs
        psiphonPendingRegion = stats.psiphonRegion
        psiphonPendingBaseAttempts = stats.psiphonAttempts -
            if (stats.psiphonRunning || stats.psiphonLastErr.isNotEmpty()) 1 else 0
    }
    if (stats.psiphonAttempts < psiphonPendingBaseAttempts) {
        psiphonPendingBaseAttempts = stats.psiphonAttempts -
            if (stats.psiphonRunning || stats.psiphonLastErr.isNotEmpty()) 1 else 0
    }
    return stats.copy(
        psiphonPendingMs = (nowMs - psiphonPendingSinceMs).coerceAtLeast(0L),
        psiphonPendingAttempts =
            (stats.psiphonAttempts - psiphonPendingBaseAttempts).coerceAtLeast(0)
    )
}

// Recomputes the display state from the current snapshot + hold flag
// and publishes it when it changed. mark* callers pass
// notifySurfaces = false (they refresh the widget/tile themselves);
// the stats loop passes true so a display-state change that happens
// mid-session (server stops answering, auth lands, hold ends) reaches
// the widget and the tile at once.
private fun refreshDisplayStatus(
    status: TunnelStatus = _snapshot.value.status,
    stats: TunnelStats = _snapshot.value.stats,
    isStatsTick: Boolean = false,
    notifySurfaces: Boolean = false
) {
    val next = displayStatusTracker.update(
        status = status,
        stats = stats,
        killSwitchHolding = _killSwitchHolding.value,
        mode = _snapshot.value.mode,
        isStatsTick = isStatsTick
    )
    if (next == _displayStatus.value) return
    _displayStatus.value = next
    if (notifySurfaces) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            UnbarTileService.requestUpdate(context)
        }
        UnbarWidgetUpdater.update(context)
    }
}

// Kill switch: true while the service holds all traffic in
// a blackhole VPN interface and keeps retrying (the tunnel failed
// and the user did not ask to disconnect). Home shows the orange
// "Traffic blocked until reconnected" line. Cleared by a connect,
// a disconnect or an error that ends the session.
// The MTU Auto resolved to for the running VPN session
// (0: not connected, not VPN mode, or a manual MTU). This is the
// value actually applied to the TUN interface and hev bridge.
// Settings shows it under the MTU Auto chip, like the live DNS
// answer size. The measured value is separate: it is what Auto
// measured on the current underlying network for the next VPN
// connection, refreshed only on Settings resume, connect/reconnect
// and underlying-network/link changes (never by polling).
private val _autoMtu = MutableStateFlow(0)
val autoMtu: StateFlow<Int> = _autoMtu.asStateFlow()
private val _measuredAutoMtu = MutableStateFlow(0)
val measuredAutoMtu: StateFlow<Int> = _measuredAutoMtu.asStateFlow()
private var autoMtuGeneration = 0L

// A new connect/disconnect generation invalidates the previously
// applied value at once, so a stale attempt finishing late cannot
// publish its MTU over the fresh session's.
@Synchronized
fun beginAutoMtuGeneration(generation: Long) {
    if (generation > autoMtuGeneration) {
        autoMtuGeneration = generation
        _autoMtu.value = 0
    }
}

@Synchronized
fun setAutoMtu(mtu: Int, generation: Long = 0L) {
    if (generation != 0L) {
        if (generation < autoMtuGeneration) return
        autoMtuGeneration = generation
    }
    _autoMtu.value = mtu
    if (mtu > 0) _measuredAutoMtu.value = mtu
}

fun setMeasuredAutoMtu(mtu: Int) {
    _measuredAutoMtu.value = if (mtu > 0) mtu.coerceIn(1280, 1500) else 0
}

// Event-driven measurement for Settings open/resume while no VPN
// session is running. While a VPN session is connecting/connected
// the service owns the underlying-network selection (with its
// hysteresis) and publishes the measured value from its network
// callback, so this must not second-guess it from the app process.
fun refreshMeasuredAutoMtu() {
    val snap = _snapshot.value
    if (snap.mode == ConnectionMode.VPN &&
        (snap.status == TunnelStatus.CONNECTED || snap.status == TunnelStatus.CONNECTING)
    ) return
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return
    data class Candidate(
        val network: Network,
        val validated: Boolean,
        val transportRank: Int,
        val metered: Boolean
    )
    val candidates = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
        .mapNotNull { network ->
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                ?: return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)) return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED)) return@mapNotNull null
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
            val rank = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 4
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 3
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 2
                caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) -> 2
                caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> 1
                else -> 0
            }
            if (rank == 0) return@mapNotNull null
            Candidate(
                network = network,
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                transportRank = rank,
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            )
        }
    val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        runCatching { cm.activeNetwork }.getOrNull()
    } else {
        null
    }
    val selected = candidates.firstOrNull { it.network == active }?.network
        ?: candidates.maxWithOrNull(
            compareBy<Candidate> { it.validated }
                .thenBy { it.transportRank }
                .thenBy { !it.metered }
        )?.network
    setMeasuredAutoMtu(selected?.let { resolveMtu(context, 0, it) } ?: 0)
}

private val _killSwitchHolding = MutableStateFlow(false)
val killSwitchHolding: StateFlow<Boolean> = _killSwitchHolding.asStateFlow()
// Why the last attempt failed while held (null: none / offline pause),
// shown small under the orange line so a bad config is still visible.
private val _killSwitchReason = MutableStateFlow<String?>(null)
val killSwitchReason: StateFlow<String?> = _killSwitchReason.asStateFlow()

// Android's Always-on VPN / lockdown state for this app, as
// read by the running VpnService (API 29+). Null = unknown (service
// not connected, or API < 29): Settings then shows no status at all
// rather than a guess.
private val _systemVpnProtection = MutableStateFlow<SystemVpnProtection?>(null)
val systemVpnProtection: StateFlow<SystemVpnProtection?> = _systemVpnProtection.asStateFlow()

fun setSystemVpnProtection(value: SystemVpnProtection?) {
    _systemVpnProtection.value = value
}

// Whether the screen is on, from the VPN
// service's ACTION_SCREEN_ON/OFF receiver (initialised from
// PowerManager.isInteractive). True by default, so nothing slows down
// before the service reports. Also forwarded to the Go core (its
// background resolver probe slows down with the screen off).
private val _screenOn = MutableStateFlow(true)
val screenOn: StateFlow<Boolean> = _screenOn.asStateFlow()
val isScreenOn: Boolean get() = _screenOn.value

fun setScreenOn(on: Boolean) {
    HevSocks5Tunnel.setScreenOn(on)
    _screenOn.value = on
    bridge.setScreenOn(on)
    if (on) wakeStatsLoop()
}

// Whether the Home screen is visible (its
// destination is STARTED). The latency re-ping runs only while this
// is true and the screen is on.
@Volatile
private var homeVisible = false

fun setHomeVisible(visible: Boolean) {
    homeVisible = visible
    if (visible) wakeStatsLoop()
}

// Wakes a slow (10s) stats tick early when
// someone starts watching again (screen on, app or Home visible), so
// the UI gets fresh numbers at once. Conflated: one pending wake.
private val statsLoopWake = Channel<Unit>(Channel.CONFLATED)

fun wakeStatsLoop() {
    statsLoopWake.trySend(Unit)
}

// statsJob is started from the connect path and
// cancelled from markDisconnected/markError/markKillSwitchHolding,
// which run on different threads. Every read-cancel-write goes
// through statsJobLock so a stop can never miss a loop that is
// being started at the same moment (leaving two loops, or one that
// outlives the session).
private val statsJobLock = Any()
@Volatile
private var statsJob: Job? = null

private fun cancelStatsJob() {
    synchronized(statsJobLock) {
        statsJob?.cancel()
        statsJob = null
    }
}

// Live-settings applies (applyLiveSettings) are serialized and
// coalesced here, latest-wins. MainViewModel already serializes
// write + fresh read + applyLiveSettings in tap order, but the old
// code launched each apply on the IO scope, so two snapshots could
// run concurrently on different pool threads and the OLDER one
// could finish last, re-applying stale fields over the newer ones
// (each bridge setter is @Synchronized on its own, never as a
// group). Now a submission only records the newest pending
// snapshot under liveSettingsLock, with its generation assigned
// synchronously at submission time, and a single drainer coroutine
// applies snapshots one at a time: a snapshot superseded while it
// is still pending is never applied at all, and one superseded
// mid-apply stops before its next field, so the final applied
// state is always the newest submitted snapshot.
// liveSettingsLock is held only for these tiny state reads/writes
// — never across a bridge call, a log write or a launch — so the
// connect/disconnect/stop paths (which only flip the flags below
// through the mark* transitions) can never block on, or deadlock
// with, a drainer that is inside a blocking bridge setter.
private val liveSettingsLock = Any()
// Generation of the newest submitted snapshot. Bumped on every
// submission and on invalidation (disconnect/error/hold), so an
// in-flight apply can tell it has been superseded.
private var liveSettingsGeneration = 0L
// The newest snapshot not yet picked up by the drainer (coalesced:
// a newer submission simply replaces it), and its generation.
private var pendingLiveSettings: AppSettings? = null
private var pendingLiveSettingsGeneration = 0L
// The bridge's Psiphon apply generation captured when the pending
// snapshot was submitted. The snapshot's Psiphon fields are applied
// only through setPsiphonIfUnchanged with it: a snapshot accepted
// before a reconnect and drained after it must not revert a Psiphon
// toggle/country tap that reached the bridge directly meanwhile
// (its own submit is rejected while CONNECTING, so the older
// snapshot would otherwise win).
private var pendingLiveSettingsPsiphonGeneration = 0L
// True only between markConnected and the next markConnecting /
// terminal transition. Submissions are accepted only while this is
// true AND the status is CONNECTED, checked atomically under
// liveSettingsLock, so a submission racing a disconnect can never
// slip a snapshot in after the disconnect invalidated the queue
// and have it applied to the NEXT session.
private var liveSettingsAccepting = false
// Single-drainer guard. The token identifies the current drainer
// so a late completion handler of an old drainer can never clear
// the flag of (and thereby duplicate) a newer one.
private var liveSettingsDrainerActive = false
private var liveSettingsDrainerToken = 0L
private var lastRecordedUp = 0L
private var lastRecordedDown = 0L
private var lastRawUp = 0L
private var lastRawDown = 0L
// usage deltas accumulate in memory and flush to
// Room every ~30s / on disconnect — the old code ran
// getDailyUsage()+upsertUsage() on every 1.5s stats tick.
private var pendingUsageUp = 0L
private var pendingUsageDown = 0L
private var lastUsageFlushMs = 0L
private var lastServerPersistMs = 0L
private var lastPersistedServerIp = ""
// Home quality score smoothing (EMA, alpha 0.3): loss is a
// 20-outcome window, so the raw score jumps snapshot to
// snapshot; the smoothed value keeps the quality bars from
// flickering. Reset to null on disconnect (raw score -1).
private var smoothedQualityScore: Double? = null
// DIAGNOSTIC highest Go dial-error sequence already
// logged to View logs, so each failed dial is logged exactly once.
private var lastDialErrorSeqSeen = 0L

// the remembered healthy resolvers.
// The store is built here (not injected) so the app container
// needs no change. rememberedAddrs is the in-memory cache
// (fresh entries only), used by resolveListForSettings for the
// fast reconnect; lastSyncedVerifiedSnapshot is the verified
// snapshot already written to the store — addr -> (rttMs, loss)
// — so the store is not rewritten on every 1.5s stats tick
// whose values did not change (an older build review fix B1:
// an address set alone froze the ranking, because a re-scan
// returning the same resolvers with changed loss never reached
// the store).
private val healthStore = ResolverHealthStore(context.applicationContext)
@Volatile
private var rememberedAddrs: List<String> = emptyList()
// Which pool rememberedAddrs was loaded from (the
// store id: "" Built-in, "custom#<sig>|" / "import#<sig>|"). The
// list builders use the cache only when it matches the mode and list
// being connected, so a pool never leaks across modes or lists.
@Volatile
private var rememberedStoreId: String = ""
// When the in-memory cache stops being trusted (wall clock):
// the earlier of POOL_CACHE_MAX_AGE_MS after it was loaded/
// merged and the oldest entry reaching the 7-day staleness
// line. Past it, onUnderlyingNetworkChanged reloads from disk
// (where load() drops the stale entries) instead of reusing
// the cache. 0 = no cache.
@Volatile
private var rememberedCacheExpiresAtMs: Long = 0L
// Bumped on every onUnderlyingNetworkChanged: an async
// pool load that started for an older network must never
// publish its cache over the newer network's.
private val poolNetworkGeneration = AtomicLong(0L)

// The pool store for the current mode and list:
// Custom and Import keep their own Soar-verified pool, like Built-in.
// Network mode: its own pool for the current network ("network#<key>|").
private fun poolStore(settings: AppSettings): ResolverHealthStore =
    when (settings.discoveryMode) {
        DiscoveryMode.BUILTIN -> healthStore
        DiscoveryMode.NETWORK -> ResolverHealthStore.forMode(
            context.applicationContext, DiscoveryMode.NETWORK, emptyList(), currentNetworkKeyForTest()
        )
        DiscoveryMode.CUSTOM, DiscoveryMode.IMPORT ->
            ResolverHealthStore.forMode(context.applicationContext, settings.discoveryMode, settings.userResolvers())
    }

// The cached pool, or empty when it was loaded for
// another mode or list. Network mode: only entries that are still one
// of this network's DNS servers (a DHCP change on the same network, or
// a pool row written before a mode switch, never leaks in).
private fun rememberedFor(settings: AppSettings): List<String> {
    if (rememberedStoreId != poolStore(settings).id) return emptyList()
    if (settings.discoveryMode != DiscoveryMode.NETWORK) return rememberedAddrs
    val current = networkModeResolvers().map { resolverHostKey(it) }.toSet()
    return rememberedAddrs.filter { resolverHostKey(it) in current }
}

// Network mode: the underlying network the VPN service last selected
// (set with the pool key in onUnderlyingNetworkChanged), so the lists
// below read the same network the connect reads.
@Volatile
private var sessionNetwork: Network? = null

/**
 * Network mode: the resolver list — the current underlying network's
 * own DNS servers (IPv4 + IPv6, see networkDnsServers). The service's
 * selected network first; when it is gone (disconnected, stale) the
 * first non-VPN network with internet. Empty when there is no network:
 * callers then report "no network DNS" and never fall back to the
 * bundled list.
 */
fun networkModeResolvers(): List<String> {
    sessionNetwork?.let { n ->
        val own = networkDnsServers(n)
        if (own.isNotEmpty()) return own
    }
    return networkDnsServers()
}

// The resolver list of the selected mode: Custom/Import's own list
// (normalized), the live network DNS in Network mode, empty in Built-in.
private fun modeResolverList(settings: AppSettings): List<String> =
    when (settings.discoveryMode) {
        DiscoveryMode.NETWORK -> networkModeResolvers()
        else -> normalizeResolvers(settings.userResolvers().joinToString(","))
    }

// Comparable form of a resolver entry: the IP literal as InetAddress
// spells it (port, brackets and IPv6 zone dropped), so the Go core's
// compressed "[2001:db8::1]:53" and Android's "[2001:db8:0:0:0:0:0:1]:53"
// match. Non-literal input is returned as is (never a DNS lookup).
private fun resolverHostKey(addr: String): String = runCatching {
    val a = addr.trim()
    val host = if (a.startsWith("[")) a.substring(1, a.indexOf(']')) else a.substringBeforeLast(':')
    val bare = host.substringBefore('%')
    if (bare.isEmpty() || !bare.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) {
        a
    } else {
        InetAddress.getByName(bare).hostAddress ?: a
    }
}.getOrDefault(addr)

private var lastSyncedVerifiedSnapshot: Map<String, Pair<Int, Double?>> = emptyMap()
private var lastSeenProbeAddrs: Set<String> = emptySet()
// the probe list last handed to the Go core, so the
// merge can tell which stored resolvers the 30s loop evicted
// (last handed minus the core's current probe list).
private var lastHandedProbeAddrs: Set<String> = emptySet()
private var lastBackgroundRescanCheckMs = 0L
// Debounced resolver-pool writes: the stats
// loop writes the pool at most once per POOL_WRITE_MIN_INTERVAL_MS;
// a change inside that window is parked here (newest wins) and
// written when the window ends, or on disconnect.
private class PendingPoolWrite(
    val verifiedLive: List<VerifiedResolver>,
    val probeAddrs: Set<String>,
    val store: ResolverHealthStore?,
 // The network the resolvers were verified on, captured
 // at sync time: the write may land after a network change
 // and must still file them under that network's pool.
    val networkKey: String?
)
private val pendingPoolWrite = AtomicReference<PendingPoolWrite?>(null)
@Volatile
private var lastPoolWriteMs = 0L
// (next) Custom / Import: the pool of the list the running session
// connected with, pinned at connect (pinSessionPool). An edit of the
// list while connected must not send this session's resolvers into
// the new list's pool. Null = the pool of the current settings
// (Built-in, and Network, whose pool follows the network).
@Volatile
private var sessionPoolStore: ResolverHealthStore? = null
@Volatile
private var sessionPoolMode: DiscoveryMode? = null

// whether a Test-resolvers scan is running.
// The snapshot stats only update while connected, so the scan
// state lives here instead: set true the moment Test is tapped
// and cleared when a direct bridge.stats() poll sees
// scanRunning go false (or after a timeout, so it never
// sticks). The screen observes this for completion; its own
// local flag covers only the instant feedback on tap.
private val _testScanRunning = MutableStateFlow(false)
// (next) see ResolverScanStatus.scanOwnerId / lastScan.
private val _scanOwnerId = MutableStateFlow<String?>(null)
// One finished scan per tab kind (Built-in, Custom, Import, Network),
// keyed by scanKind(ownerId).
private val _lastScans = MutableStateFlow<Map<String, CompletedScan>>(loadCompletedScans())

// (next, an older build) Finished-scan records survive an app restart, so a
// scanned tab keeps its stepper and box and an unscanned tab stays empty.
// Plain prefs; not part of Backup.
private fun scanPrefs() = context.getSharedPreferences("scan_last", Context.MODE_PRIVATE)

private val scanKinds = listOf("builtin", "custom", "import", "network")

private fun scanKind(ownerId: String): String = when {
    ownerId.startsWith("custom#") -> "custom"
    ownerId.startsWith("import#") -> "import"
    ownerId.startsWith("network#") -> "network"
    else -> "builtin"
}

private fun loadCompletedScans(): Map<String, CompletedScan> = runCatching {
    val p = scanPrefs()
    scanKinds.mapNotNull { k ->
        val id = p.getString("$k.owner", null) ?: return@mapNotNull null
        k to CompletedScan(
            ownerId = id,
            testedResolvers = p.getInt("$k.tested", 0),
            totalResolvers = p.getInt("$k.total", 0),
            respondingResolvers = p.getInt("$k.responding", 0),
            scanVerifiedCount = p.getInt("$k.verified", 0)
        )
    }.toMap()
}.getOrDefault(emptyMap())

private fun saveCompletedScan(kind: String, scan: CompletedScan?) {
    runCatching {
        val e = scanPrefs().edit()
        if (scan == null) {
            listOf("owner", "tested", "total", "responding", "verified").forEach { e.remove("$kind.$it") }
        } else {
            e.putString("$kind.owner", scan.ownerId)
                .putInt("$kind.tested", scan.testedResolvers)
                .putInt("$kind.total", scan.totalResolvers)
                .putInt("$kind.responding", scan.respondingResolvers)
                .putInt("$kind.verified", scan.scanVerifiedCount)
        }
        e.apply()
    }
}
val testScanRunning: StateFlow<Boolean> = _testScanRunning.asStateFlow()
private var testScanJob: Job? = null
// Set by Stop (Home or Settings) and cleared when a new full scan
// is launched. It closes the start-up race: Stop can be tapped
// after the UI already shows the scan as running but before the
// preparation coroutine has handed the scan to the Go core, when
// bridge.stopScan() alone would still be a no-op and the scan
// would then start anyway.
private val scanStopRequested = AtomicBoolean(false)

// Narrow flow for Settings: emits ONLY when scan state or
// responder/verified counts change, never on 1.5s speed/byte ticks.
val resolverScanStatus: StateFlow<ResolverScanStatus> = combine(
    _testScanRunning,
    _scanOwnerId,
    _lastScans,
    _snapshot
        .map { snap ->
            ResolverScanStatus(
                scanRunning = snap.stats.scanRunning,
                scanPaused = snap.stats.scanPaused,
                respondingResolvers = snap.stats.respondingResolvers,
                verifiedCount = snap.stats.verifiedCount,
                scanVerifiedCount = snap.stats.scanVerifiedCount,
                testedResolvers = snap.stats.testedResolvers,
                totalResolvers = snap.stats.totalResolvers,
                resolverListDropped = snap.stats.resolverListDropped,
                scanVerifiedResolvers = snap.stats.scanVerifiedResolvers
            )
        }
        .distinctUntilChanged()
) { testRunning, ownerId, lastScans, statsStatus ->
    statsStatus.copy(
        scanRunning = testRunning || statsStatus.scanRunning,
        scanOwnerId = if (testRunning) ownerId else null,
        lastScans = lastScans
    )
}.stateIn(
    scope,
    SharingStarted.WhileSubscribed(5000),
    ResolverScanStatus()
)

// the open connection-history session row, and the
// session byte totals accumulated across watchdog reconnects
// (the Go core restarts on a reconnect, so its per-leg counters
// reset — the accumulators keep the whole session's total).
// The row's start time lives here too, in
// sessionStartedAtMs — NOT in the UI snapshot. The snapshot is
// rebuilt from scratch by markConnecting, which used to reset
// connectedSinceMs to null on every reconnect and let
// finishCurrentSession return early without clearing
// currentSessionId, leaking the open row so the next server's bytes
// were attributed to the first server.
private var currentSessionId: Long? = null
private var sessionStartedAtMs: Long? = null
private var sessionBytesUp = 0L
private var sessionBytesDown = 0L

init {
 // Drop sessions left open by a killed process so the history
 // never shows a half-open row.
    scope.launch {
        runCatching { dao.deleteUnfinishedSessions() }
    }
 // load the remembered healthy resolvers
 // into memory at startup, so the next connect can start
 // from known-healthy paths without waiting on disk. Stale
 // entries (>7 days) are filtered out by load() and fall
 // back to a full scan on connect.
    scope.launch {
 // (next) The upgrade run may clear the remembered pools (new
 // scan logic); load them only after it, bounded.
        UpgradeRunner.awaitDone()
 // rename/drop pre-an older build network pool keys
 // before anything reads them (runs once).
        runCatching { healthStore.migrateLegacyNetworkKeys() }
        val loadGeneration = poolNetworkGeneration.get()
        val loadNetworkKey = currentNetworkKeyForTest()
        val startStore = runCatching { poolStore(settingsRepo.current()) }.getOrDefault(healthStore)
        val startPool = runCatching { startStore.load(loadNetworkKey) }.getOrDefault(emptyList())
 // A connect/network change already loaded its own
 // pool meanwhile: do not overwrite it with this one.
        if (poolNetworkGeneration.get() == loadGeneration) {
            rememberedAddrs = startPool.map { it.addr }
            rememberedStoreId = startStore.id
            rememberedCacheExpiresAtMs = poolCacheExpiryMs(startPool)
        }
 // app start is a re-scan trigger (likely
 // disconnected): a thin/stale pool refreshes silently.
        maybeBackgroundRescan()
    }
}

// per-network resolver memory. Called by the VPN service
// when the underlying (non-VPN) network changes and before every
// connect: records the network key and reloads the in-memory pool
// (this network's own pool, else the global pool), so the next
// connect starts from resolvers known healthy on THIS network.
suspend fun onUnderlyingNetworkChanged(networkKey: String?, network: Network? = null) {
    val generation = poolNetworkGeneration.incrementAndGet()
    val previous = ResolverHealthStore.currentNetworkKey.value
    sessionNetwork = network
 // a pool change parked by the debounce belongs to
 // the old network: write it under the old key before switching.
    if (previous != networkKey) {
        pendingPoolWrite.getAndSet(null)?.let {
            lastPoolWriteMs = SystemClock.elapsedRealtime()
            writeVerifiedPoolNow(it.verifiedLive, it.probeAddrs, it.store, it.networkKey)
        }
    }
    ResolverHealthStore.setCurrentNetworkKey(networkKey)
 // the pool of the mode/list about to connect.
    val store = runCatching { poolStore(settingsRepo.current()) }.getOrDefault(healthStore)
 // (1.1.0, faster connect) Same network and same pool already
 // in memory: do not re-read it from disk on every connect.
 // Scans and sessions keep rememberedAddrs current in memory,
 // so the disk copy cannot be newer. An empty memory still
 // reloads, in case a scan landed while the app was away, and
 // so does an expired cache (rememberedCacheExpiresAtMs):
 // entries that crossed the 7-day line in memory must be
 // dropped by a fresh load(), not served forever.
    if (previous == networkKey && rememberedStoreId == store.id &&
        rememberedAddrs.isNotEmpty() &&
        System.currentTimeMillis() < rememberedCacheExpiresAtMs
    ) {
        return
    }
    val loadKey = networkKey ?: currentNetworkKeyForTest()
    val pool = runCatching { store.load(loadKey) }.getOrDefault(emptyList())
 // A newer network change landed while this load was
 // in flight: its own load owns the cache now.
    if (poolNetworkGeneration.get() != generation ||
        ResolverHealthStore.currentNetworkKey.value != networkKey
    ) {
        return
    }
    rememberedAddrs = pool.map { it.addr }
    rememberedStoreId = store.id
    rememberedCacheExpiresAtMs = poolCacheExpiryMs(pool)
 // A different network: the probe list handed to the core and
 // the last-synced verified snapshot belong to the old network.
    if (previous != networkKey) {
        lastSyncedVerifiedSnapshot = emptyMap()
        lastSeenProbeAddrs = emptySet()
        val label = networkKey?.substringBefore(':') ?: "global"
        logStore.info("TunnelManager", "Resolver memory: network=$label pool=${pool.size}")
    }
}

// Returns false when Android refuses to start the service
// from the background (Android 12+ ForegroundServiceStartNotAllowedException,
// an IllegalStateException), so the widget can open the app instead of
// crashing or doing nothing.
fun requestConnect(): Boolean {
    val intent = Intent(context, UnbarVpnService::class.java).apply {
        action = UnbarVpnService.ACTION_CONNECT
    }
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        true
    } catch (e: IllegalStateException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

// Returns false when Android refused the start (background-start
// limits when the snapshot says CONNECTED/CONNECTING but the service
// is already gone). Background callers (tile, widget) then open the
// app instead of crashing, as they do for requestConnect().
fun requestDisconnect(): Boolean {
    val intent = Intent(context, UnbarVpnService::class.java).apply {
        action = UnbarVpnService.ACTION_DISCONNECT
    }
    return try {
        context.startService(intent)
        true
    } catch (e: IllegalStateException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

fun markConnecting(mode: ConnectionMode, server: ServerEntity) {
 // A (re)connect is starting: stop accepting live-settings
 // submissions and defer any snapshot already accepted while
 // CONNECTED until markConnected. The service applies the
 // settings it read at connect start directly on the bridge
 // before markConnected, and that read can predate the newest
 // accepted snapshot, so applying the snapshot mid-connect
 // could be overwritten by those connect-time writes; applying
 // it right after markConnected makes the newest snapshot the
 // final state instead. The pending snapshot is kept, not
 // invalidated — see invalidateLiveSettings for the terminal
 // transitions, where the next connect reads fresh settings.
    setLiveSettingsAccepting(false)
 // No tunnel yet, but one is being established:
 // suppress the direct fallback until a terminal state clears it
 // (markConnected / markDisconnected / markError).
    TunnelHttp.suppressDirect = true
    _autoMtu.value = 0
    lastRecordedUp = 0L
    lastRecordedDown = 0L
    lastRawUp = 0L
    lastRawDown = 0L
    _snapshot.value = TunnelUiSnapshot(
        status = TunnelStatus.CONNECTING,
        mode = mode,
        connectedServerName = server.name,
        connectedServerZone = server.zone,
        connectedServerIp = server.lastServerIp.orEmpty(),
 // A fresh snapshot, but NOT a fresh session:
 // when a session row is still open (watchdog reconnect), its
 // start time survives the rebuild; a genuinely new connect
 // has none yet, so this stays null until markConnected.
        connectedSinceMs = sessionStartedAtMs
    )
    refreshDisplayStatus()
    UnbarWidgetUpdater.update(context)
}

fun markConnected(mode: ConnectionMode, server: ServerEntity, resolvedIp: String) {
    val nowMs = System.currentTimeMillis()
    _killSwitchHolding.value = false
    _killSwitchReason.value = null
    _snapshot.update {
        it.copy(
            status = TunnelStatus.CONNECTED,
            mode = mode,
            connectedServerName = server.name,
            connectedServerZone = server.zone,
            connectedServerIp = resolvedIp,
            errorMessage = null,
 // The session start comes from
 // sessionStartedAtMs, not from the snapshot: a watchdog
 // reconnect re-enters markConnected for the same logical
 // session and keeps the original start time (and the open
 // history row) instead of restarting both. A fresh
 // connect has none yet, so it starts now.
            connectedSinceMs = sessionStartedAtMs ?: nowMs
        )
    }
 // Connected: accept live-settings submissions again. The
 // service's connect-time bridge writes all happened before
 // this call, so a snapshot deferred across the (re)connect is
 // kicked at the end of this function and lands after them.
    setLiveSettingsAccepting(true)
    refreshDisplayStatus()
    startStatsLoop(server.id, resolvedIp, server.zone)
 // the app's own fetches use the tunnel now.
    TunnelHttp.route = bridge
 // Connected: the route above is what fetch()
 // uses, so the suppression is no longer needed. Cleared after
 // the route write, so a racing fetch sees the tunnel, never a
 // direct fallback.
    TunnelHttp.suppressDirect = false
 // open a history session only if none is open
 // (a reconnect reuses the existing row); reset the byte
 // accumulators for a genuinely new session. The start time is
 // recorded synchronously, before the insert lands, so a
 // disconnect in between cannot leave a row adopted by a later
 // session.
    if (currentSessionId == null && sessionStartedAtMs == null) {
        sessionBytesUp = 0L
        sessionBytesDown = 0L
        sessionStartedAtMs = nowMs
        scope.launch {
            runCatching {
                val id = dao.insertSession(
                    SessionEntity(
                        serverName = server.name,
                        serverZone = server.zone,
                        startedAtMs = nowMs
                    )
                )
 // Adopt the row only if this session is still the
 // current one: a disconnect that landed before the
 // insert finished clears sessionStartedAtMs, and the
 // orphaned row stays unfinished for the next app
 // start to drop (deleteUnfinishedSessions) instead
 // of being adopted by a later session.
                if (sessionStartedAtMs == nowMs) currentSessionId = id
            }
        }
    }
 // refresh the Quick Settings tile and the
 // home-screen widget so both show the connected state. The
 // tile guard is at the CALL SITE: TileService is API 24+,
 // so referencing the class below API 24 would crash on
 // class load. The widget updater is library code (Glance,
 // API 21+), so it needs no guard.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        UnbarTileService.requestUpdate(context)
    }
    UnbarWidgetUpdater.update(context)
 // Apply a live-settings snapshot deferred across this
 // (re)connect, if one is pending (no-op otherwise).
    kickLiveSettingsDrainer()
}

fun markDisconnecting() {
 // The session is ending: drop any pending live-settings
 // snapshot and stop accepting new ones. The stored settings
 // are read fresh by the next connect, which re-applies every
 // live field on the bridge, so nothing is lost by dropping it.
    invalidateLiveSettings()
    TunnelHttp.route = null
 // suppressDirect is deliberately left alone
 // here: this state is transient and markDisconnected follows it
 // at once (same disconnect path) and clears it, so a fetch in
 // this window still fails closed instead of going direct.
    _snapshot.update { it.copy(status = TunnelStatus.DISCONNECTING) }
    refreshDisplayStatus()
    UnbarWidgetUpdater.update(context)
}

fun markDisconnected() {
 // See markDisconnecting: no pending live-settings snapshot may
 // survive into the next session.
    invalidateLiveSettings()
    TunnelHttp.route = null
 // Fully disconnected: direct fallback is
 // allowed again — this is the bootstrap case.
    TunnelHttp.suppressDirect = false
    _autoMtu.value = 0
    _killSwitchHolding.value = false
    _killSwitchReason.value = null
    _systemVpnProtection.value = null
    clearPsiphonPending()
    cancelStatsJob()
    flushPendingUsage()
    flushPendingPoolWrite()
 // close the open history session with the final
 // totals before the snapshot is reset (which clears them).
    finishCurrentSession()
    _snapshot.value = TunnelUiSnapshot(status = TunnelStatus.DISCONNECTED)
    refreshDisplayStatus()
 // refresh the tile and widget (tile
 // guard at the call site — TileService is API 24+).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        UnbarTileService.requestUpdate(context)
    }
    UnbarWidgetUpdater.update(context)
 // disconnect is a re-scan trigger: a thin/stale
 // pool refreshes silently now that nothing is live.
    maybeBackgroundRescan()
}

fun markError(message: String) {
 // See markDisconnecting: the next connect reads the stored
 // settings fresh, so a pending snapshot is dropped, not kept.
    invalidateLiveSettings()
    TunnelHttp.route = null
 // Error with no hold: direct fallback is
 // allowed again — same bootstrap case as disconnected.
    TunnelHttp.suppressDirect = false
    _autoMtu.value = 0
    _killSwitchHolding.value = false
    _killSwitchReason.value = null
    _systemVpnProtection.value = null
    clearPsiphonPending()
    cancelStatsJob()
    flushPendingUsage()
    flushPendingPoolWrite()
 // an error after a real session closes it too;
 // a failed connect (never connected) has no session to close.
    finishCurrentSession()
    _snapshot.update {
        it.copy(
            status = TunnelStatus.ERROR,
            errorMessage = message,
            stats = TunnelStats(),
            connectedSinceMs = null
        )
    }
    refreshDisplayStatus()
 // refresh the tile and widget (tile
 // guard at the call site — TileService is API 24+).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        UnbarTileService.requestUpdate(context)
    }
    UnbarWidgetUpdater.update(context)
}

// Kill switch hold: the tunnel failed but the service keeps a
// blackhole VPN interface up and retries. Like markError for the
// session (stats stop, usage flushed, the history row closes; the
// next markConnected opens a new one), but the status stays
// CONNECTING — so the Home footer, the tile and the widget all offer
// Disconnect — and no error text is shown.
fun markKillSwitchHolding(reason: String?) {
 // See markDisconnecting: the hold's retry reads the stored
 // settings fresh at connect start, so a pending snapshot is
 // dropped, not deferred across the hold. (The status stays
 // CONNECTING here, so this invalidation — not the status — is
 // what keeps the snapshot from being deferred and applied
 // after the retry connects.)
    invalidateLiveSettings()
    TunnelHttp.route = null
 // The blackhole is up and the tunnel is down:
 // suppress the direct fallback until the retry connects
 // (markConnected) or the hold ends (markDisconnected/markError).
    TunnelHttp.suppressDirect = true
    cancelStatsJob()
    flushPendingUsage()
    flushPendingPoolWrite()
 // The hold ends the session row like an error
 // does: the next markConnected opens a new one.
    finishCurrentSession()
    _snapshot.update {
        it.copy(
            status = TunnelStatus.CONNECTING,
            errorMessage = null,
            stats = TunnelStats(),
            connectedSinceMs = null
        )
    }
    _killSwitchHolding.value = true
    _killSwitchReason.value = reason?.takeIf { it.isNotBlank() }
    refreshDisplayStatus()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        UnbarTileService.requestUpdate(context)
    }
    UnbarWidgetUpdater.update(context)
}

// + close the open history session
// row with the accumulated byte totals and the duration, then prune
// to the last 30. No-op when no session is open. The start time
// comes from sessionStartedAtMs — the session's own state, not the
// UI snapshot — and BOTH ids are cleared up front, before the Room
// write lands, so the close is idempotent and a row can never leak
// with a stale id. A missing start time closes the row with a 0
// duration instead of leaving it open (the old code returned early
// in that case, leaking the row).
private fun finishCurrentSession() {
    val sessionId = currentSessionId
    val startedAtMs = sessionStartedAtMs
    currentSessionId = null
    sessionStartedAtMs = null
    if (sessionId == null) return
    val endedAtMs = System.currentTimeMillis()
    val durationMs = if (startedAtMs != null) (endedAtMs - startedAtMs).coerceAtLeast(0L) else 0L
    val bytesUp = sessionBytesUp
    val bytesDown = sessionBytesDown
    sessionBytesUp = 0L
    sessionBytesDown = 0L
    scope.launch {
        runCatching {
            dao.finishSession(sessionId, endedAtMs, durationMs, bytesUp, bytesDown)
            dao.pruneOldSessions()
        }
    }
}

// Close the open session row WITHOUT ending the
// connection state: a failover switch to another server ends the old
// server's session here, so the new server's bytes are never
// attributed to the old one. The next markConnected opens a fresh row
// for the new server. No-op when no session is open.
fun closeCurrentSession() {
    finishCurrentSession()
    _snapshot.update { it.copy(connectedSinceMs = null) }
}

fun applyLiveSettings(settings: AppSettings) {
 // MTU is deliberately NOT applied here — it only
 // takes effect on next connect (TUN + bridge + Go tunstack
 // are all sized at connect time), and the Settings screen
 // says so. No auto-reconnect is triggered.

 // The snapshot is not applied on a fresh IO coroutine any
 // more: it becomes the single pending snapshot (replacing any
 // older pending one) and the one drainer applies it in
 // generation order, so an older snapshot can never finish
 // after a newer one and re-apply stale fields. Acceptance is
 // checked atomically with the enqueue under liveSettingsLock:
 // a submission racing a disconnect either lands before the
 // disconnect's invalidation (and is dropped by it) or sees
 // accepting == false / status != CONNECTED and is rejected,
 // exactly like the old early return while not connected. The
 // stored value is unaffected either way; the next connect
 // reads it fresh.
    // Captured before the lock (never call the bridge under it).
    // Callers apply a Psiphon change to the bridge before submitting,
    // so this generation already includes it.
    val psiphonGeneration = bridge.psiphonGeneration()
    synchronized(liveSettingsLock) {
        if (!liveSettingsAccepting ||
            _snapshot.value.status != TunnelStatus.CONNECTED
        ) return
        liveSettingsGeneration++
        pendingLiveSettings = settings
        pendingLiveSettingsGeneration = liveSettingsGeneration
        pendingLiveSettingsPsiphonGeneration = psiphonGeneration
    }
    kickLiveSettingsDrainer()
}

private fun setLiveSettingsAccepting(accepting: Boolean) {
    synchronized(liveSettingsLock) {
        liveSettingsAccepting = accepting
    }
}

// Terminal transition (disconnecting/disconnected/error/hold):
// stop accepting submissions, drop the pending snapshot and bump
// the generation so an apply already in flight stops before its
// next field instead of writing into a dying (or the next)
// session. Never waits for the drainer: at most the one bridge
// setter already past its gate check can still land, and the
// next connect re-applies every live field from the stored
// settings, so that one field cannot survive as stale state.
private fun invalidateLiveSettings() {
    synchronized(liveSettingsLock) {
        liveSettingsAccepting = false
        liveSettingsGeneration++
        pendingLiveSettings = null
    }
}

// Starts the single drainer if there is a pending snapshot and
// the session can take it now. A pending snapshot deferred across
// a (re)connect simply stays pending here; markConnected kicks
// again once the status is CONNECTED.
private fun kickLiveSettingsDrainer() {
    val token = synchronized(liveSettingsLock) {
        if (liveSettingsDrainerActive ||
            pendingLiveSettings == null ||
            !liveSettingsAccepting ||
            _snapshot.value.status != TunnelStatus.CONNECTED
        ) return
        liveSettingsDrainerActive = true
        ++liveSettingsDrainerToken
    }
    val job = scope.launch { drainLiveSettings(token) }
    job.invokeOnCompletion { cause ->
        if (cause == null) return@invokeOnCompletion
 // The drainer was cancelled or failed. If it never ran,
 // its finally never executed either, so clear the guard
 // here (token-checked: a newer drainer must not be
 // disturbed) and restart it, or the newest pending
 // snapshot would be stranded with every later kick
 // seeing a drainer that no longer exists. Not restarted
 // when the manager scope itself is cancelled — the new
 // job would only complete cancelled again and spin.
        val wasCurrent = synchronized(liveSettingsLock) {
            if (liveSettingsDrainerToken != token) {
                false
            } else {
                liveSettingsDrainerActive = false
                true
            }
        }
        if (wasCurrent && scope.isActive) kickLiveSettingsDrainer()
    }
}

// Applies pending snapshots one at a time until none is left or
// the session stops accepting them (deferred across a reconnect,
// or invalidated). Blocking bridge writes only, no suspension
// points: cancellation cannot interrupt a snapshot half-way, and
// the loop re-checks the queue under liveSettingsLock after every
// snapshot, so a submission that arrived while the drainer was
// busy is picked up here, while one that arrives after the final
// check finds the guard cleared and starts a fresh drainer.
private fun drainLiveSettings(token: Long) {
    try {
        while (true) {
            val next = synchronized(liveSettingsLock) {
                val pending = pendingLiveSettings
                if (pending == null ||
                    !liveSettingsAccepting ||
                    _snapshot.value.status != TunnelStatus.CONNECTED
                ) {
                    if (liveSettingsDrainerToken == token) {
                        liveSettingsDrainerActive = false
                    }
                    null
                } else {
                    pendingLiveSettings = null
                    Triple(pendingLiveSettingsGeneration, pending, pendingLiveSettingsPsiphonGeneration)
                }
            } ?: return
            applyLiveSettingsSnapshot(next.first, next.second, next.third)
        }
    } finally {
        synchronized(liveSettingsLock) {
            if (liveSettingsDrainerToken == token) {
                liveSettingsDrainerActive = false
            }
        }
    }
}

// Gate checked before every field of a snapshot (and once after
// the last one). False means: stop applying this snapshot.
// - Superseded or invalidated (a newer generation exists): the
// newer pending snapshot carries every field, so the rest of
// this one is redundant stale state; the drainer applies the
// newer one next, which is what makes the final state newest.
// - A (re)connect started meanwhile (status CONNECTING, or
// CONNECTED with accepting already switched off by
// markConnecting before it published the new status): re-queue
// the whole snapshot so markConnected re-applies it after the
// connect-time bridge writes, instead of losing it or letting
// those writes overwrite it.
// - Any other non-connected status: the session ended without an
// invalidation reaching us first; drop the snapshot (the next
// connect reads the stored settings fresh).
// The check and the bridge write after it are not atomic — no
// lock is held across the write — so one field can still land
// just after a transition; the re-queue/invalidation rules above
// plus the connect-time re-apply of every field bound that to a
// transient single field, never the final state.
private fun shouldApplyLiveSettingsField(
    generation: Long,
    settings: AppSettings,
    psiphonGeneration: Long
): Boolean {
    synchronized(liveSettingsLock) {
        if (generation != liveSettingsGeneration) return false
        val status = _snapshot.value.status
        if (liveSettingsAccepting && status == TunnelStatus.CONNECTED) {
            return true
        }
        if (status == TunnelStatus.CONNECTING ||
            (status == TunnelStatus.CONNECTED && !liveSettingsAccepting)
        ) {
            if (pendingLiveSettings == null) {
                pendingLiveSettings = settings
                pendingLiveSettingsGeneration = generation
                pendingLiveSettingsPsiphonGeneration = psiphonGeneration
            }
        }
        return false
    }
}

private fun applyLiveSettingsSnapshot(
    generation: Long,
    settings: AppSettings,
    psiphonGeneration: Long
) {
 // Same fields, same order as before. Each write is attempted
 // even if an earlier one threw (the old runCatching skipped
 // the rest), so one failing setter cannot keep the remaining
 // newest fields from landing; the first failure is logged.
    val writes: List<() -> Unit> = listOf(
        { bridge.setBandwidthLimit(settings.uploadLimitBps, settings.downloadLimitBps) },
        { bridge.setGeoBypass(settings.iranGeoBypass) },
 // the answer size is stored on the Go tunnel here
 // but only takes effect on the NEXT connect (Soar fixes
 // each path's answer class at path creation) — the log
 // says so instead of claiming it was applied live.
 // (next) the EFFECTIVE value: this network's saved size when
 // there is one, else the global one (as connect and the network
 // test do), so a later scan or network test never reads the
 // global value over this network's.
        { bridge.setMaxAnswer(effectiveMaxAnswer(settings.maxAnswer)) },
 // scan transport — the next scan and the
 // background pool probe pick it up at once.
        { bridge.setScanTransport(settings.scanUdpTcp) },
        { bridge.setBypassDomains(settings.customBypassList) },
 // Psiphon rides the same latest-wins snapshot, so a
 // backup restore while connected applies it live exactly
 // like a Settings tap, and a snapshot deferred across a
 // reconnect lands after the connect-time writes. The Go
 // core no-ops an unchanged choice, so this never restarts
 // a running Psiphon controller by itself. Generation-guarded
 // (see pendingLiveSettingsPsiphonGeneration): skipped when any
 // explicit Psiphon apply happened after this snapshot was
 // submitted, since that newer apply carries the current choice.
        {
            bridge.setPsiphonIfUnchanged(
                psiphonGeneration,
                settings.psiphonEnabled,
                settings.psiphonRegion,
                File(context.filesDir, "psiphon").absolutePath
            )
            Unit
        }
    )
    var failure: Throwable? = null
    for (write in writes) {
        if (!shouldApplyLiveSettingsField(generation, settings, psiphonGeneration)) return
        try {
            write()
        } catch (e: CancellationException) {
 // Never swallow cancellation, but do not lose the
 // newest snapshot to it either: re-queue it (unless a
 // newer one is already pending) and let the drainer's
 // completion handler restart the drain.
            synchronized(liveSettingsLock) {
                if (generation == liveSettingsGeneration &&
                    pendingLiveSettings == null
                ) {
                    pendingLiveSettings = settings
                    pendingLiveSettingsGeneration = generation
                    pendingLiveSettingsPsiphonGeneration = psiphonGeneration
                }
            }
            throw e
        } catch (e: Throwable) {
            if (failure == null) failure = e
        }
    }
 // A transition during the last write re-queues (reconnect) or
 // supersedes (newer snapshot) the whole snapshot, so it is
 // re-applied after the connect-time writes / by the newer
 // snapshot instead of being logged as the final state.
    if (!shouldApplyLiveSettingsField(generation, settings, psiphonGeneration)) return
    val error = failure
    if (error != null) {
        runCatching {
            logStore.warn("TunnelManager", "Failed to apply live settings: ${error.message}")
        }
    } else {
        runCatching {
            logStore.info("TunnelManager", "Applied live routing and bandwidth settings; DNS answer size applies on next connect")
        }
    }
}

suspend fun testServer(server: ServerEntity): Result<Pair<Long, String>> = withContext(Dispatchers.IO) {
    runCatching {
        val settings = settingsRepo.current()
        val probeBridge = CoreTunnelBridge()
        val resolvers = resolveListForSettings(settings)
        val discovery = isDiscoveryEnabled(settings)
 // Network mode with no network DNS: fail instead of letting the
 // core substitute the bundled list for an empty explicit list.
        if (settings.discoveryMode == DiscoveryMode.NETWORK && resolvers.isEmpty()) {
            throw IllegalStateException("No network DNS available (Network mode)")
        }
        logStore.info("ServerTest", "Testing ${server.name} (${server.zone})")

        try {
 // the probe tunnel follows the Diagnostic
 // logs setting too, so its dial errors carry no
 // destinations while the switch is off.
 // This probe uses its own bridge instance, so a fixed
 // non-zero owner is enough for the session-ownership API.
            val probeOwner = 1L
            probeBridge.beginSession(probeOwner)
            probeBridge.setDiagnosticLogging(settings.diagnosticLogsEnabled)
 // (next) same per-network override as connect: settings the
 // user saved for this network win over the global ones.
            val saved = networkSettings.get(currentNetworkKeyForTest())
            probeBridge.setMaxAnswer(saved?.maxAnswer ?: settings.maxAnswer)
            val probeStarted = probeBridge.start(
                owner = probeOwner,
                zone = server.zone,
                serverKeyB64 = server.publicKeyB64,
                resolvers = resolvers,
                discoveryEnabled = discovery,
                country = settings.discoveryCountry,
                tcpMode = saved?.tcpOn ?: settings.tcpMode
            )
            if (!probeStarted) {
                throw IllegalStateException("probe tunnel superseded")
            }
 // Health check (dial-based): confirms the tunnel works
 // at all. test() only opens a stream on an established
 // session, so its ~1ms is NOT a real latency — it is
 // kept for connectivity only, never displayed. -1
 // means the dial failed, so the server is unhealthy.
            val dialRtt = probeBridge.test()
            if (dialRtt < 0L) {
                throw IllegalStateException("dial failed")
            }
 // Real latency the SAME generate_204
 // probe the Home card shows, so the server badge and
 // the Home latency are comparable numbers. Falls back
 // to the dial RTT (labelled "dial" on the badge) when
 // generate_204 fails but the dial worked.
            val latency204 = probeBridge.testLatency()
            val (rtt, probe) = if (latency204 > 0L) {
                latency204 to "204"
            } else {
                dialRtt to "dial"
            }
            val stats = probeBridge.stats()
 // Server IP from the Go core only (it resolves the
 // zone through the tunnel). No system-DNS fallback
 // (removed an older build): a direct lookup would leave the
 // tunnel and leak the server zone. Blank when Go has
 // not resolved it yet — the RTT is what matters here.
            val ip = stats.serverIp
            dao.updateServerTestResult(
                id = server.id,
                latencyMs = rtt,
                latencyProbe = probe,
                healthy = true,
                serverIp = ip,
                testedAtMs = System.currentTimeMillis()
            )
            logStore.info("ServerTest", "${server.name}: ${rtt}ms ($probe, $ip)")
            rtt to ip
        } catch (e: Throwable) {
            dao.updateServerTestResult(
                id = server.id,
                latencyMs = null,
                healthy = false,
                serverIp = server.lastServerIp,
                testedAtMs = System.currentTimeMillis()
            )
            logStore.error("ServerTest", "${server.name} failed: ${e.message}")
            throw e
        } finally {
            probeBridge.stop(1L)
        }
    }
}

// Resolver Discovery only Built-in or Custom, no
// on/off toggle and no country field. The Go core maps the pair:
// - Built-in + remembered pool -> the top SEED_COUNT (Model A fast
// reconnect, an older build): the tunnel starts from paths known healthy
// instead of re-scanning the whole bundled list. The rest of the
// pool goes as Discovery candidates (candidateListForSettings);
// the background probe loop gets the whole pool
// (probeListForSettings).
// - Built-in, no remembered list -> empty list: the tunnel
// client uses its bundled Iranian resolvers via discovery
// (one full scan, then the result is remembered).
// - Custom -> the user's own resolvers (normalized,
// comma-separated) only; discovery is off so the bundled
// list is not added.
fun resolveListForSettings(settings: AppSettings): List<String> {
    return when (settings.discoveryMode) {
        DiscoveryMode.BUILTIN -> rememberedAddrs.take(ResolverHealthStore.SEED_COUNT)
 // like Built-in — start from this list's
 // verified pool when it has one (the rest of the list goes to
 // the core as user candidates, see userCandidatesForSettings);
 // with no pool yet, the whole list as before.
 // Network mode: the same, with the live network DNS as the list
 // (the pool holds the ones a scan or session verified on it).
        DiscoveryMode.CUSTOM, DiscoveryMode.IMPORT, DiscoveryMode.NETWORK -> {
            val pool = rememberedFor(settings)
            if (pool.isNotEmpty()) pool.take(ResolverHealthStore.SEED_COUNT)
            else modeResolverList(settings)
        }
    }
}

// Custom / Import with a verified pool — the rest of
// the pool first, then the user's whole list (raw entries; the Go core
// expands ranges and drops what is already a seed), vetted by Soar
// Discovery like the Built-in candidates, but with no bundled list.
// Empty (feature off) when the mode is Built-in or the list has no
// pool yet.
fun userCandidatesForSettings(settings: AppSettings): List<String> {
    if (settings.discoveryMode == DiscoveryMode.BUILTIN) return emptyList()
    val pool = rememberedFor(settings)
    if (pool.isEmpty()) return emptyList()
    if (settings.discoveryMode == DiscoveryMode.NETWORK) {
 // Network mode: the network DNS not already a seed (compared by
 // address: the pool is in the core's spelling, the list in
 // Android's), so Soar vets the ones that did not answer yet.
        val seeds = pool.take(ResolverHealthStore.SEED_COUNT).map { resolverHostKey(it) }.toSet()
        return pool.drop(ResolverHealthStore.SEED_COUNT) +
            networkModeResolvers().filter { resolverHostKey(it) !in seeds }
    }
    return pool.drop(ResolverHealthStore.SEED_COUNT) + normalizeResolvers(settings.userResolvers().joinToString(","))
}

// the rest of the remembered pool (pool minus the
// fast-start seed), quality-ordered — the Soar client vets them as
// Discovery candidates at connect and keeps Want=24 healthy,
// replacing dead ones itself. Custom mode has no pool: empty.
fun candidateListForSettings(settings: AppSettings): List<String> {
    return when (settings.discoveryMode) {
        DiscoveryMode.BUILTIN -> rememberedAddrs.drop(ResolverHealthStore.SEED_COUNT)
        DiscoveryMode.CUSTOM, DiscoveryMode.IMPORT, DiscoveryMode.NETWORK -> emptyList()
    }
}

// the list the Go core's 30s loop re-probes — the
// whole pool in Built-in mode (it rotates 16 per round), the
// user's own resolvers in Custom mode (unchanged).
fun probeListForSettings(settings: AppSettings): List<String> {
    return when (settings.discoveryMode) {
        DiscoveryMode.BUILTIN -> rememberedAddrs
 // the pool when there is one, like Built-in.
        DiscoveryMode.CUSTOM, DiscoveryMode.IMPORT, DiscoveryMode.NETWORK -> {
            val pool = rememberedFor(settings)
            if (pool.isNotEmpty()) pool
            else modeResolverList(settings)
        }
    }
}

// hand the probe list to the Go core and remember what
// was handed, so the merge can tell evicted resolvers apart.
fun handProbeList(addrs: List<String>) {
    lastHandedProbeAddrs = addrs.toSet()
    bridge.setHealthyProbeResolvers(addrs)
}

// (next) Called by the service at connect with the settings the
// session starts from: Custom / Import pin the pool of that list (see
// sessionPoolStore); every other mode clears the pin.
// (next, an older build) Every mode is pinned now: a Built-in or Network
// session used to write its live resolvers into the pool of whatever tab
// was chosen later (Import, Custom, Network) while still connected.
// Network keeps following the network, so only its mode is pinned and
// the store is resolved per write (sessionTargetStore).
fun pinSessionPool(settings: AppSettings) {
    sessionPoolMode = settings.discoveryMode
    sessionPoolStore = when (settings.discoveryMode) {
        DiscoveryMode.CUSTOM, DiscoveryMode.IMPORT -> poolStore(settings)
        DiscoveryMode.BUILTIN -> healthStore
        DiscoveryMode.NETWORK -> null
    }
}

// (next) The pool this connected session writes into, or null when no
// session was pinned (nothing is written then).
private fun sessionTargetStore(): ResolverHealthStore? = when (sessionPoolMode) {
    null -> null
    DiscoveryMode.NETWORK -> ResolverHealthStore.forMode(
        context.applicationContext, DiscoveryMode.NETWORK, emptyList(), currentNetworkKeyForTest()
    )
    else -> sessionPoolStore
}

// (next) Custom / Import Clear: forget every saved scan result of
// [mode] (all its lists), and the displayed scan counts. No-op for
// Built-in and Network.
suspend fun clearListModePools(mode: DiscoveryMode) {
    if (mode != DiscoveryMode.CUSTOM && mode != DiscoveryMode.IMPORT) return
    val store = ResolverHealthStore.forMode(context.applicationContext, mode, emptyList())
    runCatching { store.clearModePools() }
        .onFailure { logStore.warn("TunnelManager", "Failed to clear saved resolvers: ${it.message}") }
    val prefix = if (mode == DiscoveryMode.CUSTOM) "custom#" else "import#"
    if (rememberedStoreId.startsWith(prefix)) {
        rememberedAddrs = emptyList()
        rememberedCacheExpiresAtMs = 0L
    }
    if (sessionPoolStore?.id?.startsWith(prefix) == true) sessionPoolStore = null
    forgetCompletedScan(prefix)
    clearScanResults()
}

// Discovery is on for Built-in (bundled list) and off for
// Custom (only the field's resolvers). The stored
// discoveryEnabled flag is legacy — the UI always saves true
// now — so the mode, not the flag, decides.
fun isDiscoveryEnabled(settings: AppSettings): Boolean =
    settings.discoveryMode == DiscoveryMode.BUILTIN

// + run a one-off full
// resolver scan — the ONLY full scan; connects never trigger
// one. Non-blocking: the Go core runs it in a goroutine and
// Stats() reports scanRunning while it runs. Safe to call while
// disconnected (the bridge creates a tunnel object if needed).
// Before starting, the probe list is set from the current
// settings: a fresh tunnel object has an empty probe list (only
// Start sets it), so without this the scan would be a no-op
// when disconnected. Custom mode scans only the user's
// resolvers; Built-in mode passes an empty list with discovery
// on and the Go side uses the bundled list.
// Completion is watched here, by polling bridge.stats()
// directly — it reads the Go Stats synchronously and works
// while disconnected, unlike the snapshot stats loop. The
// scan starts in a goroutine, so the first reads may still say
// false: wait up to 5s for it to be observed running, then
// until it stops, with a 240s cap so the state never sticks
// if the scan never starts or never reports back. (240s covers
// an older build worst case: 2,486 resolvers / 32 concurrent x 2s
// per-probe deadline is ~2.5 min for stage 1, plus up to 15s
// for the stage-2 Soar vetting.)
fun testResolvers() {
    if (_testScanRunning.value) return
    launchFullScan(manual = true)
}

// run a full resolver scan. A manual scan (the Scan
// button) clears the previous results, sets _testScanRunning and
// pushes live progress into the snapshot; a silent background
// scan does none of that — it only refreshes the pool via
// refreshStatsAfterScan at the end. A manual scan cancels a
// running background one (same job slot).
private fun launchFullScan(manual: Boolean) {
    scanStopRequested.set(false)
    if (manual) {
 // clear the previous scan's results up
 // front, so a new scan never shows stale numbers from the
 // last one (e.g. a Custom scan showing the Built-in
 // scan's Tested/Responding while its own list is empty).
        clearScanResults()
        _testScanRunning.value = true
    }
    testScanJob?.cancel()
    testScanJob = scope.launch {
        val startedAtMs = System.currentTimeMillis()
        var handedToCore = false
        var scanStore: ResolverHealthStore? = null
 // The network this scan runs on, captured with the
 // store pin: its results are filed under this network even
 // if the user switches Wi-Fi while the scan runs.
        var scanNetworkKey: String? = null
        try {
            runCatching {
                val settings = settingsRepo.current()
 // (next) The scan's results land in the pool of the list
 // it scans, pinned here: a list edited while the scan runs
 // never receives them, and the old list never does either.
                scanNetworkKey = currentNetworkKeyForTest()
                scanStore = poolStore(settings)
                if (manual) _scanOwnerId.value = scanStore?.id
 // (next) Custom / Import, like Built-in: a manual scan of
 // a new list (typed or imported) first deletes the saved
 // results of the previous list, silently. Re-scanning the
 // same list keeps its pool and merges into it.
                if (manual &&
                    (settings.discoveryMode == DiscoveryMode.CUSTOM || settings.discoveryMode == DiscoveryMode.IMPORT)
                ) {
                    runCatching { scanStore?.dropOtherListsOfMode() }
                        .onFailure { logStore.warn("TunnelManager", "Failed to drop previous list's resolvers: ${it.message}") }
                }
                val discovery = isDiscoveryEnabled(settings)
                val resolversCsv = if (discovery) {
                    ""
                } else {
 // Network mode: the live network DNS only (an empty
 // list makes the scan a no-op — never the bundled list).
                    modeResolverList(settings).joinToString(",")
                }
                if (settings.discoveryMode == DiscoveryMode.NETWORK) {
                    val n = if (resolversCsv.isEmpty()) 0 else resolversCsv.split(",").size
                    if (n == 0) {
                        logStore.warn("TunnelManager", "Network DNS mode: no network DNS available to scan")
                    } else {
                        logStore.info("TunnelManager", "Network DNS mode: scanning $n network DNS")
                    }
                }
 // hand the selected server's credentials
 // to the scan's stage-2 vetting, so it can Soar-vet
 // its responders even before the first connect in
 // this app session (the Go core used to get them
 // only from Start()). No active server → clear the
 // stored credentials, so the scan cannot vet against
 // a previous server's zone/key .
                runCatching {
                    val activeId = settings.activeServerId
                    val active = if (activeId != null) dao.getServerById(activeId) else null
                    if (active != null) {
                        bridge.setVetCredentials(
                            active.zone,
                            active.publicKeyB64,
                            settings.discoveryCountry,
                            settings.tcpMode
                        )
                    } else {
                        bridge.setVetCredentials("", "", "", settings.tcpMode)
                    }
                }
                bridge.setProbeResolvers(resolversCsv, discovery)
 // scan over UDP or UDP + TCP (Settings).
 // auto-enable UDP+TCP for THIS scan
 // only when the stored pool already proves TCP-only
 // resolvers exist on this network — a stored
 // transport=="tcp" entry means UDP never answered
 // there, so a UDP-only scan would miss it. The
 // Settings toggle is NEVER written (no
 // setScanUdpTcp call): the stored OFF value still
 // applies on the next connect / live apply.
                val scanUdpTcp = settings.scanUdpTcp || runCatching {
 // this mode's own pool.
                    poolStore(settings).load().any { it.transport == "tcp" }
                }.getOrDefault(false)
                if (scanUdpTcp && !settings.scanUdpTcp) {
                    logStore.info("TunnelManager", "Scan transport: UDP+TCP for this scan (stored TCP-only resolvers found)")
                }
                bridge.setScanTransport(scanUdpTcp)
 // Stop tapped during preparation: never hand the
 // scan to the core at all.
                if (!scanStopRequested.get()) {
                    handedToCore = true
                    bridge.testResolvers()
 // Stop may have landed while the core was
 // starting and before its cancel func was
 // registered; repeat it now that it exists.
                    if (scanStopRequested.get()) bridge.stopScan()
                }
            }.onFailure {
                logStore.warn("TunnelManager", "Test resolvers failed: ${it.message}")
            }
            var sawRunning = runCatching { bridge.stats().scanRunning }.getOrDefault(false)
            while (
                isActive && !sawRunning && !scanStopRequested.get() &&
                System.currentTimeMillis() - startedAtMs < 5_000L
            ) {
                delay(200L)
                sawRunning = runCatching { bridge.stats().scanRunning }.getOrDefault(false)
            }
 // an empty probe list (e.g. a Custom
 // range too large to scan) makes the core's
 // TestResolvers a no-op, so scanRunning never goes
 // true — do not sit in the polling loop showing a
 // fake running scan. sawRunning stays false and the
 // refresh below lands the (empty) result at once.
            while (isActive && sawRunning && System.currentTimeMillis() - startedAtMs < 240_000L) {
                delay(1000L)
                val polled = runCatching { bridge.stats() }.getOrNull()
                sawRunning = polled?.scanRunning ?: false
 // Live scan progress for the stepper: the snapshot
 // stats loop only runs while connected, so push the
 // scan fields here (1s cadence, scan fields only)
 // so "tested X / total" moves while a disconnected
 // scan runs. Harmless while connected — the stats
 // loop writes the same fresh values.
                if (polled != null && manual) {
                    _snapshot.update { current ->
                        current.copy(
                            stats = current.stats.copy(
                                scanRunning = polled.scanRunning,
                                scanPaused = polled.scanPaused,
                                testedResolvers = polled.testedResolvers,
                                respondingResolvers = polled.respondingResolvers,
                                verifiedCount = polled.verifiedCount,
                                scanVerifiedCount = polled.scanVerifiedCount,
                                scanVerifiedResolvers = polled.scanVerifiedResolvers,
                                totalResolvers = polled.totalResolvers
                            )
                        )
                    }
                }
            }
            if (!sawRunning) {
                if (handedToCore) {
                    refreshStatsAfterScan(scanStore, scanNetworkKey)
                    if (manual) recordCompletedScan(scanStore)
                } else if (manual) {
 // Stopped during preparation: the core never
 // ran this scan, so its stats still describe
 // the previous one — keep the cleared counts
 // instead of resurrecting them.
                    clearScanResults()
                }
            } else {
                logStore.warn("TunnelManager", "Test resolvers timed out after 240s")
 // (an older build review fix S6): the timeout path used
 // to skip the refresh entirely — a scan that finished
 // its vetting but never reported scanRunning=false
 // lost its pool save and its live feed. Land whatever
 // the core has.
                refreshStatsAfterScan(scanStore, scanNetworkKey)
                if (manual) recordCompletedScan(scanStore)
            }
        } finally {
            if (manual) {
                _testScanRunning.value = false
                _scanOwnerId.value = null
            }
        }
    }
}

// silent background re-scan. Runs only in Built-in
// mode, only when the pool is thin (fewer than the ladder
// threshold, 32-64 fresh entries) or stale (not
// refreshed in 7 days), at most once a day, never while a manual
// scan runs, and only when the tunnel is disconnected or the app
// is backgrounded and charging — never while the user is watching
// a live session.
private fun maybeBackgroundRescan() {
    if (_testScanRunning.value || testScanJob?.isActive == true) return
    scope.launch {
        runCatching {
            val settings = settingsRepo.current()
            if (settings.discoveryMode != DiscoveryMode.BUILTIN) return@runCatching
            val checkNetworkKey = currentNetworkKeyForTest()
            val fresh = healthStore.load(checkNetworkKey)
            val lastTest = healthStore.lastTestMs()
            val nowMs = System.currentTimeMillis()
 // adapt the thin-pool threshold (32-64)
 // and the re-scan interval (12-48h) to the pool's
 // health, recomputed on every check (at most once a
 // minute) — pure locals, no restart. A critically thin
 // pool or a near-failed last scan raises the threshold
 // to 64 and shortens the interval to 12h so the pool
 // refills sooner; a healthy pool lowers the threshold
 // to 32 (BACKGROUND_RESCAN_MIN_FRESH: SEED_COUNT + an
 // 8-entry candidate bench, review fix S5) and lengthens
 // the interval to 48h so the radio stays quiet. The
 // yield is the last scan's responding/tested from the
 // snapshot (the Go core keeps the last scan's counts in
 // Stats); tested < 100 means no usable scan on record
 // (e.g. a tiny custom scan), so the yield is assumed
 // healthy and the pool size alone drives the ladder.
            val lastStats = _snapshot.value.stats
            val lastYield = if (lastStats.testedResolvers >= 100) {
                lastStats.respondingResolvers.toDouble() / lastStats.testedResolvers.toDouble()
            } else {
                1.0
            }
            val poolCritical = fresh.size < ResolverHealthStore.SEED_COUNT
            val poolLow = fresh.size < BACKGROUND_RESCAN_LOW_FRESH
            val yieldPoor = lastYield < 0.05
            val yieldWeak = lastYield < 0.2
            val rescanMinFresh = when {
                poolCritical || yieldPoor -> 64
                poolLow || yieldWeak -> BACKGROUND_RESCAN_LOW_FRESH
                else -> BACKGROUND_RESCAN_MIN_FRESH
            }
            val rescanIntervalMs = when {
                poolCritical || yieldPoor -> 12L * 60L * 60L * 1000L
                poolLow || yieldWeak -> 24L * 60L * 60L * 1000L
                else -> 48L * 60L * 60L * 1000L
            }
            val thin = fresh.size < rescanMinFresh
            val stale = nowMs - lastTest > ResolverHealthStore.STALE_AFTER_MS
            if (!thin && !stale) return@runCatching
            val lastBg = healthStore.lastBackgroundScanMs()
            if (nowMs - lastBg < rescanIntervalMs) return@runCatching
            val connected = _snapshot.value.status == TunnelStatus.CONNECTED
            if (connected && (ForegroundTracker.isForeground || !isCharging(context))) return@runCatching
 // An active server is needed for stage-2 vetting.
            val activeId = settings.activeServerId
            val active = if (activeId != null) dao.getServerById(activeId) else null
            if (active == null) return@runCatching
 // The pool judged above belongs to checkNetworkKey;
 // if the network changed during the check, that verdict
 // says nothing about the new network's pool.
            if (currentNetworkKeyForTest() != checkNetworkKey) return@runCatching
            healthStore.markBackgroundScan(nowMs)
            logStore.info("TunnelManager", "Background re-scan: pool thin=$thin stale=$stale (${fresh.size} fresh, threshold=$rescanMinFresh, interval=${rescanIntervalMs / 3600000L}h, yield=${"%.2f".format(lastYield)})")
            launchFullScan(manual = false)
        }.onFailure {
            logStore.warn("TunnelManager", "Background re-scan check failed: ${it.message}")
        }
    }
}

// true when the device is on external power, via the
// sticky battery intent (no permission, works on all API levels).
private fun isCharging(context: Context): Boolean {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
    return plugged != 0 && plugged != -1
}

// stop / pause / resume a running full scan, from the
// Home Stop pill and the Settings Stop / Pause / Resume buttons.
// Stop delegates to the Go core and also sets scanStopRequested,
// so a Stop tapped during scan preparation prevents the scan
// from starting at all. It does NOT cancel the polling job
// above — the Go scan winds down within ~2s (in-flight probes
// finish), the poll observes scanRunning go false, and
// refreshStatsAfterScan fetches the partial results, so the user
// sees what the scan found before it stopped. Stop wins over a
// paused scan too.
fun stopScan() {
    scanStopRequested.set(true)
    bridge.stopScan()
}

fun pauseScan() {
    bridge.pauseScan()
}

fun resumeScan() {
    bridge.resumeScan()
}

// clear the displayed scan results (counts).
// Called when the resolver mode changes (Built-in <-> Custom),
// so a scan's results never linger under the other mode's
// heading, and from testResolvers() via the same clearing at
// scan start.
// (next) Keeps the final counts of a finished manual scan for the tab
// (pool) it scanned; a scan stopped during preparation records nothing.
private fun recordCompletedScan(store: ResolverHealthStore?) {
    val id = store?.id ?: return
    val st = runCatching { bridge.stats() }.getOrNull() ?: return
    val scan = CompletedScan(
        ownerId = id,
        testedResolvers = st.testedResolvers,
        totalResolvers = st.totalResolvers,
        respondingResolvers = st.respondingResolvers,
        scanVerifiedCount = st.scanVerifiedCount
    )
    val kind = scanKind(id)
    _lastScans.update { it + (kind to scan) }
    saveCompletedScan(kind, scan)
}

// (next) Forget the finished-scan record (Custom / Import Clear).
fun forgetCompletedScan(prefix: String) {
    val kind = scanKind(prefix)
    if (_lastScans.value.containsKey(kind)) {
        _lastScans.update { it - kind }
        saveCompletedScan(kind, null)
    }
}

fun clearScanResults() {
    _snapshot.update { current ->
        current.copy(
            stats = current.stats.copy(
                testedResolvers = 0,
                respondingResolvers = 0,
                verifiedCount = 0,
                scanVerifiedCount = 0,
                scanVerifiedResolvers = emptyList()
            )
        )
    }
}

// stats refresh after a Test scan finishes.
// Pulls the final counts straight from the Go core and syncs
// the verified list, so the results show immediately instead
// of waiting for the next connected stats tick. Only the
// scan-result fields are copied into the snapshot — the live
// latency, speeds and session byte totals stay the stats
// loop's own values.
// the scan now vets its own responders (stage 2),
// so the remembered list updates from the SCAN's verified
// list — not only from the live client's paths, and NOT only
// while connected: a disconnected scan's vetted list syncs
// into the pool too (the live client's verified list is the
// one that is empty while disconnected, by design).
// syncVerifiedResolvers below is given the scan's list when
// it is non-empty.
private fun refreshStatsAfterScan(store: ResolverHealthStore? = null, networkKey: String? = currentNetworkKeyForTest()) {
    val stats = runCatching { bridge.stats() }.getOrNull() ?: return
    if (stats.scanVerifiedResolvers.isNotEmpty()) {
        syncVerifiedResolvers(stats.copy(verifiedResolvers = stats.scanVerifiedResolvers, verifiedCount = stats.scanVerifiedCount), immediate = true, store = store, networkKey = networkKey)
 // Live candidate feed: the scan just
 // Soar-verified resolvers the running session has never
 // tried — hand them to the client, so Discovery vets them
 // instead of waiting for the next connect. The Go side
 // dedups against its paths and queued candidates, and the
 // fed candidates jump the unconsumed queue — but Discovery
 // only vets them while healthy < Want, at its configured
 // pace (review fix S7: not "at once"). Session-only network
 // resolvers must never enter the client this way (same
 // exclusion as the pool sync). Safe while disconnected:
 // the Go side stages them for the next Start (review fix S6).
        val sessionOnly = stats.networkResolvers.toSet()
        bridge.addDiscoveryCandidates(stats.scanVerifiedResolvers.map { it.addr }.filter { it !in sessionOnly })
    } else {
 // (next) The scan verified nothing: its pool gets nothing. The
 // live session's paths go only to the session's own pool.
        syncVerifiedResolvers(stats, immediate = true)
    }
    _snapshot.update { current ->
        current.copy(
            stats = current.stats.copy(
                respondingResolvers = stats.respondingResolvers,
                verifiedResolvers = stats.verifiedResolvers,
                verifiedCount = stats.verifiedCount,
                scanVerifiedResolvers = stats.scanVerifiedResolvers,
                scanVerifiedCount = stats.scanVerifiedCount,
                healthyResolvers = stats.healthyResolvers,
                totalResolvers = stats.totalResolvers,
                testedResolvers = stats.testedResolvers,
                scanRunning = false
            )
        )
    }
}

// + remember the Soar-verified
// resolvers. ONLY the verified list ever enters the memory —
// the plain-DNS "responding" count never does. The sync MERGES:
// the live verified set joins the stored pool, so a resolver that
// drops out of the live set is NOT forgotten — it stays until the
// 30s loop evicts it (3 missed probes) or it goes stale (7 days).
// Built-in mode only: Custom-mode paths are the user's own
// resolvers, not the built-in pool. Compared as addr -> (rttMs,
// loss), so a re-scan returning the same resolvers with changed
// loss still reaches the store (an older build review fix B1); a
// tick whose values did not change does not rewrite it. (Live
// RTTs drift, so the merge runs often while connected — the
// 30s debounce below still bounds the DataStore writes.)
// Shared by the connected stats loop and the post-scan refresh.

// Debounced: from the stats loop the pool is
// written at most once per POOL_WRITE_MIN_INTERVAL_MS (path
// suspensions flap the verified set); a change inside the window is
// parked and written when it ends (flushPendingPoolWriteIfDue) or on
// disconnect (flushPendingPoolWrite). immediate = true (after a scan)
// writes at once.
// (next) [store]: the pool to write (a scan passes the pool of the list
// it scanned); null = the session's pinned pool, else the current one.
private fun syncVerifiedResolvers(
    stats: TunnelStats,
    immediate: Boolean = false,
    store: ResolverHealthStore? = null,
 // Captured by the caller at verification time (scan
 // start / stats tick): never re-read at write time.
    networkKey: String? = currentNetworkKeyForTest()
) {
    val target = store ?: sessionTargetStore() ?: return
 // the network's own DNS servers are session-only
 // resolvers (Tunnel.SetNetworkResolvers) — they must never enter the
 // stored pool, which is shared across networks (the global pool) and
 // outlives this network. The core lists them in Stats().
    val sessionOnly = stats.networkResolvers.toSet()
    val verifiedLive = stats.verifiedResolvers.filter { it.addr !in sessionOnly }
    val verifiedSnapshot = verifiedLive.associate { it.addr to (it.rttMs to it.loss) }
    val probeAddrs = stats.probeResolvers.toSet()
    if (verifiedSnapshot.isEmpty() ||
        (verifiedSnapshot == lastSyncedVerifiedSnapshot && probeAddrs == lastSeenProbeAddrs)
    ) return
    lastSyncedVerifiedSnapshot = verifiedSnapshot
    lastSeenProbeAddrs = probeAddrs
    val nowMs = SystemClock.elapsedRealtime()
    if (!immediate && lastPoolWriteMs != 0L && nowMs - lastPoolWriteMs < POOL_WRITE_MIN_INTERVAL_MS) {
        pendingPoolWrite.set(PendingPoolWrite(verifiedLive, probeAddrs, target, networkKey))
        return
    }
    pendingPoolWrite.set(null)
    lastPoolWriteMs = nowMs
    writeVerifiedPool(verifiedLive, probeAddrs, target, networkKey)
}

// Writes a parked pool change once its window has passed.
private fun flushPendingPoolWriteIfDue() {
    if (pendingPoolWrite.get() == null) return
    val nowMs = SystemClock.elapsedRealtime()
    if (nowMs - lastPoolWriteMs < POOL_WRITE_MIN_INTERVAL_MS) return
    val pending = pendingPoolWrite.getAndSet(null) ?: return
    lastPoolWriteMs = nowMs
    writeVerifiedPool(pending.verifiedLive, pending.probeAddrs, pending.store, pending.networkKey)
}

// Writes a parked pool change now (disconnect / error).
private fun flushPendingPoolWrite() {
    val pending = pendingPoolWrite.getAndSet(null) ?: return
    lastPoolWriteMs = SystemClock.elapsedRealtime()
    writeVerifiedPool(pending.verifiedLive, pending.probeAddrs, pending.store, pending.networkKey)
}

private fun writeVerifiedPool(
    verifiedLive: List<VerifiedResolver>,
    probeAddrs: Set<String>,
    store: ResolverHealthStore?,
    networkKey: String?
) {
    scope.launch { writeVerifiedPoolNow(verifiedLive, probeAddrs, store, networkKey) }
}

private suspend fun writeVerifiedPoolNow(
    verifiedLive: List<VerifiedResolver>,
    probeAddrs: Set<String>,
    pinned: ResolverHealthStore? = null,
    networkKey: String? = currentNetworkKeyForTest()
) {
    runCatching {
 // every mode keeps a pool now — Custom and
 // Import write their own (per list), never Built-in's.
 // (next) A pinned pool (the scanned list's, or the session's)
 // that is no longer the chosen list's (the list was edited,
 // replaced or the mode changed meanwhile) is not written at all:
 // its resolvers belong to a list the user left, and writing them
 // would also drop the new list's pool (dropOtherLists).
        val store = poolStore(settingsRepo.current())
        if (pinned == null) {
            logStore.info("TunnelManager", "Resolver pool not saved: no scan or session pool")
            return@runCatching
        }
 // (next) Built-in and Network pools belong to no list: a session
 // or scan of them still saves into its own pool after the user
 // moves to another tab. A Custom / Import pin must still be the
 // chosen list's pool.
        val listPin = pinned.id.startsWith("custom#") || pinned.id.startsWith("import#")
        if (listPin && pinned.id != store.id) {
            logStore.info("TunnelManager", "Resolver pool not saved: the list changed since this scan or session started")
            return@runCatching
        }
        val nowMs = System.currentTimeMillis()
 // Evicted by the 30s loop since the last handoff: in
 // the handed set but no longer in the core's probe
 // list. They leave the pool here — the loop's 3-miss
 // verdict is the pool's death path (staleness is the
 // backstop for entries the loop never re-probes). An
 // empty probe list means the core predates the field
 // (or never received a list): evict nothing.
        val evicted = if (probeAddrs.isNotEmpty() && (sessionTargetStore()?.id ?: pinned.id) == pinned.id) {
            lastHandedProbeAddrs - probeAddrs
        } else {
            emptySet()
        }
 // merged into the global pool AND the current
 // network's own pool (carrier MCC-MNC / hashed Wi-Fi id).
 // Rows with a 0 ping (saved by pre-fix builds: a
 // verified path that never produced a measurable answer
 // time) are dropped by the store. The returned list is
 // the effective pool: this network's, else the global.
 // (next) Written into the pinned pool (the scanned list's or the
 // session's), never into the pool of the tab shown now.
        val merged = pinned.mergeVerified(
            verified = verifiedLive.map { v -> RememberedResolver(v.addr, v.rttMs, nowMs, v.transport, loss = v.loss) },
            evicted = evicted,
            networkKey = networkKey
        )
        val mergedAddrs = merged.map { it.addr }
 // The in-memory cache and the core's probe list are
 // the CURRENT network's: a write for a network the user
 // already left updates that network's stored pool only.
        val sameNetwork = networkKey == currentNetworkKeyForTest()
        if (sameNetwork && pinned.id == store.id) {
            rememberedAddrs = mergedAddrs
            rememberedStoreId = store.id
            rememberedCacheExpiresAtMs = poolCacheExpiryMs(merged, nowMs)
        }
 // Hand the pool to the Go core when it changed, so its
 // 30s loop rotates over the fresh pool. (The old code
 // handed the list on every sync — that reset the loop's
 // miss counters and rotation cursor each time.) (next) Only
 // the running session's own pool goes to the core.
        val sessionId = sessionTargetStore()?.id
        if (sameNetwork && (sessionId == null || pinned.id == sessionId) && mergedAddrs.toSet() != lastHandedProbeAddrs) {
            handProbeList(mergedAddrs)
        }
    }.onFailure {
        logStore.warn("TunnelManager", "Failed to save healthy resolvers: ${it.message}")
    }
}

// no system-DNS fallback for the server IP. The old
// resolveServerIpFallback did a direct InetAddress lookup outside
// the tunnel, leaking the server zone to the system resolver.
// The Go core resolves the zone through the tunnel; the IP stays
// blank until it does, and the status card shows just the name
// meanwhile.

private fun startStatsLoop(serverId: Long, initialIp: String, zone: String) {
 // Built LAZY, then swapped in under statsJobLock and
 // only then started, so the new loop never runs unregistered.
    val newJob = scope.launch(start = CoroutineStart.LAZY) {
 // The Go core resolves the server IP asynchronously (NS
 // lookup), so stats.serverIp is usually blank on the first
 // ticks. Keep retrying the zone A-lookup until an IP is
 // found and cache it, so the status card shows the server
 // IP even if the Go resolution is slow or fails.
        var effectiveIp = initialIp
        var tick = 0
 // DIAGNOSTIC last [Streams] log time, so the
 // live stream count is logged every 20s, not every tick.
 // Written by the latency-ping child job and read by the loop;
 // AtomicLong so the cross-coroutine access is safe.
        val liveLatencyMs = AtomicLong(0L)
 // one latency ping at a time. testLatency()
 // is a blocking Go call (its own 15s HTTP timeout); a
 // stalled tunnel used to let a new ping launch every 30s
 // while the old ones were still stuck, each holding a Go
 // stream toward the 256 cap. A ping already in flight is
 // skipped, and the wait is bounded at 30s in Kotlin so a
 // stuck ping can never wedge the guard itself. The child
 // job belongs to this stats loop, so it dies on disconnect.
 // Home latency re-ping interval (was 30s).
 // a var — launchLatencyPing backs it off to
 // 60s while the latency is stable, back to 10s on a jump.
 // Declared before launchLatencyPing: its child job reads
 // and writes it, and a lambda may not reference a local
 // declared after it.
        var latencyPingIntervalMs = 10_000L
        val loopScope = this
        var latencyPingJob: Job? = null
        fun launchLatencyPing() {
            if (latencyPingJob?.isActive == true) return
            latencyPingJob = loopScope.launch {
                val pingMs = withTimeoutOrNull(30_000L) {
                    runCatching { bridge.testLatency() }.getOrNull()
                }
                if (pingMs != null && pingMs > 0L) {
                    val prevMs = liveLatencyMs.getAndSet(pingMs)
 // back the ping interval off while
 // the latency is stable, back to 10s on a jump.
 // Each ping is an HTTPS GET through the tunnel
 // and opens a tunnel stream, so a stable line
 // saves up to 5 of 6 pings (battery). Stable =
 // successive readings within ~±20%; a jump is
 // 2x or +200ms. Logged once per change.
                    val stable = prevMs > 0L && abs(pingMs - prevMs) * 100L <= prevMs * 20L
                    val jumped = prevMs > 0L && (pingMs >= prevMs * 2L || pingMs - prevMs >= 200L)
                    val nextIntervalMs = when {
                        jumped -> 10_000L
                        stable -> 60_000L
                        else -> latencyPingIntervalMs
                    }
 // interval changes are no longer logged (noise).
                    latencyPingIntervalMs = nextIntervalMs
                }
            }
        }
 // Initial latency measure once right after
 // connect with the real generate_204 probe instead of
 // showing the Go connect-time rttMs (a dial on an
 // established tunnel session reads ~1ms). Same child-job
 // pattern as the 30s re-ping below, so a slow tunnel
 // never stalls the stats loop.
        var lastLatencyPingMs = SystemClock.elapsedRealtime()
        launchLatencyPing()
 // Real time since the previous tick, so
 // the live speed stays right when the tick is 10s (unwatched)
 // instead of 1.5s. 0 = no tick yet (the first uses 1.5s).
        var lastTickElapsedMs = 0L
 // the IPv6 state last logged ("ok" | "no" |
 // "unknown"), so each change is logged once.
        var lastIpv6State = ""
        var lastPsiphonRegions: List<String>? = null
        var lastPsiphonState = ""
 // Dead-region candidate: the selected region first seen missing
 // from a completed report, and when. The fallback waits for it to
 // stay missing across ticks for PSIPHON_DEAD_REGION_CONFIRM_MS, so
 // one early or partial report (bootstrap, before the remote server
 // list landed) cannot reset a valid country to Auto.
        var psiphonDeadCandidate = ""
        var psiphonDeadSinceMs = 0L
 // Ticks the core's Psiphon switch has disagreed with the value
 // the bridge applied (an old core, or a failed setPsiphon); the
 // warning is logged once per episode.
        var psiphonMismatchTicks = 0
 // Dead-region fallback already applied for this core region
 // value, so the tick does not re-apply it until the core
 // reports the Auto fallback (region "") or another region.
        var psiphonFallbackForRegion = ""
        var psiphonDialErrorCount = 0
        var psiphonDialErrorLoggedMs = 0L
        var psiphonExitRefusedCount = 0
        var psiphonExitRefusedLoggedMs = 0L
 // Port classes of the refused dials in the current window
 // (https/http/dns/low/high; never addresses).
        val psiphonExitRefusedClasses = sortedMapOf<String, Int>()
 // In-flight dials cut by a Psiphon country switch / toggle:
 // expected, so counted and logged as INFO, not ERROR.
        var psiphonSwitchCutCount = 0
        var psiphonSwitchCutLoggedMs = 0L
 // Dials to private/special addresses the core refused locally
 // while Psiphon is on (the exit could never reach them).
        var psiphonLocalRefusedCount = 0
        var psiphonLocalRefusedLoggedMs = 0L
        var lastPsiphonProgress = ""
        while (isActive) {
 // One Room error used to kill the whole
 // loop — live speeds and usage recording died silently
 // with it. Each tick is guarded: the error is logged and
 // the loop paces itself (1.5s) and ticks on. Cancellation
 // is rethrown, never swallowed. (The tick body below is
 // intentionally not re-indented, so the diff stays small.)
            var tickFailed = false
            runCatching {
 // One Stats() fetch, parsed once into counters + paths
 // (bridge.statsSnapshot): the paths feed the Home
 // quality score below, so the loop needs both.
            val snap = bridge.statsSnapshot()
            val stats = snap.stats
            if (stats.ipv6State.isNotEmpty() && stats.ipv6State != lastIpv6State) {
                lastIpv6State = stats.ipv6State
                logStore.info(
                    "TunnelManager",
                    "IPv6 through the tunnel: ${stats.ipv6State} (phone IPv6: ${if (stats.deviceIpv6) "yes" else "no"})"
                )
            }
 // remember the Soar-verified
 // resolvers (Model A). Runs only while connected —
 // the stats loop does not run when disconnected.
            syncVerifiedResolvers(stats)
 // Psiphon egress regions: keep the last reported list in
 // Settings so the country list exists before the next connect.
 // Psiphon state transitions go to the app log: Go core
 // log lines never reach LogStore (stderr/logcat only), so
 // without this a stuck Psiphon is invisible in View logs
 // (beta1 phone test 2026-12-27).
            val psiphonState = when {
                !stats.psiphonEnabled -> "off"
                stats.psiphonConnected -> "connected"
                stats.psiphonRunning -> "connecting"
                else -> "stopped"
            }
            if (stats.psiphonProgress != lastPsiphonProgress) {
                lastPsiphonProgress = stats.psiphonProgress
                if (stats.psiphonProgress.isNotEmpty() && stats.psiphonEnabled) {
                    logStore.info("Psiphon", stats.psiphonProgress)
                }
            }
            val psiphonStateKey = psiphonState + "|" + stats.psiphonRegion
            if (psiphonStateKey != lastPsiphonState) {
                lastPsiphonState = psiphonStateKey
                logStore.info(
                    "Psiphon",
                    "state=$psiphonState region=" +
                        (stats.psiphonRegion.ifEmpty { "auto" }) + " " +
                        (if (stats.psiphonExitCountry.isNotEmpty())
                            "exit=${stats.psiphonExitCountry} " else "") +
                        "attempts=${stats.psiphonAttempts}" +
                        if (stats.psiphonLastErr.isNotEmpty())
                            " last_err=${stats.psiphonLastErr}" else ""
                )
            }
 // Only a completed report moves the stored list:
 // reported-empty clears it (every known region is dead),
 // not-yet-reported (empty list, flag false) keeps it. The
 // nullable last value makes the first report land even
 // when it is empty and a stale list is stored.
            if (stats.psiphonRegionsReported &&
                stats.psiphonRegions != lastPsiphonRegions
            ) {
                lastPsiphonRegions = stats.psiphonRegions
                runCatching { settingsRepo.setPsiphonKnownRegions(stats.psiphonRegions) }
            }
 // Dead selected region: a fresh egress report that no
 // longer contains the chosen country means it has no usable
 // server (the core filters the list to usable entries) —
 // Psiphon would retry a region that can never connect. Fall
 // back to Auto, saved and applied live, instead of leaving
 // the dead choice in place. Only while Psiphon is enabled
 // (a stale report must not clear the choice of a user who
 // turned it off), and only through the atomic
 // clear-if-still-dead edit: a newer tap (another country,
 // or off) that landed after this tick can never be
 // overwritten. A reported-empty list counts; an
 // unreported one never does. The bridge apply is
 // generation-guarded the same way, so a tap applied to the
 // bridge after the clear is not overwritten either.
            if (stats.psiphonRegion.isEmpty() || !stats.psiphonEnabled) {
 // Re-arm: turning Psiphon back on with the same
 // dead region must fall back again, not stay suppressed
 // by the earlier attempt.
                psiphonFallbackForRegion = ""
            }
            val regionMissing = stats.psiphonRegion.isNotEmpty() && stats.psiphonEnabled &&
                !stats.psiphonConnected &&
                stats.psiphonRegionsReported &&
                stats.psiphonRegion !in stats.psiphonRegions
            val nowElapsedMs = SystemClock.elapsedRealtime()
            if (!regionMissing) {
                psiphonDeadCandidate = ""
            } else if (psiphonDeadCandidate != stats.psiphonRegion) {
                psiphonDeadCandidate = stats.psiphonRegion
                psiphonDeadSinceMs = nowElapsedMs
            }
            if (regionMissing &&
                nowElapsedMs - psiphonDeadSinceMs >= PSIPHON_DEAD_REGION_CONFIRM_MS &&
                psiphonFallbackForRegion != stats.psiphonRegion
            ) {
                runCatching {
                    val bridgeGeneration = bridge.psiphonGeneration()
                    if (settingsRepo.clearPsiphonRegionIfDead(stats.psiphonRegion)) {
                        // Suppress only after success: a failed
                        // clear (toggle race, DataStore error)
                        // must retry on a later tick.
                        psiphonFallbackForRegion = stats.psiphonRegion
                        val updated = settingsRepo.current()
 // The generation-guarded bridge apply is the whole live apply:
 // no applyLiveSettings(updated) here. That snapshot was read
 // outside the ViewModel's settingsMutex, so a user tap landing
 // between the read and the submit was overwritten when the
 // drainer applied this older Auto snapshot.
                        bridge.setPsiphonIfUnchanged(
                            bridgeGeneration,
                            updated.psiphonEnabled,
                            updated.psiphonRegion,
                            File(context.filesDir, "psiphon").absolutePath
                        )
                        logStore.info(
                            "Psiphon",
                            "region ${stats.psiphonRegion} has no usable server; back to Auto"
                        )
                    }
                }
            }
 // The core's Psiphon switch must follow what the bridge applied.
 // A sustained disagreement means the setting never reached the
 // core (an old core, or setPsiphon failed): the Home card would
 // claim Psiphon while traffic leaves through the Unbar server.
 // Warn once per episode, after 3 ticks (a tick can straddle a
 // toggle).
            if (bridge.psiphonDesiredEnabled() != stats.psiphonEnabled) {
                psiphonMismatchTicks++
                if (psiphonMismatchTicks == 3 || psiphonMismatchTicks % 20 == 0) {
                    bridge.reapplyPsiphon()
                }
                if (psiphonMismatchTicks == 3) {
                    runCatching {
                        logStore.warn(
                            "Psiphon",
                            "core Psiphon is ${if (stats.psiphonEnabled) "on" else "off"} but the app setting is " +
                                "${if (bridge.psiphonDesiredEnabled()) "on" else "off"}; the switch did not reach the core"
                        )
                    }
                }
            } else {
                psiphonMismatchTicks = 0
            }
            flushPendingPoolWriteIfDue()
 // while connected, a thin/stale pool refreshes
 // only when the app is backgrounded and charging —
 // checked at most once a minute from here.
            val checkMs = System.currentTimeMillis()
            if (checkMs - lastBackgroundRescanCheckMs > 60_000L) {
                lastBackgroundRescanCheckMs = checkMs
                maybeBackgroundRescan()
            }
 // Server IP from the Go core only; blank until Go
 // resolves the zone (it does so through the tunnel).
 // No system-DNS fallback (see above).
            var resolvedIp = stats.serverIp.ifBlank { effectiveIp }
 // The connect log line runs before Go has
 // resolved the zone, so the IP is logged here once it lands.
            if (resolvedIp.isNotBlank() && resolvedIp != effectiveIp) {
                logStore.info("TunnelManager", "Server IP: $resolvedIp")
            }
            if (resolvedIp.isNotBlank()) effectiveIp = resolvedIp

 // DIAGNOSTIC failed SOCKS dials from the Go
 // core. The Go core keeps the last few (addr + error)
 // in Stats(); log each one exactly once (by sequence
 // number) as an ERROR so it is always kept in View
 // logs, even with diagnostic logging off. This is how
 // we learn WHY the tunnel cannot establish the
 // connection (timeout/DNS/refused) — Go logs nothing
 // otherwise. The Go ring caps at 20 entries, so a
 // burst logs at most 20 lines per tick.
            if (stats.dialErrors.isNotEmpty()) {
                var maxSeq = lastDialErrorSeqSeen
                for (e in stats.dialErrors) {
                    if (e.seq > lastDialErrorSeqSeen) {
                        if (e.msg.contains("psiphon switch: in-flight dial cut")) {
 // A dial mid-handshake when the country changed:
 // the app redials on the new exit. Expected.
                            psiphonSwitchCutCount++
                            val nowMs = SystemClock.elapsedRealtime()
                            if (nowMs - psiphonSwitchCutLoggedMs > 30_000L) {
                                psiphonSwitchCutLoggedMs = nowMs
                                logStore.info(
                                    "Psiphon",
                                    "country switch cut $psiphonSwitchCutCount in-flight app dials (apps reconnect)"
                                )
                                psiphonSwitchCutCount = 0
                            }
                        } else if (e.msg.contains("private destination refused locally")) {
                            psiphonLocalRefusedCount++
                            val nowMs = SystemClock.elapsedRealtime()
                            if (nowMs - psiphonLocalRefusedLoggedMs > 300_000L) {
                                psiphonLocalRefusedLoggedMs = nowMs
                                logStore.info(
                                    "Tunnel",
                                    "refused $psiphonLocalRefusedCount app dials to private/local addresses " +
                                        "(LAN discovery etc.; add a bypass rule to reach a LAN device)"
                                )
                                psiphonLocalRefusedCount = 0
                            }
                        } else if (e.msg.contains("psiphon not connected")) {
 // Fail-closed while Psiphon connects: every app
 // dial errors the same way. Coalesce into one
 // summary line per 30s instead of an ERROR flood.
                            psiphonDialErrorCount++
                            val nowMs = SystemClock.elapsedRealtime()
                            if (nowMs - psiphonDialErrorLoggedMs > 30_000L) {
                                psiphonDialErrorLoggedMs = nowMs
                                logStore.warn(
                                    "Psiphon",
                                    "not connected yet: $psiphonDialErrorCount app dials held (fail-closed)"
                                )
                                psiphonDialErrorCount = 0
                            }
                        } else if (e.msg.contains("psiphon socks: connect refused") ||
                            e.msg.contains("psiphon socks: connect failed")) {
 // The exit refused/failed these dials while
 // Psiphon itself is up (e.g. IPv6 destinations
 // on an exit without IPv6). Never call them
 // "not connected yet" (beta6 phone log
 // 2026-12-28: connected PL, traffic flowing).
                            psiphonExitRefusedCount++
                            val portClass = PSIPHON_PORT_CLASS_RE.find(e.msg)?.groupValues?.getOrNull(1) ?: "unknown"
                            psiphonExitRefusedClasses[portClass] = (psiphonExitRefusedClasses[portClass] ?: 0) + 1
                            val nowMs = SystemClock.elapsedRealtime()
                            if (nowMs - psiphonExitRefusedLoggedMs > 30_000L) {
                                psiphonExitRefusedLoggedMs = nowMs
                                val classes = psiphonExitRefusedClasses.entries
                                    .joinToString(", ") { "${it.key} ${it.value}" }
                                logStore.warn(
                                    "Psiphon",
                                    "exit refused $psiphonExitRefusedCount app dials ($classes)"
                                )
                                psiphonExitRefusedCount = 0
                                psiphonExitRefusedClasses.clear()
                            }
                        } else {
                            logStore.error("Dial", e.msg)
                        }
                        if (e.seq > maxSeq) maxSeq = e.seq
                    }
                }
                lastDialErrorSeqSeen = maxSeq
            }

 // The stream count now rides on the merged
 // "Stats" line UnbarVpnService writes every 20s.

 // Latency ping every 10s the Go core
 // only measures RTT once at connect, so re-measure
 // periodically instead of showing a stale value. The ping runs in
 // its own child job so a slow/broken tunnel never stalls
 // the stats loop.

 // an older build: the displayed latency is the REAL one —
 // testLatency() times an HTTP GET to
 // https://www.gstatic.com/generate_204 through the
 // tunnel. The old dial-based test() only opened a
 // stream on an established tunnel session and read ~1ms.
 // test() is kept for health/connectivity checks only
 // (UnbarVpnService watchdog, testServer) — never for
 // the displayed latency.
            tick++
 // Every 10s (was 30s, tick % 20), by the clock since
 // a tick is 1.5s. A ping still in flight is skipped.
 // Only while Home is visible and the
 // screen is on: each ping opens a tunnel stream, and an open
 // stream keeps Soar in its busy poll floor. Nobody sees the
 // value otherwise.
            if (homeVisible && isScreenOn &&
                SystemClock.elapsedRealtime() - lastLatencyPingMs >= latencyPingIntervalMs
            ) {
                lastLatencyPingMs = SystemClock.elapsedRealtime()
                launchLatencyPing()
            }
            val latencyMs = liveLatencyMs.get().let { if (it > 0L) it else stats.latencyMs }

 // Deltas from the TRUE wire counters
 // (wireUpSession/wireDownSession: acked upstream payload
 // + data-answer downstream payload), NOT from
 // bytesUp/DownSession (countingConn bytes handed to the
 // Soar streams — they inflate under backlog, e.g. 1 MB/s
 // shown while the wire carries ~60 KB/s). Both the live
 // speed and the session totals below are real wire bytes
 // now; the UI reads the same fields, unchanged.
 // A watchdog reconnect restarts the Go core and its
 // counters start again from 0: then the whole new value is
 // the delta (it used to be dropped).
            fun counterDelta(now: Long, last: Long) = if (now >= last) now - last else now
            val deltaUp = counterDelta(stats.wireUpSession, lastRecordedUp)
            val deltaDown = counterDelta(stats.wireDownSession, lastRecordedDown)
            lastRecordedUp = stats.wireUpSession
            lastRecordedDown = stats.wireDownSession
 // Usage counts every DNS
 // byte the network carried (raw counters: queries, answers,
 // empty polls, resends, headers), not only the payload
 // inside, so session/today/month match the data plan. The
 // live speed below stays payload, what the user gets.
 // An older core without raw counters falls back to payload.
            val haveRaw = stats.rawUpSession > 0L || stats.rawDownSession > 0L
            val usageUp = if (haveRaw) counterDelta(stats.rawUpSession, lastRawUp) else deltaUp
            val usageDown = if (haveRaw) counterDelta(stats.rawDownSession, lastRawDown) else deltaDown
            lastRawUp = stats.rawUpSession
            lastRawDown = stats.rawDownSession

 // accumulate the session totals here,
 // not from the Go counters — a watchdog reconnect
 // restarts the Go core and its counters reset, but
 // these keep the whole session's bytes.
            sessionBytesUp += usageUp
            sessionBytesDown += usageDown

 // Live speed is the per-tick byte delta over the tick —
 // the Go core only reports cumulative bytes.
 // Over the REAL time since the last tick (the
 // tick is 1.5s or 10s, and a wake can cut a 10s wait short),
 // not an assumed 1.5s. Floor 1s so a tick that follows an
 // early wake closely cannot inflate the speed.
            val tickNowMs = SystemClock.elapsedRealtime()
            val tickElapsedMs = if (lastTickElapsedMs == 0L) 1500L
                else (tickNowMs - lastTickElapsedMs).coerceAtLeast(1000L)
            lastTickElapsedMs = tickNowMs
            val speedUpBps = deltaUp * 1000L / tickElapsedMs
            val speedDownBps = deltaDown * 1000L / tickElapsedMs

            val newStats = withPsiphonPending(stats).copy(
                serverIp = resolvedIp,
                latencyMs = latencyMs,
                speedUpBps = speedUpBps,
                speedDownBps = speedDownBps,
 // Session totals are the accumulators (they
 // survive a watchdog reconnect); the Go
 // per-leg counters would restart from 0.
                bytesUpSession = sessionBytesUp,
                bytesDownSession = sessionBytesDown,
 // Home quality card: smoothed aggregate score
 // (see computeQualityScore). EMA (alpha 0.3) keeps
 // the bars from flickering — loss is a 20-outcome
 // window, so the raw score jumps each snapshot.
                qualityScore = run {
                    val raw = computeQualityScore(snap.paths, stats.serverSilentMs)
                    if (raw < 0) { smoothedQualityScore = null; -1 }
                    else {
                        val prev = smoothedQualityScore
                        val s = if (prev == null) raw.toDouble()
                            else prev * 0.7 + raw * 0.3
                        smoothedQualityScore = s
                        s.roundToInt()
                    }
                }
            )
            _snapshot.update { current ->
                val newIp = resolvedIp.ifBlank { current.connectedServerIp }
 // only emit when something
 // materially changed — the loop ticks every 1.5s
 // even when idle, and every emit re-renders the
 // observers (Home, notification collector).
 // Returning `current` itself emits nothing
 // (StateFlow skips an unchanged value).
                if (newIp == current.connectedServerIp && !statsChangedMaterially(current.stats, newStats)) current
                else current.copy(connectedServerIp = newIp, stats = newStats)
            }
 // The display state is fed the fresh stats
 // directly — serverSilentMs is NOT "material" above, so
 // the snapshot may not emit while silence grows, but the
 // pill still flips. A change here refreshes the widget
 // and the tile at once.
            refreshDisplayStatus(
                status = _snapshot.value.status,
                stats = newStats,
                isStatsTick = true,
                notifySurfaces = true
            )

 // accumulate usage in memory; flush to
 // Room every ~30s (or on disconnect via
 // flushPendingUsage), not on every 1.5s tick.
            if (usageUp > 0L || usageDown > 0L) {
                pendingUsageUp += usageUp
                pendingUsageDown += usageDown
                val nowMs = System.currentTimeMillis()
 // Every 10 s (was 30 s): Today lagged the
 // Session card by up to half a minute.
                if (nowMs - lastUsageFlushMs >= 10_000L) {
                    lastUsageFlushMs = nowMs
                    flushPendingUsageNow()
                }
            }

 // Persist the server row only when the IP changed or at
 // most every 30s — not on every 1.5s stats tick, which
 // kept the database (and the UI observing it) churning.
 // every 5 min (was 30s).
            if (resolvedIp.isNotBlank()) {
                val nowMs = System.currentTimeMillis()
                if (resolvedIp != lastPersistedServerIp || nowMs - lastServerPersistMs >= 300_000L) {
                    lastPersistedServerIp = resolvedIp
                    lastServerPersistMs = nowMs
 // The persisted latency is the
 // REAL generate_204 ping the loop already measures
 // (liveLatencyMs, re-pinged every 10s while Home is
 // visible) — labelled "204", like the badge. The
 // old code persisted stats.latencyMs, the Go
 // connect-time rttMs set once in probe(), under
 // the same "204" label, so the badge showed a
 // stale connect-time number as a fresh
 // measurement. When no live ping exists yet (Home
 // never visible), the connect-time value is still
 // persisted, but labelled "dial" — the badge
 // already shows "(dial)" for that probe — so it
 // is never mistaken for a real RTT.
                    val livePingMs = liveLatencyMs.get().takeIf { it > 0L }
                    val persistedLatencyMs = livePingMs
                        ?: stats.latencyMs.takeIf { it > 0L }
                    dao.updateServerTestResult(
                        id = serverId,
                        latencyMs = persistedLatencyMs,
                        latencyProbe = when {
                            livePingMs != null -> "204"
                            persistedLatencyMs != null -> "dial"
                            else -> null
                        },
                        healthy = true,
                        serverIp = resolvedIp,
                        testedAtMs = nowMs
                    )
                }
            }
 // 1.5s while watched: screen on and
 // either the app is in the foreground or traffic moved this
 // tick (the notification shows live speeds). Otherwise 10s,
 // woken early by wakeStatsLoop() when someone looks again.
 // (1.1.0, battery) Screen off and no traffic this tick: 30s.
 // Nobody sees the numbers, the watchdog keeps its own 20s
 // health check, and usage still flushes on disconnect; the
 // screen-on wake brings fresh numbers back at once.
            val watched = isScreenOn && (ForegroundTracker.isForeground || deltaUp > 0L || deltaDown > 0L)
            if (watched) {
                statsLoopWake.tryReceive() // a stale wake must not cut the next slow wait short
                delay(1500L)
            } else {
                val idleWaitMs = if (!isScreenOn && deltaUp == 0L && deltaDown == 0L) 30_000L else 10_000L
                withTimeoutOrNull(idleWaitMs) { statsLoopWake.receive() }
            }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                tickFailed = true
                logStore.warn("TunnelManager", "Stats tick failed: ${e.message}")
            }
 // A tick that died before its own wait must not spin: pace
 // the retry. A healthy tick already waited above.
            if (tickFailed) delay(1500L)
        }
    }
    synchronized(statsJobLock) {
        statsJob?.cancel()
        statsJob = newJob
    }
    newJob.start()
}

// "material" for a 1.5s stats tick. Session
// bytes changing means real traffic (emit); speeds are ignored
// below 1 KB/s of jitter so an idle-but-noisy link does not
// re-render the UI every tick; latency, server IP,
// resolver/scan state, stream counts, stall flags and geo
// errors always count.
// Connection quality (Home quality card): 0-100 aggregated
// across ALL live verified paths — not just the best one, so
// one lucky path can't mask a dying tunnel and one hiccup on
// the best path can't tank the score. Loss = mean across live
// paths; RTT = median (robust to one very slow/fast path).
// Redundancy penalizes the FRACTION of configured paths that
// are dead — a deliberately single-path setup (1/1 live) is
// not fragile, but 1 live out of 16 configured is.
// RTT penalty starts at 80 ms and ramps (rtt-80)/10, capped
// at 40 — RTT is what the user feels on every query. -1 when
// no live verified path exists (disconnected / nothing
// verified yet) — the card shows "—" then.
// Recalibrated for a DNS tunnel:
// - Redundancy counts only real paths: discovery candidates not yet
// vetted are not "dead" (they used to fill the denominator, so the
// penalty sat near its full 20 whenever discovery ran).
// - RTT penalty starts at 300 ms (was 80 ms, which no DNS tunnel
// reaches, so a perfect link showed 3 bars), ramps (rtt-300)/20,
// capped at 40.
// - Server silent for 10 s or more while queries wait: the tunnel is
// not delivering, whatever the resolvers report, so 1 bar.
internal fun computeQualityScore(
    paths: List<CoreTunnelBridge.SoarPathStat>,
    serverSilentMs: Long = 0L
): Int {
    val live = paths.filter { it.verified && !it.suspended }
    if (live.isEmpty()) return -1
    if (serverSilentMs >= 10_000L) return 10
    val counted = paths.count { !it.candidate || it.verified }.coerceAtLeast(live.size)
    val meanLoss = live.sumOf { it.loss } / live.size
    val sortedRtt = live.map { it.rttMs }.sorted()
    val medianRtt = sortedRtt[live.size / 2]
    val rttPenalty = minOf(40.0, maxOf(0.0, (medianRtt - 300L) / 20.0))
    val redundancyPenalty = (1.0 - live.size.toDouble() / counted) * 20.0
    val score = 100.0 - meanLoss * 60.0 - rttPenalty - redundancyPenalty
    return score.coerceIn(0.0, 100.0).roundToInt()
}


// flush the accumulated usage deltas to Room
// (suspend — called from the stats loop). The accumulators are
// reset BEFORE the write, so a delta that lands mid-flush is
// kept for the next flush instead of being double-counted.
private suspend fun flushPendingUsageNow() {
    val up = pendingUsageUp
    val down = pendingUsageDown
    if (up <= 0L && down <= 0L) return
    pendingUsageUp = 0L
    pendingUsageDown = 0L
    recordUsageDelta(up, down)
}

// Non-suspend flush for disconnect paths (markDisconnected /
// markError): the stats loop is cancelled first, so at most one
// racing 1.5s tick's delta can be left behind unflushed —
// negligible for daily usage totals.
private fun flushPendingUsage() {
    if (pendingUsageUp <= 0L && pendingUsageDown <= 0L) return
 // A Room error here used to go to the scope's
 // uncaught handler with no log; guard it like the stats tick.
    scope.launch {
        runCatching { flushPendingUsageNow() }.onFailure {
            if (it is CancellationException) throw it
            logStore.warn("TunnelManager", "Usage flush failed: ${it.message}")
        }
    }
}

private suspend fun recordUsageDelta(deltaUp: Long, deltaDown: Long) {
    val now = Date()
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
    val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(now)
    val existing = dao.getDailyUsage(dateKey)
    val updated = if (existing == null) {
        UsageEntity(
            dateKey = dateKey,
            monthKey = monthKey,
            bytesUp = deltaUp,
            bytesDown = deltaDown
        )
    } else {
        existing.copy(
            bytesUp = existing.bytesUp + deltaUp,
            bytesDown = existing.bytesDown + deltaDown
        )
    }
    dao.upsertUsage(updated)
}

// ---- Network test + per-network memory of working settings ----

val networkSettings = NetworkSettingsStore(context.applicationContext)

private val _networkTest = MutableStateFlow<NetTestResult?>(null)
val networkTest: StateFlow<NetTestResult?> = _networkTest.asStateFlow()
private var networkTestJob: Job? = null

/** The network the test runs on (keyed hash, never a name), or null. */
fun currentNetworkKeyForTest(): String? =
    ResolverHealthStore.currentNetworkKey.value
        ?: runCatching { NetworkIdentity.currentKey(context) }.getOrNull()

// (next) The answer size the core should hold for the current network:
// the size saved for it with "Use for this network", else the global
// setting. Connect, the network test and live settings all use this.
fun effectiveMaxAnswer(globalMaxAnswer: Int): Int =
    networkSettings.get(currentNetworkKeyForTest())?.maxAnswer ?: globalMaxAnswer

/**
 * Starts a network test: the network's own DNS servers first, then the
 * remembered pool for this network and the user's custom resolvers.
 * Read-only: it never changes the tunnel, the pool or any setting.
 * Returns false when nothing could be started (no resolvers, a scan or
 * another test running).
 */
fun startNetworkTest(): Boolean {
    if (networkTestJob?.isActive == true || _testScanRunning.value) return false
    val system = networkDnsServers()
 // Capture the network key NOW, at test start
 // — the DNS list above is this network's, and the result must be
 // filed under the same network. Reading the key at write time
 // (after up to 180s of polling) filed network A's DNS under
 // network B's key when the user switched Wi-Fi mid-test.
    val testNetworkKey = currentNetworkKeyForTest()
    networkTestJob = scope.launch {
        val settings = settingsRepo.current()
        runCatching {
            val activeId = settings.activeServerId
            val active = if (activeId != null) dao.getServerById(activeId) else null
            if (active != null) {
                bridge.setVetCredentials(active.zone, active.publicKeyB64, settings.discoveryCountry, settings.tcpMode)
            } else {
 // no server selected — clear
 // any stale vet credentials, so the test cannot run
 // stages 2-3 against the previous server's zone/key.
                bridge.setVetCredentials("", "", "", settings.tcpMode)
            }
        }
        val pool = runCatching { healthStore.load() }.getOrDefault(emptyList()).map { it.addr }
        val custom = normalizeResolvers(settings.userResolvers().joinToString(","))
            .filter { !it.contains('/') }
        val others = (pool.take(8) + custom).distinct()
 // apply this network's effective
 // answer-size cap before the test, so the suggestion cap uses
 // this network's value — not whatever the last connect left
 // in the core. Harmless for a running tunnel: SetMaxAnswer
 // takes effect on the next connect only, and connect
 // re-applies the effective value anyway.
        bridge.setMaxAnswer(networkSettings.get(testNetworkKey)?.maxAnswer ?: settings.maxAnswer)
        val started = bridge.startNetworkTest(system.joinToString(","), others.joinToString(","))
        if (!started) {
            logStore.warn("TunnelManager", "Network test did not start (no resolvers, or a scan is running)")
            _networkTest.value = bridge.networkTestResult()
            return@launch
        }
        logStore.info("TunnelManager", "Network test started: ${system.size} network DNS + ${others.size} other")
        val startedAt = System.currentTimeMillis()
        while (isActive && System.currentTimeMillis() - startedAt < 180_000L) {
            val r = bridge.networkTestResult()
            _networkTest.value = r
            if (r != null && !r.running && r.stage > 0) break
            delay(700L)
        }
        _networkTest.value?.let {
            logStore.info("TunnelManager", "Network test: ${it.summary.verdict} (verified ${it.summary.verified}/${it.summary.tested})")
 // remember which of this network's own DNS
 // servers carried the tunnel, so the next connect on this
 // network puts them first (see connect: setNetworkResolvers).
 // Only a finished, uncancelled test with server credentials
 // counts; a later test replaces the set.
            if (!it.running && !it.canceled && !it.noServer && it.stage >= 4) {
 // Write under the key captured at
 // test start; if the network changed mid-test, skip
 // the write instead of corrupting the new network's
 // record with the old network's DNS.
                if (currentNetworkKeyForTest() != testNetworkKey) {
                    logStore.warn("TunnelManager", "Network test: network changed mid-test; not saving network DNS")
                } else {
                    testNetworkKey?.let { key ->
                        val ok = it.rows.filter { r -> r.system && r.verified }.map { r -> r.resolver }.toSet()
                        networkSettings.putNetworkDnsOk(key, ok)
                        if (ok.isNotEmpty()) {
                            logStore.info("TunnelManager", "Network DNS carrying the tunnel on this network: ${ok.size}")
                        }
                    }
                }
            }
        }
    }
    return true
}

fun stopNetworkTest() {
    bridge.stopNetworkTest()
}

/**
 * The underlying (non-VPN) network's DNS servers, as "ip:53" or
 * "[v6]:53" (: public so the connect can hand them to the core
 * as session-only resolvers). [network] is the network to read (the VPN
 * service's current underlying network); null picks the first non-VPN
 * network with internet. Private, ULA and link-local servers are kept —
 * they are reachable on that network and the core's health probe
 * decides; a link-local IPv6 server keeps its zone ("[fe80::1%wlan0]:53"),
 * without which it cannot be reached at all. At most 4.
 */
fun networkDnsServers(network: Network? = null): List<String> = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return emptyList()
    val underlying = if (network != null) {
        network
    } else {
        val networks = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            listOfNotNull(cm.activeNetwork) + cm.allNetworks.toList()
        } else {
            cm.allNetworks.toList()
        }
        networks.distinct().firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@firstOrNull false
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } ?: return emptyList()
    }
    cm.getLinkProperties(underlying)?.dnsServers.orEmpty().mapNotNull { addr ->
        val full = addr.hostAddress ?: return@mapNotNull null
        if (addr is Inet6Address) {
            val host = if (addr.isLinkLocalAddress) full else full.substringBefore('%')
            "[$host]:53"
        } else {
            "${full.substringBefore('%')}:53"
        }
    }.distinct().take(4)
}.getOrDefault(emptyList())

/**
 * The user accepted the test's suggestion for this network: remember it
 * for this network only. Global Settings are not touched; the saved
 * values take effect on the next connect on this network.
 */
fun rememberForThisNetwork(tcpOn: Boolean, maxAnswer: Int): Boolean {
    val key = currentNetworkKeyForTest() ?: return false
    networkSettings.put(key, tcpOn, maxAnswer)
    logStore.info("TunnelManager", "Saved settings for this network: TCP ${if (tcpOn) "on" else "auto"}, answer ${if (maxAnswer == 0) "auto" else maxAnswer}")
    return true
}

fun forgetForThisNetwork() {
    currentNetworkKeyForTest()?.let { networkSettings.remove(it) }
}

}

// When an in-memory pool cache loaded/merged at [nowMs] stops
// being trusted: POOL_CACHE_MAX_AGE_MS later, or when its
// oldest entry reaches the store's 7-day staleness line,
// whichever comes first. Empty pool: 0 (no cache to trust).
internal fun poolCacheExpiryMs(
    entries: List<RememberedResolver>,
    nowMs: Long = System.currentTimeMillis()
): Long {
    if (entries.isEmpty()) return 0L
    val oldestCheckedMs = entries.minOf { it.checkedAtMs }
    val entryExpiryMs = if (oldestCheckedMs > 0L) {
        oldestCheckedMs + ResolverHealthStore.STALE_AFTER_MS
    } else {
        nowMs
    }
    return minOf(nowMs + POOL_CACHE_MAX_AGE_MS, entryExpiryMs)
}

internal fun statsChangedMaterially(old: TunnelStats, new: TunnelStats): Boolean {
    if (old.serverIp != new.serverIp) return true
    if (old.latencyMs != new.latencyMs) return true
    if (old.bytesUpSession != new.bytesUpSession || old.bytesDownSession != new.bytesDownSession) return true
    if (abs(old.speedUpBps - new.speedUpBps) > 1024L) return true
    if (abs(old.speedDownBps - new.speedDownBps) > 1024L) return true
    if (old.healthyResolvers != new.healthyResolvers || old.totalResolvers != new.totalResolvers) return true
    if (old.verifiedCount != new.verifiedCount || old.scanVerifiedCount != new.scanVerifiedCount) return true
    if (old.scanRunning != new.scanRunning || old.scanPaused != new.scanPaused) return true
    if (old.testedResolvers != new.testedResolvers || old.respondingResolvers != new.respondingResolvers) return true
    if (old.activeStreams != new.activeStreams || old.maxStreams != new.maxStreams) return true
    if (old.pipeStallUp != new.pipeStallUp || old.pipeStallDown != new.pipeStallDown) return true
    if (old.geoError != new.geoError) return true
    if (old.qualityScore != new.qualityScore) return true
 // Psiphon state: without these the snapshot could keep a
 // stale exit IP/country (or "connected") after Psiphon dropped
 // or changed country, because nothing else in the tick moved.
    if (old.psiphonEnabled != new.psiphonEnabled ||
        old.psiphonConnected != new.psiphonConnected ||
        old.psiphonRunning != new.psiphonRunning ||
        old.psiphonAttempts != new.psiphonAttempts ||
        old.psiphonLastErr != new.psiphonLastErr ||
        old.psiphonRegion != new.psiphonRegion ||
        old.psiphonRegions != new.psiphonRegions ||
        old.psiphonRegionsReported != new.psiphonRegionsReported ||
        old.psiphonExitIp != new.psiphonExitIp ||
        old.psiphonExitCountry != new.psiphonExitCountry ||
        old.psiphonPendingAttempts != new.psiphonPendingAttempts
    ) return true
 // Pending duration only by bucket (the Settings retrying/
 // failed lines at 30s/180s): the exact value changes every
 // tick and must not re-render the UI each time, but crossing
 // a bucket must emit even when nothing else moved.
    if ((old.psiphonPendingMs >= 30_000L) != (new.psiphonPendingMs >= 30_000L)) return true
    if ((old.psiphonPendingMs >= 180_000L) != (new.psiphonPendingMs >= 180_000L)) return true
    return false
}
