package com.example.pushupalarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.random.Random

private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private fun repeatText(a: Alarm) = when {
    a.days == 127 -> "Every day"
    a.days != 0 -> DAY_NAMES.filterIndexed { i, _ -> (a.days and (1 shl i)) != 0 }.joinToString(" ")
    a.date >= 0 -> LocalDate.ofEpochDay(a.date).toString()
    else -> "Once"
}

private fun describe(ms: Long): String {
    val safeMs = maxOf(0L, ms)
    val d = Duration.ofMillis(safeMs)
    val days = d.toDays()
    val hours = d.toHours() % 24
    val mins = d.toMinutes() % 60
    return (if (days > 0) "${days}d " else "") + "${hours}h ${mins}m"
}

class MainActivity : ComponentActivity() {
    private val tick = mutableIntStateOf(0)
    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick.intValue++ }
    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick.intValue++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { Screen() } } }
    }

    override fun onResume() { super.onResume(); tick.intValue++ }

    @Composable
    private fun Screen() {
        val ctx = LocalContext.current
        var alarms by remember { mutableStateOf(Store.all(ctx)) }
        var editing by remember { mutableStateOf<Alarm?>(null) }

        fun refresh() { alarms = Store.all(ctx) }
        fun save(a: Alarm) {
            runCatching {
                Store.upsert(ctx, a)
                Scheduler.schedule(ctx, a)
                refresh()
                if (a.enabled) {
                    a.nextTrigger()?.let { t ->
                        val diff = t - System.currentTimeMillis()
                        Toast.makeText(ctx, "Rings in ${describe(diff)}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        Scaffold(floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { editing = Alarm(Random.nextInt(1, Int.MAX_VALUE), 7, 0) }) { Text("New alarm") }
        }) { pad ->
            LazyColumn(
                Modifier.padding(pad).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text("Push-up alarms", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp)) }
                item { SetupCard() }
                items(alarms.sortedBy { it.hour * 60 + it.minute }, key = { it.id }) { a ->
                    AlarmCard(
                        a,
                        onEdit = { editing = a },
                        onToggle = { save(a.copy(enabled = it)) },
                        onTest = { ContextCompat.startForegroundService(ctx, AlarmService.startIntent(ctx, a.id)) },
                        onDelete = { Scheduler.cancel(ctx, a.id); Store.delete(ctx, a.id); refresh() }
                    )
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
        editing?.let { EditDialog(it, onDismiss = { editing = null }, onSave = { a -> editing = null; save(a) }) }
    }

    @Composable
    private fun SetupCard() {
        val ctx = LocalContext.current
        @Suppress("UNUSED_VARIABLE") val t = tick.intValue // recompose after returning from settings
        val cam = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notif = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val fsi = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        val acc = isLockServiceEnabled(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

        if (cam && notif && fsi && acc && exact) return

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Setup needed before alarms can work", style = MaterialTheme.typography.titleMedium)
                if (!cam) SetupRow("Camera access (to count push-ups)", "Grant") { askCamera.launch(Manifest.permission.CAMERA) }
                if (!notif) SetupRow("Notifications", "Grant") { askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }
                if (!exact) SetupRow("Alarms & Reminders (exact alarms)", "Open") {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                }
                if (!fsi) SetupRow("Allow full-screen alarm over the lock screen", "Open") {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                }
                if (!acc) SetupRow("Enable the \"Push-up Alarm lock\" accessibility service (keeps you in the app while ringing)", "Open") {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }
    }

    @Composable
    private fun SetupRow(text: String, action: String, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action) }
        }
    }

    @Composable
    private fun AlarmCard(a: Alarm, onEdit: () -> Unit, onToggle: (Boolean) -> Unit, onTest: () -> Unit, onDelete: () -> Unit) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("%02d:%02d".format(a.hour, a.minute), fontSize = 40.sp)
                        Text("${repeatText(a)} • ${a.pushUps} push-ups • vol ${a.volume}%")
                    }
                    Switch(checked = a.enabled, onCheckedChange = onToggle)
                }
                Row {
                    TextButton(onClick = onEdit) { Text("Edit") }
                    TextButton(onClick = onTest) { Text("Test") }
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
    @Composable
    private fun EditDialog(initial: Alarm, onDismiss: () -> Unit, onSave: (Alarm) -> Unit) {
        val ctx = LocalContext.current
        val time = rememberTimePickerState(initial.hour, initial.minute, true)
        var days by remember { mutableIntStateOf(initial.days) }
        var date by remember { mutableLongStateOf(initial.date) }
        var pushUps by remember { mutableFloatStateOf(initial.pushUps.toFloat()) }
        var volume by remember { mutableFloatStateOf(initial.volume.toFloat()) }

        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = {
                    onSave(initial.copy(
                        hour = time.hour, minute = time.minute, days = days,
                        date = if (days == 0) date else -1,
                        pushUps = pushUps.roundToInt(), volume = volume.roundToInt(), enabled = true
                    ))
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TimeInput(time)
                    Text("Repeat (none = one-off)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DAY_NAMES.forEachIndexed { i, n ->
                            FilterChip(selected = (days and (1 shl i)) != 0, onClick = { days = days xor (1 shl i) }, label = { Text(n) })
                        }
                    }
                    if (days == 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (date >= 0) LocalDate.ofEpochDay(date).toString() else "Next occurrence", Modifier.weight(1f))
                        TextButton(onClick = {
                            val d = if (date >= 0) LocalDate.ofEpochDay(date) else LocalDate.now()
                            android.app.DatePickerDialog(ctx, { _, y, m, dd -> date = LocalDate.of(y, m + 1, dd).toEpochDay() },
                                d.year, d.monthValue - 1, d.dayOfMonth).show()
                        }) { Text("Pick date") }
                        if (date >= 0) TextButton(onClick = { date = -1 }) { Text("Clear") }
                    }
                    Text("Push-ups: ${pushUps.roundToInt()}")
                    Slider(pushUps, { pushUps = it }, valueRange = 1f..100f)
                    Text("Alarm volume (enforced): ${volume.roundToInt()}%")
                    Slider(volume, { volume = it }, valueRange = 10f..100f)
                }
            }
        )
    }
}
