package com.chousince.carvideo

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template

/** "Videos" menu: phone videos or one of the YouTube chart playlists. */
class SourceScreen(
    carContext: CarContext,
    private val current: Source,
    private val onYouTube: (Source) -> Unit,
    private val onLocalPick: (VideoItem) -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        Source.entries.forEach { s ->
            val row = Row.Builder().setTitle(s.label)
            row.addText(
                when {
                    s == current -> "Playing now"
                    s.isYouTube -> "YouTube chart (streams over mobile data)"
                    else -> "Videos saved on the phone"
                }
            )
            row.setOnClickListener {
                if (s.isYouTube) {
                    onYouTube(s)
                    screenManager.pop()
                } else {
                    screenManager.push(VideoListScreen(carContext, onLocalPick))
                }
            }
            list.addItem(row.build())
        }
        return ListTemplate.Builder()
            .setTitle("Videos")
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }
}
