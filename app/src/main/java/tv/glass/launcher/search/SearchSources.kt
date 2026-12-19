package tv.glass.launcher.search

import android.Manifest
import android.content.Context
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.BaseColumns
import android.provider.MediaStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Files on this device that match a query (MediaStore videos, music and photos). */
object LocalMedia {
    class Item(val uri: Uri, val title: String, val kind: String, val mime: String, val size: Long)

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun search(ctx: Context, q: String): List<Item> {
        val out = ArrayList<Item>()
        val sources = listOf(
            Pair(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Video"),
            Pair(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Music"),
            Pair(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Photo")
        )
        for ((base, kind) in sources) {
            try {
                ctx.contentResolver.query(base,
                    arrayOf(BaseColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.MIME_TYPE),
                    MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", arrayOf("%" + q + "%"),
                    MediaStore.MediaColumns.DATE_ADDED + " DESC")?.use { c ->
                    var n = 0
                    while (c.moveToNext() && n < 8) {
                        out.add(Item(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "?", kind,
                            c.getString(3) ?: "*/*", c.getLong(2)))
                        n++
                    }
                }
            } catch (e: Exception) { }
        }
        return out
    }

    fun open(ctx: Context, item: Item): Boolean {
        return try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * Optional movie and TV metadata from The Movie Database. It only works when the user adds their own
 * TMDB key (v3 API key or v4 read token) in Settings. No key, no requests.
 */
object TmdbClient {
    class Result(val title: String, val year: String, val type: String, val rating: Double, val overview: String)

    @Throws(Exception::class)
    fun search(key: String, q: String): List<Result> {
        val bearer = key.length > 60
        val url = "https://api.themoviedb.org/3/search/multi?include_adult=false&query=" +
            URLEncoder.encode(q, "UTF-8") + if (bearer) "" else "&api_key=" + URLEncoder.encode(key, "UTF-8")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 8000
        if (bearer) c.setRequestProperty("Authorization", "Bearer $key")
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
            val out = ArrayList<Result>()
            for (i in 0 until arr.length()) {
                if (out.size >= 10) break
                val o = arr.getJSONObject(i)
                val type = o.optString("media_type")
                if (type != "movie" && type != "tv") continue
                val title = o.optString("title", o.optString("name", ""))
                if (title.isEmpty()) continue
                val date = o.optString("release_date", o.optString("first_air_date", ""))
                out.add(Result(title, if (date.length >= 4) date.substring(0, 4) else "",
                    if (type == "movie") "Movie" else "TV show", o.optDouble("vote_average", 0.0), o.optString("overview", "")))
            }
            return out
        } finally {
            c.disconnect()
        }
    }
}
