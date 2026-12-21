package com.breakthebarriers.unbar.data.logs

import android.content.Context
import android.os.Build
import com.breakthebarriers.unbar.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// (1.0.7) Local crash report. When the app (Kotlin) or the Go core
// crashes, a plain-text report is kept on the phone; on the next start
// the app shows it once with Copy and Share. Nothing is sent
// automatically and nothing leaves the phone unless the user shares it.
//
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
                File(dir(app), PENDING).writeText(body.take(MAX_CHARS))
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
                (previous + header(context, "Go core crash", null) + text).take(MAX_CHARS)
            )
        }
    }

    /** The saved report, or null when there is none. */
    fun pending(context: Context): String? = runCatching {
        File(dir(context), PENDING).takeIf { it.exists() && it.length() > 0 }?.readText()
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(dir(context), PENDING).delete() }
    }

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
