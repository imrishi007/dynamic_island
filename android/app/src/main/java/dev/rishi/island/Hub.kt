package dev.rishi.island

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.session.MediaController

class Item(
    val key: String,
    val app: CharSequence,
    val title: CharSequence,
    val text: CharSequence,
    val icon: Icon?,            // contact photo / large icon, if the app sent one
    val logo: Drawable?,        // the app's own launcher icon
    val art: Bitmap?,           // album art
    val accent: Int,
    val short: CharSequence?,   // compact right side: "8 min", "62%"
    val progress: Int = -1,
    val chronoBase: Long = 0,   // elapsedRealtime base for calls / timers, 0 = none
    val countDown: Boolean = false,
    val media: MediaController? = null,
    val actions: List<Notification.Action> = emptyList(),
    val open: PendingIntent? = null,
    val message: Boolean = false,
)

// Both services run in one process on the main thread, so a plain object is the whole state store.
object Hub {
    val live = LinkedHashMap<String, Item>()
    private val dismissed = mutableSetOf<String>() // swiped away; stays hidden until that activity ends
    var island: Island? = null
    var enabled = true
        private set

    fun load(ctx: Context) {
        enabled = ctx.getSharedPreferences("island", 0).getBoolean("on", true)
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        enabled = on
        ctx.getSharedPreferences("island", 0).edit().putBoolean("on", on).apply()
        island?.refresh()
    }

    fun put(i: Item, alert: Boolean = false) {
        if (i.key in dismissed) return
        val new = i.key !in live
        live[i.key] = i // existing keys keep their place in the stack
        island?.refresh(if (new) i.key else null, alert)
    }

    fun remove(key: String) {
        dismissed.remove(key)
        if (live.remove(key) != null) island?.refresh()
    }

    fun dismiss(key: String) {
        dismissed += key
        if (live.remove(key) != null) island?.refresh()
    }

    fun pop(i: Item) {
        island?.pop(i)
    }
}
