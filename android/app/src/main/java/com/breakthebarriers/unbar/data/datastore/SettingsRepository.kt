package com.breakthebarriers.unbar.data.datastore

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.breakthebarriers.unbar.data.security.SocksPasswordStore
import com.breakthebarriers.unbar.model.AppLanguage
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.ConnectionMode
import com.breakthebarriers.unbar.model.DEFAULT_AUTO_FAILOVER
import com.breakthebarriers.unbar.model.DiscoveryMode
import com.breakthebarriers.unbar.model.PerAppRoutingMode
import com.breakthebarriers.unbar.model.ResolverMode
import com.breakthebarriers.unbar.widget.UnbarWidgetUpdater
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

private val Context.unbarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "unbar_settings",
 // A damaged file (power loss mid-write) threw
 // CorruptionException on every read and closed the app at launch;
 // start from defaults instead.
    corruptionHandler = ReplaceFileCorruptionHandler {
        emptyPreferences()
    }
)

class SettingsRepository(
    private val context: Context,
    private val passwordStore: SocksPasswordStore
) {
    companion object {
        private const val LANGUAGE_PREFS_NAME = "unbar_language"
        private const val LANGUAGE_PREFS_KEY = "language"
        private const val THEME_PREFS_NAME = "unbar_theme"
        private const val THEME_PREFS_KEY = "theme_mode"
        private const val THEME_APPLIED_KEY = "theme_mode_applied_to_system"

 /**
 * Synchronous best-effort read of the stored app language, for
 * use in Activity.attachBaseContext (which runs before any
 * coroutine scope exists). The locale must be applied before
 * the activity is created: if it is only applied later via
 * AppCompatDelegate.setApplicationLocales, AppCompat recreates
 * the activity on cold start and the screen flashes black
 * while nothing is drawn.
 *
 * The language lives in SharedPreferences (a synchronous,
 * millisecond read, no timeout, no race) — the old DataStore
 * read could time out at 200 ms on a cold start and return
 * SYSTEM even though a language was stored, which is exactly
 * the race that recreated the activity. If SharedPreferences
 * has no value yet (a user who set a language before this
 * change), fall back to one DataStore read and seed
 * SharedPreferences from it, so every later cold start is
 * fast. Never throws — on any failure it falls back to SYSTEM.
 */
        fun readLanguageSync(context: Context): AppLanguage {
            val prefs = context.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(LANGUAGE_PREFS_KEY, null)?.let { raw ->
                return runCatching { enumValueOf<AppLanguage>(raw) }
                    .getOrDefault(AppLanguage.SYSTEM)
            }
 // (next) null = DataStore did not answer in time (or failed).
 // Then SYSTEM is only this start's guess and is NOT written:
 // persisting it froze the mirror on SYSTEM for good although
 // a language was stored. resyncAppearanceMirrors seeds the
 // mirror from DataStore once DataStore has loaded.
            val fromDataStore: AppLanguage? = runCatching {
                runBlocking {
                    withTimeoutOrNull(200) {
                        val data = context.unbarDataStore.data.first()
                        val raw = data[Keys.LANGUAGE]
                        if (raw == null) AppLanguage.SYSTEM
                        else runCatching { enumValueOf<AppLanguage>(raw) }
                            .getOrDefault(AppLanguage.SYSTEM)
                    }
                }
            }.getOrNull()
            if (fromDataStore == null) return AppLanguage.SYSTEM
            prefs.edit().putString(LANGUAGE_PREFS_KEY, fromDataStore.name).apply()
            return fromDataStore
        }

 /**
 * Synchronous best-effort read of the stored theme mode, so the
 * first Compose splash frame already uses a forced light/dark
 * theme instead of flipping when DataStore emits. Falls back to
 * one bounded DataStore read for users who set a theme before
 * this mirror existed, then seeds SharedPreferences.
 */
        fun readThemeModeSync(context: Context): AppThemeMode =
            readThemeModeSyncOrNull(context) ?: AppThemeMode.SYSTEM

 /**
 * (next) Like [readThemeModeSync], but null when the theme is
 * not known yet: no mirror and DataStore did not answer within
 * 200 ms. Nothing is persisted or applied to the system then
 * (the old code wrote SYSTEM permanently on a timeout);
 * resyncAppearanceMirrors fixes the mirror once DataStore loads.
 */
        private fun readThemeModeSyncOrNull(context: Context): AppThemeMode? {
            val prefs = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(THEME_PREFS_KEY, null)?.let { raw ->
                return runCatching { enumValueOf<AppThemeMode>(raw) }
                    .getOrDefault(AppThemeMode.SYSTEM)
            }
            val fromDataStore: AppThemeMode = runCatching {
                runBlocking {
                    withTimeoutOrNull(200) {
                        val raw = context.unbarDataStore.data.first()[Keys.THEME_MODE]
                        if (raw == null) AppThemeMode.SYSTEM
                        else runCatching { enumValueOf<AppThemeMode>(raw) }
                            .getOrDefault(AppThemeMode.SYSTEM)
                    }
                }
            }.getOrNull() ?: return null
            prefs.edit().putString(THEME_PREFS_KEY, fromDataStore.name).commit()
            applyThemeModeToSystem(context, fromDataStore)
            return fromDataStore
        }

 /**
 * Persists a theme change synchronously and tells Android
 * itself which night mode this app uses. This is the part
 * that makes the NEXT cold-start splash correct from its
 * first frame: on Android 12+ the system draws that splash
 * before app code runs, resolving the starting theme with
 * the per-application night mode persisted by
 * UiModeManager.setApplicationNightMode. Merely calling
 * setTheme() in MainActivity.onCreate is too late for that
 * first frame when the forced app theme differs from the
 * phone theme. Below Android 12, AppCompatDelegate is the
 * equivalent local night-mode switch and is re-applied in
 * Application.onCreate on every process start.
 */
        fun mirrorThemeMode(context: Context, themeMode: AppThemeMode) {
            context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(THEME_PREFS_KEY, themeMode.name).commit()
            applyThemeModeToSystem(context, themeMode)
 // The home-screen widget follows the app's theme.
            UnbarWidgetUpdater.update(context)
        }

 /** The theme the widget draws with; SYSTEM when unknown. */
        fun storedThemeModeName(context: Context): String =
            context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(THEME_PREFS_KEY, null) ?: AppThemeMode.SYSTEM.name

        internal fun applicationNightModeFor(themeMode: AppThemeMode): Int =
            when (themeMode) {
                AppThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> UiModeManager.MODE_NIGHT_NO
                AppThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }

        internal fun appCompatNightModeFor(themeMode: AppThemeMode): Int =
            when (themeMode) {
                AppThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> AppCompatDelegate.MODE_NIGHT_NO
                AppThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }

 /**
 * Migration/startup hook: users who chose Light/Dark before
 * this existed only have the DataStore/SharedPreferences
 * value, so register it with Android once. The applied
 * marker avoids re-issuing the same mode (and a needless
 * configuration change) on every cold start; a forced mode
 * whose current configuration disagrees is always repaired.
 */
        fun applyStoredThemeModeToSystem(context: Context) {
 // (next) Unknown yet (DataStore timed out): leave the system
 // as it is; resyncAppearanceMirrors applies it later.
            val themeMode = readThemeModeSyncOrNull(context) ?: return
            val prefs = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            val configDark = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val forcedMismatch = when (themeMode) {
                AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> configDark
                AppThemeMode.DARK -> !configDark
                AppThemeMode.SYSTEM -> false
            }
            if (forcedMismatch || prefs.getString(THEME_APPLIED_KEY, null) != themeMode.name) {
                applyThemeModeToSystem(context, themeMode)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
 // AppCompat's default is process-local, unlike the
 // system-persisted Android 12+ mode above.
                AppCompatDelegate.setDefaultNightMode(appCompatNightModeFor(themeMode))
            }
        }

        private fun applyThemeModeToSystem(context: Context, themeMode: AppThemeMode) {
 // Idempotent: re-issuing the same mode can trigger a
 // needless configuration change (setThemeMode mirrors
 // twice: synchronously in the ViewModel, then here).
            val prefs = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            val configDark = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val forcedMismatch = when (themeMode) {
                AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> configDark
                AppThemeMode.DARK -> !configDark
                AppThemeMode.SYSTEM -> false
            }
            if (!forcedMismatch &&
                prefs.getString(THEME_APPLIED_KEY, null) == themeMode.name &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
                    uiModeManager?.setApplicationNightMode(applicationNightModeFor(themeMode))
                } else {
                    AppCompatDelegate.setDefaultNightMode(appCompatNightModeFor(themeMode))
                }
                context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(THEME_APPLIED_KEY, themeMode.name).commit()
            }
        }

 /**
 * (next) Sizes of the lists in a backup's settings block, for the
 * restore confirm dialog. Reads the same keys as
 * [restoreBackupSettings]; a missing or malformed value counts 0.
 */
        fun backupListCounts(values: JsonObject): BackupListCounts {
            fun str(name: String): String =
                (values[name] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
            val apps = (values[Keys.PER_APP_PACKAGES.name] as? JsonArray)
                ?.count { (it as? JsonPrimitive)?.isString == true } ?: 0
            return BackupListCounts(
                customResolvers = normalizeResolvers(str(Keys.CUSTOM_RESOLVERS.name)).size,
                importedResolvers = normalizeResolvers(str(Keys.IMPORTED_RESOLVERS.name)).size,
                bypassDomains = str(Keys.CUSTOM_BYPASS_LIST.name)
                    .split('\n').count { it.isNotBlank() },
                perAppApps = apps
            )
        }

 /** Mirrors a language change into SharedPreferences (see above). */
        fun mirrorLanguage(context: Context, language: AppLanguage) {
            context.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(LANGUAGE_PREFS_KEY, language.name).commit()
        }
    }

    private object Keys {
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val ACTIVE_SERVER_ID = longPreferencesKey("active_server_id")
        val RESOLVER_MODE = stringPreferencesKey("resolver_mode")
        val RESOLVER_POOL = stringPreferencesKey("resolver_pool")
        val MANUAL_RESOLVER = stringPreferencesKey("manual_resolver")
        val DISCOVERY_ENABLED = booleanPreferencesKey("discovery_enabled")
        val DISCOVERY_MODE = stringPreferencesKey("discovery_mode")
        val CUSTOM_RESOLVERS = stringPreferencesKey("custom_resolvers")
        val DISCOVERY_COUNTRY = stringPreferencesKey("discovery_country")
        val TCP_MODE = booleanPreferencesKey("tcp_mode")
        val SCAN_UDP_TCP = booleanPreferencesKey("scan_udp_tcp")
        val MTU = intPreferencesKey("mtu")
        val MAX_ANSWER = intPreferencesKey("max_answer")
        val SHOW_SPEEDS_IN_NOTIFICATION = booleanPreferencesKey("show_speeds_in_notification")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
        val AUTO_SELECT_ON_CONNECT = booleanPreferencesKey("auto_select_on_connect")
        val KILL_SWITCH = booleanPreferencesKey("kill_switch")
        val SHARE_ENABLED = booleanPreferencesKey("share_enabled")
        val SHARE_PORT = intPreferencesKey("share_port")
        val SHARE_REQUIRE_AUTH = booleanPreferencesKey("share_require_auth")
 // Legacy plaintext share password. Read only to
 // migrate it into SocksPasswordStore's share slot, then deleted.
        val SHARE_PASSWORD = stringPreferencesKey("share_password")
 // Bumped whenever the encrypted share password
 // changes, so settingsFlow re-emits (the secret itself lives
 // outside DataStore, like the SOCKS password).
        val SHARE_PASSWORD_REV = longPreferencesKey("share_password_rev")
        val SHARE_USERNAME = stringPreferencesKey("share_username")
        val DIAGNOSTIC_LOGS_ENABLED = booleanPreferencesKey("diagnostic_logs_enabled")
        val SOCKS_PORT = intPreferencesKey("socks_port")
        val SOCKS_USERNAME = stringPreferencesKey("socks_username")
        val UPLOAD_LIMIT_BPS = longPreferencesKey("upload_limit_bps")
        val DOWNLOAD_LIMIT_BPS = longPreferencesKey("download_limit_bps")
        val IRAN_GEO_BYPASS = booleanPreferencesKey("iran_geo_bypass")
 // (next) Install-origin marker, NOT a user choice: true only on
 // an install that already had settings from before the Iran
 // geo bypass existed and never stored a choice, so it keeps its
 // old implicit off. Written once by the upgrade runner.
        val IRAN_GEO_BYPASS_LEGACY_OFF = booleanPreferencesKey("iran_geo_bypass_legacy_off")
        val CUSTOM_BYPASS_LIST = stringPreferencesKey("custom_bypass_list")
        val PER_APP_MODE = stringPreferencesKey("per_app_mode")
        val PER_APP_PACKAGES = stringSetPreferencesKey("per_app_packages")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_UPDATE_SUBSCRIPTIONS = booleanPreferencesKey("auto_update_subscriptions")
        val IMPORTED_RESOLVERS = stringPreferencesKey("imported_resolvers")
        val IMPORT_FILE_NAME = stringPreferencesKey("import_file_name")
        val IMPORTED_AT_MS = longPreferencesKey("imported_at_ms")
        val PSIPHON_ENABLED = booleanPreferencesKey("psiphon_enabled")
        val PSIPHON_REGION = stringPreferencesKey("psiphon_region")
        val PSIPHON_KNOWN_REGIONS = stringPreferencesKey("psiphon_known_regions")
        val PSIPHON_SHOW_ON_HOME = booleanPreferencesKey("psiphon_show_on_home")
    }

 // Migration from the pre-round-3 resolver settings (DISCOVERY /
 // POOL / MANUAL + pool/manual fields): if the new Custom list was
 // never saved, carry the old pool/manual over as Custom so a
 // user's resolvers are not lost by the redesign.
 // (next) Shared by settingsFlow and the setters below, which
 // compare against these effective values so they only write a
 // key the user actually changed.
    private fun effectiveCustomResolvers(prefs: Preferences): List<String> {
        val legacyPool = parseLineList(prefs[Keys.RESOLVER_POOL])
        val legacyManual = prefs[Keys.MANUAL_RESOLVER]?.trim().orEmpty()
        val legacyMode = parseEnum(prefs[Keys.RESOLVER_MODE], ResolverMode.DISCOVERY)
        return when {
            prefs[Keys.CUSTOM_RESOLVERS] != null -> parseLineList(prefs[Keys.CUSTOM_RESOLVERS])
            legacyMode == ResolverMode.MANUAL && legacyManual.isNotBlank() -> listOf(legacyManual)
            legacyPool.isNotEmpty() -> legacyPool
            else -> emptyList()
        }
    }

    private fun effectiveDiscoveryMode(prefs: Preferences): DiscoveryMode {
        val legacyPool = parseLineList(prefs[Keys.RESOLVER_POOL])
        val legacyMode = parseEnum(prefs[Keys.RESOLVER_MODE], ResolverMode.DISCOVERY)
        return when {
            prefs[Keys.DISCOVERY_MODE] != null -> parseEnum(prefs[Keys.DISCOVERY_MODE], DiscoveryMode.BUILTIN)
            legacyMode == ResolverMode.MANUAL -> DiscoveryMode.CUSTOM
            legacyMode == ResolverMode.POOL && legacyPool.isNotEmpty() -> DiscoveryMode.CUSTOM
            else -> DiscoveryMode.BUILTIN
        }
    }

    private fun effectiveDiscoveryEnabled(prefs: Preferences): Boolean =
        prefs[Keys.DISCOVERY_ENABLED] ?: true

    private fun effectiveDiscoveryCountry(prefs: Preferences): String =
        prefs[Keys.DISCOVERY_COUNTRY]?.ifBlank { "IR" } ?: "IR"

    private fun effectiveSocksPort(prefs: Preferences): Int =
        (prefs[Keys.SOCKS_PORT] ?: 1080).coerceIn(1024, 65535)

    private fun effectiveSocksUsername(prefs: Preferences): String =
        prefs[Keys.SOCKS_USERNAME] ?: ""

    private fun effectiveUploadLimit(prefs: Preferences): Long =
        (prefs[Keys.UPLOAD_LIMIT_BPS] ?: 0L).coerceAtLeast(0L)

    private fun effectiveDownloadLimit(prefs: Preferences): Long =
        (prefs[Keys.DOWNLOAD_LIMIT_BPS] ?: 0L).coerceAtLeast(0L)

    private fun effectivePerAppMode(prefs: Preferences): PerAppRoutingMode =
        parseEnum(prefs[Keys.PER_APP_MODE], PerAppRoutingMode.ALLOW_ALL_EXCEPT)

    private fun effectivePerAppPackages(prefs: Preferences): Set<String> =
        prefs[Keys.PER_APP_PACKAGES] ?: emptySet()

 /**
 * (next) Write [value] only when it differs from what the user
 * sees now ([effective]) or when the key is already stored. A key
 * that is still on its read-time default stays absent, so a later
 * version can change that default for this user too (the old
 * setters wrote every sibling key and froze then-current defaults).
 * The effective value afterwards is [value] either way.
 */
    private fun <T> MutablePreferences.putIfChanged(key: Preferences.Key<T>, value: T, effective: T) {
        if (this[key] != null || value != effective) this[key] = value
    }

    val settingsFlow: Flow<AppSettings> = context.unbarDataStore.data.map { prefs ->
        AppSettings(
            connectionMode = parseEnum(prefs[Keys.CONNECTION_MODE], ConnectionMode.VPN),
            activeServerId = prefs[Keys.ACTIVE_SERVER_ID]?.takeIf { it > 0L },
            discoveryEnabled = effectiveDiscoveryEnabled(prefs),
            discoveryMode = effectiveDiscoveryMode(prefs),
            customResolvers = effectiveCustomResolvers(prefs),
            importedResolvers = parseLineList(prefs[Keys.IMPORTED_RESOLVERS]),
            importFileName = prefs[Keys.IMPORT_FILE_NAME].orEmpty(),
            importedAtMs = prefs[Keys.IMPORTED_AT_MS] ?: 0L,
            discoveryCountry = effectiveDiscoveryCountry(prefs),
            tcpMode = prefs[Keys.TCP_MODE] ?: false,
            scanUdpTcp = prefs[Keys.SCAN_UDP_TCP] ?: false,
 // MTU: 0 = Auto (mirror the underlying interface MTU at
 // connect, clamped to 1280..1500); otherwise
 // 1280/1400/1500. Anything else is stored as Auto (0).
            mtu = validMtu(prefs[Keys.MTU] ?: 0),
            maxAnswer = validMaxAnswer(prefs[Keys.MAX_ANSWER] ?: 0),
            showSpeedsInNotification = prefs[Keys.SHOW_SPEEDS_IN_NOTIFICATION] ?: true,
            autoFailover = prefs[Keys.AUTO_FAILOVER] ?: DEFAULT_AUTO_FAILOVER,
            autoSelectOnConnect = prefs[Keys.AUTO_SELECT_ON_CONNECT] ?: false,
            killSwitch = prefs[Keys.KILL_SWITCH] ?: true,
            shareEnabled = prefs[Keys.SHARE_ENABLED] ?: false,
            sharePort = (prefs[Keys.SHARE_PORT] ?: 8090).coerceIn(1024, 65535),
            shareRequireAuth = prefs[Keys.SHARE_REQUIRE_AUTH] ?: true,
            shareUsername = prefs[Keys.SHARE_USERNAME]?.takeIf { ShareCredentials.validUsername(it) }
                ?: ShareCredentials.DEFAULT_USERNAME,
 // encrypted store; the legacy plaintext value
 // is only a fallback until the one-time migration has run.
            sharePassword = readSharePassword().ifEmpty { prefs[Keys.SHARE_PASSWORD].orEmpty() },
            diagnosticLogsEnabled = prefs[Keys.DIAGNOSTIC_LOGS_ENABLED] ?: false,
            socksPort = effectiveSocksPort(prefs),
            socksUsername = effectiveSocksUsername(prefs),
            uploadLimitBps = effectiveUploadLimit(prefs),
            downloadLimitBps = effectiveDownloadLimit(prefs),
            iranGeoBypass = resolveIranGeoBypass(
                prefs[Keys.IRAN_GEO_BYPASS],
                legacyInstallDefaultOff = prefs[Keys.IRAN_GEO_BYPASS_LEGACY_OFF] == true
            ),
            customBypassList = parseLineList(prefs[Keys.CUSTOM_BYPASS_LIST]),
            perAppMode = effectivePerAppMode(prefs),
            perAppPackages = effectivePerAppPackages(prefs),
            psiphonEnabled = prefs[Keys.PSIPHON_ENABLED] ?: false,
            psiphonRegion = validPsiphonRegion(prefs[Keys.PSIPHON_REGION]),
            psiphonKnownRegions = parseLineList(prefs[Keys.PSIPHON_KNOWN_REGIONS])
                .map { it.uppercase() }.filter { it.length == 2 }.distinct(),
            psiphonShowOnHome = prefs[Keys.PSIPHON_SHOW_ON_HOME] ?: true,
            language = parseEnum(prefs[Keys.LANGUAGE], AppLanguage.SYSTEM),
            themeMode = parseEnum(prefs[Keys.THEME_MODE], AppThemeMode.SYSTEM)
        )
    }

    val autoUpdateSubscriptionsFlow: Flow<Boolean> = context.unbarDataStore.data.map { prefs ->
        prefs[Keys.AUTO_UPDATE_SUBSCRIPTIONS] ?: false
    }

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun setConnectionMode(mode: ConnectionMode) {
        context.unbarDataStore.edit { it[Keys.CONNECTION_MODE] = mode.name }
    }

    suspend fun setActiveServerId(serverId: Long?) {
        context.unbarDataStore.edit {
            if (serverId == null) it.remove(Keys.ACTIVE_SERVER_ID)
            else it[Keys.ACTIVE_SERVER_ID] = serverId
        }
    }

 // Resolver Discovery only. Every change auto-saves immediately —
 // there is no Save button in the Resolvers section anymore.
    suspend fun setResolverConfig(
        discoveryEnabled: Boolean,
        mode: DiscoveryMode,
        customResolvers: List<String>,
        country: String
    ) {
        val normalized = normalizeResolvers(customResolvers.joinToString(","))
 // (next) Only the fields that changed are written (putIfChanged).
        context.unbarDataStore.edit {
            it.putIfChanged(Keys.DISCOVERY_ENABLED, discoveryEnabled, effectiveDiscoveryEnabled(it))
            it.putIfChanged(Keys.DISCOVERY_MODE, mode.name, effectiveDiscoveryMode(it).name)
            it.putIfChanged(
                Keys.CUSTOM_RESOLVERS,
                normalized.joinToString(","),
                effectiveCustomResolvers(it).joinToString(",")
            )
            it.putIfChanged(
                Keys.DISCOVERY_COUNTRY,
                country.trim().uppercase().ifBlank { "IR" },
                effectiveDiscoveryCountry(it)
            )
        }
    }

 // store an imported (already cleaned) resolver list and
 // switch to Import mode in one edit. The Custom list is untouched.
    suspend fun setImportedResolvers(entries: List<String>, fileName: String, atMs: Long) {
        context.unbarDataStore.edit {
            it[Keys.IMPORTED_RESOLVERS] = entries.joinToString(",")
            it[Keys.IMPORT_FILE_NAME] = fileName
            it[Keys.IMPORTED_AT_MS] = atMs
            it.putIfChanged(Keys.DISCOVERY_ENABLED, true, effectiveDiscoveryEnabled(it))
            it.putIfChanged(Keys.DISCOVERY_MODE, DiscoveryMode.IMPORT.name, effectiveDiscoveryMode(it).name)
        }
    }

 // forget the imported list (Clear). Stays in Import
 // mode with an empty list, like an empty Custom field.
    suspend fun clearImportedResolvers() {
        context.unbarDataStore.edit {
            it.remove(Keys.IMPORTED_RESOLVERS)
            it.remove(Keys.IMPORT_FILE_NAME)
            it.remove(Keys.IMPORTED_AT_MS)
        }
    }

 // The share password is kept encrypted in
 // SocksPasswordStore (same mechanism as the SOCKS password), not in
 // plaintext DataStore. One lock serialises the migration, the
 // first-start password and user edits; the decrypted value is cached
 // in memory so settingsFlow does not hit the Keystore on every emit.
    private val sharePasswordLock = Mutex()
    @Volatile private var sharePasswordCache: String? = null

    private fun readSharePassword(): String {
        sharePasswordCache?.let { return it }
        val value = passwordStore.getSharePassword()
        if (value.isNotEmpty()) sharePasswordCache = value
        return value
    }

    private fun storeSharePassword(password: String) {
        passwordStore.saveSharePassword(password)
        sharePasswordCache = password
    }

    private fun bumpShareRev(prefs: MutablePreferences) {
        prefs[Keys.SHARE_PASSWORD_REV] = (prefs[Keys.SHARE_PASSWORD_REV] ?: 0L) + 1L
    }

 /**
 * One-time migration: an install from before beta48
 * has the share password in plaintext DataStore. Save it encrypted,
 * check it reads back, then delete the plaintext key. If encryption
 * fails the plaintext stays (and keeps working) and the next start
 * tries again. Call with [sharePasswordLock] held.
 */
    private suspend fun migrateSharePasswordLocked() {
        val legacy = context.unbarDataStore.data.first()[Keys.SHARE_PASSWORD] ?: return
        if (legacy.isNotEmpty() && readSharePassword().isEmpty()) {
            val saved = runCatching { storeSharePassword(legacy) }.isSuccess &&
                passwordStore.getSharePassword() == legacy
            if (!saved) {
                sharePasswordCache = null
                runCatching { passwordStore.clearSharePassword() }
                return
            }
        }
        context.unbarDataStore.edit {
            it.remove(Keys.SHARE_PASSWORD)
            bumpShareRev(it)
        }
    }

 // True when neither the encrypted store nor a not-yet-migrated
 // plaintext value holds a password. Call with the lock held.
    private suspend fun noSharePasswordLocked(): Boolean =
        readSharePassword().isEmpty() &&
            context.unbarDataStore.data.first()[Keys.SHARE_PASSWORD].isNullOrEmpty()

 // Connection sharing. Turning it on makes a password if
 // there is none yet, so the QR code always carries one.
    suspend fun setShareEnabled(enabled: Boolean) {
        sharePasswordLock.withLock {
            runCatching { migrateSharePasswordLocked() }
            val made = enabled && noSharePasswordLocked() &&
                runCatching { storeSharePassword(newSharePassword()) }.isSuccess
            context.unbarDataStore.edit {
                it[Keys.SHARE_ENABLED] = enabled
                if (made) bumpShareRev(it)
            }
        }
    }

    suspend fun setSharePort(port: Int) {
        context.unbarDataStore.edit { it[Keys.SHARE_PORT] = port.coerceIn(1024, 65535) }
    }

 // Whether sharing requires the username and password.
 // Default true (an older build behaviour). When false, sharing runs with
 // no password at all — for a hotspot or Wi-Fi the user trusts — and
 // the Settings screen warns while it is off. The stored credentials
 // stay saved, so turning it back on needs no retyping.
    suspend fun setShareRequireAuth(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.SHARE_REQUIRE_AUTH] = enabled }
    }

 /**
 * The user's own username and password. Saved only when both are
 * valid (ShareCredentials); an invalid value is never stored, so the
 * proxy keeps running with the last good pair.
 * The password goes to the encrypted store; any
 * leftover plaintext copy is deleted in the same edit.
 */
    suspend fun setShareCredentials(username: String, password: String): Boolean {
        if (!ShareCredentials.validUsername(username) || !ShareCredentials.validPassword(password)) return false
        return sharePasswordLock.withLock {
            if (runCatching { storeSharePassword(password) }.isFailure) {
                sharePasswordCache = null
                return@withLock false
            }
            context.unbarDataStore.edit {
                it[Keys.SHARE_USERNAME] = username
                it.remove(Keys.SHARE_PASSWORD)
                bumpShareRev(it)
            }
            true
        }
    }

 /**
 * Each install gets its own random password the first time the app
 * starts (ShareManager calls this). After that it only changes when
 * the user types a new one; there is no "random new password" button.
 * Also runs the one-time plaintext -> encrypted
 * migration, since ShareManager calls this on every app start.
 */
    suspend fun ensureSharePassword() {
        sharePasswordLock.withLock {
            runCatching { migrateSharePasswordLocked() }
            if (noSharePasswordLocked()) {
                storeSharePassword(newSharePassword())
                context.unbarDataStore.edit { bumpShareRev(it) }
            }
        }
    }

 // 12 characters from an alphabet without look-alikes (no 0/o, 1/l/i),
 // easy to type on a TV remote: ~60 bits.
    private fun newSharePassword(): String {
        val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
        val rnd = SecureRandom()
        return (1..12).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
    }

    suspend fun setAutoFailover(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    suspend fun setAutoSelectOnConnect(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.AUTO_SELECT_ON_CONNECT] = enabled }
    }

    suspend fun setPsiphonEnabled(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.PSIPHON_ENABLED] = enabled }
    }

    suspend fun setPsiphonRegion(region: String) {
        context.unbarDataStore.edit { it[Keys.PSIPHON_REGION] = validPsiphonRegion(region) }
    }

 // Dead-region fallback, atomic: clear the stored region
 // to Auto only if it is STILL [deadRegion] and Psiphon is
 // still enabled, in the same DataStore edit. A newer tap
 // (another country, or switching Psiphon off) that landed
 // after the stats tick read the old choice can never be
 // overwritten by the fallback. True when it cleared.
    suspend fun clearPsiphonRegionIfDead(deadRegion: String): Boolean {
        var cleared = false
        context.unbarDataStore.edit { prefs ->
            if (prefs[Keys.PSIPHON_ENABLED] == true &&
                validPsiphonRegion(prefs[Keys.PSIPHON_REGION]) == deadRegion &&
                deadRegion.isNotEmpty()
            ) {
                prefs[Keys.PSIPHON_REGION] = ""
                cleared = true
            }
        }
        return cleared
    }

    suspend fun setPsiphonShowOnHome(show: Boolean) {
        context.unbarDataStore.edit { it[Keys.PSIPHON_SHOW_ON_HOME] = show }
    }

 // Last egress regions Psiphon reported; not a user choice, so it
 // stays out of backups. An empty list clears the stored one: a
 // stale country list must not outlive the report that emptied it.
    suspend fun setPsiphonKnownRegions(regions: List<String>) {
        val clean = regions.map { it.trim().uppercase() }
            .filter { it.length == 2 && it.all { c -> c in 'A'..'Z' } }
            .distinct().sorted()
        context.unbarDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.PSIPHON_KNOWN_REGIONS)
            } else {
                val joined = clean.joinToString(",")
                if (prefs[Keys.PSIPHON_KNOWN_REGIONS] != joined) {
                    prefs[Keys.PSIPHON_KNOWN_REGIONS] = joined
                }
            }
        }
    }

    suspend fun setKillSwitch(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.KILL_SWITCH] = enabled }
    }

    suspend fun setShowSpeedsInNotification(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.SHOW_SPEEDS_IN_NOTIFICATION] = enabled }
    }

    suspend fun setDiagnosticLogsEnabled(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.DIAGNOSTIC_LOGS_ENABLED] = enabled }
    }

    suspend fun setTcpMode(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.TCP_MODE] = enabled }
    }

 // resolver scan over UDP only (false, default) or
 // UDP + TCP (true).
    suspend fun setScanUdpTcp(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.SCAN_UDP_TCP] = enabled }
    }

 // MTU 0 = Auto, otherwise 1280/1400/1500.
 // Anything else is stored as Auto (0).
    suspend fun setMtu(mtu: Int) {
        context.unbarDataStore.edit { it[Keys.MTU] = validMtu(mtu) }
    }

 // ISO country code for the Psiphon exit; anything else is
 // "" = Auto/fastest, the default.
    private fun validPsiphonRegion(raw: String?): String {
        val code = raw?.trim()?.uppercase().orEmpty()
        // "" (or "AUTO" in a backup) = Auto/fastest, the default.
        return if (code.length == 2 && code.all { it in 'A'..'Z' }) code else ""
    }

    private fun validMtu(value: Int): Int {
        return if (value == 0 || value == 1280 || value == 1400 || value == 1500) value else 0
    }

 // DNS answer-size cap 0 = Auto,
 // 1232 = manual top size from the first query (guarded fallback),
 // otherwise a stored exact class size (see normalizeMaxAnswer). Anything else
 // is stored as Auto (0).
    suspend fun setMaxAnswer(value: Int) {
        context.unbarDataStore.edit { it[Keys.MAX_ANSWER] = validMaxAnswer(value) }
    }

    suspend fun setSocksConfig(port: Int, username: String, password: String?) {
 // Backstop: a half pair (username without password
 // or the reverse) is never persisted — the core rejects it
 // and either half alone looks protected while it is not.
 // The port still saves; the stored pair is left untouched.
        if (password != null && (username.isBlank() == password.isBlank())) {
            passwordStore.savePassword(password)
        }
 // password == null keeps the stored password: the username then
 // pairs with THAT one, so it is checked against it too (saving a
 // username next to a blank stored password made a half pair).
        val pairedPassword = password ?: passwordStore.getPassword()
        context.unbarDataStore.edit {
            it.putIfChanged(Keys.SOCKS_PORT, port.coerceIn(1024, 65535), effectiveSocksPort(it))
            if (username.isBlank() == pairedPassword.isBlank()) {
                it.putIfChanged(Keys.SOCKS_USERNAME, username.trim(), effectiveSocksUsername(it))
            }
        }
    }

 // Repairs a stored SOCKS half pair (a username without a password,
 // or the reverse), which the core refuses: an install upgraded from
 // 1.0.9 with only a username saved, or a password lost from the
 // encrypted store, used to fail every proxy-mode connect. The lone
 // half is cleared, so the proxy runs as it is shown (no login) and
 // Settings no longer claims a login that never worked. Returns true
 // when it changed anything.
    suspend fun repairSocksHalfPair(): Boolean {
        val password = runCatching { passwordStore.getPassword() }.getOrDefault("")
        var changed = false
        context.unbarDataStore.edit {
            val username = effectiveSocksUsername(it)
            if (username.isNotBlank() && password.isBlank()) {
                it[Keys.SOCKS_USERNAME] = ""
                changed = true
            }
        }
        if (password.isNotBlank() && current().socksUsername.isBlank()) {
            runCatching { passwordStore.savePassword("") }
            changed = true
        }
        return changed
    }

    fun getSocksPassword(): String = passwordStore.getPassword()

    suspend fun setBandwidthLimit(uploadBps: Long, downloadBps: Long) {
        context.unbarDataStore.edit {
            it.putIfChanged(Keys.UPLOAD_LIMIT_BPS, uploadBps.coerceAtLeast(0L), effectiveUploadLimit(it))
            it.putIfChanged(Keys.DOWNLOAD_LIMIT_BPS, downloadBps.coerceAtLeast(0L), effectiveDownloadLimit(it))
        }
    }

    suspend fun setIranGeoBypass(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.IRAN_GEO_BYPASS] = enabled }
    }

    suspend fun setCustomBypassList(items: List<String>) {
        context.unbarDataStore.edit {
            it[Keys.CUSTOM_BYPASS_LIST] = items.map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.joinToString("\n")
        }
    }

    suspend fun setPerAppRouting(mode: PerAppRoutingMode, packages: Set<String>) {
        context.unbarDataStore.edit {
            it.putIfChanged(Keys.PER_APP_MODE, mode.name, effectivePerAppMode(it).name)
            it.putIfChanged(Keys.PER_APP_PACKAGES, packages, effectivePerAppPackages(it))
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
 // Mirror into SharedPreferences synchronously (commit) so the
 // next cold start reads the right locale without a DataStore
 // round-trip; DataStore stays the source for settingsFlow.
        mirrorLanguage(context, language)
        context.unbarDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        mirrorThemeMode(context, themeMode)
        context.unbarDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

 /**
 * (next) Brings the language/theme SharedPreferences mirrors in line
 * with DataStore (the source of truth) once DataStore has loaded.
 * Repairs a mirror frozen on SYSTEM by an old timeout seed, seeds a
 * missing mirror, and makes any DataStore-side change visible to the
 * next cold start. A stored DataStore value always wins; with no
 * DataStore value an existing mirror is left alone (it may hold a
 * choice whose DataStore write was cut off). Writes only when the
 * values differ. Safe on every start.
 */
    suspend fun resyncAppearanceMirrors() {
        val prefs = context.unbarDataStore.data.first()
        val storedLanguage = prefs[Keys.LANGUAGE]?.let { raw ->
            runCatching { enumValueOf<AppLanguage>(raw) }.getOrNull()
        }
        val storedTheme = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { enumValueOf<AppThemeMode>(raw) }.getOrNull()
        }
        val mirroredLanguage = context.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(LANGUAGE_PREFS_KEY, null)
        val mirroredTheme = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(THEME_PREFS_KEY, null)
        val wantLanguage = storedLanguage ?: if (mirroredLanguage == null) AppLanguage.SYSTEM else null
        if (wantLanguage != null && wantLanguage.name != mirroredLanguage) {
            mirrorLanguage(context, wantLanguage)
        }
        val wantTheme = storedTheme ?: if (mirroredTheme == null) AppThemeMode.SYSTEM else null
        if (wantTheme != null && wantTheme.name != mirroredTheme) {
 // AppCompatDelegate (below Android 12) wants the main thread.
            withContext(Dispatchers.Main) { mirrorThemeMode(context, wantTheme) }
        }
    }

 // ---- (next) Backup & restore (data/backup/BackupManager) ----

 // The user's stored choices only: a key the user never changed is
 // absent from the file and is left absent by a restore, so read-time
 // defaults (Auto switch off, Fastest off, ...) are never written as if
 // they were choices. Not here on purpose: the SOCKS and share
 // passwords (Keystore, SocksPasswordStore), the share-password
 // revision, the active server (a device row id; BackupManager keeps
 // it by zone + key), the Iran geo bypass install marker.
    private val backupBooleanKeys = listOf(
        Keys.DISCOVERY_ENABLED, Keys.TCP_MODE, Keys.SCAN_UDP_TCP,
        Keys.SHOW_SPEEDS_IN_NOTIFICATION, Keys.AUTO_FAILOVER, Keys.AUTO_SELECT_ON_CONNECT,
        Keys.KILL_SWITCH, Keys.SHARE_ENABLED, Keys.SHARE_REQUIRE_AUTH,
        Keys.DIAGNOSTIC_LOGS_ENABLED, Keys.IRAN_GEO_BYPASS, Keys.AUTO_UPDATE_SUBSCRIPTIONS,
        Keys.PSIPHON_ENABLED, Keys.PSIPHON_SHOW_ON_HOME
    )
    private val backupIntKeys = listOf(Keys.MTU, Keys.MAX_ANSWER, Keys.SHARE_PORT, Keys.SOCKS_PORT)
    private val backupLongKeys = listOf(Keys.UPLOAD_LIMIT_BPS, Keys.DOWNLOAD_LIMIT_BPS, Keys.IMPORTED_AT_MS)
    private val backupStringKeys = listOf(
        Keys.CONNECTION_MODE, Keys.DISCOVERY_MODE, Keys.CUSTOM_RESOLVERS, Keys.DISCOVERY_COUNTRY,
        Keys.SHARE_USERNAME, Keys.SOCKS_USERNAME, Keys.CUSTOM_BYPASS_LIST, Keys.PER_APP_MODE,
        Keys.LANGUAGE, Keys.THEME_MODE, Keys.IMPORTED_RESOLVERS, Keys.IMPORT_FILE_NAME,
        Keys.PSIPHON_REGION
    )
 // Pre-round-3 resolver fields: exported as their effective Custom
 // list / mode instead, and cleared by a restore.
    private val legacyResolverKeys = listOf(Keys.RESOLVER_MODE, Keys.RESOLVER_POOL, Keys.MANUAL_RESOLVER)

 /** The user's stored settings, keyed by their DataStore names. */
    suspend fun exportBackupSettings(): JsonObject {
        val prefs = context.unbarDataStore.data.first()
        val out = LinkedHashMap<String, JsonElement>()
        for (k in backupBooleanKeys) prefs[k]?.let { out[k.name] = JsonPrimitive(it) }
        for (k in backupIntKeys) prefs[k]?.let { out[k.name] = JsonPrimitive(it) }
        for (k in backupLongKeys) prefs[k]?.let { out[k.name] = JsonPrimitive(it) }
        for (k in backupStringKeys) prefs[k]?.let { out[k.name] = JsonPrimitive(it) }
        prefs[Keys.PER_APP_PACKAGES]?.let { set ->
            out[Keys.PER_APP_PACKAGES.name] = JsonArray(set.sorted().map { JsonPrimitive(it) })
        }
 // A list still only in the legacy fields goes out as Custom.
        if (prefs[Keys.CUSTOM_RESOLVERS] == null) {
            val legacy = effectiveCustomResolvers(prefs)
            if (legacy.isNotEmpty()) out[Keys.CUSTOM_RESOLVERS.name] = JsonPrimitive(legacy.joinToString(","))
        }
        if (prefs[Keys.DISCOVERY_MODE] == null) {
            val mode = effectiveDiscoveryMode(prefs)
            if (mode != DiscoveryMode.BUILTIN) out[Keys.DISCOVERY_MODE.name] = JsonPrimitive(mode.name)
        }
 // A legacy install shows Iran geo bypass off without a stored
 // choice; keep what the user saw.
        if (prefs[Keys.IRAN_GEO_BYPASS] == null && prefs[Keys.IRAN_GEO_BYPASS_LEGACY_OFF] == true) {
            out[Keys.IRAN_GEO_BYPASS.name] = JsonPrimitive(false)
        }
        return JsonObject(out)
    }

 /**
 * Replaces the user's settings with a backup's: every backup key is
 * cleared, then the file's valid values are written (clamped and
 * checked like the setters do). Unknown names and wrong types are
 * ignored. Language/theme mirrors follow, so the next cold start uses
 * the restored ones.
 */
    suspend fun restoreBackupSettings(values: JsonObject) {
 // This device's SOCKS username before the restore: its password
 // (never in the file) is kept only when the restored username is
 // the same one (see the SOCKS step at the end).
        val previousSocksUsername = current().socksUsername.trim()
        fun prim(name: String): JsonPrimitive? = values[name] as? JsonPrimitive
        fun bool(name: String): Boolean? = prim(name)?.takeIf { !it.isString }?.booleanOrNull
        fun int(name: String): Int? = prim(name)?.takeIf { !it.isString }?.intOrNull
        fun long(name: String): Long? = prim(name)?.takeIf { !it.isString }?.longOrNull
        fun str(name: String): String? = prim(name)?.takeIf { it.isString }?.content
        context.unbarDataStore.edit { prefs ->
            backupBooleanKeys.forEach { prefs.remove(it) }
            backupIntKeys.forEach { prefs.remove(it) }
            backupLongKeys.forEach { prefs.remove(it) }
            backupStringKeys.forEach { prefs.remove(it) }
            legacyResolverKeys.forEach { prefs.remove(it) }
            prefs.remove(Keys.PER_APP_PACKAGES)
 // Not backup keys, but restore must not leave them
 // describing the pre-restore install:
 // - the active server (BackupManager re-sets it from
 //   the file's zone+key when it matches; an unmatched or
 //   absent one must not keep the old selection);
 // - the known Psiphon regions (a report from before
 //   the restore, for a choice the file may not hold);
 // - the legacy geo-bypass marker (the file carries the
 //   explicit choice, or its absence means the fresh
 //   default — a leftover marker would flip it off).
            prefs.remove(Keys.ACTIVE_SERVER_ID)
            prefs.remove(Keys.PSIPHON_KNOWN_REGIONS)
            prefs.remove(Keys.IRAN_GEO_BYPASS_LEGACY_OFF)

            for (k in backupBooleanKeys) bool(k.name)?.let { prefs[k] = it }

            int(Keys.MTU.name)?.let { prefs[Keys.MTU] = validMtu(it) }
            int(Keys.MAX_ANSWER.name)?.let { prefs[Keys.MAX_ANSWER] = validMaxAnswer(it) }
            int(Keys.SHARE_PORT.name)?.let { prefs[Keys.SHARE_PORT] = it.coerceIn(1024, 65535) }
            int(Keys.SOCKS_PORT.name)?.let { prefs[Keys.SOCKS_PORT] = it.coerceIn(1024, 65535) }

            for (k in backupLongKeys) long(k.name)?.let { prefs[k] = it.coerceAtLeast(0L) }

            str(Keys.CONNECTION_MODE.name)?.takeIf { isEnumName<ConnectionMode>(it) }
                ?.let { prefs[Keys.CONNECTION_MODE] = it }
            str(Keys.DISCOVERY_MODE.name)?.takeIf { isEnumName<DiscoveryMode>(it) }
                ?.let { prefs[Keys.DISCOVERY_MODE] = it }
            str(Keys.PER_APP_MODE.name)?.takeIf { isEnumName<PerAppRoutingMode>(it) }
                ?.let { prefs[Keys.PER_APP_MODE] = it }
            str(Keys.LANGUAGE.name)?.takeIf { isEnumName<AppLanguage>(it) }
                ?.let { prefs[Keys.LANGUAGE] = it }
            str(Keys.THEME_MODE.name)?.takeIf { isEnumName<AppThemeMode>(it) }
                ?.let { prefs[Keys.THEME_MODE] = it }
            str(Keys.CUSTOM_RESOLVERS.name)?.let {
                prefs[Keys.CUSTOM_RESOLVERS] = normalizeResolvers(it).joinToString(",")
            }
            str(Keys.IMPORTED_RESOLVERS.name)?.let {
                prefs[Keys.IMPORTED_RESOLVERS] = normalizeResolvers(it).joinToString(",")
            }
            str(Keys.IMPORT_FILE_NAME.name)?.let { prefs[Keys.IMPORT_FILE_NAME] = it.trim().take(255) }
            str(Keys.DISCOVERY_COUNTRY.name)?.let {
                prefs[Keys.DISCOVERY_COUNTRY] = it.trim().uppercase().take(8).ifBlank { "IR" }
            }
            str(Keys.SHARE_USERNAME.name)?.takeIf { ShareCredentials.validUsername(it) }
                ?.let { prefs[Keys.SHARE_USERNAME] = it }
            str(Keys.SOCKS_USERNAME.name)?.let { prefs[Keys.SOCKS_USERNAME] = it.trim().take(255) }
            str(Keys.PSIPHON_REGION.name)?.let { prefs[Keys.PSIPHON_REGION] = validPsiphonRegion(it) }
            str(Keys.CUSTOM_BYPASS_LIST.name)?.let { raw ->
                prefs[Keys.CUSTOM_BYPASS_LIST] = raw.split('\n').map { it.trim() }
                    .filter { it.isNotEmpty() && it.length <= 253 }.take(5000).joinToString("\n")
            }
            (values[Keys.PER_APP_PACKAGES.name] as? JsonArray)?.let { arr ->
                val packageName = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*$")
                prefs[Keys.PER_APP_PACKAGES] = arr
                    .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }
                    .filter { it.length <= 255 && packageName.matches(it) }
                    .take(5000)
                    .toSet()
            }
        }
 // The SOCKS password is never in the file. A restored username
 // that matches this device's keeps this device's password (the
 // same login). A different (or blank) username must not pair with
 // the old password (a pair neither install ever had), and must not
 // stay alone either: the core refuses a half pair, so every
 // proxy-mode connect failed until the user noticed. Clear both;
 // the proxy runs without a login and Settings shows it so.
        val restoredSocksUsername = current().socksUsername.trim()
        val keepPassword = restoredSocksUsername.isNotEmpty() &&
            restoredSocksUsername == previousSocksUsername &&
            runCatching { passwordStore.getPassword() }.getOrDefault("").isNotBlank()
        if (!keepPassword) {
            runCatching { passwordStore.savePassword("") }
            if (restoredSocksUsername.isNotEmpty()) {
                context.unbarDataStore.edit { it[Keys.SOCKS_USERNAME] = "" }
            }
        }
        val restored = current()
        mirrorLanguage(context, restored.language)
 // AppCompatDelegate (below Android 12) wants the main thread.
        withContext(Dispatchers.Main) { mirrorThemeMode(context, restored.themeMode) }
    }

    private inline fun <reified T : Enum<T>> isEnumName(raw: String): Boolean =
        runCatching { enumValueOf<T>(raw) }.isSuccess

    suspend fun setAutoUpdateSubscriptions(enabled: Boolean) {
        context.unbarDataStore.edit { it[Keys.AUTO_UPDATE_SUBSCRIPTIONS] = enabled }
    }

 // DNS answer-size cap. Soar only works in answer-size
 // classes of 512+48k bytes (512, 560, ... 1184, 1232) and floors
 // any other value to its class, so the manual choices are class
 // boundaries; selectable chips are Auto (0) / 512 / 1232. Auto probes
 // from 512 up to 1232; manual 1232 starts at the top size and
 // only steps down if large answers are dropped. Legacy values
 // are migrated: 768 -> 752 and 1024 -> 992 (what Soar actually
 // used for them). Any other class boundary up to 1232 is kept as
 // is; anything else reads back as Auto.
    private fun validMaxAnswer(value: Int): Int = normalizeMaxAnswer(value)

 // persist the migration once, so the stored value
 // matches what the UI shows (the read path already normalizes).
    suspend fun migrateMaxAnswer() {
        context.unbarDataStore.edit { prefs ->
            val stored = prefs[Keys.MAX_ANSWER] ?: return@edit
            val normalized = normalizeMaxAnswer(stored)
            if (normalized != stored) prefs[Keys.MAX_ANSWER] = normalized
        }
    }

 /**
 * Default migration for Iran geo bypass, run once by the upgrade
 * runner (never on a fresh install). A fresh install reads the
 * default (on). An install that already had settings from before
 * this option existed, and never stored a choice, keeps its old
 * implicit off.
 *
 * (next) It no longer writes iran_geo_bypass itself: the old code
 * stored the resolved default on every start, which made it look
 * exactly like a user choice, so the default could never change
 * again. Now only an install-origin marker is written, and only
 * for those legacy installs; iran_geo_bypass stays absent until
 * the user taps the switch. A stored value (the user's, or one an
 * older version stored) is always kept. Idempotent.
 */
    suspend fun migrateIranGeoBypassDefault() {
        context.unbarDataStore.edit { prefs ->
            if (prefs[Keys.IRAN_GEO_BYPASS] == null &&
                prefs[Keys.IRAN_GEO_BYPASS_LEGACY_OFF] == null &&
                hasExistingSettings(prefs.asMap().keys)
            ) {
                prefs[Keys.IRAN_GEO_BYPASS_LEGACY_OFF] = true
            }
        }
    }

    private fun parseLineList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n', ',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}

/** (next) List sizes in a backup, for the restore confirm dialog. */
data class BackupListCounts(
    val customResolvers: Int = 0,
    val importedResolvers: Int = 0,
    val bypassDomains: Int = 0,
    val perAppApps: Int = 0
)

/**
 * Normalizes resolver input to the standard comma-separated form
 * ("1.1.1.1:53,8.8.8.8:53"), whatever format it was typed in: lines,
 * commas, spaces or semicolons as separators; a missing port becomes
 * :53; extra spaces, symbols and letters are stripped. Entries that are
 * not a valid IPv4 address with an optional port are dropped.
 *
 * Dot-as-separator a dot between two complete IPv4
 * addresses separates them — "1.1.1.1.8.8.8.8" becomes two
 * resolvers, "1.1.1.1:53.8.8.8.8" too, and a chain splits at every
 * such dot. A trailing dot after the last IP is dropped, so
 * "1.1.1.1. 8.8.8.8" becomes "1.1.1.1:53, 8.8.8.8:53". The rule
 * applies ONLY when both sides of the dot are a complete IPv4;
 * dots inside an address are untouched, and an incomplete
 * right-hand side ("1.1.1.1.8.8.8") is not split — the whole token
 * is dropped as invalid instead.
 */
fun normalizeResolvers(raw: String): List<String> {
    return splitResolverTokens(raw)
        .mapNotNull { cleanResolverToken(it) }
        .distinct()
}

// expandedResolverCount how many addresses the raw
// input expands to — the number the scan will actually probe.
// Mirrors the Go core's expandResolverEntries: a CIDR range
// counts as 2^(32-prefix) addresses, a plain IP as 1; a range
// larger than /20 (>4096 addresses) is skipped by the core and
// counts as 0 here too. Capped at 5000 (the core's cap).
// The Custom field's count used to count TOKENS (a /24 showed
// "1 resolvers"), which read as "one IP" — now it shows the
// real expanded count.
// an IPv6 range counts 2^(128-prefix), with the
// same /20-sized (4096-address) cap as IPv4 — i.e. /116 or narrower.
fun expandedResolverCount(raw: String): Int {
    var total = 0
    for (token in normalizeResolvers(raw)) {
        if (!token.contains('/')) {
            total += 1
        } else {
            val prefix = token.substringAfter('/').toIntOrNull() ?: continue
            val hostBits = resolverRangeBits(token) - prefix
            if (hostBits > 12) continue // skipped by the core
            total += 1 shl hostBits
        }
        if (total >= 5000) return 5000
    }
    return total
}

// address size in bits of a normalized range token:
// 128 for an IPv6 range ("2001:db8::/120"), 32 for IPv4.
private fun resolverRangeBits(token: String): Int =
    if (token.substringBefore('/').contains(':')) 128 else 32

// oversizeResolverRanges the CIDR ranges in the raw
// input that are too large to scan (>4096 addresses, prefix
// < 20) — the core skips them silently, so the UI warns
// instead of letting the user wonder why the range never
// scans. Returns the original tokens (e.g. "2.188.21.0/0").
fun oversizeResolverRanges(raw: String): List<String> {
    return splitResolverTokens(raw).mapNotNull { token ->
        if (!token.contains('/')) return@mapNotNull null
        val cleaned = cleanResolverToken(token) ?: return@mapNotNull null
        val prefix = cleaned.substringAfter('/').toIntOrNull() ?: return@mapNotNull null
        if (resolverRangeBits(cleaned) - prefix > 12) cleaned else null
    }.distinct()
}

// A dot joining two complete IPv4 addresses (the first may carry a
// port: "1.1.1.1:53.8.8.8.8"). Replaced with a comma, repeatedly, so
// chains ("1.1.1.1.8.8.8.8.9.9.9.9") split at every dot.
private val IPV4_DOT_IPV4 = Regex("""((?:\d{1,3}\.){3}\d{1,3}(?::\d{1,5})?)\.((?:\d{1,3}\.){3}\d{1,3})""")

private fun splitDotSeparatedIps(raw: String): String {
    var out = raw
    while (true) {
        val replaced = IPV4_DOT_IPV4.replace(out) { m -> "${m.groupValues[1]},${m.groupValues[2]}" }
        if (replaced == out) return out
        out = replaced
    }
}

private fun splitResolverTokens(raw: String): List<String> {
 // Persian/Arabic digits and separators become their
 // ASCII forms first, and dash ranges ("a.b.c.d-a.b.c.e") turn
 // into the exact CIDR blocks that cover them, so typed text and
 // imported files read the same way.
    val prepared = expandDashRanges(asciiResolverText(raw))
    return splitDotSeparatedIps(prepared).split(',', ';', '\n', '\r', '\t', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}

// Persian (U+06F0..06F9) and Arabic-Indic (U+0660..0669)
// digits -> ASCII; Persian comma / semicolon / full stop and the
// zero-width joiners Persian keyboards insert -> ASCII or removed.
internal fun asciiResolverText(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        when (ch) {
            in '\u06F0'..'\u06F9' -> sb.append('0' + (ch - '\u06F0'))
            in '\u0660'..'\u0669' -> sb.append('0' + (ch - '\u0660'))
            '\u060C' -> sb.append(',')
            '\u061B' -> sb.append(';')
            '\u06D4' -> sb.append('.')
            '\u066B' -> sb.append('.')
            '\u200C', '\u200D', '\u200E', '\u200F', '\uFEFF' -> Unit
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

private val DASH_RANGE = Regex("""(?<![\d.])(\d{1,3}(?:\.\d{1,3}){3})\s*[-\u2013\u2014]\s*(\d{1,3}(?:\.\d{1,3}){3})(?![\d.])""")

// "2.188.21.1-2.188.21.254" -> the minimal CIDR blocks
// covering exactly that range ("2.188.21.1/32,2.188.21.2/31,...").
// A reversed range is swapped; an invalid address leaves the text
// as-is so it is reported as ignored.
internal fun expandDashRanges(raw: String): String {
    if (!raw.contains('-') && !raw.contains('\u2013') && !raw.contains('\u2014')) return raw
    return DASH_RANGE.replace(raw) { m ->
        val a = canonicalIpv4(m.groupValues[1])?.let { ipv4ToLong(it) }
        val b = canonicalIpv4(m.groupValues[2])?.let { ipv4ToLong(it) }
        if (a == null || b == null) m.value
        else rangeToCidrs(minOf(a, b), maxOf(a, b)).joinToString(",")
    }
}

// an IPv4 address in canonical form, or null. Leading
// zeros are dropped ("010.001.2.3" -> "10.1.2.3") instead of the
// whole entry being rejected.
internal fun canonicalIpv4(ip: String): String? {
    val octets = ip.split('.')
    if (octets.size != 4) return null
    val out = ArrayList<Int>(4)
    for (o in octets) {
        if (o.isEmpty() || o.length > 3 || !o.all { it in '0'..'9' }) return null
        val n = o.toInt()
        if (n !in 0..255) return null
        out.add(n)
    }
    return out.joinToString(".")
}

internal fun ipv4ToLong(ip: String): Long {
    val p = ip.split('.')
    return (p[0].toLong() shl 24) or (p[1].toLong() shl 16) or (p[2].toLong() shl 8) or p[3].toLong()
}

internal fun longToIpv4(v: Long): String =
    "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"

internal fun rangeToCidrs(start: Long, end: Long): List<String> {
    val out = ArrayList<String>()
    var cur = start
    while (cur <= end) {
        var size = if (cur == 0L) 32 else java.lang.Long.numberOfTrailingZeros(cur).coerceAtMost(32)
        while (size > 0 && cur + (1L shl size) - 1 > end) size--
        out.add("${longToIpv4(cur)}/${32 - size}")
        cur += 1L shl size
        if (out.size > 64) break // pathological input; never expected
    }
    return out
}

// One token -> "ip:port", or a CIDR range "ip/prefix" passed
// through unchanged, or null when it is neither a valid IPv4 with
// an optional port nor a valid CIDR range. Plain IPs keep only
// digits, dots and colons — strips spaces, symbols and stray
// letters — and drop a stray dot at either end ("1.1.1.1." ->
// "1.1.1.1"). A CIDR range ("2.188.21.0/24", an older build) is validated
// (IPv4 + prefix 0-32, no leading zeros, no port) and returned
// as-is — the Go core expands it to every address in the range
// (each with :53) when scanning/connecting.

// a token that looks like IPv6 (starts with "[" or
// has two or more ":") is cleaned by cleanIpv6ResolverToken instead:
// "2001:db8::1", "[2001:db8::1]" and "[2001:db8::1]:53" become
// "[2001:db8::1]:53" (canonical RFC 5952 form, bracketed, the form the
// Go core and the Soar client accept), and "2001:db8::/120" a range
// with its host bits cleared. IPv4 handling is unchanged.
private fun cleanResolverToken(token: String): String? {
    val trimmed = token.trim()
    if (trimmed.startsWith('[') || trimmed.count { it == ':' } >= 2) {
        return cleanIpv6ResolverToken(trimmed)
    }
    if (trimmed.contains('/')) {
        val cidrParts = trimmed.split('/')
        if (cidrParts.size != 2) return null
        val ip = canonicalIpv4(cidrParts[0].filter { it in '0'..'9' || it == '.' }.trim('.')) ?: return null
        val prefix = cidrParts[1].trim()
 // Prefix must be a plain 0-32 number, no port.
        if (prefix.isEmpty() || prefix.length > 2 || !prefix.all { it in '0'..'9' }) return null
        val prefixNum = prefix.toIntOrNull() ?: return null
        if (prefixNum !in 0..32) return null
 // host bits set ("5.200.14.7/24") -> the range's
 // network address ("5.200.14.0/24"), the range the user meant.
        return "${cidrNetwork(ip, prefixNum)}/$prefixNum"
    }
    val cleaned = token.filter { it in '0'..'9' || it == '.' || it == ':' }.trim('.')
    if (cleaned.isBlank()) return null
    val parts = cleaned.split(':')
    val ip = canonicalIpv4(parts.getOrNull(0).orEmpty()) ?: return null
    val port = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "53"
    val portNum = port.toIntOrNull() ?: return null
    if (portNum !in 1..65535) return null
    return "$ip:$portNum"
}

// IPv6 resolver token -> "[addr]:port" or "addr/prefix",
// or null. No zone (a user-typed resolver never needs one).
private fun cleanIpv6ResolverToken(t: String): String? {
    if (t.contains('/')) {
        val parts = t.split('/')
        if (parts.size != 2) return null
        val groups = parseIpv6Groups(parts[0].trim().removePrefix("[").removeSuffix("]")) ?: return null
        val p = parts[1].trim()
        if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
        val prefix = p.toInt()
        if (prefix !in 0..128) return null
        return "${formatIpv6(cidrNetworkIpv6(groups, prefix))}/$prefix"
    }
    var host = t
    var port = 53
    if (t.startsWith('[')) {
        val close = t.indexOf(']')
        if (close < 0) return null
        host = t.substring(1, close)
        val rest = t.substring(close + 1)
        if (rest.isNotEmpty()) {
            if (!rest.startsWith(':')) return null
            val ps = rest.substring(1)
            if (ps.isEmpty() || ps.length > 5 || !ps.all { it in '0'..'9' }) return null
            port = ps.toInt()
            if (port !in 1..65535) return null
        }
    }
    val canon = canonicalIpv6(host) ?: return null
    return "[$canon]:$port"
}

// An IPv6 address in canonical RFC 5952 form
// ("2001:db8::1"), or null. Accepts "::" compression and an IPv4 tail
// ("::ffff:1.2.3.4"); no brackets, no zone. Parsed by hand on purpose:
// InetAddress.getByName would fall back to a DNS lookup for text that
// is not a literal.
internal fun canonicalIpv6(ip: String): String? {
    val groups = parseIpv6Groups(ip) ?: return null
    return formatIpv6(groups)
}

// The eight 16-bit groups of an IPv6 address, or null.
internal fun parseIpv6Groups(raw: String): IntArray? {
    var text = raw.trim().lowercase()
    if (!text.contains(':')) return null
    for (ch in text) {
        if (!(ch in '0'..'9' || ch in 'a'..'f' || ch == ':' || ch == '.')) return null
    }
 // An IPv4 tail ("::ffff:1.2.3.4") becomes two hex groups.
    val lastColon = text.lastIndexOf(':')
    val after = text.substring(lastColon + 1)
    if (after.contains('.')) {
        val v4 = canonicalIpv4(after) ?: return null
        val n = ipv4ToLong(v4)
        text = text.substring(0, lastColon + 1) +
            java.lang.Long.toHexString((n shr 16) and 0xFFFF) + ":" +
            java.lang.Long.toHexString(n and 0xFFFF)
    }
    val dbl = text.indexOf("::")
    if (dbl >= 0 && dbl != text.lastIndexOf("::")) return null
    val groups = ArrayList<Int>(8)
    if (dbl >= 0) {
        val head = ipv6GroupList(text.substring(0, dbl)) ?: return null
        val tail = ipv6GroupList(text.substring(dbl + 2)) ?: return null
        val missing = 8 - head.size - tail.size
        if (missing < 1) return null
        groups.addAll(head)
        repeat(missing) { groups.add(0) }
        groups.addAll(tail)
    } else {
        val all = ipv6GroupList(text) ?: return null
        if (all.size != 8) return null
        groups.addAll(all)
    }
    return groups.toIntArray()
}

// "1:db8:0" -> [1, 0xdb8, 0]; "" -> []; null for an empty or >4-digit group.
private fun ipv6GroupList(part: String): List<Int>? {
    if (part.isEmpty()) return emptyList()
    val out = ArrayList<Int>()
    for (g in part.split(':')) {
        if (g.isEmpty() || g.length > 4) return null
        out.add(g.toIntOrNull(16) ?: return null)
    }
    return out
}

// RFC 5952: lower-case hex, no leading zeros, the longest run of two or
// more zero groups (the first one on a tie) written as "::".
internal fun formatIpv6(g: IntArray): String {
    var bestStart = -1
    var bestLen = 0
    var i = 0
    while (i < 8) {
        if (g[i] == 0) {
            var j = i
            while (j < 8 && g[j] == 0) j++
            if (j - i >= 2 && j - i > bestLen) {
                bestStart = i
                bestLen = j - i
            }
            i = j
        } else {
            i++
        }
    }
    val sb = StringBuilder()
    i = 0
    while (i < 8) {
        if (i == bestStart) {
            sb.append("::")
            i += bestLen
            continue
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] != ':') sb.append(':')
        sb.append(Integer.toHexString(g[i]))
        i++
    }
    return sb.toString()
}

// The network address of an IPv6 range: host bits past prefix cleared.
internal fun cidrNetworkIpv6(groups: IntArray, prefix: Int): IntArray {
    val out = IntArray(8)
    for (k in 0 until 8) {
        val bitsLeft = prefix - k * 16
        val mask = when {
            bitsLeft >= 16 -> 0xFFFF
            bitsLeft <= 0 -> 0
            else -> (0xFFFF shl (16 - bitsLeft)) and 0xFFFF
        }
        out[k] = groups[k] and mask
    }
    return out
}

internal fun cidrNetwork(ip: String, prefix: Int): String {
    val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
    return longToIpv4(ipv4ToLong(ip) and mask)
}

/**
 * The resolver entries the user typed that normalization DROPS
 * (B5, an older build): hostnames and malformed addresses are not valid
 * resolvers, so they are ignored. (: IPv6 addresses and
 * ranges are accepted now, see cleanResolverToken.) Returns
 * the ORIGINAL tokens (what the user typed), so the Settings screen
 * can show them as a warning instead of dropping them silently.
 */
fun droppedResolverTokens(raw: String): List<String> {
    return splitResolverTokens(raw)
        .filter { cleanResolverToken(it) == null }
        .distinct()
}

// DNS answer-size cap normalization, shared by the read path, the
// setter and the one-time migration. Mirrors the core's
// normalizeMaxAnswer: 1232 is the distinct manual top size, above
// 1232 reads back as Auto.
// Selectable chips only: Auto (0, separate) / 512 / 1232. A stored
// exact/legacy value (e.g. 752, 992, or a network-test size) is kept
// and shown as its own selected chip until another option is tapped.
val MANUAL_MAX_ANSWER_OPTIONS = listOf(512, 1232)

fun normalizeMaxAnswer(value: Int): Int = when {
    value == 0 -> 0
    value == 768 -> 752
    value == 1024 -> 992
    value > 1232 -> 0
    value >= 512 && (value - 512) % 48 == 0 -> value
    else -> 0
}

// Rules for the shared proxy's own username and password.
// ASCII only, so every client (Telegram links, socks5:// URIs, HTTP Basic,
// TV and router proxy fields) accepts them unchanged; no colon in the
// username (HTTP Basic splits on it); RFC 1929 allows at most 255 bytes,
// 64 is plenty to type.
object ShareCredentials {
    const val DEFAULT_USERNAME = "unbar"
    const val MIN_PASSWORD = 8
    const val MAX_LEN = 64

    private val USER_RE = Regex("^[A-Za-z0-9._-]{1,64}$")
    private val PASS_RE = Regex("^[\\x21-\\x7E]{8,64}$") // printable ASCII, no spaces

    fun validUsername(s: String) = USER_RE.matches(s)
    fun validPassword(s: String) = PASS_RE.matches(s)
}


/**
 * Iran geo bypass is on when there is no stored choice, unless the
 * upgrade runner marked this as a legacy install (settings from before
 * the option existed: implicit off). An explicit stored true or false
 * always wins. (next) The default is read-time only, never written.
 */
internal fun resolveIranGeoBypass(
    stored: Boolean?,
    legacyInstallDefaultOff: Boolean
): Boolean = stored ?: !legacyInstallDefaultOff

/**
 * The share-password revision is written automatically on first
 * start, so it alone does not prove an existing install. Any other
 * stored setting does.
 */
internal fun hasExistingSettings(keys: Set<Preferences.Key<*>>): Boolean =
    keys.any { it.name != "share_password_rev" }
