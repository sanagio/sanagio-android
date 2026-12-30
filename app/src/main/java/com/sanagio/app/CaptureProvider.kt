package com.sanagio.app

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands the camera a file of the app's own to write a photo to, and the
 * page (or the upload) the same file to read: files of cache/captures,
 * named by the app, reachable only through a permission granted for one
 * address at a time. It is what androidx's FileProvider does, for this one
 * folder.
 */
class CaptureProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun fileOf(uri: Uri): File {
        val name = uri.lastPathSegment ?: throw FileNotFoundException()
        if (name.contains('/') || name.contains("..")) throw FileNotFoundException()
        return File(dir(context!!), name)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(fileOf(uri), ParcelFileDescriptor.parseMode(mode))

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val f = fileOf(uri)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = cols.map { if (it == OpenableColumns.DISPLAY_NAME) f.name else if (it == OpenableColumns.SIZE) f.length() else null }
        return MatrixCursor(cols).apply { addRow(row) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0

    companion object {
        fun dir(c: Context): File = File(c.cacheDir, "captures").apply { mkdirs() }

        /** A new empty photo file and its address; older ones are cleared away. */
        fun newPhoto(c: Context): Uri {
            val d = dir(c)
            val old = System.currentTimeMillis() - 24 * 3600 * 1000
            d.listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
            val f = File(d, "photo-${System.currentTimeMillis()}.jpg")
            f.createNewFile()
            return Uri.parse("content://${c.packageName}.capture/${f.name}")
        }

        /** The camera, writing to a file of the app's own. */
        fun camera(photo: Uri): Intent =
            Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, photo)
                clipData = ClipData.newRawUri("", photo)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

        /** Whether the camera wrote something to the address. */
        fun written(c: Context, uri: Uri?): Boolean {
            val name = uri?.lastPathSegment ?: return false
            return File(dir(c), name).length() > 0
        }
    }
}
