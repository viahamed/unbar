package com.breakthebarriers.unbar.data.backup

import android.content.ContentResolver
import android.net.Uri
import com.breakthebarriers.unbar.BuildConfig
import com.breakthebarriers.unbar.data.config.ServerValidation
import com.breakthebarriers.unbar.data.datastore.BackupListCounts
import com.breakthebarriers.unbar.data.datastore.SettingsRepository
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.db.SubscriptionEntity
import com.breakthebarriers.unbar.data.db.UnbarDao
import com.breakthebarriers.unbar.data.subscription.SubscriptionFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.InputStream

// (next) Full backup file. Field names are the file format: change them
// only together with BACKUP_SCHEMA (and keep reading the old schema).
@Serializable
data class BackupServer(
    val name: String = "",
    val zone: String,
    val pubkey: String,
    // The subscription this server came from (its URL), null for a
    // server the user added by hand. Room row ids are device-local, so
    // the relation is kept by URL.
    val subscriptionUrl: String? = null
)

@Serializable
data class BackupSubscription(
    val url: String,
    val lastUpdatedMs: Long? = null
)

// The selected server, by zone + key (its row id differs on another device).
@Serializable
data class BackupServerRef(
    val zone: String,
    val pubkey: String
)

@Serializable
data class UnbarBackup(
    val format: String = BackupManager.FORMAT,
    val schema: Int = BackupManager.SCHEMA,
    val appVersionCode: Int = 0,
    val appVersionName: String = "",
    val createdAtMs: Long = 0L,
    val servers: List<BackupServer> = emptyList(),
    val subscriptions: List<BackupSubscription> = emptyList(),
    val activeServer: BackupServerRef? = null,
    // The user's stored choices (SettingsRepository.exportBackupSettings):
    // only keys the user changed are present.
    val settings: JsonObject = JsonObject(emptyMap())
)

/** What a backup file holds, shown in the restore confirm dialog. */
data class RestorePreview(
    val backup: UnbarBackup,
    // Servers that pass ServerValidation (zone + key); duplicates of
    // servers already on this device are still counted here and skipped
    // on restore.
    val servers: Int,
    val subscriptions: Int,
    val lists: BackupListCounts
)

enum class BackupInvalidReason { TOO_LARGE, MALFORMED, NEWER_SCHEMA, READ_FAILED }

sealed class BackupParseResult {
    data class Ok(val preview: RestorePreview) : BackupParseResult()
    data class Invalid(val reason: BackupInvalidReason) : BackupParseResult()
}

data class RestoreResult(
    val serversAdded: Int,
    // Already on this device (same zone + key) or not valid.
    val serversSkipped: Int,
    val subscriptionsAdded: Int,
    val subscriptionsSkipped: Int
)

/** One-shot message for the Backup card (shown as a toast). */
sealed class BackupMessage {
    data class Saved(val servers: Int) : BackupMessage()
    object SaveFailed : BackupMessage()
    data class Invalid(val reason: BackupInvalidReason) : BackupMessage()
    data class Restored(val result: RestoreResult, val reconnectNeeded: Boolean) : BackupMessage()
    object RestoreFailed : BackupMessage()
}

/**
 * (next) Full backup & restore (Settings > Backup), to a file the user
 * picks with the system file picker (SAF).
 *
 * In the file: servers, subscriptions (URL + which server came from
 * which), the selected server (by zone + key), and the user's stored
 * settings (SettingsRepository.exportBackupSettings), which include the
 * Custom resolver list, the Import list with its file name and date, the
 * custom bypass list and per-app routing.
 *
 * Never in the file: the SOCKS and share passwords (SocksPasswordStore),
 * resolver health pools (tested resolvers: rescan after a restore),
 * per-network overrides (network ids are device-local), logs, connection
 * history and usage, crash reports and the upgrade runner's state.
 *
 * Restore: settings are replaced; servers and subscriptions are merged,
 * a server with the same zone + key or a subscription with the same URL
 * is skipped. A setting absent from the file stays on its default (so
 * Auto switch and Fastest are never turned on by a restore unless the
 * user had turned them on themselves).
 */
class BackupManager(
    private val dao: UnbarDao,
    private val settingsRepo: SettingsRepository
) {
    companion object {
        const val FORMAT = "unbar-backup"
        const val SCHEMA = 1
        const val MAX_BYTES = 2 * 1024 * 1024
        private const val MAX_SERVERS = 5000
        private const val MAX_SUBSCRIPTIONS = 500
        private const val MAX_NAME = 100
        private const val MAX_URL = 4096

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        /** unbar-backup-YYYY-MM-DD.json, the file name the picker suggests. */
        fun defaultFileName(nowMs: Long = System.currentTimeMillis()): String {
            val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(nowMs))
            return "unbar-backup-$day.json"
        }
    }

    // ---- Backup ----

    suspend fun buildBackup(): UnbarBackup {
        val servers = dao.getAllServers()
        val subscriptions = dao.getAllSubscriptions()
        val urlById = subscriptions.associate { it.id to it.url }
        val activeId = settingsRepo.current().activeServerId
        val active = servers.firstOrNull { it.id == activeId }
        return UnbarBackup(
            appVersionCode = BuildConfig.VERSION_CODE,
            appVersionName = BuildConfig.VERSION_NAME,
            createdAtMs = System.currentTimeMillis(),
            servers = servers.map { s ->
                BackupServer(
                    name = s.name,
                    zone = s.zone,
                    pubkey = s.publicKeyB64,
                    subscriptionUrl = s.subscriptionId?.let { urlById[it] }
                )
            },
            subscriptions = subscriptions.map { BackupSubscription(it.url, it.lastUpdatedMs) },
            activeServer = active?.let { BackupServerRef(it.zone, it.publicKeyB64) },
            settings = settingsRepo.exportBackupSettings()
        )
    }

    /** Writes a backup to [uri] (from CreateDocument). Returns the server count. */
    suspend fun writeBackup(resolver: ContentResolver, uri: Uri): Int = withContext(Dispatchers.IO) {
        val backup = buildBackup()
        val bytes = json.encodeToString(backup).toByteArray(Charsets.UTF_8)
        // "wt" truncates an existing file; some providers only know "w".
        val out = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri, "w")
            ?: throw IllegalStateException("Cannot open output")
        out.use { it.write(bytes) }
        backup.servers.size
    }

    // ---- Restore: read + validate ----

    suspend fun readBackup(resolver: ContentResolver, uri: Uri): BackupParseResult =
        withContext(Dispatchers.IO) {
            val bytes = try {
                resolver.openInputStream(uri)?.use { readBounded(it) }
                    ?: return@withContext BackupParseResult.Invalid(BackupInvalidReason.READ_FAILED)
            } catch (e: Exception) {
                return@withContext BackupParseResult.Invalid(BackupInvalidReason.READ_FAILED)
            }
            if (bytes.size > MAX_BYTES) {
                return@withContext BackupParseResult.Invalid(BackupInvalidReason.TOO_LARGE)
            }
            parse(bytes)
        }

    // Reads at most MAX_BYTES + 1 bytes, so an oversized file is detected
    // without loading all of it.
    private fun readBounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
            if (total > MAX_BYTES) break
        }
        return out.toByteArray()
    }

    fun parse(bytes: ByteArray): BackupParseResult {
        if (bytes.size > MAX_BYTES) return BackupParseResult.Invalid(BackupInvalidReason.TOO_LARGE)
        val root = runCatching {
            json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as JsonObject
        }.getOrNull() ?: return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        val format = (root["format"] as? JsonPrimitive)?.contentOrNull
        if (format != FORMAT) return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        val schema = (root["schema"] as? JsonPrimitive)?.intOrNull
            ?: return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        if (schema > SCHEMA) return BackupParseResult.Invalid(BackupInvalidReason.NEWER_SCHEMA)
        if (schema < 1) return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        val backup = runCatching { json.decodeFromJsonElement<UnbarBackup>(root) }.getOrNull()
            ?: return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        if (backup.servers.size > MAX_SERVERS || backup.subscriptions.size > MAX_SUBSCRIPTIONS) {
            return BackupParseResult.Invalid(BackupInvalidReason.MALFORMED)
        }
        return BackupParseResult.Ok(
            RestorePreview(
                backup = backup,
                servers = backup.servers.count { validServer(it) },
                subscriptions = validSubscriptionUrls(backup).size,
                lists = SettingsRepository.backupListCounts(backup.settings)
            )
        )
    }

    private fun validServer(s: BackupServer): Boolean =
        ServerValidation.validateZone(s.zone) == null &&
            ServerValidation.validatePublicKeyB64(s.pubkey) == null

    private fun validSubscriptionUrls(backup: UnbarBackup): List<String> =
        backup.subscriptions
            .map { it.url.trim() }
            .filter { it.length <= MAX_URL && SubscriptionFetcher.validateHttpsUrl(it) == null }
            .distinct()

    // ---- Restore: apply ----

    /**
     * Merges servers and subscriptions, then replaces the settings.
     * Call [readBackup]/[parse] first; only a parsed backup reaches here.
     */
    suspend fun restore(backup: UnbarBackup): RestoreResult = withContext(Dispatchers.IO) {
        // Subscriptions: same URL already here -> skipped (its servers
        // stay linked to the existing one).
        val lastUpdatedByUrl = backup.subscriptions.associate { it.url.trim() to it.lastUpdatedMs }
        val subIdByUrl = HashMap<String, Long>()
        val newSubs = HashMap<Long, SubscriptionEntity>()
        var subsAdded = 0
        var subsSkipped = 0
        for (url in validSubscriptionUrls(backup)) {
            val existing = dao.getSubscriptionByUrl(url)
            if (existing != null) {
                subIdByUrl[url] = existing.id
                subsSkipped++
            } else {
                val entity = SubscriptionEntity(
                    url = url,
                    lastUpdatedMs = lastUpdatedByUrl[url],
                    serverCount = 0
                )
                val id = dao.insertSubscription(entity)
                subIdByUrl[url] = id
                newSubs[id] = entity.copy(id = id)
                subsAdded++
            }
        }

        // Servers: validated like the add dialog (ServerValidation);
        // same zone + key as one already here (or earlier in the file)
        // -> skipped. createdAtMs keeps the file's order.
        val known = dao.getAllServers().toMutableList()
        val countByNewSub = HashMap<Long, Int>()
        val base = System.currentTimeMillis()
        var added = 0
        var skipped = 0
        backup.servers.forEachIndexed { index, s ->
            val zone = s.zone.trim()
            val key = s.pubkey.trim()
            if (ServerValidation.validateZone(zone) != null ||
                ServerValidation.validatePublicKeyB64(key) != null ||
                ServerValidation.isDuplicate(known, null, zone, key)
            ) {
                skipped++
                return@forEachIndexed
            }
            val subId = s.subscriptionUrl?.trim()?.let { subIdByUrl[it] }
            val entity = ServerEntity(
                name = s.name.trim().take(MAX_NAME).ifBlank { zone },
                zone = zone,
                publicKeyB64 = key,
                createdAtMs = base + index,
                subscriptionId = subId
            )
            val id = dao.insertServer(entity)
            known.add(entity.copy(id = id))
            added++
            if (subId != null && newSubs.containsKey(subId)) {
                countByNewSub[subId] = (countByNewSub[subId] ?: 0) + 1
            }
        }
        for ((id, sub) in newSubs) {
            val n = countByNewSub[id] ?: 0
            if (n > 0) dao.updateSubscription(sub.copy(serverCount = n))
        }

        // Settings: replaced (keys absent from the file go back to their
        // defaults; nothing is defaulted on).
        settingsRepo.restoreBackupSettings(backup.settings)

        // The selected server, matched by zone + key.
        backup.activeServer?.let { ref ->
            val zone = ref.zone.trim()
            val key = ref.pubkey.trim()
            known.firstOrNull { it.zone.trim() == zone && it.publicKeyB64.trim() == key }
                ?.let { settingsRepo.setActiveServerId(it.id) }
        }

        RestoreResult(
            serversAdded = added,
            serversSkipped = skipped,
            subscriptionsAdded = subsAdded,
            subscriptionsSkipped = subsSkipped
        )
    }
}
