package com.breakthebarriers.unbar.widget

import android.content.Context
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.breakthebarriers.unbar.AppContainer
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.model.TunnelStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Pushes the live tunnel state and active server name into every placed home-screen widget instance whenever tunnel state or server selection changes. A no-op when no widget is placed.
object UnbarWidgetUpdater {

private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

fun update(context: Context) {
    // The state is captured now, on the caller's thread (as before);
    // only the write runs in the background.
    val state = capture(context) ?: return
    scope.launch { write(state) }
}

/**
 * (next) The same update, awaited: writes the current tunnel state into
 * every placed widget and returns when done (the package-replaced
 * receiver must finish before its goAsync window closes). Never throws.
 */
suspend fun updateNow(context: Context) {
    val state = capture(context) ?: return
    write(state)
}

private class WidgetState(
    val appContext: Context,
    val container: AppContainer,
    val status: String,
    val displayStatus: String,
    val connectedServerName: String,
    val serverIp: String,
    val country: String,
    val sinceMs: String,
    val theme: String
)

private fun capture(context: Context): WidgetState? {
    val appContext = context.applicationContext
    val container = (appContext as? UnbarApplication)?.container ?: return null
    val snapshot = container.tunnelManager.snapshot.value
    val status = when (snapshot.status) {
        TunnelStatus.CONNECTED -> "connected"
        TunnelStatus.CONNECTING -> "connecting"
        TunnelStatus.DISCONNECTING -> "disconnecting"
        TunnelStatus.ERROR -> "error"
        TunnelStatus.DISCONNECTED -> "disconnected"
    }
    return WidgetState(
        appContext = appContext,
        container = container,
        status = status,
        // (1.0.5, F1) The display state, from the single source — the
        // widget pill follows the home card pill.
        displayStatus = container.tunnelManager.displayStatus.value.name,
        connectedServerName = snapshot.connectedServerName,
        serverIp = snapshot.connectedServerIp,
        country = snapshot.stats.serverCountry,
        // (1.0.7) when the session started, for "Unbar · since HH:mm".
        sinceMs = snapshot.connectedSinceMs?.toString().orEmpty(),
        // (1.0.8) The app's theme (SYSTEM / LIGHT / DARK): the launcher
        // draws the widget with the phone's night mode, so a forced app
        // theme has to be handed over.
        theme = com.breakthebarriers.unbar.data.datastore.SettingsRepository.storedThemeModeName(appContext)
    )
}

private suspend fun write(state: WidgetState) {
    val appContext = state.appContext
    val container = state.container
    runCatching {
        val serverName = state.connectedServerName.ifBlank {
            val activeId = container.settingsRepository.current().activeServerId
            val servers = container.dao.getAllServers()
            (servers.firstOrNull { it.id == activeId } ?: servers.firstOrNull())?.name.orEmpty()
        }
        val manager = GlanceAppWidgetManager(appContext)
        val ids = manager.getGlanceIds(UnbarWidget::class.java)
        for (id in ids) {
            updateAppWidgetState(
                appContext,
                PreferencesGlanceStateDefinition,
                id
            ) {
                mutablePreferencesOf(
                    WIDGET_STATUS_KEY to state.status,
                    WIDGET_DISPLAY_STATUS_KEY to state.displayStatus,
                    WIDGET_SERVER_NAME_KEY to serverName,
                    WIDGET_SERVER_IP_KEY to state.serverIp,
                    WIDGET_COUNTRY_KEY to state.country,
                    WIDGET_SINCE_MS_KEY to state.sinceMs,
                    WIDGET_THEME_KEY to state.theme
                )
            }
            UnbarWidget().update(appContext, id)
        }
    }
}

}
