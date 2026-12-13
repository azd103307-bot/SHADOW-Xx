package com.shadow.cad

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/**
 * Small test-only document provider used as a deterministic Storage Access Framework target.
 * It lets the instrumentation test exercise MainActivity's real ContentResolver read/write path.
 */
class TestDocumentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "application/json"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val file = documentFile(requireNotNull(context))
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> "cad-ui-roundtrip.json"
                    OpenableColumns.SIZE -> if (file.exists()) file.length() else 0L
                    else -> null
                }
            }.toTypedArray())
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val flags = if (mode.contains("w")) {
            ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_TRUNCATE or
                ParcelFileDescriptor.MODE_WRITE_ONLY
        } else {
            ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(documentFile(requireNotNull(context)), flags)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Insert is not supported by the test document provider.")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Delete is not supported by the test document provider.")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = throw UnsupportedOperationException("Update is not supported by the test document provider.")

    companion object {
        const val CONTENT_URI = "content://com.shadow.cad.testdocuments/design.json"
        private const val DOCUMENT_FILE = "cad-ui-roundtrip.json"

        private fun documentFile(context: Context): File = File(context.cacheDir, DOCUMENT_FILE)

        fun readSavedDocument(context: Context): String = documentFile(context).readText(Charsets.UTF_8)
    }
}
