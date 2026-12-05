package com.chousince.carvideo

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Phone-side setup screen: grants permissions and explains the Android Auto steps. */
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

        col.addView(button("Allow access to videos") {
            requestPermissions(arrayOf(Permissions.videoPermission), 1)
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

                In the car: tap Videos, then pick My videos or a YouTube chart. During a YouTube ad, tap Skip Ad on the screen when it appears.
            """.trimIndent()
        })

        setContentView(ScrollView(this).apply { addView(col, MATCH_PARENT, WRAP_CONTENT) })
    }

    override fun onResume() {
        super.onResume()
        fun mark(ok: Boolean) = if (ok) "✅" else "❌"
        status.text = buildString {
            append("${mark(Permissions.hasVideo(this@MainActivity))} Video access")
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        onResume()
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
