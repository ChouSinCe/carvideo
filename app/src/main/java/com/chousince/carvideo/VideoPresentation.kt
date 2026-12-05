package com.chousince.carvideo

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * A window shown on the virtual display that is backed by the Android Auto surface.
 * Shows either the Media3 PlayerView (phone videos) or the YouTube WebView.
 */
class VideoPresentation(
    context: Context,
    display: Display,
    private val exoPlayer: Player,
) : Presentation(context, display) {

    private var root: FrameLayout? = null
    private var playerView: PlayerView? = null
    private var messageView: TextView? = null
    private var pendingMessage: String? = null
    private var pendingWebView: View? = null
    private var webView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))

        val r = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }

        val pv = PlayerView(context).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(Color.BLACK)
            setKeepContentOnPlayerReset(false)
        }
        pv.player = exoPlayer
        r.addView(pv, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val msg = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(48, 32, 48, 32)
            setBackgroundColor(0xCC000000.toInt())
        }
        r.addView(msg, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))

        setContentView(r)
        root = r
        playerView = pv
        messageView = msg
        setMessage(pendingMessage)
        showWeb(pendingWebView)
    }

    /** Pass the YouTube WebView to show it, or null to show phone videos. */
    fun showWeb(view: View?) {
        pendingWebView = view
        val r = root ?: return
        if (webView != null && webView !== view) {
            r.removeView(webView)
            webView = null
        }
        if (view != null && webView !== view) {
            (view.parent as? ViewGroup)?.removeView(view)
            r.addView(view, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            webView = view
        }
        playerView?.visibility = if (view == null) View.VISIBLE else View.GONE
    }

    fun setMessage(text: String?) {
        pendingMessage = text
        messageView?.apply {
            this.text = text ?: ""
            visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** Forward a tap on the car screen (e.g. the kids tapping YouTube's Skip Ad button). */
    fun tap(x: Float, y: Float) {
        val target = webView ?: return
        val loc = IntArray(2)
        target.getLocationInWindow(loc)
        val lx = x - loc[0]
        val ly = y - loc[1]
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, lx, ly, 0)
        val up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, lx, ly, 0)
        target.dispatchTouchEvent(down)
        target.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    override fun onStop() {
        // Keep the WebView alive (owned by PlayerScreen); just detach it from this window.
        webView?.let { root?.removeView(it) }
        webView = null
        playerView?.player = null
        super.onStop()
    }
}
