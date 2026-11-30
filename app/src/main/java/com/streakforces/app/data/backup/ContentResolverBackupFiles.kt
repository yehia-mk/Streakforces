package com.streakforces.app.data.backup

import android.content.Context
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Files picked with the system's file picker (Storage Access Framework), so the app needs no
 * storage permission.
 */
class ContentResolverBackupFiles(context: Context) : BackupFiles {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun write(uri: String, text: String) = withContext(Dispatchers.IO) {
        // "wt" = write and truncate, so a shorter backup never leaves old text at the end.
        val stream = resolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException("can't open $uri")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    override suspend fun read(uri: String): String = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri.toUri()) ?: throw IOException("can't open $uri")
        stream.use { input ->
            val bytes = input.readNBytesCompat(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) throw IOException("file too big for a backup")
            bytes.toString(Charsets.UTF_8)
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        /** Years of daily data are well under 1 MB; anything this big isn't a backup. */
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
