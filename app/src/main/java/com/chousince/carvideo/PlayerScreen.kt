package com.chousince.carvideo

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Main car screen: video drawn on the car surface, controls in the action strip. */
class PlayerScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback {

    private val player: ExoPlayer = ExoPlayer.Builder(carContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .build()

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: VideoPresentation? = null
    private var title: String? = null

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = invalidate()
            override fun onPlaybackStateChanged(state: Int) = refreshOverlay()
            override fun onPlayerError(error: PlaybackException) {
                CarToast.makeText(carContext, "Can't play this video", CarToast.LENGTH_LONG).show()
                refreshOverlay()
            }
        })

        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_DESTROY -> {
                    releaseDisplay()
                    player.release()
                }
                else -> {}
            }
        })
    }

    // ---------- Android Auto template ----------

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(
                Action.Builder().setTitle("Videos")
                    .setOnClickListener { openList() }.build()
            )
            .addAction(
                Action.Builder().setTitle(if (player.isPlaying) "Pause" else "Play")
                    .setOnClickListener { togglePlay() }.build()
            )
            .addAction(
                Action.Builder().setTitle("-10s")
                    .setOnClickListener { player.seekTo(maxOf(0L, player.currentPosition - 10_000)) }
                    .build()
            )
            .addAction(
                Action.Builder().setTitle("+10s")
                    .setOnClickListener { player.seekTo(player.currentPosition + 10_000) }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder().setActionStrip(strip).build()
    }

    private fun openList() {
        screenManager.push(VideoListScreen(carContext) { uri, name -> playVideo(uri, name) })
    }

    private fun togglePlay() {
        when {
            player.isPlaying -> player.pause()
            player.mediaItemCount == 0 -> openList()
            else -> {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                player.play()
            }
        }
    }

    private fun playVideo(uri: Uri, name: String) {
        title = name
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        refreshOverlay()
        invalidate()
    }

    private fun refreshOverlay() {
        val msg = when {
            player.mediaItemCount == 0 -> "Tap Videos to choose a video"
            player.playbackState == Player.STATE_ENDED -> "Finished: ${title ?: ""}"
            else -> null
        }
        presentation?.setMessage(msg)
    }

    private fun toast(text: String) = CarToast.makeText(carContext, text, CarToast.LENGTH_LONG).show()

    // ---------- Car surface -> virtual display -> PlayerView ----------

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        val surface = surfaceContainer.surface ?: return
        releaseDisplay()
        val dm = carContext.getSystemService(DisplayManager::class.java)
        val vd = dm.createVirtualDisplay(
            "CarVideo",
            surfaceContainer.width,
            surfaceContainer.height,
            surfaceContainer.dpi,
            surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        )
        virtualDisplay = vd
        presentation = VideoPresentation(carContext, vd.display, player).also {
            try {
                it.show()
            } catch (e: Exception) {
                toast("Could not open the video surface")
            }
        }
        refreshOverlay()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        player.pause()
        releaseDisplay()
    }

    private fun releaseDisplay() {
        try {
            presentation?.dismiss()
        } catch (_: Exception) {
        }
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }
}
