package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import app.nimbule.R
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicActionPolicy
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport
import app.nimbule.ui.WallpaperTone
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Rich media banner based on the supplied reference: full-bleed art, a dark
 * editorial scrim, output pill, pause action, waveform, and transport row.
 */
class MusicRichWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusicPublisher.writeStateFor(context, id)
        val density = context.resources.displayMetrics.density
        val tones = WallpaperTone.resolve(context)
        val idle = loadMusicIdleCopy(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = prefs[MusicPublisher.modeKey] ?: "bare"
            val title = prefs[MusicPublisher.titleKey].orEmpty()
            val artist = prefs[MusicPublisher.artistKey].orEmpty()
            val playing = prefs[MusicPublisher.playingKey] ?: false
            val deviceName = prefs[MusicPublisher.deviceNameKey].orEmpty()
            val deviceBattery = prefs[MusicPublisher.deviceBatteryKey]
            val musicMode = mode == "playing" || mode == "paused"
            val art = if (musicMode) {
MusicArtStore.load(
                    context,
                    expectedIdentity = prefs[MusicPublisher.artIdentityKey],
                    expectedFallbackIdentity = prefs[MusicPublisher.artFallbackIdentityKey],
                )
            } else {
                null
            }
            val previousArt = if (musicMode) {
                MusicSessionReader.neighborArtwork(context, title, previous = true)
            } else {
                null
            }
            val nextArt = if (musicMode) {
                MusicSessionReader.neighborArtwork(context, title, previous = false)
            } else {
                null
            }
            val palette = AlbumArtPalette.from(art)
            val size = LocalSize.current
            val widthPx = (size.width.value * density).roundToInt().coerceIn(420, 1400)
            val heightPx = (size.height.value * density).roundToInt().coerceIn(160, 620)
            val cornerPx = (22f * density).coerceAtMost(heightPx / 2f)
            val cardInsetDp = 58f
            val background = if (musicMode) {
                MusicRichRenderer.background(
                    art = art,
                    palette = palette,
                    width = (widthPx - (cardInsetDp * density).roundToInt()).coerceAtLeast(320),
                    height = heightPx,
                    cornerPx = cornerPx,
                )
            } else {
                null
            }
            val ink = 0xFFF9FAEE.toInt()
            val mutedInk = 0xE6F4F3E8.toInt()
            val maxTextWidth = (widthPx * if (musicMode) 0.66f else 0.82f)
                .roundToInt()
                .coerceAtLeast(120)
            val titleBmp = WidgetType.label(
                context,
                if (musicMode) title.ifBlank { "Music" } else idle.title,
                sizePx = if (musicMode) 17f * density else (heightPx * 0.2f).coerceAtMost(18f * density),
                colorArgb = if (musicMode) ink else tones.ink,
                mediumWeight = true,
                maxWidthPx = maxTextWidth,
                shadowArgb = if (musicMode) 0x99000000.toInt() else null,
                shadowDyPx = if (musicMode) 1.5f * density else 0f,
            )
            val artistBmp = WidgetType.label(
                context,
                when {
                    mode == "playing" -> artist.ifBlank { "Now playing" }
                    mode == "paused" -> artist.ifBlank { "Paused" }
                    else -> idle.subtitle
                },
                sizePx = if (musicMode) 13.5f * density else (heightPx * 0.15f).coerceAtMost(13f * density),
                colorArgb = if (musicMode) mutedInk else tones.inkMuted,
                mediumWeight = false,
                maxWidthPx = maxTextWidth,
                shadowArgb = if (musicMode) 0x88000000.toInt() else null,
                shadowDyPx = if (musicMode) 1.2f * density else 0f,
            )
            val iconPx = (22f * density).roundToInt().coerceAtLeast(18)
            val previousBmp = WidgetIcons.tinted(context, R.drawable.ic_media_prev, ink, iconPx)
            val nextBmp = WidgetIcons.tinted(context, R.drawable.ic_media_next, ink, iconPx)
            val likeBmp = WidgetIcons.tinted(
                context,
                R.drawable.ic_media_like,
                if (prefs[likedKey] == true) 0xFFFFE66D.toInt() else ink,
                iconPx,
            )
            val shuffleBmp = if (MusicTransport.supportsShuffle(context)) {
                WidgetIcons.tinted(context, R.drawable.ic_media_shuffle, ink, iconPx)
            } else {
                null
            }
            val pauseIcon = WidgetIcons.tinted(
                context,
                if (playing) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                0xFF283128.toInt(),
                (22f * density).roundToInt().coerceAtLeast(18),
            )
            val pauseButton = MusicRichRenderer.pauseButton(
                icon = pauseIcon,
                width = (58f * density).roundToInt().coerceAtLeast(48),
                height = (42f * density).roundToInt().coerceAtLeast(36),
                radius = (15f * density).coerceAtLeast(12f),
            )
            val completeBackground = background?.let {
                MusicRichRenderer.withPauseButton(
                    base = it,
                    button = pauseButton,
                    top = (53f * density).roundToInt(),
                    end = (13f * density).roundToInt(),
                )
            }
            val waveform = MusicRichRenderer.waveform(
                width = (130f * density).roundToInt().coerceAtLeast(100),
                height = (18f * density).roundToInt().coerceAtLeast(14),
                playing = playing,
            )
            val outputChip = if (musicMode) {
                richOutputChip(
                    context = context,
                    name = deviceName,
                    battery = deviceBattery,
                    density = density,
                )
            } else {
                null
            }

            GlanceTheme {
                if (musicMode) {
                    MusicRichSurface(
                        background = checkNotNull(completeBackground),
                        badge = MusicRichRenderer.badge((24f * density).roundToInt().coerceAtLeast(20)),
                        outputChip = outputChip,
                        title = titleBmp,
                        artist = artistBmp,
                        previous = previousBmp,
                        previousThumb = MusicRichRenderer.sideThumb(
                            art = previousArt ?: art,
                            width = (28f * density).roundToInt().coerceAtLeast(24),
                            height = (size.height.value.coerceIn(88f, 126f) * density).roundToInt(),
                        ),
                        waveform = waveform,
                        next = nextBmp,
                        nextThumb = MusicRichRenderer.sideThumb(
                            art = nextArt ?: art,
                            width = (28f * density).roundToInt().coerceAtLeast(24),
                            height = (size.height.value.coerceIn(88f, 126f) * density).roundToInt(),
                        ),
                        like = likeBmp,
                        shuffle = shuffleBmp,
                        playing = true,
                    )
                } else {
                    MusicRichIdleSurface(
                        background = WidgetSurfaceFactory.glassCard(
                            fillArgb = tones.glass,
                            borderArgb = tones.glassBorder,
                            width = widthPx,
                            height = heightPx,
                            cornerPx = (heightPx * 0.22f).coerceIn(16f * density, 32f * density),
                        ),
                        title = titleBmp,
                        subtitle = artistBmp,
                    )
                }
            }
        }
    }

    companion object {
        val likedKey = booleanPreferencesKey("music_rich_liked")
    }
}

@Composable
private fun MusicRichIdleSurface(
    background: Bitmap,
    title: Bitmap,
    subtitle: Bitmap,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(top = 3.dp, bottom = 3.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 18.dp)
                .cornerRadius(22.dp)
                .background(ImageProvider(background))
                .clickable(actionRunCallback<MusicOpenPlayerAction>())
                .padding(horizontal = 22.dp, vertical = 8.dp),
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(provider = ImageProvider(title), contentDescription = "Greeting")
                Spacer(GlanceModifier.size(4.dp))
                Image(provider = ImageProvider(subtitle), contentDescription = "Idle line")
            }
        }
    }
}

@Composable
private fun MusicRichSurface(
    background: Bitmap,
    badge: Bitmap,
    outputChip: Bitmap?,
    title: Bitmap,
    artist: Bitmap,
    previous: Bitmap,
    previousThumb: Bitmap?,
    waveform: Bitmap,
    next: Bitmap,
    nextThumb: Bitmap?,
    like: Bitmap,
    shuffle: Bitmap?,
    playing: Boolean,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(top = 3.dp, bottom = 3.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 18.dp),
        ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 14.dp)
                .cornerRadius(22.dp)
                .background(ImageProvider(background))
                .clickable(actionRunCallback<MusicOpenPlayerAction>()),
        ) {
            Image(
                provider = ImageProvider(badge),
                contentDescription = "Music",
                modifier = GlanceModifier
                    .padding(start = 13.dp, top = 12.dp)
                    .size(24.dp),
            )

            if (outputChip != null) {
                Box(
                    modifier = GlanceModifier.fillMaxSize(),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Image(
                        provider = ImageProvider(outputChip),
                        contentDescription = "Audio output",
                        modifier = GlanceModifier.padding(top = 11.dp, end = 11.dp),
                    )
                }
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 88.dp, top = 53.dp, bottom = 46.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(provider = ImageProvider(title), contentDescription = "Song title")
                Spacer(GlanceModifier.size(4.dp))
                Image(provider = ImageProvider(artist), contentDescription = "Artist")
            }

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(top = 53.dp, end = 13.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(width = 58.dp, height = 42.dp)
                        .background(ColorProvider(Color(0x01000000), Color(0x01000000)))
                        .clickable(actionRunCallback<MusicPlayPauseAction>()),
                ) {
                    Spacer(GlanceModifier.fillMaxSize())
                }
            }

            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.BottomStart,
            ) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(previous),
                        contentDescription = "Previous",
                        modifier = GlanceModifier
                            .size(20.dp)
                            .clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Image(
                        provider = ImageProvider(waveform),
                        contentDescription = "Decorative audio waveform",
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Image(
                        provider = ImageProvider(next),
                        contentDescription = "Next",
                        modifier = GlanceModifier
                            .size(20.dp)
                            .clickable(actionRunCallback<MusicNextAction>()),
                    )
                    Spacer(GlanceModifier.width(16.dp))
                    Image(
                        provider = ImageProvider(like),
                        contentDescription = "Like",
                        modifier = GlanceModifier
                            .size(21.dp)
                            .clickable(actionRunCallback<MusicRichLikeAction>()),
                    )
                    if (shuffle != null) {
                        Spacer(GlanceModifier.width(16.dp))
                        Image(
                            provider = ImageProvider(shuffle),
                            contentDescription = "Shuffle",
                            modifier = GlanceModifier
                                .size(21.dp)
                                .clickable(actionRunCallback<MusicRichShuffleAction>()),
                        )
                    }
                }
            }
            }
        }
        if (previousThumb != null) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Image(
                    provider = ImageProvider(previousThumb),
                    contentDescription = "Previous song",
                    modifier = GlanceModifier
                        .size(width = 28.dp, height = 126.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<MusicPrevAction>()),
                )
            }
        }
        if (nextThumb != null) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Image(
                    provider = ImageProvider(nextThumb),
                    contentDescription = "Next song",
                    modifier = GlanceModifier
                        .size(width = 28.dp, height = 126.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<MusicNextAction>()),
                )
            }
        }
    }
}

private fun richOutputChip(
    context: Context,
    name: String,
    battery: Int?,
    density: Float,
): Bitmap? {
    if (name.isBlank()) return null
    val height = (23f * density).roundToInt().coerceAtLeast(28)
    val headset = WidgetIcons.tinted(
        context,
        R.drawable.ic_headset,
        0xFF303527.toInt(),
        (height * 0.54f).roundToInt().coerceAtLeast(12),
    )
    return WidgetSurfaceFactory.outputChip(
        context = context,
        label = name,
        fillArgb = 0xFFF4F0B4.toInt(),
        inkArgb = 0xFF303527.toInt(),
        heightPx = height,
        maxWidthPx = (154f * density).roundToInt().coerceAtLeast(height),
        headset = headset,
        trailing = battery?.takeIf { it in 0..100 }?.let { "$it%" },
    )
}

class MusicRichReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicRichWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicTicker.onWidgetPlacementChanged(context)
        MusicTicker.scope.launch { MusicPublisher.pushNow(context, force = true) }
    }

    override fun onDisabled(context: Context) {
        MusicTicker.onWidgetPlacementChanged(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == MusicTicker.ACTION_TICK) {
            MusicTicker.scope.launch {
                MusicPublisher.pushNow(context.applicationContext)
            }
        }
    }
}

class MusicRichLikeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        androidx.glance.appwidget.state.updateAppWidgetState(context, glanceId) { prefs ->
            prefs[MusicRichWidget.likedKey] = !(prefs[MusicRichWidget.likedKey] ?: false)
        }
        MusicRichWidget().update(context, glanceId)
    }
}

/** Open the app that owns the current media session, falling back to Auxio. */
class MusicOpenPlayerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val activePackage = MusicSessionReader.readActive(context)?.packageName.orEmpty()
        val packageName = activePackage.ifBlank { AUXIO_PACKAGE }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: if (packageName == AUXIO_PACKAGE) {
                Intent(Intent.ACTION_MAIN).setClassName(AUXIO_PACKAGE, AUXIO_ACTIVITY)
            } else {
                null
            }
        launchIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { intent ->
            runCatching { context.startActivity(intent) }
        }
    }
}

private const val AUXIO_PACKAGE = "org.oxycblt.auxio"
private const val AUXIO_ACTIVITY = "org.oxycblt.auxio.MainActivity"

/** Dispatches only a shuffle action explicitly advertised by the active media session. */
class MusicRichShuffleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicActionPolicy.dispatchThenRefresh(
            dispatch = { MusicTransport.toggleShuffle(context) },
            refresh = { MusicPublisher.request(context, force = true, immediate = true) },
        )
    }
}
