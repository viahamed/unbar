package com.breakthebarriers.unbar.data.datastore

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.net.Inet6Address
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val Context.resolverHealthDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "resolver_health",
    // (1.0.7) A damaged file (power loss mid-write) threw
    // CorruptionException on every read and closed the app at launch;
    // start from defaults instead.
    corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler {
        androidx.datastore.preferences.core.emptyPreferences()
    }
)

/**
 * One remembered healthy resolver (1.0.16, item 4, Model A): an
 * address ("IP:53") that the tunnel core reported as a Soar-verified
 * path, with the Soar handshake RTT and the time it was verified.
 * Only Soar-verified resolvers are ever stored — a plain-DNS
 * "responding" resolver never enters this list.
 */
data class RememberedResolver(
    val addr: String,
    val rttMs: Int,
    val checkedAtMs: Long,
    // (1.0.3): which transports verified this resolver — "udp",
    // "tcp" or "udp+tcp". "" = unknown (entries saved before
    // 1.0.3, or an older core); the UI then shows no tag.
    val transport: String = "",
    // (1.0.5-beta13): share of the resolver's queries lost over
    // the recent window when last verified; null = UNKNOWN (no
    // loss data yet: entries saved before 1.0.5-beta13, a verdict
    // without enough outcomes, or an older core). A measured clean
    // path stores 0.0. Used only for quality ranking
    // (qualityScoreMs — null ranks by raw RTT, exactly as
    // before), never for display.
    val loss: Double? = null
)

/**
 * (1.0.3) Per-network identity for the resolver memory. A resolver
 * that works on one carrier is often dead on another (and on home
 * Wi-Fi), so the pool is remembered per network:
 *
 *  - cellular: "cell:<hash>" of the MCC-MNC from
 *    TelephonyManager.networkOperator (no permission needed; the
 *    default data SIM on API 24+).
 *  - Wi-Fi / Ethernet / other: "wifi:<hash>" / "net:<hash>" of the
 *    default-route gateway(s), the IPv6 /64 prefix(es) and the DNS
 *    search domains from LinkProperties. The SSID/BSSID are NEVER
 *    read (they need the location permission).
 *
 *  (1.0.5, privacy) <hash> is HMAC-SHA256 (first 16 hex chars) under a
 *  random 256-bit key made once per install and kept only in this
 *  app's private storage (never backed up). Before 1.0.5 the cellular
 *  key was the raw carrier code and the Wi-Fi key a plain SHA-256,
 *  which a dictionary of common gateways (192.168.1.1, ...) reverses
 *  at once; with the per-install key neither can be reversed or
 *  matched across devices. Nothing raw is stored.
 *  - nothing usable (no gateway, no prefix, no operator): null ->
 *    the caller uses the global pool.
 *
 * A changed IPv6 prefix simply looks like a new network: its pool
 * starts empty and the global pool is used until it fills.
 */
object NetworkIdentity {

    /** The key for [network], or null when no stable id is available. */
    fun keyFor(context: Context, network: Network?): String? {
        if (network == null) return null
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return null
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            return cellularOperator(context)?.let { cellKeyFor(context, it) }
        }
        val prefix = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) "wifi" else "net"
        val lp = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: return null
        val parts = sortedSetOf<String>()
        runCatching {
            lp.routes.forEach { r ->
                val gw = r.gateway
                if (r.isDefaultRoute && gw != null && !gw.isAnyLocalAddress) {
                    parts.add("gw=" + gw.hostAddress)
                }
            }
        }
        runCatching {
            lp.linkAddresses.forEach { la ->
                val a = la.address
                if (a is Inet6Address && !a.isLinkLocalAddress && !a.isLoopbackAddress &&
                    !a.isSiteLocalAddress
                ) {
                    // The /64 network prefix only — never the host part.
                    val b = a.address.copyOf(8)
                    parts.add("p6=" + b.joinToString("") { "%02x".format(it) })
                }
            }
        }
        lp.domains?.takeIf { it.isNotBlank() }?.let { parts.add("dom=" + it.lowercase()) }
        // An IPv4-only gateway like 192.168.1.1 alone is weak but
        // still better than nothing; with no part at all -> global.
        if (parts.isEmpty()) return null
        return "$prefix:" + hmac16(context, parts.joinToString("|"))
    }

    /** (1.0.5) The key for a cellular network with operator [op] (MCC-MNC). */
    fun cellKeyFor(context: Context, op: String): String = "cell:" + hmac16(context, "cell|$op")

    /**
     * The key of the device's current non-VPN network, for callers
     * that have no Network object (app start, the Settings screen).
     */
    fun currentKey(context: Context): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { cm.activeNetwork }.getOrNull()?.let { add(it) }
            }
            @Suppress("DEPRECATION")
            runCatching { cm.allNetworks.toList() }.getOrNull()?.let { addAll(it) }
        }
        for (n in candidates) {
            val caps = runCatching { cm.getNetworkCapabilities(n) }.getOrNull() ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            return keyFor(context, n)
        }
        return null
    }

    private fun cellularOperator(context: Context): String? {
        val base = context.getSystemService(TelephonyManager::class.java) ?: return null
        val tm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val subId = SubscriptionManager.getDefaultDataSubscriptionId()
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                runCatching { base.createForSubscriptionId(subId) }.getOrDefault(base)
            } else {
                base
            }
        } else {
            base
        }
        val op = runCatching { tm.networkOperator }.getOrNull()?.trim().orEmpty()
        // MCC (3 digits) + MNC (2-3 digits).
        return op.takeIf { it.length in 5..6 && it.all { c -> c.isDigit() } }
    }

    private const val KEY_PREFS = "network_identity"
    private const val KEY_NAME = "hmac_key_v1"

    @Volatile
    private var hmacKey: ByteArray? = null

    // The per-install HMAC key: made on first use, then read back.
    // commit() (not apply()) so two processes can't each keep a
    // different key; the double-checked lock covers threads.
    private fun key(context: Context): ByteArray {
        hmacKey?.let { return it }
        synchronized(this) {
            hmacKey?.let { return it }
            val prefs = context.applicationContext.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE)
            val stored = prefs.getString(KEY_NAME, null)?.let {
                runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull()
            }?.takeIf { it.size == 32 }
            val k = stored ?: ByteArray(32).also {
                SecureRandom().nextBytes(it)
                prefs.edit().putString(KEY_NAME, Base64.encodeToString(it, Base64.NO_WRAP)).commit()
            }
            hmacKey = k
            return k
        }
    }

    private fun hmac16(context: Context, s: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key(context), "HmacSHA256"))
        val d = mac.doFinal(s.toByteArray(Charsets.UTF_8))
        return d.take(8).joinToString("") { "%02x".format(it) }
    }

    /** (1.0.5) A key in the pre-1.0.5 format: a raw carrier code. */
    internal fun isLegacyCellKey(key: String): Boolean {
        val rest = key.removePrefix("cell:")
        return key.startsWith("cell:") && rest.length in 5..6 && rest.all { it.isDigit() }
    }
}

/**
 * Persistent store for the remembered healthy resolvers (1.0.16,
 * item 4). Separate DataStore preferences file ("resolver_health"),
 * JSON in string keys — org.json is built into Android, so no new
 * dependency. Survives app restarts; entries older than 7 days are
 * stale and must be re-tested before use, so load() never returns
 * them. lastTestMs records when the list was last refreshed.
 *
 * (1.0.3) Per-network pools: besides the global pool (key
 * "healthy_resolvers_json", unchanged, still updated on every
 * save) each network ([NetworkIdentity]) has its own pool under
 * "healthy_resolvers_json@<networkKey>". load() returns the
 * current network's pool, falling back to the global pool when the
 * network's pool is empty (or the network has no stable id). At
 * most MAX_NETWORK_POOLS networks are kept; the least recently used
 * is dropped.
 */
class ResolverHealthStore(
    private val context: Context,
    /**
     * (1.0.5-beta51) Which pool this store reads and writes. "" is the
     * Built-in pool (the original key names, unchanged). Custom and
     * Import each get their own pool, keyed by the mode AND a hash of
     * the list ("custom#<sig>|"), so editing the list or importing a
     * new file starts an empty pool: a resolver kept for an old list
     * never shows up, or gets used, under a new one. Same file, same
     * per-network layout, same 7-day freshness as Built-in.
     */
    private val namespace: String = ""
) {

    companion object {
        /**
         * (1.0.5-beta51) The store for [mode]: Built-in -> the original
         * pool; Custom / Import -> that mode's pool for [userEntries]
         * (the raw list, normalized here exactly as TunnelManager and
         * Settings normalize it, so both sides land on the same key).
         * An empty list has no pool of its own: the namespace still
         * isolates it, and it simply stays empty.
         */
        fun forMode(
            context: Context,
            mode: com.breakthebarriers.unbar.model.DiscoveryMode,
            userEntries: List<String>,
            networkKey: String? = null
        ): ResolverHealthStore {
            return when (mode) {
                // Network mode: its own pool per network ("network#<key>|"),
                // never mixed with Built-in. Writing it drops the other
                // networks' Network-mode pools (dropOtherLists) — their
                // DNS only ever work on that network anyway.
                com.breakthebarriers.unbar.model.DiscoveryMode.NETWORK -> {
                    val key = networkKey
                        ?: currentNetworkKey.value
                        ?: runCatching { NetworkIdentity.currentKey(context) }.getOrNull()
                        ?: "none"
                    ResolverHealthStore(context, "network#$key|")
                }
                com.breakthebarriers.unbar.model.DiscoveryMode.BUILTIN -> ResolverHealthStore(context)
                com.breakthebarriers.unbar.model.DiscoveryMode.CUSTOM ->
                    ResolverHealthStore(context, "custom#" + listSignature(userEntries) + "|")
                com.breakthebarriers.unbar.model.DiscoveryMode.IMPORT ->
                    ResolverHealthStore(context, "import#" + listSignature(userEntries) + "|")
            }
        }

        /** (1.0.5-beta51) 16 hex chars of SHA-256 over the normalized, sorted list. */
        fun listSignature(userEntries: List<String>): String {
            val norm = normalizeResolvers(userEntries.joinToString(",")).sorted().joinToString(",")
            val d = java.security.MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
            return d.take(8).joinToString("") { "%02x".format(it) }
        }

        /** Fast-start seed (1.0.53): the top 24 healthiest (lowest
         * quality score — effective RTT, see qualityScoreMs),
         * handed to the Soar client as explicit Resolvers at
         * connect; the rest of the pool goes as Discovery
         * candidates. The store itself holds the whole pool.
         * (1.0.5-beta13): 16 -> 24, matching Discovery.Want 24. */
        const val SEED_COUNT = 24

        /**
         * (1.0.5-beta13) Quality score a resolver is ranked by:
         * the measured RTT divided by the share of queries that
         * arrive, RTT/(1-loss) — the expected time per successful
         * answer. A 10ms path losing 90% scores 100ms, below a
         * lossless 50ms path. Loss is clamped to [0, 0.95]: a
         * fully-lossy path scores 20x its RTT instead of infinity.
         * Loss 0 scores exactly the RTT, so entries without loss
         * data (older saves) rank exactly as before.
         */
        fun qualityScoreMs(rttMs: Int, loss: Double): Double {
            val l = loss.coerceIn(0.0, 0.95)
            return rttMs / (1.0 - l)
        }

        /** Entries older than this are stale and re-tested before use. */
        const val STALE_AFTER_MS = 7L * 24L * 60L * 60L * 1000L

        /** (1.0.3): how many per-network pools are kept (LRU). */
        const val MAX_NETWORK_POOLS = 8

        /**
         * (1.0.3): the current underlying network key, process-wide
         * (the VPN service and the UI share one process). Set by
         * the VPN service's NetworkCallback; null = unknown/global.
         */
        private val _currentNetworkKey = MutableStateFlow<String?>(null)
        val currentNetworkKey: StateFlow<String?> = _currentNetworkKey.asStateFlow()

        fun setCurrentNetworkKey(key: String?) {
            _currentNetworkKey.value = key
        }
    }

    // (1.0.5-beta51) Key names are prefixed with the namespace; the
    // Built-in namespace is "" so its keys are exactly the old ones.
    private inner class KeySet {
        val HEALTH_JSON = stringPreferencesKey(namespace + "healthy_resolvers_json")
        val LAST_TEST_MS = longPreferencesKey(namespace + "last_test_ms")
        val LAST_BACKGROUND_SCAN_MS = longPreferencesKey(namespace + "last_background_scan_ms")
        // (1.0.3): {"<networkKey>": lastUsedMs, ...}
        val NETWORK_INDEX = stringPreferencesKey(namespace + "network_pools_index")
        fun pool(networkKey: String) = stringPreferencesKey(namespace + "healthy_resolvers_json@$networkKey")
        // (1.0.5): set once the pools carry keyed-hash names (Built-in only).
        val NETWORK_KEYS_V2 = booleanPreferencesKey("network_keys_v2")
    }
    private val Keys = KeySet()

    /** (1.0.5-beta51) This store's pool id ("" = Built-in). */
    val id: String get() = namespace

    // (1.0.5-beta51) The mode part of a Custom/Import namespace
    // ("custom#"), or null for Built-in.
    private val modePrefix: String? = namespace.substringBefore('#', "").takeIf { it.isNotEmpty() }?.let { "$it#" }

    // (next) True for the Custom and Import pools (one pool per list).
    private val isListMode: Boolean = modePrefix == "custom#" || modePrefix == "import#"

    // (1.0.5-beta51) Drop every key of this mode that belongs to an
    // older list (another signature), so edited lists don't pile up.
    private fun dropOtherLists(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        val mp = modePrefix ?: return
        prefs.asMap().keys
            .filter { it.name.startsWith(mp) && !it.name.startsWith(namespace) }
            .forEach { prefs.remove(it) }
    }

    /**
     * (next) Custom / Import: delete the saved scan results of every
     * OTHER list of this mode now, keeping only this list's pool. Called
     * when a manual scan starts, so a new list (typed or imported) never
     * shows or reuses the previous list's resolvers. No-op for Built-in
     * and Network.
     */
    suspend fun dropOtherListsOfMode() {
        if (!isListMode) return
        context.resolverHealthDataStore.edit { dropOtherLists(it) }
    }

    /**
     * (next) Custom / Import Clear: delete every saved scan result of
     * this mode (all lists). No-op for Built-in and Network.
     */
    suspend fun clearModePools() {
        val mp = modePrefix ?: return
        if (!isListMode) return
        context.resolverHealthDataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { it.name.startsWith(mp) }
                .forEach { prefs.remove(it) }
        }
    }

    /**
     * (1.0.5, privacy) One-time move of the pre-1.0.5 per-network pools
     * to the keyed-hash names: a raw "cell:<MCC-MNC>" pool is renamed to
     * its new key (the carrier code is right there), and an old
     * "wifi:"/"net:" pool, whose plain hash can't be re-keyed, is
     * dropped — that network falls back to the global pool and refills
     * on its next connect. Safe to call on every start: it runs once.
     */
    suspend fun migrateLegacyNetworkKeys() {
        if (namespace.isNotEmpty()) return
        context.resolverHealthDataStore.edit { prefs ->
            if (prefs[Keys.NETWORK_KEYS_V2] == true) return@edit
            val index = parseIndex(prefs[Keys.NETWORK_INDEX])
            val out = mutableMapOf<String, Long>()
            for ((k, used) in index) {
                val pool = prefs[Keys.pool(k)]
                prefs.remove(Keys.pool(k))
                if (NetworkIdentity.isLegacyCellKey(k) && pool != null) {
                    val nk = NetworkIdentity.cellKeyFor(context, k.removePrefix("cell:"))
                    prefs[Keys.pool(nk)] = pool
                    out[nk] = used
                }
            }
            prefs[Keys.NETWORK_INDEX] = JSONObject().apply { out.forEach { (k, v) -> put(k, v) } }.toString()
            prefs[Keys.NETWORK_KEYS_V2] = true
        }
    }

    /**
     * (next) Upgrade step: forget every remembered resolver pool (all
     * modes, lists and networks) with its test/scan stamps, so the next
     * connect scans and vets with the new version's logic instead of
     * reusing a pool the old logic vetted (fresh for up to 7 days). The
     * user's settings (resolver lists, mode, country) live elsewhere and
     * are untouched; only this cache file is cleared, except the
     * one-time key-migration flag. Call on the store of any namespace.
     */
    suspend fun clearAllPools() {
        context.resolverHealthDataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { it.name != Keys.NETWORK_KEYS_V2.name }
                .forEach { prefs.remove(it) }
        }
    }

    /** (1.0.3): the key to use now — the service's, else computed. */
    fun networkKeyNow(): String? {
        return currentNetworkKey.value ?: runCatching {
            NetworkIdentity.currentKey(context)
        }.getOrNull()
    }

    /**
     * The effective remembered list (the current network's pool,
     * else the global pool), fresh entries only, lowest quality
     * score first.
     */
    val entriesFlow: Flow<List<RememberedResolver>> =
        combine(context.resolverHealthDataStore.data, currentNetworkKey) { prefs, key ->
            effective(prefs, key ?: runCatching { NetworkIdentity.currentKey(context) }.getOrNull())
        }

    /** The effective remembered list, fresh entries only, lowest quality score first. */
    suspend fun load(): List<RememberedResolver> {
        val prefs = context.resolverHealthDataStore.data.first()
        return effective(prefs, networkKeyNow())
    }

    /** (1.0.3): the global pool only, fresh entries, lowest quality score first. */
    suspend fun loadGlobal(): List<RememberedResolver> {
        val prefs = context.resolverHealthDataStore.data.first()
        return fresh(parse(prefs[Keys.HEALTH_JSON]))
    }

    /** (1.0.3): one network's own pool (no fallback). */
    suspend fun loadNetwork(networkKey: String): List<RememberedResolver> {
        val prefs = context.resolverHealthDataStore.data.first()
        return fresh(parse(prefs[Keys.pool(networkKey)]))
    }

    private fun effective(prefs: Preferences, key: String?): List<RememberedResolver> {
        if (key != null) {
            val own = fresh(parse(prefs[Keys.pool(key)]))
            if (own.isNotEmpty()) return own
        }
        return fresh(parse(prefs[Keys.HEALTH_JSON]))
    }

    private fun fresh(list: List<RememberedResolver>): List<RememberedResolver> {
        val nowMs = System.currentTimeMillis()
        return list.filter { isFresh(it, nowMs) }.sortedBy { qualityScoreMs(it.rttMs, it.loss ?: 0.0) }
    }

    /** When the remembered list was last refreshed (0 = never). */
    suspend fun lastTestMs(): Long {
        return context.resolverHealthDataStore.data.first()[Keys.LAST_TEST_MS] ?: 0L
    }

    /** When the last silent background re-scan started (0 = never). */
    suspend fun lastBackgroundScanMs(): Long {
        return context.resolverHealthDataStore.data.first()[Keys.LAST_BACKGROUND_SCAN_MS] ?: 0L
    }

    /** Stamp the start of a silent background re-scan. */
    suspend fun markBackgroundScan(nowMs: Long = System.currentTimeMillis()) {
        context.resolverHealthDataStore.edit { it[Keys.LAST_BACKGROUND_SCAN_MS] = nowMs }
    }

    /**
     * Replace the GLOBAL remembered list with [entries] (sorted by
     * quality score, uncapped — the whole verified pool, 1.0.53) and stamp
     * lastTestMs. Callers pass only Soar-verified entries — this
     * store never vets anything itself. Per-network pools are
     * updated with [mergeVerified].
     */
    suspend fun save(entries: List<RememberedResolver>) {
        val nowMs = System.currentTimeMillis()
        val trimmed = entries
            .sortedBy { qualityScoreMs(it.rttMs, it.loss ?: 0.0) }
            .map { if (it.checkedAtMs > 0L) it else it.copy(checkedAtMs = nowMs) }
        context.resolverHealthDataStore.edit {
            it[Keys.HEALTH_JSON] = toJson(trimmed)
            it[Keys.LAST_TEST_MS] = nowMs
        }
    }

    /**
     * (1.0.3): merge a live verified set into BOTH the global pool
     * and the current network's own pool (when the network has a
     * stable id). [evicted] addresses leave both pools (the 30s
     * probe loop's 3-miss verdict). Rows with a 0 ping are dropped.
     * Each pool is merged separately, so a network's pool only ever
     * holds resolvers verified on that network — the global pool is
     * never copied into it. Returns the effective pool afterwards.
     */
    suspend fun mergeVerified(
        verified: List<RememberedResolver>,
        evicted: Set<String>,
        networkKey: String? = networkKeyNow()
    ): List<RememberedResolver> {
        val nowMs = System.currentTimeMillis()
        fun mergeInto(base: List<RememberedResolver>): List<RememberedResolver> {
            val byAddr = base.associateBy { it.addr }.toMutableMap()
            evicted.forEach { byAddr.remove(it) }
            verified.forEach { v ->
                // (1.0.3): a fresh verdict without a transport (older
                // core) keeps the one already stored.
                val transport = v.transport.ifBlank { byAddr[v.addr]?.transport.orEmpty() }
                // (1.0.5-beta13, review fix B2): the fresh verdict's
                // loss wins ONLY when measured — a verdict without
                // loss data (null: too few outcomes on the Go side,
                // or an older core) keeps the stored loss, so a lucky
                // thin-sample 0 never erases a live-measured loss.
                // A measured clean 0 DOES reset a previously lossy
                // score to 0. Never min(stored, fresh): a resolver
                // that genuinely got lossy would never rise.
                val loss = v.loss ?: byAddr[v.addr]?.loss
                byAddr[v.addr] = RememberedResolver(v.addr, v.rttMs, nowMs, transport, loss = loss)
            }
            return byAddr.values.filter { it.rttMs > 0 && isFresh(it, nowMs) }.sortedBy { qualityScoreMs(it.rttMs, it.loss ?: 0.0) }
        }
        var effective: List<RememberedResolver> = emptyList()
        context.resolverHealthDataStore.edit { prefs ->
            dropOtherLists(prefs)
            val global = mergeInto(parse(prefs[Keys.HEALTH_JSON]))
            prefs[Keys.HEALTH_JSON] = toJson(global)
            prefs[Keys.LAST_TEST_MS] = nowMs
            effective = global
            if (networkKey != null) {
                val own = mergeInto(parse(prefs[Keys.pool(networkKey)]))
                prefs[Keys.pool(networkKey)] = toJson(own)
                if (own.isNotEmpty()) effective = own
                // LRU index; drop the oldest pools beyond the cap.
                val index = parseIndex(prefs[Keys.NETWORK_INDEX])
                index[networkKey] = nowMs
                val keep = index.entries.sortedByDescending { it.value }.take(MAX_NETWORK_POOLS)
                val keepKeys = keep.map { it.key }.toSet()
                index.keys.filter { it !in keepKeys }.forEach { prefs.remove(Keys.pool(it)) }
                prefs[Keys.NETWORK_INDEX] = JSONObject().apply {
                    keep.forEach { put(it.key, it.value) }
                }.toString()
            }
        }
        return effective
    }

    fun isFresh(entry: RememberedResolver, nowMs: Long = System.currentTimeMillis()): Boolean {
        return entry.checkedAtMs > 0L && nowMs - entry.checkedAtMs < STALE_AFTER_MS
    }

    private fun parseIndex(raw: String?): MutableMap<String, Long> {
        val out = mutableMapOf<String, Long>()
        if (raw.isNullOrBlank()) return out
        runCatching {
            val o = JSONObject(raw)
            o.keys().forEach { k -> out[k] = o.optLong(k, 0L) }
        }
        return out
    }

    private fun toJson(entries: List<RememberedResolver>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("addr", e.addr)
                    .put("rttMs", e.rttMs)
                    .put("checkedAtMs", e.checkedAtMs)
                    .apply { if (e.transport.isNotBlank()) put("transport", e.transport) }
                    // (1.0.5-beta13): omitted when null or 0, like
                    // transport — a clean or unknown entry keeps the
                    // old shape. (Null and 0.0 are behaviourally the
                    // same for a stored entry: both rank by raw RTT,
                    // and a fresh verdict without loss keeps either.)
                    .apply { e.loss?.takeIf { it > 0.0 }?.let { put("loss", it) } }
            )
        }
        return arr.toString()
    }

    private fun parse(raw: String?): List<RememberedResolver> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val o = arr.getJSONObject(i)
                    val addr = o.optString("addr", "")
                    if (addr.isBlank()) return@mapNotNull null
                    RememberedResolver(
                        addr = addr,
                        rttMs = o.optInt("rttMs", 0),
                        checkedAtMs = o.optLong("checkedAtMs", 0L),
                        // (1.0.3): absent in older entries -> "".
                        transport = o.optString("transport", ""),
                        // (1.0.5-beta13): absent in older entries ->
                        // null (unknown / rank by raw RTT, as before).
                        loss = if (o.has("loss")) o.optDouble("loss") else null
                    )
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }
}
