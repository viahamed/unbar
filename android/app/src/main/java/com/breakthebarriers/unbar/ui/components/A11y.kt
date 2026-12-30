package com.breakthebarriers.unbar.ui.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.breakthebarriers.unbar.R

// Accessibility helpers. Everything here is for screen readers
// (TalkBack) only: nothing is drawn, no layout or colour changes.

private val DurationRegex = Regex("""^(\d+):(\d{2}):(\d{2})$""")
private val CountOfRegex = Regex("""^(\d+)/(\d+)$""")

/**
 * A Home / History / Servers value as TalkBack should say it, in the
 * app language: "1.2 MB/s" -> "1.2 megabytes per second", "412 ms" ->
 * "412 milliseconds", "01:02:03" -> "1 hours, 2 minutes, 3 seconds",
 * "39/128" -> "39 of 128", "—" -> "Not available". Anything else is
 * returned as it is. The visible text is never changed.
 */
@Composable
fun spokenValue(raw: String): String {
    val v = raw.replace("\u200E", "").replace("\u2066", "").replace("\u2069", "").trim()
    if (v.isEmpty() || v == "—" || v == "-") return stringResource(R.string.a11y_no_value)
    DurationRegex.matchEntire(v)?.let { m ->
        val (h, min, s) = m.destructured
        return stringResource(R.string.a11y_duration, h.toInt(), min.toInt(), s.toInt())
    }
    CountOfRegex.matchEntire(v)?.let { m ->
        val (a, b) = m.destructured
        return stringResource(R.string.a11y_x_of_y, a, b)
    }
    val perSecond = v.endsWith("/s")
    val base = if (perSecond) v.removeSuffix("/s").trim() else v
    val space = base.lastIndexOf(' ')
    val spoken = if (space > 0) {
        val number = base.substring(0, space)
        when (base.substring(space + 1)) {
            "B" -> stringResource(R.string.a11y_unit_bytes, number)
            "KB" -> stringResource(R.string.a11y_unit_kb, number)
            "MB" -> stringResource(R.string.a11y_unit_mb, number)
            "GB" -> stringResource(R.string.a11y_unit_gb, number)
            "TB" -> stringResource(R.string.a11y_unit_tb, number)
            "ms" -> stringResource(R.string.a11y_milliseconds, number)
            else -> base
        }
    } else {
        base
    }
    return if (perSecond) stringResource(R.string.a11y_per_second, spoken) else spoken
}

/**
 * Speaks [text] through TalkBack (no-op when no screen reader runs).
 * Used for results that only change a colour or an icon on screen
 * (e.g. a copy button) and have no visible message to read.
 */
@Composable
fun rememberAnnouncer(): (String) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { text: String ->
            @Suppress("DEPRECATION")
            view.announceForAccessibility(text)
        }
    }
}

/**
 * "Copied" for TalkBack after a copy that shows no message of its own.
 * Android 13+ already shows and announces its own clipboard
 * confirmation, so this only speaks on older versions (the same rule
 * the app uses for its "Copied" toast).
 */
fun announceCopiedIfNeeded(announce: (String) -> Unit, copiedText: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) announce(copiedText)
}
