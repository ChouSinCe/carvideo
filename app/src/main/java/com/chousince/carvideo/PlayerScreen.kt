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
 * Sources: the phone's own videos (Media3) or a YouTube chart playlist (official embed).
 * - Auto-play next, looping at the end of the playlist.
 * - Shuffle on/off (remembered).
 * - Remembers source, video and position; on the next connection it resumes and plays.
 */
class PlayerScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback,
    YouTubeController.Listener {

    private val prefs = PlaybackPrefs(carContext)
    private var source = prefs.source

    private val player: ExoPlayer = ExoPlayer.Builder(carContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .build()

    private var youTube: YouTubeController? = null
    private var ytMessage: String? = null

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: VideoPresentation? = null
    private var consecutiveErrors = 0

    private val handler = Handler(Looper.getMainLooper())
    private val savePositionTask = object : Runnable {
        override fun run() {
            if (source == Source.LOCAL) saveLocalPosition()
            handler.postDelayed(this, 5_000)
        }
    }

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)

        player.repeatMode = Player.REPEAT_MODE_ALL   // loop the playlist
        player.shuffleModeEnabled = prefs.shuffle

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveLocalPosition()
                invalidate()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) consecutiveErrors = 0
                refreshOverlay()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                saveLocalPosition()
                refreshOverlay()
            }

            override fun onPlayerError(error: PlaybackException) {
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
                    if (source.isYouTube) startYouTube(source, resume = true) else resumeLocal()
                    handler.post(savePositionTask)
                }
                Lifecycle.Event.ON_DESTROY -> {
                    handler.removeCallbacks(savePositionTask)
                    saveLocalPosition()
                    releaseDisplay()
                    player.release()
                    youTube?.destroy()
                    youTube = null
                }
                else -> {}
            }
        })
    }

    // ---------- Phone videos ----------

    private fun loadPlaylist(): List<VideoItem> =
        if (VideoRepository.hasFolder(carContext)) VideoRepository.load(carContext, Int.MAX_VALUE)
        else emptyList()

    private fun toMediaItem(v: VideoItem) = MediaItem.Builder()
        .setUri(v.uri)
        .setMediaId(v.uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(v.title).build())
        .build()

    /** Continue the last phone video from where it stopped, and start playing. */
    private fun resumeLocal() {
        switchTo(Source.LOCAL)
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

    /** Start the phone playlist at the chosen video. */
    private fun playLocal(picked: VideoItem) {
        switchTo(Source.LOCAL)
        val videos = loadPlaylist()
        val index = videos.indexOfFirst { it.uri == picked.uri }.coerceAtLeast(0)
        player.setMediaItems(videos.map(::toMediaItem), index, 0L)
        player.prepare()
        player.play()
        refreshOverlay()
        invalidate()
    }

    private fun saveLocalPosition() {
        if (source != Source.LOCAL) return
        val item = player.currentMediaItem ?: return
        prefs.save(item.mediaId, player.currentPosition.coerceAtLeast(0L))
    }

    // ---------- YouTube ----------

    private fun startYouTube(s: Source, resume: Boolean) {
        val playlist = prefs.playlistId(s) ?: return
        switchTo(s)
        val yt = youTube ?: YouTubeController(carContext, this).also { youTube = it }
        yt.load(
            playlist, prefs.shuffle,
            if (resume) prefs.ytVideoId(s) else null,
            if (resume) prefs.ytTime(s) else 0.0
        )
        presentation?.showWeb(yt.webView)
        invalidate()
    }

    override fun onYouTubeStateChanged() = invalidate()

    override fun onYouTubeProgress(videoId: String, timeSec: Double) {
        if (source.isYouTube) prefs.saveYt(source, videoId, timeSec)
    }

    override fun onYouTubeMessage(message: String?) {
        ytMessage = message
        refreshOverlay()
    }

    /** Stop whatever the other source was doing and remember the new one. */
    private fun switchTo(s: Source) {
        if (s == Source.LOCAL) {
            youTube?.stop()
            ytMessage = null
            presentation?.showWeb(null)
        } else {
            saveLocalPosition()
            player.pause()
        }
        source = s
        prefs.source = s
        refreshOverlay()
    }

    // ---------- Controls ----------

    private val isPlaying get() = if (source.isYouTube) youTube?.isPlaying == true else player.isPlaying

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(textAction("Videos") { openMenu() })
            .addAction(textAction(if (isPlaying) "Pause" else "Play") { togglePlay() })
            .addAction(textAction("Next") { next() })
            .addAction(textAction(if (prefs.shuffle) "Shuffle: On" else "Shuffle: Off") { toggleShuffle() })
            .build()

        val builder = NavigationTemplate.Builder().setActionStrip(strip)

        // Icon buttons on the side of the screen (needs Car API level 2+).
        if (carContext.carAppApiLevel >= 2) {
            builder.setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(iconAction(R.drawable.ic_previous) { previous() })
                    .addAction(iconAction(R.drawable.ic_replay_10) { seekBy(-10) })
                    .addAction(iconAction(R.drawable.ic_forward_10) { seekBy(10) })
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

    private fun openMenu() {
        screenManager.push(
            SourceScreen(carContext, source,
                onYouTube = { startYouTube(it, resume = true) },
                onLocalPick = { playLocal(it) })
        )
    }

    private fun togglePlay() {
        if (source.isYouTube) {
            val yt = youTube ?: return startYouTube(source, resume = true)
            if (yt.isPlaying) yt.pause() else yt.play()
            return
        }
        when {
            player.isPlaying -> player.pause()
            player.mediaItemCount == 0 -> {
                resumeLocal()
                if (player.mediaItemCount == 0) openMenu()
            }
            else -> {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    private fun next() {
        if (source.isYouTube) return youTube?.next() ?: Unit
        if (player.mediaItemCount == 0) return
        player.seekToNextMediaItem()
        player.play()
    }

    private fun previous() {
        if (source.isYouTube) return youTube?.previous() ?: Unit
        if (player.mediaItemCount == 0) return
        player.seekToPrevious()
        player.play()
    }

    private fun seekBy(seconds: Int) {
        if (source.isYouTube) return youTube?.seekBy(seconds) ?: Unit
        player.seekTo(maxOf(0L, player.currentPosition + seconds * 1000L))
    }

    private fun toggleShuffle() {
        val on = !prefs.shuffle
        prefs.shuffle = on
        player.shuffleModeEnabled = on
        youTube?.setShuffle(on)
        toast(if (on) "Shuffle on" else "Shuffle off")
        invalidate()
    }

    private fun refreshOverlay() {
        val msg = when {
            source.isYouTube -> ytMessage
            !VideoRepository.hasFolder(carContext) -> "Choose a video folder in the CarVideo phone app"
            player.mediaItemCount == 0 -> "Tap Videos to choose a video"
            else -> null
        }
        presentation?.setMessage(msg)
    }

    private fun toast(text: String) = CarToast.makeText(carContext, text, CarToast.LENGTH_SHORT).show()

    // ---------- Car surface -> virtual display -> PlayerView / WebView ----------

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
                if (source.isYouTube) youTube?.let { yt -> it.showWeb(yt.webView) }
            } catch (e: Exception) {
                toast("Could not open the video surface")
            }
        }
        refreshOverlay()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        saveLocalPosition()
        releaseDisplay()
    }

    /** Taps on the car screen go to the YouTube player, so Skip Ad can be tapped. */
    override fun onClick(x: Float, y: Float) {
        if (source.isYouTube) presentation?.tap(x, y)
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
