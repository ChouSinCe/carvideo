package com.chousince.carvideo

import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template

/** Car-screen list of videos on the phone. */
class VideoListScreen(
    carContext: CarContext,
    private val onPick: (Uri, String) -> Unit,
) : Screen(carContext) {

    private var videos: List<VideoItem>? = null

    override fun onGetTemplate(): Template {
        if (!Permissions.hasVideo(carContext)) {
            return MessageTemplate.Builder("Open CarVideo on your phone and allow access to videos.")
                .setTitle("Permission needed")
                .setHeaderAction(Action.BACK)
                .build()
        }

        val limit = try {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        } catch (_: Exception) {
            6
        }
        val items = videos ?: VideoRepository.load(carContext, limit).also { videos = it }

        val list = ItemList.Builder()
        if (items.isEmpty()) list.setNoItemsMessage("No videos found on this phone")
        items.forEach { v ->
            list.addItem(
                Row.Builder()
                    .setTitle(v.title)
                    .addText(VideoRepository.formatDuration(v.durationMs))
                    .setOnClickListener {
                        onPick(v.uri, v.title)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("Videos")
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }
}
