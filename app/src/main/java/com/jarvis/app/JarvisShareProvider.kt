package com.jarvis.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

class JarvisShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String {
        validateUri(uri)
        return "image/jpeg"
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        validateUri(uri)
        val file = sharedPhoto()
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> file.name
                    OpenableColumns.SIZE -> file.length()
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        validateUri(uri)
        require(mode == "r") { "Photo sharing is read-only" }
        return ParcelFileDescriptor.open(sharedPhoto(), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only provider")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only provider")

    private fun validateUri(uri: Uri) {
        require(uri.authority == "${requireNotNull(context).packageName}.share") {
            "Unknown share authority"
        }
        require(uri.pathSegments == listOf("images", "share.jpg")) {
            "Unknown shared file"
        }
    }

    private fun sharedPhoto(): File {
        val cacheDirectory = requireNotNull(context).cacheDir
        val sharedDirectory = File(cacheDirectory, "shared")
        val file = File(sharedDirectory, "share.jpg")
        require(file.isFile && file.canonicalFile.parentFile == sharedDirectory.canonicalFile) {
            "No photo is ready to share"
        }
        return file
    }
}
