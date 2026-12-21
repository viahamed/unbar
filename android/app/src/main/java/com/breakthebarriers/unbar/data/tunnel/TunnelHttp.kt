package com.breakthebarriers.unbar.data.tunnel

/**
 * (1.0.5, privacy) The app's own HTTPS fetches — the update check and the
 * subscription refresh — go through the tunnel while it is connected.
 *
 * The app excludes itself from its own VPN (the tunnel's DNS queries must
 * not loop into the TUN), so before 1.0.5 these requests left the phone
 * directly on the local network even while "protected", showing the
 * network that this phone uses Unbar and which subscription URL it reads.
 *
 * While connected there is no direct fallback: a failed tunnel fetch is
 * reported as a network failure, never silently retried outside the
 * tunnel. While disconnected the caller fetches directly (there is no
 * tunnel to use, and a subscription must be readable before connecting).
 *
 * (1.0.5, S3-temp) The same no-direct rule also covers CONNECTING and
 * kill-switch HOLDING: in both states [route] is null (no tunnel to
 * use yet / any more), so without a second signal the callers would
 * fall back to a direct fetch — exactly the leak this object exists
 * to prevent. [suppressDirect] is that signal, set by TunnelManager
 * in markConnecting / markKillSwitchHolding and cleared in
 * markConnected / markDisconnected / markError. While it is set,
 * fetch() reports a network error instead of returning null, so the
 * callers surface a failure instead of silently succeeding direct.
 * It is deliberately NOT cleared in markDisconnecting: that state is
 * transient and markDisconnected follows it at once and clears it.
 */
object TunnelHttp {
    /** Set by TunnelManager while the tunnel is CONNECTED, null otherwise. */
    @Volatile
    var route: CoreTunnelBridge? = null

    /**
     * Set by TunnelManager while the tunnel is CONNECTING or the kill
     * switch is HOLDING. While true, [fetch] never returns null (the
     * "fetch directly" signal) — see the class doc. False in every
     * other state, so a fully DISCONNECTED or ERROR tunnel still
     * bootstraps directly.
     */
    @Volatile
    var suppressDirect: Boolean = false

    sealed interface Result {
        data class Ok(val body: String) : Result
        /** The core's error, split at its prefix ("status", "scheme", "toolarge", "network"). */
        data class Err(val kind: String, val detail: String) : Result
    }

    /**
     * Null when not connected AND direct fallback is allowed: fetch
     * directly. A [Result.Err] with kind "network" while connecting
     * or kill-switch holding: the direct fallback is suppressed, so
     * the caller reports a network failure instead of going direct.
     */
    fun fetch(url: String, accept: String, maxBytes: Long): Result? {
        val bridge = route
        if (bridge == null) {
            // (1.0.5, S3-temp) No tunnel, but the tunnel is being
            // established or the kill switch is holding: never fall
            // back to direct here. The callers treat this Err like
            // any other tunnel-fetch failure (NETWORK).
            if (suppressDirect) return Result.Err(
                "network",
                "Direct fetch suppressed while connecting or kill-switch holding"
            )
            return null
        }
        return try {
            Result.Ok(bridge.fetchHttps(url, accept, maxBytes))
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val i = msg.indexOf(':')
            if (i > 0) Result.Err(msg.substring(0, i), msg.substring(i + 1)) else Result.Err("network", msg)
        }
    }
}
