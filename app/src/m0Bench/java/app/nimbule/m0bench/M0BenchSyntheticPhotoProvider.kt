package app.nimbule.m0bench

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Private M0Bench-only fixture source; it exposes no user's MediaStore content. */
class M0BenchSyntheticPhotoProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = fixture(uri).mimeType

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val data = fixture(uri)
        val columns = projection?.toList()?.toTypedArray()
            ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> data.fileName
                    OpenableColumns.SIZE -> fixtureFile(data.fileName).length()
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Synthetic fixtures are read-only")
        val file = fixtureFile(fixture(uri).fileName)
        if (!file.isFile) throw FileNotFoundException("Fixture not staged: ${file.name}")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Synthetic fixture provider is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Synthetic fixture provider is read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Synthetic fixture provider is read-only")

    private fun fixture(uri: Uri): Fixture = FIXTURES[uri.lastPathSegment]
        ?: throw FileNotFoundException("Unknown synthetic fixture URI")

    private fun fixtureFile(fileName: String): File {
        val directory = requireNotNull(context).getExternalFilesDir("m1-fixtures")
            ?: throw FileNotFoundException("App-specific fixture directory unavailable")
        val file = File(directory, fileName)
        if (file.canonicalFile.parentFile != directory.canonicalFile) {
            throw FileNotFoundException("Fixture path rejected")
        }
        return file
    }

    data class Fixture(val id: String, val fileName: String, val mimeType: String, val width: Int, val height: Int)

    companion object {
        private val FIXTURES = listOf(
            Fixture("jpeg-1080p", "jpeg-1080p.jpg", "image/jpeg", 1920, 1080),
            Fixture("jpeg-12mp", "jpeg-12mp.jpg", "image/jpeg", 4000, 3000),
            Fixture("jpeg-48mp", "jpeg-48mp.jpg", "image/jpeg", 8000, 6000),
            Fixture("png-1080p", "png-1080p.png", "image/png", 1920, 1080),
            Fixture("png-12mp", "png-12mp.png", "image/png", 4000, 3000),
            Fixture("png-48mp", "png-48mp.png", "image/png", 8000, 6000),
        ).associateBy(Fixture::id)

        fun fixtureIds(): List<String> = FIXTURES.keys.sorted()

        fun metadata(id: String): Fixture = FIXTURES[id]
            ?: throw IllegalArgumentException("Unknown synthetic photo fixture: $id")

        fun uri(context: android.content.Context, id: String): Uri {
            metadata(id)
            return Uri.Builder()
                .scheme("content")
                .authority("${context.packageName}.m1synthetic")
                .appendPath(id)
                .build()
        }
    }
}
