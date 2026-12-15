package com.example.autodraw

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PointF
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot
import kotlin.math.max

class DrawService : AccessibilityService() {
    companion object {
        var instance: DrawService? = null
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    fun draw(strokes: List<List<PointF>>, onDone: () -> Unit) {
        var i = 0
        fun next() {
            if (i >= strokes.size) {
                onDone()
                return
            }
            val pts = strokes[i++]
            val path = Path()
            path.moveTo(pts[0].x, pts[0].y)
            var len = 0f
            for (j in 1 until pts.size) {
                path.lineTo(pts[j].x, pts[j].y)
                len += hypot(pts[j].x - pts[j - 1].x, pts[j].y - pts[j - 1].y)
            }
            val dur = max(20L, (len / 1.5f).toLong())
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, dur))
                .build()
            val ok = dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) { next() }
                override fun onCancelled(d: GestureDescription?) { next() }
            }, null)
            if (!ok) handler.post { next() }
        }
        next()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
