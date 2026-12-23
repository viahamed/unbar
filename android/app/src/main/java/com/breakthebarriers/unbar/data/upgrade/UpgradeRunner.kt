package com.breakthebarriers.unbar.data.upgrade

import android.content.Context
import com.breakthebarriers.unbar.AppContainer
import com.breakthebarriers.unbar.BuildConfig
import com.breakthebarriers.unbar.data.datastore.ResolverHealthStore
import com.breakthebarriers.unbar.data.update.AppUpdateChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * (next) Versioned upgrade runner. Installing a new version over an old
 * one must behave like the new version without Clear data, while every
 * piece of user data (servers, subscriptions, the Room database, theme,
 * language and every setting the user chose) is kept.
 *
 * A small SharedPreferences file remembers the versionCode whose
 * upgrade steps last completed ([KEY_LAST_VERSION]). On each start:
 * - Fresh install (no stored version and none of the app's own data
 *   files on disk): the current versionCode is recorded at once in
 *   [prepare] and no step runs.
 * - Otherwise every step whose version is in (stored, current] runs in
 *   order. The current version is recorded only when all of them
 *   succeeded; on a failure nothing is recorded and the remaining steps
 *   run again on the next start, so every step must be idempotent.
 * - An install from before this runner existed (data on disk, no stored
 *   version) counts as version 0: the legacy baseline steps run too.
 *
 * [prepare] runs synchronously at the very start of
 * Application.onCreate, before anything touches stored data. [run] runs
 * on a background thread right after the container is built; the
 * splash gate (MainViewModel.isReady), the VPN service's connect path
 * and the resolver-pool preload wait for [done] (see [awaitDone]).
 */
object UpgradeRunner {
    private const val PREFS = "app_upgrade"
    private const val KEY_LAST_VERSION = "last_version_code"
    // versionCode of the last process start, written in prepare(). Used
    // to tell that the previous run was another build (crash reports).
    private const val KEY_LAST_STARTED = "last_started_version_code"
    private const val NO_VERSION = -1

    /** Pseudo version of the steps every pre-runner install still needs. */
    const val VERSION_LEGACY_BASELINE = 1

    /**
     * First versionCode after 1.0.7 (121). Steps keyed to it run once
     * when an install moves from 121 (or older) to any later version.
     */
    const val VERSION_AFTER_1_0_7 = 122

    /**
     * 1.0.8-beta2. 1.0.8-beta1 (122) could save a connected session's
     * resolvers into the pool of another tab (Import, Custom, Network);
     * installs that ran 122 drop their pools once more.
     */
    const val VERSION_1_0_8_BETA2 = 123

    private class Step(
        val version: Int,
        val name: String,
        val action: suspend (Context, AppContainer) -> Unit
    )

    // Ordered. Keep every step idempotent (see the class comment).
    private val steps: List<Step> = listOf(
        // --- Baseline: the old cold-start migrations, which used to run
        // on every start; now once, for installs from before the runner.
        Step(VERSION_LEGACY_BASELINE, "iran_geo_bypass legacy default") { _, c ->
            c.settingsRepository.migrateIranGeoBypassDefault()
        },
        // Stored DNS answer size legacy 768/1024 -> 752/992; 1232 stays manual.
        Step(VERSION_LEGACY_BASELINE, "max_answer normalize") { _, c ->
            c.settingsRepository.migrateMaxAnswer()
        },
        // (1.0.5-beta5, 11c): saved per-network 512 -> Auto, once (own flag).
        Step(VERSION_LEGACY_BASELINE, "per-network 512 to Auto") { _, c ->
            c.tunnelManager.networkSettings.migrate512ToAuto()
        },
        // --- After 1.0.7 (121).
        // Remembered resolver pools were vetted by the old scan logic and
        // stay "fresh" for 7 days; drop them so the next connect scans
        // and vets with the new logic. User settings are untouched.
        Step(VERSION_AFTER_1_0_7, "clear remembered resolver pools") { ctx, _ ->
            ResolverHealthStore(ctx.applicationContext).clearAllPools()
        },
        // The update APK that installed this version (or an older one)
        // is still in the download folder; it is useless now.
        Step(VERSION_AFTER_1_0_7, "delete leftover update APK") { ctx, _ ->
            AppUpdateChecker.deleteAllDownloadedApks(ctx.applicationContext)
        },
        // --- 1.0.8-beta2 (123): pools mixed across tabs by beta1.
        Step(VERSION_1_0_8_BETA2, "clear resolver pools mixed by 1.0.8-beta1") { ctx, _ ->
            ResolverHealthStore(ctx.applicationContext).clearAllPools()
        }
    )

    private val _done = MutableStateFlow(false)

    /** True once this process's upgrade run has finished (success or not). */
    val done: StateFlow<Boolean> = _done.asStateFlow()

    private val runMutex = Mutex()

    /** What [prepare] found about this start. */
    data class StartInfo(
        val freshInstall: Boolean,
        /** The previous process start was another versionCode (an update). */
        val previousRunOtherVersion: Boolean
    )

    /**
     * Synchronous, cheap; call first in Application.onCreate (after the
     * crash handler), before any code reads or seeds stored data. Decides
     * fresh install vs existing install from files on disk and records a
     * fresh install's version immediately, so a crash later in the first
     * start can never make it look like an upgrade.
     */
    fun prepare(context: Context): StartInfo {
        val current = BuildConfig.VERSION_CODE
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getInt(KEY_LAST_VERSION, NO_VERSION)
        val lastStarted = prefs.getInt(KEY_LAST_STARTED, NO_VERSION)
        val fresh = stored == NO_VERSION && !hasExistingData(context)
        val editor = prefs.edit().putInt(KEY_LAST_STARTED, current)
        if (fresh) editor.putInt(KEY_LAST_VERSION, current)
        editor.commit()
        val otherVersion = !fresh && lastStarted != current
        return StartInfo(freshInstall = fresh, previousRunOtherVersion = otherVersion)
    }

    /**
     * Runs the pending steps once per process. Concurrent or later calls
     * (e.g. the package-replaced receiver) wait for the first one and
     * return. Never throws; always ends with [done] = true.
     */
    suspend fun run(context: Context, container: AppContainer) {
        runMutex.withLock {
            if (_done.value) return
            try {
                runSteps(context, container)
            } catch (e: Exception) {
                runCatching { container.logStore.error("Upgrade", "Upgrade run failed: ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                _done.value = true
            }
        }
    }

    private suspend fun runSteps(context: Context, container: AppContainer) {
        val current = BuildConfig.VERSION_CODE
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getInt(KEY_LAST_VERSION, NO_VERSION)
        // No stored version here means data from before the runner
        // existed (prepare() already stamped a fresh install).
        val from = if (stored == NO_VERSION) 0 else stored
        if (from == current) return
        if (from > current) {
            // Downgrade (adb install -d): run nothing, but record the
            // lower version so the steps run again on the next upgrade.
            prefs.edit().putInt(KEY_LAST_VERSION, current).commit()
            return
        }
        for (step in steps) {
            if (step.version <= from || step.version > current) continue
            val result = runCatching { step.action(context, container) }
            if (result.isFailure) {
                val err = result.exceptionOrNull()
                runCatching {
                    container.logStore.error(
                        "Upgrade",
                        "Step '${step.name}' failed: ${err?.message ?: err?.javaClass?.simpleName}; retrying next start"
                    )
                }
                // Version not recorded: this and the later steps run
                // again on the next start.
                return
            }
        }
        prefs.edit().putInt(KEY_LAST_VERSION, current).commit()
    }

    /**
     * Waits until this process's upgrade run has finished, at most
     * [timeoutMs] (a stuck run must never block a connect for good).
     */
    suspend fun awaitDone(timeoutMs: Long = 10_000L) {
        if (_done.value) return
        withTimeoutOrNull(timeoutMs) { _done.first { it } }
    }

    /**
     * Any of the app's own stored data on disk: the settings or resolver
     * DataStore files, the Room database, or one of the app's own
     * SharedPreferences files. Library files (WorkManager, Glance,
     * profile installer) are deliberately not looked at: some of them
     * are created before Application.onCreate even on a fresh install.
     */
    private fun hasExistingData(context: Context): Boolean {
        val files = context.filesDir
        val sharedPrefs = File(context.applicationInfo.dataDir, "shared_prefs")
        val candidates = listOf(
            File(files, "datastore/unbar_settings.preferences_pb"),
            File(files, "datastore/resolver_health.preferences_pb"),
            context.getDatabasePath("unbar_database"),
            File(sharedPrefs, "unbar_language.xml"),
            File(sharedPrefs, "unbar_theme.xml"),
            File(sharedPrefs, "network_settings.xml"),
            File(sharedPrefs, "network_identity.xml"),
            File(sharedPrefs, "unbar_secure_socks.xml")
        )
        return candidates.any { runCatching { it.exists() }.getOrDefault(false) }
    }
}
