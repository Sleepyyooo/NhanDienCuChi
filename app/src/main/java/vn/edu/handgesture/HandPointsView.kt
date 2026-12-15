package vn.edu.handgesture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.view.View
import kotlin.math.min

class HandPointsView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fingers = arrayOf(
        intArrayOf(0, 1, 2, 3, 4),
        intArrayOf(0, 5, 6, 7, 8),
        intArrayOf(5, 9, 10, 11, 12),
        intArrayOf(9, 13, 14, 15, 16),
        intArrayOf(13, 17, 18, 19, 20),
        intArrayOf(17, 0)
    )
    private var landmarks: List<PointF> = emptyList()

    fun show(points: List<PointF>) {
        landmarks = points
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (landmarks.size != 21) return

        val minX = landmarks.minOf { it.x }
        val maxX = landmarks.maxOf { it.x }
        val minY = landmarks.minOf { it.y }
        val maxY = landmarks.maxOf { it.y }
        val px = resources.displayMetrics.density
        val padding = 10 * px
        if (width < 2 * padding || height < 2 * padding) return
        val scale = min(
            (width - 2 * padding) / (maxX - minX).coerceAtLeast(1f),
            (height - 2 * padding) / (maxY - minY).coerceAtLeast(1f)
        )
        val centerX = (minX + maxX) / 2
        val centerY = (minY + maxY) / 2
        fun x(i: Int) = width / 2f + (landmarks[i].x - centerX) * scale
        fun y(i: Int) = height / 2f + (landmarks[i].y - centerY) * scale

        paint.color = 0xFF067252.toInt()
        paint.strokeWidth = 2 * px
        paint.strokeCap = Paint.Cap.ROUND
        for (finger in fingers) {
            for (i in 1 until finger.size) {
                val first = finger[i - 1]
                val second = finger[i]
                canvas.drawLine(x(first), y(first), x(second), y(second), paint)
            }
        }

        paint.color = 0xFF133329.toInt()
        for (i in landmarks.indices) {
            canvas.drawCircle(x(i), y(i), 2.5f * px, paint)
        }
    }
}
