package tv.glass.launcher.screensaver

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/** Full-screen screensaver (or black "sleep" screen). Any remote key or touch closes it immediately. */
class ScreensaverActivity : Activity() {
    companion object { const val EXTRA_SLEEP = "sleep" }

    private var saver: ScreensaverView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sleep = intent.getBooleanExtra(EXTRA_SLEEP, false)
        if (sleep) {
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
            window.attributes = lp
            val v = View(this)
            v.setBackgroundColor(Color.BLACK)
            setContentView(v)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val s = ScreensaverView(this)
            saver = s
            setContentView(s)
        }
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }

    override fun onStart() {
        super.onStart()
        saver?.start()
    }

    override fun onStop() {
        saver?.stop()
        super.onStop()
        if (!isFinishing) finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) finish()
        return true
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) finish()
        return true
    }
}
