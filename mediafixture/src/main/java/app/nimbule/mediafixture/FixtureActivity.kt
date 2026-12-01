package app.nimbule.mediafixture

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import java.util.UUID

/** Creates and removes only this package's deterministic MediaStore test images. */
class FixtureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            when (intent.getStringExtra(EXTRA_ACTION)) {
                ACTION_CREATE -> createFixtures()
                ACTION_MODIFY -> modifyFixture()
                ACTION_DELETE -> deleteFixtures()
                else -> error("Expected create, modify, or delete action")
            }
        } catch (error: Exception) {
            Log.e(TAG, "FIXTURE_ERROR action=${intent.getStringExtra(EXTRA_ACTION)}", error)
        } finally {
            finish()
        }
    }

    private fun createFixtures() {
        val created = LinkedHashSet<String>()
        preferences().edit().remove(KEY_NAMES).commit()
        val runId = UUID.randomUUID().toString().take(8)
        FIXTURE_COLORS.forEachIndexed { index, color ->
            val name = "${PREFIX}${runId}_${index + 1}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NimbuleM23Fixtures")
                put(MediaStore.Images.Media.IS_PENDING, 1)
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            }
            val uri = requireNotNull(contentResolver.insert(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            )) { "MediaStore insert returned null for $name" }
            try {
                val bitmap = fixtureBitmap(color, index + 1)
                try {
                    requireNotNull(contentResolver.openOutputStream(uri, "w")).use { stream ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream))
                    }
                } finally {
                    bitmap.recycle()
                }
                check(contentResolver.update(uri, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null) == 1) { "Could not publish $name" }
                created += name
                check(preferences().edit().putStringSet(KEY_NAMES, created).commit()) {
                    "Could not persist names of the fixture images created by this test app"
                }
            } catch (error: Exception) {
                contentResolver.delete(uri, null, null)
                throw error
            }
        }
        Log.i(TAG, "FIXTURE_CREATED count=${created.size} names=${created.joinToString(",")}")
    }

    private fun modifyFixture() {
        val item = ownFixtures().firstOrNull() ?: error("No fixture exists")
        val uri = item.second
        val bitmap = fixtureBitmap(Color.MAGENTA, 9)
        try {
            requireNotNull(contentResolver.openOutputStream(uri, "w")).use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream))
            }
        } finally {
            bitmap.recycle()
        }
        val version = MediaStore.getVersion(this, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val generation = contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.GENERATION_MODIFIED),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else -1L
        } ?: -1L
        Log.i(TAG, "FIXTURE_MODIFIED name=${item.first} version=$version generation=$generation")
    }

    private fun deleteFixtures() {
        val items = ownFixtures()
        items.forEach { (_, uri) -> contentResolver.delete(uri, null, null) }
        preferences().edit().remove(KEY_NAMES).commit()
        Log.i(TAG, "FIXTURE_DELETED count=${items.size}")
    }

    private fun ownFixtures(): List<Pair<String, android.net.Uri>> {
        val names = preferences().getStringSet(KEY_NAMES, emptySet()).orEmpty().toList()
        if (names.isEmpty()) return emptyList()
        val result = ArrayList<Pair<String, android.net.Uri>>()
        val placeholders = names.joinToString(",") { "?" }
        contentResolver.query(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
            "${MediaStore.Images.Media.DISPLAY_NAME} IN ($placeholders) AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?",
            names.toTypedArray() + "Pictures/NimbuleM23Fixtures/",
            "${MediaStore.Images.Media.DATE_TAKEN} ASC",
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn)
                result += name to ContentUris.withAppendedId(
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    id,
                )
            }
        }
        return result
    }

    private fun preferences() = getSharedPreferences("fixture_owner", MODE_PRIVATE)

    private fun fixtureBitmap(color: Int, index: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(color)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textSize = 110f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("NIMBULE TEST $index", 600f, 470f, paint)
        return bitmap
    }

    companion object {
        const val TAG = "NimbuleMediaFixture"
        const val EXTRA_ACTION = "fixture.action"
        const val ACTION_CREATE = "create"
        const val ACTION_MODIFY = "modify"
        const val ACTION_DELETE = "delete"
        private const val PREFIX = "NimbuleM23Synthetic_"
        private const val KEY_NAMES = "owned_fixture_names"
        private val FIXTURE_COLORS = listOf(Color.rgb(0x24, 0x67, 0xC9), Color.rgb(0x19, 0x86, 0x62), Color.rgb(0xC7, 0x54, 0x25))
    }
}
