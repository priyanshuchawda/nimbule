package app.nimbule.data

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

data class ConnectedAudioDevice(
    val name: String,
    val typeLabel: String,
)

object AudioDeviceReader {
    fun connectedHeadset(context: Context): ConnectedAudioDevice? {
        val am = context.getSystemService(AudioManager::class.java) ?: return null
        return try {
            val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            } else {
                return null
            }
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
            ConnectedAudioDevice(name = name, typeLabel = typeLabel)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
