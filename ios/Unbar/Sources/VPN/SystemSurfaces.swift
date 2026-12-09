// SystemSurfaces.swift — (1.0.5-beta53 iOS) keeps the home-screen
// widget and the Live Activity in step with the tunnel, from the app.
//
// - Widget (Android UnbarWidgetUpdater): on every VPN status change, a
//   server choice or rename and a language change, the status and the
//   server's display name (+ the localized button labels) go to the App
//   Group and the widget timeline reloads.
// - Live Activity (Android connected notification): started when the
//   tunnel connects, ended when it disconnects, and updated with the
//   speeds on each stats tick while the app runs — only when the shown
//   text changes (Android 1.0.38 e-iii). iOS cannot update a Live
//   Activity from the packet tunnel extension without push, so while the
//   app is suspended the speeds stay as last shown; they catch up when
//   the app runs again.

import Foundation
import Combine
import UIKit
#if canImport(ActivityKit)
import ActivityKit
#endif

public final class SystemSurfaces {
    public static let shared = SystemSurfaces()

    private var bag = Set<AnyCancellable>()
    private var lastLine: String?
    private var activityStarting = false

    private init() {}

    /// Called once at launch.
    public func start() {
        let vpn = VPNManager.shared
        let settings = AppSettings.shared
        let stats = StatsStore.shared
        vpn.$state
            .removeDuplicates()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] state in self?.stateChanged(state) }
            .store(in: &bag)
        Publishers.CombineLatest(settings.$servers, settings.$activeServerId)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _, _ in
                DispatchQueue.main.async { self?.writeWidget() }
            }
            .store(in: &bag)
        LocalizationManager.shared.objectWillChange
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                DispatchQueue.main.async {
                    self?.lastLine = nil
                    self?.writeWidget()
                    self?.updateActivity()
                }
            }
            .store(in: &bag)
        Publishers.CombineLatest(stats.$upSpeedBps, stats.$downSpeedBps)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _, _ in self?.updateActivity() }
            .store(in: &bag)
        // (1.0.5, F1) The display state drives the Live Activity line
        // and the widget pill: refresh both on every change, not only
        // when the speeds move (an idle tunnel's speeds never change,
        // but its display state does — e.g. into "Server not
        // responding").
        stats.$displayStatus
            .removeDuplicates()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                DispatchQueue.main.async {
                    self?.writeWidget()
                    self?.updateActivity()
                }
            }
            .store(in: &bag)
        stats.$failoverSwitchedTo
            .removeDuplicates()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                DispatchQueue.main.async { self?.updateActivity() }
            }
            .store(in: &bag)
        settings.$showSpeedsInLiveActivity
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                DispatchQueue.main.async {
                    self?.lastLine = nil
                    self?.updateActivity()
                }
            }
            .store(in: &bag)
    }

    private func stateChanged(_ state: VPNState) {
        writeWidget()
        switch state {
        case .connected:
            // Speeds need the stats poll, whichever screen is open.
            StatsStore.shared.startPolling()
            startActivity()
        case .disconnected, .invalid:
            endActivities()
        default:
            break
        }
    }

    // MARK: - Widget

    private func widgetStatus(_ state: VPNState) -> String {
        switch state {
        case .connected: return "connected"
        case .connecting, .reasserting: return "connecting"
        case .disconnecting: return "disconnecting"
        case .disconnected, .invalid: return "disconnected"
        }
    }

    private func writeWidget() {
        let loc = LocalizationManager.shared
        let status = widgetStatus(VPNManager.shared.state)
        WidgetState.writeLabels(connect: loc.tr("home.connect"), disconnect: loc.tr("home.disconnect"),
                                rtl: loc.isRTL)
        // (1.0.5, F1) The widget pill follows the home card, from the
        // same display-state source. Written before the early return
        // below, so a connected widget gets it too.
        WidgetState.writeDisplayStatus(StatsStore.shared.displayStatus.rawValue)
        // While connected the extension's name stands (it is the
        // server failover switched to, when it did).
        if status == "connected" && !WidgetState.serverName.isEmpty {
            WidgetState.write(status: status, serverName: WidgetState.serverName)
            return
        }
        let settings = AppSettings.shared
        let name = (settings.activeServer ?? settings.servers.first)?.name ?? ""
        WidgetState.write(status: status, serverName: name)
    }

    // MARK: - Live Activity

    private func content() -> (title: String, line: String, disconnect: String, rtl: Bool) {
        let loc = LocalizationManager.shared
        let name = WidgetState.serverName.trimmingCharacters(in: .whitespaces)
        let title = name.isEmpty ? loc.tr("app.name") : name
        let line: String
        if let switched = StatsStore.shared.failoverSwitchedTo {
            // (Android failover_switched) for ~10 s after a switch.
            line = loc.tr("home.failover_switched", switched)
        } else {
            // (1.0.5, F1) The Live Activity follows the same display
            // state as the home card: while the tunnel is not healthy
            // (authenticating, not answering, blocked, reconnecting)
            // the line says so instead of the speeds or "You are
            // protected." — speeds would imply a working tunnel.
            // Healthy (protected / proxy ready): speeds when the
            // switch is on, else the pill label.
            let s = StatsStore.shared
            let display = s.displayStatus
            if display == .protected || display == .proxyReady,
               AppSettings.shared.showSpeedsInLiveActivity {
                // Upload first, like Android (and v2rayNG).
                line = "↑ \(StatsStore.formatSpeed(max(0, s.upSpeedBps)))   ↓ \(StatsStore.formatSpeed(max(0, s.downSpeedBps)))"
            } else {
                line = loc.tr(display.labelKey)
            }
        }
        return (title, line, loc.tr("home.disconnect"), loc.isRTL)
    }

    private func startActivity() {
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let c = content()
        let state = UnbarActivityAttributes.ContentState(title: c.title, line: c.line,
                                                         disconnectLabel: c.disconnect, rtl: c.rtl)
        if let existing = Activity<UnbarActivityAttributes>.activities.first {
            lastLine = c.title + "\n" + c.line
            Task { await existing.update(using: state) }
            return
        }
        guard !activityStarting else { return }
        activityStarting = true
        do {
            _ = try Activity<UnbarActivityAttributes>.request(attributes: UnbarActivityAttributes(),
                                                              contentState: state, pushType: nil)
            lastLine = c.title + "\n" + c.line
        } catch {
            SharedLog.append("Live Activity could not start: \(error.localizedDescription)", level: .error, tag: "LiveActivity")
        }
        activityStarting = false
        #endif
    }

    private func updateActivity() {
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        guard VPNManager.shared.state == .connected,
              let activity = Activity<UnbarActivityAttributes>.activities.first else { return }
        let c = content()
        let key = c.title + "\n" + c.line
        guard key != lastLine else { return }
        lastLine = key
        let state = UnbarActivityAttributes.ContentState(title: c.title, line: c.line,
                                                         disconnectLabel: c.disconnect, rtl: c.rtl)
        Task { await activity.update(using: state) }
        #endif
    }

    private func endActivities() {
        lastLine = nil
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        for activity in Activity<UnbarActivityAttributes>.activities {
            Task { await activity.end(using: nil, dismissalPolicy: .immediate) }
        }
        #endif
    }
}

/// (1.0.5-beta53 iOS, Android ToggleWidgetAction) Runs the widget /
/// Live Activity button in the app process.
enum WidgetToggle {
    static func run() async {
        await withCheckedContinuation { (cont: CheckedContinuation<Void, Never>) in
            DispatchQueue.main.async {
                VPNManager.shared.toggleFromWidget {
                    cont.resume()
                }
            }
        }
    }
}
