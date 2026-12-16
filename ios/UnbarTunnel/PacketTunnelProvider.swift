// PacketTunnelProvider.swift — the Unbar Network Extension.
//
// This is the iOS data plane: it creates the Go Core tunnel, hands it a
// file descriptor for the TUN interface, and applies the tunnel network
// settings (10.8.0.2/32 + fd00::2/128, IPv4 and IPv6 default routes,
// DNS 10.8.0.1).
//
// How the TUN file descriptor is obtained
// ---------------------------------------
// NEPacketTunnelProvider has no public accessor for the utun file
// descriptor, so Unbar tries two paths, in order:
//
// 1. Direct fd (preferred): the packet flow keeps its socket in a
//    private ivar named "socket", whose own private ivar
//    "fileDescriptor" is the utun fd. These are the ivar names used by
//    open-source packet-tunnel providers. They are read with the
//    / object_getIvar), never with KVC, so a renamed ivar simply yields
//    nil instead of an exception. The fd is validated with
//    fcntl(fd, F_GETFD) before use.
// 2. Packet bridge (fallback, fully public API): a SOCK_DGRAM Unix
//    socketpair is created; one end is passed to Core AttachTun and
//    packets are shuttled between the other end and packetFlow
//    (readPackets/writePackets). SOCK_DGRAM preserves packet boundaries,
//    and the Go core only does plain Read/Write on the fd, so the
//    socket end behaves exactly like a TUN fd to the core.
//
// Either way the Go core sees one IP packet per Read and one per Write.
// The path used is written to the log, so a future iOS change is
// visible instead of silent.
//
// SOCKS mode: the tunnel is started with no included routes (no device
// traffic is captured) and the core starts its SOCKS5 listener on
// 127.0.0.1:port. iOS backgrounding limits what a loopback SOCKS proxy
// can do for other apps — that is why VPN is the primary mode on iOS.
//
// Kill switch (1.0.5, H5): with the "Kill switch" setting on (the
// default) a tunnel that fails while the user did not ask to stop is
// NOT cancelled. The provider stays up with its network settings (and,
// in VPN mode, the app sets includeAllNetworks), so device traffic has
// nowhere to go but the dead TUN — it is blocked, never sent direct —
// while the provider retries with backoff (5s, 10s, 20s, then every
// 30s) and publishes the stats state "blocked" for the app. With the
// kill switch off a failure cancels the tunnel with an error, as
// before; Always-on (on-demand VPN, NEOnDemandRuleConnect, set by the
// app) then brings it back up when it is on.

import NetworkExtension
import Network
import Foundation
import UnbarCore
import ObjectiveC

public class PacketTunnelProvider: NEPacketTunnelProvider {

    private var coreTunnel: CoreTunnel?
    private var config: TunnelConfig?
    private var bridge: PacketBridge?
    private var statsTimer: Timer?
    private var healthTimer: Timer?
    private var startTime = Date()
    private var consecutiveHealthFailures = 0
    private var healthTicks = 0
    // The verified set already written to the memory store, so the
    // store is not rewritten on every 1s stats tick.
    private var lastSyncedVerifiedAddrs: Set<String> = []
    // (1.0.53, item 40): the probe list last seen from the core,
    // so the merge only runs when something changed; and the
    // probe list last handed to the core, so the merge can tell
    // which stored resolvers the 30s loop evicted (last handed
    // minus the core's current probe list).
    private var lastSeenProbeAddrs: Set<String> = []
    private var lastHandedProbeAddrs: Set<String> = []

    // Offline pause (field test 1.0.0): mirrors the Android
    // UnbarVpnService pause. When the last network is lost the
    // tunnel is STOPPED (not left up to fire queries into the
    // void) and resumed fresh when a network returns. The
    // monitor observes the path; the flag is set on the monitor
    // queue and cleared synchronously by the resume, and the
    // pause job re-checks it after every blocking step.
    private var pathMonitor: NWPathMonitor?
    // (1.0.3): the resolver-memory network key last seen by the
    // path monitor (nil = global pool).
    private var lastNetworkKey: String?
    private var networkPaused = false
    // Set in stopTunnel so a path callback already in flight
    // cannot pause or resume a provider that is being torn down.
    // Cleared when a fresh start begins.
    private var providerStopped = false
    // The in-flight offline-pause work, so a start can cancel it
    // and wait (bounded) for it to finish before building a new
    // tunnel. The group only ever holds pause work.
    private var pauseWorkItem: DispatchWorkItem?
    private let pauseGroup = DispatchGroup()

    // (1.0.5) Automatic server failover. The policy lives in the Go
    // core (core/failover.go, shared with Android and unit-tested
    // there); this provider only feeds it events and acts on its
    // verdicts. sessionServer is the server this session runs on
    // after a switch: restarts stay on it, and the app's own choice
    // is never changed, so the next connect starts from it again.
    private struct FailoverServer {
        let id: Int64
        let name: String
        let zone: String
        let keyB64: String
    }
    private let failover = CoreNewFailoverPolicy()
    /// (1.0.5-beta53 iOS, Android ShareManager) Connection sharing over
    /// the Personal Hotspot / Wi-Fi, on whatever core tunnel is live.
    /// (1.0.5-beta53 iOS, Android SetScreenOn) Lock-state probe.
    private let screenProbe = ScreenProbe()
    private lazy var share = ShareController(currentTunnel: { [weak self] in self?.coreTunnel })
    private var sessionServer: FailoverServer?
    private var currentServerId: Int64 = 0
    private var failoverInProgress = false

    // (1.0.5, H5) Kill switch: the pending reconnect after a failure
    // and how many have run since the tunnel last reached
    // "connected" (drives the 5s/10s/20s/30s backoff).
    private var killSwitchRetryItem: DispatchWorkItem?
    private var killSwitchAttempt = 0
    /// (1.0.5) The kill switch only holds traffic once this session
    /// has connected at least once (user decision 2026-12-02): a
    /// first start that never connects (wrong config, dead server)
    /// ends with the error as before. Reset on every system start.
    private var sessionEverConnected = false

    // MARK: - Start

    public override func startTunnel(options: [String: NSObject]?,
                                     completionHandler: @escaping (Error?) -> Void) {
        // (1.0.5) A system start is the user's (or on-demand's)
        // connect: drop any failover state from an earlier session.
        sessionServer = nil
        failoverInProgress = false
        failover?.reset(-1)
        killSwitchRetryItem?.cancel()
        killSwitchRetryItem = nil
        killSwitchAttempt = 0
        sessionEverConnected = false
        startTunnelCore(completionHandler: completionHandler)
    }

    /// The shared start path. The system entry point above and the
    /// offline-pause resume both run it, so a resume rebuilds the
    /// tunnel exactly the way a fresh start does: new core, fresh
    /// TUN attach, network settings, bridge, timers.
    private func startTunnelCore(completionHandler: @escaping (Error?) -> Void) {
        providerStopped = false
        // Cancel any in-flight offline pause and wait (bounded)
        // for it to finish, so it cannot tear down the tunnel
        // this start is building. Mirrors the Android startTunnel
        // join of the pause job (1s bound).
        pauseWorkItem?.cancel()
        pauseWorkItem = nil
        _ = pauseGroup.wait(timeout: .now() + 1.0)
        // A start supersedes any offline pause (a user connect, or
        // the system restarting the tunnel, wins over the pause),
        // but a start into a network the monitor already knows is
        // dead is refused: the monitor resumes the tunnel when a
        // network returns. The resume clears the flag before
        // calling here, so a live resume is unaffected.
        if networkPaused {
            if let path = pathMonitor?.currentPath, path.status != .satisfied {
                let message = "Network is unavailable; refusing tunnel start while paused"
                SharedLog.append("startTunnel: \(message)", level: .error, tag: "PacketTunnel")
                completionHandler(tunnelError(message))
                return
            }
            networkPaused = false
        }
        startTime = Date()
        consecutiveHealthFailures = 0
        healthTicks = 0

        guard let proto = protocolConfiguration as? NETunnelProviderProtocol,
              let dict = proto.providerConfiguration,
              var config = TunnelConfig.fromDictionary(dict) else {
            let error = tunnelError("Missing tunnel configuration")
            SharedLog.append("startTunnel: no provider configuration", level: .error, tag: "PacketTunnel")
            completionHandler(error)
            return
        }
        // MTU Auto (1.0.34): resolve Auto (0) to the measured
        // effective MTU before anything uses it (Go tunstack via
        // SetMTU and the TUN interface via the network settings).
        // A manual value passes through unchanged.
        // (1.0.3): the active interface (NWPathMonitor) drives both
        // MTU Auto and the per-network resolver memory.
        let activeInterface = currentActiveInterfaceName()
        ResolverHealthStore.shared.interfaceNameOverride = activeInterface
        lastNetworkKey = ResolverHealthStore.shared.currentNetworkKey()
        // (1.0.5) After a failover switch the session runs on the
        // chosen server; otherwise on the app's own (the config's).
        if let s = sessionServer {
            config.zone = s.zone
            config.serverKeyB64 = s.keyB64
            currentServerId = s.id
        } else {
            currentServerId = Self.serverId(matchingZone: config.zone, key: config.serverKeyB64,
                                            in: Self.sharedServers())
            failover?.setPreferred(currentServerId)
        }
        let effectiveMtu = resolveMTU(config.mtu, interfaceName: activeInterface)
        if config.mtu == 0 {
            SharedLog.append("MTU Auto resolved to \(effectiveMtu)", level: .info, tag: "PacketTunnel")
            config.mtu = effectiveMtu
            // (Android mtu_live) Settings shows "Auto is using N now."
            AppGroup.defaults?.set(effectiveMtu, forKey: SharedFlags.autoMtuInUse)
        } else {
            AppGroup.defaults?.set(0, forKey: SharedFlags.autoMtuInUse)
        }
        self.config = config
        SharedLog.append("Starting tunnel for zone \(config.zone) (mode: \(config.mode))", level: .info, tag: "PacketTunnel")

        guard let tunnel = CoreNewTunnel() else {
            let error = tunnelError("The tunnel core could not be created")
            SharedLog.append("startTunnel: CoreNewTunnel returned nil", level: .error, tag: "PacketTunnel")
            completionHandler(error)
            return
        }
        coreTunnel = tunnel
        // (1.0.5) Geo lists from the shared folder; on the first connect
        // with none there, the core downloads them once through the tunnel.
        if let geoDir = GeoFiles.dir { tunnel.setGeoDir(geoDir) }

        // (1.0.53, item 40): the rest of the pool goes as Discovery
        // candidates — before start(), for the same reason as
        // setMaxAnswer below: Start() reads it when building the
        // client config. Custom mode has no pool: empty.
        tunnel.setDiscoveryCandidates(config.candidates)
        // (1.0.5-beta53 iOS, Android beta51): Custom / Import start from
        // their own saved pool like Built-in; the rest of the list is
        // vetted as candidates. Empty in Built-in or with no pool yet.
        // Also before start().
        tunnel.setUserCandidates(config.userCandidates)

        // (1.0.5-beta53 iOS, Android 2026-12-04) The underlying
        // network's own DNS servers as extra resolvers for THIS session
        // only — before start(). Read here, before this session's
        // network settings put the tunnel's DNS in the system resolver;
        // when only the tunnel's is there (a restart), the list the last
        // network test on this network saw. The ones a test found
        // carrying the tunnel go first. The core keeps them out of the
        // stored pool (Stats "networkResolvers").
        let netKey = ResolverHealthStore.shared.currentNetworkKey()
        var networkDns = NetworkDNS.systemServers()
        if networkDns.isEmpty { networkDns = NetworkDnsStore.shared.get(networkKey: netKey) }
        let networkDnsOk = Set(NetworkDnsStore.shared.getOk(networkKey: netKey))
        tunnel.setNetworkResolvers(networkDns.joined(separator: ","),
                                   preferredCsv: networkDns.filter { networkDnsOk.contains($0) }.joined(separator: ","))
        if !networkDns.isEmpty {
            SharedLog.append("Network DNS: \(networkDns.count) server(s) added for this session", level: .info, tag: "PacketTunnel")
        }
        // (1.0.5-beta53 iOS, Android beta4/48) Diagnostic logs switch
        // and the screen state (battery: the 30 s background probe goes
        // to 2 min, UDP only, while the screen is locked).
        tunnel.setDiagnosticLogging(SharedFlags.diagnosticLogsOn)
        tunnel.setScreenOn(screenProbe.isScreenOn())

        // (1.0.5): settings the user saved for THIS network from a
        // network test override TCP mode and answer size for this
        // connect; other networks keep the global Settings.
        let savedForNetwork = NetworkSettingsStore.shared.get(
            networkKey: ResolverHealthStore.shared.currentNetworkKey())
        let effTcpMode = savedForNetwork.map { $0.tcpOn ? "on" : "auto" } ?? config.tcpMode
        let effMaxAnswer = savedForNetwork?.maxAnswer ?? config.maxAnswer
        if let saved = savedForNetwork {
            SharedLog.append("Using settings saved for this network: TCP \(effTcpMode), answer \(saved.maxAnswer == 0 ? "auto" : String(saved.maxAnswer))", level: .info, tag: "PacketTunnel")
        }

        do {
            try tunnel.start(config.zone,
                             serverKeyB64: config.serverKeyB64,
                             resolvers: config.resolvers,
                             discoveryEnabled: config.discoveryEnabled,
                             country: config.country,
                             tcpMode: effTcpMode)
        } catch {
            let message = "Start failed: \(error.localizedDescription)"
            SharedLog.append(message, level: .error, tag: "PacketTunnel")
            setLastError(message)
            completionHandler(tunnelError(message))
            return
        }

        tunnel.setBandwidthLimit(config.bandwidthUp, downBytesPerSec: config.bandwidthDown)
        tunnel.setGeoBypass(config.geoBypass)
        tunnel.setBypassDomains(config.bypassDomains)
        // Hand the whole pool to the Go core so its background
        // 30s loop rotates over it from the first tick (never the
        // full 2,307). In Custom mode the list is the user's own
        // resolvers; in Built-in mode with no memory it is empty
        // and the loop has nothing to probe until a Test scan
        // supplies one. Remember what was handed, so the merge
        // below can tell evicted resolvers apart.
        lastHandedProbeAddrs = Set(config.probeResolvers
            .split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty })
        // (1.0.3): the 30s pool probe uses the scan transport too, so
        // a resolver kept by a UDP + TCP scan (TCP-only) is not
        // evicted by UDP-only probes. Before setHealthyProbeResolvers
        // so the first round already uses it.
        tunnel.setScanTransport(config.scanTransport)
        tunnel.setHealthyProbeResolvers(config.probeResolvers)
        // One MTU drives the whole data plane: the Go tunstack (via
        // SetMTU) and the TUN interface (via the network settings
        // below). Applies on next connect.
        tunnel.setMTU(config.mtu)
        // DNS answer-size cap (1.0.28): 0 = Auto, 1232 = manual top
        // size, otherwise a stored exact size. Applies on next connect.
        tunnel.setMaxAnswer(effMaxAnswer)

        if config.mode == "socks" {
            do {
                try tunnel.startSocks(config.socksPort,
                                      username: config.socksUsername,
                                      password: config.socksPassword)
                SharedLog.append("SOCKS proxy listening on 127.0.0.1:\(config.socksPort)", level: .info, tag: "PacketTunnel")
            } catch {
                let message = "SOCKS start failed: \(error.localizedDescription)"
                SharedLog.append(message, level: .error, tag: "PacketTunnel")
                setLastError(message)
                try? tunnel.stop()
                self.coreTunnel = nil
                completionHandler(tunnelError(message))
                return
            }
        }

        // Attach the TUN fd (VPN mode only) before setting network settings.
        if config.mode == "vpn" {
            if !attachTun(tunnel: tunnel) {
                let message = "Could not obtain the tunnel file descriptor"
                SharedLog.append(message, level: .error, tag: "PacketTunnel")
                setLastError(message)
                try? tunnel.stop()
                self.coreTunnel = nil
                completionHandler(tunnelError(message))
                return
            }
        }

        let settings = makeNetworkSettings(for: config)
        setTunnelNetworkSettings(settings) { [weak self] error in
            guard let self = self else { return }
            if let error = error {
                let message = "Network settings failed: \(error.localizedDescription)"
                SharedLog.append(message, level: .error, tag: "PacketTunnel")
                self.setLastError(message)
                try? tunnel.stop()
                self.coreTunnel = nil
                completionHandler(tunnelError(message))
                return
            }
            self.bridge?.start()
            self.failover?.onConnected(self.currentServerId, nowMs: Self.nowMs())
            self.startTimers()
            self.startPathMonitor()
            SharedLog.append("Tunnel started (mode: \(config.mode))", level: .info, tag: "PacketTunnel")
            // (1.0.5-beta53 iOS) Sharing follows the live tunnel.
            self.share.start()
            WidgetState.tunnelDidChange(connected: true, serverName: self.sessionServer?.name)
            completionHandler(nil)
        }
    }

    // MARK: - App messages

    /// (1.0.5) Geo files while connected: the app asks for their state
    /// or starts an update here, so the download goes through the tunnel.
    /// Replies with the core's GeoFilesInfo JSON, or nil with no tunnel.
    public override func handleAppMessage(_ messageData: Data,
                                          completionHandler: ((Data?) -> Void)?) {
        let message = String(data: messageData, encoding: .utf8) ?? ""
        guard let tunnel = coreTunnel else {
            completionHandler?(nil)
            return
        }
        if message.hasPrefix(ScanFeedMessage.prefix) {
            // (1.0.5-beta53 iOS, Android beta13) Live candidate feed,
            // minus this session's network DNS (session-only).
            let sessionOnly = Set(StatsSnapshot.fromStatsJSON(tunnel.stats())?.networkResolvers ?? [])
            let addrs = message.dropFirst(ScanFeedMessage.prefix.count)
                .split(separator: ",").map(String.init).filter { !sessionOnly.contains($0) }
            if !addrs.isEmpty {
                tunnel.addDiscoveryCandidates(addrs.joined(separator: ","))
                SharedLog.append("Scan: \(addrs.count) verified resolver(s) handed to the live session", level: .info, tag: "PacketTunnel")
            }
            completionHandler?(nil)
            return
        }
        if message.hasPrefix(NetTestMessage.start) {
            // The app sends the network's own DNS (remembered from a test
            // while disconnected): here the system resolver lists only
            // the tunnel's DNS.
            let parts = NetTestMessage.parseStart(message)
            let ok = tunnel.startNetworkTest(parts.system, resolversCsv: parts.resolvers)
            SharedLog.append("Network test: \(ok ? "started in the extension" : "not started")", level: .info, tag: "PacketTunnel")
            completionHandler?((ok ? "1" : "0").data(using: .utf8))
            return
        }
        switch message {
        case ShareMessage.apply:
            share.applyNow()
            completionHandler?(nil)
        case NetTestMessage.stop:
            tunnel.stopNetworkTest()
            completionHandler?(nil)
        case NetTestMessage.result:
            completionHandler?(tunnel.networkTestResult().data(using: .utf8))
        case GeoFiles.messageUpdate:
            if tunnel.updateGeoFiles() {
                SharedLog.append("Geo files: update started (through the tunnel)", level: .info, tag: "PacketTunnel")
            }
            completionHandler?(tunnel.geoFilesInfo().data(using: .utf8))
        case GeoFiles.messageInfo:
            completionHandler?(tunnel.geoFilesInfo().data(using: .utf8))
        default:
            completionHandler?(nil)
        }
    }

    // MARK: - Stop

    public override func stopTunnel(with reason: NEProviderStopReason,
                                    completionHandler: @escaping () -> Void) {
        SharedLog.append("Stopping tunnel (reason: \(reason.rawValue))", level: .info, tag: "PacketTunnel")
        // The session is over: stop observing first, so no path
        // callback can pause or resume this teardown, and a stale
        // pause must not survive into the next start.
        providerStopped = true
        networkPaused = false
        killSwitchRetryItem?.cancel()
        killSwitchRetryItem = nil
        stopPathMonitor()
        pauseWorkItem?.cancel()
        pauseWorkItem = nil
        stopTimers()
        share.stop()
        // Take the bridge out first so a concurrent pause cannot
        // stop the same instance twice.
        let oldBridge = bridge
        bridge = nil
        oldBridge?.stop()
        if let tunnel = coreTunnel {
            try? tunnel.detachTun()
            try? tunnel.stop()
        }
        coreTunnel = nil
        writeStoppedStats()
        WidgetState.tunnelDidChange(connected: false)
        completionHandler()
    }

    // MARK: - Offline pause (field test 1.0.0)

    /// Start observing the network path once the tunnel is up.
    /// A monitor already running is kept: the pause does not stop
    /// it, so it keeps watching and fires the resume when a
    /// network returns.
    private func startPathMonitor() {
        guard pathMonitor == nil else { return }
        let monitor = NWPathMonitor()
        monitor.pathUpdateHandler = { [weak self] path in
            self?.pathDidChange(path)
        }
        monitor.start(queue: DispatchQueue(label: "org.breakthebarriers.unbar.pathmonitor"))
        pathMonitor = monitor
    }

    private func stopPathMonitor() {
        pathMonitor?.cancel()
        pathMonitor = nil
    }

    /// (1.0.3): the active physical interface of a path — the
    /// first of availableInterfaces that is Wi-Fi, cellular or
    /// wired (never our own utun, which reports as .other).
    private func activeInterfaceName(_ path: Network.NWPath) -> String? {
        let physical = path.availableInterfaces.first {
            $0.type == .wifi || $0.type == .cellular || $0.type == .wiredEthernet
        }
        return physical?.name ?? path.availableInterfaces.first?.name
    }

    /// (1.0.3): the active interface name right now. Uses the
    /// running monitor when there is one; otherwise (first start:
    /// the monitor only starts once the tunnel is up) a short-lived
    /// monitor is read, bounded to 0.5s. nil when unknown.
    private func currentActiveInterfaceName() -> String? {
        if let path = pathMonitor?.currentPath, path.status == .satisfied {
            return activeInterfaceName(path)
        }
        let monitor = NWPathMonitor()
        let queue = DispatchQueue(label: "org.breakthebarriers.unbar.pathprobe")
        let semaphore = DispatchSemaphore(value: 0)
        var name: String?
        monitor.pathUpdateHandler = { [weak self] path in
            // Runs on `queue`; read back through queue.sync below.
            name = self?.activeInterfaceName(path)
            semaphore.signal()
        }
        monitor.start(queue: queue)
        _ = semaphore.wait(timeout: .now() + 0.5)
        monitor.cancel()
        return queue.sync { name }
    }

    private func pathDidChange(_ path: Network.NWPath) {
        // (1.0.5) No failover verdict while the network moves.
        failover?.onNetworkChanged(Self.nowMs())
        // (1.0.3): per-network resolver memory follows the active
        // interface. A changed interface/network resets the synced
        // sets so the next stats tick merges the live verified set
        // into the NEW network's pool and hands that pool to the
        // core.
        if path.status == .satisfied {
            let name = activeInterfaceName(path)
            ResolverHealthStore.shared.interfaceNameOverride = name
            // (1.0.5-beta53 iOS) the session's own pool (Built-in or
            // this Custom / Import list's).
            let store = ResolverHealthStore.forPool(config?.poolId ?? "")
            let oldKey = lastNetworkKey
            let newKey = store.currentNetworkKey()
            if newKey != oldKey {
                lastNetworkKey = newKey
                lastSyncedVerifiedAddrs = []
                lastSeenProbeAddrs = []
                let label = newKey.map { String($0.split(separator: ":").first ?? "") } ?? "global"
                SharedLog.append("Resolver memory: network=\(label) pool=\(store.load().count)", level: .info, tag: "PacketTunnel")
            }
        }
        // Satisfied means a usable path exists; anything else
        // (unsatisfied, or requiresConnection) means the tunnel
        // cannot send, so it pauses like a total loss.
        if path.status == .satisfied {
            resumeIfPaused()
            // (1.0.5, H5) Blocked by the kill switch and waiting to
            // retry: a usable path is the moment to try again.
            DispatchQueue.main.async { [weak self] in
                self?.retryKillSwitchNowIfPending()
            }
        } else {
            pauseIfNeeded()
        }
    }

    /// Total loss: no usable path. The old code did nothing here,
    /// so the tunnel stayed up and the Go core kept firing DNS
    /// queries into the void — every query expired, paths
    /// suspended, and app connections piled past the stream cap
    /// (field test 1.0.0: Streams 400/256). Pause instead: stop
    /// the tunnel now (no new streams) and resume fresh when a
    /// network returns. Runs on a background queue, never on the
    /// monitor queue: the stops block and the monitor queue must
    /// keep delivering path changes.
    private func pauseIfNeeded() {
        guard !providerStopped, !networkPaused, coreTunnel != nil else { return }
        networkPaused = true
        consecutiveHealthFailures = 0
        SharedLog.append("Network lost; pausing tunnel until a network returns", level: .warn, tag: "PacketTunnel")
        pauseWorkItem?.cancel()
        let item = DispatchWorkItem { [weak self] in
            self?.pauseTunnelForOffline()
        }
        pauseWorkItem = item
        DispatchQueue.global(qos: .utility).async(group: pauseGroup, execute: item)
    }

    /// Stop the tunnel the same way stopTunnel does (bridge, then
    /// the Go tunnel), but do NOT cancel the provider and do NOT
    /// restart it. The monitor stays alive to resume on the next
    /// satisfied path. The flag is re-checked after every step: a
    /// resume clears it, and the job must then abort instead of
    /// tearing down the fresh tunnel. The tunnel instance is
    /// captured up front and only cleared when it is still the
    /// current one, so a resume that already replaced it is never
    /// touched. In SOCKS mode the bridge stop is a no-op and there
    /// is no TUN, so only the Go stop applies.
    private func pauseTunnelForOffline() {
        guard networkPaused, !providerStopped else { return }
        guard let tunnel = coreTunnel else { return }
        // Take the bridge out first so a concurrent stop cannot
        // stop the same instance twice.
        let oldBridge = bridge
        bridge = nil
        oldBridge?.stop()
        guard networkPaused, !providerStopped else { return }
        try? tunnel.detachTun()
        try? tunnel.stop()
        guard networkPaused, !providerStopped else { return }
        if coreTunnel === tunnel {
            coreTunnel = nil
            // What moves the Home card to disconnected: the card
            // reads the stats snapshot, not the tunnel object.
            // (1.0.5, H5) With the kill switch on the provider and
            // its routes stay up, so the honest state is "blocked".
            if killSwitchActive() {
                writeBlockedStats()
            } else {
                writeStoppedStats()
            }
            SharedLog.append("Tunnel paused: no network; will resume when one returns", level: .warn, tag: "PacketTunnel")
        }
    }

    /// Resume after an offline pause. The flag is cleared
    /// synchronously, before the restart, so the pause job aborts
    /// at its next check instead of tearing down the fresh tunnel.
    private func resumeIfPaused() {
        guard networkPaused, !providerStopped else { return }
        networkPaused = false
        SharedLog.append("Network available; resuming paused tunnel", level: .info, tag: "PacketTunnel")
        restartTunnel()
    }

    /// Restart through the same start path a fresh start uses.
    /// A failed resume only logs: the provider stays alive and
    /// the monitor retries on the next path change. It never
    /// cancels the tunnel with an error on network loss.
    private func restartTunnel() {
        startTunnelCore { [weak self] error in
            guard let self = self else { return }
            if let error = error {
                let message = "Resume failed: \(error.localizedDescription)"
                SharedLog.append(message, level: .error, tag: "PacketTunnel")
                self.setLastError(message)
                // (1.0.5, H5) Kill switch: the network is back but the
                // tunnel is not — keep traffic blocked and retry with
                // backoff instead of waiting for the next path change.
                if self.killSwitchActive() && !self.networkPaused {
                    self.discardFailedCore()
                    self.writeBlockedStats()
                    self.scheduleKillSwitchRetry()
                }
            } else {
                SharedLog.append("Tunnel resumed", level: .info, tag: "PacketTunnel")
            }
        }
    }

    // MARK: - TUN attachment

    /// Returns true when the core has a working fd (direct or bridged).
    private func attachTun(tunnel: CoreTunnel) -> Bool {
        if let fd = directTunnelFd() {
            do {
                try tunnel.attachTun(Int(fd))
                SharedLog.append("Attached direct TUN fd \(fd)", level: .info, tag: "PacketTunnel")
                return true
            } catch {
                SharedLog.append("Direct TUN attach failed: \(error.localizedDescription)", level: .error, tag: "PacketTunnel")
            }
        } else {
            SharedLog.append("Direct TUN fd not available; using the packet bridge", level: .warn, tag: "PacketTunnel")
        }
        guard let bridge = PacketBridge(provider: self) else {
            SharedLog.append("Packet bridge creation failed", level: .error, tag: "PacketTunnel")
            return false
        }
        do {
            try tunnel.attachTun(Int(bridge.coreFd))
            self.bridge = bridge
            SharedLog.append("Attached packet-bridge fd \(bridge.coreFd)", level: .info, tag: "PacketTunnel")
            return true
        } catch {
            SharedLog.append("Bridge TUN attach failed: \(error.localizedDescription)", level: .error, tag: "PacketTunnel")
            bridge.stop()
            return false
        }
    }

    // MARK: - Network settings

    private func makeNetworkSettings(for config: TunnelConfig) -> NEPacketTunnelNetworkSettings {
        let settings = NEPacketTunnelNetworkSettings(tunnelRemoteAddress: config.zone)
        let ipv4 = NEIPv4Settings(addresses: ["10.8.0.2"],
                                  subnetMasks: ["255.255.255.255"])
        if config.mode == "vpn" {
            // Full tunnel: every packet goes through the TUN.
            ipv4.includedRoutes = [NEIPv4Route.default()]
        } else {
            // SOCKS mode: capture nothing; the device keeps its normal
            // routes and only the SOCKS listener is offered.
            ipv4.includedRoutes = []
        }
        settings.ipv4Settings = ipv4
        if config.mode == "vpn" {
            // (1.0.5, H4) IPv6 is routed into the TUN too, so it can
            // never leave on the physical interface around the
            // tunnel. The core carries IPv4 only: it answers AAAA
            // with no addresses and refuses IPv6 (TCP RST, ICMPv6
            // unreachable) so apps fall back to IPv4 at once. SOCKS
            // mode captures nothing, so it sets no IPv6 at all.
            let ipv6 = NEIPv6Settings(addresses: ["fd00::2"], networkPrefixLengths: [128])
            ipv6.includedRoutes = [NEIPv6Route.default()]
            settings.ipv6Settings = ipv6
        }
        if config.mode == "vpn" {
            let dns = NEDNSSettings(servers: ["10.8.0.1"])
            dns.matchDomains = [""]  // all domains resolve through the tunnel
            settings.dnsSettings = dns
        }
        settings.mtu = NSNumber(value: config.mtu)
        return settings
    }

    // MARK: - Direct fd via the Objective-C runtime

    /// The utun fd, read from private ivars without KVC (a missing ivar
    /// returns nil instead of raising). Returns nil when the ivars are
    /// not found or the fd is not valid.
    private func directTunnelFd() -> Int32? {
        if let socket = ivarObject(packetFlow as NSObject, "socket"),
           let fd = ivarInt(socket, "fileDescriptor"),
           fd >= 0, fcntl(fd, F_GETFD) != -1 {
            return fd
        }
        if let fd = ivarInt(self, "tunnelFileDescriptor"),
           fd >= 0, fcntl(fd, F_GETFD) != -1 {
            return fd
        }
        return nil
    }

    private func ivarObject(_ object: NSObject, _ name: String) -> NSObject? {
        guard let ivar = class_getInstanceVariable(type(of: object), name),
              let value = object_getIvar(object, ivar) else {
            return nil
        }
        return value as? NSObject
    }

    /// Reads an integer ivar, whatever its width (int or long).
    private func ivarInt(_ object: NSObject, _ name: String) -> Int32? {
        guard let ivar = class_getInstanceVariable(type(of: object), name) else {
            return nil
        }
        let offset = ivar_getOffset(ivar)
        let base = Unmanaged.passUnretained(object).toOpaque()
        guard let encoding = ivar_getTypeEncoding(ivar) else { return nil }
        switch String(cString: encoding) {
        case "i", "I":
            return base.advanced(by: offset).assumingMemoryBound(to: Int32.self).pointee
        case "q", "Q":
            let value = base.advanced(by: offset).assumingMemoryBound(to: Int64.self).pointee
            guard value >= 0, value <= Int64(Int32.max) else { return nil }
            return Int32(value)
        default:
            return nil
        }
    }

    // MARK: - Timers: stats + health

    private func startTimers() {
        stopTimers()
        statsTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            self?.publishStats()
        }
        healthTimer = Timer.scheduledTimer(withTimeInterval: 15.0, repeats: true) { [weak self] _ in
            self?.healthCheck()
        }
        publishStats()
    }

    private func stopTimers() {
        statsTimer?.invalidate()
        statsTimer = nil
        healthTimer?.invalidate()
        healthTimer = nil
    }

    private func publishStats() {
        // Offline pause: while paused the bridge is stopped, so
        // there is nothing live to publish. Mirrors the Android
        // watchdog skipping its tick while paused.
        guard !networkPaused else { return }
        guard let tunnel = coreTunnel else { return }
        let statsJSON = tunnel.stats()
        guard var snapshot = StatsSnapshot.fromStatsJSON(statsJSON) else { return }
        diagnosticsTick(tunnel: tunnel, statsJSON: statsJSON)
        latencyTick(tunnel: tunnel, state: snapshot.state)
        // (Android 1.0.10) The shown latency is the live generate_204
        // ping; the core's connect-time round trip only until one lands.
        if liveLatencyMs > 0 {
            snapshot.rttMs = liveLatencyMs
            snapshot.rttProbe = "204"
        } else {
            snapshot.rttProbe = snapshot.rttMs > 0 ? "dial" : ""
        }
        snapshot.sessionZone = sessionServer?.zone ?? config?.zone ?? ""
        if let data = snapshot.encode() {
            AppGroup.defaults?.set(data, forKey: SharedKey.stats)
            AppGroup.defaults?.set(snapshot.updatedAt, forKey: SharedKey.statsUpdatedAt)
        }
        syncVerifiedResolvers(snapshot)
    }

    // MARK: - Live latency (Android TunnelManager latency ping)

    /// The last live ping (ms) of the current core tunnel; 0 = none yet.
    private var liveLatencyMs: Int64 = 0
    private var latencyTunnel: CoreTunnel?
    private var latencyPingInFlight = false
    private var lastLatencyPingAt = Date.distantPast
    /// 10 s, backed off to 60 s while the latency is stable, back to
    /// 10 s on a jump (Android 1.0.5-beta8).
    private var latencyPingIntervalS: TimeInterval = 10

    /// Every stats tick: one ping right after connect, then a re-ping
    /// while Home is on screen and the phone is in use — each ping opens
    /// a tunnel stream, so nobody pays for a value nobody sees. One ping
    /// at a time; TestLatency has its own 15 s timeout.
    private func latencyTick(tunnel: CoreTunnel, state: String) {
        if latencyTunnel !== tunnel {
            latencyTunnel = tunnel
            liveLatencyMs = 0
            latencyPingIntervalS = 10
            lastLatencyPingAt = .distantPast
            // A new core session: its one-shot diagnostics log again.
            geoErrorLogged = false
            pipeStallUpLogged = false
            pipeStallDownLogged = false
            soarPathUnavailableLogged = false
            unhealthyResolvers = []
        }
        guard state == "connected" else { return }
        let first = lastLatencyPingAt == .distantPast
        let due = Date().timeIntervalSince(lastLatencyPingAt) >= latencyPingIntervalS
        guard first || (due && SharedFlags.homeVisibleNow && (lastScreenOn ?? true)) else { return }
        guard !latencyPingInFlight else { return }
        latencyPingInFlight = true
        lastLatencyPingAt = Date()
        DispatchQueue.global(qos: .utility).async { [weak self] in
            let ms = tunnel.testLatency()
            DispatchQueue.main.async {
                guard let self = self else { return }
                self.latencyPingInFlight = false
                guard self.coreTunnel === tunnel, ms > 0 else { return }
                let prev = self.liveLatencyMs
                self.liveLatencyMs = ms
                // Stable = within ~±20%; a jump is 2x or +200 ms.
                let stable = prev > 0 && abs(ms - prev) * 100 <= prev * 20
                let jumped = prev > 0 && (ms >= prev * 2 || ms - prev >= 200)
                let next: TimeInterval = jumped ? 10 : (stable ? 60 : self.latencyPingIntervalS)
                if next != self.latencyPingIntervalS {
                    self.latencyPingIntervalS = next
                    SharedLog.append("Latency ping interval: \(Int(next))s (last=\(ms)ms prev=\(prev)ms)",
                                     level: .info, tag: "PacketTunnel")
                }
            }
        }
    }

    // MARK: - Diagnostics (1.0.5-beta53 iOS, Android beta48 log diet)

    private var diagTicks = 0
    private var lastStatsLine: String?
    private var lastDiagnosticLogs: Bool?
    private var lastScreenOn: Bool?

    /// Every second: follow the Diagnostic logs switch; every 15 s the
    /// lock state (SetScreenOn); every 20 s, with Diagnostic logs on,
    /// one "Stats" line (skipped when nothing moved) and the Soar stream
    /// close records (DrainStreamLog) minus the plain peer resets with
    /// nothing pending — exactly Android's UnbarVpnService lines. The
    /// "bridge" field is "-": iOS has no hev bridge (Go tunstack).
    private func diagnosticsTick(tunnel: CoreTunnel, statsJSON: String) {
        diagTicks += 1
        let diag = SharedFlags.diagnosticLogsOn
        if diag != lastDiagnosticLogs {
            lastDiagnosticLogs = diag
            tunnel.setDiagnosticLogging(diag)
        }
        if diagTicks % 15 == 0 {
            let on = screenProbe.isScreenOn()
            if on != lastScreenOn {
                lastScreenOn = on
                tunnel.setScreenOn(on)
            }
        }
        let statsObj = statsJSON.data(using: .utf8)
            .flatMap { (try? JSONSerialization.jsonObject(with: $0)) as? [String: Any] }
        if let o = statsObj {
            // (Android 2026-12-04) IPv6 through the tunnel, once per change.
            let v6 = o["ipv6"] as? String ?? ""
            if !v6.isEmpty && v6 != lastIpv6State {
                lastIpv6State = v6
                let dev = (o["deviceIpv6"] as? Bool) == true ? "yes" : "no"
                SharedLog.append("IPv6 through the tunnel: \(v6) (phone IPv6: \(dev))", level: .info, tag: "PacketTunnel")
            }
            // (Android 1.0.12) The country lookup's failure, logged once.
            let geoErr = o["geoError"] as? String ?? ""
            if !geoErr.isEmpty && !geoErrorLogged {
                geoErrorLogged = true
                SharedLog.append("GeoIP country lookup failed: \(geoErr)", level: .warn, tag: "PacketTunnel")
            }
        }
        guard diag, diagTicks % 20 == 0 else { return }
        if let o = statsObj {
            // (Android) Pipe stalls, once each per session.
            if (o["pipeStallUp"] as? Bool) == true && !pipeStallUpLogged {
                pipeStallUpLogged = true
                SharedLog.append("PipeStall up: no pipe progress for >10s while a connection is open", level: .warn, tag: "PacketTunnel")
            }
            if (o["pipeStallDown"] as? Bool) == true && !pipeStallDownLogged {
                pipeStallDownLogged = true
                SharedLog.append("PipeStall down: no pipe progress for >10s while a connection is open", level: .warn, tag: "PacketTunnel")
            }
            soarPathLog(o["pathStats"] as? [[String: Any]] ?? [])
        }
        if let o = statsObj {
            func n(_ k: String) -> Int64 { return (o[k] as? NSNumber)?.int64Value ?? 0 }
            let streams = n("maxStreams") > 0 ? "\(n("activeStreams"))/\(n("maxStreams"))" : "\(n("activeStreams"))"
            let line = "streams=\(streams) | bridge - | go up=\(n("up")) down=\(n("down")) wireUp=\(n("wireUp")) wireDown=\(n("wireDown")) | pipe up=\(n("socksUp")) down=\(n("socksDown")) udpDrop=\(n("udpDropped"))"
            if line != lastStatsLine {
                lastStatsLine = line
                SharedLog.append(line, tag: "Stats")
            }
        }
        let raw = tunnel.drainStreamLog()
        for rec in raw.split(separator: "\n") where !rec.isEmpty {
            // Hide only a plain peer reset with nothing pending.
            let routine = rec.contains("first=abort:soar: stream reset by peer@") && rec.contains("unacked=0")
            if !routine { SharedLog.append(String(rec), tag: "SoarStream") }
        }
    }

    private var lastIpv6State = ""
    private var geoErrorLogged = false
    private var pipeStallUpLogged = false
    private var pipeStallDownLogged = false
    private var soarPathUnavailableLogged = false
    private var lastPathSummary: String?
    private var lastPathListAt = Date.distantPast
    private var unhealthyResolvers: Set<String> = []

    /// (Android 1.0.5-beta48 log diet, "SoarPath") A summary line when it
    /// changes, the compact path list every 2 minutes, a resolver when it
    /// turns unhealthy and the ones that recovered. Diagnostic logs only.
    private func soarPathLog(_ paths: [[String: Any]]) {
        func d(_ p: [String: Any], _ k: String) -> Double { (p[k] as? NSNumber)?.doubleValue ?? 0 }
        func i(_ p: [String: Any], _ k: String) -> Int64 { (p[k] as? NSNumber)?.int64Value ?? 0 }
        func b(_ p: [String: Any], _ k: String) -> Bool { (p[k] as? Bool) ?? false }
        func str(_ p: [String: Any], _ k: String) -> String { (p[k] as? String) ?? "" }
        func f2(_ v: Double) -> String { String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), v) }
        guard !paths.isEmpty else {
            if !soarPathUnavailableLogged {
                soarPathUnavailableLogged = true
                SharedLog.append("pathStats unavailable", tag: "SoarPath")
            }
            return
        }
        let healthy = paths.filter { b($0, "healthy") }.count
        let suspended = paths.filter { b($0, "suspended") }.count
        let best = paths.max { d($0, "window") < d($1, "window") }
        let p0 = paths[0]
        let summary = "summary: \(paths.count) paths, \(healthy) healthy, best window \(best.map { d($0, "window") } ?? 0) @ \(best.map { str($0, "resolver") } ?? ""), \(suspended) suspended, dataAns=\(i(p0, "dataAns")) emptyAns=\(i(p0, "emptyAns")) downBytes=\(i(p0, "downBytes")) upBytes=\(i(p0, "upBytes")) liveQ=\(i(p0, "liveQueries")) wantQ=\(i(p0, "wantQueries")) backlog=\(i(p0, "backlog")) maxQ=\(i(p0, "maxInflight"))"
        if summary != lastPathSummary {
            lastPathSummary = summary
            SharedLog.append(summary, tag: "SoarPath")
        }
        if Date().timeIntervalSince(lastPathListAt) >= 120 {
            lastPathListAt = Date()
            let compact = paths.map { p in
                "\(str(p, "resolver")) w\(d(p, "window")) l\(f2(d(p, "loss"))) s\(i(p, "succ"))/l\(i(p, "late"))/n\(i(p, "never"))/e\(i(p, "expired")) nl=\(i(p, "name_len"))"
            }.joined(separator: " | ")
            SharedLog.append("paths: " + compact, tag: "SoarPath")
        }
        let unhealthyNow = paths.filter { b($0, "suspended") || d($0, "loss") > 0.5 || d($0, "window") <= 1.0 || !b($0, "verified") }
        let nowSet = Set(unhealthyNow.map { str($0, "resolver") })
        for p in unhealthyNow where !unhealthyResolvers.contains(str(p, "resolver")) {
            SharedLog.append("unhealthy resolver=\(str(p, "resolver")) transport=\(str(p, "transport")) verified=\(b(p, "verified")) suspended=\(b(p, "suspended")) rtt=\(i(p, "rtt") / 1_000_000)ms loss=\(f2(d(p, "loss"))) window=\(d(p, "window")) name_len=\(i(p, "name_len")) answer_limit=\(i(p, "answer_limit")) succ=\(i(p, "succ")) late=\(i(p, "late")) exp=\(i(p, "expired")) never=\(i(p, "never")) held=\(i(p, "heldMeanMs"))/\(i(p, "heldMaxMs"))ms", tag: "SoarPath")
        }
        let present = Set(paths.map { str($0, "resolver") })
        let recovered = unhealthyResolvers.filter { !nowSet.contains($0) && present.contains($0) }.sorted()
        if !recovered.isEmpty {
            SharedLog.append("recovered: " + recovered.joined(separator: ", "), tag: "SoarPath")
        }
        unhealthyResolvers = nowSet
    }

    /// Remember the Soar-verified resolvers (1.0.53, item 40).
    /// ONLY the verified list ever enters the memory — the
    /// plain-DNS "responding" count never does. The sync MERGES:
    /// the live verified set joins the stored pool, so a resolver
    /// that drops out of the live set is NOT forgotten — it stays
    /// until the 30s loop evicts it (3 missed probes) or it goes
    /// stale (7 days). Built-in mode only: Custom-mode paths are
    /// the user's own resolvers, not the built-in pool. Compared
    /// as a set, so a mere RTT reordering does not rewrite the
    /// store on every tick.
    private func syncVerifiedResolvers(_ snapshot: StatsSnapshot) {
        // (1.0.5-beta53 iOS, Android beta51): every mode keeps a pool
        // now — Custom and Import write their own (per list), never
        // Built-in's.
        guard let config = config else { return }
        let store = ResolverHealthStore.forPool(config.poolId)
        // (1.0.5-beta53 iOS, Android 2026-12-04) The network's own DNS
        // servers are session-only: they never enter the stored pool.
        let sessionOnly = Set(snapshot.networkResolvers)
        let verified = snapshot.verifiedResolvers.filter { !sessionOnly.contains($0.addr) }
        guard !verified.isEmpty else { return }
        let verifiedAddrs = Set(verified.map { $0.addr })
        let probeAddrs = Set(snapshot.probeResolvers)
        guard verifiedAddrs != lastSyncedVerifiedAddrs
                || probeAddrs != lastSeenProbeAddrs else { return }
        lastSyncedVerifiedAddrs = verifiedAddrs
        lastSeenProbeAddrs = probeAddrs
        // Evicted by the 30s loop since the last handoff: in the
        // handed set but no longer in the core's probe list. They
        // leave the pool here — the loop's 3-miss verdict is the
        // pool's death path (staleness is the backstop for entries
        // the loop never re-probes). An empty probe list means the
        // core predates the field (or never received a list):
        // evict nothing.
        let evicted: Set<String> = probeAddrs.isEmpty ? [] : lastHandedProbeAddrs.subtracting(probeAddrs)
        store.merge(verified.map {
            RememberedResolver(addr: $0.addr, rttMs: Int($0.rttMs), checkedAtMs: 0, transport: $0.transport, loss: $0.loss)
        }, evicting: evicted)
        // Hand the pool to the Go core when it changed, so its
        // 30s loop rotates over the fresh pool. (The old code
        // handed the list on every sync — that reset the loop's
        // miss counters and rotation cursor each time.)
        let poolAddrs = store.freshAddrs()
        if Set(poolAddrs) != lastHandedProbeAddrs {
            lastHandedProbeAddrs = Set(poolAddrs)
            coreTunnel?.setHealthyProbeResolvers(poolAddrs.joined(separator: ", "))
        }
    }

    private func writeStoppedStats() {
        let snapshot = StatsSnapshot(up: 0, down: 0, rttMs: 0, state: "stopped",
                                     serverIP: "", updatedAt: Date().timeIntervalSince1970)
        if let data = snapshot.encode() {
            AppGroup.defaults?.set(data, forKey: SharedKey.stats)
        }
    }

    /// (1.0.5, H5) Kill switch: the tunnel is down but the provider is
    /// kept up, so traffic is blocked until a reconnect succeeds. The
    /// app's Home card reads this state ("blocked") and shows it. The
    /// next live core overwrites it on its first stats tick.
    private func writeBlockedStats() {
        let now = Date().timeIntervalSince1970
        let snapshot = StatsSnapshot(up: 0, down: 0, rttMs: 0, state: "blocked",
                                     serverIP: "", updatedAt: now)
        if let data = snapshot.encode() {
            AppGroup.defaults?.set(data, forKey: SharedKey.stats)
            AppGroup.defaults?.set(now, forKey: SharedKey.statsUpdatedAt)
        }
    }

    /// Health check: while connecting, fail after 45s without a
    /// connection; while connected, probe the tunnel about once a minute
    /// and fail after two consecutive failures. Failing goes through
    /// failTunnel: with the kill switch on traffic stays blocked and the
    /// provider reconnects itself; with it off the tunnel is cancelled
    /// with an error (Always-on, when on, then restarts it).
    private func healthCheck() {
        // Offline pause: skip the whole check while paused, or
        // the two-failure teardown would fire a reconnect into
        // a dead network. Mirrors the Android watchdog skip.
        guard !networkPaused else { return }
        guard let tunnel = coreTunnel else { return }
        healthTicks += 1
        let statsJSON = tunnel.stats()
        let state = StatsSnapshot.fromStatsJSON(statsJSON)?.state ?? "stopped"
        if failoverInProgress { return }
        if state != "connected" {
            if Date().timeIntervalSince(startTime) > 45 {
                // (1.0.5) A server that never connects: try the next
                // one before giving up.
                if Self.autoFailoverEnabled(), switchAfterConnectFailure(reason: "did not connect within 45 seconds") {
                    return
                }
                let message = "Tunnel did not connect within 45 seconds"
                SharedLog.append(message, level: .error, tag: "PacketTunnel")
                failTunnel(message)
            }
            return
        }
        // (1.0.5, H5) Connected again: the kill-switch backoff restarts
        // from 5s on the next failure.
        killSwitchAttempt = 0
        sessionEverConnected = true
        // (1.0.5) Server failover: judge the server's liveness on
        // every tick (authenticated answers, not test() below, which
        // succeeds on a dead server once a session exists).
        if Self.autoFailoverEnabled(), let f = failover,
           let data = statsJSON.data(using: .utf8),
           let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] {
            let silent = (obj["serverSilentMs"] as? NSNumber)?.int64Value ?? 0
            let errAgo = (obj["resolverErrAgoMs"] as? NSNumber)?.int64Value ?? -1
            let verdict = f.evaluate(Self.nowMs(), serverSilentMs: silent,
                                     resolverErrAgoMs: errAgo, networkUp: !networkPaused)
            if verdict != CoreFailoverOK {
                var next: FailoverServer?
                if verdict == CoreFailoverSwitch { next = pickFailoverServer() }
                if let n = next {
                    SharedLog.append("Server silent for \(silent / 1000)s; switching to \(n.name)", level: .warn, tag: "PacketTunnel")
                    sessionServer = n
                    // (Android failover_switched) "Server not answering.
                    // Switched to …" in the app and the Live Activity.
                    AppGroup.defaults?.set(n.name, forKey: SharedFlags.failoverNoticeName)
                    AppGroup.defaults?.set(Date().timeIntervalSince1970, forKey: SharedFlags.failoverNoticeAt)
                } else {
                    SharedLog.append("Server silent for \(silent / 1000)s; reconnecting it" +
                                     (verdict == CoreFailoverSwitch ? " (no other server available)" : ""),
                                     level: .warn, tag: "PacketTunnel")
                }
                restartForFailover()
                return
            }
        }
        guard healthTicks % 4 == 0 else { return }  // ~once a minute
        DispatchQueue.global(qos: .utility).async { [weak self] in
            guard let self = self, let tunnel = self.coreTunnel else { return }
            let failure = tunnel.test()
            DispatchQueue.main.async {
                if failure.isEmpty {
                    self.consecutiveHealthFailures = 0
                } else {
                    self.consecutiveHealthFailures += 1
                    SharedLog.append("Health check failed (\(self.consecutiveHealthFailures)): \(failure)", level: .error, tag: "PacketTunnel")
                    if self.consecutiveHealthFailures >= 2 {
                        // The tunnel this probe ran on may already be
                        // gone (failover restart, kill-switch teardown).
                        guard self.coreTunnel === tunnel else { return }
                        self.failTunnel("Tunnel health check failed: \(failure)")
                    }
                }
            }
        }
    }

    // MARK: - Server failover (1.0.5)

    private static func nowMs() -> Int64 {
        return Int64(Date().timeIntervalSince1970 * 1000)
    }

    /// The app's servers as it saved them (JSON [Server] in the App
    /// Group). Read as plain dictionaries: the Server model lives in
    /// the app target.
    private static func sharedServers() -> [[String: Any]] {
        guard let data = AppGroup.defaults?.data(forKey: SharedKey.servers),
              let arr = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]] else {
            return []
        }
        return arr
    }

    /// The live setting (default on), read from the app's snapshot so
    /// a change applies without a reconnect.
    private static func autoFailoverEnabled() -> Bool {
        guard let data = AppGroup.defaults?.data(forKey: SharedKey.settings),
              let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            return true
        }
        return obj["autoFailover"] as? Bool ?? true
    }

    /// A stable positive id for a server UUID (FNV-1a 64), so the
    /// policy's int64 ids survive reordering of the list.
    private static func serverId(_ uuid: String) -> Int64 {
        var h: UInt64 = 0xcbf29ce484222325
        for b in uuid.lowercased().utf8 {
            h ^= UInt64(b)
            h = h &* 0x100000001b3
        }
        return max(1, Int64(bitPattern: h & 0x7fff_ffff_ffff_ffff))
    }

    private static func serverId(matchingZone zone: String, key: String, in servers: [[String: Any]]) -> Int64 {
        let z = zone.trimmingCharacters(in: .whitespaces).lowercased()
        let k = key.trimmingCharacters(in: .whitespaces)
        for s in servers {
            let sz = (s["zone"] as? String ?? "").trimmingCharacters(in: .whitespaces).lowercased()
            let sk = (s["serverKeyB64"] as? String ?? "").trimmingCharacters(in: .whitespaces)
            if sz == z, sk == k, let id = s["id"] as? String { return serverId(id) }
        }
        return 0
    }

    /// The policy's pick among the app's servers, or nil when none is left.
    private func pickFailoverServer() -> FailoverServer? {
        guard let f = failover else { return nil }
        let servers = Self.sharedServers()
        guard servers.count > 1 else { return nil }
        let now = Self.nowMs()
        var candidates: [[String: Any]] = []
        var byId: [Int64: FailoverServer] = [:]
        for s in servers {
            guard let uuid = s["id"] as? String,
                  let zone = s["zone"] as? String,
                  let key = s["serverKeyB64"] as? String else { continue }
            let id = Self.serverId(uuid)
            byId[id] = FailoverServer(id: id, name: s["name"] as? String ?? zone, zone: zone, keyB64: key)
            // lastTestError: absent = never tested, "" = ok, else failed.
            // testedAtMs: the app's lastTestedAtMs (Android); a result
            // saved before it existed counts as fresh.
            let err = s["lastTestError"] as? String
            let testedAt = (s["lastTestedAtMs"] as? NSNumber)?.int64Value ?? (err == nil ? Int64(0) : now)
            var c: [String: Any] = ["id": id, "testedAtMs": testedAt]
            if let e = err { c["healthy"] = e.isEmpty } else { c["healthy"] = NSNull() }
            if let lat = s["lastLatencyMs"] as? NSNumber { c["latencyMs"] = lat } else { c["latencyMs"] = NSNull() }
            candidates.append(c)
        }
        guard let data = try? JSONSerialization.data(withJSONObject: candidates),
              let json = String(data: data, encoding: .utf8) else { return nil }
        let next = f.next(json, nowMs: now)
        return next > 0 ? byId[next] : nil
    }

    /// After a connect that failed (or never came up): record it and
    /// switch to the next server. False when no server is left.
    private func switchAfterConnectFailure(reason: String) -> Bool {
        guard let f = failover else { return false }
        f.onConnectFailed(currentServerId, nowMs: Self.nowMs())
        guard let next = pickFailoverServer() else {
            SharedLog.append("Connect failed (\(reason)); no other server left to try", level: .error, tag: "PacketTunnel")
            return false
        }
        SharedLog.append("Connect failed (\(reason)); switching to \(next.name)", level: .warn, tag: "PacketTunnel")
        sessionServer = next
        restartForFailover()
        return true
    }

    /// Tear the tunnel down the way stopTunnel does (but keep the
    /// provider and the path monitor) and start it again, on
    /// sessionServer when a switch set it. A failed start moves on
    /// to the next server; with none left it fails the way a failed
    /// health check does (failTunnel: blocked + retry with the kill
    /// switch on, cancelled with the error when it is off).
    private func restartForFailover() {
        failoverInProgress = true
        stopTimers()
        let oldBridge = bridge
        bridge = nil
        let oldTunnel = coreTunnel
        coreTunnel = nil
        DispatchQueue.global(qos: .utility).async { [weak self] in
            oldBridge?.stop()
            try? oldTunnel?.detachTun()
            try? oldTunnel?.stop()
            DispatchQueue.main.async {
                guard let self = self, !self.providerStopped else { return }
                self.startTunnelCore { [weak self] error in
                    guard let self = self else { return }
                    self.failoverInProgress = false
                    guard let error = error else {
                        SharedLog.append("Tunnel restarted", level: .info, tag: "PacketTunnel")
                        return
                    }
                    let message = "Restart failed: \(error.localizedDescription)"
                    SharedLog.append(message, level: .error, tag: "PacketTunnel")
                    // Offline: the path monitor resumes it; not the server's fault.
                    if self.networkPaused { return }
                    if Self.autoFailoverEnabled(), self.switchAfterConnectFailure(reason: message) {
                        return
                    }
                    self.failTunnel(message)
                }
            }
        }
    }

    // MARK: - Kill switch (1.0.5, H5)

    /// The live Kill switch setting (default on), read from the app's
    /// snapshot like autoFailoverEnabled, so a change applies to the
    /// next failure without a reconnect.
    private static func killSwitchEnabled() -> Bool {
        guard let data = AppGroup.defaults?.data(forKey: SharedKey.settings),
              let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            return true
        }
        return obj["killSwitch"] as? Bool ?? true
    }

    /// The kill switch applies in VPN mode only: SOCKS mode captures
    /// no device traffic, so there is nothing to block.
    private func killSwitchActive() -> Bool {
        return sessionEverConnected && Self.killSwitchEnabled() && config?.mode == "vpn"
    }

    /// The tunnel failed while the user did not ask to stop (no
    /// connect within 45s, two failed health checks, or a restart
    /// that failed with no server left to fail over to). Automatic
    /// failover has already had its turn at every call site.
    ///
    /// Kill switch off: cancel with the error, as before.
    /// Kill switch on: tear the core down but keep the provider and
    /// its network settings (default routes into the TUN, plus
    /// includeAllNetworks set by the app), so traffic is blocked
    /// instead of going direct; publish "blocked" and retry with
    /// backoff until a reconnect succeeds or the user disconnects.
    private func failTunnel(_ message: String) {
        setLastError(message)
        guard killSwitchActive(), !providerStopped else {
            cancelTunnelWithError(tunnelError(message))
            return
        }
        SharedLog.append("Kill switch: \(message); traffic blocked until reconnected", level: .warn, tag: "PacketTunnel")
        stopTimers()
        // Take the bridge and the core out first (as
        // restartForFailover does) so nothing else stops them twice.
        let oldBridge = bridge
        bridge = nil
        let oldTunnel = coreTunnel
        coreTunnel = nil
        writeBlockedStats()
        DispatchQueue.global(qos: .utility).async {
            oldBridge?.stop()
            try? oldTunnel?.detachTun()
            try? oldTunnel?.stop()
        }
        scheduleKillSwitchRetry()
    }

    /// Schedule the next reconnect: 5s, 10s, 20s, then every 30s.
    private func scheduleKillSwitchRetry() {
        killSwitchRetryItem?.cancel()
        let delays: [TimeInterval] = [5, 10, 20, 30]
        let delay = delays[min(killSwitchAttempt, delays.count - 1)]
        killSwitchAttempt += 1
        SharedLog.append("Kill switch: reconnecting in \(Int(delay))s (attempt \(killSwitchAttempt))", level: .info, tag: "PacketTunnel")
        let item = DispatchWorkItem { [weak self] in
            self?.killSwitchRetry()
        }
        killSwitchRetryItem = item
        DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: item)
    }

    /// One reconnect: a fresh start on the app's own server (a new
    /// failover round, like a system start), through the same start
    /// path. A start that fails schedules the next attempt; a start
    /// that succeeds is judged by healthCheck, which comes back here
    /// through failTunnel if it never connects. While offline the
    /// path monitor owns the resume, so the retry stands down.
    private func killSwitchRetry() {
        killSwitchRetryItem = nil
        guard !providerStopped else { return }
        if networkPaused {
            SharedLog.append("Kill switch: offline; the reconnect waits for a network", level: .warn, tag: "PacketTunnel")
            return
        }
        // Something else (a resume, a failover restart) already
        // brought a tunnel up or is doing so.
        guard coreTunnel == nil, !failoverInProgress else { return }
        guard killSwitchActive() else {
            // Turned off while blocked: fall back to today's behaviour.
            let message = AppGroup.defaults?.string(forKey: SharedKey.lastError) ?? "Tunnel failed"
            cancelTunnelWithError(tunnelError(message))
            return
        }
        sessionServer = nil
        failover?.reset(-1)
        startTunnelCore { [weak self] error in
            guard let self = self else { return }
            guard let error = error else {
                SharedLog.append("Kill switch: tunnel restarted; waiting for it to connect", level: .info, tag: "PacketTunnel")
                return
            }
            let message = "Reconnect failed: \(error.localizedDescription)"
            SharedLog.append(message, level: .error, tag: "PacketTunnel")
            self.setLastError(message)
            if self.providerStopped || self.networkPaused { return }
            self.discardFailedCore()
            self.writeBlockedStats()
            self.scheduleKillSwitchRetry()
        }
    }

    /// A start that failed after creating the core (e.g. Start threw)
    /// leaves it in coreTunnel; drop it so the next retry's
    /// coreTunnel == nil guard lets it through.
    private func discardFailedCore() {
        stopTimers()
        let oldBridge = bridge
        bridge = nil
        guard let failed = coreTunnel else {
            oldBridge?.stop()
            return
        }
        coreTunnel = nil
        DispatchQueue.global(qos: .utility).async {
            oldBridge?.stop()
            try? failed.detachTun()
            try? failed.stop()
        }
    }

    /// A network came back while the kill switch is waiting to
    /// reconnect: try now instead of waiting out the backoff.
    private func retryKillSwitchNowIfPending() {
        guard let item = killSwitchRetryItem, !providerStopped, !networkPaused else { return }
        item.cancel()
        killSwitchRetryItem = nil
        SharedLog.append("Kill switch: network changed; reconnecting now", level: .info, tag: "PacketTunnel")
        killSwitchRetry()
    }

    // MARK: - Helpers

    private func tunnelError(_ message: String) -> NSError {
        return NSError(domain: "org.breakthebarriers.unbar",
                       code: 1,
                       userInfo: [NSLocalizedDescriptionKey: message])
    }

    private func setLastError(_ message: String) {
        AppGroup.defaults?.set(message, forKey: SharedKey.lastError)
    }
}

// MARK: - PacketBridge
//
// Fallback data plane: a SOCK_DGRAM Unix socketpair. One end is handed
// to the Go core (which only does plain Read/Write on it); the other
// end is shuttled to/from packetFlow here. SOCK_DGRAM preserves packet
// boundaries, so each datagram is exactly one IP packet.

private final class PacketBridge {
    /// The fd handed to Core AttachTun.
    let coreFd: Int32
    /// The fd this class reads/writes on.
    private let swiftFd: Int32
    private weak var provider: NEPacketTunnelProvider?
    private var readSource: DispatchSourceRead?
    private var running = false

    init?(provider: NEPacketTunnelProvider) {
        var fds = [Int32](repeating: -1, count: 2)
        guard socketpair(AF_UNIX, SOCK_DGRAM, 0, &fds) == 0,
              fds[0] >= 0, fds[1] >= 0 else {
            return nil
        }
        coreFd = fds[0]
        swiftFd = fds[1]
        self.provider = provider
        // Non-blocking on the Swift side so the dispatch source can drain it.
        _ = fcntl(swiftFd, F_SETFL, O_NONBLOCK)
    }

    func start() {
        guard !running else { return }
        running = true
        let queue = DispatchQueue(label: "org.breakthebarriers.unbar.bridge")
        readSource = DispatchSource.makeReadSource(fileDescriptor: swiftFd, queue: queue)
        readSource?.setEventHandler { [weak self] in
            self?.drainSocket()
        }
        readSource?.resume()
        pumpRead()
    }

    func stop() {
        running = false
        readSource?.cancel()
        readSource = nil
        close(swiftFd)
        close(coreFd)
    }

    /// Packets from the system -> the socket -> the Go core.
    private func pumpRead() {
        guard running, let provider = provider else { return }
        provider.packetFlow.readPackets { [weak self] packets, _ in
            guard let self = self, self.running else { return }
            for packet in packets {
                packet.withUnsafeBytes { raw in
                    guard let base = raw.baseAddress else { return }
                    _ = send(self.swiftFd, base, packet.count, 0)
                }
            }
            self.pumpRead()
        }
    }

    /// Packets from the Go core -> the socket -> the system.
    private func drainSocket() {
        var buffer = [UInt8](repeating: 0, count: 65535)
        while running {
            let count = recv(swiftFd, &buffer, buffer.count, 0)
            guard count > 0 else { return }
            let data = Data(buffer[0..<count])
            // (1.0.5, H4) The core now also writes IPv6 (RST, ICMPv6
            // unreachable): tag each packet with its own family.
            let family = (buffer[0] >> 4) == 6 ? AF_INET6 : AF_INET
            provider?.packetFlow.writePackets([data],
                                              withProtocols: [NSNumber(value: family)])
        }
    }
}

// MARK: - MTU Auto

/// MTU Auto: resolve the MTU setting to the effective value used
/// for the Go tunstack (via SetMTU) and the TUN interface (via the
/// network settings). A manual value (1280/1400/1500) is used
/// as-is. Auto (0) mirrors the active physical interface MTU
/// (the interface NWPathMonitor reports as active), clamped to
/// [1280, 1500]: 1280 is the IPv6 minimum and 1500 the usual
/// Wi-Fi/Ethernet ceiling. No encapsulation overhead is
/// subtracted: inner IP packets are terminated by the local
/// stack and their TCP streams are carried through the DNS
/// tunnel, so an inner packet is never wrapped in an outer
/// IP/UDP/DNS packet. The outer DNS answer size is a separate
/// setting, probed per resolver path. Auto falls back to 1280
/// when the interface MTU cannot be read. This is the local
/// interface MTU, not a measured end-to-end path MTU.
private let mtuAutoFallback = 1280

private func resolveMTU(_ mtuSetting: Int, interfaceName: String? = nil) -> Int {
    if mtuSetting != 0 { return mtuSetting }
    let ifaceMtu = readInterfaceMTU(preferred: interfaceName)
    return min(max(ifaceMtu ?? mtuAutoFallback, 1280), 1500)
}

/// Read an interface MTU via getifaddrs: the AF_LINK entry's
/// if_data carries ifi_mtu. When `preferred` (the active physical
/// interface from NWPathMonitor currentPath.availableInterfaces)
/// is given, only that interface's MTU is used — never an
/// arbitrary first interface, which could be our own utun on a
/// reconnect. With no name, only a physical-looking interface
/// (en* Wi-Fi/wired, pdp_ip* cellular) is accepted.
private func readInterfaceMTU(preferred: String? = nil) -> Int? {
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
