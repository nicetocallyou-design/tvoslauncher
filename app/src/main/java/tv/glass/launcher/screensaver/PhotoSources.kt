package tv.glass.launcher.screensaver

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import tv.glass.launcher.settings.GlobalPrefs

object PhotoSources {
    data class Bucket(val id: String, val name: String, val count: Int)

    fun slides(ctx: Context): List<SlideshowView.Slide> {
        val g = GlobalPrefs(ctx)
        val out = ArrayList<SlideshowView.Slide>()
        if (g.ssBuiltin) for (i in 0 until 12) out.add(SlideshowView.Slide(i, null))
        for (s in g.sources()) {
            if (!s.enabled) continue
            val uris = when (s.kind) {
                "tree" -> listTree(ctx, Uri.parse(s.key), 200)
                "bucket" -> listBucket(ctx, s.key, 200)
                else -> emptyList()
            }
            uris.forEach { out.add(SlideshowView.Slide(0, it)) }
        }
        if (out.isEmpty()) for (i in 0 until 12) out.add(SlideshowView.Slide(i, null))
        return out
    }

    /** Images directly inside a folder the user granted through the system picker (not recursive). */
    fun listTree(ctx: Context, tree: Uri, cap: Int): List<Uri> {
        val out = ArrayList<Uri>()
        try {
            val docId = DocumentsContract.getTreeDocumentId(tree)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            ctx.contentResolver.query(children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < cap) {
                    val mime = c.getString(1) ?: ""
                    if (mime.startsWith("image/")) out.add(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)))
                }
            }
        } catch (e: Exception) { }
        return out
    }

    fun listBucket(ctx: Context, bucketId: String, cap: Int): List<Uri> {
        val out = ArrayList<Uri>()
        try {
            ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                MediaStore.Images.Media.BUCKET_ID + "=?", arrayOf(bucketId),
                MediaStore.Images.Media.DATE_ADDED + " DESC")?.use { c ->
                while (c.moveToNext() && out.size < cap) {
                    out.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)))
                }
            }
        } catch (e: Exception) { }
        return out
    }

    /** Gallery folders on the device (needs READ_EXTERNAL_STORAGE). */
    fun buckets(ctx: Context): List<Bucket> {
        val ids = LinkedHashMap<String, Pair<String, Int>>()
        try {
            ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.BUCKET_ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME),
                null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: "Pictures"
                    val old = ids[id]
                    ids[id] = Pair(name, (old?.second ?: 0) + 1)
                }
            }
        } catch (e: Exception) { }
        return ids.map { Bucket(it.key, it.value.first, it.value.second) }.sortedBy { it.name.lowercase() }
    }
}
