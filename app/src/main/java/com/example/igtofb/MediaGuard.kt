package com.example.igtofb

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.StatFs
import java.io.File

object MediaGuard {
    private const val MIN_FREE_BYTES = 500L * 1024L * 1024L

    fun hasEnoughStorage(context: Context): Boolean {
        val stat = StatFs(context.filesDir.absolutePath)
        return stat.availableBytes >= MIN_FREE_BYTES
    }

    fun getDurationSeconds(videoFile: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val ms = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            ms / 1000L
        } catch (_: Exception) {
            0L
        } finally {
            retriever.release()
        }
    }
}
