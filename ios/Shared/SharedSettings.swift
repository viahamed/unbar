// SharedSettings.swift — code shared by the Unbar app target and the
// UnbarTunnel Network Extension target.
//
// Everything the two processes exchange goes through the App Group
// (group.org.breakthebarriers.unbar): the app writes the tunnel
// configuration, the extension writes live stats and log lines. Nothing
// here is a secret: the SOCKS password is NOT stored here — it lives in
// the iOS Keychain (app side) and is only handed to the extension inside
// the VPN provider configuration when the tunnel starts. Config
// import/export never includes it either.

import Foundation
import Darwin

/// The App Group shared by the app and the Network Extension.
public enum AppGroup {
    public static let identifier = "group.org.breakthebarriers.unbar"

    public static var defaults: UserDefaults? {
        return UserDefaults(suiteName: identifier)
    }
}

/// (1.0.5) Folder for the downloaded Iran geo lists, in the App Group
/// container so the app (Update button while disconnected) and the
/// extension (first-connect download, updates while connected) share it.
public enum GeoFiles {
    public static var dir: String? {
        guard let base = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: AppGroup.identifier) else { return nil }
        return base.appendingPathComponent("geo", isDirectory: true).path
    }

    /// Provider messages (app -> extension) while connected.
    public static let messageInfo = "geo.info"
    public static let messageUpdate = "geo.update"
}

/// Keys used in the shared UserDefaults.
public enum SharedKey {
    /// JSON-encoded [Server] — the user's servers (zone + public key).
    public static let servers = "servers"
    /// UUID string of the active server.
    public static let activeServerId = "activeServerId"
    /// JSON-encoded AppSettingsSnapshot.
    public static let settings = "settings"
    /// JSON-encoded [Subscription], written by the app.
    public static let subscriptions = "subscriptions"
    /// JSON-encoded StatsSnapshot, written by the extension ~once a second.
    public static let stats = "stats"
    /// Unix time of the last stats write.
    public static let statsUpdatedAt = "statsUpdatedAt"
    /// [String] log lines, newest last, capped by SharedLog.
    public static let logLines = "logLines"
    /// Last connection error message, for the status card.
    public static let lastError = "lastError"
}

/// (1.0.5-beta53 iOS) App -> extension: a finished scan's verified
/// resolvers for the live session ("scan.candidates:" + csv).
public enum ScanFeedMessage {
    public static let prefix = "scan.candidates:"
}

/// (1.0.5-beta53 iOS) App switches kept in the App Group as plain keys.
public enum SharedFlags {
    public static let speedsInLiveActivity = "speedsInLiveActivity"
    public static let diagnosticLogs = "diagnosticLogsEnabled"

    public static var diagnosticLogsOn: Bool {
        return AppGroup.defaults?.bool(forKey: diagnosticLogs) ?? false
    }

    /// (Android TunnelManager homeVisible) Unix time the app last saw
    /// Home on screen (written about once a second while it is). The
    /// extension re-pings the live latency only while this is fresh,
    /// like Android pings only while Home is visible and the screen on.
    public static let homeVisibleAt = "homeVisibleAt"

    public static var homeVisibleNow: Bool {
        let at = AppGroup.defaults?.double(forKey: homeVisibleAt) ?? 0
        return Date().timeIntervalSince1970 - at < 5
    }

    /// (Android failover_switched notification) The server the
    /// extension switched to after the connected one went silent, and
    /// when (unix seconds). The app shows "Server not answering.
    /// Switched to …" for a short while.
    public static let failoverNoticeName = "failoverNoticeName"
    public static let failoverNoticeAt = "failoverNoticeAt"

    /// (Android mtu_live) The MTU Auto picked for this session; 0 when
    /// the MTU is set by hand or no session ran. This is the value
    /// actually applied to the TUN interface and Go tunstack.
    public static let autoMtuInUse = "autoMtuInUse"
    /// The MTU Auto measured on the current physical interface for
    /// the next connection. Written by the extension on start and
    /// on every path change, and by the app on Settings
    /// open/resume while disconnected. Event-driven only.
    public static let measuredAutoMtu = "measuredAutoMtu"
}

/// Resolver selection: the bundled list, or the user's own resolvers.
/// Built-in uses the bundled Iranian resolvers through discovery; Custom
/// uses only the resolvers typed in the settings field. (1.0.2) Import
/// uses only the list imported from a .txt file: it behaves exactly
/// like Custom (no discovery, only its own list is scanned and used)
/// but keeps its own stored list, so switching between Custom and
/// Import never loses either one. The extension treats every mode
/// other than "builtIn" the same way, so it needs no change for it.
public enum ResolverMode: String, Codable, CaseIterable {
    case builtIn
    case custom
    case imported = "import"

    /// Custom and Import: the user's own list, no discovery.
    public var usesOwnList: Bool {
        return self != .builtIn
    }
}

/// VPN or SOCKS. VPN (Network Extension) is primary on iOS; SOCKS is
/// secondary — iOS backgrounding limits what a loopback SOCKS proxy can
/// do for other apps, so the UI says so.
public enum ConnectionMode: String, Codable, CaseIterable {
    case vpn
    case socks
}

/// Everything the extension needs to start the tunnel, encoded as a
/// property-list dictionary in the NETunnelProviderProtocol
/// providerConfiguration. Keys are plain strings so both sides can read
/// them without sharing a binary format.
public struct TunnelConfig: Codable {
    public var zone: String
    public var serverKeyB64: String
    public var resolverMode: String          // "builtIn" | "custom" | "import"
    public var resolvers: String             // comma-separated "host:port", "" = bundled list via discovery
    public var discoveryEnabled: Bool
    /// (1.0.53, item 40): the rest of the remembered pool (pool
    /// minus the fast-start seed), comma-separated — the extension
    /// hands them to the core as Discovery candidates before
    /// Start. Empty in Custom mode (no pool) and when the pool
    /// holds only the seed.
    public var candidates: String
    /// (1.0.53, item 40): the list the Go core's 30s loop
    /// re-probes — the whole remembered pool in Built-in mode
    /// (it rotates 16 per round), the user's own resolvers in
    /// Custom mode.
    public var probeResolvers: String
    /// (1.0.5-beta53 iOS, Android beta51) Custom / Import with a saved
    /// pool: the rest of the pool, then the user's whole list — the
    /// core vets them with Soar Discovery (no bundled list) via
    /// SetUserCandidates. Empty in Built-in or with no pool yet.
    public var userCandidates: String
    /// (1.0.5-beta53 iOS) Which saved-resolver pool this session reads
    /// and writes: "" Built-in, else the Custom / Import list's pool id.
    public var poolId: String
    public var country: String               // ISO alpha-2, e.g. "IR"
    public var tcpMode: String               // "auto" | "on"
    /// (1.0.3): resolver scan transport, "udp" (default) or
    /// "udp+tcp" — the extension hands it to the core so the 30s
    /// pool probe uses the same transports as the scan.
    public var scanTransport: String
    public var mtu: Int                      // TUN MTU: 0 = Auto (measure interface MTU at connect), else 1280/1400/1500
    public var maxAnswer: Int                // DNS answer-size cap: 0 = Auto (probe 512->1232), 1232 = manual top size, else a stored exact class size
    public var mode: String                  // "vpn" | "socks"
    public var socksPort: Int
    public var socksUsername: String
    public var socksPassword: String         // only present while starting; never exported
    public var bandwidthUp: Int64            // bytes/sec, 0 = unlimited
    public var bandwidthDown: Int64          // bytes/sec, 0 = unlimited
    public var geoBypass: Bool
    public var bypassDomains: String         // comma-separated

    public init(zone: String, serverKeyB64: String, resolverMode: String,
                resolvers: String, discoveryEnabled: Bool, country: String,
                tcpMode: String, mtu: Int, maxAnswer: Int = 0, mode: String, socksPort: Int,
                socksUsername: String, socksPassword: String,
                bandwidthUp: Int64, bandwidthDown: Int64,
                geoBypass: Bool, bypassDomains: String,
                candidates: String = "", probeResolvers: String = "",
                userCandidates: String = "", poolId: String = "",
                scanTransport: String = "udp") {
        self.zone = zone
        self.serverKeyB64 = serverKeyB64
        self.resolverMode = resolverMode
        self.resolvers = resolvers
        self.discoveryEnabled = discoveryEnabled
        self.candidates = candidates
        self.probeResolvers = probeResolvers
        self.userCandidates = userCandidates
        self.poolId = poolId
        self.country = country
        self.tcpMode = tcpMode
        self.scanTransport = scanTransport
        self.mtu = mtu
        self.maxAnswer = maxAnswer
        self.mode = mode
        self.socksPort = socksPort
        self.socksUsername = socksUsername
        self.socksPassword = socksPassword
        self.bandwidthUp = bandwidthUp
        self.bandwidthDown = bandwidthDown
        self.geoBypass = geoBypass
        self.bypassDomains = bypassDomains
    }

    /// Property-list dictionary for NETunnelProviderProtocol.
    public func asDictionary() -> [String: Any] {
        return [
            "zone": zone,
            "serverKeyB64": serverKeyB64,
            "resolverMode": resolverMode,
            "resolvers": resolvers,
            "discoveryEnabled": discoveryEnabled,
            "candidates": candidates,
            "probeResolvers": probeResolvers,
            "userCandidates": userCandidates,
            "poolId": poolId,
            "country": country,
            "tcpMode": tcpMode,
            "scanTransport": scanTransport,
            "mtu": mtu,
            "maxAnswer": maxAnswer,
            "mode": mode,
            "socksPort": socksPort,
            "socksUsername": socksUsername,
            "socksPassword": socksPassword,
            "bandwidthUp": bandwidthUp,
            "bandwidthDown": bandwidthDown,
            "geoBypass": geoBypass,
            "bypassDomains": bypassDomains
        ]
    }

    public static func fromDictionary(_ dict: [String: Any]) -> TunnelConfig? {
        guard let zone = dict["zone"] as? String,
              let serverKeyB64 = dict["serverKeyB64"] as? String else {
            return nil
        }
        return TunnelConfig(
            zone: zone,
            serverKeyB64: serverKeyB64,
            resolverMode: dict["resolverMode"] as? String ?? "builtIn",
            resolvers: dict["resolvers"] as? String ?? "",
            discoveryEnabled: dict["discoveryEnabled"] as? Bool ?? true,
            country: dict["country"] as? String ?? "IR",
            tcpMode: dict["tcpMode"] as? String ?? "auto",
            mtu: (dict["mtu"] as? NSNumber)?.intValue ?? 0,
            maxAnswer: (dict["maxAnswer"] as? NSNumber)?.intValue ?? 0,
            mode: dict["mode"] as? String ?? "vpn",
            socksPort: dict["socksPort"] as? Int ?? 1080,
            socksUsername: dict["socksUsername"] as? String ?? "",
            socksPassword: dict["socksPassword"] as? String ?? "",
            bandwidthUp: (dict["bandwidthUp"] as? NSNumber)?.int64Value ?? 0,
            bandwidthDown: (dict["bandwidthDown"] as? NSNumber)?.int64Value ?? 0,
            geoBypass: dict["geoBypass"] as? Bool ?? false, // old config: keep implicit off
            bypassDomains: dict["bypassDomains"] as? String ?? "",
            candidates: dict["candidates"] as? String ?? "",
            probeResolvers: dict["probeResolvers"] as? String ?? "",
            userCandidates: dict["userCandidates"] as? String ?? "",
            poolId: dict["poolId"] as? String ?? "",
            scanTransport: dict["scanTransport"] as? String ?? "udp"
        )
    }
}

/// One Soar-verified resolver path, as reported by the core's
/// Stats() "verifiedResolvers" array: the address ("IP:53") with the
/// tunnel client's own smoothed round-trip time for that path, in ms.
/// Only Soar-verified paths ever enter the remembered healthy list —
/// a plain-DNS reply alone never counts as healthy.
public struct VerifiedResolver: Codable, Equatable {
    public var addr: String
    public var rttMs: Int64
    /// (1.0.3): which transports carried this resolver — "udp",
    /// "tcp" or "udp+tcp" (core Stats "transport"). nil = unknown
    /// (older core); the UI then shows no tag.
    public var transport: String?
    /// (Android 1.0.5-beta13) The path's loss when the core measured
    /// it ("loss" key); nil when absent — never defaulted to 0, which
    /// would erase a stored loss.
    public var loss: Double?

    public init(addr: String, rttMs: Int64, transport: String? = nil, loss: Double? = nil) {
        self.addr = addr
        self.rttMs = rttMs
        self.transport = transport
        self.loss = loss
    }
}

/// One failed SOCKS dial from the core (diagnostic): sequence number
/// plus "addr: error", from Stats() "dialErrors".
public struct DialErrorEntry: Codable, Equatable {
    public var seq: Int64
    public var msg: String

    public init(seq: Int64, msg: String) {
        self.seq = seq
        self.msg = msg
    }
}

/// One tunnel resolver path, as reported by the core's Stats()
/// "pathStats" array (diagnostic). `rttMs` is converted from the
/// core's time.Duration (nanoseconds). `lastSuccess` is "" when the
/// path has never carried an authenticated answer.
public struct SoarPathStat: Codable, Equatable {
    public var resolver: String
    public var transport: String
    public var verified: Bool
    public var suspended: Bool
    public var rttMs: Int64
    public var loss: Double
    public var inflight: Int
    public var window: Double
    public var nameLen: Int
    public var answerLimit: Int
    public var successes: Int
    public var lastSuccess: String
    /// (1.0.3): the core's own "healthy" verdict (verified, usable
    /// now, not on a run of losses). Optional so a snapshot written
    /// by an older extension build still decodes.
    public var healthy: Bool?

    public init(resolver: String = "", transport: String = "", verified: Bool = false,
                suspended: Bool = false, rttMs: Int64 = 0, loss: Double = 0,
                inflight: Int = 0, window: Double = 0, nameLen: Int = 0,
                answerLimit: Int = 0, successes: Int = 0, lastSuccess: String = "",
                healthy: Bool? = nil) {
        self.resolver = resolver
        self.transport = transport
        self.verified = verified
        self.suspended = suspended
        self.rttMs = rttMs
        self.loss = loss
        self.inflight = inflight
        self.window = window
        self.nameLen = nameLen
        self.answerLimit = answerLimit
        self.successes = successes
        self.lastSuccess = lastSuccess
        self.healthy = healthy
    }
}

/// Live counters written by the extension (parsed from Core Tunnel.Stats()
/// JSON) and read by the app once a second. `up`/`down` are cumulative
/// bytes since the tunnel started; the app derives speeds from deltas.
/// Keys mirror the Go core's Stats() JSON exactly: "up", "down",
/// "rttMs", "state", "serverIP", "serverCountry", "geoError",
/// "healthyResolvers", "totalResolvers", "respondingResolvers",
/// "testedResolvers", "verifiedResolvers", "verifiedCount", "scanRunning", "dialErrors",
/// "activeStreams", "maxStreams", "socksUp", "socksDown",
/// "pipeStallUp", "pipeStallDown", "pathStats", "established",
/// "upLimit", "downLimit", "probeResolvers". Missing keys (older core) default to
/// zero/empty/false, never a crash.
public struct StatsSnapshot: Codable {
    public var up: Int64
    public var down: Int64
    public var rttMs: Int64
    public var state: String        // "stopped" | "connecting" | "connected"
    public var serverIP: String
    public var serverCountry: String
    public var geoError: String
    public var healthyResolvers: Int   // Soar-verified count (never plain-DNS alone)
    public var totalResolvers: Int
    public var respondingResolvers: Int  // stage-1 plain-DNS count (weak signal)
    /// Probes completed in the current/most recent full scan
    /// (0 before any scan). Drives the live "tested X / total" of
    /// the scan stepper.
    public var testedResolvers: Int
    public var verifiedResolvers: [VerifiedResolver]
    public var verifiedCount: Int
    /// (1.0.33): the last scan's OWN Soar-vetted resolvers —
    /// the stage-2 result, independent of whether the tunnel
    /// is connected. verifiedResolvers/verifiedCount stay the
    /// LIVE client's paths (connection health); scanVerified*
    /// is what the scan stepper's stage 2 shows and what gets
    /// saved to the remembered list after a scan.
    public var scanVerifiedResolvers: [VerifiedResolver]
    public var scanVerifiedCount: Int
    // Background healthy probe: size of the Go core's background
    // probe list (the pool, minus any resolver evicted after 3
    // missed probes in a row). 0 on an older core (field missing).
    public var healthyProbeCount: Int
    /// (1.0.53, item 40): the Go core's current probe list itself
    /// (the pool minus evicted resolvers), from Stats()
    /// "probeResolvers" — the merge drops stored resolvers that
    /// were handed to the core but are no longer in this list.
    /// Empty on an older core: evict nothing.
    public var probeResolvers: [String]
    public var scanRunning: Bool
    /// (1.0.32): true while a running full scan is paused
    /// (Pause button). Defaults to false on an older snapshot.
    public var scanPaused: Bool
    public var dialErrors: [DialErrorEntry]
    public var activeStreams: Int
    public var maxStreams: Int
    public var socksUp: Int64
    public var socksDown: Int64
    public var pipeStallUp: Bool
    public var pipeStallDown: Bool
    public var pathStats: [SoarPathStat]
    /// (1.0.3): what the core left out of the custom/imported
    /// resolver list on the last Start / SetProbeResolvers —
    /// Stats() "resolverListWarnings" (English reasons, for the log)
    /// and "resolverListDropped" (addresses not used: ranges larger
    /// than /20 skipped, or the list truncated to 5000). Empty / 0
    /// on an older core.
    public var resolverListWarnings: [String]
    public var resolverListDropped: Int
    public var established: Bool
    public var upLimit: Int64
    public var downLimit: Int64
    public var updatedAt: TimeInterval
    /// (1.0.5-beta53 iOS, Android 2026-12-04) The network's own DNS
    /// servers added for this session only (core SetNetworkResolvers):
    /// never stored in the saved-resolver pool.
    public var networkResolvers: [String] = []
    /// (1.0.5-beta53 iOS, Android beta48) Datagrams/DNS queries dropped
    /// by the core's inflight caps (Stats "udpDropped").
    public var udpDropped: Int64 = 0
    /// (Android liveLatencyMs) What rttMs is: "204" = the live
    /// generate_204 ping through the tunnel, "dial" = the core's
    /// connect-time round trip (no live ping yet). "" when stopped.
    public var rttProbe: String = ""
    /// The zone of the server this session runs on (after a failover
    /// switch, the server it switched to), so the app can save the
    /// live latency on the right server, like Android every 5 min.
    public var sessionZone: String = ""
    /// (1.0.5, F1) Server liveness from the Go core's Stats()
    /// ("serverSilentMs", "serverEverAuth") — the same fields Android
    /// parses in CoreTunnelBridge. serverSilentMs: how long the server
    /// has left the client's queries without an authenticated answer
    /// (0 while idle); serverEverAuth: whether the server ever
    /// authenticated this session. 0 / false on an older snapshot —
    /// the display state then reads as "Authenticating…", never as a
    /// false "Protected".
    public var serverSilentMs: Int64 = 0
    public var serverEverAuth: Bool = false

    public init(up: Int64, down: Int64, rttMs: Int64, state: String,
                serverIP: String, updatedAt: TimeInterval,
                serverCountry: String = "", geoError: String = "",
                healthyResolvers: Int = 0, totalResolvers: Int = 0,
                respondingResolvers: Int = 0,
                testedResolvers: Int = 0,
                verifiedResolvers: [VerifiedResolver] = [],
                verifiedCount: Int = 0,
                scanVerifiedResolvers: [VerifiedResolver] = [],
                scanVerifiedCount: Int = 0,
                healthyProbeCount: Int = 0, probeResolvers: [String] = [],
                scanRunning: Bool = false,
                scanPaused: Bool = false,
                dialErrors: [DialErrorEntry] = [],
                activeStreams: Int = 0, maxStreams: Int = 0,
                socksUp: Int64 = 0, socksDown: Int64 = 0,
                pipeStallUp: Bool = false, pipeStallDown: Bool = false,
                pathStats: [SoarPathStat] = [], established: Bool = false,
                upLimit: Int64 = 0, downLimit: Int64 = 0,
                resolverListWarnings: [String] = [], resolverListDropped: Int = 0,
                serverSilentMs: Int64 = 0, serverEverAuth: Bool = false) {
        self.up = up
        self.down = down
        self.rttMs = rttMs
        self.state = state
        self.serverIP = serverIP
        self.serverCountry = serverCountry
        self.geoError = geoError
        self.healthyResolvers = healthyResolvers
        self.totalResolvers = totalResolvers
        self.respondingResolvers = respondingResolvers
        self.testedResolvers = testedResolvers
        self.verifiedResolvers = verifiedResolvers
        self.verifiedCount = verifiedCount
        self.scanVerifiedResolvers = scanVerifiedResolvers
        self.scanVerifiedCount = scanVerifiedCount
        self.healthyProbeCount = healthyProbeCount
        self.probeResolvers = probeResolvers
        self.scanRunning = scanRunning
        self.scanPaused = scanPaused
        self.dialErrors = dialErrors
        self.activeStreams = activeStreams
        self.maxStreams = maxStreams
        self.socksUp = socksUp
        self.socksDown = socksDown
        self.pipeStallUp = pipeStallUp
        self.pipeStallDown = pipeStallDown
        self.pathStats = pathStats
        self.resolverListWarnings = resolverListWarnings
        self.resolverListDropped = resolverListDropped
        self.established = established
        self.upLimit = upLimit
        self.downLimit = downLimit
        self.updatedAt = updatedAt
        self.serverSilentMs = serverSilentMs
        self.serverEverAuth = serverEverAuth
    }

    public static func fromStatsJSON(_ json: String) -> StatsSnapshot? {
        guard let data = json.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data, options: []) as? [String: Any] else {
            return nil
        }
        func int64(_ key: String) -> Int64 {
            return (obj[key] as? NSNumber)?.int64Value ?? 0
        }
        func int(_ key: String) -> Int {
            return (obj[key] as? NSNumber)?.intValue ?? 0
        }
        func str(_ key: String) -> String {
            return (obj[key] as? String) ?? ""
        }
        func bool(_ key: String) -> Bool {
            return (obj[key] as? Bool) ?? false
        }
        // (1.0.51) True wire payload bytes ("wireUp"/"wireDown":
        // acked upstream + data-answer downstream) when the core
        // reports them; fall back to the countingConn totals
        // ("up"/"down") on an older core.
        func wire(_ wireKey: String, _ legacyKey: String) -> Int64 {
            return (obj[wireKey] as? NSNumber)?.int64Value ?? int64(legacyKey)
        }
        var verified: [VerifiedResolver] = []
        if let arr = obj["verifiedResolvers"] as? [[String: Any]] {
            for item in arr {
                guard let addr = item["addr"] as? String, !addr.isEmpty else { continue }
                verified.append(VerifiedResolver(
                    addr: addr,
                    rttMs: (item["rttMs"] as? NSNumber)?.int64Value ?? 0,
                    transport: (item["transport"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                    loss: (item["loss"] as? NSNumber)?.doubleValue))
            }
        }
        // (1.0.33): the last scan's own vetted list, same shape.
        var scanVerified: [VerifiedResolver] = []
        if let arr = obj["scanVerified"] as? [[String: Any]] {
            for item in arr {
                guard let addr = item["addr"] as? String, !addr.isEmpty else { continue }
                scanVerified.append(VerifiedResolver(
                    addr: addr,
                    rttMs: (item["rttMs"] as? NSNumber)?.int64Value ?? 0,
                    transport: (item["transport"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                    loss: (item["loss"] as? NSNumber)?.doubleValue))
            }
        }
        var dialErrors: [DialErrorEntry] = []
        // (1.0.53, item 40): the core's current probe list, as a
        // plain string array — missing on an older core.
        let probeResolvers = obj["probeResolvers"] as? [String] ?? []
        if let arr = obj["dialErrors"] as? [[String: Any]] {
            for item in arr {
                guard let msg = item["msg"] as? String, !msg.isEmpty,
                      let seq = (item["seq"] as? NSNumber)?.int64Value else { continue }
                dialErrors.append(DialErrorEntry(seq: seq, msg: msg))
            }
        }
        var pathStats: [SoarPathStat] = []
        if let arr = obj["pathStats"] as? [[String: Any]] {
            for item in arr {
                let lastSuccess = (item["last_success"] as? String ?? "")
                pathStats.append(SoarPathStat(
                    resolver: item["resolver"] as? String ?? "",
                    transport: item["transport"] as? String ?? "",
                    verified: item["verified"] as? Bool ?? false,
                    suspended: item["suspended"] as? Bool ?? false,
                    // Go time.Duration is nanoseconds.
                    rttMs: ((item["rtt"] as? NSNumber)?.int64Value ?? 0) / 1_000_000,
                    loss: (item["loss"] as? NSNumber)?.doubleValue ?? 0,
                    inflight: (item["inflight"] as? NSNumber)?.intValue ?? 0,
                    window: (item["window"] as? NSNumber)?.doubleValue ?? 0,
                    nameLen: (item["name_len"] as? NSNumber)?.intValue ?? 0,
                    answerLimit: (item["answer_limit"] as? NSNumber)?.intValue ?? 0,
                    successes: (item["successes"] as? NSNumber)?.intValue ?? 0,
                    lastSuccess: lastSuccess.hasPrefix("0001") ? "" : lastSuccess,
                    healthy: item["healthy"] as? Bool))
            }
        }
        var snap = StatsSnapshot(
            up: wire("wireUp", "up"),
            down: wire("wireDown", "down"),
            rttMs: int64("rttMs"),
            state: str("state").isEmpty ? "stopped" : str("state"),
            serverIP: str("serverIP"),
            updatedAt: Date().timeIntervalSince1970,
            serverCountry: str("serverCountry"),
            geoError: str("geoError"),
            healthyResolvers: int("healthyResolvers"),
            totalResolvers: int("totalResolvers"),
            respondingResolvers: int("respondingResolvers"),
            testedResolvers: int("testedResolvers"),
            verifiedResolvers: verified,
            verifiedCount: int("verifiedCount"),
            scanVerifiedResolvers: scanVerified,
            scanVerifiedCount: int("scanVerifiedCount"),
            healthyProbeCount: int("healthyProbeCount"),
            probeResolvers: probeResolvers,
            scanRunning: bool("scanRunning"),
            scanPaused: bool("scanPaused"),
            dialErrors: dialErrors,
            activeStreams: int("activeStreams"),
            maxStreams: int("maxStreams"),
            socksUp: int64("socksUp"),
            socksDown: int64("socksDown"),
            pipeStallUp: bool("pipeStallUp"),
            pipeStallDown: bool("pipeStallDown"),
            pathStats: pathStats,
            established: bool("established"),
            upLimit: int64("upLimit"),
            downLimit: int64("downLimit"),
            resolverListWarnings: (obj["resolverListWarnings"] as? [String]) ?? [],
            resolverListDropped: int("resolverListDropped")
        )
        snap.networkResolvers = obj["networkResolvers"] as? [String] ?? []
        snap.udpDropped = int64("udpDropped")
        snap.serverSilentMs = int64("serverSilentMs")
        snap.serverEverAuth = bool("serverEverAuth")
        return snap
    }

    public func encode() -> Data? {
        return try? JSONEncoder().encode(self)
    }

    public static func decode(_ data: Data) -> StatsSnapshot? {
        return try? JSONDecoder().decode(StatsSnapshot.self, from: data)
    }

    // Tolerant decode: a snapshot written by an older build lacks the
    // newer keys; those default instead of failing the whole decode.
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        up = try c.decodeIfPresent(Int64.self, forKey: .up) ?? 0
        down = try c.decodeIfPresent(Int64.self, forKey: .down) ?? 0
        rttMs = try c.decodeIfPresent(Int64.self, forKey: .rttMs) ?? 0
        state = try c.decodeIfPresent(String.self, forKey: .state) ?? "stopped"
        serverIP = try c.decodeIfPresent(String.self, forKey: .serverIP) ?? ""
        serverCountry = try c.decodeIfPresent(String.self, forKey: .serverCountry) ?? ""
        geoError = try c.decodeIfPresent(String.self, forKey: .geoError) ?? ""
        healthyResolvers = try c.decodeIfPresent(Int.self, forKey: .healthyResolvers) ?? 0
        totalResolvers = try c.decodeIfPresent(Int.self, forKey: .totalResolvers) ?? 0
        respondingResolvers = try c.decodeIfPresent(Int.self, forKey: .respondingResolvers) ?? 0
        testedResolvers = try c.decodeIfPresent(Int.self, forKey: .testedResolvers) ?? 0
        verifiedResolvers = try c.decodeIfPresent([VerifiedResolver].self, forKey: .verifiedResolvers) ?? []
        verifiedCount = try c.decodeIfPresent(Int.self, forKey: .verifiedCount) ?? 0
        // (1.0.33): the last scan's own vetted list — added with
        // the properties; the decoder must init them too, or
        // the compiler rejects the initializer.
        scanVerifiedResolvers = try c.decodeIfPresent([VerifiedResolver].self, forKey: .scanVerifiedResolvers) ?? []
        scanVerifiedCount = try c.decodeIfPresent(Int.self, forKey: .scanVerifiedCount) ?? 0
        healthyProbeCount = try c.decodeIfPresent(Int.self, forKey: .healthyProbeCount) ?? 0
        probeResolvers = try c.decodeIfPresent([String].self, forKey: .probeResolvers) ?? []
        scanRunning = try c.decodeIfPresent(Bool.self, forKey: .scanRunning) ?? false
        scanPaused = try c.decodeIfPresent(Bool.self, forKey: .scanPaused) ?? false
        dialErrors = try c.decodeIfPresent([DialErrorEntry].self, forKey: .dialErrors) ?? []
        activeStreams = try c.decodeIfPresent(Int.self, forKey: .activeStreams) ?? 0
        maxStreams = try c.decodeIfPresent(Int.self, forKey: .maxStreams) ?? 0
        socksUp = try c.decodeIfPresent(Int64.self, forKey: .socksUp) ?? 0
        socksDown = try c.decodeIfPresent(Int64.self, forKey: .socksDown) ?? 0
        pipeStallUp = try c.decodeIfPresent(Bool.self, forKey: .pipeStallUp) ?? false
        pipeStallDown = try c.decodeIfPresent(Bool.self, forKey: .pipeStallDown) ?? false
        pathStats = try c.decodeIfPresent([SoarPathStat].self, forKey: .pathStats) ?? []
        resolverListWarnings = try c.decodeIfPresent([String].self, forKey: .resolverListWarnings) ?? []
        resolverListDropped = try c.decodeIfPresent(Int.self, forKey: .resolverListDropped) ?? 0
        established = try c.decodeIfPresent(Bool.self, forKey: .established) ?? false
        upLimit = try c.decodeIfPresent(Int64.self, forKey: .upLimit) ?? 0
        downLimit = try c.decodeIfPresent(Int64.self, forKey: .downLimit) ?? 0
        updatedAt = try c.decodeIfPresent(TimeInterval.self, forKey: .updatedAt) ?? 0
        networkResolvers = try c.decodeIfPresent([String].self, forKey: .networkResolvers) ?? []
        udpDropped = try c.decodeIfPresent(Int64.self, forKey: .udpDropped) ?? 0
        rttProbe = try c.decodeIfPresent(String.self, forKey: .rttProbe) ?? ""
        sessionZone = try c.decodeIfPresent(String.self, forKey: .sessionZone) ?? ""
        serverSilentMs = try c.decodeIfPresent(Int64.self, forKey: .serverSilentMs) ?? 0
        serverEverAuth = try c.decodeIfPresent(Bool.self, forKey: .serverEverAuth) ?? false
    }
}

// MARK: - Per-network settings (1.0.5)

/// TCP mode and DNS answer size that a network test found working on
/// one network, saved only when the user taps "Use for this network".
/// The extension uses them on every connect on that network; other
/// networks keep the global Settings. Never saved silently. Keyed with
/// the same keyed-hash network id as the resolver pools, so no Wi-Fi
/// name or carrier code is stored. At most 16 networks, oldest first out.
public final class NetworkSettingsStore {
    public static let shared = NetworkSettingsStore()
    public static let maxNetworks = 16
    private static let key = "networkSettings"

    public struct Entry: Codable, Equatable {
        public var tcpOn: Bool
        public var maxAnswer: Int
        public var savedAtMs: Int64
    }

    private let lock = NSLock()

    private func load() -> [String: Entry] {
        guard let data = AppGroup.defaults?.data(forKey: Self.key),
              let map = try? JSONDecoder().decode([String: Entry].self, from: data) else { return [:] }
        return map
    }

    private func save(_ map: [String: Entry]) {
        if let data = try? JSONEncoder().encode(map) {
            AppGroup.defaults?.set(data, forKey: Self.key)
        }
    }

    public func get(networkKey: String?) -> Entry? {
        guard let k = networkKey else { return nil }
        lock.lock(); defer { lock.unlock() }
        return load()[k]
    }

    public func put(networkKey: String, tcpOn: Bool, maxAnswer: Int) {
        lock.lock(); defer { lock.unlock() }
        var map = load()
        map[networkKey] = Entry(tcpOn: tcpOn, maxAnswer: maxAnswer,
                                savedAtMs: Int64(Date().timeIntervalSince1970 * 1000))
        while map.count > Self.maxNetworks,
              let oldest = map.min(by: { $0.value.savedAtMs < $1.value.savedAtMs })?.key {
            map.removeValue(forKey: oldest)
        }
        save(map)
    }

    public func remove(networkKey: String?) {
        guard let k = networkKey else { return }
        lock.lock(); defer { lock.unlock() }
        var map = load()
        if map.removeValue(forKey: k) != nil { save(map) }
    }
}

/// (1.0.5) Network-test provider messages (app -> extension) while
/// connected: the test then runs in the extension, outside its own tunnel.
public enum NetTestMessage {
    /// "nettest.start\n<resolvers csv>\n<network DNS csv>". The third
    /// line (1.0.5) is the network's own DNS servers ("ip:53" /
    /// "[ipv6]:53", tested first and marked); it may be empty or absent,
    /// and the extension then tests no network DNS.
    public static let start = "nettest.start"

    /// Builds the start message.
    public static func startMessage(resolversCsv: String, systemCsv: String) -> String {
        return start + "\n" + resolversCsv + "\n" + systemCsv
    }

    /// (resolvers csv, network DNS csv) of a start message; missing lines are "".
    public static func parseStart(_ message: String) -> (resolvers: String, system: String) {
        let lines = message.components(separatedBy: "\n")
        let resolvers = lines.count > 1 ? lines[1] : ""
        let system = lines.count > 2 ? lines[2] : ""
        return (resolvers, system)
    }

    public static let stop = "nettest.stop"
    public static let result = "nettest.result"
}

/// MTU Auto measurement shared by the app (Settings display while
/// disconnected) and the extension (the value applied at tunnel
/// start), so both measure the same way: mirror the active physical
/// interface MTU, clamped to [1280, 1500], 1280 fallback. No
/// encapsulation overhead is subtracted: inner IP packets are
/// terminated by the local stack and their TCP streams cross the
/// DNS tunnel, so an inner packet is never wrapped in an outer
/// packet. This is the local interface MTU, not a measured
/// end-to-end path MTU.
public enum AutoMtu {
    public static let fallback = 1280

    public static func resolve(setting: Int, interfaceName: String? = nil) -> Int {
        if setting != 0 { return setting }
        return measured(interfaceName: interfaceName)
    }

    public static func measured(interfaceName: String? = nil) -> Int {
        let ifaceMtu = readInterfaceMtu(preferred: interfaceName)
        return min(max(ifaceMtu ?? fallback, 1280), 1500)
    }

    /// Read an interface MTU via getifaddrs: the AF_LINK entry's
    /// if_data carries ifi_mtu. When `preferred` (the active
    /// physical interface from NWPathMonitor) is given, only that
    /// interface is used — never our own utun. With no name, only a
    /// physical-looking interface (en* Wi-Fi/wired, pdp_ip*
    /// cellular) is accepted.
    public static func readInterfaceMtu(preferred: String? = nil) -> Int? {
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return nil }
        defer { freeifaddrs(ifaddr) }
        var cursor: UnsafeMutablePointer<ifaddrs>? = first
        while let ptr = cursor {
            let ifa = ptr.pointee
            if let sa = ifa.ifa_addr, sa.pointee.sa_family == UInt8(AF_LINK) {
                let name = String(cString: ifa.ifa_name)
                let wanted = preferred.map { name == $0 }
                    ?? (name.hasPrefix("en") || name.hasPrefix("pdp_ip"))
                if wanted, let data = ifa.ifa_data {
                    let mtu = Int(data.assumingMemoryBound(to: if_data.self).pointee.ifi_mtu)
                    if mtu > 0 { return mtu }
                }
            }
            cursor = ifa.ifa_next
        }
        return nil
    }
}
