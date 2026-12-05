package com.chousince.carvideo

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * A window shown on the virtual display that is backed by the Android Auto surface.
 * Holds a normal Media3 PlayerView, so the video is letterboxed correctly.
 */
class VideoPresentation(
    context: Context,
    display: Display,
    private val exoPlayer: Player,
) : Presentation(context, display) {

    private var playerView: PlayerView? = null
    private var messageView: TextView? = null
    private var pendingMessage: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))

        val root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }

        val pv = PlayerView(context).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(Color.BLACK)
            setKeepContentOnPlayerReset(false)
        }
        pv.player = exoPlayer
        root.addView(pv, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val msg = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(48, 32, 48, 32)
            setBackgroundColor(0xCC000000.toInt())
        }
        root.addView(msg, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))

        setContentView(root)
        playerView = pv
        messageView = msg
        setMessage(pendingMessage)
    }

    fun setMessage(text: String?) {
        pendingMessage = text
        messageView?.apply {
            this.text = text ?: ""
            visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }

    override fun onStop() {
        playerView?.player = null
        super.onStop()
    }
}
