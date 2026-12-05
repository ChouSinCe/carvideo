package com.chousince.carvideo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Phone-side setup screen: video folder, YouTube playlists, and the Android Auto steps. */
class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        col.addView(TextView(this).apply {
            text = "CarVideo"
            textSize = 26f
        })

        status = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, pad) }
        col.addView(status)

        col.addView(button("Choose video folder") {
            // System folder picker; CarVideo can only see the folder chosen here.
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_FOLDER)
        })

        // YouTube chart playlists (paste a playlist link or ID to change one)
        val prefs = PlaybackPrefs(this)
        col.addView(TextView(this).apply {
            textSize = 18f
            setPadding(0, pad, 0, 0)
            text = "YouTube playlists (paste a playlist link or ID)"
        })
        val fields = Source.entries.filter { it.isYouTube }.associateWith { src ->
            col.addView(TextView(this).apply { text = src.label })
            EditText(this).apply {
                setSingleLine()
                textSize = 13f
                setText(prefs.playlistId(src))
                col.addView(this)
            }
        }
        col.addView(button("Save playlists") {
            var bad = 0
            fields.forEach { (src, field) ->
                val raw = field.text.toString()
                if (raw.isBlank()) {
                    prefs.setPlaylistId(src, null) // back to default
                    field.setText(prefs.playlistId(src))
                } else {
                    val id = Source.parsePlaylistId(raw)
                    if (id == null) bad++ else { prefs.setPlaylistId(src, id); field.setText(id) }
                }
            }
            Toast.makeText(this, if (bad == 0) "Saved" else "$bad link(s) not recognised", Toast.LENGTH_SHORT).show()
        })

        col.addView(TextView(this).apply {
            textSize = 15f
            setPadding(0, pad, 0, 0)
            text = """
                Android Auto setup (one time):

                • Open Android Auto settings on the phone, scroll down and tap "Version" about 10 times to unlock developer mode.
                • Tap the ⋮ menu → Developer settings → turn ON "Unknown sources".
                • Reconnect the phone to the car. CarVideo appears in the Android Auto app launcher (if not: Android Auto settings → Customise launcher).

                In the car: tap Videos, then pick My videos (your chosen folder) or a YouTube chart. During a YouTube ad, tap Skip Ad on the screen when it appears.
            """.trimIndent()
        })

        setContentView(ScrollView(this).apply { addView(col, MATCH_PARENT, WRAP_CONTENT) })
    }

    override fun onResume() {
        super.onResume()
        fun mark(ok: Boolean) = if (ok) "✅" else "❌"
        status.text = buildString {
            val folder = VideoRepository.folderName(this@MainActivity)
            append("${mark(folder != null)} Video folder: ${folder ?: "not chosen"}")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == PICK_FOLDER && resultCode == RESULT_OK && uri != null) {
            // Release any previously chosen folder, then keep access to the new one.
            contentResolver.persistedUriPermissions.forEach {
                if (it.uri != uri) contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            VideoRepository.setFolder(this, uri)
            val count = VideoRepository.load(this, Int.MAX_VALUE).size
            Toast.makeText(this, "$count video(s) found", Toast.LENGTH_SHORT).show()
            onResume()
        }
    }

    private companion object {
        const val PICK_FOLDER = 42
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
