package com.breakthebarriers.unbar.widget

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.text.format.DateFormat
import java.util.Date
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.breakthebarriers.unbar.MainActivity
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.model.stringRes
import com.breakthebarriers.unbar.ui.theme.UnbarOrange

// Widget state keys (Glance Preferences state). Written by UnbarWidgetUpdater whenever the tunnel state or active server changes; read by provideGlance to draw the model B 4x1 pill.
val WIDGET_STATUS_KEY = stringPreferencesKey("status")
val WIDGET_SERVER_NAME_KEY = stringPreferencesKey("server_name")
val WIDGET_SERVER_IP_KEY = stringPreferencesKey("server_ip")
val WIDGET_COUNTRY_KEY = stringPreferencesKey("country")
// (1.0.5, F1) The display state (DisplayStatus.name), so the widget
// shows the same status pill as the home card — not just
// connected/connecting. Written together with the status above.
val WIDGET_DISPLAY_STATUS_KEY = stringPreferencesKey("display_status")
// (1.0.7) Session start (epoch ms as text, empty when not connected).
val WIDGET_SINCE_MS_KEY = stringPreferencesKey("since_ms")

class UnbarWidget : GlanceAppWidget() {

// (1.0.7, model B, approved 2026-12-19) A 4x1 pill: a round power
// button on the left (orange while connected or busy, grey while not;
// tap toggles), then the status label in bold and a muted subtitle:
// "Unbar · since 23:41" while connected, "Unbar · Tap to connect"
// while not. Tapping anywhere else opens the app.
override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent {
        val prefs = currentState<Preferences>()
        val status = prefs[WIDGET_STATUS_KEY] ?: "disconnected"
        val isConnected = status == "connected"
        val isBusy = status == "connecting" || status == "disconnecting"
        // The status label is the same display state as the home card
        // pill. Unknown / missing (an older stored state) reads as
        // Disconnected.
        val displayStatus = runCatching {
            DisplayStatus.valueOf(prefs[WIDGET_DISPLAY_STATUS_KEY] ?: "DISCONNECTED")
        }.getOrDefault(DisplayStatus.DISCONNECTED)
        val sinceMs = prefs[WIDGET_SINCE_MS_KEY]?.toLongOrNull()
        val appName = context.getString(R.string.widget_label)
        val subtitle = when {
            isConnected && sinceMs != null -> appName + " · " + context.getString(
                R.string.widget_since,
                DateFormat.getTimeFormat(context).format(Date(sinceMs))
            )
            isConnected || isBusy -> appName
            else -> appName + " · " + context.getString(R.string.widget_tap_to_connect)
        }
        val powerBg = if (isConnected || isBusy) {
            ColorProvider(UnbarOrange)
        } else {
            ColorProvider(R.color.widget_power_off)
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(R.color.widget_bg))
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>(), rippleOverride = R.drawable.no_ripple)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .background(powerBg)
                    .cornerRadius(22.dp)
                    .clickable(actionRunCallback<ToggleWidgetAction>(), rippleOverride = R.drawable.no_ripple),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_power),
                    contentDescription = context.getString(
                        if (isConnected || isBusy) R.string.disconnect else R.string.connect
                    ),
                    modifier = GlanceModifier.size(24.dp)
                )
            }
            Spacer(modifier = GlanceModifier.width(12.dp))
            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(displayStatus.stringRes()),
                    style = TextStyle(
                        color = ColorProvider(R.color.widget_body),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = TextStyle(
                        color = ColorProvider(R.color.widget_muted),
                        fontSize = 12.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

}

// The button action: toggles the tunnel from the widget. Reads the LIVE tunnel state (not the widget's stored state, which can lag), so a tap always does the right thing. Same guards as the tile: no server or no VPN permission yet -> open the app.
class ToggleWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? UnbarApplication ?: return
        val container = app.container
        val status = container.tunnelManager.snapshot.value.status
        if (status == TunnelStatus.CONNECTED ||
            status == TunnelStatus.CONNECTING ||
            status == TunnelStatus.DISCONNECTING
        ) {
            if (!container.tunnelManager.requestDisconnect()) {
                // Background start refused: open the app instead.
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
            return
        }
        val servers = runCatching { container.dao.getAllServers() }.getOrDefault(emptyList())
        if (servers.isEmpty() || VpnService.prepare(context) != null) {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        }
        if (!container.tunnelManager.requestConnect()) {
            // (1.0.5-beta48) Android 12+ blocked a background start: open the
            // app so the user can tap Connect there.
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
