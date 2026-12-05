package com.chousince.carvideo

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** [subtitle] is the subfolder the video is in, or empty for the top of the chosen folder. */
data class VideoItem(val uri: Uri, val title: String, val subtitle: String, val modified: Long)

/**
 * Lists the videos inside the one folder the user picked in the phone app
 * (subfolders included), newest first. Nothing outside that folder is visible.
 */
object VideoRepository {
    private const val PREFS = "folder"
    private const val KEY_TREE = "tree_uri"

    fun folderUri(ctx: Context): Uri? {
        val s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE, null) ?: return null
        val uri = Uri.parse(s)
        val stillAllowed = ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        return if (stillAllowed) uri else null
    }

    fun hasFolder(ctx: Context) = folderUri(ctx) != null

    fun setFolder(ctx: Context, uri: Uri) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TREE, uri.toString()).apply()
    }

    /** Readable name of the chosen folder, e.g. "Kids videos". */
    fun folderName(ctx: Context): String? {
        val tree = folderUri(ctx) ?: return null
        val docId = DocumentsContract.getTreeDocumentId(tree)
        return docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { docId }
    }

    fun load(ctx: Context, limit: Int): List<VideoItem> {
        val tree = folderUri(ctx) ?: return emptyList()
        val result = mutableListOf<VideoItem>()
        try {
            walk(ctx, tree, DocumentsContract.getTreeDocumentId(tree), "", result, depth = 0)
        } catch (_: Exception) {
            // folder removed or access revoked
        }
        return result.sortedByDescending { it.modified }.take(limit)
    }

    private fun walk(ctx: Context, tree: Uri, parentId: String, path: String,
                     out: MutableList<VideoItem>, depth: Int) {
        if (depth > 6 || out.size > 5000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val subfolders = mutableListOf<Pair<String, String>>()
        ctx.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: ""
                val mime = c.getString(2) ?: ""
                if (name.startsWith(".")) continue
                when {
                    mime == DocumentsContract.Document.MIME_TYPE_DIR -> subfolders += id to name
                    mime.startsWith("video/") -> out += VideoItem(
                        DocumentsContract.buildDocumentUriUsingTree(tree, id),
                        name.substringBeforeLast('.').ifBlank { name },
                        path,
                        c.getLong(3)
                    )
                }
            }
        }
        subfolders.forEach { (id, name) ->
            walk(ctx, tree, id, if (path.isEmpty()) name else "$path / $name", out, depth + 1)
        }
    }
}
