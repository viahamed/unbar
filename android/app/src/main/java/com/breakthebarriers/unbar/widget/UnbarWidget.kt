package com.breakthebarriers.unbar.widget

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.compose.ui.graphics.Color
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
// (1.0.8) App theme for the widget's colours: SYSTEM, LIGHT or DARK.
val WIDGET_THEME_KEY = stringPreferencesKey("theme")

// (1.0.8) Widget colours, light and dark (same values as res/values and
// values-night widget_*), and the power button: blue when connected,
// orange while connecting or disconnecting, grey when off.
private val WidgetBgLight = Color(0xFFFFFFFF)
private val WidgetBgDark = Color(0xFF18212E)
private val WidgetBodyLight = Color(0xFF172338)
private val WidgetBodyDark = Color(0xFFE3EAF3)
private val WidgetPowerOffLight = Color(0xFF3A4658)
private val WidgetPowerOffDark = Color(0xFF3A4658)
// The app's main colour (custom colours included), light and dark.
private val WidgetPowerOnLight: Color get() = com.breakthebarriers.unbar.ui.theme.UnbarBlue
private val WidgetPowerOnDark: Color get() = com.breakthebarriers.unbar.ui.theme.UnbarBlueLight

private fun themed(theme: String, light: Color, dark: Color): ColorProvider = when (theme) {
    "LIGHT" -> ColorProvider(light)
    "DARK" -> ColorProvider(dark)
    else -> androidx.glance.color.ColorProvider(day = light, night = dark)
}

class UnbarWidget : GlanceAppWidget() {

// (1.0.8, user 2026-12-23; was the 1.0.7 4x1 model B) A 2x1 pill: a
// round power button on the left (blue when connected, orange while
// connecting or disconnecting, grey when off; tap toggles), then the
// status label in bold. Colours follow the app's theme. Tapping
// anywhere else opens the app.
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
        val theme = prefs[WIDGET_THEME_KEY] ?: "SYSTEM"
        // (1.0.8, user 2026-12-23) 2x1 pill with the status only.
        val powerBg = when {
            isConnected -> themed(theme, WidgetPowerOnLight, WidgetPowerOnDark)
            isBusy -> ColorProvider(UnbarOrange)
            else -> themed(theme, WidgetPowerOffLight, WidgetPowerOffDark)
        }
        // (1.0.8) The power glyph is white on the Unbar colours; with
        // custom colours it turns dark on a light fill.
        val powerFg = when {
            isConnected -> themed(
                theme,
                com.breakthebarriers.unbar.ui.theme.onFill(WidgetPowerOnLight, Color.White),
                com.breakthebarriers.unbar.ui.theme.onFill(WidgetPowerOnDark, Color.White)
            )
            isBusy -> ColorProvider(com.breakthebarriers.unbar.ui.theme.onFill(UnbarOrange, Color.White))
            else -> ColorProvider(Color.White)
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(themed(theme, WidgetBgLight, WidgetBgDark))
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>(), rippleOverride = R.drawable.no_ripple)
                .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(40.dp)
                    .background(powerBg)
                    .cornerRadius(20.dp)
                    .clickable(actionRunCallback<ToggleWidgetAction>(), rippleOverride = R.drawable.no_ripple),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_power),
                    contentDescription = context.getString(
                        if (isConnected || isBusy) R.string.disconnect else R.string.connect
                    ),
                    colorFilter = androidx.glance.ColorFilter.tint(powerFg),
                    modifier = GlanceModifier.size(22.dp)
                )
            }
            Spacer(modifier = GlanceModifier.width(10.dp))
            Text(
                text = context.getString(displayStatus.stringRes()),
                style = TextStyle(
                    color = themed(theme, WidgetBodyLight, WidgetBodyDark),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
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
