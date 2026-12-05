package com.chousince.carvideo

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
    private val onPick: (VideoItem) -> Unit,
) : Screen(carContext) {

    private var videos: List<VideoItem>? = null

    override fun onGetTemplate(): Template {
        if (!VideoRepository.hasFolder(carContext)) {
            return MessageTemplate.Builder("Open CarVideo on your phone and tap Choose video folder.")
                .setTitle("No video folder")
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
        if (items.isEmpty()) list.setNoItemsMessage("No videos in this folder")
        items.forEach { v ->
            val row = Row.Builder().setTitle(v.title)
            if (v.subtitle.isNotEmpty()) row.addText(v.subtitle)
            list.addItem(
                row
                    .setOnClickListener {
                        onPick(v)
                        screenManager.popToRoot()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle(VideoRepository.folderName(carContext) ?: "My videos")
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }
}
