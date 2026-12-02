package com.joation.pushups

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2

class PushupDetectorTest {

    private fun calculateAngle(
        firstX: Float, firstY: Float,
        secondX: Float, secondY: Float,
        thirdX: Float, thirdY: Float
    ): Double {
        var angle = Math.toDegrees(
            (atan2((thirdY - secondY).toDouble(), (thirdX - secondX).toDouble()) -
                    atan2((firstY - secondY).toDouble(), (firstX - secondX).toDouble()))
        )
        angle = abs(angle)
        if (angle > 180.0) {
            angle = 360.0 - angle
        }
        return angle
    }

    @Test
    fun test90DegreeAngle() {
        val angle = calculateAngle(0f, 0f, 0f, 10f, 10f, 10f)
        assertEquals(90.0, angle, 0.1)
    }

    @Test
    fun test180DegreeStraightArm() {
        val angle = calculateAngle(0f, 0f, 0f, 10f, 0f, 20f)
        assertEquals(180.0, angle, 0.1)
    }
}
