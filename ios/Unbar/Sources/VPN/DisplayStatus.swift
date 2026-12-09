// DisplayStatus.swift — (1.0.5, F1) the DISPLAY state of the
// connection: what the home status card pill, the Live Activity and
// the widget all show, from ONE source (StatsStore.displayStatus).
// This is display only: VPNState is NOT widened and no connection
// logic changes. Computed from VPNState + StatsSnapshot.serverSilentMs
// / serverEverAuth + the kill-switch hold (snapshot state "blocked")
// + the connection mode. Mirrors Android's model/DisplayStatus.kt
// (same rules, same confirmed values).
//
// Rules (priority top to bottom; confirmed 2026-12-09):
//   1. disconnected / invalid / disconnecting -> disconnected (grey).
//   2. kill-switch hold (blocked) -> reconnecting (orange) + the
//      kill-switch strip.
//   3. connecting / reasserting -> connecting (grey).
//   4. connected, never authenticated, silent < 30s -> authenticating (grey).
//   5. connected, never authenticated, silent >= 30s -> blocked (orange).
//   6. connected, authenticated, silent >= 15s -> notAnswering (orange),
//      immediate entry, no debounce.
//   7. connected, authenticated, silent < 15s -> protected (VPN, blue)
//      or proxyReady (Proxy, orange). Leaving notAnswering needs
//      2 consecutive stats ticks with silentMs < 10s (hysteresis:
//      enter at 15s, exit below 10s).
//   8. Problem states (5, 6, hold) apply in BOTH VPN and Proxy modes;
//      proxyReady only when the tunnel is healthy.
// Failover still fires at 45s; the 15s pill warns 30s before it acts.
// (The iOS stats poll ticks every 1s, Android's every 1.5s, so the
// 2-tick exit is ~2s here instead of ~3s — same rule, faster tick.)

import Foundation
import SwiftUI

public enum DisplayStatus: String {
    case disconnected
    case connecting
    case authenticating
    case protected
    case notAnswering
    case reconnecting
    case blocked
    case proxyReady

    /// Localizable.strings key for the pill label.
    public var labelKey: String {
        switch self {
        case .disconnected: return "status.pill.disconnected"
        case .connecting: return "status.pill.connecting"
        case .authenticating: return "status.pill.authenticating"
        case .protected: return "status.pill.protected"
        case .notAnswering: return "status.pill.not_answering"
        case .reconnecting: return "status.pill.reconnecting"
        case .blocked: return "status.pill.blocked"
        case .proxyReady: return "status.pill.proxy_ready"
        }
    }

    public enum Tone {
        case grey
        case blue
        case orange
    }

    /// The three pill tones. Only brand blue/orange + greys, never red/green.
    public var tone: Tone {
        switch self {
        case .disconnected, .connecting, .authenticating: return .grey
        case .protected: return .blue
        case .notAnswering, .reconnecting, .blocked, .proxyReady: return .orange
        }
    }

    /// True for the problem states the Live Activity must surface
    /// instead of the live speeds (speeds mean nothing while the
    /// server is not answering) — rules 5, 6 and the kill-switch hold.
    public var isProblem: Bool {
        self == .notAnswering || self == .blocked || self == .reconnecting
    }

    /// Pill colours. Light values are the spec's exact hex; dark values
    /// mirror Android's dark theme tokens.
    ///   Protected  light bg #E2ECF9 / text #1A5BAA; dark bg #1E3352 / text #6E9FDB.
    ///   Grey       light bg #E9F0F8 / text #5B6B82; dark bg #202B3A / text #8FA0B6.
    ///   Attention  light bg #FFEEDF / text #F7853A; dark bg #3B2716 / text #F7954A.
    public func pillColors(isDark: Bool) -> (bg: Color, text: Color) {
        switch tone {
        case .blue:
            return isDark
                ? (Color(red: 0x1E / 255, green: 0x33 / 255, blue: 0x52 / 255),
                   Color(red: 0x6E / 255, green: 0x9F / 255, blue: 0xDB / 255))
                : (Color(red: 0xE2 / 255, green: 0xEC / 255, blue: 0xF9 / 255),
                   Color(red: 0x1A / 255, green: 0x5B / 255, blue: 0xAA / 255))
        case .orange:
            return isDark
                ? (Color(red: 0x3B / 255, green: 0x27 / 255, blue: 0x16 / 255),
                   Color(red: 0xF7 / 255, green: 0x95 / 255, blue: 0x4A / 255))
                : (Color(red: 0xFF / 255, green: 0xEE / 255, blue: 0xDF / 255),
                   Color(red: 0xF7 / 255, green: 0x85 / 255, blue: 0x3A / 255))
        case .grey:
            return isDark
                ? (Color(red: 0x20 / 255, green: 0x2B / 255, blue: 0x3A / 255),
                   Color(red: 0x8F / 255, green: 0xA0 / 255, blue: 0xB6 / 255))
                : (Color(red: 0xE9 / 255, green: 0xF0 / 255, blue: 0xF8 / 255),
                   Color(red: 0x5B / 255, green: 0x6B / 255, blue: 0x82 / 255))
        }
    }
}

/// The state machine behind DisplayStatus. One instance lives in
/// StatsStore and is the single source for every surface.
/// Hysteresis lives here: entering notAnswering is immediate, but
/// leaving it needs 2 consecutive stats ticks with serverSilentMs
/// below 10_000. Only stats-tick calls count toward those 2 ticks
/// (isStatsTick = true); VPN-state changes recompute the raw state
/// but never advance the exit counter.
public final class DisplayStatusTracker {

    // (F1, confirmed values): silence >= 15s after auth -> the
    // server is not answering; never authenticated for >= 30s ->
    // traffic is blocked; exit notAnswering below 10s.
    public static let notAnsweringMs: Int64 = 15_000
    public static let blockedMs: Int64 = 30_000
    public static let notAnsweringExitMs: Int64 = 10_000
    public static let notAnsweringExitTicks = 2

    public private(set) var current: DisplayStatus = .disconnected

    // Consecutive stats ticks with silentMs < notAnsweringExitMs
    // while current == .notAnswering. 0 otherwise.
    private var goodTicks = 0

    public init() {}

    @discardableResult
    public func update(
        vpnState: VPNState,
        blocked: Bool,
        serverSilentMs: Int64,
        serverEverAuth: Bool,
        mode: ConnectionMode,
        isStatsTick: Bool = false
    ) -> DisplayStatus {
        let raw = computeRaw(vpnState: vpnState, blocked: blocked,
                             serverSilentMs: serverSilentMs,
                             serverEverAuth: serverEverAuth, mode: mode)
        let next: DisplayStatus
        if current == .notAnswering {
            // Leaving notAnswering: only on 2 consecutive good
            // stats ticks. Any other raw state (or a silentMs back
            // above the exit line) resets the counter and stays.
            // A raw notAnswering while already there is a no-op.
            if raw == .notAnswering {
                goodTicks = 0
                next = .notAnswering
            } else if raw == .protected || raw == .proxyReady {
                if isStatsTick && serverSilentMs < Self.notAnsweringExitMs {
                    goodTicks += 1
                } else {
                    goodTicks = 0
                }
                if goodTicks >= Self.notAnsweringExitTicks {
                    goodTicks = 0
                    next = raw
                } else {
                    next = .notAnswering
                }
            } else {
                // A state change out of the connected/healthy path
                // (disconnect, error, hold, authenticating) leaves
                // notAnswering at once — no debounce on the way out
                // to a different state.
                goodTicks = 0
                next = raw
            }
        } else {
            goodTicks = 0
            next = raw
        }
        current = next
        return next
    }

    // The hysteresis-free rules 1-7, in priority order.
    private func computeRaw(
        vpnState: VPNState,
        blocked: Bool,
        serverSilentMs: Int64,
        serverEverAuth: Bool,
        mode: ConnectionMode
    ) -> DisplayStatus {
        // Rule 1: torn down, failed, or tearing down.
        switch vpnState {
        case .disconnected, .invalid, .disconnecting:
            return .disconnected
        case .connected, .connecting, .reasserting:
            break
        }
        // Rule 2: kill-switch hold (the system state stays
        // .connected while the extension blocks traffic, so this
        // must outrank rule 3).
        if blocked { return .reconnecting }
        // Rule 3: still establishing the tunnel.
        if vpnState == .connecting || vpnState == .reasserting {
            return .connecting
        }
        // Rules 4-7: connected.
        if !serverEverAuth {
            return serverSilentMs >= Self.blockedMs ? .blocked : .authenticating
        }
        if serverSilentMs >= Self.notAnsweringMs {
            return .notAnswering
        }
        return mode == .socks ? .proxyReady : .protected
    }
}
