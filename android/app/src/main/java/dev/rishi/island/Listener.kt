package dev.rishi.island

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// Event-driven only: the system calls us when a notification or a player changes. No polling.
class Listener : NotificationListenerService() {
    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private val me by lazy { ComponentName(this, Listener::class.java) }
    private val watched = mutableMapOf<MediaController, MediaController.Callback>()
    private val seen = mutableMapOf<String, String>()
    private val logos = mutableMapOf<String, Drawable?>()
    private val main = Handler(Looper.getMainLooper())
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }

    override fun onListenerConnected() {
        sessions.addOnActiveSessionsChangedListener(onSessions, me)
        watch(sessions.getActiveSessions(me))
        activeNotifications?.forEach { post(it, null) }
    }

    override fun onListenerDisconnected() {
        sessions.removeOnActiveSessionsChangedListener(onSessions)
        watch(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, ranking: RankingMap) = post(sbn, ranking)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen.remove(sbn.key)
        Hub.remove(sbn.key)
    }

    private fun watch(list: List<MediaController>) {
        watched.forEach { (c, cb) -> c.unregisterCallback(cb) }
        watched.clear()
        val keep = list.map { "media:" + it.packageName }.toSet()
        Hub.live.keys.filter { it.startsWith("media:") && it !in keep }.forEach(Hub::remove)
        list.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = media(c)
                override fun onMetadataChanged(metadata: MediaMetadata?) = media(c)
            }
            c.registerCallback(cb)
            watched[c] = cb
            media(c)
        }
    }

    // Spotify, Apple Music and any other player: read straight from the media session.
    private fun media(c: MediaController) {
        val key = "media:" + c.packageName
        main.removeCallbacksAndMessages(key)
        val s = c.playbackState
        val m = c.metadata
        if (s == null || m == null || s.state !in ALIVE) return Hub.remove(key)
        // A paused player leaves the island after 5 minutes, like iOS.
        if (s.state == PlaybackState.STATE_PAUSED) main.postDelayed({ Hub.remove(key) }, key, 5 * 60_000L)
        Hub.put(
            Item(
                key, label(c.packageName),
                // Players fill different fields (Apple Music leaves TITLE empty); description falls back across them.
                m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m.description.title ?: "",
                m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.description.subtitle ?: "",
                icon = null, logo = logo(c.packageName),
                art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART),
                accent = accent(c.packageName, 0), short = null,
                media = c, open = c.sessionActivity,
            )
        )
    }

    private fun post(sbn: StatusBarNotification, ranking: RankingMap?) {
        val n = sbn.notification
        val x = n.extras
        val pkg = sbn.packageName
        if (pkg == packageName || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val max = x.getInt(Notification.EXTRA_PROGRESS_MAX)
        val chrono = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val kind = kindOf(
            pkg, n.category, n.flags and Notification.FLAG_ONGOING_EVENT != 0,
            max > 0 || x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE), chrono,
        )
        if (kind == Kind.NONE) return Hub.remove(sbn.key)

        // Pop-ups respect the channel's importance and Do Not Disturb; old notifications replayed on connect (ranking == null) never pop.
        val r = Ranking().also { ranking?.getRanking(sbn.key, it) }
        if (kind != Kind.LIVE && (ranking == null || r.importance < NotificationManager.IMPORTANCE_DEFAULT || !r.matchesInterruptionFilter())) return

        // Privacy: on the lock screen only show what the app allows there.
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val shown = if (locked && n.visibility != Notification.VISIBILITY_PUBLIC) n.publicVersion?.extras else x
        val title = shown?.getCharSequence(Notification.EXTRA_TITLE) ?: label(pkg)
        val text = shown?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: shown?.getCharSequence(Notification.EXTRA_TEXT) ?: ""

        // Apps re-post the same notification on silent updates; only pop when the text actually changed.
        if (kind != Kind.LIVE && seen.put(sbn.key, text.toString()) == text.toString()) return

        val pct = if (max > 0) x.getInt(Notification.EXTRA_PROGRESS) * 100 / max else -1
        val item = Item(
            sbn.key, label(pkg), title, text,
            icon = n.getLargeIcon(), logo = logo(pkg), art = null,
            accent = accent(pkg, n.color),
            short = eta(text) ?: if (pct >= 0) "$pct%" else null,
            progress = pct,
            chronoBase = if (chrono) SystemClock.elapsedRealtime() + n.`when` - System.currentTimeMillis() else 0,
            countDown = x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
            actions = n.actions?.filter { it.remoteInputs == null }?.take(2).orEmpty(), // reply actions need typed input
            open = n.contentIntent,
            message = kind == Kind.MESSAGE,
        )
        if (kind == Kind.LIVE) Hub.put(item, alert = ranking != null && n.category == Notification.CATEGORY_CALL)
        else Hub.pop(item)
    }

    private fun logo(pkg: String) = logos.getOrPut(pkg) { runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull() }

    private fun label(pkg: String): CharSequence =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)) }.getOrDefault(pkg)

    private companion object {
        val ALIVE = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING)
    }
}
