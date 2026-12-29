package com.breakthebarriers.unbar.model

// The Psiphon status line in Settings. CONNECTING covers the
// backoff between attempts too (running = false there), matching
// the Home spinner, which spins the whole pending stretch; a
// stretch that has already failed an attempt reads RETRYING, and
// a long one FAILED (the supervisor keeps retrying either way,
// so both lines say so). Pure, for the unit test.
// UNAVAILABLE: the core says the chosen country has no reachable
// server right now (lastErr no_candidates: none usable under
// Psiphon's current rules; unreachable: usable ones never
// answered after the list refresh). The supervisor keeps trying
// in the same country, fail-closed; the line says the user can
// pick another one (never switched for them).
enum class PsiphonStatusKind { CONNECTED, CONNECTING, RETRYING, UNAVAILABLE, FAILED, STOPPED }

internal fun psiphonErrUnavailable(lastErr: String): Boolean =
    lastErr == "no_candidates" || lastErr == "unreachable"

fun psiphonStatusKind(
    tunnelConnected: Boolean,
    connected: Boolean,
    running: Boolean,
    lastErr: String,
    pendingMs: Long,
    pendingAttempts: Int
): PsiphonStatusKind = when {
    !tunnelConnected -> PsiphonStatusKind.STOPPED
    connected -> PsiphonStatusKind.CONNECTED
    psiphonErrUnavailable(lastErr) -> PsiphonStatusKind.UNAVAILABLE
    pendingAttempts >= 5 || pendingMs >= 180_000L -> PsiphonStatusKind.FAILED
    pendingAttempts >= 2 || pendingMs >= 30_000L ||
        (!running && lastErr.isNotEmpty()) -> PsiphonStatusKind.RETRYING
    else -> PsiphonStatusKind.CONNECTING
}

