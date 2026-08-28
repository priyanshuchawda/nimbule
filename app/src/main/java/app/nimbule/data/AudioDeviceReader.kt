package app.nimbule.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat

data class ConnectedAudioDevice(
    val name: String,
    val typeLabel: String,
    val batteryPercent: Int? = null,
) {
    /** Device name only — status lives on the detail line. */
    fun headline(): String = name

    /** e.g. "86%" — null when the OS has not reported a level. */
    fun batteryLabel(): String? = batteryPercent?.takeIf { it in 0..100 }?.let { "$it%" }

    /** e.g. "Connected · 86%" */
    fun detailLine(): String {
        val status = typeLabel.ifBlank { "Connected" }
        return listOfNotNull(status, batteryLabel()).joinToString(" · ")
    }
}

object AudioDeviceReader {
    @Volatile
    private var lastBatteryByAddress: Pair<String, Int>? = null
    @Volatile
    private var lastBatteryAny: Int? = null

    /** Remember a level from [BluetoothDevice.ACTION_BATTERY_LEVEL_CHANGED]. */
    fun rememberBattery(address: String?, percent: Int) {
        if (percent !in 0..100) return
        lastBatteryAny = percent
        if (!address.isNullOrBlank()) lastBatteryByAddress = address to percent
    }

    fun connectedHeadset(context: Context): ConnectedAudioDevice? {
        val fromAudio = fromAudioManager(context)
        val fromBt = fromBluetoothProfiles(context)
        // Prefer the richer Bluetooth profile hit (name + battery)
        return when {
            fromBt != null && fromAudio != null -> fromBt.copy(
                name = preferName(fromBt.name, fromAudio.name),
                batteryPercent = fromBt.batteryPercent ?: lastBatteryAny,
            )
            fromBt != null -> fromBt.copy(
                batteryPercent = fromBt.batteryPercent ?: lastBatteryAny,
            )
            fromAudio != null -> fromAudio.copy(
                batteryPercent = fromAudio.batteryPercent ?: lastBatteryAny,
            )
            else -> null
        }
    }

    private fun preferName(a: String, b: String): String {
        val junk = setOf("bluetooth", "bluetooth headphones", "headphones", "headset")
        return when {
            a.lowercase() !in junk && a.length >= 3 -> a
            b.lowercase() !in junk && b.length >= 3 -> b
            else -> a.ifBlank { b }
        }
    }

    private fun fromAudioManager(context: Context): ConnectedAudioDevice? {
        val am = context.getSystemService(AudioManager::class.java) ?: return null
        return try {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val hit = devices.firstOrNull { d ->
                when (d.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLE_SPEAKER,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    -> true
                    else -> false
                }
            } ?: return null
            val raw = hit.productName?.toString()?.trim().orEmpty()
            val name = raw.ifBlank {
                when (hit.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    -> "Bluetooth headphones"
                    else -> "Headphones"
                }
            }
            val typeLabel = when (hit.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired"
                else -> "Connected"
            }
            ConnectedAudioDevice(name = name, typeLabel = typeLabel, batteryPercent = null)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun fromBluetoothProfiles(context: Context): ConnectedAudioDevice? {
        if (!hasBtConnect(context)) return null
        return try {
            val manager = context.getSystemService(BluetoothManager::class.java) ?: return null
            val adapter = manager.adapter ?: return null
            if (!adapter.isEnabled) return null

            val connected = linkedSetOf<BluetoothDevice>()
            listOf(
                BluetoothProfile.A2DP,
                BluetoothProfile.HEADSET,
                BluetoothProfile.HEARING_AID,
            ).forEach { profile ->
                try {
                    connected += manager.getConnectedDevices(profile)
                } catch (_: SecurityException) {
                } catch (_: Exception) {
                }
            }
            val device = connected.firstOrNull() ?: return null
            val name = device.name?.trim().orEmpty().ifBlank { "Bluetooth headphones" }
            val battery = readBattery(device) ?: lastKnownBattery(device.address)
            ConnectedAudioDevice(
                name = name,
                typeLabel = "Connected",
                batteryPercent = battery,
            )
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun lastKnownBattery(address: String?): Int? {
        val byAddr = lastBatteryByAddress
        if (byAddr != null && !address.isNullOrBlank() && byAddr.first == address) {
            return byAddr.second
        }
        return lastBatteryAny
    }

    @SuppressLint("MissingPermission")
    private fun readBattery(device: BluetoothDevice): Int? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                @Suppress("DEPRECATION")
                val level = device.javaClass.getMethod("getBatteryLevel").invoke(device) as? Int
                    ?: return null
                if (level in 0..100) level else null
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun hasBtConnect(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
