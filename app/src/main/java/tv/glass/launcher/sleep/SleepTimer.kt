package tv.glass.launcher.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import tv.glass.launcher.media.MediaMonitor
import tv.glass.launcher.screensaver.ScreensaverActivity
import tv.glass.launcher.settings.GlobalPrefs

/**
 * Android gives a normal app no way to power a TV box off. At the end of the timer we stop playback,
 * then cover the screen with a dim black "sleep" screen so the panel and the system's own screen
 * timeout can take over. Covering other apps needs the "display over other apps" permission.
 */
object SleepTimer {
    private fun intent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 7, Intent(ctx, SleepReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(ctx: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60000L
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(ctx))
        GlobalPrefs(ctx).sleepAt = at
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(intent(ctx))
        GlobalPrefs(ctx).sleepAt = 0L
    }

    fun remainingMs(ctx: Context): Long {
        val at = GlobalPrefs(ctx).sleepAt
        val left = at - System.currentTimeMillis()
        return if (at > 0 && left > 0) left else 0L
    }

    fun describe(ctx: Context): String {
        val m = (remainingMs(ctx) + 59999) / 60000
        return if (m <= 0) "Off" else "$m min left"
    }

    fun fire(ctx: Context) {
        GlobalPrefs(ctx).sleepAt = 0L
        MediaMonitor.pauseAll()
        val am = ctx.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_STOP))
        try {
            ctx.startActivity(Intent(ctx, ScreensaverActivity::class.java)
                .putExtra(ScreensaverActivity.EXTRA_SLEEP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // Background activity start can be refused without the overlay permission; playback is already stopped.
        }
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        SleepTimer.fire(context.applicationContext ?: context)
    }
}
