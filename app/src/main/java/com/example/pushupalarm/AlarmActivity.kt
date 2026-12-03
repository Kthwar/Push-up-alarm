package com.example.pushupalarm

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.Surface
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

class AlarmActivity : ComponentActivity() {
    private lateinit var preview: PreviewView
    private lateinit var counterView: TextView
    private lateinit var hintView: TextView
    private val counter = PushUpCounter()
    private val executor = Executors.newSingleThreadExecutor()
    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
    )
    private var target = 10
    private var finished = false
    private var cameraStarted = false

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AlarmState.active) { finished = true; finishAndRemoveTask(); return } // stale launch
        target = AlarmState.target

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { /* swallowed while ringing */ }
        })

        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
        counterView = TextView(this).apply {
            textSize = 56f; setTextColor(Color.WHITE); setShadowLayer(8f, 0f, 0f, Color.BLACK)
            text = "0 / $target"
        }
        hintView = TextView(this).apply {
            textSize = 20f; setTextColor(Color.WHITE); setShadowLayer(8f, 0f, 0f, Color.BLACK)
            text = counter.status
        }
        val m = ViewGroup.LayoutParams.MATCH_PARENT
        val w = ViewGroup.LayoutParams.WRAP_CONTENT
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(preview, FrameLayout.LayoutParams(m, m))
            addView(counterView, FrameLayout.LayoutParams(w, w, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addView(hintView, FrameLayout.LayoutParams(w, w, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 48 })
        })
        hideBars()
    }

    override fun onResume() {
        super.onResume()
        if (finished) return
        AlarmState.visible = true
        AlarmState.activity = WeakReference(this)
        hideBars()
        if (!cameraStarted) preview.post { startCamera() }
    }

    override fun onPause() {
        AlarmState.visible = false
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (AlarmState.active && !finished) {
            launchAlarmUi(this)
        }
    }

    override fun onStop() {
        super.onStop()
        if (AlarmState.active && !finished) {
            launchAlarmUi(this)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !finished) hideBars()
    }

    override fun onDestroy() {
        if (AlarmState.activity?.get() === this) AlarmState.activity = null
        detector.close(); executor.shutdown()
        super.onDestroy()
    }

    private fun hideBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun startCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            hintView.text = "Camera permission missing - alarm will stop by itself after 5 minutes"
            return
        }
        cameraStarted = true
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val prev = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(preview.display?.rotation ?: Surface.ROTATION_90)
                .build()
            analysis.setAnalyzer(executor, ImageAnalysis.Analyzer { analyze(it) })
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, prev, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null) { proxy.close(); return }
        val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        detector.process(img)
            .addOnSuccessListener { onPose(it) }
            .addOnCompleteListener { proxy.close() }
    }

    private fun onPose(pose: Pose) {
        if (finished) return
        counter.update(pose)
        counterView.text = "${counter.count} / $target"
        hintView.text = counter.status
        if (counter.count >= target) {
            finished = true
            counterView.text = "Done!"
            AlarmService.stop(this)     // stops sound, lifts volume lock + app lock
            finishAndRemoveTask()
        }
    }
}
