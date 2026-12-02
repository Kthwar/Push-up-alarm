package com.joation.pushups.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.joation.pushups.data.AlarmScheduler
import com.joation.pushups.service.AlarmSoundPlayer

class AlarmActivity : ComponentActivity() {

    private lateinit var soundPlayer: AlarmSoundPlayer
    private var isGoalReached = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        turnOnScreenAndShowOnLockScreen()

        val pushupGoal = intent.getIntExtra(AlarmScheduler.EXTRA_PUSHUP_GOAL, 10)

        soundPlayer = AlarmSoundPlayer(this)
        soundPlayer.startAlarm()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isGoalReached) {
                    soundPlayer.stopAlarm()
                    finish()
                }
            }
        })

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AlarmScreen(
                        pushupGoal = pushupGoal,
                        onGoalReached = {
                            isGoalReached = true
                            soundPlayer.stopAlarm()
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun turnOnScreenAndShowOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        super.onDestroy()
        soundPlayer.stopAlarm()
    }
}
