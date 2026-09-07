package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.nimbule.ui.DayPart
import app.nimbule.ui.WallpaperFamily
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.wallpaperScheduleStore: DataStore<Preferences> by preferencesDataStore(
    name = "nimbule_wallpaper_schedule",
)

class WallpaperScheduleStore(private val context: Context) {
    private val autoKey = booleanPreferencesKey("auto_day_part")
    private val familyKey = stringPreferencesKey("family")
    private val lastPartKey = stringPreferencesKey("last_part")
    private val manualOverrideKey = booleanPreferencesKey("manual_override")
    private val pinnedSunsetKey = booleanPreferencesKey("pinned_sunset_default")

    suspend fun autoEnabled(): Boolean =
        context.wallpaperScheduleStore.data.first()[autoKey] ?: false

    suspend fun setAutoEnabled(enabled: Boolean) {
        context.wallpaperScheduleStore.edit { prefs ->
            prefs[autoKey] = enabled
            if (enabled) prefs[manualOverrideKey] = false
        }
    }

    suspend fun family(): WallpaperFamily {
        val raw = context.wallpaperScheduleStore.data.first()[familyKey]
        return WallpaperFamily.entries.firstOrNull { it.name == raw } ?: WallpaperFamily.HYBRID
    }

    suspend fun setFamily(family: WallpaperFamily) {
        context.wallpaperScheduleStore.edit { prefs ->
            prefs[familyKey] = family.name
            prefs[lastPartKey] = "" // force re-apply on family change
        }
    }

    suspend fun lastAppliedPart(): DayPart? {
        val raw = context.wallpaperScheduleStore.data.first()[lastPartKey] ?: return null
        return DayPart.entries.firstOrNull { it.name == raw }
    }

    suspend fun markApplied(part: DayPart) {
        context.wallpaperScheduleStore.edit { prefs ->
            prefs[lastPartKey] = part.name
        }
    }

    suspend fun manualOverride(): Boolean =
        context.wallpaperScheduleStore.data.first()[manualOverrideKey] ?: false

    /** User picked a fixed wallpaper — pause auto until they turn it back on. */
    suspend fun setManualOverride() {
        context.wallpaperScheduleStore.edit { prefs ->
            prefs[manualOverrideKey] = true
            prefs[autoKey] = false
        }
    }

    suspend fun shouldApply(part: DayPart): Boolean {
        if (!autoEnabled()) return false
        if (manualOverride()) return false
        return lastAppliedPart() != part
    }

    /**
     * One-shot: turn off the day-part slideshow and pin Sunset.
     * Returns true when the wallpaper still needs to be applied.
     */
    suspend fun pinSunsetDefault(): Boolean {
        val prefs = context.wallpaperScheduleStore.data.first()
        if (prefs[pinnedSunsetKey] == true) return false
        context.wallpaperScheduleStore.edit { next ->
            next[autoKey] = false
            next[manualOverrideKey] = true
            next[lastPartKey] = DayPart.SUNSET.name
            next[pinnedSunsetKey] = true
        }
        return true
    }

    fun autoEnabledFlow() = context.wallpaperScheduleStore.data.map { it[autoKey] ?: false }

    fun familyFlow() = context.wallpaperScheduleStore.data.map { prefs ->
        WallpaperFamily.entries.firstOrNull { it.name == prefs[familyKey] } ?: WallpaperFamily.HYBRID
    }
}
