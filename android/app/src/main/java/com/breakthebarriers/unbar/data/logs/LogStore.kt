package com.breakthebarriers.unbar.data.logs

import com.breakthebarriers.unbar.model.LogEntry
import com.breakthebarriers.unbar.model.LogLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Thread-safe, size-capped ring buffer for diagnostic logs.
 * Bounded to [MAX_ENTRIES] so memory and storage remain minimal.
 */
class LogStore {
    companion object {
        const val MAX_ENTRIES = 1000 // 1000 lines (an older build had 2000, earlier 500)
    }

    private val lock = Any()
    private val idGen = AtomicLong(1L)
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

 // Publishing copies the whole ring (up to MAX_ENTRIES) into the
 // StateFlow, so append() publishes only while someone collects
 // [logs] (the Logs screen, lifecycle-aware). When a collector
 // subscribes, a fresh snapshot is published so it never sees a
 // stale list. The watcher takes [lock], so an append that skipped
 // publishing just before the subscription is still included.
    private val watcherScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        watcherScope.launch {
            _logs.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collect { active ->
                    if (active) synchronized(lock) { _logs.value = buffer.toList() }
                }
        }
    }

 // Diagnostic logging switch (Settings > System & Diagnostics). When
 // off, INFO/WARN entries are not recorded at all, so the log buffer
 // (and the work that fills it) costs no battery or resources.
 // ERROR entries are always kept — they are rare and needed to see
 // that something failed at all.
 // off by default, matching the stored setting's
 // default (false) — the app applies the saved value on start
 // (UnbarApplication) and on every toggle, so a fresh install
 // never records diagnostic logs before the first settings read.
    @Volatile
    var enabled: Boolean = false

    fun info(tag: String, message: String) = append(LogLevel.INFO, tag, message)
    fun warn(tag: String, message: String) = append(LogLevel.WARN, tag, message)
    fun error(tag: String, message: String) = append(LogLevel.ERROR, tag, message)

    private fun append(level: LogLevel, tag: String, message: String) {
        if (!enabled && level != LogLevel.ERROR) return
        val entry = LogEntry(
            id = idGen.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message.take(4096) // was 1024: cut the per-tick Telegram stream records
        )
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            if (_logs.subscriptionCount.value > 0) {
                _logs.value = buffer.toList()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _logs.value = emptyList()
        }
    }

 // (1.1.0) Export is what Share and Copy hand out for a bug
 // report, so it is scrubbed here, in one place: subscription
 // and config links, URL paths/queries (the secret part of a
 // subscription link), credentials, e-mail addresses and long
 // base64 keys never leave the phone. Hosts, zones, resolver
 // and server IPs stay: they are what makes the log useful.
    fun formatForExport(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val snapshot = synchronized(lock) { buffer.toList() }
        return snapshot.joinToString("\n") { entry ->
            val ts = formatter.format(Date(entry.timestampMs))
            "[$ts] [${entry.level.name}] [${entry.tag}] ${LogScrub.scrubForExport(entry.message)}"
        }
    }
}

/**
 * Export scrubbing, shared by log Share/Copy and crash
 * reports: subscription and config links, Telegram proxy
 * links, URL paths/queries (the secret part of a subscription
 * link), credentials, Authorization headers, e-mail addresses
 * and long base64/base64url keys (incl. JWTs) never leave the
 * phone. Hosts, zones, resolver and server IPs stay: they are
 * what makes a report useful.
 */
internal object LogScrub {
    private val configLink = Regex("""(?i)\bunbar://\S+""")
    // Telegram proxy links carry the share password in
    // the query (tg://socks?server=…&pass=…).
    private val telegramLink = Regex("""(?i)\btg://\S+""")
    private val proxyUrl = Regex("""(?i)\b(socks5|socks)://\S+""")
    // Host may be a bracketed IPv6 literal (colons inside);
    // the suffix is path, query OR fragment — a query/fragment
    // with no path (https://host?token=…) is just as secret
    // as a subscription path and must not survive.
    private val url = Regex(
        """(?i)\b(https?)://([^/\s?#@]+@)?(\[[^\]\s]+\]|[^/\s?#:@]+)(:\d+)?([/?#]\S*)?"""
    )
    // Authorization / Proxy-Authorization headers: the
    // scheme (Basic/Bearer/…) plus its credential, or a bare
    // credential. The label stays so the line still reads.
    // The ':' is optional when a scheme follows
    // ("Authorization Bearer abc"), so a label-less header dump
    // does not leak the token; a bare "Authorization failed"
    // (no ':' and no scheme) is left alone.
    private val authorization = Regex(
        """(?i)\b((?:proxy-)?authorization)(?:\s*[:=]\s*(?:(?:basic|bearer|digest|token)\s+)?\S+|\s+(?:basic|bearer|digest|token)\s+\S+)"""
    )
    // A bearer token with no header name in front.
    private val bearer = Regex("""(?i)\b(bearer)\s+[A-Za-z0-9._~+/=-]{8,}""")
    // Key and value may be quoted (JSON / quoted logs:
    // {"password":"x"}, 'pass': 'x'); a quoted value is taken
    // whole, an unquoted one up to whitespace, ',' or '}'.
    private val credential = Regex(
        """(?i)["']?\b(password|passwd|pass|token|secret|api[-_]?key|public[-_]?key|key)\b["']?\s*[:=]\s*(?:"[^"]*"|'[^']*'|[^\s,}]+)"""
    )
    // Any other scheme:// link (vless, vmess, trojan, ss, hy2,
    // wireguard, …): the whole link is the credential. http(s)
    // keeps its host (url above) and already-redacted links are
    // left as they are.
    private val anyLink = Regex("""(?i)\b(?!https?://)([a-z][a-z0-9+.-]{1,15})://(?!\[redacted\])\S+""")
    // A subscription path without its scheme (sub.example.com/
    // secret). Domain hosts only, so CIDRs (10.0.0.0/16) and
    // file paths stay readable; never right after "://", "/",
    // "@" or a word character (already handled links, paths).
    private val schemelessPath = Regex(
        """(?i)(?<![\w/:.@-])((?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,})(:\d+)?/(?!\[redacted\])[^\s]+"""
    )
    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    // JWTs first (their segments can each be under the
    // long-token floor), then long base64 AND base64url
    // tokens (- and _ included: keys and config payloads use
    // the URL-safe alphabet, which the old pattern missed).
    private val jwt = Regex("""\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b""")
    private val longBase64 = Regex("""\b[A-Za-z0-9+/_-]{40,}={0,2}\b""")

    fun scrubForExport(message: String): String {
        var out = configLink.replace(message, "unbar://[redacted]")
        out = telegramLink.replace(out, "tg://[redacted]")
        out = proxyUrl.replace(out) { m -> "${m.groupValues[1].lowercase()}://[redacted]" }
        out = url.replace(out) { m ->
            val scheme = m.groupValues[1].lowercase()
            val host = m.groupValues[3]
            val port = m.groupValues[4]
            val suffix = m.groupValues[5]
            if (suffix.isEmpty() || suffix == "/") "$scheme://$host$port"
            else "$scheme://$host$port/[redacted]"
        }
        out = anyLink.replace(out) { m -> "${m.groupValues[1].lowercase()}://[redacted]" }
        out = schemelessPath.replace(out) { m -> "${m.groupValues[1]}${m.groupValues[2]}/[redacted]" }
        out = authorization.replace(out) { m -> "${m.groupValues[1]}: [redacted]" }
        out = bearer.replace(out) { m -> "${m.groupValues[1]} [redacted]" }
        out = credential.replace(out) { m -> "${m.groupValues[1]}=[redacted]" }
        out = email.replace(out, "[redacted]")
        out = jwt.replace(out, "[redacted]")
        out = longBase64.replace(out, "[redacted]")
        return out
    }
}
