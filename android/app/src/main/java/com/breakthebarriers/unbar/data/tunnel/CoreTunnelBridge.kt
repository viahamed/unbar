package com.breakthebarriers.unbar.data.tunnel

import com.breakthebarriers.unbar.model.DialErrorEntry
import com.breakthebarriers.unbar.model.NetTestResult
import com.breakthebarriers.unbar.model.TunnelStats
import com.breakthebarriers.unbar.model.VerifiedResolver
import core.Core
import core.Tunnel
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Thin Kotlin wrapper around the prebuilt gomobile `unbar-core.aar` (`core.Core` / `core.Tunnel`).
 *
 * NOTE: Verify parameter types (e.g., `Long` vs `Int` for `fd`/`port`) against `unbar-core-sources.jar`
 * once `app/libs/unbar-core.aar` is added to the project. Standard gomobile maps Go `int` and `int64`
 * to Java `long`.
 */
class CoreTunnelBridge {

    companion object {
        private val checkJson = Json { ignoreUnknownKeys = true }

 /**
 * what the Go core will make of a custom resolver
 * list, without a tunnel — Core.CheckResolverList (gomobile:
 * static `core.Core.checkResolverList(String): String`).
 * Returns null when the call or the parse fails (e.g. an
 * older .aar without the symbol), so the UI shows nothing.
 */
        fun checkResolverList(resolversCsv: String): ResolverListCheck? {
            if (resolversCsv.isBlank()) return null
            return runCatching {
                val raw = Core.checkResolverList(resolversCsv)
                val o = checkJson.parseToJsonElement(raw).jsonObject
                ResolverListCheck(
                    count = o["count"]?.jsonPrimitive?.intOrNull ?: 0,
                    dropped = o["dropped"]?.jsonPrimitive?.intOrNull ?: 0,
                    warnings = runCatching { o["warnings"]?.jsonArray }.getOrNull()
                        ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull()?.takeIf { s -> s.isNotBlank() } }
                        ?: emptyList()
                )
            }.getOrNull()
        }
    }

 /** result of [checkResolverList]. */
    data class ResolverListCheck(
        val count: Int,
        val dropped: Int,
        val warnings: List<String>
    )

 // @Volatile so readers outside the @Synchronized
 // setters (stats()/pathStats()/test()/testLatency()) see the
 // latest tunnel without taking the monitor for a parse.
 // Every reader captures it to a local first.
    @Volatile
    private var tunnel: Tunnel? = null

 // Session ownership. The VPN service runs each connect
 // attempt as a generation and claims the Go session with
 // beginSession(generation) before its pre-start setters.
 // start/startSocks/stopSocks/stop all carry the generation:
 // a queued stop for an older generation can never capture and
 // stop a fresh session's tunnel (the old stop() grabbed
 // whatever `tunnel` pointed at when it finally ran).

 // A superseded generation's tunnel object is retired, not
 // dropped: stop(oldGeneration) still stops exactly that
 // object. An unowned tunnel (created for a resolver scan /
 // network test before any connect) is claimed as-is, so its
 // scan/vet state survives into the first session.
    @Volatile
    private var tunnelOwner: Long = 0L
    private val retiredTunnels = mutableMapOf<Long, Tunnel>() // guarded by this
    private val json = Json { ignoreUnknownKeys = true }

 // HTTPS GET through the tunnel (see TunnelHttp).
 // Throws with the core's prefixed message ("status:404", ...).
    fun fetchHttps(url: String, accept: String, maxBytes: Long): String {
        val t = tunnel ?: throw IOException("network:tunnel not started")
        return t.fetchHTTPS(url, accept, maxBytes)
    }

 // App-private folder for the downloaded geo lists. Applied
 // to every tunnel object this bridge creates, so a new tunnel loads
 // the lists from disk and, on its first connect with none there,
 // downloads them once.
    @Volatile
    private var geoDir: String? = null

 // Whether the screen is on, applied to
 // every tunnel object this bridge creates (like geoDir), so a
 // reconnect keeps the screen-off probe cadence.
    @Volatile
    private var screenOn: Boolean = true

 /**
 * Claim the Go session for [owner] (a VPN-service
 * generation). Must be called before the pre-start setters so
 * they apply to this owner's tunnel object. Idempotent for the
 * same owner.
 */
    @Synchronized
    fun beginSession(owner: Long) {
        if (owner == 0L) return
        if (tunnelOwner == owner) {
            ensureCreated()
            return
        }
        val existing = tunnel
        if (existing != null && tunnelOwner == 0L) {
 // Unowned scan/test tunnel: claim it, preserving the
 // state the setters/scan already stored on it.
            tunnelOwner = owner
            return
        }
        if (existing != null) {
 // Previous owner's object: retire it so its owner's
 // stop() can still stop exactly it, and give this
 // owner a fresh object. The fresh object gets geoDir /
 // screen state from ensureCreated(); every other
 // per-session value is re-applied by the connect path
 // before start().
            retiredTunnels[tunnelOwner] = existing
        }
        tunnel = null
        tunnelOwner = owner
        ensureCreated()
    }

    @Synchronized
    fun ensureCreated(): Tunnel {
        return tunnel ?: Core.newTunnel().also { t ->
            geoDir?.let { runCatching { t.setGeoDir(it) } }
            applyPsiphonTo(t, psiphonEnabled, psiphonRegion, psiphonDataDir)
            runCatching { t.setDiagnosticLogging(diagnosticLogging) }
            tunnel = t
 // After the publish: pairs with setScreenOn (both fields
 // volatile), so a change racing this create is never lost.
            runCatching { t.setScreenOn(screenOn) }
        }
    }

 // Tunnel.SetScreenOn — with the screen off
 // the core's background resolver probe runs every 2 min, UDP only.
 // Not @Synchronized: it is called from the screen receiver on the
 // main thread and must never wait behind a blocking start(); the Go
 // setter is a lock-free atomic store. runCatching: a no-op against
 // an older .aar without the symbol.
    fun setScreenOn(on: Boolean) {
        screenOn = on
        tunnel?.let { runCatching { it.setScreenOn(on) } }
    }

    @Synchronized
    fun setGeoDir(dir: String) {
        geoDir = dir
        tunnel?.let { runCatching { it.setGeoDir(dir) } }
    }

 // Network test (core/nettest.go). Read-only: never changes
 // the running tunnel or any setting.
    fun startNetworkTest(systemCsv: String, resolversCsv: String): Boolean {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return false
        return runCatching { t.startNetworkTest(systemCsv, resolversCsv) }.getOrDefault(false)
    }

    fun stopNetworkTest() {
        runCatching { tunnel?.stopNetworkTest() }
    }

    fun networkTestResult(): NetTestResult? {
        val t = tunnel ?: return null
        return runCatching {
            json.decodeFromString(NetTestResult.serializer(), t.networkTestResult())
        }.getOrNull()
    }

 /** "Update geo files": false when one is already running. */
    fun updateGeoFiles(): Boolean {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return false
        return runCatching { t.updateGeoFiles() }.getOrDefault(false)
    }

 /** State of the geo lists; null if the core call fails. */
    fun geoFilesInfo(): GeoFilesInfo? {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return null
        return runCatching {
            val o = json.parseToJsonElement(t.geoFilesInfo()).jsonObject
            GeoFilesInfo(
                loaded = o["loaded"]?.jsonPrimitive?.content == "true",
                version = o["version"]?.jsonPrimitive?.content.orEmpty(),
                updatedAtMs = o["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                ranges = o["ranges"]?.jsonPrimitive?.intOrNull ?: 0,
                domains = o["domains"]?.jsonPrimitive?.intOrNull ?: 0,
                updating = o["updating"]?.jsonPrimitive?.content == "true",
                error = o["error"]?.jsonPrimitive?.content.orEmpty(),
                errorCode = o["errorCode"]?.jsonPrimitive?.content.orEmpty(),
                errorAtMs = o["errorAt"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        }.getOrNull()
    }

    data class GeoFilesInfo(
        val loaded: Boolean,
        val version: String,
        val updatedAtMs: Long,
        val ranges: Int,
        val domains: Int,
        val updating: Boolean,
 /** Raw reason of the last failure: for the log only, never shown. */
        val error: String,
 /** That reason classified by the core (timeout, no_network, blocked,
 * bad_file, storage, unknown); "" after success or from an old core. */
        val errorCode: String = "",
        val errorAtMs: Long = 0L
    )

 /**
 * Start the tunnel for [owner]. Returns false without
 * touching anything when [owner] no longer owns the session
 * (superseded by a newer generation), so a stale connect
 * attempt cannot start — or restart — a fresh session's core.
 */
    @Synchronized
    fun start(
        owner: Long,
        zone: String,
        serverKeyB64: String,
        resolvers: List<String>,
        discoveryEnabled: Boolean,
        country: String,
        tcpMode: Boolean
    ): Boolean {
        if (tunnelOwner != owner) return false
        val t = ensureCreated()
        val resolversCsv = resolvers.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")
 // Go core expects tcpMode as a string: "auto" (default), "on", "only" or "off".
 // The app exposes only "auto" and "on" via the TCP toggle
 // "only" and "off" are edge cases the
 // toggle deliberately does not offer.
        t.start(zone, serverKeyB64, resolversCsv, discoveryEnabled, country, if (tcpMode) "on" else "auto")
        return true
    }

 /** Owner-tagged startSocks; false when superseded. */
    @Synchronized
    fun startSocks(owner: Long, port: Int, user: String, pass: String): Boolean {
        if (tunnelOwner != owner) return false
        val t = tunnel ?: return false
        t.startSocks(port.toLong(), user, pass)
        return true
    }

 /**
 * Owner-tagged stopSocks: stops the SOCKS listener of
 * [owner]'s tunnel object (current or retired), never a fresh
 * session's. The Go call runs outside the monitor, like stop().
 */
    fun stopSocks(owner: Long) {
        val t: Tunnel?
        synchronized(this) {
            t = if (tunnelOwner == owner) tunnel else retiredTunnels[owner]
        }
        runCatching { t?.stopSocks() }
    }

 // Connection sharing over a hotspot / Wi-Fi (core/share.go).
 // Owner-tagged like the SOCKS session: [owner] is ShareManager's
 // run generation, so a previous run's late stop (collectLatest
 // cancellation finally) can never stop the share a newer run
 // just started on the new tunnel. Throws with the core's
 // message, e.g. "port 8090 is already in use".
    private var shareOwner: Long = 0L // guarded by this

    @Synchronized
    fun startShare(owner: Long, port: Int, user: String, pass: String, allowedLocalCsv: String) {
        val t = tunnel ?: throw IllegalStateException("tunnel not started")
 // A stale share on this tunnel (previous run/config)
 // goes first, atomically with the start under this monitor.
        runCatching { t.stopShare() }
        shareOwner = 0L
        t.startShare(port.toLong(), user, pass, allowedLocalCsv)
        shareOwner = owner
    }

    @Synchronized
    fun setShareAllowedLocal(owner: Long, allowedLocalCsv: String) {
        if (shareOwner != owner) return
        tunnel?.setShareAllowedLocal(allowedLocalCsv)
    }

 /** Stop only [owner]'s share; a newer run's share is untouched. */
    @Synchronized
    fun stopShare(owner: Long) {
        if (shareOwner != owner) return
        shareOwner = 0L
        runCatching { tunnel?.stopShare() }
    }

 /** Devices with a connection open now; -1 when [owner]'s share is off. */
    @Synchronized
    fun shareClients(owner: Long): Int =
        if (shareOwner != owner) -1 else tunnel?.shareClients()?.toInt() ?: -1

    @Synchronized
    fun setBandwidthLimit(upBps: Long, downBps: Long) {
        tunnel?.setBandwidthLimit(upBps, downBps)
    }

 // Psiphon inside Unbar (1.1.0): the user's switch + exit country
 // + app-private data dir. Applied to every tunnel object this
 // bridge creates (like geoDir) so a reconnect keeps it, and live
 // to the running tunnel: the Go core restarts its Psiphon
 // controller on a toggle/country change while connected.
    @Volatile
    private var psiphonEnabled: Boolean = false
    @Volatile
    private var psiphonRegion: String = "" // "" = Auto (fastest)
    @Volatile
    private var psiphonDataDir: String = ""

    // Bumped on every explicit setPsiphon. A caller applying a
    // settings snapshot it read earlier (app startup, the connect
    // path) captures this before the read and applies through
    // setPsiphonIfUnchanged, so a user toggle that landed after
    // the read is never overwritten by the older snapshot.
    @Volatile
    private var psiphonApplyGeneration: Long = 0

    fun psiphonGeneration(): Long = psiphonApplyGeneration

 // The Psiphon switch last applied (cached) here, for the stats
 // loop's settings/core agreement check.
    fun psiphonDesiredEnabled(): Boolean = psiphonEnabled

    // Re-applies the cached choice to the live tunnel. The stats
    // loop calls this when the core disagrees with the setting, so
    // a failed setPsiphon is retried instead of leaving the pill
    // claiming Psiphon while traffic exits elsewhere.
    @Synchronized
    fun reapplyPsiphon() {
        val t = tunnel ?: return
        applyPsiphonTo(t, psiphonEnabled, psiphonRegion, psiphonDataDir)
    }

 // Where bridge failures that must not pass silently are reported
 // (the in-app log; set by AppContainer). Never given secrets.
    @Volatile
    var failureLog: ((String) -> Unit)? = null

    @Synchronized
    fun setPsiphon(enabled: Boolean, region: String, dataDir: String) {
        psiphonApplyGeneration++
        psiphonEnabled = enabled
        psiphonRegion = region
        psiphonDataDir = dataDir
 // No Go tunnel yet (process start, tile/widget wake-up while
 // disconnected): only cache. ensureCreated applies the cached
 // values to the tunnel object when one is actually needed, so
 // this setter no longer allocates a Go Tunnel by itself.
        val t = tunnel ?: return
        applyPsiphonTo(t, enabled, region, dataDir)
    }

 // Applies the Psiphon choice to [t]. A failure (a Go panic, or an
 // older core without the method) is logged instead of swallowed:
 // otherwise the UI says Psiphon while the core runs without it.
    private fun applyPsiphonTo(t: Tunnel, enabled: Boolean, region: String, dataDir: String) {
        runCatching { t.setPsiphon(enabled, region, dataDir) }
            .onFailure { e ->
                runCatching {
                    failureLog?.invoke("setPsiphon failed (${e.javaClass.simpleName}); Psiphon may not match the setting")
                }
            }
    }

    // Applies only when no explicit setPsiphon (a user toggle, a
    // restore, a live-settings snapshot) happened since
    // [generation] was captured. False = skipped; the newer apply
    // already carries the current choice, and ensureCreated
    // re-applies the cached values to any new tunnel object.
    @Synchronized
    fun setPsiphonIfUnchanged(
        generation: Long,
        enabled: Boolean,
        region: String,
        dataDir: String
    ): Boolean {
        if (generation != psiphonApplyGeneration) return false
        setPsiphon(enabled, region, dataDir)
        return true
    }

    @Synchronized
    fun setGeoBypass(enabled: Boolean) {
        tunnel?.setGeoBypass(enabled)
    }

 // DNS answer-size cap 0 = Auto, 1232 = manual top size
 // from the first query, otherwise a Soar class boundary 512+48k.
 // Stored on the Go tunnel; Start() reads it
 // when building the client config, so it applies on next connect.
 // ensureCreated() so the value also sticks when called before the
 // first connect in this process. Go `int` maps to Java `long`.
    @Synchronized
    fun setMaxAnswer(value: Int) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setMaxAnswer(value.toLong()) }
    }

 // diagnostic logging in the Go core — whether
 // recordDialError keeps failed-dial destinations in Stats().
 // Off by default (Go zero value); the app sets it from its
 // Diagnostic logs setting before connecting and on every
 // toggle. Cached like setPsiphon: with no Go tunnel yet the
 // value is applied by ensureCreated, so it sticks before the first
 // connect without the startup apply creating a Go Tunnel just to
 // store it. runCatching: a no-op against an older .aar without the
 // symbol (the Go default is off).
    @Volatile
    private var diagnosticLogging: Boolean = false

    @Synchronized
    fun setDiagnosticLogging(enabled: Boolean) {
        diagnosticLogging = enabled
        val t = tunnel ?: return
        runCatching { t.setDiagnosticLogging(enabled) }
    }

    @Synchronized
    fun setBypassDomains(domains: List<String>) {
        val csv = domains.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")
        tunnel?.setBypassDomains(csv)
    }

    fun stats(): TunnelStats {
        val t = tunnel
        val raw = runCatching { t?.stats() }.getOrNull() ?: return TunnelStats()
        return parseStatsJson(raw)
    }

 // one raw Stats() fetch, parsed once into both the
 // counters and the resolver-path list. The watchdog reads
 // this once per tick instead of calling stats() four times
 // plus pathStats() (each re-fetching and re-parsing the JSON).
    data class StatsSnapshot(
        val stats: TunnelStats = TunnelStats(),
        val paths: List<SoarPathStat> = emptyList()
    )

    fun statsSnapshot(): StatsSnapshot {
        val t = tunnel
        val raw = runCatching { t?.stats() }.getOrNull()
            ?: return StatsSnapshot()
        return StatsSnapshot(parseStatsJson(raw), parsePathStatsJson(raw))
    }

 // DIAGNOSTIC one tunnel resolver path, as reported
 // by the Go core's Stats() "pathStats" array (soar.PathStat).
 // rttMs is converted from the Go time.Duration (nanoseconds).
 // lastSuccess is "" when the path has never carried an
 // authenticated answer (Go zero time).
    data class SoarPathStat(
        val resolver: String = "",
        val transport: String = "",
        val verified: Boolean = false,
        val suspended: Boolean = false,
        val healthy: Boolean = false,
 // Added by discovery (Go PathStat "candidate"): not vetted yet,
 // so it never counts as a dead path in the quality score.
        val candidate: Boolean = false,
        val rttMs: Long = 0L,
        val loss: Double = 0.0,
        val inflight: Int = 0,
        val window: Double = 0.0,
        val nameLen: Int = 0,
        val answerLimit: Int = 0,
        val sizeTest: Int = 0, // answer size on trial, bytes
        val sizeCeil: Int = 0, // failed size this path settled below, bytes
        val successes: Int = 0,
        val lastSuccess: String = "",
 // per-path outcome breakdown from the Go
 // core's PathStat (succ/late/expired/never/heldMeanMs/
 // heldMaxMs/dataAns/emptyAns/downBytes/upBytes). All default to 0
 // so JSON from an older core without them still parses.
        val succ: Int = 0,
        val late: Int = 0,
        val expired: Int = 0,
        val never: Int = 0,
        val heldMeanMs: Long = 0,
        val heldMaxMs: Long = 0,
        val dataAns: Int = 0,
        val emptyAns: Int = 0,
        val downBytes: Long = 0,
 // Upstream payload bytes the server acknowledged,
 // session-wide (same on every path).
        val upBytes: Long = 0,
 // Session-wide poll telemetry from the Go core's
 // PathStat (liveQueries/wantQueries/backlog/maxInflight): whether
 // the download is pinned at MaxInflight (live == want == max) or
 // starved for answers (live < want). Same on every path; missing
 // on an older core defaults to 0.
        val liveQueries: Int = 0,
        val wantQueries: Int = 0,
        val backlog: Int = 0,
        val maxInflight: Int = 0,
 // upload scheduling diagnostics (session-wide).
        val lightN: Int = 0,
        val lightSlow: Int = 0,
        val lightLatMeanMs: Long = 0,
        val lightLatMaxMs: Long = 0,
        val slowBulk: Long = 0,
        val leaderRots: Int = 0,
        val collapseCap: Int = 0,
        val lightEwmaMs: Long = 0L,
        val rateCap: Int = 0, // per-resolver q/s cap
        val upRate: Long = 0,
 // light replies this path carried, their mean latency, slow count
        val lightPathN: Int = 0,
        val lightPathMeanMs: Long = 0L,
        val lightPathSlow: Int = 0,
        val abandonedUp: Long = 0L, // acked upload with no reply after it
        val ackedUp: Long = 0L, // acked stream bytes, each once
        val sentUp: Long = 0L, // stream payload put on the wire
        val retxUp: Long = 0L, // of sentUp, re-sent or duplicated
        val holeRepairs: Int = 0, // oldest-hole resends this session
    )

 // DIAGNOSTIC parse the "pathStats" array out of
 // the Go Stats() JSON. Missing/empty/malformed (e.g. an older
 // core build) yields an empty list, never a crash — the
 // watchdog logs a single "unavailable" note in that case.
 // Soar stream close records since the last
 // call, one per line (see core Tunnel.DrainStreamLog). Empty when not
 // connected, nothing ended, or the core predates it.
    fun drainStreamLog(): List<String> {
        val t = tunnel ?: return emptyList()
        val raw = runCatching { t.drainStreamLog() }.getOrNull() ?: return emptyList()
        return raw.lines().filter { it.isNotBlank() }
    }

    fun pathStats(): List<SoarPathStat> {
        val t = tunnel
        val raw = runCatching { t?.stats() }.getOrNull() ?: return emptyList()
        return parsePathStatsJson(raw)
    }

 // Shared parser for statsSnapshot() and pathStats(): the
 // "pathStats" array out of one Go Stats() JSON document.
    private fun parsePathStatsJson(raw: String): List<SoarPathStat> {
        return runCatching {
            val arr = json.parseToJsonElement(raw).jsonObject["pathStats"]?.jsonArray
                ?: return emptyList()
            arr.mapNotNull { el ->
                runCatching {
                    val o = el.jsonObject
                    fun str(key: String): String =
                        o[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: ""
                    fun bool(key: String): Boolean =
                        o[key]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    fun int(key: String): Int =
                        o[key]?.jsonPrimitive?.intOrNull ?: 0
                    fun long(key: String): Long =
                        o[key]?.jsonPrimitive?.longOrNull ?: 0L
                    fun double(key: String): Double =
                        o[key]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    val lastSuccess = str("last_success").takeUnless { it.startsWith("0001") } ?: ""
                    SoarPathStat(
                        resolver = str("resolver"),
                        transport = str("transport"),
                        verified = bool("verified"),
                        suspended = bool("suspended"),
                        healthy = bool("healthy"),
                        candidate = bool("candidate"),
                        rttMs = long("rtt") / 1_000_000L,
                        loss = double("loss"),
                        inflight = int("inflight"),
                        window = double("window"),
                        nameLen = int("name_len"),
                        answerLimit = int("answer_limit"),
                        sizeTest = int("size_test"),
                        sizeCeil = int("size_ceil"),
                        successes = int("successes"),
                        lastSuccess = lastSuccess,
 // outcome breakdown — keys
 // match the Go PathStat json tags exactly;
 // missing on an older core defaults to 0.
                        succ = int("succ"),
                        late = int("late"),
                        expired = int("expired"),
                        never = int("never"),
                        heldMeanMs = long("heldMeanMs"),
                        heldMaxMs = long("heldMaxMs"),
                        dataAns = int("dataAns"),
                        emptyAns = int("emptyAns"),
                        downBytes = long("downBytes"),
                        upBytes = long("upBytes"),
 // Poll telemetry — keys match the
 // Go PathStat json tags exactly; missing on an
 // older core defaults to 0.
                        liveQueries = int("liveQueries"),
                        wantQueries = int("wantQueries"),
                        backlog = int("backlog"),
                        maxInflight = int("maxInflight"),
                        lightN = int("lightN"),
                        lightSlow = int("lightSlow"),
                        lightLatMeanMs = long("lightLatMeanMs"),
                        lightLatMaxMs = long("lightLatMaxMs"),
                        slowBulk = long("slowBulk"),
                        leaderRots = int("leaderRots"),
                        collapseCap = int("collapseCap"),
                        lightEwmaMs = long("lightEwmaMs"),
                        rateCap = int("rateCap"),
                        upRate = long("upRate"),
                        lightPathN = int("lightPathN"),
                        lightPathMeanMs = long("lightPathMeanMs"),
                        lightPathSlow = int("lightPathSlow"),
                        abandonedUp = long("abandonedUp"),
                        ackedUp = long("ackedUp"),
                        sentUp = long("sentUp"),
                        retxUp = long("retxUp"),
                        holeRepairs = long("holeRepairs").toInt(),
                    )
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

 // The Go Test() returns "" on success or an error message. The old
 // code ignored that and measured wall-clock time, so a dial that
 // failed fast (~1ms) was reported as a 1ms ping and overwrote the
 // real probe value. Only a successful test yields a real RTT; a
 // failure returns -1 so the stats loop keeps the last good value.
    fun test(): Long {
        val t = tunnel ?: return -1L
        val started = System.currentTimeMillis()
        val err = runCatching { t.test() }.getOrNull() ?: return -1L
        if (err.isNotEmpty()) return -1L
        return (System.currentTimeMillis() - started).coerceAtLeast(1L)
    }

 // Real network latency the Go core measures an HTTP
 // GET to https://www.gstatic.com/generate_204 through the
 // tunnel and returns the time-to-response in ms, or -1 on
 // failure. Unlike test() (dial-based, ~1ms on an established
 // tunnel session because it only opens a stream), this is a real
 // RTT. Used for the DISPLAYED latency only; test() stays the
 // health/connectivity check.
    fun testLatency(): Long {
        val t = tunnel ?: return -1L
        return runCatching { t.testLatency() }.getOrDefault(-1L)
    }

 // start a one-off full resolver scan in
 // the Go core (stage-1 plain-DNS pre-filter over the full list,
 // then Soar handshake vetting of the top candidates).
 // Non-blocking — Go runs it in a goroutine; Stats() reports
 // scanRunning while it runs and the verified list when it
 // lands. ensureCreated() so the button also works before the
 // first connect in this process (the tunnel object is null
 // until start()). Call setProbeResolvers() first: a fresh
 // tunnel object has an empty probe list (only Start sets it),
 // so TestResolvers on it would be a no-op.
    @Synchronized
    fun testResolvers() {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.testResolvers() }
    }

 // stop / pause / resume a running full scan. The Go
 // core's StopScan cancels the scan (in-flight probes finish,
 // no new probes launch, partial results kept); PauseScan holds
 // it (no new probe starts until ResumeScan) and Stop still
 // wins over a pause. All three are no-ops when no scan is
 // running, never a crash. Requires the Go core's new methods
 // — the generated binding only exists once the Go side lands
 // and the .aar is rebuilt.
    @Synchronized
    fun stopScan() {
        val t = tunnel ?: return
        runCatching { t.stopScan() }
    }

    @Synchronized
    fun pauseScan() {
        val t = tunnel ?: return
        runCatching { t.pauseScan() }
    }

    @Synchronized
    fun resumeScan() {
        val t = tunnel ?: return
        runCatching { t.resumeScan() }
    }

 // set the full resolver list the stage-1
 // prober scans, from the current settings, without starting a
 // tunnel. Built-in mode passes an empty list with discovery on
 // — the Go side then uses the bundled list; Custom mode passes
 // the user's own resolvers. Requires the Go core's
 // SetProbeResolvers() — the generated binding only exists once
 // the Go side lands and the .aar is rebuilt.
    @Synchronized
 // store the selected server's zone + public key (+
 // country + TCP mode) for the scan's stage-2 Soar vetting,
 // without starting the tunnel. The Go core used to get these
 // only from Start() (on connect), so a scan before the first
 // connect in a fresh app session had no credentials and
 // vetting always returned empty. Call before testResolvers()
 // with the active server's zone + key; invalid input is
 // ignored by the Go side. ensureCreated() so it also works
 // before the first connect in this process. tcpMode is the
 // Boolean toggle (false = "auto", true = "on"), converted
 // here like start() does — the Go side takes a string.
    fun setVetCredentials(zone: String, serverKeyB64: String, country: String, tcpMode: Boolean) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setVetCredentials(zone, serverKeyB64, country, if (tcpMode) "on" else "auto") }
    }

 // resolver scan transport. Go Tunnel.SetScanTransport
 // takes "udp" (default) or "udp+tcp"; it applies to the next
 // scan and to the background pool probe. ensureCreated() so it
 // sticks when set before the first connect. Needs the rebuilt
 // .aar (gomobile: core.Tunnel.setScanTransport(String)).
    @Synchronized
    fun setScanTransport(udpTcp: Boolean) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setScanTransport(if (udpTcp) "udp+tcp" else "udp") }
    }

    @Synchronized
    fun setProbeResolvers(resolversCsv: String, discoveryEnabled: Boolean) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setProbeResolvers(resolversCsv, discoveryEnabled) }
    }

 // Background healthy probe (top 24): hand the Go core the
 // remembered healthy resolvers so its 30s loop re-probes only
 // them — never the full 2,307. The Kotlin side calls this
 // after a Test scan lands (with the fresh verified list) and
 // at connect (with the stored remembered list). Requires the
 // Go core's SetHealthyProbeResolvers() — the generated binding
 // only exists once the Go side lands and the .aar is rebuilt.
    @Synchronized
    fun setHealthyProbeResolvers(addrs: List<String>) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setHealthyProbeResolvers(addrs.joinToString(",")) }
    }

 // Discovery candidates hand the Go core the rest of
 // the remembered pool (pool minus the fast-start seed) so the
 // Soar client vets them as Discovery candidates at Start.
 // Must be called BEFORE start() — Start reads the stored list
 // when building the client config. Requires the Go core's
 // SetDiscoveryCandidates() — the generated binding only exists
 // once the Go side lands and the .aar is rebuilt.
    @Synchronized
    fun setDiscoveryCandidates(addrs: List<String>) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setDiscoveryCandidates(addrs.joinToString(",")) }
    }

 // Custom / Import user candidates: the rest of the
 // list's verified pool plus the user's whole list (ranges allowed).
 // Before start(), like setDiscoveryCandidates; empty clears it.
 // The core then vets them with Soar Discovery (no bundled list).
    @Synchronized
    fun setUserCandidates(entries: List<String>) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setUserCandidates(entries.joinToString(",")) }
    }

 // Live candidate feed (scan #1): hand newly
 // scan-verified resolvers to the RUNNING client, so Discovery
 // vets them (while healthy < Want, at pace) instead of waiting
 // for the next connect. Safe while disconnected — the Go side
 // stages them for the next Start (review fix S6).
 // Requires the Go core's AddDiscoveryCandidates().
    @Synchronized
    fun addDiscoveryCandidates(addrs: List<String>) {
        if (addrs.isEmpty()) return
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.addDiscoveryCandidates(addrs.joinToString(",")) }
    }

 // The underlying network's own DNS servers ("ip:53",
 // "[v6]:53"), for THIS session only; [preferred] is the subset a
 // network test on this network found carrying the tunnel. Must be
 // called BEFORE start(), like setDiscoveryCandidates. The core adds
 // them to the Soar lists (Built-in mode) and its 30s probe, and
 // never to anything persisted (see Tunnel.SetNetworkResolvers).
    @Synchronized
    fun setNetworkResolvers(all: List<String>, preferred: List<String>) {
        val t = runCatching { ensureCreated() }.getOrNull() ?: return
        runCatching { t.setNetworkResolvers(all.joinToString(","), preferred.joinToString(",")) }
    }

 // fail-fast probe for the loopback SOCKS5
 // listener. startSocks() returning without a Go error only
 // proves the listen call did not fail at once; a plain TCP
 // connect proves the listener is actually accepting before
 // the bridge is started on top of it, instead of letting
 // the watchdog discover a dead SOCKS backend 20s later.
 // Retries briefly: the listener is up as soon as StartSocks
 // returns, so a slow first accept still passes. The probe
 // socket is closed at once — the Go server just sees an EOF
 // on a connection that never sent a greeting.
    fun verifySocksListening(port: Int, timeoutMs: Long = 2_000L): Boolean {
        val deadlineMs = System.currentTimeMillis() + timeoutMs
        while (true) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 200)
                    return true
                }
            } catch (_: Exception) {
 // Not accepting yet (or refused) — retry until the deadline.
            }
            if (System.currentTimeMillis() >= deadlineMs) return false
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
    }

 // Owners of Go tunnel objects older than [boundExclusive]:
 // the current object plus every retired one. The VPN service
 // uses this during teardown so a session orphaned by a service
 // restart (its per-instance owner fields reset, while this
 // application-singleton bridge kept the object) is still
 // stopped before a fresh connect claims the pipeline. Owners
 // at or after the bound belong to a fresher session and are
 // never returned.
    fun staleOwnersBefore(boundExclusive: Long): List<Long> = synchronized(this) {
        buildList {
            if (tunnelOwner in 1 until boundExclusive) add(tunnelOwner)
            retiredTunnels.keys.filterTo(this) { it in 1 until boundExclusive }
        }.distinct()
    }

 // capture the tunnel under the monitor, null
 // the field, then stop the captured instance OUTSIDE the
 // lock. Verified against core/tunnel.go: Go Stop() is safe
 // to call without the Kotlin monitor and idempotent —
 // stopOnce closes stopCh once, then it grabs the tun/SOCKS/
 // client pointers under the Go mutex, nils them, and closes
 // each after releasing it (client.Close runs with a 2s
 // deadline in a goroutine). StopSocks() follows the same
 // grab-under-lock / close-after-unlock pattern. Holding the
 // Kotlin monitor across those blocking Go calls used to let
 // a stuck stop freeze every other bridge call.

 // Owner-tagged: only [owner]'s tunnel object (current
 // or retired) is captured and stopped. A queued stop for an
 // older generation is a no-op for a fresh session, and
 // repeating stop(owner) is idempotent (the object is claimed
 // exactly once). Returns true when an object was stopped.
    fun stop(owner: Long): Boolean {
        if (owner == 0L) return false
        val t: Tunnel?
        synchronized(this) {
            t = when {
                tunnelOwner == owner -> tunnel.also {
                    tunnel = null
                    tunnelOwner = 0L
                }
                else -> retiredTunnels.remove(owner)
            }
        }
        if (t == null) return false
 // no detachTun — the Go tunstack is the iOS
 // data plane and is never attached on Android, so there is
 // nothing to detach.
        runCatching { t.stopSocks() }
        runCatching { t.stop() }
        return true
    }

    private fun parseStatsJson(raw: String): TunnelStats {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            fun longOf(vararg keys: String): Long {
                for (k in keys) {
                    obj[k]?.jsonPrimitive?.longOrNull?.let { return it }
                }
                return 0L
            }
            fun intOf(vararg keys: String): Int {
                for (k in keys) {
                    obj[k]?.jsonPrimitive?.intOrNull?.let { return it }
                }
                return 0
            }
            fun strOf(vararg keys: String): String {
                for (k in keys) {
                    obj[k]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
                return ""
            }
            fun boolOf(vararg keys: String): Boolean {
                for (k in keys) {
 // JsonPrimitive has no nullable-boolean accessor
 // in this project's kotlinx.serialization version,
 // so parse the raw literal: "true"/"false" for a
 // JSON boolean (content is the same string for
 // a JSON string "true"/"false"; anything else
 // yields null and falls through).
                    obj[k]?.jsonPrimitive?.content?.toBooleanStrictOrNull()?.let { return it }
                }
                return false
            }

 // DIAGNOSTIC failed SOCKS dials from the Go core
 // ("dialErrors": [{"seq":n, "msg":"addr: error"}]).
 // Missing/empty on an older core build — defaults to none.
            fun dialErrorsOf(): List<DialErrorEntry> {
                val arr = runCatching { obj["dialErrors"]?.jsonArray }.getOrNull() ?: return emptyList()
                return arr.mapNotNull { el ->
                    runCatching {
                        val o = el.jsonObject
                        val seq = o["seq"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                        val msg = o["msg"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        DialErrorEntry(seq = seq, msg = msg)
                    }.getOrNull()
                }
            }

 // the Soar-verified resolver paths
 // from the Go Stats() "verifiedResolvers" array
 // ([{"addr": "IP:53", "rttMs": n}], sorted by effective
 // RTT — RTT/(1-loss) — uncapped since an older build).
 // Missing/empty/malformed (e.g. an older core build)
 // yields an empty list, never a crash.
 // the same shape carries "scanVerified" —
 // the last scan's own vetted list — so the parser
 // takes the key.
            fun verifiedResolversOf(key: String = "verifiedResolvers"): List<VerifiedResolver> {
                val arr = runCatching { obj[key]?.jsonArray }.getOrNull() ?: return emptyList()
                return arr.mapNotNull { el ->
                    runCatching {
                        val o = el.jsonObject
                        val addr = o["addr"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val rttMs = o["rttMs"]?.jsonPrimitive?.intOrNull ?: 0
 // "transport" — missing on an older
 // core, then "" (no tag shown).
                        val transport = o["transport"]?.jsonPrimitive?.content?.trim().orEmpty()
 // "loss" —
 // null when ABSENT: unknown (too few outcomes
 // on the Go side) or an older core. A measured
 // clean path sends "loss": 0. Do NOT default
 // to 0.0 here: that would erase a stored loss.
                        val loss = o["loss"]?.jsonPrimitive?.doubleOrNull
                        VerifiedResolver(addr = addr, rttMs = rttMs, transport = transport, loss = loss)
                    }.getOrNull()
                }
            }

 // the Go core's current background probe list
 // ("probeResolvers": ["IP:53", ...]). Missing/empty/
 // malformed (e.g. an older core build) yields an empty
 // list, never a crash.
            fun stringListOf(key: String): List<String> {
                val arr = runCatching { obj[key]?.jsonArray }.getOrNull() ?: return emptyList()
                return arr.mapNotNull { el ->
                    runCatching { el.jsonPrimitive.content }.getOrNull()?.takeIf { it.isNotBlank() }
                }
            }

 // Go core Stats() keys are "up", "down", "rttMs", "state",
 // "serverIP", "serverCountry", "healthyResolvers",
 // "totalResolvers" — match those first (older snake_case
 // only). NOTE: "up"/"down" are CUMULATIVE session bytes, so
 // they map to bytesUpSession/bytesDownSession only. The live
 // speed (speedUpBps/speedDownBps) is NOT in the JSON; the
 // TunnelManager computes it from the per-tick deltas.
            TunnelStats(
                speedUpBps = longOf("speed_up", "upload_bps", "up_bps", "tx_bps"),
                speedDownBps = longOf("speed_down", "download_bps", "down_bps", "rx_bps"),
                latencyMs = longOf("rttMs", "latency_ms", "rtt_ms", "ping_ms"),
                healthyResolvers = intOf("healthyResolvers", "healthy_resolvers", "active_resolvers", "resolvers_ok"),
                totalResolvers = intOf("totalResolvers", "total_resolvers", "resolvers_total"),
                bytesUpSession = longOf("up", "bytes_up", "tx_bytes", "upload_bytes"),
                bytesDownSession = longOf("down", "bytes_down", "rx_bytes", "download_bytes"),
 // True wire payload bytes; see TunnelStats.
                wireUpSession = longOf("wireUp"),
                wireDownSession = longOf("wireDown"),
                rawUpSession = longOf("rawUp"),
                rawDownSession = longOf("rawDown"),
                serverIp = strOf("serverIP", "server_ip", "remote_ip", "ip"),
 // an older build: country of the connected server (e.g. "DE"),
 // from the geoip services via the Go core (an older build:
 // ip-api.com/json/ primary, Cloudflare cdn-cgi/trace
 // fallback).
 // "" when unknown — missing on an older core.
                serverCountry = strOf("serverCountry"),
                psiphonEnabled = boolOf("psiphonEnabled"),
                psiphonConnected = boolOf("psiphonConnected"),
                psiphonRunning = boolOf("psiphonRunning"),
                psiphonAttempts = intOf("psiphonAttempts"),
                psiphonLastErr = strOf("psiphonLastErr"),
                psiphonRegion = strOf("psiphonRegion"),
                psiphonRegions = stringListOf("psiphonRegions"),
                psiphonRegionsReported = boolOf("psiphonRegionsReported"),
                psiphonExitIp = strOf("psiphonExitIP"),
                psiphonExitCountry = strOf("psiphonExitCountry"),
                psiphonProgress = strOf("psiphonProgress"),
                dialErrors = dialErrorsOf(),
 // DIAGNOSTIC live tunnel stream count + cap.
 // Missing on an older core — intOf defaults to 0.
                activeStreams = intOf("activeStreams", "active_streams"),
                maxStreams = intOf("maxStreams", "max_streams"),
 // DIAGNOSTIC pipe byte totals + stall
 // flags + geoip failure reason. Missing on an older
 // core — defaults are 0 / false / "".
                socksUpSession = longOf("socksUp", "socks_up"),
                socksDownSession = longOf("socksDown", "socks_down"),
                udpDropped = longOf("udpDropped"),
                pipeStallUp = boolOf("pipeStallUp", "pipe_stall_up"),
 // Server liveness (server failover). An
 // older core has none: 0 / -1 / false never trigger.
                serverSilentMs = longOf("serverSilentMs"),
                resolverErrAgoMs = if (obj.containsKey("resolverErrAgoMs")) longOf("resolverErrAgoMs") else -1L,
                serverEverAuth = boolOf("serverEverAuth"),
                pipeStallDown = boolOf("pipeStallDown", "pipe_stall_down"),
                geoError = strOf("geoError", "geo_error"),
 // two-stage resolver scan.
 // "respondingResolvers" is the stage-1 plain-DNS
 // count; "verifiedResolvers" / "verifiedCount" are
 // the Soar-verified paths / count; "scanRunning" is
 // true while a stage-1 full scan is in progress.
 // Missing on an older core — defaults are 0 / empty
 // / false. "healthyResolvers" is now the
 // Soar-verified count (Go side).
                respondingResolvers = intOf("respondingResolvers", "responding_resolvers"),
 // Probes completed in the current/most recent
 // scan (0 before any scan). Missing on an older
 // core — intOf defaults to 0.
                testedResolvers = intOf("testedResolvers", "tested_resolvers"),
                verifiedResolvers = verifiedResolversOf(),
                verifiedCount = intOf("verifiedCount", "verified_count"),
 // the last scan's own Soar-vetted list
 // (stage 2), independent of the live client.
 // Missing on an older core — defaults empty / 0.
                scanVerifiedResolvers = verifiedResolversOf("scanVerified"),
                scanVerifiedCount = intOf("scanVerifiedCount", "scan_verified_count"),
 // Background healthy probe: size of the Go core's
 // background probe list (the remembered pool minus
 // evicted resolvers). Missing on an older core.
                healthyProbeCount = intOf("healthyProbeCount", "healthy_probe_count"),
 // the Go core's current probe list, so the
 // sync can drop evicted resolvers from the pool.
 // Missing on an older core — defaults empty.
                probeResolvers = stringListOf("probeResolvers"),
 // session-only network DNS servers and
 // the IPv6 state. Missing on an older core.
                networkResolvers = stringListOf("networkResolvers"),
                ipv6State = strOf("ipv6"),
                deviceIpv6 = boolOf("deviceIpv6"),
 // resolver-list warnings (ranges > /20
 // skipped, 5000 cap). Missing on an older core.
                resolverListWarnings = stringListOf("resolverListWarnings"),
                resolverListDropped = intOf("resolverListDropped"),
                scanRunning = boolOf("scanRunning", "scan_running"),
 // true while a running full scan is
 // paused (Pause button). Missing on an older
 // core — boolOf defaults to false.
                scanPaused = boolOf("scanPaused", "scan_paused")
            )
        }.getOrDefault(TunnelStats())
    }
}
