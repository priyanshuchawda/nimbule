package app.nimbule.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Observes Battery Saver only while a transit screen is composed. */
@Composable
internal fun rememberTransitBatterySaver(): Boolean {
    val context = LocalContext.current
    val powerManager = remember(context) { checkNotNull(context.getSystemService(PowerManager::class.java)) }
    var enabled by remember(powerManager) { mutableStateOf(powerManager.isPowerSaveMode) }

    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                enabled = powerManager.isPowerSaveMode
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        enabled = powerManager.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    return enabled
}
