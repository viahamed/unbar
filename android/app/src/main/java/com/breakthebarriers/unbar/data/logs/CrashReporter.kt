package com.breakthebarriers.unbar.data.logs

import android.content.Context
import android.os.Build
import com.breakthebarriers.unbar.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Local crash report. When the app (Kotlin) or the Go core
// crashes, a plain-text report is kept on the phone; on the next start
// the app shows it once with Copy and Share. Nothing is sent
// automatically and nothing leaves the phone unless the user shares it.

// Kotlin: a default uncaught-exception handler writes the report, then
// hands over to the previous handler (so Android still closes the app
// the normal way).
// Go: Core.setCrashFile points the Go runtime's crash output at
// go_crash.txt. SetCrashFile truncates that file, so collectGoCrash()
// must run first on every start.
object CrashReporter {
    private const val DIR = "crash"
    private const val PENDING = "pending.txt"
    const val GO_CRASH = "go_crash.txt"
    private const val MAX_LOG_LINES = 40
    private const val MAX_CHARS = 60_000

 /** Extra context for a Kotlin crash: the last log lines (may be empty). */
    @Volatile
    var recentLogs: (() -> String)? = null

    fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    fun goCrashFile(context: Context): File = File(dir(context), GO_CRASH)

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val logs = runCatching { recentLogs?.invoke() }.getOrNull().orEmpty()
                val body = buildString {
                    append(header(app, "Kotlin crash", "Thread: ${thread.name}"))
                    append(error.stackTraceToString())
                    if (logs.isNotBlank()) {
                        append("\n--- last log lines ---\n")
                        append(logs.lineSequence().toList().takeLast(MAX_LOG_LINES).joinToString("\n"))
                    }
                }
 // Scrubbed like a log export: exception messages
 // and stack traces can carry links/credentials, and this
 // report is made to be shared.
                File(dir(app), PENDING).writeText(
                    LogScrub.scrubForExport(body).take(MAX_CHARS)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

 /**
 * Moves a Go crash left by the previous run (go_crash.txt) into the
 * pending report. Call before Core.setCrashFile, which truncates it.
 */
    fun collectGoCrash(context: Context) {
        runCatching {
            val go = goCrashFile(context)
            if (!go.exists() || go.length() == 0L) return
            val text = go.readText()
            go.writeText("")
            val pending = File(dir(context), PENDING)
 // A Kotlin report from the same run wins its slot; keep both.
            val previous = if (pending.exists()) pending.readText() + "\n\n" else ""
            pending.writeText(
                LogScrub.scrubForExport(
                    previous + header(context, "Go core crash", null) + text
                ).take(MAX_CHARS)
            )
        }
    }

 /** The saved report, or null when there is none. */
 // Scrubbed on read too, so a report written before
 // scrubbing existed (same version, earlier build) is still
 // safe to share.
    fun pending(context: Context): String? = runCatching {
        File(dir(context), PENDING).takeIf { it.exists() && it.length() > 0 }
            ?.readText()?.let { LogScrub.scrubForExport(it) }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(dir(context), PENDING).delete() }
    }

 /**
 * (next) The previous run was another app version (an update was
 * just installed). Call before [collectGoCrash]:
 * - a Go crash left in go_crash.txt came from that older build (and
 * collectGoCrash would stamp it with THIS version), so drop it;
 * - a saved report none of whose headers names this version code
 * belongs to an older build too, so drop it.
 * A report from the current version is kept.
 */
    fun dropReportsFromOtherVersions(context: Context) {
        runCatching {
            val go = goCrashFile(context)
            if (go.exists() && go.length() > 0L) go.writeText("")
        }
        runCatching {
            val pending = File(dir(context), PENDING)
            if (!pending.exists()) return@runCatching
            val codes = APP_LINE.findAll(pending.readText())
                .map { it.groupValues[1].toIntOrNull() }
                .toList()
            if (codes.none { it == BuildConfig.VERSION_CODE }) pending.delete()
        }
    }

 // "App: <versionName> (<versionCode>)" in [header].
    private val APP_LINE = Regex("(?m)^App: .*\\((\\d+)\\)\\s*$")

    private fun header(context: Context, kind: String, extra: String?): String = buildString {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        append("Unbar crash report ($kind)\n")
        append("Time: $time\n")
        append("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
        append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
        append("ABI: ${Build.SUPPORTED_ABIS.joinToString()}\n")
        if (extra != null) append("$extra\n")
        append("\n")
    }
}
