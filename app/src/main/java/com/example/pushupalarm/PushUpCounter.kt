package com.example.pushupalarm

import android.graphics.PointF
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Counts push-ups from the elbow angle. Phone on the floor, you side-on to the camera.
 * Tune DOWN_BELOW / UP_ABOVE if your reps are not detected.
 */
class PushUpCounter {
    var count = 0; private set
    var status = "Get into push-up position, side-on to the camera"; private set

    private val DOWN_BELOW = 100f
    private val UP_ABOVE = 150f
    private var down = false
    private var smooth = -1f

    private class Side(val angle: Float, val horizontal: Boolean, val score: Float)

    private fun angle(a: PointF, b: PointF, c: PointF): Float {
        val deg = Math.toDegrees((atan2(c.y - b.y, c.x - b.x) - atan2(a.y - b.y, a.x - b.x)).toDouble()).toFloat()
        val x = abs(deg)
        return if (x > 180f) 360f - x else x
    }

    private fun side(p: Pose, s: Int, e: Int, w: Int, h: Int): Side? {
        val ls = p.getPoseLandmark(s) ?: return null
        val le = p.getPoseLandmark(e) ?: return null
        val lw = p.getPoseLandmark(w) ?: return null
        val lh = p.getPoseLandmark(h) ?: return null
        val score = minOf(ls.inFrameLikelihood, le.inFrameLikelihood, lw.inFrameLikelihood, lh.inFrameLikelihood)
        if (score < 0.5f) return null
        val horizontal = abs(lh.position.y - ls.position.y) < 0.8f * abs(lh.position.x - ls.position.x)
        return Side(angle(ls.position, le.position, lw.position), horizontal, score)
    }

    fun update(pose: Pose) {
        val best = listOfNotNull(
            side(pose, PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, PoseLandmark.LEFT_HIP),
            side(pose, PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST, PoseLandmark.RIGHT_HIP)
        ).maxByOrNull { it.score }

        if (best == null) {
            status = "Can't see you - move back so your whole body is in frame"
            down = false; smooth = -1f; return
        }
        if (!best.horizontal) {
            status = "Get into push-up position (side-on to the camera)"
            down = false; smooth = -1f; return
        }
        smooth = if (smooth < 0) best.angle else 0.6f * smooth + 0.4f * best.angle
        if (!down && smooth < DOWN_BELOW) {
            down = true
        } else if (down && smooth > UP_ABOVE) {
            down = false
            count++
        }
        status = if (down) "Now push up!" else "Go down"
    }
}
