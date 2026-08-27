package app.nimbule.receivers

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.widgets.WidgetRefresh

/** Refresh Context + Music when buds connect / disconnect. */
class BluetoothContextReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            Intent.ACTION_HEADSET_PLUG,
            -> WidgetRefresh.all(context)
        }
    }
}
