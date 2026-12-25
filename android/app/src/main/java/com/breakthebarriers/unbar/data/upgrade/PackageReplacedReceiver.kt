package com.breakthebarriers.unbar.data.upgrade

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.breakthebarriers.unbar.UnbarApplication
import com.breakthebarriers.unbar.service.UnbarTileService
import com.breakthebarriers.unbar.widget.UnbarWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * (next) Runs right after this app was updated in place
 * (ACTION_MY_PACKAGE_REPLACED, sent only to this package), even if the
 * user does not open the app:
 * 1. runs the upgrade steps (UpgradeRunner; Application.onCreate already
 * started them in this fresh process, so this just waits for them);
 * 2. rewrites the home-screen widget from the live state. The update
 * killed the old process and its tunnel, so in this new process that
 * is "disconnected" (or "connecting" if Always-on VPN is already
 * bringing the tunnel back), never the stale "connected · since";
 * 3. asks the Quick Settings tile to refresh.
 * It never reconnects by itself.
 */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as? UnbarApplication ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
 // goAsync gives about 10 s; stay well inside it.
                withTimeoutOrNull(8_000L) {
                    runCatching { UpgradeRunner.run(app, app.container) }
                    runCatching { UnbarWidgetUpdater.updateNow(app) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) UnbarTileService.requestUpdate(app)
            } finally {
                pending.finish()
            }
        }
    }
}
