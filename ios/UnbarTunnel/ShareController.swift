// ShareController.swift — (1.0.5-beta53 iOS, ports Android ShareManager)
// runs connection sharing inside the packet tunnel extension.
//
// Sharing runs exactly while the tunnel is connected and the setting is
// on; every reconnect (offline pause, failover, kill-switch retry) builds
// a new core tunnel, whose Stop already closed the old share, so the next
// tick starts it again on the new one. Every 5 s the LAN addresses are
// re-read and handed to the core (SetShareAllowedLocal), the setting is
// re-read (a change restarts the share, like Android's collectLatest),
// and the live state is written back to the App Group for the app.
//
// iOS has no wake lock: the extension keeps running while the VPN is up,
// screen on or off, so nothing replaces Android's partial wake lock.

import Foundation
import UnbarCore

final class ShareController {
    private struct Running: Equatable {
        let tunnel: ObjectIdentifier
        let port: Int
        let username: String
        let password: String
    }

    private let currentTunnel: () -> CoreTunnel?
    private var timer: Timer?
    private var running: Running?
    private var addresses: [ShareAddress] = []
    private var lastError: String?
    private var failedConfig: Running?

    init(currentTunnel: @escaping () -> CoreTunnel?) {
        self.currentTunnel = currentTunnel
    }

    /// Called once the tunnel is up (and after each restart).
    func start() {
        DispatchQueue.main.async {
            if self.timer == nil {
                self.timer = Timer.scheduledTimer(withTimeInterval: 5.0, repeats: true) { [weak self] _ in
                    self?.tick()
                }
            }
            self.tick()
        }
    }

    /// Called when the tunnel stops for good (stopTunnel).
    func stop() {
        let work = {
            self.timer?.invalidate()
            self.timer = nil
            self.stopShare()
            self.writeState()
        }
        if Thread.isMainThread { work() } else { DispatchQueue.main.sync(execute: work) }
    }

    /// The app changed the setting: apply it now.
    func applyNow() {
        DispatchQueue.main.async { self.tick() }
    }

    private func tick() {
        let cfg = ShareConfig.load()
        guard cfg.enabled, let tunnel = currentTunnel() else {
            stopShare()
            lastError = nil
            failedConfig = nil
            writeState()
            return
        }
        // (Android 1.0.5-beta9) No password: empty credentials
        // together; the stored pair stays saved for later.
        let password = cfg.requireAuth ? ShareKeychain.password() : ""
        let user = cfg.requireAuth ? cfg.username : ""
        if cfg.requireAuth && (user.isEmpty || password.isEmpty) {
            // Never share with a half-set pair when a password is required.
            stopShare()
            writeState()
            return
        }
        let want = Running(tunnel: ObjectIdentifier(tunnel), port: cfg.port, username: user, password: password)
        let fresh = LANAddresses.current()
        if running != want {
            stopShare()
            // A start that failed with this exact config (e.g. port in
            // use) is reported, not retried in a loop (core/share.go).
            if failedConfig == want {
                addresses = fresh
                writeState()
                return
            }
            addresses = fresh
            do {
                try tunnel.startShare(cfg.port, username: user, password: password,
                                      allowedLocalCSV: LANAddresses.csv(addresses))
                running = want
                lastError = nil
                failedConfig = nil
                SharedLog.append("Share: sharing on port \(cfg.port) (\(addresses.count) LAN address(es))", level: .info, tag: "Share")
            } catch {
                let msg = error.localizedDescription
                lastError = msg
                failedConfig = want
                SharedLog.append("Share: sharing could not start: \(msg)", level: .error, tag: "Share")
            }
        } else if fresh != addresses {
            addresses = fresh
            tunnel.setShareAllowedLocal(LANAddresses.csv(addresses))
        }
        writeState()
    }

    private func stopShare() {
        guard running != nil else { return }
        running = nil
        // The tunnel may already be a new one (its Stop closed the old
        // share); stopping a tunnel with no share is a no-op.
        try? currentTunnel()?.stopShare()
    }

    private func writeState() {
        var s = ShareState()
        s.running = running != nil
        s.addresses = running != nil ? addresses : LANAddresses.current()
        if running != nil, let tunnel = currentTunnel() {
            s.clients = max(0, tunnel.shareClients())
        }
        s.error = lastError
        s.updatedAt = Date().timeIntervalSince1970
        s.save()
    }
}
