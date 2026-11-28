package com.screentimegame.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.screentimegame.app.data.DAILY_POINTS
import com.screentimegame.app.data.GameEngine
import com.screentimegame.app.data.Settings
import com.screentimegame.app.data.Store
import com.screentimegame.app.data.TrackMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Which list the app picker is currently editing. */
private enum class Picking { COUNTED, COSTLY }

/** Which end of the free-hours window the time picker is editing. */
private enum class TimeEdit { START, END }

private fun fmtTime(minutes: Int): String =
    LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

@Composable
fun SettingsScreen(hasPermission: Boolean, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val p = palette()
    val store = remember { Store.get(ctx) }
    var settings by remember { mutableStateOf(store.settings) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var timeEdit by remember { mutableStateOf<TimeEdit?>(null) }

    fun save(new: Settings) {
        settings = new
        store.settings = new
        onChanged()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(eyebrow = "Your rules", title = "Settings")

        PremiumCard {
            Label("What costs points")
            Spacer(Modifier.height(8.dp))
            ModeOption(
                selected = settings.mode == TrackMode.ALL,
                title = "Any screen time",
                detail = "Every app counts, except this one.",
            ) { save(settings.copy(mode = TrackMode.ALL)) }
            ModeOption(
                selected = settings.mode == TrackMode.SELECTED,
                title = "Only apps I choose",
                detail = "For example social media and games.",
            ) { save(settings.copy(mode = TrackMode.SELECTED)) }

            if (settings.mode == TrackMode.SELECTED) {
                OutlinedButton(
                    onClick = { picking = Picking.COUNTED },
                    modifier = Modifier.padding(start = 48.dp, top = 6.dp),
                ) {
                    Text(
                        if (settings.selectedApps.isEmpty()) "Choose apps"
                        else "${settings.selectedApps.size} apps chosen · change"
                    )
                }
                if (settings.selectedApps.isEmpty() && settings.costlyApps.isEmpty()) {
                    Text(
                        "No apps chosen yet, so nothing costs points.",
                        fontSize = 13.sp,
                        color = p.bad,
                        modifier = Modifier.padding(start = 48.dp, top = 6.dp),
                    )
                }
            }
        }

        PremiumCard {
            Label("Costly apps")
            Spacer(Modifier.height(8.dp))
            Hint("Your worst time-wasters. They drain points twice as fast, and always count.")
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { picking = Picking.COSTLY }) {
                Text(
                    if (settings.costlyApps.isEmpty()) "Choose costly apps"
                    else "${settings.costlyApps.size} costly apps · change"
                )
            }
        }

        PremiumCard {
            Label("Daily screen-time allowance")
            Spacer(Modifier.height(8.dp))
            AllowanceSlider(
                title = if (settings.weekendEnabled) "Weekdays: Monday to Friday" else "Every day",
                minutes = settings.drainMinutes,
            ) { minutes -> save(settings.copy(drainMinutes = minutes)) }
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                title = "Separate weekend allowance",
                detail = "Use a different allowance on Saturdays and Sundays.",
                checked = settings.weekendEnabled,
            ) { save(settings.copy(weekendEnabled = it)) }
            if (settings.weekendEnabled) {
                Spacer(Modifier.height(16.dp))
                AllowanceSlider(
                    title = "Weekends: Saturday and Sunday",
                    minutes = settings.weekendDrainMinutes,
                ) { minutes -> save(settings.copy(weekendDrainMinutes = minutes)) }
            }
            Spacer(Modifier.height(8.dp))
            Hint("Each day starts with ${fmtPoints(DAILY_POINTS)} points. Costly apps use time twice as fast; free hours do not use this allowance.")
        }

        PremiumCard {
            Label("Remaining-time reminders")
            Spacer(Modifier.height(8.dp))
            Hint("Choose when to be warned about the screen time you have left, measured at the normal rate.")
            Spacer(Modifier.height(6.dp))
            listOf(30, 15, 5).forEach { minutes ->
                val checked = minutes in settings.timeWarnings
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = checked, role = Role.Checkbox) { enabled ->
                            val warnings = if (enabled) settings.timeWarnings + minutes
                            else settings.timeWarnings - minutes
                            save(settings.copy(timeWarnings = warnings))
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$minutes minutes remaining", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
            Spacer(Modifier.height(6.dp))
            Hint("Turn all three off to disable time reminders. Checks run periodically, so alerts can arrive after a threshold is reached. Reminders wait until free hours end.")
        }

        PremiumCard {
            Label("Free hours")
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                title = "Free during a daily window",
                detail = "For work or school hours, when you have to use the phone.",
                checked = settings.freeEnabled,
            ) { save(settings.copy(freeEnabled = it)) }
            if (settings.freeEnabled) {
                Row(
                    Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = { timeEdit = TimeEdit.START }) { Text("From ${fmtTime(settings.freeStart)}") }
                    OutlinedButton(onClick = { timeEdit = TimeEdit.END }) { Text("To ${fmtTime(settings.freeEnd)}") }
                }
                if (settings.freeStart == settings.freeEnd) {
                    Text(
                        "Start and end are the same, so no time is free.",
                        fontSize = 13.sp,
                        color = p.bad,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        PremiumCard {
            Label("Break bonus")
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                title = "Win points back off the phone",
                detail = "+${GameEngine.BREAK_BONUS} for every full hour between two uses of the phone. " +
                    "Sleep before your first use and after your last one does not count, " +
                    "and a day never goes above ${fmtPoints(DAILY_POINTS)}.",
                checked = settings.breakBonus,
            ) { save(settings.copy(breakBonus = it)) }
        }

        PremiumCard(tint = if (hasPermission) null else p.bad) {
            Label("Usage access")
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        if (hasPermission) "Allowed" else "Not allowed",
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasPermission) p.good else p.bad,
                    )
                    Hint(
                        if (hasPermission) "Screen time is being counted."
                        else "The game cannot count screen time until you allow it."
                    )
                }
                if (!hasPermission) {
                    Button(onClick = { openUsageAccessSettings(ctx) }) { Text("Allow") }
                }
            }
        }

        Hint("Rule changes apply to today and to days that have not finished yet.", Modifier.padding(horizontal = 4.dp))
    }

    picking?.let { which ->
        AppPickerDialog(
            title = if (which == Picking.COUNTED) "Apps that cost points" else "Costly apps (2×)",
            initial = if (which == Picking.COUNTED) settings.selectedApps else settings.costlyApps,
            onDone = { chosen ->
                picking = null
                save(
                    if (which == Picking.COUNTED) settings.copy(selectedApps = chosen)
                    else settings.copy(costlyApps = chosen)
                )
            },
        )
    }

    timeEdit?.let { which ->
        TimeDialog(
            initialMinutes = if (which == TimeEdit.START) settings.freeStart else settings.freeEnd,
            onDismiss = { timeEdit = null },
            onPick = { minutes ->
                timeEdit = null
                save(
                    if (which == TimeEdit.START) settings.copy(freeStart = minutes)
                    else settings.copy(freeEnd = minutes)
                )
            },
        )
    }
}

@Composable
private fun AllowanceSlider(title: String, minutes: Int, onChange: (Int) -> Unit) {
    val p = palette()
    Text(title, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    Text(
        fmtDuration(minutes * 60_000L),
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        color = p.good,
        style = Numeric,
    )
    // Half-hour steps from 1 hour to 10 hours.
    Slider(
        value = minutes.coerceIn(60, 600) / 30f,
        onValueChange = { value ->
            val nextMinutes = value.roundToInt() * 30
            if (nextMinutes != minutes) onChange(nextMinutes)
        },
        valueRange = 2f..20f,
        steps = 17,
        colors = SliderDefaults.colors(
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
            inactiveTrackColor = p.track,
        ),
    )
    Hint(
        String.format(
            Locale.getDefault(),
            "%.1f points per minute at the normal rate.",
            DAILY_POINTS.toFloat() / minutes.coerceAtLeast(1),
        )
    )
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 13.sp, lineHeight = 18.sp, color = palette().muted)
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Hint(detail)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ModeOption(selected: Boolean, title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title, fontWeight = FontWeight.Medium)
            Hint(detail)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initialMinutes / 60,
        initialMinute = initialMinutes % 60,
        is24Hour = false,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette().cardTop,
        shape = RoundedCornerShape(28.dp),
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state = state) },
    )
}

private data class InstalledApp(val pkg: String, val label: String)

private fun loadInstalledApps(ctx: Context): List<InstalledApp> {
    val pm = ctx.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.pkg != ctx.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun AppPickerDialog(title: String, initial: Set<String>, onDone: (Set<String>) -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var chosen by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadInstalledApps(ctx) } }

    Dialog(
        onDismissRequest = { onDone(chosen) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ScreenBackground {
            Column(Modifier.systemBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${chosen.size} chosen")
                        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                    }
                    Button(onClick = { onDone(chosen) }) { Text("Done") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                )
                val list = apps
                if (list == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                } else {
                    val shown = remember(list, query) {
                        list.filter { it.label.contains(query.trim(), ignoreCase = true) }
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        items(shown, key = { it.pkg }) { app ->
                            val checked = app.pkg in chosen
                            val toggle = { chosen = if (checked) chosen - app.pkg else chosen + app.pkg }
                            Row(
                                Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIcon(app.pkg, 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    app.label, Modifier.weight(1f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Checkbox(checked = checked, onCheckedChange = { toggle() })
                            }
                        }
                    }
                }
            }
        }
    }
}
