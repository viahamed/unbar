package com.breakthebarriers.unbar.data.tunnel

import android.content.Context
import android.os.PowerManager
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.datastore.ShareCredentials
import com.breakthebarriers.unbar.data.logs.LogStore
import com.breakthebarriers.unbar.model.TunnelStatus
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Share the connection with other devices on the phone's hotspot
 * or Wi-Fi: one port serving SOCKS5 and HTTP proxy, out through the tunnel
 * (core/share.go). No root: each device sets the proxy itself, or scans
 * the QR code in Settings.
 *
 * Sharing runs exactly while the tunnel is CONNECTED and the setting is on;
 * every reconnect (watchdog, network change, server failover) starts it
 * again on the new tunnel. Every 5 s (30 s while no device is connected or
 * the screen is off) the phone's LAN addresses are re-read and handed to
 * the core, which accepts connections only on those addresses (never mobile data or a VPN interface) and only from private
 * addresses. A partial wake lock is held only while a device is connected,
 * so a phone with its screen off keeps serving (the Every Proxy failure)
 * without draining the battery when nobody uses it.
 */
class ShareManager(
    private val context: Context,
    private val settingsRepo: SettingsRepository,
    private val tunnelManager: TunnelManager,
    private val bridge: CoreTunnelBridge,
    private val logStore: LogStore
) {
    enum class Kind { HOTSPOT, WIFI, USB, BLUETOOTH, ETHERNET, OTHER }

    data class Address(val ip: String, val kind: Kind)

    data class State(
        val enabled: Boolean = false,
        val running: Boolean = false,
        val port: Int = 8090,
        val username: String = USERNAME,
        val password: String = "",
 // A real setting, default true: the password may be
 // turned off, for a hotspot or Wi-Fi the user trusts — Android's
 // and iOS's own Wi-Fi proxy settings have no password field, so
 // a protected share can never work through the system proxy.
 // The Settings screen warns while it is off, on hotspot and
 // Wi-Fi alike.
        val requireAuth: Boolean = true,
        val addresses: List<Address> = emptyList(),
        val clients: Int = 0,
        val error: String? = null
    )

    private data class Config(
        val enabled: Boolean, val port: Int,
        val username: String, val password: String, val requireAuth: Boolean
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

 // Run ownership. Every collectLatest emission takes a
 // fresh generation; collectLatest cancels the previous run but
 // its finally can land AFTER the new run already started
 // sharing on the new tunnel, and the old unconditional
 // stopSharing() then killed the new share. So start/stop/
 // poll all carry the generation (the bridge owner-tags it
 // too), and a stale run can only ever stop its own share or
 // publish its own state. shareLock serializes the tiny
 // generation/active transitions with the bridge calls.
    private val shareGeneration = AtomicLong(0L)
    private val shareLock = Any()
    private var activeShareGeneration = 0L // guarded by shareLock

    private fun isCurrentShare(generation: Long): Boolean =
        generation == shareGeneration.get()

    init {
        scope.launch {
 // A random password for this install, made once on first start.
            runCatching { settingsRepo.ensureSharePassword() }
            val connected = tunnelManager.snapshot.map { it.status == TunnelStatus.CONNECTED }.distinctUntilChanged()
            val config = settingsRepo.settingsFlow
                .map { Config(it.shareEnabled, it.sharePort, it.shareUsername, it.sharePassword, it.shareRequireAuth) }
                .distinctUntilChanged()
            combine(connected, config) { up, cfg -> up to cfg }.collectLatest { (up, cfg) ->
                val generation = shareGeneration.incrementAndGet()
                synchronized(shareLock) {
                    if (isCurrentShare(generation)) {
                        _state.value = State(
                            enabled = cfg.enabled, port = cfg.port, username = cfg.username,
                            password = cfg.password, requireAuth = cfg.requireAuth,
                            addresses = lanAddresses()
                        )
                    }
                }
                if (!up || !cfg.enabled) {
                    stopStaleSharing(generation)
                    return@collectLatest
                }
                runSharing(generation, cfg)
            }
        }
    }

 // Runs until the tunnel or the setting changes (collectLatest cancels it).
    private suspend fun runSharing(generation: Long, cfg: Config) {
 // No password: empty credentials together. The core
 // accepts that (StartShare) and serves SOCKS5 and HTTP with no
 // auth; the stored username/password stay saved for when the
 // user turns the password back on.
        val user = if (cfg.requireAuth) cfg.username else ""
        val pass = if (cfg.requireAuth) cfg.password else ""
        if (cfg.requireAuth && (user.isEmpty() || pass.isEmpty())) {
 // The install's password is made on first start; never share with
 // a half-set pair when the password is required.
            synchronized(shareLock) {
                if (isCurrentShare(generation)) {
                    _state.value = _state.value.copy(running = false, error = null)
                }
            }
            return
        }
        var addrs = lanAddresses()
        var retryStep = 0
        try {
            while (isCurrentShare(generation)) {
 // Start (or restart) this run's share. A start
 // failure (port busy for a moment while the old listener
 // closes, tunnel object mid-swap) retries with backoff
 // instead of leaving sharing dead until the next reconnect
 // or setting change; the error stays visible meanwhile.
                try {
 // The bind runs OUTSIDE shareLock: startShare is a blocking Go
 // call under the bridge monitor, and holding shareLock across it
 // stalled every state update (and stopStaleSharing) behind a slow
 // bind. The generation is re-checked after it; a start that went
 // stale meanwhile is stopped by owner here, which never touches a
 // newer run's share.
                    if (!isCurrentShare(generation)) return
                    bridge.startShare(generation, cfg.port, user, pass, csv(addrs))
                    val stale = synchronized(shareLock) {
                        if (isCurrentShare(generation)) {
                            activeShareGeneration = generation
                            false
                        } else {
                            true
                        }
                    }
                    if (stale) {
                        bridge.stopShare(generation)
                        return
                    }
                } catch (e: Exception) {
                    if (!isCurrentShare(generation)) return
                    val msg = e.message ?: e.javaClass.simpleName
                    logStore.warn(TAG, "Sharing could not start: $msg")
                    synchronized(shareLock) {
                        if (isCurrentShare(generation)) {
                            _state.value = _state.value.copy(running = false, error = msg)
                        }
                    }
                    delay(RETRY_BACKOFF_MS[retryStep.coerceAtMost(RETRY_BACKOFF_MS.size - 1)])
                    retryStep++
                    addrs = lanAddresses()
                    continue
                }
                retryStep = 0
                logStore.info(TAG, "Sharing on port ${cfg.port} (${addrs.size} LAN address(es))")
 // Poll until cancelled/superseded, or the share
 // is found dead (shareClients < 0: stopped under us, e.g.
 // the tunnel object was replaced) — then restart it
 // instead of reporting 0 clients forever.
                var shareDied = false
                while (isCurrentShare(generation)) {
                    val clients = bridge.shareClients(generation)
                    if (clients < 0) {
                        shareDied = true
                        break
                    }
                    synchronized(shareLock) {
                        if (isCurrentShare(generation)) {
                            _state.value = _state.value.copy(
                                running = true, addresses = addrs, clients = clients, error = null
                            )
                            holdWakeLock(clients > 0)
                        }
                    }
                    if (!isCurrentShare(generation)) break
 // Back off when nobody is connected or the screen is
 // off: 5 s polling forever (interface walk + JNI) costs
 // battery for nothing. Stay fast while there is no LAN
 // address yet (the user is turning the hotspot or Wi-Fi
 // on), and cut the long wait short when the screen
 // comes back on. The wake-lock timeout (WAKE_MS) stays
 // longer than IDLE_REFRESH_MS, so a held lock is
 // renewed before it lapses.
                    val idle = !tunnelManager.isScreenOn || (clients == 0 && addrs.isNotEmpty())
                    if (idle) {
                        withTimeoutOrNull(IDLE_REFRESH_MS) {
                            tunnelManager.screenOn.drop(1).first { it }
                        }
                    } else {
                        delay(REFRESH_MS)
                    }
                    if (!isCurrentShare(generation)) break
                    val fresh = lanAddresses()
                    if (fresh != addrs) {
                        addrs = fresh
                        bridge.setShareAllowedLocal(generation, csv(addrs))
                    }
                }
                if (!shareDied) return
                if (!isCurrentShare(generation)) return
                logStore.warn(TAG, "Sharing stopped underneath; restarting it")
                synchronized(shareLock) {
                    if (activeShareGeneration == generation) activeShareGeneration = 0L
                }
                delay(RESTART_DELAY_MS)
                addrs = lanAddresses()
            }
        } finally {
            stopSharing(generation)
        }
    }

 // Stop this run's share only. A superseded run whose
 // share a newer run already replaced touches nothing — not
 // the bridge, not the wake lock, not the published state.
    private fun stopSharing(generation: Long) {
        synchronized(shareLock) {
            if (activeShareGeneration != generation) return
            activeShareGeneration = 0L
            bridge.stopShare(generation)
            holdWakeLock(false)
            if (isCurrentShare(generation)) {
                _state.value = _state.value.copy(running = false, clients = 0)
            }
        }
    }

 // Sharing desired off (tunnel down or setting off) as of
 // [generation]: stop the share of any older run. A share a
 // newer run started (active > generation, this emission was
 // delayed) is never touched.
    private fun stopStaleSharing(generation: Long) {
        synchronized(shareLock) {
            val active = activeShareGeneration
            if (active != 0L && active < generation) {
                activeShareGeneration = 0L
                bridge.stopShare(active)
                holdWakeLock(false)
            }
            if (isCurrentShare(generation)) {
                _state.value = _state.value.copy(running = false, clients = 0)
            }
        }
    }

 // A timed lock, renewed every refresh while a device is connected,
 // so a missed release can never hold the CPU for long.
    @Synchronized
    private fun holdWakeLock(hold: Boolean) {
        if (hold) {
            val wl = wakeLock ?: (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "unbar:share")
                .also { it.setReferenceCounted(false); wakeLock = it }
            wl.acquire(WAKE_MS)
        } else {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
    }

    companion object {
        private const val TAG = "Share"
        const val USERNAME = ShareCredentials.DEFAULT_USERNAME
        private const val REFRESH_MS = 5_000L
        private const val IDLE_REFRESH_MS = 30_000L
        private const val WAKE_MS = 60_000L
        private const val RESTART_DELAY_MS = 1_000L
        private val RETRY_BACKOFF_MS = longArrayOf(2_000L, 5_000L, 10_000L, 30_000L)

 // Interfaces that are never the LAN side: mobile data, VPNs,
 // tunnels and 464XLAT.
        private val NOT_LAN = listOf(
            "rmnet", "r_rmnet", "rev_rmnet", "ccmni", "pdp", "v4-", "clat", "tun", "ppp",
            "ipsec", "dummy", "seth", "epdg", "ifb", "sit", "ip6tnl", "lo"
        )

        private fun csv(addrs: List<Address>) = addrs.joinToString(",") { it.ip }

        private fun kindOf(name: String): Kind = when {
            name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") ||
                name == "wlan1" || name == "wlan2" -> Kind.HOTSPOT
            name.startsWith("wlan") -> Kind.WIFI
            name.startsWith("rndis") || name.startsWith("usb") || name.startsWith("ncm") -> Kind.USB
            name.startsWith("bt") -> Kind.BLUETOOTH
            name.startsWith("eth") -> Kind.ETHERNET
            else -> Kind.OTHER
        }

 /** The phone's own private IPv4 addresses on LAN-side interfaces, hotspot first. */
        fun lanAddresses(): List<Address> {
            val out = mutableListOf<Address>()
            val ifaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
            for (ni in ifaces) {
                val name = ni.name.orEmpty().lowercase()
                if (NOT_LAN.any { name.startsWith(it) }) continue
                if (!runCatching { ni.isUp && !ni.isLoopback }.getOrDefault(false)) continue
                for (a in ni.inetAddresses.toList()) {
                    if (a is Inet4Address && a.isSiteLocalAddress) {
                        out.add(Address(a.hostAddress.orEmpty(), kindOf(name)))
                    }
                }
            }
            return out.distinctBy { it.ip }.sortedBy { it.kind.ordinal }
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

 /** Telegram's own proxy link: one tap or scan sets Telegram up. */
        fun telegramLink(s: State, ip: String): String = buildString {
            append("tg://socks?server=").append(ip).append("&port=").append(s.port)
            if (s.requireAuth) append("&user=").append(enc(s.username)).append("&pass=").append(enc(s.password))
        }

 /** A standard proxy URI that v2rayNG, NekoBox, Shadowrocket and similar import. */
        fun socksUri(s: State, ip: String): String = buildString {
            append("socks5://")
            if (s.requireAuth) append(enc(s.username)).append(':').append(enc(s.password)).append('@')
            append(ip).append(':').append(s.port)
        }
    }
}
