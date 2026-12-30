package com.breakthebarriers.unbar.model

enum class ConnectionMode {
    VPN,
    SOCKS
}

enum class ResolverMode {
    DISCOVERY,
    POOL,
    MANUAL
}

// Discovery mode inside Resolver Discovery: the bundled Iran list,
// the user's own Custom resolvers, or a list imported from a
// .txt file. Import behaves exactly like Custom (no discovery, only
// its own list is scanned and used) but keeps its own stored list,
// so switching between Custom and Import never loses either one.
// NETWORK: only the current underlying network's own DNS servers
// (Wi-Fi or mobile, read live from LinkProperties) — no bundled list,
// no Custom/Import list. Like Custom it runs with discovery off; the
// scan keeps only the ones that answer (own per-network pool).
enum class DiscoveryMode {
    BUILTIN,
    CUSTOM,
    IMPORT,
    NETWORK
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    // High contrast (low-vision): a light-based theme with pure
    // black text and borders. Always light, never follows the system
    // dark mode. Appended last so stored names of the other modes and
    // older backups keep their meaning.
    HIGH_CONTRAST
}

enum class AppLanguage(val tag: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    PERSIAN("fa")
}

enum class PerAppRoutingMode {
    ALLOW_ALL_EXCEPT,
    ONLY_SELECTED
}

enum class TunnelStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR
}

enum class LogLevel {
    INFO,
    WARN,
    ERROR
}

data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
)

data class TunnelStats(
    val speedUpBps: Long = 0L,
    val speedDownBps: Long = 0L,
    val latencyMs: Long = 0L,
    val healthyResolvers: Int = 0,
    val totalResolvers: Int = 0,
    val bytesUpSession: Long = 0L,
    val bytesDownSession: Long = 0L,
 // True wire payload bytes from the Go core's Stats()
 // ("wireUp"/"wireDown"): upstream bytes the server acknowledged
 // + downstream payload bytes of data-carrying answers. The
 // dashboard speeds and session totals derive from these, not
 // from bytesUp/DownSession (countingConn bytes handed to the
 // Soar streams, which inflate under backlog). bytesUp/DownSession
 // are kept for the GoStats diagnostic log line.
    val wireUpSession: Long = 0L,
    val wireDownSession: Long = 0L,
 // Every DNS byte on the network, headers, polls and resends
 // included (Go Stats "rawUp"/"rawDown"): what the data plan pays.
 // The session/daily/monthly usage counts these; 0 on an older core.
    val rawUpSession: Long = 0L,
    val rawDownSession: Long = 0L,
    val serverIp: String = "",
 // an older build: country code of the connected server (e.g. "DE"),
 // from the Go core's geoip lookup. "" when unknown.
    val serverCountry: String = "",
 // Psiphon state from the Go core Stats(): enabled/connected, the
 // chosen region, the available egress regions, and the Psiphon
 // exit IP/country shown on Home while Psiphon is on.
    val psiphonEnabled: Boolean = false,
    val psiphonConnected: Boolean = false,
    val psiphonRunning: Boolean = false,
    val psiphonAttempts: Int = 0,
    val psiphonLastErr: String = "",
    val psiphonRegion: String = "",
    val psiphonRegions: List<String> = emptyList(),
 // True once the core has reported a regions list on
 // this tunnel (empty then means no usable region, and the
 // stored known-regions list is cleared); false = not
 // reported yet, keep the stored list.
    val psiphonRegionsReported: Boolean = false,
    val psiphonExitIp: String = "",
    val psiphonExitCountry: String = "",
 // Core progress line while Psiphon connects (server list
 // download, still establishing); "" when idle or on an older
 // core. Logged on change, never carries addresses.
    val psiphonProgress: String = "",
 // Android-computed (TunnelManager, not the Go core): how long
 // Psiphon has been enabled-but-not-connected in this pending
 // stretch, and how many controller attempts it has made in it.
 // The core's psiphonAttempts is cumulative for the tunnel's
 // life, so it alone cannot say "retrying for a while now".
 // Both 0 while Psiphon is off or connected.
    val psiphonPendingMs: Long = 0L,
    val psiphonPendingAttempts: Int = 0,
 // DIAGNOSTIC failed SOCKS dials from the Go core
 // (sequence + "addr: error"), exposed via Stats(). The app logs
 // each one exactly once in View logs, by sequence number.
    val dialErrors: List<DialErrorEntry> = emptyList(),
 // DIAGNOSTIC live tunnel stream count — open SOCKS
 // connections through the Go core (each holds one tunnel stream)
 // and the configured cap (256). Missing on an older core.
    val activeStreams: Int = 0,
    val maxStreams: Int = 0,
 // DIAGNOSTIC total bytes the Go SOCKS5 pipe copied in
 // each direction across all CONNECT connections (bridge <-> tunnel),
 // and whether either direction has stalled (>10 s with no
 // progress while a connection is open). Missing on an older core.
    val socksUpSession: Long = 0L,
    val socksDownSession: Long = 0L,
 // UDP datagrams the core dropped at its per-session
 // inflight cap of 32. Missing on an older core -> 0.
    val udpDropped: Long = 0L,
    val pipeStallUp: Boolean = false,
 // Server liveness for automatic server failover (Go
 // Stats() "serverSilentMs", "resolverErrAgoMs", "serverEverAuth").
 // serverSilentMs: how long the server has left the client's
 // queries without an authenticated answer (0 while idle);
 // resolverErrAgoMs: how long ago a resolver last returned an
 // error answer (-1: none). An older core leaves 0 / -1 / false,
 // which never triggers a failover.
    val serverSilentMs: Long = 0L,
    val resolverErrAgoMs: Long = -1L,
    val serverEverAuth: Boolean = false,
    val pipeStallDown: Boolean = false,
 // DIAGNOSTIC reason the last country lookup failed
 // (both geoip services tried), "" when it succeeded or never
 // ran. Missing on an older core.
    val geoError: String = "",
 // two-stage resolver scan. respondingResolvers
 // is the stage-1 plain-DNS count (a weak signal — it never enters
 // the remembered list); verifiedResolvers / verifiedCount are the
 // Soar-verified paths (sorted by effective RTT — RTT/(1-loss) —
 // uncapped since an older build),
 // the only ones that enter the remembered list; scanRunning is
 // true while a stage-1 full scan is in progress. Missing on an
 // older core — defaults are 0 / empty / false. healthyResolvers
 // is now the Soar-verified count (Go side).
 // Background healthy probe: healthyProbeCount is the size of
 // the Go core's background probe list (the pool, minus any
 // resolver evicted after 3 missed probes in a row). 0 on an
 // older core (field missing).
    val respondingResolvers: Int = 0,
 // Probes completed in the current/most recent scan (0
 // before any scan). Missing on an older core — defaults
 // to 0.
    val testedResolvers: Int = 0,
    val verifiedResolvers: List<VerifiedResolver> = emptyList(),
    val verifiedCount: Int = 0,
 // the last scan's OWN Soar-vetted resolvers —
 // the stage-2 result, independent of whether the tunnel
 // is connected. verifiedResolvers/verifiedCount stay the
 // LIVE client's paths (connection health); scanVerified*
 // is what the scan stepper's stage 2 shows and what gets
 // saved to the remembered list after a scan.
    val scanVerifiedResolvers: List<VerifiedResolver> = emptyList(),
    val scanVerifiedCount: Int = 0,
    val healthyProbeCount: Int = 0,
 // the Go core's current background probe list — the
 // pool minus evicted resolvers. The sync drops evicted entries
 // from the stored pool. Empty on an older core.
    val probeResolvers: List<String> = emptyList(),
 // this session's network DNS servers (Stats()
 // "networkResolvers") — session-only, never stored in the pool.
    val networkResolvers: List<String> = emptyList(),
 // IPv6 through the tunnel — "ok" | "no" | "unknown"
 // (Stats() "ipv6"), and whether the phone has an IPv6 route
 // ("deviceIpv6"). For the log; no UI. "" / false on an older core.
    val ipv6State: String = "",
    val deviceIpv6: Boolean = false,
 // what the core left out of the custom/imported resolver
 // list on the last Start / SetProbeResolvers — Stats()
 // "resolverListWarnings" (English reasons, for the log) and
 // "resolverListDropped" (addresses not used: ranges larger than
 // /20 skipped, or the list truncated to 5000). Empty / 0 on an
 // older core.
    val resolverListWarnings: List<String> = emptyList(),
    val resolverListDropped: Int = 0,
    val scanRunning: Boolean = false,
 // true while a running full scan is paused
 // (Pause button). Missing on an older core — defaults
 // to false.
    val scanPaused: Boolean = false,
 // Connection quality (Home quality card): 0-100 score from
 // the best live path's loss + RTT (see
 // computeQualityScore in TunnelManager). -1 when no live
 // verified path exists (disconnected / no path yet) — the
 // card shows "—" then. Kotlin-only (not from the Go JSON);
 // the stats loop fills it in from the path list.
    val qualityScore: Int = -1
)

// One Soar-verified resolver path the address
// ("IP:53") with its Soar handshake RTT. Only these enter the
// remembered healthy list — plain-DNS responders never do.
data class VerifiedResolver(
    val addr: String,
    val rttMs: Int,
 // which transports carried this resolver — "udp",
 // "tcp" or "udp+tcp" (Go Stats "transport"); "" = unknown
 // (older core), shown with no tag.
    val transport: String = "",
 // share of the resolver's queries lost over
 // the recent window (Go Stats "loss"); null = UNKNOWN — the
 // path had too few outcomes to measure (Go omits it, review
 // fix B2) or an older core sends no loss at all. A measured
 // clean path sends "loss": 0 (non-null). Used for quality
 // ranking, not display. A null loss keeps the stored loss in
 // the pool (see mergeVerified); it never resets a measured
 // loss to 0 — and a measured 0 DOES reset a stored lossy
 // score.
    val loss: Double? = null
)

// One failed SOCKS dial from the Go core (DIAGNOSTIC an older build).
data class DialErrorEntry(
    val seq: Long,
    val msg: String
)

/**
 * (next) The one default for Auto switch (auto_failover), used by the
 * settings read, the initial AppSettings() and the Servers chip's
 * initial value. Off: Auto switch (like Fastest) changes only when the
 * user taps it, never automatically. Users who never tapped it have no
 * stored key, so they simply read this default; nothing is written.
 */
const val DEFAULT_AUTO_FAILOVER = false

data class AppSettings(
    val connectionMode: ConnectionMode = ConnectionMode.VPN,
    val activeServerId: Long? = null,
 // Resolver Discovery only (Pool / Manual / Extra are gone).
 // there is no on/off toggle or country field any
 // more — discovery is always on and the country is always IR.
 // discoveryEnabled / discoveryCountry are kept only so stored
 // settings from earlier versions still read; the UI always
 // saves discoveryEnabled=true and country="IR". Mode selects
 // Built-in (bundled Iranian list, via discovery) or Custom
 // (the user's own resolvers, comma-separated, auto-normalized;
 // discovery is off in Custom mode, so only the field's
 // resolvers are used).
    val discoveryEnabled: Boolean = true,
    val discoveryMode: DiscoveryMode = DiscoveryMode.BUILTIN,
    val customResolvers: List<String> = emptyList(),
 // the cleaned list from the last imported .txt file,
 // its file name and when it was imported (epoch ms, 0 = never).
    val importedResolvers: List<String> = emptyList(),
    val importFileName: String = "",
    val importedAtMs: Long = 0L,
    val discoveryCountry: String = "IR",
    val tcpMode: Boolean = false,
 // resolver scan transport. false = UDP only (default,
 // the pre-an older build scan); true = UDP + TCP/53 — a resolver that
 // answers only over TCP is kept too (the scan takes longer).
 // Handed to the Go core (SetScanTransport) before each scan
 // and at connect (the background pool probe uses it too).
    val scanUdpTcp: Boolean = false,
 // MTU for the VPN tunnel (VPN mode only; SOCKS mode has no TUN).
 // This is the inner TUN packet size, not the outer DNS answer
 // size. 0 = Auto: mirror the underlying interface MTU, clamped
 // to 1280..1500 (no overhead subtracted — inner packets are
 // terminated locally, not encapsulated). A manual value
 // (1280/1400/1500) is used as-is. Applied to the TUN interface
 // and the tunnel bridge together, on next connect.
    val mtu: Int = 0,
 // DNS answer-size cap 0 = Auto (paths probe from 512
 // up to 1232 bytes), 1232 = manual top size from the first query
 // (guarded fallback), otherwise a Soar class boundary:
 // a stored exact class size (legacy 768/1024 migrate to 752/992).
 // Smaller answers are more likely to arrive on a lossy path,
 // larger ones carry more downstream data per round-trip.
 // Applied to the tunnel core on next connect.
    val maxAnswer: Int = 0,
 // Notification toggles (System & Diagnostics). The connection
 // notification itself has no toggle — its permission is a
 // navigation row; only showing live speeds in it is a switch.
    val showSpeedsInNotification: Boolean = true,
 // Switch to another saved server when the current one
 // stops answering. Needs two or more servers. (next) Off by
 // default (DEFAULT_AUTO_FAILOVER); it only changes when the user
 // taps it.
    val autoFailover: Boolean = DEFAULT_AUTO_FAILOVER,
 // On each manual connect (app, tile, widget, Always-On),
 // test the saved servers first and connect to the fastest. Off by
 // default: it makes connecting slower by one probe per server.
    val autoSelectOnConnect: Boolean = false,
 // Kill switch: when the tunnel fails while the user has
 // not asked to disconnect, the service keeps a VPN interface that
 // goes nowhere (all traffic blocked) and keeps retrying, instead
 // of stopping and letting apps go direct. VPN mode only. On by
 // default. Android's own "Always-on VPN" + "Block connections
 // without VPN" (system settings) also covers the app being
 // killed or the phone restarting.
    val killSwitch: Boolean = true,
 // Connection sharing over a hotspot / Wi-Fi (ShareManager).
 // Off by default; a password is required by default. The password is a plain
 // per-install value shown in the app and its QR code (it guards a
 // LAN-only port, and app data is excluded from every backup).
 // The user may turn the password off, for a hotspot or
 // Wi-Fi they trust: Android's and iOS's own Wi-Fi proxy settings
 // have no password field, so a protected share can never work
 // through the system proxy. The Settings screen warns while it is off.
    val shareEnabled: Boolean = false,
    val sharePort: Int = 8090,
    val shareRequireAuth: Boolean = true,
 // The user may set their own username and password (autosaved like
 // every other field); the defaults are "unbar" and a generated one.
    val shareUsername: String = "unbar",
    val sharePassword: String = "",
    val diagnosticLogsEnabled: Boolean = false,
    val socksPort: Int = 1080,
    val socksUsername: String = "",
    val uploadLimitBps: Long = 0L,
    val downloadLimitBps: Long = 0L,
 // On by default (read-time only, never written for the user); a
 // legacy install from before this option keeps its implicit off
 // via an install-origin marker (SettingsRepository).
    val iranGeoBypass: Boolean = true,
    val customBypassList: List<String> = emptyList(),
    val perAppMode: PerAppRoutingMode = PerAppRoutingMode.ALLOW_ALL_EXCEPT,
    val perAppPackages: Set<String> = emptySet(),
 // Psiphon inside Unbar (1.1.0): off by default; when on, app
 // traffic exits through Psiphon from psiphonRegion (ISO code,
 // "" = Auto/fastest, the default) and Psiphon itself rides the Unbar
 // tunnel. psiphonKnownRegions is the last egress-region list
 // Psiphon reported, kept so Settings can list countries before
 // the next connect.
    val psiphonEnabled: Boolean = false,
    val psiphonRegion: String = "", // "" = Auto (fastest)
    val psiphonKnownRegions: List<String> = emptyList(),
 // Show the Psiphon switch + country selector on Home
 // (inside the connection card). On by default; off hides
 // the row completely, Settings keeps full control.
    val psiphonShowOnHome: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM
)

data class TunnelUiSnapshot(
    val status: TunnelStatus = TunnelStatus.DISCONNECTED,
    val mode: ConnectionMode = ConnectionMode.VPN,
    val connectedServerName: String = "",
    val connectedServerZone: String = "",
    val connectedServerIp: String = "",
    val errorMessage: String? = null,
    val stats: TunnelStats = TunnelStats(),
    val connectedSinceMs: Long? = null
)

// Android's own Always-on VPN state for this app, read inside
// the running VpnService (API 29+: isAlwaysOn / isLockdownEnabled).
// Null in TunnelManager when unknown (not connected, or API < 29).
data class SystemVpnProtection(
    val alwaysOn: Boolean,
    val lockdown: Boolean
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

// the user's own resolver list for the selected mode —
// Custom's field or the imported file; empty in Built-in mode.
// Empty in Network mode too: that list is the live network DNS, read by
// TunnelManager (networkModeResolvers), never stored or shared.
fun AppSettings.userResolvers(): List<String> = when (discoveryMode) {
    DiscoveryMode.BUILTIN, DiscoveryMode.NETWORK -> emptyList()
    DiscoveryMode.CUSTOM -> customResolvers
    DiscoveryMode.IMPORT -> importedResolvers
}
