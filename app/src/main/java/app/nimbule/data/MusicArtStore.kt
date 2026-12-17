package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.io.File

/** Latest album art on disk, bound to a track identity through one atomic manifest. */
object MusicArtStore {
    private const val STATE = "nimbule_album_art_state.txt"
    private const val LEGACY_POINTER = "nimbule_album_art_pointer.txt"
    private const val LEGACY_TITLE = "nimbule_album_art_title.txt"
    private const val LEGACY_ART = "nimbule_album_art.jpg"
    @Volatile private var cachedName: String? = null
    @Volatile private var cachedBitmap: Bitmap? = null
    private val cacheLock = Any()
    private val bitmapCacheEpoch = MusicArtCacheEpoch()
    private val fileLocks = Array(32) { Any() }
    private val fileLeases = ArtworkFileLeases()

    enum class Source(val precedence: Int) {
        APP_ICON(0), NOTIFICATION(1), SESSION(2)
    }

    internal fun shouldReplace(current: Source?, incoming: Source): Boolean =
        current == null || incoming.precedence >= current.precedence

    internal fun shouldEnrichArtwork(current: Source?, explicitMetadataRefresh: Boolean): Boolean =
        explicitMetadataRefresh || current != Source.SESSION

    private data class StoredArt(
        val fileName: String,
        val identity: String?,
        val fallbackIdentity: String? = null,
        val source: Source = Source.APP_ICON,
    )

    internal class PreparedArt internal constructor(
        val fileName: String,
        val identity: String?,
        val fallbackIdentity: String?,
        val hash: String,
        val source: Source,
        internal val lease: ArtworkFileLeases.Lease,
    )

    fun save(
        context: Context,
        bitmap: Bitmap?,
        identity: String? = null,
        fallbackIdentity: String? = null,
        knownFingerprint: String? = null,
        source: Source = Source.SESSION,
    ): String {
        if (bitmap == null) {
            clear(context)
            return ""
        }
        val prepared = prepare(context, bitmap, identity, fallbackIdentity, knownFingerprint, source)
        try {
            commit(context, prepared)
        } finally {
            discard(context, prepared)
        }
        return prepared.hash
    }

    /** Expensive hashing/encoding runs before the publication-generation lock is acquired. */
    internal fun prepare(
        context: Context,
        bitmap: Bitmap,
        identity: String?,
        fallbackIdentity: String?,
        knownFingerprint: String? = null,
        source: Source = Source.SESSION,
    ): PreparedArt {
        val hash = knownFingerprint?.takeIf { it.matches(SHA256_PATTERN) } ?: fingerprint(bitmap)
        val dest = File(context.filesDir, "nimbule_art_$hash.jpg")
        val current = readStoredArt(context)
        val boundIdentity = identity ?: current?.takeIf { it.fileName == dest.name }?.identity
        val boundFallbackIdentity = fallbackIdentity
            ?: current?.takeIf { it.fileName == dest.name }?.fallbackIdentity
        val lease = synchronized(fileLock(dest.name)) {
            if (!dest.exists()) writeBitmapAtomically(dest, bitmap)
            fileLeases.acquire(dest.name)
        }
        return PreparedArt(dest.name, boundIdentity, boundFallbackIdentity, hash, source, lease)
    }

    /** Atomically makes a previously staged artwork file current. */
    @Synchronized
    internal fun commit(context: Context, prepared: PreparedArt): Boolean {
        synchronized(fileLock(prepared.fileName)) {
            val dest = File(context.filesDir, prepared.fileName)
            check(validArtFileName(prepared.fileName) && dest.exists()) { "Prepared artwork is unavailable" }
            val current = readStoredArt(context)
            val sameSubject = current != null && (
                current.identity == prepared.identity ||
                    current.fallbackIdentity == prepared.identity ||
                    prepared.fallbackIdentity == current.identity ||
                    (current.fallbackIdentity != null && current.fallbackIdentity == prepared.fallbackIdentity)
                )
            if (sameSubject && !shouldReplace(current.source, prepared.source)) return false
            if (current?.fileName == prepared.fileName && current.identity == prepared.identity &&
                current.fallbackIdentity == prepared.fallbackIdentity && current.source == prepared.source
            ) return false
            writeStateAtomically(context, StoredArt(prepared.fileName, prepared.identity, prepared.fallbackIdentity, prepared.source))
            File(context.filesDir, LEGACY_POINTER).delete()
            File(context.filesDir, LEGACY_TITLE).delete()
            File(context.filesDir, LEGACY_ART).delete()
            pruneOld(context, keep = prepared.fileName)
            if (cachedName != prepared.fileName) clearCache()
            return true
        }
    }

    @Synchronized
    internal fun discard(context: Context, prepared: PreparedArt) {
        synchronized(fileLock(prepared.fileName)) {
            if (!prepared.lease.release()) return
            val current = readStoredArt(context)
            if (current?.fileName != prepared.fileName && fileLeases.referenceCount(prepared.fileName) == 0) {
                File(context.filesDir, prepared.fileName).delete()
            }
        }
    }

    /** Load only artwork associated with one of the caller's current track identities. */
    fun load(
        context: Context,
        expectedIdentity: String? = null,
        expectedFallbackIdentity: String? = null,
    ): Bitmap? {
        val state = readStoredArt(context) ?: return null
        if (expectedIdentity == null && expectedFallbackIdentity == null) return null
        if (!MusicArtIdentity.matchesStored(
                expectedIdentity,
                expectedFallbackIdentity,
                state.identity,
                state.fallbackIdentity,
            )
        ) return null
        val named = File(context.filesDir, state.fileName).takeIf { it.exists() }
            ?: File(context.filesDir, LEGACY_ART).takeIf { it.exists() }
            ?: return null
        val cacheGeneration = synchronized(cacheLock) {
            if (cachedName == named.name) return cachedBitmap
            bitmapCacheEpoch.capture()
        }
        val decoded = BitmapFactory.decodeFile(named.absolutePath)
        if (readStoredArt(context)?.fileName != named.name) return null
        synchronized(cacheLock) {
            if (bitmapCacheEpoch.isCurrent(cacheGeneration)) {
                cachedName = named.name
                cachedBitmap = decoded
            }
        }
        return decoded
    }

    fun loadForTrack(context: Context, track: MusicNowPlaying): Bitmap? {
        val state = readStoredArt(context) ?: return null
        if (!MusicArtIdentity.matchesStored(track, state.identity, state.fallbackIdentity)) return null
        val named = File(context.filesDir, state.fileName).takeIf { it.exists() }
            ?: File(context.filesDir, LEGACY_ART).takeIf { it.exists() }
            ?: return null
        val cacheGeneration = synchronized(cacheLock) {
            if (cachedName == named.name) return cachedBitmap
            bitmapCacheEpoch.capture()
        }
        val decoded = BitmapFactory.decodeFile(named.absolutePath)
        val latest = readStoredArt(context) ?: return null
        if (latest.fileName != named.name ||
            !MusicArtIdentity.matchesStored(track, latest.identity, latest.fallbackIdentity)
        ) return null
        synchronized(cacheLock) {
            if (bitmapCacheEpoch.isCurrent(cacheGeneration)) {
                cachedName = named.name
                cachedBitmap = decoded
            }
        }
        return decoded
    }

    @Synchronized
    fun hasPrimaryArtForIdentity(context: Context, identity: String): Boolean {
        val state = readStoredArt(context) ?: return false
        return state.identity == identity && File(context.filesDir, state.fileName).exists()
    }

    /** Fast manifest-only lookup used by transport-state publication; does not decode the image. */
    @Synchronized
    fun hashForTrack(context: Context, track: MusicNowPlaying): String? {
        val state = readStoredArt(context) ?: return null
        if (!MusicArtIdentity.matchesStored(track, state.identity, state.fallbackIdentity)) return null
        if (!File(context.filesDir, state.fileName).isFile) return null
        return state.fileName.removePrefix("nimbule_art_").removeSuffix(".jpg")
            .takeIf { it.matches(SHA256_PATTERN) }
    }

    @Synchronized
    fun hasArtworkForTrack(context: Context, track: MusicNowPlaying): Boolean =
        hashForTrack(context, track) != null

    /** Only session artwork is final: placeholders and notification previews may be enriched. */
    @Synchronized
    fun hasSessionArtworkForTrack(context: Context, track: MusicNowPlaying): Boolean {
        val state = readStoredArt(context) ?: return false
        return state.source == Source.SESSION &&
            MusicArtIdentity.matchesStored(track, state.identity, state.fallbackIdentity) &&
            File(context.filesDir, state.fileName).isFile
    }

    @Synchronized
    fun sourceForTrack(context: Context, track: MusicNowPlaying): Source? {
        val state = readStoredArt(context) ?: return null
        return state.source.takeIf {
            MusicArtIdentity.matchesStored(track, state.identity, state.fallbackIdentity) &&
                File(context.filesDir, state.fileName).isFile
        }
    }

    @Synchronized
    fun currentHash(context: Context): String {
        val name = readStoredArt(context)?.fileName ?: return ""
        return name.removePrefix("nimbule_art_").removeSuffix(".jpg")
    }

    @Synchronized
    fun clear(context: Context) {
        clearCache()
        AtomicFile(File(context.filesDir, STATE)).delete()
        File(context.filesDir, LEGACY_POINTER).delete()
        File(context.filesDir, LEGACY_TITLE).delete()
        File(context.filesDir, LEGACY_ART).delete()
        context.filesDir.listFiles { f -> f.name.startsWith("nimbule_art_") }?.forEach { file ->
            synchronized(fileLock(file.name)) {
                if (fileLeases.referenceCount(file.name) == 0) file.delete()
            }
        }
    }

    fun fingerprint(bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(ByteBuffer.allocate(8).putInt(w).putInt(h).array())
        val row = IntArray(w)
        val rowBytes = ByteBuffer.allocate(w * Int.SIZE_BYTES)
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            rowBytes.clear()
            row.forEach(rowBytes::putInt)
            digest.update(rowBytes.array(), 0, rowBytes.position())
        }
        return digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }
    }

    private fun readStoredArt(context: Context): StoredArt? {
        val manifest = AtomicFile(File(context.filesDir, STATE))
        val current = try {
            manifest.openRead().bufferedReader().use { reader ->
                val name = reader.readLine()?.takeIf(::validArtFileName) ?: return@use null
                StoredArt(
                    name,
                    reader.readLine()?.takeIf(String::isNotBlank),
                    reader.readLine()?.takeIf(String::isNotBlank),
                    reader.readLine()?.let { runCatching { Source.valueOf(it) }.getOrNull() } ?: Source.APP_ICON,
                )
            }
        } catch (_: Exception) {
            null
        }
        if (current != null && File(context.filesDir, current.fileName).exists()) return current

        // Read the pre-M2.5 pointer for migration. Its title-only binding is intentionally not
        // trusted for a track-specific widget read; the next valid artwork save writes a manifest.
        val pointer = File(context.filesDir, LEGACY_POINTER)
        if (!pointer.exists()) return null
        val name = runCatching { pointer.readText().trim() }.getOrNull()
            ?.takeIf(::validArtFileName) ?: return null
        return StoredArt(name, null).takeIf { File(context.filesDir, name).exists() }
    }

    private fun writeBitmapAtomically(dest: File, bitmap: Bitmap) {
        val atomic = AtomicFile(dest)
        val output = atomic.startWrite()
        var scaled: Bitmap? = null
        try {
            val source = if (bitmap.width > 512 || bitmap.height > 512) {
                val scale = 512f / maxOf(bitmap.width, bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                ).also { scaled = it }
            } else {
                bitmap
            }
            check(source.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                "Unable to encode album artwork"
            }
            atomic.finishWrite(output)
        } catch (failure: Throwable) {
            atomic.failWrite(output)
            throw failure
        } finally {
            scaled?.recycle()
        }
    }

    private fun writeStateAtomically(context: Context, state: StoredArt) {
        val atomic = AtomicFile(File(context.filesDir, STATE))
        val output = atomic.startWrite()
        try {
            output.write(
                "${state.fileName}\n${state.identity.orEmpty()}\n${state.fallbackIdentity.orEmpty()}\n${state.source.name}\n"
                    .toByteArray(Charsets.UTF_8),
            )
            output.fd.sync()
            atomic.finishWrite(output)
        } catch (failure: Throwable) {
            atomic.failWrite(output)
            throw failure
        }
    }

    private fun validArtFileName(name: String): Boolean =
        name.startsWith("nimbule_art_") && name.endsWith(".jpg") &&
            File(name).name == name && !name.contains("..")

    private fun pruneOld(context: Context, keep: String) {
        context.filesDir.listFiles { f ->
            f.name.startsWith("nimbule_art_") && f.name != keep
        }?.forEach { file ->
            synchronized(fileLock(file.name)) {
                val current = readStoredArt(context)
                if (current?.fileName != file.name && fileLeases.referenceCount(file.name) == 0) {
                    file.delete()
                }
            }
        }
    }

    private fun fileLock(fileName: String): Any =
        fileLocks[(fileName.hashCode() and Int.MAX_VALUE) % fileLocks.size]

    private fun clearCache() {
        synchronized(cacheLock) {
            bitmapCacheEpoch.invalidate()
            cachedName = null
            cachedBitmap = null
        }
    }

    /** Drops the decoded art reference without recycling a bitmap an in-flight renderer may hold. */
    fun trimMemory(): Int = synchronized(cacheLock) {
        val bytes = cachedBitmap?.allocationByteCount ?: 0
        bitmapCacheEpoch.invalidate()
        cachedName = null
        cachedBitmap = null
        bytes
    }

    private val SHA256_PATTERN = Regex("[0-9a-f]{64}")
}
