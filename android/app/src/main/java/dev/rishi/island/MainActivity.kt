package dev.rishi.island

import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

// Setup screen: the two switches the island needs. Rebuilt on resume so the ticks update after Settings.
class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        val pad = (24 * resources.displayMetrics.density).toInt()
        val notif = getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(this, Listener::class.java))
        val overlay = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("$packageName/")
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 4, pad, pad)
            addView(TextView(context).apply {
                text = "Island needs two switches. Nothing polls or runs on a timer: it only wakes when a notification or a player changes."
                textSize = 16f
            })
            addView(Button(context).apply {
                text = (if (notif) "✓ " else "1. ") + "Notification access"
                setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            })
            addView(Button(context).apply {
                text = (if (overlay) "✓ " else "2. ") + "Accessibility → Installed apps → Island"
                setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            })
        })
    }
}
