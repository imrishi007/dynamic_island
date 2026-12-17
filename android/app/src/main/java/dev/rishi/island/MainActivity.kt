package dev.rishi.island

import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

// Setup screen: the two switches the island needs, an on/off switch, and demo buttons to try every layout.
// Rebuilt on resume so the ticks update after Settings.
class MainActivity : Activity() {
    private var demo: MediaSession? = null

    override fun onResume() {
        super.onResume()
        Hub.load(this)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val notif = getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(this, Listener::class.java))
        val overlay = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("$packageName/")
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 4, pad, pad)
            fun text(s: String) = addView(TextView(context).apply { text = s; textSize = 15f; setPadding(0, pad / 2, 0, pad / 4) })
            fun button(s: String, f: Button.() -> Unit) = addView(Button(context).apply { text = s; setOnClickListener { f() } })

            text("Island needs two switches. Nothing polls or runs on a timer: it only wakes when a notification or a player changes.")
            button((if (notif) "✓ " else "1. ") + "Notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            button((if (overlay) "✓ " else "2. ") + "Accessibility → Installed apps → Island") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            fun onOff() = if (Hub.enabled) "Island is ON (tap to turn off)" else "Island is OFF (tap to turn on)"
            button(onOff()) { Hub.setEnabled(context, !Hub.enabled); text = onOff() }
            text("Swipe up on the bar to hide that item. Add the Island tile in Quick Settings to switch it on/off from anywhere.")

            text("Try it")
            button("Song") { song() }
            button("Long message") {
                Hub.pop(demo("demo:msg", "WhatsApp", "Aarav", 0xFF30D158.toInt(), message = true,
                    text = "Bro are we still on for 7? I'll bring the charger and the HDMI cable. Priya said she'll be 15 mins late, so let's set up the demo first and order food once she reaches."))
            }
            button("Delivery") { Hub.put(demo("demo:food", "Swiggy", "Order picked up", 0xFFFF9F0A.toInt(), text = "Arriving in 8 mins", short = "8 min", progress = 60)) }
            button("Timer") {
                Hub.put(demo("demo:timer", "Clock", "Timer", 0xFFFF9F0A.toInt(), chronoBase = SystemClock.elapsedRealtime() + 5 * 60_000, countDown = true))
            }
            button("Clear demos") {
                demo?.release(); demo = null
                listOf("demo:food", "demo:timer").forEach(Hub::remove)
            }
        })
    }

    private fun demo(
        key: String, app: String, title: String, accent: Int, text: String = "", short: String? = null,
        progress: Int = -1, chronoBase: Long = 0, countDown: Boolean = false, message: Boolean = false,
    ) = Item(key, app, title, text, icon = null, logo = applicationInfo.loadIcon(packageManager), art = null, accent = accent,
        short = short, progress = progress, chronoBase = chronoBase, countDown = countDown, message = message)

    // A real media session, so it goes through the same code path as Spotify and Apple Music.
    private fun song() {
        val art = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 240f, 240f, 0xFFFF9A5A.toInt(), 0xFF7D5CFF.toInt(), Shader.TileMode.CLAMP) })
        }
        val s = demo ?: MediaSession(this, "demo").also { demo = it }
        fun state(playing: Boolean) = s.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 80_000, 1f).build())
        s.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Niagara Falls")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "The Weeknd")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 214_000)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build())
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = state(true)
            override fun onPause() = state(false)
        })
        state(true)
        s.isActive = true // the listener picks it up exactly like Spotify
    }
}
