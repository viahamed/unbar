package com.breakthebarriers.unbar.data.tunnel

import android.content.Context
import android.os.PowerManager
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.datastore.ShareCredentials
import com.breakthebarriers.unbar.data.logs.LogStore
import com.breakthebarriers.unbar.model.TunnelStatus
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
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLEncoder

/**
 * (1.0.5) Share the connection with other devices on the phone's hotspot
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
        // (1.0.5-beta9) A real setting, default true: the password may be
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

    init {
        scope.launch {
            // A random password for this install, made once on first start.
            runCatching { settingsRepo.ensureSharePassword() }
            val connected = tunnelManager.snapshot.map { it.status == TunnelStatus.CONNECTED }.distinctUntilChanged()
            val config = settingsRepo.settingsFlow
                .map { Config(it.shareEnabled, it.sharePort, it.shareUsername, it.sharePassword, it.shareRequireAuth) }
                .distinctUntilChanged()
            combine(connected, config) { up, cfg -> up to cfg }.collectLatest { (up, cfg) ->
                _state.value = State(
                    enabled = cfg.enabled, port = cfg.port, username = cfg.username, password = cfg.password,
                    requireAuth = cfg.requireAuth,
                    addresses = lanAddresses()
                )
                if (!up || !cfg.enabled) {
                    stopSharing()
                    return@collectLatest
                }
                runSharing(cfg)
            }
        }
    }

    // Runs until the tunnel or the setting changes (collectLatest cancels it).
    private suspend fun runSharing(cfg: Config) {
        // (1.0.5-beta9) No password: empty credentials together. The core
        // accepts that (StartShare) and serves SOCKS5 and HTTP with no
        // auth; the stored username/password stay saved for when the
        // user turns the password back on.
        val user = if (cfg.requireAuth) cfg.username else ""
        val pass = if (cfg.requireAuth) cfg.password else ""
        if (cfg.requireAuth && (user.isEmpty() || pass.isEmpty())) {
            // The install's password is made on first start; never share with
            // a half-set pair when the password is required.
            _state.value = _state.value.copy(running = false, error = null)
            return
        }
        var addrs = lanAddresses()
        try {
            bridge.stopShare() // a stale share on this tunnel, if any
            bridge.startShare(cfg.port, user, pass, csv(addrs))
            logStore.info(TAG, "Sharing on port ${cfg.port} (${addrs.size} LAN address(es))")
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            logStore.warn(TAG, "Sharing could not start: $msg")
            _state.value = _state.value.copy(running = false, error = msg)
            return
        }
        try {
            while (true) {
                val clients = bridge.shareClients().coerceAtLeast(0)
                _state.value = _state.value.copy(running = true, addresses = addrs, clients = clients, error = null)
                holdWakeLock(clients > 0)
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
                val fresh = lanAddresses()
                if (fresh != addrs) {
                    addrs = fresh
                    bridge.setShareAllowedLocal(csv(addrs))
                }
            }
        } finally {
            stopSharing()
        }
    }

    private fun stopSharing() {
        bridge.stopShare()
        holdWakeLock(false)
        _state.value = _state.value.copy(running = false, clients = 0)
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
