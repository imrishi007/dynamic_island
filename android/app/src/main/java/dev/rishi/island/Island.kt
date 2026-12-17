package dev.rishi.island

import android.accessibilityservice.AccessibilityService
import android.animation.ObjectAnimator
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.AttributeSet
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager.LayoutParams
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.OvershootInterpolator
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

// Accessibility is only used because it is the one window type allowed over the status bar and lock screen.
class Overlay : AccessibilityService() {
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            Hub.island?.screen(i.action == Intent.ACTION_SCREEN_ON)
        }
    }

    override fun onServiceConnected() {
        Hub.island = Island(this).also { it.refresh() }
        val f = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, f, RECEIVER_NOT_EXPORTED) else registerReceiver(screen, f)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screen) }
        Hub.island?.screen(false)
        Hub.island = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}

class Island(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val dm = ctx.resources.displayMetrics
    private fun px(v: Int) = (v * dm.density).toInt()

    private val root = LayoutInflater.from(ctx).inflate(R.layout.island, null) as FrameLayout
    private val card: LinearLayout = root.findViewById(R.id.card)
    private val compact: View = root.findViewById(R.id.compact)
    private val expandedView: View = root.findViewById(R.id.expanded)
    private val cIcon: ImageView = root.findViewById(R.id.cIcon)
    private val cLeft: TextView = root.findViewById(R.id.cLeft)
    private val cRight: TextView = root.findViewById(R.id.cRight)
    private val cChrono: Chronometer = root.findViewById(R.id.cChrono)
    private val cBars: Bars = root.findViewById(R.id.cBars)
    private val eApp: TextView = root.findViewById(R.id.eApp)
    private val eIcon: ImageView = root.findViewById(R.id.eIcon)
    private val eTitle: TextView = root.findViewById(R.id.eTitle)
    private val eText: TextView = root.findViewById(R.id.eText)
    private val eChrono: Chronometer = root.findViewById(R.id.eChrono)
    private val eProg: ProgressBar = root.findViewById(R.id.eProg)
    private val eMedia: View = root.findViewById(R.id.eMedia)
    private val ePlay: ImageButton = root.findViewById(R.id.ePlay)
    private val eActions: LinearLayout = root.findViewById(R.id.eActions)
    private val eDots: TextView = root.findViewById(R.id.eDots)

    private val bg = GradientDrawable().apply { setColor(Color.BLACK) }
    private val morph = TransitionSet().addTransition(ChangeBounds()).addTransition(Fade())
        .setDuration(MORPH_MS).setInterpolator(OvershootInterpolator(0.8f))

    // Sit on the camera hole of whatever phone this is; centred at the top if the camera is off-centre or absent.
    // shortcut: assumes portrait, add rotation handling when landscape support is wanted
    private val hole = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        .cutout?.boundingRects?.firstOrNull { abs(it.centerX() - dm.widthPixels / 2) < dm.widthPixels / 8 }
    private val compactH = maxOf(px(34), (hole?.height() ?: 0) + px(8))
    private val compactW = px(172) // fits between the clock and the status icons
    private val expandedW = minOf(px(360), dm.widthPixels - px(16))

    private val lp = LayoutParams(
        compactW, compactH, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = hole?.let { it.centerY() - compactH / 2 }?.coerceAtLeast(0) ?: px(8)
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private var index = 0
    private var pop: Item? = null
    private var expanded = false
    private var attached = false
    private var screenOn = true
    private var hold = HOLD_MS
    private var radius = compactH / 2f
    private val collapser = Runnable { collapse() }
    private val endPop = Runnable { pop = null; refresh() }
    private val ticker = object : Runnable { // moves the song progress bar, only while expanded (max 12 s)
        override fun run() { bindMedia(); if (expanded) root.postDelayed(this, 1000) }
    }

    init {
        card.background = bg
        bg.cornerRadius = radius
        card.layoutParams.width = compactW
        compact.layoutParams.height = compactH
        val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (expanded) { current()?.open?.go(); collapse() } else expand()
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) > abs(vy)) step(if (vx < 0) 1 else -1) else if (vy > 0) expand() else collapse()
                return true
            }
        })
        card.setOnTouchListener { _, e -> arm(); gestures.onTouchEvent(e) }
        card.setOnClickListener { expand() } // TalkBack path; touches are handled above
        root.setOnTouchListener { _, e ->
            if (expanded && (e.action == MotionEvent.ACTION_OUTSIDE || e.action == MotionEvent.ACTION_DOWN)) collapse()
            false
        }
        root.findViewById<View>(R.id.ePrev).setOnClickListener { current()?.media?.transportControls?.skipToPrevious(); arm() }
        root.findViewById<View>(R.id.eNext).setOnClickListener { current()?.media?.transportControls?.skipToNext(); arm() }
        ePlay.setOnClickListener {
            current()?.media?.let { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause() else it.transportControls.play() }
            arm()
        }
    }

    private fun items() = Hub.live.values.toList()
    private fun current() = pop ?: items().getOrNull(index)

    fun refresh(newKey: String? = null, alert: Boolean = false) {
        val list = items()
        if (newKey != null) index = list.indexOfFirst { it.key == newKey }
        if (index !in list.indices) index = 0
        if (current() == null) return detach()
        attach()
        bind(animate = newKey != null) // content-only updates (progress ticks) skip the animation
        if (alert) expand()
    }

    fun pop(i: Item) {
        pop = i
        root.removeCallbacks(endPop)
        attach()
        bind()
        // Messages open fully so the whole text is readable, then close on their own.
        if (i.message) expand(holdMs(i.text)) else root.postDelayed(endPop, POP_MS)
    }

    fun screen(on: Boolean) {
        screenOn = on
        if (on) refresh() else detach() // screen off: no window, nothing drawn
    }

    private fun attach() {
        if (attached || !screenOn) return
        wm.addView(root, lp)
        attached = true
    }

    private fun detach() {
        root.removeCallbacks(collapser)
        if (expanded) { expanded = false; toCompact(); resizeCompact() }
        if (attached) { wm.removeView(root); attached = false }
    }

    private fun expand(ms: Long = HOLD_MS) {
        hold = ms
        if (!expanded && attached) {
            expanded = true
            // Grow the window first (the island stays centred, so nothing moves), then animate the island.
            lp.width = expandedW
            lp.height = px(420)
            lp.flags = lp.flags or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH // only listen to outside taps while open
            wm.updateViewLayout(root, lp)
            root.afterLayout {
                TransitionManager.beginDelayedTransition(root, morph)
                card.layoutParams = card.layoutParams.apply { width = expandedW }
                compact.visibility = View.GONE
                expandedView.visibility = View.VISIBLE
                setRadius(px(36).toFloat())
            }
            root.post(ticker)
        }
        arm()
    }

    private fun collapse() {
        root.removeCallbacks(collapser)
        if (pop?.message == true) pop = null
        if (!expanded) return
        expanded = false
        TransitionManager.beginDelayedTransition(root, morph)
        toCompact()
        current()?.let { bind(animate = false) }
        root.postDelayed({ if (!expanded) { resizeCompact(); if (current() == null) detach() } }, MORPH_MS)
    }

    private fun toCompact() {
        card.layoutParams = card.layoutParams.apply { width = compactW }
        compact.visibility = View.VISIBLE
        expandedView.visibility = View.GONE
        setRadius(compactH / 2f)
    }

    private fun resizeCompact() {
        lp.width = compactW
        lp.height = compactH
        lp.flags = lp.flags and LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
        if (attached) wm.updateViewLayout(root, lp)
    }

    private fun arm() {
        root.removeCallbacks(collapser)
        if (expanded) root.postDelayed(collapser, hold)
    }

    private fun step(d: Int) {
        val n = items().size
        if (n < 2 || pop != null) return
        index = (index + d + n) % n
        bind()
    }

    private fun setRadius(to: Float) {
        ObjectAnimator.ofFloat(bg, "cornerRadius", radius, to).setDuration(MORPH_MS).start()
        radius = to
    }

    private fun bind(animate: Boolean = true) {
        val i = current() ?: return
        if (animate && attached) TransitionManager.beginDelayedTransition(card)
        val accent = ColorStateList.valueOf(i.accent)
        val playing = i.media?.playbackState?.state == PlaybackState.STATE_PLAYING
        bg.setStroke(px(1), i.accent and 0x00FFFFFF or 0x59000000) // 35% accent ring

        for (v in listOf(cIcon, eIcon)) {
            if (i.art != null) v.setImageBitmap(i.art) else v.setImageIcon(i.icon)
            v.imageTintList = if (i.tint) accent else null
        }
        cLeft.text = i.title
        cLeft.visibility = if (i.media != null) View.GONE else View.VISIBLE
        cRight.text = i.short ?: ""
        cRight.setTextColor(i.accent)
        cBars.visibility = if (i.media != null) View.VISIBLE else View.GONE
        cBars.set(playing, i.accent)
        chrono(cChrono, i)
        chrono(eChrono, i)

        eApp.text = i.app
        eApp.setTextColor(i.accent)
        eTitle.text = i.title
        eText.text = i.text
        eText.maxLines = if (i.message) 12 else 2
        eProg.visibility = if (i.progress >= 0 || i.media != null) View.VISIBLE else View.GONE
        eProg.progressTintList = accent
        if (i.progress >= 0) eProg.progress = i.progress
        eMedia.visibility = if (i.media != null) View.VISIBLE else View.GONE
        ePlay.setImageResource(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        bindMedia()

        eActions.removeAllViews()
        i.actions.forEach { a ->
            val b = TextView(ctx).apply {
                text = a.title
                setTextColor(Color.WHITE)
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, px(9), 0, px(9))
                background = GradientDrawable().apply { setColor(0x1FFFFFFF); cornerRadius = px(20).toFloat() }
                setOnClickListener { a.actionIntent?.go(); collapse() }
            }
            eActions.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = if (eActions.childCount > 0) px(8) else 0 })
        }
        eActions.visibility = if (i.actions.isEmpty()) View.GONE else View.VISIBLE

        val n = items().size
        eDots.text = if (pop == null && n > 1) (0 until n).joinToString("  ") { if (it == index) "●" else "○" } else ""
        eDots.visibility = if (eDots.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun bindMedia() {
        val c = current()?.media ?: return
        val s = c.playbackState ?: return
        val d = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (d <= 0) return
        val drift = if (s.state == PlaybackState.STATE_PLAYING) ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else 0L
        eProg.progress = ((s.position + drift) * 100 / d).toInt()
    }

    // Chronometer ticks itself, once a second, and only while visible.
    private fun chrono(v: Chronometer, i: Item) {
        if (i.chronoBase > 0) {
            v.base = i.chronoBase
            v.isCountDown = i.countDown
            v.visibility = View.VISIBLE
            v.start()
        } else {
            v.stop()
            v.visibility = View.GONE
        }
    }

    private fun PendingIntent.go() = runCatching {
        // Android 14+: we must opt in for an app to open from our overlay.
        val opts = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
        send(ctx, 0, null, null, null, null, opts)
    }

    private fun View.afterLayout(f: () -> Unit) = viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            viewTreeObserver.removeOnPreDrawListener(this)
            f()
            return true
        }
    })
}

// Equaliser: redraws at ~6 fps only while music plays and the island is on screen.
class Bars(ctx: Context, attrs: AttributeSet?) : View(ctx, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var playing = false

    fun set(playing: Boolean, color: Int) {
        this.playing = playing
        paint.color = color
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width / 7f
        val t = SystemClock.uptimeMillis() / 160.0
        for (k in 0..3) {
            val h = height * if (playing) 0.35f + 0.65f * abs(sin(t + k * 1.3)).toFloat() else 0.35f
            val x = k * 2 * w
            c.drawRoundRect(x, (height - h) / 2, x + w, (height + h) / 2, w / 2, w / 2, paint)
        }
        if (playing) postInvalidateDelayed(160)
    }
}
