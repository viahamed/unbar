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
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<Map<String, Entry>> = _entries.asStateFlow()

    fun get(networkKey: String?): Entry? = networkKey?.let { _entries.value[it] }

    @Synchronized
    fun put(networkKey: String, tcpOn: Boolean, maxAnswer: Int) {
        val map = _entries.value.toMutableMap()
        map[networkKey] = Entry(tcpOn, maxAnswer, System.currentTimeMillis())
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

    private fun save(map: Map<String, Entry>) {
        val o = JSONObject()
        map.forEach { (k, e) ->
            o.put(k, JSONObject().put("tcpOn", e.tcpOn).put("maxAnswer", e.maxAnswer).put("savedAt", e.savedAtMs))
        }
        prefs.edit().putString(KEY, o.toString()).apply()
        _entries.value = map.toMap()
    }

    private fun load(): Map<String, Entry> = runCatching {
        val o = JSONObject(prefs.getString(KEY, null) ?: return emptyMap())
        o.keys().asSequence().associateWith { k ->
            val e = o.getJSONObject(k)
            Entry(e.optBoolean("tcpOn"), e.optInt("maxAnswer"), e.optLong("savedAt"))
        }
    }.getOrDefault(emptyMap())
}
