package tv.glass.launcher.media

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import tv.glass.launcher.settings.Prefs
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Reads real Android media sessions. This needs "notification access" (granted by the user once);
 * without it nothing is shown and nothing is invented.
 */
object MediaMonitor {
    class Snapshot(
        val pkg: String, val appLabel: String, val title: String?, val artist: String?, val album: String?,
        val art: Bitmap?, val playing: Boolean, val position: Long, val duration: Long,
        val canPlayPause: Boolean, val canPrev: Boolean, val canNext: Boolean, val controller: MediaController
    )

    interface Listener { fun onMediaChanged() }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private var app: Context? = null
    private var controllers: List<MediaController> = emptyList()
    private var started = false

    fun hasAccess(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(ctx.packageName + "/")
    }

    fun addListener(l: Listener) { if (!listeners.contains(l)) listeners.add(l) }
    fun removeListener(l: Listener) { listeners.remove(l) }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        refresh(list ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) { changed() }
        override fun onMetadataChanged(metadata: MediaMetadata?) { changed() }
        override fun onSessionDestroyed() { changed() }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!started) return
            if (controllers.any { it.playbackState?.state == PlaybackState.STATE_PLAYING }) recordContinue()
            main.postDelayed(this, 60000)
        }
    }

    fun start(ctx: Context) {
        val a = ctx.applicationContext ?: ctx
        app = a
        if (started || !hasAccess(a)) return
        try {
            val m = a.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val cn = ComponentName(a, MediaListenerService::class.java)
            m.addOnActiveSessionsChangedListener(sessionsListener, cn, main)
            started = true
            refresh(m.getActiveSessions(cn))
            main.postDelayed(tick, 60000)
        } catch (e: SecurityException) {
            started = false
        }
    }

    private fun refresh(list: List<MediaController>) {
        controllers.forEach { try { it.unregisterCallback(callback) } catch (e: Exception) { } }
        controllers = list.toList()
        controllers.forEach { try { it.registerCallback(callback, main) } catch (e: Exception) { } }
        changed()
    }

    private fun changed() {
        recordContinue()
        listeners.forEach { it.onMediaChanged() }
    }

    private fun positionOf(st: PlaybackState, dur: Long): Long {
        var pos = st.position
        if (pos < 0) pos = 0
        if (st.state == PlaybackState.STATE_PLAYING) {
            pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        if (dur > 0 && pos > dur) pos = dur
        return Math.max(0L, pos)
    }

    /** Best session to show: playing first, then paused/buffering, then any with metadata. */
    fun current(): Snapshot? {
        val a = app ?: return null
        val best = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull {
                val s = it.playbackState?.state
                s == PlaybackState.STATE_PAUSED || s == PlaybackState.STATE_BUFFERING
            }
            ?: controllers.firstOrNull { it.metadata != null }
            ?: return null
        return snapshot(a, best)
    }

    private fun snapshot(a: Context, c: MediaController): Snapshot {
        val md = c.metadata
        val st = c.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM)
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val actions = st?.actions ?: 0L
        val label = try {
            val pm = a.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
        } catch (e: Exception) { c.packageName }
        return Snapshot(
            c.packageName, label, title, artist, album, art,
            st?.state == PlaybackState.STATE_PLAYING,
            if (st != null) positionOf(st, dur) else 0L, dur,
            actions and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE) != 0L,
            actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            c
        )
    }

    fun playPause(s: Snapshot) {
        val t = s.controller.transportControls
        if (s.playing) t.pause() else t.play()
    }

    fun previous(s: Snapshot) { s.controller.transportControls.skipToPrevious() }
    fun next(s: Snapshot) { s.controller.transportControls.skipToNext() }

    fun pauseAll() {
        controllers.forEach { try { it.transportControls.pause() } catch (e: Exception) { } }
    }

    /** Opens the playing app, preferring the session's own "now playing" screen. */
    fun openApp(ctx: Context, s: Snapshot): Boolean {
        val pi = s.controller.sessionActivity
        if (pi != null) {
            try { pi.send(); return true } catch (e: PendingIntent.CanceledException) { }
        }
        val pm = ctx.packageManager
        val i = pm.getLeanbackLaunchIntentForPackage(s.pkg) ?: pm.getLaunchIntentForPackage(s.pkg) ?: return false
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(i); true } catch (e: Exception) { false }
    }

    /**
     * Saves "Continue Watching" entries from real playback data only: video-like sessions with a known
     * duration of 10+ minutes that have been watched for at least 30 seconds and are not finished.
     */
    private fun recordContinue() {
        val a = app ?: return
        val prefs = try { Prefs(a) } catch (e: Exception) { return }
        for (c in controllers) {
            val md = c.metadata ?: continue
            val st = c.playbackState ?: continue
            val dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION)
            if (dur < 600000L) continue
            val title = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: continue
            val cat = try { a.packageManager.getApplicationInfo(c.packageName, 0).category } catch (e: Exception) { -1 }
            if (cat == ApplicationInfo.CATEGORY_AUDIO) continue
            val video = cat == ApplicationInfo.CATEGORY_VIDEO
            if (!video && (md.getString(MediaMetadata.METADATA_KEY_ARTIST) != null || md.getString(MediaMetadata.METADATA_KEY_ALBUM) != null)) continue
            val pos = positionOf(st, dur)
            if (pos < 30000L) continue
            if (pos.toDouble() / dur >= 0.95) prefs.removeContinue(c.packageName, title)
            else prefs.putContinue(Prefs.ContinueItem(c.packageName, title, pos, dur, System.currentTimeMillis()))
        }
    }
}
