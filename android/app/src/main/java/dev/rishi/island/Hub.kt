package dev.rishi.island

import android.app.Notification
import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaController

class Item(
    val key: String,
    val app: CharSequence,
    val title: CharSequence,
    val text: CharSequence,
    val icon: Icon?,
    val tint: Boolean,          // small notification icons are white masks, tint them with the accent
    val art: Bitmap?,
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
    var island: Island? = null

    fun put(i: Item, alert: Boolean = false) {
        val new = i.key !in live
        live[i.key] = i // existing keys keep their place in the stack
        island?.refresh(if (new) i.key else null, alert)
    }

    fun remove(key: String) {
        if (live.remove(key) != null) island?.refresh()
    }

    fun pop(i: Item) {
        island?.pop(i)
    }
}
