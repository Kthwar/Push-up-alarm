package com.joation.pushups.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.joation.pushups.data.AlarmItem
import com.joation.pushups.data.AlarmPreferences
import com.joation.pushups.data.AlarmScheduler
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { AlarmPreferences(context) }
    val scheduler = remember { AlarmScheduler(context) }

    var alarm by remember { mutableStateOf(prefs.getAlarm()) }
    var showTimePicker by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    LaunchedEffect(Unit) {
        val permissions = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isNotEmpty()) {
            permissionLauncher.launch(notGranted.toTypedArray())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pushup Alarm") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Alarm Time",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format(Locale.getDefault(), "%02d:%02d", alarm.hour, alarm.minute),
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { showTimePicker = true }) {
                        Text("Set Time")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Pushups Required to Turn Off",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (alarm.pushupGoal > 1) {
                                    val updated = alarm.copy(pushupGoal = alarm.pushupGoal - 1)
                                    alarm = updated
                                    prefs.saveAlarm(updated)
                                    if (updated.isEnabled) scheduler.schedule(updated)
                                }
                            }
                        ) {
                            Text("-", fontSize = 24.sp)
                        }

                        Text(
                            text = "${alarm.pushupGoal}",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedButton(
                            onClick = {
                                val updated = alarm.copy(pushupGoal = alarm.pushupGoal + 1)
                                alarm = updated
                                prefs.saveAlarm(updated)
                                if (updated.isEnabled) scheduler.schedule(updated)
                            }
                        ) {
                            Text("+", fontSize = 24.sp)
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (alarm.isEnabled) "Alarm Enabled" else "Alarm Disabled",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (alarm.isEnabled) "Rings daily at scheduled time" else "Turn switch on to activate",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = alarm.isEnabled,
                        onCheckedChange = { isChecked ->
                            val updated = alarm.copy(isEnabled = isChecked)
                            alarm = updated
                            prefs.saveAlarm(updated)
                            if (isChecked) {
                                scheduler.schedule(updated)
                            } else {
                                scheduler.cancel()
                            }
                        }
                    )
                }
            }

            Button(
                onClick = {
                    val intent = Intent(context, AlarmActivity::class.java).apply {
                        putExtra(AlarmScheduler.EXTRA_PUSHUP_GOAL, alarm.pushupGoal)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Text("Test Pushup Alarm Now", fontSize = 18.sp)
            }

            Text(
                text = "100% Offline App. No Internet Required.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = alarm.hour,
            initialMinute = alarm.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = alarm.copy(
                            hour = timePickerState.hour,
                            minute = timePickerState.minute
                        )
                        alarm = updated
                        prefs.saveAlarm(updated)
                        if (updated.isEnabled) {
                            scheduler.schedule(updated)
                        }
                        showTimePicker = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            },
            text = {
                TimePicker(state = timePickerState)
            }
        )
    }
}
