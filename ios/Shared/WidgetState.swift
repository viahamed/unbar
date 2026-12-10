// WidgetState.swift — (1.0.5-beta53 iOS, ports Android
// UnbarWidgetUpdater) the state the home-screen widget and the Live
// Activity show: the tunnel status and the connected server's display
// name (the name the user gave it, never its IP or zone).
//
// Written by the app (on every VPN status change and server choice)
// and by the tunnel extension (on start/stop, and the server it
// switched to on failover), through the App Group; each write asks
// WidgetKit to redraw. Shared by the app, the extension and the widget.

import Foundation
#if canImport(WidgetKit)
import WidgetKit
#endif

public enum WidgetState {
    public static let kind = "UnbarWidget"
    private static let statusKey = "widgetStatus"
    private static let serverNameKey = "widgetServerName"
    private static let connectLabelKey = "widgetConnectLabel"
    private static let disconnectLabelKey = "widgetDisconnectLabel"
    private static let rtlKey = "widgetRtl"
    private static let displayStatusKey = "widgetDisplayStatus"

    /// "connected" | "connecting" | "disconnecting" | "disconnected"
    /// (Android WIDGET_STATUS_KEY values).
    public static var status: String {
        return AppGroup.defaults?.string(forKey: statusKey) ?? "disconnected"
    }

    /// (1.0.5, F1) The display state (DisplayStatus raw value), so
    /// the widget shows the same status pill as the home card.
    /// Written by the app from StatsStore.displayStatus on every
    /// change, and by the extension at tunnel start/stop (below).
    /// "disconnected" when never written.
    public static var displayStatus: String {
        return AppGroup.defaults?.string(forKey: displayStatusKey) ?? "disconnected"
    }

    public static func writeDisplayStatus(_ status: String) {
        let d = AppGroup.defaults
        guard d?.string(forKey: displayStatusKey) != status else { return }
        d?.set(status, forKey: displayStatusKey)
        reload()
    }

    public static var serverName: String {
        return AppGroup.defaults?.string(forKey: serverNameKey) ?? ""
    }

    /// The button labels in the app's own language (the widget cannot
    /// read the in-app language choice), and its direction.
    public static var connectLabel: String {
        return AppGroup.defaults?.string(forKey: connectLabelKey) ?? "Connect"
    }

    public static var disconnectLabel: String {
        return AppGroup.defaults?.string(forKey: disconnectLabelKey) ?? "Disconnect"
    }

    public static var rtl: Bool {
        return AppGroup.defaults?.bool(forKey: rtlKey) ?? false
    }

    public static func writeLabels(connect: String, disconnect: String, rtl: Bool) {
        let d = AppGroup.defaults
        guard d?.string(forKey: connectLabelKey) != connect
                || d?.string(forKey: disconnectLabelKey) != disconnect
                || d?.bool(forKey: rtlKey) != rtl else { return }
        d?.set(connect, forKey: connectLabelKey)
        d?.set(disconnect, forKey: disconnectLabelKey)
        d?.set(rtl, forKey: rtlKey)
        reload()
    }

    /// The app: status from NEVPNStatus and the server name (the
    /// connected server, else the active one, else the first).
    public static func write(status: String, serverName: String) {
        let d = AppGroup.defaults
        let changed = d?.string(forKey: statusKey) != status || d?.string(forKey: serverNameKey) != serverName
        d?.set(status, forKey: statusKey)
        d?.set(serverName, forKey: serverNameKey)
        if changed { reload() }
    }

    /// The extension: the tunnel came up (on serverName when failover
    /// switched it) or went down.
    /// (1.0.5, F1) Also writes the display status: a fresh core
    /// session is never authenticated yet, so a start is
    /// "authenticating" (rule 4's initial state) — never "protected"
    /// and never a stale value from the previous session. The app
    /// overwrites it with the true polled state within ~1s when it
    /// runs; while suspended, "authenticating" stands until then,
    /// which is honest for a just-started tunnel.
    public static func tunnelDidChange(connected: Bool, serverName: String? = nil) {
        AppGroup.defaults?.set(connected ? "connected" : "disconnected", forKey: statusKey)
        AppGroup.defaults?.set(connected ? "authenticating" : "disconnected", forKey: displayStatusKey)
        if let name = serverName, !name.isEmpty {
            AppGroup.defaults?.set(name, forKey: serverNameKey)
        }
        reload()
    }

    public static func reload() {
        #if canImport(WidgetKit)
        if #available(iOS 14.0, *) {
            WidgetCenter.shared.reloadTimelines(ofKind: kind)
        }
        #endif
    }
}
