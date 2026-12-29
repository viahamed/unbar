package com.breakthebarriers.unbar.model

import com.breakthebarriers.unbar.R

// The DISPLAY state of the connection — what the home
// status card pill, the notification, the widget and the Quick
// Settings tile all show, from ONE source (TunnelManager.displayStatus).
// This is display only: TunnelStatus is NOT widened and no connection
// logic changes. Computed from TunnelStatus + TunnelStats.serverSilentMs
// / serverEverAuth + killSwitchHolding + the connection mode.

// Rules (priority top to bottom; confirmed ):
// 1. DISCONNECTED / ERROR / DISCONNECTING -> DISCONNECTED (grey).
// 2. killSwitchHolding -> RECONNECTING (orange) + the kill-switch strip.
// 3. CONNECTING -> CONNECTING (grey).
// 4. CONNECTED, never authenticated, silent < 30s -> AUTHENTICATING (grey).
// 5. CONNECTED, never authenticated, silent >= 30s -> BLOCKED (orange).
// 6. CONNECTED, authenticated, silent >= 15s -> NOT_ANSWERING (orange),
// immediate entry, no debounce.
// 7. CONNECTED, authenticated, silent < 15s, but Psiphon enabled
// and not yet connected -> CONNECTING, or BLOCKED once it has
// been pending >= 30s (the rule-5 timeout): traffic is held
// fail-closed until Psiphon connects, so the pill must never
// read Protected/Proxy-ready in that stretch.
// 8. CONNECTED, authenticated, silent < 15s -> PROTECTED (VPN, blue)
// or PROXY_READY (Proxy, orange). Leaving NOT_ANSWERING needs
// 2 consecutive stats ticks with silentMs < 10s (hysteresis:
// enter at 15s, exit below 10s).
// 9. Problem states (5, 6, 7-blocked, hold) apply in BOTH VPN and
// Proxy modes;
// PROXY_READY only when the tunnel is healthy.
// Failover still fires at 45s (core/failover.go silentLimitMs); the
// 15s pill warns 30s before it acts.
enum class DisplayStatus {
    DISCONNECTED,
    CONNECTING,
    AUTHENTICATING,
    PROTECTED,
    NOT_ANSWERING,
    RECONNECTING,
    BLOCKED,
    PROXY_READY
}

// The three pill tones. Only brand blue/orange + greys, never red/green.
enum class DisplayStatusTone {
    GREY,
    BLUE,
    ORANGE
}

val DisplayStatus.tone: DisplayStatusTone
    get() = when (this) {
        DisplayStatus.DISCONNECTED,
        DisplayStatus.CONNECTING,
        DisplayStatus.AUTHENTICATING -> DisplayStatusTone.GREY
        DisplayStatus.PROTECTED -> DisplayStatusTone.BLUE
        DisplayStatus.NOT_ANSWERING,
        DisplayStatus.RECONNECTING,
        DisplayStatus.BLOCKED,
        DisplayStatus.PROXY_READY -> DisplayStatusTone.ORANGE
    }

// True for the problem states the notification must surface instead
// of the live speeds (speeds mean nothing while the server is not
// answering) — rules 5, 6 and the kill-switch hold.
val DisplayStatus.isProblem: Boolean
    get() = this == DisplayStatus.NOT_ANSWERING ||
        this == DisplayStatus.BLOCKED ||
        this == DisplayStatus.RECONNECTING

fun DisplayStatus.stringRes(): Int = when (this) {
    DisplayStatus.DISCONNECTED -> R.string.status_pill_disconnected
    DisplayStatus.CONNECTING -> R.string.status_pill_connecting
    DisplayStatus.AUTHENTICATING -> R.string.status_pill_authenticating
    DisplayStatus.PROTECTED -> R.string.status_pill_protected
    DisplayStatus.NOT_ANSWERING -> R.string.status_pill_not_answering
    DisplayStatus.RECONNECTING -> R.string.status_pill_reconnecting
    DisplayStatus.BLOCKED -> R.string.status_pill_blocked
    DisplayStatus.PROXY_READY -> R.string.status_pill_proxy_ready
}

// The state machine behind DisplayStatus. One instance
// lives in TunnelManager and is the single source for every surface.
// Hysteresis lives here: entering NOT_ANSWERING is immediate, but
// leaving it needs 2 consecutive stats ticks with serverSilentMs
// below 10_000. Only stats-tick calls count toward those 2 ticks
// (isStatsTick = true); mark* transitions recompute the raw state
// but never advance the exit counter, so a reconnect cannot fake a
// good tick with stale stats.
class DisplayStatusTracker {

    companion object {
 // (F1, confirmed values): silence >= 15s after auth -> the
 // server is not answering; never authenticated for >= 30s ->
 // traffic is blocked; exit NOT_ANSWERING below 10s.
        const val NOT_ANSWERING_MS = 15_000L
        const val BLOCKED_MS = 30_000L
        const val NOT_ANSWERING_EXIT_MS = 10_000L
        const val NOT_ANSWERING_EXIT_TICKS = 2
    }

 // Written by update() (stats loop, mark* transitions
 // on service/UI threads) and read from any thread: volatile
 // for the read, and update() is synchronized so the
 // hysteresis counter and current move atomically — two
 // racing ticks could otherwise both count as the second
 // good tick, or lose a transition.
    @Volatile
    var current: DisplayStatus = DisplayStatus.DISCONNECTED
        private set

 // Consecutive stats ticks with silentMs < NOT_ANSWERING_EXIT_MS
 // while current == NOT_ANSWERING. 0 otherwise.
    private var goodTicks = 0

    @Synchronized
    fun update(
        status: TunnelStatus,
        stats: TunnelStats,
        killSwitchHolding: Boolean,
        mode: ConnectionMode,
        isStatsTick: Boolean = false
    ): DisplayStatus {
        val raw = computeRaw(status, stats, killSwitchHolding, mode)
        val next = if (current == DisplayStatus.NOT_ANSWERING) {
 // Leaving NOT_ANSWERING: only on 2 consecutive good
 // stats ticks. Any other raw state (or a silentMs back
 // above the exit line) resets the counter and stays.
 // A raw NOT_ANSWERING while already there is a no-op.
            if (raw == DisplayStatus.NOT_ANSWERING) {
                goodTicks = 0
                DisplayStatus.NOT_ANSWERING
            } else if (raw == DisplayStatus.PROTECTED || raw == DisplayStatus.PROXY_READY ||
                // Server answering again but Psiphon still pending
                // (raw CONNECTING/BLOCKED from rule 7): same exit
                // hysteresis, so the pill cannot flap between
                // NOT_ANSWERING and the Psiphon state.
                (stats.psiphonEnabled && !stats.psiphonConnected &&
                    (raw == DisplayStatus.CONNECTING || raw == DisplayStatus.BLOCKED))
            ) {
                if (isStatsTick && stats.serverSilentMs < NOT_ANSWERING_EXIT_MS) {
                    goodTicks++
                } else {
                    goodTicks = 0
                }
                if (goodTicks >= NOT_ANSWERING_EXIT_TICKS) {
                    goodTicks = 0
                    raw
                } else {
                    DisplayStatus.NOT_ANSWERING
                }
            } else {
 // A state change out of the connected/healthy path
 // (disconnect, error, hold, authenticating) leaves
 // NOT_ANSWERING at once — no debounce on the way out
 // to a different state.
                goodTicks = 0
                raw
            }
        } else {
            goodTicks = 0
            raw
        }
        current = next
        return next
    }

 // The hysteresis-free rules 1-7, in priority order.
    private fun computeRaw(
        status: TunnelStatus,
        stats: TunnelStats,
        killSwitchHolding: Boolean,
        mode: ConnectionMode
    ): DisplayStatus {
 // Rule 1: torn down, failed, or tearing down.
        if (status == TunnelStatus.DISCONNECTED ||
            status == TunnelStatus.ERROR ||
            status == TunnelStatus.DISCONNECTING
        ) {
            return DisplayStatus.DISCONNECTED
        }
 // Rule 2: kill-switch hold (status is CONNECTING here —
 // markKillSwitchHolding keeps it so, so this must outrank
 // rule 3).
        if (killSwitchHolding) return DisplayStatus.RECONNECTING
 // Rule 3: still establishing the tunnel.
        if (status == TunnelStatus.CONNECTING) return DisplayStatus.CONNECTING
 // Rules 4-7: CONNECTED.
        if (!stats.serverEverAuth) {
            return if (stats.serverSilentMs >= BLOCKED_MS) {
                DisplayStatus.BLOCKED
            } else {
                DisplayStatus.AUTHENTICATING
            }
        }
        if (stats.serverSilentMs >= NOT_ANSWERING_MS) {
            return DisplayStatus.NOT_ANSWERING
        }
 // Rule 7: Psiphon on but not connected yet — app traffic
 // is held fail-closed, so this outranks Protected/Proxy-ready.
 // Connecting first, Blocked after the same 30s the
 // never-authenticated rule uses.
        if (stats.psiphonEnabled && !stats.psiphonConnected) {
            return if (stats.psiphonPendingMs >= BLOCKED_MS) {
                DisplayStatus.BLOCKED
            } else {
                DisplayStatus.CONNECTING
            }
        }
        return if (mode == ConnectionMode.SOCKS) {
            DisplayStatus.PROXY_READY
        } else {
            DisplayStatus.PROTECTED
        }
    }
}
