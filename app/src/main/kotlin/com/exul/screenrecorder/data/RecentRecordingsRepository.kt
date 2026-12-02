package com.exul.screenrecorder.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class RecordingItem(
    val id: String,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val dateModifiedMs: Long,
    val durationMs: Long = 0L,
    val mimeType: String = "video/mp4",
)

class RecentRecordingsRepository(private val context: Context) {

    suspend fun getRecentRecordings(outputDirPath: String): List<RecordingItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<RecordingItem>()

        // 1. Consultar MediaStore (Movies/ScreenRecorder) - funciona sin MANAGE_EXTERNAL_STORAGE
        items += queryMediaStore()

        // 2. Consultar carpeta personalizada (SAF content:// o ruta File)
        if (outputDirPath.startsWith("content://")) {
            items += querySafTree(Uri.parse(outputDirPath))
        } else if (outputDirPath.isNotBlank()) {
            items += scanDirectory(File(outputDirPath))
        }

        // 3. Carpeta de respaldo privada de la app
        context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let { dir ->
            items += scanDirectory(dir)
        }

        items
            .distinctBy { "${it.name}|${it.sizeBytes}" }
            .sortedByDescending { it.dateModifiedMs }
            .take(MAX_RECENT)
    }

    private fun queryMediaStore(): List<RecordingItem> {
        val result = mutableListOf<RecordingItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.MIME_TYPE,
        )
        val selection = "${MediaStore.Video.Media.IS_PENDING} = 0 AND ${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%${Environment.DIRECTORY_MOVIES}/ScreenRecorder%")
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext() && result.size < MAX_RECENT * 2) {
                    val id = cursor.getLong(idCol)
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val name = cursor.getString(nameCol) ?: continue
                    val dateSec = cursor.getLong(dateCol)
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val mime = cursor.getString(mimeCol) ?: mimeFromName(name)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    result += RecordingItem(
                        id = "ms_$id",
                        uri = contentUri,
                        name = name,
                        sizeBytes = size,
                        dateModifiedMs = dateSec * 1_000L,
                        durationMs = durationMs,
                        mimeType = mime,
                    )
                }
            }
        }
        return result
    }

    private fun querySafTree(treeUri: Uri): List<RecordingItem> {
        val result = mutableListOf<RecordingItem>()
        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (!mime.startsWith("video/") && ext !in VIDEO_EXTS) continue
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val docId = cursor.getString(idCol)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    result += RecordingItem(
                        id = docUri.toString(),
                        uri = docUri,
                        name = name,
                        sizeBytes = size,
                        dateModifiedMs = cursor.getLong(dateCol),
                        mimeType = if (mime.startsWith("video/")) mime else mimeFromName(name),
                    )
                }
            }
        }
        return result
    }

    private fun scanDirectory(dir: File): List<RecordingItem> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.length() > 0L && f.extension.lowercase() in VIDEO_EXTS }
            ?.map { f ->
                RecordingItem(
                    id = f.absolutePath,
                    uri = Uri.fromFile(f),
                    name = f.name,
                    sizeBytes = f.length(),
                    dateModifiedMs = f.lastModified(),
                    mimeType = mimeFromName(f.name),
                )
            }
            ?: emptyList()
    }

    private fun mimeFromName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "webm" -> "video/webm"
        "ogg"  -> "video/ogg"
        "3gp"  -> "video/3gpp"
        else   -> "video/mp4"
    }

    companion object {
        private const val MAX_RECENT = 5
        private val VIDEO_EXTS = setOf("mp4", "webm", "ogg", "3gp")
    }
}
