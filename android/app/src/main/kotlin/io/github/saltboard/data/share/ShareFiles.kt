// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.share

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Files of the share image (docs/ux-activity-extras.md 3.4). The PNG is written by
 * [Bitmap.compress], which writes no EXIF or GPS metadata, to `cacheDir/share/` only; it leaves the
 * app through a [FileProvider] content URI with a one-off read grant (no other app can list or read
 * the folder) or, on "Save image", as a copy in Pictures/Saltboard. Old share files are deleted
 * before each new one and at app start (`CacheJanitor`).
 */
object ShareFiles {
    private const val DIR = "share"
    private const val PICTURES_SUBDIR = "Saltboard"
    const val MIME = "image/png"

    /** Authority of the app's share FileProvider (AndroidManifest.xml, res/xml/share_paths.xml). */
    fun authority(context: Context): String = "${context.packageName}.share"

    /** The folder of the share images inside the app's [cacheDir]. */
    fun directory(cacheDir: File): File = File(cacheDir, DIR)

    /** Deletes every earlier share image. */
    fun clean(cacheDir: File) {
        directory(cacheDir).listFiles()?.forEach { it.delete() }
    }

    /**
     * Writes [bitmap] as `cacheDir/share/[name]` (old files removed first) and returns the file.
     */
    fun writePng(context: Context, bitmap: Bitmap, name: String): File {
        clean(context.cacheDir)
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG encoding failed" }
        }
        return file
    }

    /**
     * The chooser for [file]: `ACTION_SEND` of one PNG with a read grant, and a [ClipData] whose
     * label is the text summary, which starts with the sport ("Running, 8.04 km, 1:07:33, Sunday 22
     * November"), that apps may use as alt text.
     */
    fun chooser(context: Context, file: File, summary: String, title: String): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, authority(context), file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, summary, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }

    /**
     * Copies [bitmap] into Pictures/Saltboard through MediaStore (no permission on API 29+). False
     * on failure.
     */
    fun saveToPictures(context: Context, bitmap: Bitmap, name: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, MIME)
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$PICTURES_SUBDIR",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val ok =
                resolver.openOutputStream(uri)?.use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                    ?: false
            if (!ok) {
                resolver.delete(uri, null, null)
                return false
            }
            resolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                },
                null,
                null,
            )
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }
}
