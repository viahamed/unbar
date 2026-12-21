// AppSettings.swift — user settings, stored in the shared App Group
// UserDefaults so the Network Extension reads the same values.
//
// The SOCKS password is NOT stored here: it lives in the iOS Keychain
// (see KeychainHelper) and is only passed to the extension inside the
// VPN provider configuration at connect time. It is never exported.
//
// Every setting auto-saves the moment it changes — there is no Save
// button on any settings section.

import Foundation
import Combine

/// Manual appearance choice. `.system` follows the device.
public enum AppearanceChoice: String, Codable, CaseIterable {
    case system
    case light
    case dark
}

/// In-app language. `.system` follows the device language when it is
/// English or Persian, otherwise English.
public enum LanguageChoice: String, Codable, CaseIterable {
    case system
    case en
    case fa
}

/// Codable snapshot of the settings (servers live separately).
/// Decoding is tolerant: keys added later default instead of failing
/// the whole snapshot, and the pre-redesign resolver fields
/// (resolverMode "discovery"/"pool"/"manual", poolResolvers,
/// manualResolver) are migrated — a manual resolver or a pool list
/// carries over as Custom, anything else becomes Built-in.
public struct AppSettingsSnapshot: Codable {
    public var connectionMode: String
    public var resolverMode: String      // "builtIn" | "custom" | "import"
    public var customResolvers: String   // comma-separated, normalized
    // (1.0.2): the cleaned list from the last imported .txt file,
    // its file name and when it was imported (epoch ms, 0 = never).
    // Separate from customResolvers: Custom's list is never touched.
    public var importedResolvers: [String]
    public var importFileName: String
    public var importedAtMs: Int64
    public var mtu: Int                  // 0 = Auto (measure interface MTU at connect), else 1280/1400/1500
    public var maxAnswer: Int            // DNS answer-size cap: 0 = Auto (probe 512->1232), 1232 = manual top size, else a stored exact class size
    public var tcpModeEnabled: Bool      // false = "auto", true = "on"
    public var scanUdpTcp: Bool          // (1.0.3) resolver scan: false = UDP, true = UDP + TCP
    public var autoUpdateSubscriptions: Bool
    public var socksPort: Int
    public var socksUsername: String
    public var bandwidthUpKBps: Int       // 0 = unlimited
    public var bandwidthDownKBps: Int     // 0 = unlimited
    public var geoBypass: Bool
    public var bypassDomains: String      // comma-separated
    /// "Always-on" in the UI (key kept): on-demand VPN. (1.0.5, H5)
    /// On for new installs; a stored value is always kept.
    public var onDemandEnabled: Bool
    /// (1.0.5, H5) Kill switch: when the tunnel fails, block traffic
    /// (includeAllNetworks + the provider stays up and reconnects)
    /// instead of letting it go direct. VPN mode only. The extension
    /// reads it live from the snapshot, like autoFailover.
    public var killSwitch: Bool
    public var autoSelectFastest: Bool
    // (1.0.5) Switch to another saved server when the connected one
    // stops answering. The extension reads it live from the snapshot.
    public var autoFailover: Bool
    /// (1.0.5) Test the servers on each connect and use the fastest.
    public var autoSelectOnConnect: Bool
    public var appearance: String
    public var language: String
    // Legacy pre-redesign resolver fields: migration source only,
    // never written back.
    public var poolResolvers: String?
    public var manualResolver: String?

    public static let `default` = AppSettingsSnapshot(
        connectionMode: "vpn",
        resolverMode: "builtIn",
        customResolvers: "",
        importedResolvers: [],
        importFileName: "",
        importedAtMs: 0,
        mtu: 0,
        maxAnswer: 0,
        tcpModeEnabled: false,
        scanUdpTcp: false,
        autoUpdateSubscriptions: false,
        socksPort: 1080,
        socksUsername: "",
        bandwidthUpKBps: 0,
        bandwidthDownKBps: 0,
        geoBypass: true,
        bypassDomains: "",
        onDemandEnabled: true,
        killSwitch: true,
        autoSelectFastest: true,
        autoFailover: true,
        autoSelectOnConnect: false,
        appearance: "system",
        language: "system",
        poolResolvers: nil,
        manualResolver: nil
    )

    public init(connectionMode: String, resolverMode: String, customResolvers: String,
                importedResolvers: [String] = [], importFileName: String = "", importedAtMs: Int64 = 0,
                mtu: Int, maxAnswer: Int, tcpModeEnabled: Bool, scanUdpTcp: Bool = false, autoUpdateSubscriptions: Bool,
                socksPort: Int, socksUsername: String, bandwidthUpKBps: Int,
                bandwidthDownKBps: Int, geoBypass: Bool, bypassDomains: String,
                onDemandEnabled: Bool, killSwitch: Bool = true, autoSelectFastest: Bool, autoFailover: Bool = true, autoSelectOnConnect: Bool = false, appearance: String,
                language: String, poolResolvers: String? = nil, manualResolver: String? = nil) {
        self.connectionMode = connectionMode
        self.resolverMode = resolverMode
        self.customResolvers = customResolvers
        self.importedResolvers = importedResolvers
        self.importFileName = importFileName
        self.importedAtMs = importedAtMs
        self.mtu = mtu
        self.maxAnswer = maxAnswer
        self.tcpModeEnabled = tcpModeEnabled
        self.scanUdpTcp = scanUdpTcp
        self.autoUpdateSubscriptions = autoUpdateSubscriptions
        self.socksPort = socksPort
        self.socksUsername = socksUsername
        self.bandwidthUpKBps = bandwidthUpKBps
        self.bandwidthDownKBps = bandwidthDownKBps
        self.geoBypass = geoBypass
        self.bypassDomains = bypassDomains
        self.onDemandEnabled = onDemandEnabled
        self.killSwitch = killSwitch
        self.autoSelectFastest = autoSelectFastest
        self.autoFailover = autoFailover
        self.autoSelectOnConnect = autoSelectOnConnect
        self.appearance = appearance
        self.language = language
        self.poolResolvers = poolResolvers
        self.manualResolver = manualResolver
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        connectionMode = try c.decodeIfPresent(String.self, forKey: .connectionMode) ?? "vpn"
        resolverMode = try c.decodeIfPresent(String.self, forKey: .resolverMode) ?? "builtIn"
        customResolvers = try c.decodeIfPresent(String.self, forKey: .customResolvers) ?? ""
        importedResolvers = try c.decodeIfPresent([String].self, forKey: .importedResolvers) ?? []
        importFileName = try c.decodeIfPresent(String.self, forKey: .importFileName) ?? ""
        importedAtMs = try c.decodeIfPresent(Int64.self, forKey: .importedAtMs) ?? 0
        mtu = try c.decodeIfPresent(Int.self, forKey: .mtu) ?? 0
        maxAnswer = try c.decodeIfPresent(Int.self, forKey: .maxAnswer) ?? 0
        tcpModeEnabled = try c.decodeIfPresent(Bool.self, forKey: .tcpModeEnabled) ?? false
        scanUdpTcp = try c.decodeIfPresent(Bool.self, forKey: .scanUdpTcp) ?? false
        autoUpdateSubscriptions = try c.decodeIfPresent(Bool.self, forKey: .autoUpdateSubscriptions) ?? false
        socksPort = try c.decodeIfPresent(Int.self, forKey: .socksPort) ?? 1080
        socksUsername = try c.decodeIfPresent(String.self, forKey: .socksUsername) ?? ""
        bandwidthUpKBps = try c.decodeIfPresent(Int.self, forKey: .bandwidthUpKBps) ?? 0
        bandwidthDownKBps = try c.decodeIfPresent(Int.self, forKey: .bandwidthDownKBps) ?? 0
        // An existing settings blob without this key predates the
        // fresh-install default, so it keeps the old implicit off.
        // No blob at all uses AppSettingsSnapshot.default / the
        // @Published initial value (on).
        geoBypass = try c.decodeIfPresent(Bool.self, forKey: .geoBypass) ?? false
        bypassDomains = try c.decodeIfPresent(String.self, forKey: .bypassDomains) ?? ""
        // A stored blob always carries onDemandEnabled, so an
        // existing install keeps its choice; the true default for new
        // installs comes from `default` / the @Published initial value
        // (no stored blob at all).
        onDemandEnabled = try c.decodeIfPresent(Bool.self, forKey: .onDemandEnabled) ?? false
        killSwitch = try c.decodeIfPresent(Bool.self, forKey: .killSwitch) ?? true
        autoSelectFastest = try c.decodeIfPresent(Bool.self, forKey: .autoSelectFastest) ?? true
        autoFailover = try c.decodeIfPresent(Bool.self, forKey: .autoFailover) ?? true
        autoSelectOnConnect = try c.decodeIfPresent(Bool.self, forKey: .autoSelectOnConnect) ?? false
        appearance = try c.decodeIfPresent(String.self, forKey: .appearance) ?? "system"
        language = try c.decodeIfPresent(String.self, forKey: .language) ?? "system"
        poolResolvers = try c.decodeIfPresent(String.self, forKey: .poolResolvers)
        manualResolver = try c.decodeIfPresent(String.self, forKey: .manualResolver)
    }
}

public final class AppSettings: ObservableObject {
    public static let shared = AppSettings()

    // MARK: - Published state (the UI binds to these)

    @Published public var servers: [Server] = []
    @Published public var activeServerId: UUID?
    /// (1.0.4) A server parsed from an `unbar://` link, waiting for
    /// the user to confirm it in ContentView. In-memory only, never
    /// saved: nothing from a link is added — or activated — until the
    /// user confirms it in the dialog. Set by SceneDelegate.
    @Published public var pendingImport: Server?
    /// The resolvers the staged link carries (Android
    /// PendingConfigImport.resolvers): on confirm they become the
    /// Custom list; empty leaves the resolver settings untouched.
    public var pendingImportResolvers: [String] = []
    @Published public var connectionMode: ConnectionMode = .vpn { didSet { save() } }
    @Published public var resolverMode: ResolverMode = .builtIn { didSet { save() } }
    @Published public var customResolvers: String = "" { didSet { save() } }
    // (1.0.2) Import mode's own list; set through setImportedResolvers
    // / clearImportedResolvers so the three values change together.
    @Published public private(set) var importedResolvers: [String] = []
    @Published public private(set) var importFileName: String = ""
    @Published public private(set) var importedAtMs: Int64 = 0
    @Published public var mtu: Int = 0 { didSet { save() } }
    @Published public var maxAnswer: Int = 0 { didSet { save() } }
    @Published public var tcpModeEnabled: Bool = false { didSet { save() } }
    // (1.0.3): resolver scan over UDP only (false) or UDP + TCP (true).
    @Published public var scanUdpTcp: Bool = false { didSet { save() } }
    @Published public var autoUpdateSubscriptions: Bool = false { didSet { save() } }
    @Published public var socksPort: Int = 1080 { didSet { save() } }
    @Published public var socksUsername: String = "" { didSet { save() } }
    @Published public var bandwidthUpKBps: Int = 0 { didSet { save() } }
    @Published public var bandwidthDownKBps: Int = 0 { didSet { save() } }
    // On for fresh installs: Iranian traffic goes direct with the
    // real IP visible (see the note under the toggle in
    // SettingsView). A stored value from an earlier version is kept.
    @Published public var geoBypass: Bool = true { didSet { save() } }
    @Published public var bypassDomains: String = "" { didSet { save() } }
    // (1.0.5, H5) "Always-on": on for new installs (no stored
    // settings); a stored value from an earlier version is kept.
    @Published public var onDemandEnabled: Bool = true { didSet { save() } }
    // (1.0.5, H5) Kill switch, default on (see AppSettingsSnapshot).
    @Published public var killSwitch: Bool = true { didSet { save() } }
    @Published public var autoSelectFastest: Bool = true { didSet { save() } }
    @Published public var autoFailover: Bool = true { didSet { save() } }
    @Published public var autoSelectOnConnect: Bool = false { didSet { save() } }
    @Published public var appearance: AppearanceChoice = .system { didSet { save() } }
    @Published public var language: LanguageChoice = .system { didSet { save() } }

    // (1.0.5-beta53 iOS, Android "Speeds in notification", default on)
    // The Live Activity's line shows upload/download speeds; off = the
    // status text only. In the App Group directly, so it needs no
    // change to the settings snapshot.
    @Published public var showSpeedsInLiveActivity: Bool =
        AppGroup.defaults?.object(forKey: SharedFlags.speedsInLiveActivity) as? Bool ?? true {
        didSet { AppGroup.defaults?.set(showSpeedsInLiveActivity, forKey: SharedFlags.speedsInLiveActivity) }
    }

    // (1.0.5-beta53 iOS, Android beta48/51 "Diagnostic logs", default
    // off) Detailed logs (the Stats line, stream closes); while on, a
    // logs button also shows at the top of Home. The extension reads
    // it from the App Group.
    @Published public var diagnosticLogs: Bool =
        AppGroup.defaults?.bool(forKey: SharedFlags.diagnosticLogs) ?? false {
        didSet { AppGroup.defaults?.set(diagnosticLogs, forKey: SharedFlags.diagnosticLogs) }
    }

    private var loading = false

    public var activeServer: Server? {
        guard let id = activeServerId else { return servers.first }
        return servers.first(where: { $0.id == id }) ?? servers.first
    }

    /// (1.0.2): the user's own resolver list for the selected mode —
    /// Custom's field or the imported file; empty in Built-in mode.
    public var userResolvers: [String] {
        switch resolverMode {
        case .builtIn:
            return []
        case .custom:
            return ResolverNormalization.normalizeResolvers(customResolvers)
        case .imported:
            return importedResolvers
        }
    }

    /// Resolvers string for the current mode, for config export and
    /// the scan. Built-in -> "" (the core substitutes the bundled
    /// list when resolvers="" and discovery is on); Custom / Import
    /// -> the normalized user list of that mode only.
    public var effectiveResolvers: String {
        switch resolverMode {
        case .builtIn:
            return ""
        case .custom, .imported:
            return ResolverNormalization.normalizeResolvers(userResolvers.joined(separator: ",")).joined(separator: ", ")
        }
    }

    /// Discovery is on for Built-in (bundled list) and off for
    /// Custom and Import (only that mode's own resolvers).
    public var discoveryEnabled: Bool {
        return resolverMode == .builtIn
    }

    /// (1.0.5-beta53 iOS, Android beta51) The saved-resolver pool of the
    /// current mode and list: "" Built-in; Custom and Import each keep
    /// their own Soar-verified pool per list (a hash of the normalized
    /// list), so editing the list or importing a new file starts empty.
    public var resolverPoolId: String {
        switch resolverMode {
        case .builtIn:
            return ""
        case .custom, .imported:
            let normalized = ResolverNormalization.normalizeResolvers(userResolvers.joined(separator: ","))
            return ResolverHealthStore.poolId(mode: resolverMode.rawValue, normalizedEntries: normalized)
        }
    }

    /// (1.0.5-beta53 iOS) The store behind resolverPoolId.
    public var poolStore: ResolverHealthStore {
        return ResolverHealthStore.forPool(resolverPoolId)
    }

    /// Resolvers handed to the core when a tunnel starts. Built-in
    /// with a remembered pool uses the top 16 (the fast-start seed:
    /// start from paths known healthy instead of re-scanning the
    /// whole bundled list); the rest of the pool goes as Discovery
    /// candidates (connectCandidates). Built-in with an empty
    /// memory falls back to "" so the core uses the bundled list.
    /// (1.0.5-beta53 iOS, Android beta51) Custom and Import work the
    /// same way once their list has a saved pool: the top 16 of it,
    /// the rest of the pool and the whole list going as user
    /// candidates (connectUserCandidates); with no pool yet, the
    /// user's whole normalized list as before.
    public var connectResolvers: String {
        switch resolverMode {
        case .builtIn:
            let remembered = ResolverHealthStore.shared.freshAddrs()
            return remembered.isEmpty ? "" : Array(remembered.prefix(ResolverHealthStore.seedCount)).joined(separator: ", ")
        case .custom, .imported:
            let pool = poolStore.freshAddrs()
            return pool.isEmpty ? effectiveResolvers
                : Array(pool.prefix(ResolverHealthStore.seedCount)).joined(separator: ", ")
        }
    }

    /// (1.0.53, item 40): the rest of the remembered pool (pool
    /// minus the fast-start seed), RTT-ordered — the Soar client
    /// vets them as Discovery candidates at connect and keeps
    /// Want=16 healthy, replacing dead ones itself. Custom and
    /// Import use connectUserCandidates instead: empty.
    public var connectCandidates: String {
        switch resolverMode {
        case .builtIn:
            let remembered = ResolverHealthStore.shared.freshAddrs()
            return Array(remembered.dropFirst(ResolverHealthStore.seedCount)).joined(separator: ", ")
        case .custom, .imported:
            return ""
        }
    }

    /// (1.0.5-beta53 iOS, Android beta51 userCandidatesForSettings):
    /// Custom / Import with a saved pool — the rest of the pool first,
    /// then the user's whole list (the core expands it and drops what
    /// is already a seed), vetted by Soar Discovery like the Built-in
    /// candidates but with no bundled list. Empty in Built-in or when
    /// the list has no pool yet (the core then runs as before).
    public var connectUserCandidates: String {
        guard resolverMode != .builtIn else { return "" }
        let pool = poolStore.freshAddrs()
        guard !pool.isEmpty else { return "" }
        let list = ResolverNormalization.normalizeResolvers(userResolvers.joined(separator: ","))
        return (Array(pool.dropFirst(ResolverHealthStore.seedCount)) + list).joined(separator: ", ")
    }

    /// (1.0.53, item 40): the list the Go core's 30s loop
    /// re-probes — the whole remembered pool in Built-in mode
    /// (it rotates 16 per round); (1.0.5-beta53 iOS) in Custom and
    /// Import the list's pool when it has one, else the user's own
    /// resolvers.
    public var connectProbeResolvers: String {
        switch resolverMode {
        case .builtIn:
            return ResolverHealthStore.shared.freshAddrs().joined(separator: ", ")
        case .custom, .imported:
            let pool = poolStore.freshAddrs()
            return pool.isEmpty ? effectiveResolvers : pool.joined(separator: ", ")
        }
    }

    /// Discovery flag handed to the core when a tunnel starts:
    /// Built-in always on, Custom and Import always off.
    public var connectDiscoveryEnabled: Bool {
        return resolverMode == .builtIn
    }

    /// TCP mode string handed to the core: "auto" (off) or "on".
    public var tcpModeString: String {
        return tcpModeEnabled ? "on" : "auto"
    }

    /// (1.0.3): scan transport handed to the core (SetScanTransport).
    public var scanTransportString: String {
        return scanUdpTcp ? "udp+tcp" : "udp"
    }

    private init() {
        load()
    }

    // MARK: - Persistence

    public func load() {
        loading = true
        defer { loading = false }
        guard let defaults = AppGroup.defaults else { return }
        if let data = defaults.data(forKey: SharedKey.servers),
           let decoded = try? JSONDecoder().decode([Server].self, from: data) {
            servers = decoded
        }
        if let idString = defaults.string(forKey: SharedKey.activeServerId) {
            activeServerId = UUID(uuidString: idString)
        }
        if let data = defaults.data(forKey: SharedKey.settings),
           let snap = try? JSONDecoder().decode(AppSettingsSnapshot.self, from: data) {
            applySnapshot(snap)
        }
    }

    public func save() {
        guard !loading, let defaults = AppGroup.defaults else { return }
        if let data = try? JSONEncoder().encode(servers) {
            defaults.set(data, forKey: SharedKey.servers)
        }
        if let id = activeServerId {
            defaults.set(id.uuidString, forKey: SharedKey.activeServerId)
        } else {
            defaults.removeObject(forKey: SharedKey.activeServerId)
        }
        if let data = try? JSONEncoder().encode(snapshot()) {
            defaults.set(data, forKey: SharedKey.settings)
        }
    }

    /// (1.0.3) The manual DNS answer-size choices: Soar class
    /// boundaries (512+48k). Auto (0) is offered separately.
    // Selectable chips only; a stored exact/legacy value (e.g. 752,
    // 992, or a network-test size) is kept and shown as its own
    // selected chip until another option is tapped.
    public static let manualMaxAnswerOptions = [512, 1232]

    /// DNS answer-size cap. (1.0.3): Soar only works in answer-size
    /// classes of 512+48k bytes (512, 560, ... 1184, 1232) and floors
    /// any other value to its class, so the manual choices are class
    /// boundaries; selectable chips are Auto (0) / 512 / 1232. Auto probes
    /// from 512 up to 1232; manual 1232 starts at the top size and
    /// only steps down if large answers are dropped. Legacy values
    /// migrate: 768 -> 752, 1024 -> 992 (what Soar actually used).
    /// Any other class boundary up to 1232 is kept; anything else
    /// reads back as Auto.
    /// The load path runs every stored value through this, so the
    /// migrated value is saved on the next settings save.
    public static func validatedMaxAnswer(_ v: Int) -> Int {
        switch v {
        case 0: return 0
        case 768: return 752
        case 1024: return 992
        case let x where x > 1232: return 0
        case let x where x >= 512 && (x - 512) % 48 == 0: return x
        default: return 0
        }
    }

    // MTU (1.0.34): 0 = Auto, otherwise 1280/1400/1500.
    // Anything else is stored as Auto (0).
    public static func validatedMTU(_ v: Int) -> Int {
        return [0, 1280, 1400, 1500].contains(v) ? v : 0
    }

    private func snapshot() -> AppSettingsSnapshot {
        return AppSettingsSnapshot(
            connectionMode: connectionMode.rawValue,
            resolverMode: resolverMode.rawValue,
            customResolvers: ResolverNormalization.normalizeResolvers(customResolvers).joined(separator: ", "),
            importedResolvers: importedResolvers,
            importFileName: importFileName,
            importedAtMs: importedAtMs,
            mtu: Self.validatedMTU(mtu),
            maxAnswer: Self.validatedMaxAnswer(maxAnswer),
            tcpModeEnabled: tcpModeEnabled,
            scanUdpTcp: scanUdpTcp,
            autoUpdateSubscriptions: autoUpdateSubscriptions,
            socksPort: socksPort,
            socksUsername: socksUsername,
            bandwidthUpKBps: bandwidthUpKBps,
            bandwidthDownKBps: bandwidthDownKBps,
            geoBypass: geoBypass,
            bypassDomains: bypassDomains,
            onDemandEnabled: onDemandEnabled,
            killSwitch: killSwitch,
            autoSelectFastest: autoSelectFastest,
            autoFailover: autoFailover,
            autoSelectOnConnect: autoSelectOnConnect,
            appearance: appearance.rawValue,
            language: language.rawValue,
            poolResolvers: nil,
            manualResolver: nil
        )
    }

    private func applySnapshot(_ snap: AppSettingsSnapshot) {
        connectionMode = ConnectionMode(rawValue: snap.connectionMode) ?? .vpn
        // Legacy resolver modes migrate: "manual" -> Custom, anything
        // else ("discovery", "pool", unknown) -> Built-in.
        switch snap.resolverMode {
        case "custom", "manual":
            resolverMode = .custom
        case "import":
            resolverMode = .imported
        default:
            resolverMode = .builtIn
        }
        // Legacy resolver lists migrate into Custom so a user's
        // resolvers are not lost by the redesign.
        let customRaw: String
        if !snap.customResolvers.trimmingCharacters(in: .whitespaces).isEmpty {
            customRaw = snap.customResolvers
        } else if let manual = snap.manualResolver,
                  !manual.trimmingCharacters(in: .whitespaces).isEmpty {
            customRaw = manual
        } else {
            customRaw = snap.poolResolvers ?? ""
        }
        customResolvers = ResolverNormalization.normalizeResolvers(customRaw).joined(separator: ", ")
        importedResolvers = snap.importedResolvers
        importFileName = snap.importFileName
        importedAtMs = snap.importedAtMs
        mtu = Self.validatedMTU(snap.mtu)
        maxAnswer = Self.validatedMaxAnswer(snap.maxAnswer)
        tcpModeEnabled = snap.tcpModeEnabled
        scanUdpTcp = snap.scanUdpTcp
        autoUpdateSubscriptions = snap.autoUpdateSubscriptions
        socksPort = snap.socksPort
        socksUsername = snap.socksUsername
        bandwidthUpKBps = snap.bandwidthUpKBps
        bandwidthDownKBps = snap.bandwidthDownKBps
        geoBypass = snap.geoBypass
        bypassDomains = snap.bypassDomains
        onDemandEnabled = snap.onDemandEnabled
        killSwitch = snap.killSwitch
        autoSelectFastest = snap.autoSelectFastest
        autoFailover = snap.autoFailover
        autoSelectOnConnect = snap.autoSelectOnConnect
        appearance = AppearanceChoice(rawValue: snap.appearance) ?? .system
        language = LanguageChoice(rawValue: snap.language) ?? .system
    }

    // MARK: - Imported resolvers (1.0.2)

    /// Stores an imported (already cleaned) resolver list and switches
    /// to Import mode in one save. The Custom list is untouched.
    public func setImportedResolvers(_ entries: [String], fileName: String, at date: Date = Date()) {
        loading = true
        importedResolvers = entries
        importFileName = fileName
        importedAtMs = Int64(date.timeIntervalSince1970 * 1000)
        resolverMode = .imported
        loading = false
        save()
    }

    /// Forgets the imported list (Clear). Stays in Import mode with an
    /// empty list, like an empty Custom field.
    public func clearImportedResolvers() {
        loading = true
        importedResolvers = []
        importFileName = ""
        importedAtMs = 0
        loading = false
        save()
    }

    // MARK: - Servers

    public func addServer(_ server: Server, activate: Bool = true) {
        servers.append(server)
        if activate, activeServerId == nil {
            activeServerId = server.id
        }
        save()
    }

    public func updateServer(_ server: Server) {
        if let index = servers.firstIndex(where: { $0.id == server.id }) {
            servers[index] = server
            save()
        }
    }

    public func deleteServer(at offsets: IndexSet) {
        let removed = offsets.map { servers[$0] }
        servers.remove(atOffsets: offsets)
        if let active = activeServerId, removed.contains(where: { $0.id == active }) {
            activeServerId = servers.first?.id
        }
        save()
    }

    public func selectServer(_ server: Server) {
        activeServerId = server.id
        save()
    }

    /// Replaces every server belonging to one subscription with a new
    /// list (a subscription refresh). Manual servers are untouched,
    /// and the active server is NOT changed here — the caller remaps
    /// it. Returns the inserted servers.
    @discardableResult
    public func replaceSubscriptionServers(subscriptionId: UUID, with newServers: [Server]) -> [Server] {
        servers.removeAll(where: { $0.subscriptionId == subscriptionId })
        servers.append(contentsOf: newServers)
        save()
        return newServers
    }

    // MARK: - Tunnel config for the extension

    /// Builds the TunnelConfig the extension starts with. The SOCKS
    /// password is read from the Keychain here and never persisted
    /// anywhere else.
    public func tunnelConfig(for server: Server) -> TunnelConfig {
        return TunnelConfig(
            zone: server.zone.trimmingCharacters(in: .whitespaces),
            serverKeyB64: server.serverKeyB64.trimmingCharacters(in: .whitespaces),
            resolverMode: resolverMode.rawValue,
            resolvers: connectResolvers,
            discoveryEnabled: connectDiscoveryEnabled,
            country: "IR",
            tcpMode: tcpModeString,
            mtu: min(max(mtu, 1280), 1500),
            maxAnswer: Self.validatedMaxAnswer(maxAnswer),
            mode: connectionMode.rawValue,
            socksPort: socksPort,
            socksUsername: socksUsername,
            socksPassword: KeychainHelper.shared.socksPassword(),
            bandwidthUp: Int64(bandwidthUpKBps) * 1024,
            bandwidthDown: Int64(bandwidthDownKBps) * 1024,
            geoBypass: geoBypass,
            bypassDomains: bypassDomains,
            candidates: connectCandidates,
            probeResolvers: connectProbeResolvers,
            userCandidates: connectUserCandidates,
            poolId: resolverPoolId,
            scanTransport: scanTransportString
        )
    }
}
