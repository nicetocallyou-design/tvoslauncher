package tv.glass.launcher.screensaver

import android.service.dreams.DreamService

/** The same slideshow as a real Android screensaver (pick "Glass Screensaver" in system Screensaver settings). */
class GlassDream : DreamService() {
    private var view: ScreensaverView? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val v = ScreensaverView(this)
        view = v
        setContentView(v)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        view?.start()
    }

    override fun onDreamingStopped() {
        view?.stop()
        super.onDreamingStopped()
    }
}
