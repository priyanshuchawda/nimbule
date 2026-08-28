package app.nimbule.receivers

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.nimbule.data.AudioDeviceReader
import app.nimbule.widgets.WidgetRefresh

/** Refresh Context + Music when buds connect, disconnect, or report battery. */
class BluetoothContextReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            ACTION_BATTERY_LEVEL_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            Intent.ACTION_HEADSET_PLUG,
            -> {
                rememberBattery(intent)
                WidgetRefresh.all(context)
            }
        }
    }

    private fun rememberBattery(intent: Intent) {
        val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
        if (level !in 0..100) return
        val device = deviceFrom(intent)
        val address = try {
            device?.address
        } catch (_: SecurityException) {
            null
        }
        AudioDeviceReader.rememberBattery(address, level)
    }

    @Suppress("DEPRECATION")
    private fun deviceFrom(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    companion object {
        /** Same string as the hidden BluetoothDevice.ACTION_BATTERY_LEVEL_CHANGED. */
        const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
