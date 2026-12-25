package com.marvelplayer.app

import android.app.Activity
import android.app.RecoverableSecurityException
import android.widget.Toast
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest

enum class MediaKind { VIDEO, AUDIO }

data class MediaItem(
    val id: Long,
    val title: String,
    val uri: Uri,
    val durationMs: Long,
    val sizeBytes: Long,
    val kind: MediaKind
)

class MediaRepository(private val context: Context) {

    fun loadAllMedia(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        result += queryCollection(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            kind = MediaKind.VIDEO,
            mimeFilter = null
        )
        result += queryCollection(
            collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            kind = MediaKind.AUDIO,
            mimeFilter = "audio/mpeg"
        )
        return result.sortedByDescending { it.id }
    }

    private fun queryCollection(
        collection: Uri,
        kind: MediaKind,
        mimeFilter: String?
    ): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.SIZE
        )

        val selection = mimeFilter?.let { "${MediaStore.MediaColumns.MIME_TYPE} = ?" }
        val selectionArgs = mimeFilter?.let { arrayOf(it) }

        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                items += MediaItem(
                    id = id,
                    title = cursor.getString(nameCol) ?: "Nomsiz",
                    uri = uri,
                    durationMs = cursor.getLong(durCol),
                    sizeBytes = cursor.getLong(sizeCol),
                    kind = kind
                )
            }
        }
        return items
    }
}

// Android 11+: tizimning oʻzi tasdiq soʻraydi. Pastroqda null qaytadi.
fun buildDeleteRequest(activity: Activity, uris: List<Uri>): IntentSenderRequest? {
    if (uris.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val pendingIntent = MediaStore.createDeleteRequest(activity.contentResolver, uris)
    return IntentSenderRequest.Builder(pendingIntent.intentSender).build()
}

// Android 10 va undan pasti
fun deleteDirectly(context: Context, uri: Uri): IntentSenderRequest? {
    return try {
        context.contentResolver.delete(uri, null, null)
        null
    } catch (e: SecurityException) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
            IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()
        } else {
            Toast.makeText(context, "Faylni oʻchirib boʻlmadi", Toast.LENGTH_SHORT).show()
            null
        }
    }
}
