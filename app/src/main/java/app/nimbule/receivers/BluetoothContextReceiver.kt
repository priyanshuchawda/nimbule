package app.nimbule.receivers

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.nimbule.data.AudioDeviceReader
import app.nimbule.data.MusicPublisher

/** Refresh widgets when buds connect, disconnect, or report battery (same path as Settings). */
class BluetoothContextReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            ACTION_BATTERY_LEVEL_CHANGED,
            ACTION_HF_INDICATORS_VALUE_CHANGED,
            BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            Intent.ACTION_HEADSET_PLUG,
            -> {
                rememberBattery(intent)
                MusicPublisher.request(context, immediate = true)
            }
        }
    }

    private fun rememberBattery(intent: Intent) {
        val level = batteryFrom(intent) ?: return
        val device = deviceFrom(intent)
        val address = try {
            device?.address
        } catch (_: SecurityException) {
            null
        }
        AudioDeviceReader.rememberBattery(address, level)
    }

    private fun batteryFrom(intent: Intent): Int? {
        val extras = listOf(
            EXTRA_BATTERY_LEVEL,
            EXTRA_HF_TWSP_BATTERY_LEVEL,
            EXTRA_HF_INDICATORS_IND_VALUE.takeIf {
                intent.getIntExtra(EXTRA_HF_INDICATORS_IND_ID, -1) == HF_BATTERY_INDICATOR
            },
        )
        extras.filterNotNull().forEach { key ->
            AudioDeviceReader.parseBatteryPercent(intent.getIntExtra(key, -1))?.let { return it }
        }
        vendorBattery(intent)?.let { return it }
        return null
    }

    private fun vendorBattery(intent: Intent): Int? {
        if (intent.action != BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT) return null
        val cmd = intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
            .orEmpty()
            .uppercase()
        if ("IPHONEACCEV" !in cmd && "BATTERY" !in cmd && "XEVENT" !in cmd) return null
        val args = intent.getSerializableExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS)
        val numbers = when (args) {
            is Array<*> -> args.mapNotNull { AudioDeviceReader.parseBatteryPercent(it) }
            is List<*> -> args.mapNotNull { AudioDeviceReader.parseBatteryPercent(it) }
            else -> emptyList()
        }
        return numbers.firstOrNull { it in 0..100 }
            ?: AudioDeviceReader.parseBatteryPercent(cmd.substringAfterLast(','))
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
        const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        const val ACTION_HF_INDICATORS_VALUE_CHANGED =
            "android.bluetooth.headset.action.HF_INDICATORS_VALUE_CHANGED"
        const val EXTRA_HF_INDICATORS_IND_ID =
            "android.bluetooth.headset.extra.HF_INDICATORS_IND_ID"
        const val EXTRA_HF_INDICATORS_IND_VALUE =
            "android.bluetooth.headset.extra.HF_INDICATORS_IND_VALUE"
        const val EXTRA_HF_TWSP_BATTERY_LEVEL =
            "android.bluetooth.headset.extra.HF_TWSP_BATTERY_LEVEL"
        const val HF_BATTERY_INDICATOR = 2
    }
}
