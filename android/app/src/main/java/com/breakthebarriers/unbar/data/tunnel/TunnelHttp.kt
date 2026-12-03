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
 */
object TunnelHttp {
    /** Set by TunnelManager while the tunnel is CONNECTED, null otherwise. */
    @Volatile
    var route: CoreTunnelBridge? = null

    sealed interface Result {
        data class Ok(val body: String) : Result
        /** The core's error, split at its prefix ("status", "scheme", "toolarge", "network"). */
        data class Err(val kind: String, val detail: String) : Result
    }

    /** Null when not connected: fetch directly. */
    fun fetch(url: String, accept: String, maxBytes: Long): Result? {
        val bridge = route ?: return null
        return try {
            Result.Ok(bridge.fetchHttps(url, accept, maxBytes))
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val i = msg.indexOf(':')
            if (i > 0) Result.Err(msg.substring(0, i), msg.substring(i + 1)) else Result.Err("network", msg)
        }
    }
}
