package com.joation.pushups.detector

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlin.math.abs
import kotlin.math.atan2

enum class PushupState {
    UP,
    DOWN
}

class PushupDetector(
    private val onPushupCountChanged: (Int) -> Unit,
    private val onStatusChanged: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val options = PoseDetectorOptions.Builder()
        .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
        .build()

    private val poseDetector = PoseDetection.getClient(options)

    private var currentState = PushupState.UP
    private var pushupCount = 0

    fun resetCount() {
        pushupCount = 0
        currentState = PushupState.UP
        onPushupCountChanged(pushupCount)
        onStatusChanged("Get into pushup position")
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        poseDetector.process(inputImage)
            .addOnSuccessListener { pose ->
                processPose(pose)
            }
            .addOnFailureListener {
                onStatusChanged("Pose detection error")
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun processPose(pose: Pose) {
        val leftShoulder = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
        val rightShoulder = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
        val leftElbow = pose.getPoseLandmark(PoseLandmark.LEFT_ELBOW)
        val rightElbow = pose.getPoseLandmark(PoseLandmark.RIGHT_ELBOW)
        val leftWrist = pose.getPoseLandmark(PoseLandmark.LEFT_WRIST)
        val rightWrist = pose.getPoseLandmark(PoseLandmark.RIGHT_WRIST)

        if (leftShoulder == null || rightShoulder == null ||
            leftElbow == null || rightElbow == null ||
            leftWrist == null || rightWrist == null
        ) {
            onStatusChanged("Make sure your upper body is visible")
            return
        }

        val minConfidence = 0.5f
        if (leftShoulder.inFrameLikelihood < minConfidence ||
            rightShoulder.inFrameLikelihood < minConfidence ||
            leftElbow.inFrameLikelihood < minConfidence ||
            rightElbow.inFrameLikelihood < minConfidence
        ) {
            onStatusChanged("Position camera to see your arms")
            return
        }

        val leftAngle = calculateAngle(leftShoulder, leftElbow, leftWrist)
        val rightAngle = calculateAngle(rightShoulder, rightElbow, rightWrist)
        val avgAngle = (leftAngle + rightAngle) / 2f

        when (currentState) {
            PushupState.UP -> {
                onStatusChanged("Lower your body")
                if (avgAngle < 105f) {
                    currentState = PushupState.DOWN
                    onStatusChanged("Down! Now push up!")
                }
            }
            PushupState.DOWN -> {
                onStatusChanged("Push up!")
                if (avgAngle > 155f) {
                    currentState = PushupState.UP
                    pushupCount++
                    onPushupCountChanged(pushupCount)
                    onStatusChanged("Good job! Rep #$pushupCount")
                }
            }
        }
    }

    companion object {
        fun calculateAngle(
            first: PoseLandmark,
            second: PoseLandmark,
            third: PoseLandmark
        ): Double {
            var angle = Math.toDegrees(
                (atan2(
                    (third.position.y - second.position.y).toDouble(),
                    (third.position.x - second.position.x).toDouble()
                ) - atan2(
                    (first.position.y - second.position.y).toDouble(),
                    (first.position.x - second.position.x).toDouble()
                ))
            )
            angle = abs(angle)
            if (angle > 180.0) {
                angle = 360.0 - angle
            }
            return angle
        }
    }

    fun close() {
        poseDetector.close()
    }
}
