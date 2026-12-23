package com.breakthebarriers.unbar.data.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import com.breakthebarriers.unbar.data.tunnel.TunnelHttp
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Checks GitHub Releases for a newer build of the app, and downloads
 * + installs it when the user asks. No account, no sign-in: the public
 * releases endpoint is enough, and the check only runs when the user
 * taps "Check for update" — never on its own, never in a loop.
 *
 * The download goes through DownloadManager into the app's own
 * external files dir, and the install goes through the package
 * installer via FileProvider (see res/xml/file_paths.xml). The
 * release APK is signed with the release key, so it installs over
 * the previous release build.
 *
 * (1.0.4, M7): an update is only offered when the release publishes
 * a SHA-256 for its APK — from the "<apk>.sha256" release asset
 * (the CI publishes one per APK) or from the release notes — and
 * the downloaded file is verified against that hash, plus its
 * package name and version, before the installer ever opens. A
 * release with no published hash is reported as a failure (fail
 * closed), never installed unverified.
 */
data class ReleaseInfo(
    val tag: String,
    /** Tag without the leading "v" — the version shown to the user. */
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    /** Expected SHA-256 of the APK (lowercase hex); "" when unknown. */
    val sha256: String = "",
    /** Download URL of the "<apk>.sha256" asset; "" when the release has none. */
    val sha256Url: String = ""
)

enum class UpdateFailureKind {
    NETWORK,
    BAD_RESPONSE,
    NO_APK,
    /** The release publishes no SHA-256 for its APK — fail closed, do not install. */
    NO_HASH
}

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class Available(val release: ReleaseInfo) : UpdateCheckResult
    data class Failed(val kind: UpdateFailureKind) : UpdateCheckResult
}

object AppUpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/viahamed/unbar/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 5
    private const val MAX_BODY_CHARS = 512 * 1024
    private const val MAX_NOTES_CHARS = 5000
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    /**
     * Fetches the latest release and compares it with [currentVersion]
     * (the installed version name, e.g. "1.0.53-debug"). One attempt,
     * no retries: a failure is reported, not repeated.
     */
    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val body = try {
                fetchText(URL(LATEST_RELEASE_URL))
            } catch (e: IOException) {
                return@withContext UpdateCheckResult.Failed(UpdateFailureKind.NETWORK)
            }
            val release = parseRelease(body)
                ?: return@withContext UpdateCheckResult.Failed(UpdateFailureKind.BAD_RESPONSE)
            if (compareVersions(release.version, currentVersion) <= 0) {
                return@withContext UpdateCheckResult.UpToDate
            }
            // A newer release is only offered when its APK hash is
            // known — a release with no published SHA-256 fails
            // closed (NO_HASH) instead of installing unverified.
            val verified = resolveExpectedHash(release)
                ?: return@withContext UpdateCheckResult.Failed(UpdateFailureKind.NO_HASH)
            UpdateCheckResult.Available(verified)
        }

    /**
     * Resolves the expected SHA-256 for [release]: the hash parsed
     * from the release notes if parseRelease found one, otherwise
     * the "<apk>.sha256" asset (fetched here, HTTPS-only, same
     * fetch as the release JSON). Null when no hash can be
     * established — the caller fails closed.
     */
    private suspend fun resolveExpectedHash(release: ReleaseInfo): ReleaseInfo? =
        withContext(Dispatchers.IO) {
            if (release.sha256.isNotBlank()) return@withContext release
            val url = release.sha256Url
            if (url.isBlank()) return@withContext null
            val text = try {
                fetchText(URL(url))
            } catch (e: IOException) {
                return@withContext null
            }
            val hash = parseSha256(text, release.apkName) ?: return@withContext null
            release.copy(sha256 = hash)
        }

    /**
     * The SHA-256 hex token in [text] for [apkName]: prefer a token
     * on a line naming the APK (the `sha256sum` "<hash>  <file>"
     * format), otherwise the single token in the text when there
     * is exactly one. Null when there is no token, or several
     * unrelated ones and none names the APK — never guess.
     */
    internal fun parseSha256(text: String, apkName: String): String? {
        val hex = Regex("[0-9a-fA-F]{64}")
        for (line in text.lines()) {
            if (line.contains(apkName, ignoreCase = true)) {
                hex.find(line)?.let { return it.value.lowercase() }
            }
        }
        val all = hex.findAll(text).map { it.value.lowercase() }.distinct().toList()
        return if (all.size == 1) all[0] else null
    }

    /**
     * Compares dotted version numbers ("1.0.53" vs "v1.0.0"). A leading
     * "v" and build metadata ("+…") are ignored; a pre-release suffix
     * ("-debug", "-beta") ranks below the same plain version, and
     * missing parts count as zero ("1.0" == "1.0.0"). Non-numeric
     * segments count as zero instead of crashing the compare. Returns
     * a negative number when [a] is older than [b], zero when equal,
     * a positive number when [a] is newer.
     */
    fun compareVersions(a: String, b: String): Int {
        val (coreA, preA) = splitVersion(a)
        val (coreB, preB) = splitVersion(b)
        val partsA = coreA.split('.')
        val partsB = coreB.split('.')
        val count = maxOf(partsA.size, partsB.size)
        for (i in 0 until count) {
            val x = partsA.getOrNull(i)?.leadingDigits() ?: 0
            val y = partsB.getOrNull(i)?.leadingDigits() ?: 0
            if (x != y) return x.compareTo(y)
        }
        // Same numbers: a plain release outranks a pre-release.
        return when {
            preA == null && preB == null -> 0
            preA == null -> 1
            preB == null -> -1
            else -> preA.compareTo(preB)
        }
    }

    private fun splitVersion(raw: String): Pair<String, String?> {
        var s = raw.trim().removePrefix("v").removePrefix("V")
        s = s.substringBefore('+')
        val dash = s.indexOf('-')
        return if (dash < 0) s to null else s.substring(0, dash) to s.substring(dash + 1)
    }

    private fun String.leadingDigits(): Int {
        val digits = takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    /** Parses a GitHub latest-release response. Null when it is not one. */
    internal fun parseRelease(body: String): ReleaseInfo? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val tag = root.optString("tag_name").trim()
        if (tag.isEmpty()) return null
        val version = tag.removePrefix("v").removePrefix("V")
        if (version.isEmpty()) return null

        var apkUrl: String? = null
        var apkName: String? = null
        // "<apk>.sha256" asset URLs, by asset name — the APK is
        // picked first, then its checksum asset is matched to it
        // (assets may arrive in any order).
        val sha256AssetUrls = mutableMapOf<String, String>()
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val url = asset.optString("browser_download_url").trim()
                if (url.isEmpty()) continue
                if (name.endsWith(".sha256", ignoreCase = true)) {
                    sha256AssetUrls[name] = url
                    continue
                }
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                // Prefer the release APK when a release ships more than
                // one .apk asset; otherwise take the first .apk.
                // (No early break: the .sha256 assets must all be
                // collected too, and they may follow the APK.)
                if (apkUrl == null || name.contains("release", ignoreCase = true)) {
                    apkUrl = url
                    apkName = name.substringAfterLast('/')
                }
            }
        }
        if (apkUrl == null || apkName.isNullOrEmpty()) return null

        val notes = root.optString("body").trim().take(MAX_NOTES_CHARS)
        // Expected hash: the release notes first (a hash printed
        // there), otherwise the "<apk>.sha256" asset — exact name
        // match, else an asset named after the same APK base.
        val notesHash = parseSha256(notes, apkName)
        val apkBase = apkName.removeSuffix(".apk")
        val sha256Url = sha256AssetUrls["$apkName.sha256"]
            ?: sha256AssetUrls.entries.firstOrNull { (name, _) ->
                name.startsWith(apkBase, ignoreCase = true) &&
                    name.endsWith(".sha256", ignoreCase = true)
            }?.value.orEmpty()
        return ReleaseInfo(
            tag = tag,
            version = version,
            notes = notes,
            apkUrl = apkUrl,
            apkName = apkName,
            sha256 = notesHash.orEmpty(),
            sha256Url = sha256Url
        )
    }

    /** HTTPS-only GET, following redirects by hand like the subscription fetch. */
    @Throws(IOException::class)
    private fun fetchText(startUrl: URL): String {
        // (1.0.5, privacy): through the tunnel while connected, with
        // no direct fallback (see TunnelHttp).
        when (val r = TunnelHttp.fetch(startUrl.toString(), "application/vnd.github+json", MAX_BODY_CHARS.toLong() * 4)) {
            is TunnelHttp.Result.Ok -> {
                if (r.body.length > MAX_BODY_CHARS) throw IOException("Response too large")
                return r.body
            }
            is TunnelHttp.Result.Err -> throw IOException("${r.kind}: ${r.detail}")
            null -> Unit
        }
        var currentUrl = startUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!currentUrl.protocol.equals("https", ignoreCase = true)) {
                throw IOException("Redirect to a non-HTTPS URL")
            }
            var conn: HttpURLConnection? = null
            try {
                conn = (currentUrl.openConnection() as? HttpURLConnection)
                    ?: throw IOException("Not an HTTP connection")
                conn.requestMethod = "GET"
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "Unbar-Android")

                val code = conn.responseCode
                if (code in listOf(
                        HttpURLConnection.HTTP_MOVED_PERM,
                        HttpURLConnection.HTTP_MOVED_TEMP,
                        HttpURLConnection.HTTP_SEE_OTHER,
                        307,
                        308
                    )
                ) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location")
                    currentUrl = runCatching { URL(currentUrl, location) }.getOrNull()
                        ?: throw IOException("Bad redirect URL")
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("HTTP $code")
                }

                val sb = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    val buffer = CharArray(8192)
                    while (true) {
                        val read = reader.read(buffer)
                        if (read == -1) break
                        if (sb.length + read > MAX_BODY_CHARS) {
                            throw IOException("Response too large")
                        }
                        sb.append(buffer, 0, read)
                    }
                }
                return sb.toString()
            } finally {
                conn?.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    /**
     * Enqueues the release APK with DownloadManager, into the app's own
     * external files dir (no storage permission needed). Returns the
     * download id, or -1 when the download could not start. A stale
     * file with the same name is deleted first, so only bytes from
     * this download can ever be installed — and the download id the
     * caller keeps is bound to this [release] (its name + hash):
     * the completion receiver must verify against that same release
     * before installing.
     */
    fun enqueueDownload(context: Context, release: ReleaseInfo): Long {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return -1
        deleteDownloadedApk(context, release.apkName)
        val request = DownloadManager.Request(Uri.parse(release.apkUrl))
            .setTitle(release.apkName)
            .setMimeType(APK_MIME_TYPE)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                release.apkName
            )
        return runCatching { dm.enqueue(request) }.getOrDefault(-1)
    }

    /** The APK file of a previous download, if it is still on disk. */
    fun downloadedApkFile(context: Context, apkName: String): File? {
        val file = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            apkName
        )
        return if (file.exists()) file else null
    }

    /** Deletes a downloaded APK file, if one is on disk. True when nothing remains. */
    fun deleteDownloadedApk(context: Context, apkName: String): Boolean {
        val file = downloadedApkFile(context, apkName) ?: return true
        return runCatching { file.delete() }.getOrDefault(false)
    }

    /**
     * (next) Upgrade cleanup: deletes every leftover update APK in the
     * download folder (the release that was just installed, or an
     * older one). Only *.apk files there; nothing else is touched.
     * Returns how many files were deleted.
     */
    fun deleteAllDownloadedApks(context: Context): Int {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return 0
        val files = dir.listFiles() ?: return 0
        return files.count { f ->
            f.isFile && f.name.endsWith(".apk", ignoreCase = true) &&
                runCatching { f.delete() }.getOrDefault(false)
        }
    }

    /** SHA-256 of a file (lowercase hex), or null on any read failure. */
    fun sha256Hex(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Verifies a downloaded APK against [release] before it may be
     * installed: the file must exist, its SHA-256 must equal the
     * release's published hash, and its package must be this app
     * with the release's version. A stale, tampered or wrong-version
     * file fails and is deleted, never installed. Fail closed: a
     * release with no known hash, or any check that cannot be
     * performed, returns false.
     */
    fun verifyDownloadedApk(context: Context, release: ReleaseInfo): Boolean {
        if (release.sha256.isBlank()) return false
        val file = downloadedApkFile(context, release.apkName) ?: return false
        if (sha256Hex(file) != release.sha256.lowercase()) {
            deleteDownloadedApk(context, release.apkName)
            return false
        }
        val pkg = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.path,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.path, 0)
            }
        }.getOrNull()
        val matches = pkg != null &&
            pkg.packageName == context.packageName &&
            compareVersions(pkg.versionName ?: "", release.version) == 0
        if (!matches) {
            deleteDownloadedApk(context, release.apkName)
            return false
        }
        return true
    }

    /**
     * Opens the package installer for a downloaded APK — but only
     * after [verifyDownloadedApk] passes. A stale, tampered or
     * wrong-version file is deleted and never installed; returns
     * false in that case, and when the file is simply not there
     * (the caller then starts a fresh download).
     */
    fun installDownloadedApk(context: Context, release: ReleaseInfo): Boolean {
        if (!verifyDownloadedApk(context, release)) return false
        return launchInstaller(context, release)
    }

    /**
     * Same as [installDownloadedApk], but the SHA-256 of the ~30 MB
     * APK and the archive parse run on [Dispatchers.IO]; only the
     * installer launch runs on the caller's (main) thread.
     */
    suspend fun installDownloadedApkAsync(context: Context, release: ReleaseInfo): Boolean {
        val verified = withContext(Dispatchers.IO) { verifyDownloadedApk(context, release) }
        if (!verified) return false
        return launchInstaller(context, release)
    }

    /** Opens the package installer for an APK already verified by [verifyDownloadedApk]. */
    private fun launchInstaller(context: Context, release: ReleaseInfo): Boolean {
        val file = downloadedApkFile(context, release.apkName) ?: return false
        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** True when the app may install unknown apps (Android 8+ gate). */
    fun canInstallUnknownApps(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows unknown-app installs for this app. */
    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }

    /** True when the given DownloadManager download finished successfully. */
    fun isDownloadSuccessful(context: Context, downloadId: Long): Boolean {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return false
        val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
            ?: return false
        cursor.use {
            if (!it.moveToFirst()) return false
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            return status == DownloadManager.STATUS_SUCCESSFUL
        }
    }
}
