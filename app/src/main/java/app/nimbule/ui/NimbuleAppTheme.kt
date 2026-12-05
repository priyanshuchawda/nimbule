package app.nimbule.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat

enum class AppAppearanceMode(val label: String, val description: String) {
    SOFT("Soft", "Warm, light surfaces"),
    OBSIDIAN("Obsidian", "Dark and refined"),
    ADAPTIVE("Adaptive", "Colors inspired by your wallpaper");

    companion object {
        private const val PREFS = "nimbule_app_appearance"
        private const val KEY_MODE = "mode"

        fun read(context: Context): AppAppearanceMode = runCatching {
            valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, OBSIDIAN.name)!!)
        }.getOrDefault(OBSIDIAN)

        fun save(context: Context, mode: AppAppearanceMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode.name).apply()
        }
    }
}

/** App UI colors are deliberately independent from wallpaper-derived widget tones. */
private val NimbuleObsidian = darkColorScheme(
    primary = Color(0xFFC8DBA4),
    onPrimary = Color(0xFF263126),
    primaryContainer = Color(0xFF3C4B3B),
    onPrimaryContainer = Color(0xFFE2F0D1),
    secondary = Color(0xFFB8CCD8),
    onSecondary = Color(0xFF20313B),
    secondaryContainer = Color(0xFF344653),
    onSecondaryContainer = Color(0xFFD8E8F0),
    tertiary = Color(0xFFE5C9A7),
    onTertiary = Color(0xFF352719),
    background = Color(0xFF171A21),
    onBackground = Color(0xFFF4EFE7),
    surface = Color(0xFF232833),
    onSurface = Color(0xFFF4EFE7),
    surfaceVariant = Color(0xFF303543),
    onSurfaceVariant = Color(0xFFC3C6D0),
    outline = Color(0xFF747B87),
    outlineVariant = Color(0xFF424956),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val NimbuleSoft = lightColorScheme(
    primary = Color(0xFF52644B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8CB),
    onPrimaryContainer = Color(0xFF202B1D),
    secondary = Color(0xFF526A73),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E8EB),
    onSecondaryContainer = Color(0xFF1C2B30),
    tertiary = Color(0xFF765B3D),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F0E4),
    onBackground = Color(0xFF34322D),
    surface = Color(0xFFFFFCF5),
    onSurface = Color(0xFF34322D),
    surfaceVariant = Color(0xFFE9DFCE),
    onSurfaceVariant = Color(0xFF5F5B54),
    outline = Color(0xFF81796C),
    outlineVariant = Color(0xFFCCC2B3),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

@Composable
fun NimbuleTheme(mode: AppAppearanceMode, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = remember(mode, context) {
        when (mode) {
            AppAppearanceMode.SOFT -> NimbuleSoft
            AppAppearanceMode.OBSIDIAN -> NimbuleObsidian
            AppAppearanceMode.ADAPTIVE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else {
                NimbuleObsidian
            }
        }
    }
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = mode == AppAppearanceMode.SOFT
                isAppearanceLightNavigationBars = mode == AppAppearanceMode.SOFT
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
