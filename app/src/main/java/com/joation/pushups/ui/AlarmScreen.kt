package com.joation.pushups.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joation.pushups.detector.PushupDetector

@Composable
fun AlarmScreen(
    pushupGoal: Int,
    onGoalReached: () -> Unit
) {
    var pushupCount by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Get into pushup position") }

    val pushupDetector = remember {
        PushupDetector(
            onPushupCountChanged = { count ->
                pushupCount = count
                if (count >= pushupGoal) {
                    onGoalReached()
                }
            },
            onStatusChanged = { status ->
                statusText = status
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            pushupDetector.close()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        CameraPreview(
            pushupDetector = pushupDetector,
            modifier = Modifier.fillMaxSize()
        )

        // Overlay Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.75f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ALARM RINGING!",
                        color = Color.Red,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Complete your pushups to turn off",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "$pushupCount / $pushupGoal",
                        color = Color.Yellow,
                        fontSize = 54.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "PUSHUPS DONE",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Overlay Bottom Instructions & Action
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
            ) {
                Text(
                    text = statusText,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            Button(
                onClick = {
                    if (pushupCount >= pushupGoal) {
                        onGoalReached()
                    }
                },
                enabled = pushupCount >= pushupGoal,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Green,
                    disabledContainerColor = Color.Gray.copy(alpha = 0.5f)
                )
            ) {
                Text(
                    text = if (pushupCount >= pushupGoal) "DISMISS ALARM" else "DO PUSHUPS TO DISMISS",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (pushupCount >= pushupGoal) Color.Black else Color.White
                )
            }
        }
    }
}
