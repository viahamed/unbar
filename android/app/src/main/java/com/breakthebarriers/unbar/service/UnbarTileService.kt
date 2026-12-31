package com.breakthebarriers.unbar.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.breakthebarriers.unbar.MainActivity
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.TunnelStatus
import com.breakthebarriers.unbar.model.stringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Quick Settings tile — connect/disconnect from the
// notification shade. In a blackout the single most-used action is
// connect/disconnect, and the shade is one swipe away, so the tile
// is the highest-frequency interaction in the app. Tap toggles;
// long-press opens the app (QS_TILE_PREFERENCES intent filter on
// MainActivity). Builds on the existing VpnService start/stop path —
// no new permissions beyond the tile itself.

// The tile reads the LIVE tunnel state from the Application container
// (same process), so it never shows a stale state. The app asks the
// tile to refresh (requestUpdate) whenever the tunnel state changes
// (TunnelManager.markConnected/markDisconnected/markError).
@RequiresApi(Build.VERSION_CODES.N)
class UnbarTileService : TileService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.IO)

    companion object {
 // Ask the system to re-run onStartListening on this tile so
 // it picks up the new tunnel state. No-op below API 24
 // (Quick Settings tiles do not exist there) and when the
 // tile has not been added by the user.
        fun requestUpdate(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, UnbarTileService::class.java)
                )
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
 // The server check is a Room query — do it off the main thread.
        serviceScope.launch {
            val container = (application as UnbarApplication).container
            val status = container.tunnelManager.snapshot.value.status
            if (status == TunnelStatus.CONNECTED ||
                status == TunnelStatus.CONNECTING ||
                status == TunnelStatus.DISCONNECTING
            ) {
 // Background start refused (service already gone):
 // open the app instead of doing nothing.
                if (!container.tunnelManager.requestDisconnect()) openApp()
                return@launch
            }
 // Disconnected / error: connect, but only if a server is
 // configured and the VPN permission is already granted.
 // Otherwise open the app so the user can add a server or
 // grant the VPN permission through the normal flow.
            val servers = runCatching { container.dao.getAllServers() }.getOrDefault(emptyList())
            if (servers.isEmpty()) {
                openApp()
                return@launch
            }
            if (VpnService.prepare(this@UnbarTileService) != null) {
                openApp()
                return@launch
            }
            if (!container.tunnelManager.requestConnect()) openApp()
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val container = (application as UnbarApplication).container
        val snapshot = container.tunnelManager.snapshot.value
 // The tile follows the same display state as the
 // home card. Subtitle: the server name while the tunnel is
 // healthy, the pill label while it is not (connecting,
 // reconnecting, not answering, blocked) — so a problem is
 // visible in the shade without opening the app.
        val display = container.tunnelManager.displayStatus.value
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification_ub)
        tile.label = getString(R.string.tile_label)
        when (snapshot.status) {
            TunnelStatus.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
 // Subtitle (API 29+): the connected server while
 // healthy, the pill label while there is a problem.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = when (display) {
                        DisplayStatus.PROTECTED, DisplayStatus.PROXY_READY ->
                            snapshot.connectedServerName.ifBlank { null }
                        else -> getString(display.stringRes())
                    }
                }
            }
            TunnelStatus.CONNECTING, TunnelStatus.DISCONNECTING -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(display.stringRes())
                }
            }
            TunnelStatus.DISCONNECTED, TunnelStatus.ERROR -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = null
                }
            }
        }
        // Accessibility (Android 11+): TalkBack reads the tile's state as
        // the same status words the Home card shows (Protected,
        // Connecting…, Disconnected), not only "on"/"off". Nothing
        // visible changes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = getString(display.stringRes())
        }
        tile.updateTile()
    }

 // Opens the app from the tile. A plain startActivity() from a
 // TileService (off the main thread, after onClick returned) is
 // blocked by background-activity-start rules, and on Android 14+
 // (targetSdk 34+) startActivityAndCollapse(Intent) throws. So: on
 // the main thread, startActivityAndCollapse(PendingIntent) on API
 // 34+, the Intent overload below that, and through unlockAndRun
 // when the device is locked (the user unlocks first).
    private suspend fun openApp() = withContext(Dispatchers.Main) {
        val intent = Intent(this@UnbarTileService, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launch = Runnable { startActivityAndCollapseCompat(intent) }
        if (isLocked) unlockAndRun(launch) else launch.run()
    }

    private fun startActivityAndCollapseCompat(intent: Intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
 // Last resort; may be blocked, but must never crash the tile.
            runCatching { startActivity(intent) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
