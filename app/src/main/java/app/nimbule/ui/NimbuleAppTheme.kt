package app.nimbule.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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

@Composable
fun NimbuleTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NimbuleObsidian, content = content)
}
