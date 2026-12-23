package com.breakthebarriers.unbar.data.datastore

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * (1.0.5) Per-network memory of working settings: the TCP mode and DNS
 * answer size that a network test found working on one network, saved
 * only when the user taps "Use for this network". On a later connect on
 * that network they override the global Settings for that connect; on
 * any other network the global Settings apply. Never saved silently.
 *
 * Keyed with the same keyed-hash network id as the resolver pools
 * ([NetworkIdentity]), so no Wi-Fi name or carrier code is stored.
 * At most [MAX_NETWORKS] networks, oldest dropped first.
 */
class NetworkSettingsStore(context: Context) {

    data class Entry(val tcpOn: Boolean, val maxAnswer: Int, val savedAtMs: Long)

    companion object {
        const val MAX_NETWORKS = 16
        private const val PREFS = "network_settings"
        private const val KEY = "entries_json"
        private const val DNS_OK_KEY = "network_dns_ok_json"
        private const val MIGRATED_512_KEY = "migrated_512_to_auto"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<Map<String, Entry>> = _entries.asStateFlow()

    // The stored answer size always goes through the same
    // normalization as the global setting (normalizeMaxAnswer):
    // Auto/512/1232 and exact class sizes (512+48k) are kept,
    // legacy 768/1024 become 752/992, anything else becomes Auto.
    // A raw legacy/invalid per-network value must never reach the
    // core just because it bypassed SettingsRepository.
    fun get(networkKey: String?): Entry? = networkKey?.let { key ->
        _entries.value[key]?.let { it.copy(maxAnswer = normalizeMaxAnswer(it.maxAnswer)) }
    }

    @Synchronized
    fun put(networkKey: String, tcpOn: Boolean, maxAnswer: Int) {
        val map = _entries.value.toMutableMap()
        map[networkKey] = Entry(tcpOn, normalizeMaxAnswer(maxAnswer), System.currentTimeMillis())
        while (map.size > MAX_NETWORKS) {
            val oldest = map.minByOrNull { it.value.savedAtMs }?.key ?: break
            map.remove(oldest)
        }
        save(map)
    }

    @Synchronized
    fun remove(networkKey: String) {
        val map = _entries.value.toMutableMap()
        if (map.remove(networkKey) != null) save(map)
    }

    // (1.0.5-beta5, 11c) One-off migration: saved 512 answers go back
    // to Auto (0). The network test used to suggest 512 even when the
    // network could carry 1232 (its vetting never moved enough data to
    // prove a bigger size), so a saved 512 is "unproven", not a
    // measured ceiling — Auto probes up to 1232 in normal use. SAFE
    // by construction: entries in THIS store come only from the test
    // button (the only put() caller is rememberForThisNetwork), so
    // this cannot undo a manual global 512 — that lives in
    // SettingsRepository's own store and is untouched.
    //
    // (next) Runs ONCE (flag MIGRATED_512_KEY). It used to run on every
    // cold start, but the network test can now legitimately suggest
    // 512 (a bigger size failed, or the global setting is manual 512),
    // so a 512 the user saved with "Use for this network" was turned
    // back into Auto at the next app start.
    @Synchronized
    fun migrate512ToAuto() {
        val firstRun = !prefs.getBoolean(MIGRATED_512_KEY, false)
        // save() also persists the normalized form of every stored
        // size (legacy 768/1024, invalid values), so the on-disk value
        // catches up with what load()/get() show; that part is safe
        // to repeat. Only the 512 -> Auto step is one-off.
        val migrated = _entries.value.mapValues { (_, e) ->
            val normalized = normalizeMaxAnswer(e.maxAnswer)
            e.copy(maxAnswer = if (firstRun && normalized == 512) 0 else normalized)
        }
        save(migrated)
        if (firstRun) prefs.edit().putBoolean(MIGRATED_512_KEY, true).apply()
    }

    private fun save(map: Map<String, Entry>) {
        // Last line of defence: nothing unnormalized is persisted or
        // emitted, whichever path built the map.
        val normalized = map.mapValues { (_, e) ->
            e.copy(maxAnswer = normalizeMaxAnswer(e.maxAnswer))
        }
        val o = JSONObject()
        normalized.forEach { (k, e) ->
            o.put(k, JSONObject().put("tcpOn", e.tcpOn).put("maxAnswer", e.maxAnswer).put("savedAt", e.savedAtMs))
        }
        prefs.edit().putString(KEY, o.toString()).apply()
        _entries.value = normalized.toMap()
    }

    // ---- (2026-12-04) Network DNS servers that carried the tunnel ----
    //
    // After a network test, the network's own DNS servers whose tunnel
    // stage passed are remembered per network (same keyed hash, same
    // MAX_NETWORKS cap), so the next connect on that network starts
    // with them in the seed. Recorded automatically, since it changes
    // no setting — only the order resolvers are tried in — and replaced
    // by every later test on the same network (a failing row drops out).
    // Only the network's own servers are kept here, never pool entries.

    private val dnsOk = MutableStateFlow(loadDnsOk())

    /** Network DNS servers ("ip:53" / "[v6]:53") the last test on [networkKey] verified. */
    fun networkDnsOk(networkKey: String?): Set<String> =
        networkKey?.let { dnsOk.value[it]?.addrs } ?: emptySet()

    @Synchronized
    fun putNetworkDnsOk(networkKey: String, addrs: Set<String>) {
        val map = dnsOk.value.toMutableMap()
        if (addrs.isEmpty()) {
            if (map.remove(networkKey) == null) return
        } else {
            map[networkKey] = DnsOk(addrs, System.currentTimeMillis())
        }
        while (map.size > MAX_NETWORKS) {
            val oldest = map.minByOrNull { it.value.savedAtMs }?.key ?: break
            map.remove(oldest)
        }
        val o = JSONObject()
        map.forEach { (k, e) ->
            o.put(k, JSONObject().put("addrs", org.json.JSONArray(e.addrs.toList())).put("savedAt", e.savedAtMs))
        }
        prefs.edit().putString(DNS_OK_KEY, o.toString()).apply()
        dnsOk.value = map.toMap()
    }

    private data class DnsOk(val addrs: Set<String>, val savedAtMs: Long)

    private fun loadDnsOk(): Map<String, DnsOk> = runCatching {
        val o = JSONObject(prefs.getString(DNS_OK_KEY, null) ?: return emptyMap())
        o.keys().asSequence().associateWith { k ->
            val e = o.getJSONObject(k)
            val arr = e.optJSONArray("addrs")
            val addrs = HashSet<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { addrs.add(it) }
                }
            }
            DnsOk(addrs, e.optLong("savedAt"))
        }
    }.getOrDefault(emptyMap())

    private fun load(): Map<String, Entry> = runCatching {
        val o = JSONObject(prefs.getString(KEY, null) ?: return emptyMap())
        o.keys().asSequence().associateWith { k ->
            val e = o.getJSONObject(k)
            Entry(
                e.optBoolean("tcpOn"),
                normalizeMaxAnswer(e.optInt("maxAnswer")),
                e.optLong("savedAt")
            )
        }
    }.getOrDefault(emptyMap())
}
