package com.skaterdav21.retrobox

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private lateinit var c: TvController
    private var lastBack = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // a surprise anywhere in RetroBox shows "Please Stand By" and retunes; it never closes the app
        val guard = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
            android.util.Log.w("RetroBox", "recovered", e)
            if (::c.isInitialized) c.recover(e.message ?: "")
        }
        c = TvController(applicationContext, kotlinx.coroutines.CoroutineScope(lifecycleScope.coroutineContext +
            kotlinx.coroutines.SupervisorJob(lifecycleScope.coroutineContext[kotlinx.coroutines.Job]) + guard))
        setContent { RetroApp(c) }
    }

    override fun onStart() {
        super.onStart()
        if (c.screen == Screen.Watch && c.channels.isNotEmpty()) c.retune(0)   // back from the home screen
    }

    override fun onStop() {
        super.onStop()
        c.player.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        c.release()
    }

    /** The remote drives everything while watching; the setup screen uses normal focus for its text box. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (c.screen != Screen.Watch) return super.dispatchKeyEvent(event)
        val k = event.keyCode
        if (event.action != KeyEvent.ACTION_DOWN) {
            val passThrough = k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN ||
                k == KeyEvent.KEYCODE_VOLUME_MUTE || k == KeyEvent.KEYCODE_HOME || k == KeyEvent.KEYCODE_POWER
            return if (passThrough) super.dispatchKeyEvent(event) else true
        }
        when (c.overlay) {
            Overlay.Guide -> when (k) {
                KeyEvent.KEYCODE_DPAD_UP -> c.guideMove(-1, 0)
                KeyEvent.KEYCODE_DPAD_DOWN -> c.guideMove(1, 0)
                KeyEvent.KEYCODE_DPAD_LEFT -> c.guideMove(0, -1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> c.guideMove(0, 1)
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> c.guideMove(-5, 0)
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> c.guideMove(5, 0)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> c.guideOk()
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { c.settingsRow = 0; c.overlay = Overlay.Settings }
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV -> c.overlay = Overlay.None
                else -> return super.dispatchKeyEvent(event)
            }
            Overlay.Settings -> when (k) {
                KeyEvent.KEYCODE_DPAD_UP -> c.settingsRow = (c.settingsRow - 1).coerceAtLeast(0)
                KeyEvent.KEYCODE_DPAD_DOWN -> c.settingsRow = (c.settingsRow + 1).coerceAtMost(c.settingsItems.size - 1)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> c.settingsOk()
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> c.overlay = Overlay.None
                else -> return super.dispatchKeyEvent(event)
            }
            Overlay.None -> when (k) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> c.flip(1)
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> c.flip(-1)
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV -> c.openGuide()
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> c.showBanner()
                KeyEvent.KEYCODE_LAST_CHANNEL -> c.flip(0)
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { c.settingsRow = 0; c.overlay = Overlay.Settings }
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> c.digit(k - KeyEvent.KEYCODE_0)
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> c.digit(k - KeyEvent.KEYCODE_NUMPAD_0)
                KeyEvent.KEYCODE_BACK -> {
                    val now = System.currentTimeMillis()
                    if (now - lastBack < 2000) finish() else {
                        lastBack = now
                        c.showToast("Press BACK again to turn off the TV")
                    }
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY ->
                    c.showToast("It's live TV: no pausing. Press OK for what's on.")
                else -> return super.dispatchKeyEvent(event)
            }
        }
        return true
    }
}
