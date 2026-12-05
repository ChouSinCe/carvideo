package com.chousince.carvideo

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Main car screen: video drawn on the car surface, controls in the action strips.
 *
 * - Plays all videos on the phone as one playlist, moving to the next one automatically
 *   and looping back to the start at the end.
 * - Shuffle on/off (remembered).
 * - Remembers the last video and position; on the next connection it resumes there
 *   and starts playing by itself.
 */
class PlayerScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback {

    private val prefs = PlaybackPrefs(carContext)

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
    private var consecutiveErrors = 0

    private val handler = Handler(Looper.getMainLooper())
    private val savePositionTask = object : Runnable {
        override fun run() {
            savePosition()
            handler.postDelayed(this, 5_000)
        }
    }

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)

        player.repeatMode = Player.REPEAT_MODE_ALL   // loop the playlist
        player.shuffleModeEnabled = prefs.shuffle

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) savePosition()
                invalidate()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) consecutiveErrors = 0
                refreshOverlay()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                savePosition()
                refreshOverlay()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = invalidate()

            override fun onPlayerError(error: PlaybackException) {
                // Skip a broken video and carry on, but give up after a few in a row.
                consecutiveErrors++
                if (consecutiveErrors <= 3 && player.mediaItemCount > 1) {
                    toast("Can't play this video, skipping")
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else {
                    toast("Can't play this video")
                }
                refreshOverlay()
            }
        })

        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> {
                    resumeLastSession()
                    handler.post(savePositionTask)
                }
                Lifecycle.Event.ON_DESTROY -> {
                    handler.removeCallbacks(savePositionTask)
                    savePosition()
                    releaseDisplay()
                    player.release()
                }
                else -> {}
            }
        })
    }

    // ---------- Playlist ----------

    private fun loadPlaylist(): List<VideoItem> =
        if (Permissions.hasVideo(carContext)) VideoRepository.load(carContext, Int.MAX_VALUE)
        else emptyList()

    private fun toMediaItem(v: VideoItem) = MediaItem.Builder()
        .setUri(v.uri)
        .setMediaId(v.uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(v.title).build())
        .build()

    /** On connect: continue the last video from where it stopped, and start playing. */
    private fun resumeLastSession() {
        val videos = loadPlaylist()
        if (videos.isEmpty()) {
            refreshOverlay()
            return
        }
        val lastIndex = videos.indexOfFirst { it.uri.toString() == prefs.lastUri }
        val (startIndex, startPos) = when {
            lastIndex >= 0 -> lastIndex to prefs.lastPositionMs
            prefs.shuffle -> videos.indices.random() to 0L
            else -> 0 to 0L
        }
        player.setMediaItems(videos.map(::toMediaItem), startIndex, startPos)
        player.prepare()
        player.play()
    }

    /** Start the playlist at the chosen video. */
    private fun playFrom(picked: VideoItem) {
        val videos = loadPlaylist()
        val index = videos.indexOfFirst { it.uri == picked.uri }.coerceAtLeast(0)
        player.setMediaItems(videos.map(::toMediaItem), index, 0L)
        player.prepare()
        player.play()
        refreshOverlay()
        invalidate()
    }

    private fun savePosition() {
        val item = player.currentMediaItem ?: return
        prefs.save(item.mediaId, player.currentPosition.coerceAtLeast(0L))
    }

    // ---------- Android Auto template ----------

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(textAction("Videos") { openList() })
            .addAction(textAction(if (player.isPlaying) "Pause" else "Play") { togglePlay() })
            .addAction(textAction("Next") { next() })
            .addAction(textAction(if (player.shuffleModeEnabled) "Shuffle: On" else "Shuffle: Off") { toggleShuffle() })
            .build()

        val builder = NavigationTemplate.Builder().setActionStrip(strip)

        // Icon buttons on the side of the screen (needs Car API level 2+).
        if (carContext.carAppApiLevel >= 2) {
            builder.setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(iconAction(R.drawable.ic_previous) { previous() })
                    .addAction(iconAction(R.drawable.ic_replay_10) {
                        player.seekTo(maxOf(0L, player.currentPosition - 10_000))
                    })
                    .addAction(iconAction(R.drawable.ic_forward_10) {
                        player.seekTo(player.currentPosition + 10_000)
                    })
                    .build()
            )
        }
        return builder.build()
    }

    private fun textAction(title: String, onClick: () -> Unit) =
        Action.Builder().setTitle(title).setOnClickListener { onClick() }.build()

    private fun iconAction(res: Int, onClick: () -> Unit) =
        Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, res)).build())
            .setOnClickListener { onClick() }
            .build()

    private fun openList() {
        screenManager.push(VideoListScreen(carContext) { playFrom(it) })
    }

    private fun togglePlay() {
        when {
            player.isPlaying -> player.pause()
            player.mediaItemCount == 0 -> {
                resumeLastSession()
                if (player.mediaItemCount == 0) openList()
            }
            else -> {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    private fun next() {
        if (player.mediaItemCount == 0) return
        player.seekToNextMediaItem()
        player.play()
    }

    private fun previous() {
        if (player.mediaItemCount == 0) return
        // Like most players: restart the video if more than 3 s in, otherwise go back one.
        player.seekToPrevious()
        player.play()
    }

    private fun toggleShuffle() {
        val on = !player.shuffleModeEnabled
        player.shuffleModeEnabled = on
        prefs.shuffle = on
        toast(if (on) "Shuffle on" else "Shuffle off")
    }

    private fun refreshOverlay() {
        val msg = when {
            !Permissions.hasVideo(carContext) -> "Open CarVideo on your phone and allow access to videos"
            player.mediaItemCount == 0 -> "Tap Videos to choose a video"
            else -> null
        }
        presentation?.setMessage(msg)
    }

    private fun toast(text: String) = CarToast.makeText(carContext, text, CarToast.LENGTH_SHORT).show()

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
        savePosition()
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
