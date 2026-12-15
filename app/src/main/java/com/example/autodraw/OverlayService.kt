package com.example.autodraw

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.max

class OverlayService : Service() {
    companion object {
        var instance: OverlayService? = null
    }

    private lateinit var wm: WindowManager
    private var bitmap: Bitmap? = null
    private var icon: View? = null
    private var panel: View? = null
    private var sel: SelectionView? = null
    private var selLp: WindowManager.LayoutParams? = null
    private var selAttached = false
    private var touchMode = false
    private var touchBtn: Button? = null
    private val d get() = resources.displayMetrics.density

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("ad", "AutoDraw", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, "ad")
            .setContentTitle("AutoDraw cholche")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .build()
        startForeground(1, n)
        addIcon()
    }

    override fun onDestroy() {
        icon?.let { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        detachSel()
        instance = null
        super.onDestroy()
    }

    private fun lp(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    // ---------- Floating icon ----------
    private fun addIcon() {
        val size = (56 * d).toInt()
        val tv = TextView(this).apply {
            text = "✎"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC3F51B5.toInt())
            }
        }
        val p = lp(size, size).apply { x = 20; y = 400 }
        tv.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0
            var tx = 0f; var ty = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        if (moved) {
                            p.x = sx + dx; p.y = sy + dy
                            wm.updateViewLayout(v, p)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) onIconClick()
                }
                return true
            }
        })
        wm.addView(tv, p)
        icon = tv
    }

    private fun onIconClick() {
        startActivity(
            Intent(this, PickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // ---------- Image pick howar por ----------
    fun onImage(b: Bitmap) {
        bitmap = b
        detachSel()
        panel?.let { runCatching { wm.removeView(it) } }
        touchMode = false
        createSelection(b)
        attachSel()
        addPanel()
    }

    // ---------- Area selection ----------
    inner class SelectionView(c: android.content.Context) : View(c) {
        private val border = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 3 * d
            color = 0xFFFF5722.toInt()
            pathEffect = DashPathEffect(floatArrayOf(20f, 12f), 0f)
        }
        private val handle = Paint().apply { color = 0xFFFF5722.toInt() }
        private val pv = Paint().apply { alpha = 110 }

        override fun onDraw(c: Canvas) {
            bitmap?.let {
                c.drawBitmap(it, null, EdgeProcessor.fit(it.width, it.height, width, height), pv)
            }
            c.drawRect(2f, 2f, width - 2f, height - 2f, border)
            val hs = 28 * d
            c.drawRect(width - hs, height - hs, width.toFloat(), height.toFloat(), handle)
        }
    }

    private fun createSelection(b: Bitmap) {
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels
        var w = (sw * 0.7f).toInt()
        var h = (w.toFloat() * b.height / b.width).toInt()
        if (h > sh * 0.6f) {
            h = (sh * 0.6f).toInt()
            w = (h.toFloat() * b.width / b.height).toInt()
        }
        val p = lp(w, h).apply { x = (sw - w) / 2; y = (sh * 0.25f).toInt() }
        selLp = p
        val v = SelectionView(this)
        v.setOnTouchListener(object : View.OnTouchListener {
            var mode = 1
            var sx = 0; var sy = 0; var sw0 = 0; var sh0 = 0
            var tx = 0f; var ty = 0f
            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        val hs = 44 * d
                        mode = if (e.x > view.width - hs && e.y > view.height - hs) 2 else 1
                        sx = p.x; sy = p.y; sw0 = p.width; sh0 = p.height
                        tx = e.rawX; ty = e.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (mode == 1) {
                            p.x = sx + dx; p.y = sy + dy
                        } else {
                            val min = (80 * d).toInt()
                            p.width = max(min, sw0 + dx)
                            p.height = max(min, sh0 + dy)
                        }
                        wm.updateViewLayout(view, p)
                    }
                }
                return true
            }
        })
        sel = v
    }

    private fun attachSel() {
        val v = sel ?: return
        val p = selLp ?: return
        if (!selAttached) {
            wm.addView(v, p)
            selAttached = true
        }
    }

    private fun detachSel() {
        val v = sel ?: return
        if (selAttached) {
            runCatching { wm.removeView(v) }
            selAttached = false
        }
    }

    // ---------- Control panel ----------
    private fun addPanel() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xDD222222.toInt())
            setPadding(8, 8, 8, 8)
        }
        fun btn(t: String, f: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            setOnClickListener { f() }
        }
        val draw = btn("Draw") { startDraw() }
        val tb = btn("Touch: OFF") { toggleTouch() }
        val x = btn("✕") { closeAll() }
        touchBtn = tb
        row.addView(draw)
        row.addView(tb)
        row.addView(x)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (60 * d).toInt()
        }
        wm.addView(row, p)
        panel = row
    }

    private fun toggleTouch() {
        touchMode = !touchMode
        touchBtn?.text = if (touchMode) "Touch: ON" else "Touch: OFF"
        if (touchMode) detachSel() else attachSel()
    }

    private fun closeAll() {
        detachSel()
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        bitmap = null
        touchMode = false
    }

    // ---------- Draw ----------
    private fun startDraw() {
        val b = bitmap ?: return
        val v = sel ?: return
        if (!selAttached) {
            toast("Age Touch OFF kore area select korun")
            return
        }
        val ds = DrawService.instance
        if (ds == null) {
            toast("Accessibility te AutoDraw ON korun")
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val area = RectF(
            loc[0].toFloat(), loc[1].toFloat(),
            (loc[0] + v.width).toFloat(), (loc[1] + v.height).toFloat()
        )
        touchMode = true
        touchBtn?.text = "Touch: ON"
        detachSel()
        toast("Draw shuru hocche...")
        Thread {
            val strokes = EdgeProcessor.toStrokes(b, area)
            Handler(Looper.getMainLooper()).post {
                ds.draw(strokes) { toast("Draw shesh") }
            }
        }.start()
    }
}
