package app.strideform

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@Composable
fun Life(j: Journal, date: String, today: String, save: Save, settings: () -> Unit) {
    val day = j.day(date)
    var edit by rememberSaveable { mutableStateOf(false) }
    var cycle by rememberSaveable { mutableStateOf<String?>(null) }
    if (date <= today) {
        Tile {
            LineRow("Daily check-in", "Mood ${day.mood ?: "—"}/5   •   Energy ${day.energy ?: "—"}/5   •   Soreness ${day.soreness ?: "—"}/5",
                Icons.Rounded.SelfImprovement, Lilac) { edit = true }
            HorizontalDivider(color = Line)
            LineRow("Sleep  ·  ${day.hours?.fmt() ?: "—"} h", "Work  ${day.work?.fmt() ?: "—"} h   /   Steps  ${day.steps ?: "—"}", Icons.Rounded.Bedtime, Aqua)
            timeWindow(day.sleepStart, day.sleep)?.let { Detail("Sleep  $it") }
            timeWindow(day.workStart, day.work)?.let { Detail("Work  $it") }
            day.weight?.let { LineRow("${j.settings.display(it).fmt()} ${j.settings.unit}", "Body weight", Icons.Rounded.MonitorWeight) }
            if (day.note.isNotBlank()) Text(day.note)
            Action(if (day == CheckIn()) "Check in" else "Edit check-in") { edit = true }
        }
        Tile {
            Counter("Water", "${day.water} ml", day.water > 0) { delta ->
                save { it.updateDay(date) { d -> d.copy(water = (d.water + 250 * delta).coerceAtLeast(0)) } }
            }
            Detail("250 ml per tap")
            HorizontalDivider(color = Line)
            Counter("Alcohol", "${day.drinks} drinks", day.drinks > 0) { delta ->
                save { it.updateDay(date) { d -> d.copy(drinks = (d.drinks + delta).coerceAtLeast(0)) } }
            }
        }
        HealthImport(date, day, save)
        if (edit) CheckInEditor(day, j.settings, { edit = false }) { entry ->
            save { it.updateDay(date) { current ->
                entry.copy(steps = current.steps, importedSleep = current.importedSleep,
                    water = current.water, drinks = current.drinks)
            } }
            edit = false
        }
    } else Detail("Choose today or a past day to log a check-in.")
    if (j.settings.showCycles) {
        Title("Andro & cycles")
        Action("New cycle entry", icon = Icons.Rounded.Add) { cycle = "" }
        j.cycles.sortedByDescending { it.start }.forEach { entry ->
            Tile {
                val status = when {
                    date < entry.start -> "Upcoming"
                    entry.end != null && date > entry.end -> "Ended"
                    else -> "Day ${ChronoUnit.DAYS.between(LocalDate.parse(entry.start), LocalDate.parse(date)) + 1}"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Label(status, Lilac) }
                    Remove("cycle entry") { save { it.copy(cycles = it.cycles - entry) } }
                }
                LineRow(entry.title, "${entry.start}   →   ${entry.end ?: "Ongoing"}") { cycle = entry.id }
                if (entry.notes.isNotBlank()) Detail(entry.notes)
            }
        }
        cycle?.let { key ->
            CycleEditor(j.cycles.find { it.id == key }, date, { cycle = null }) { entry ->
                save { state -> state.copy(cycles = state.cycles.filterNot { it.id == entry.id } + entry) }
                cycle = null
            }
        }
    } else {
        TextButton(onClick = settings) { Text("Manage optional journals") }
    }
}

@Composable
private fun Counter(name: String, count: String, enabled: Boolean, change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(name)
            Title(count, 24)
        }
        IconButton(onClick = { change(-1) }, enabled = enabled) { Icon(Icons.Rounded.Remove, "Decrease $name") }
        FilledIconButton(onClick = { change(1) }) { Icon(Icons.Rounded.Add, "Increase $name") }
    }
}

@Composable
private fun CheckInEditor(day: CheckIn, p: Settings, close: () -> Unit, done: (CheckIn) -> Unit) {
    var mood by rememberSaveable { mutableStateOf(day.mood) }
    var energy by rememberSaveable { mutableStateOf(day.energy) }
    var soreness by rememberSaveable { mutableStateOf(day.soreness) }
    var sleep by rememberSaveable { mutableStateOf(day.sleep?.fmt(2).orEmpty()) }
    var work by rememberSaveable { mutableStateOf(day.work?.fmt(2).orEmpty()) }
    var sleepStart by rememberSaveable { mutableStateOf(day.sleepStart) }
    var workStart by rememberSaveable { mutableStateOf(day.workStart) }
    val initialWeight = day.weight?.let { p.display(it).fmt(2) }.orEmpty()
    var weight by rememberSaveable { mutableStateOf(initialWeight) }
    var note by rememberSaveable { mutableStateOf(day.note) }
    Sheet("Daily check-in", close) {
        Detail("1 is low, 5 is high. Tap again to clear.")
        Rating("Mood", mood) { mood = it }
        Rating("Energy", energy) { energy = it }
        Rating("Soreness", soreness) { soreness = it }
        Row(horizontalArrangement = Gap) {
            Field("Sleep (h)", sleep, Modifier.weight(1f), true) { sleep = it }
            Field("Work (h)", work, Modifier.weight(1f), true) { work = it }
        }
        day.importedSleep?.let { Detail("Leave sleep blank to use ${it.fmt()} h from Health Connect.") }
        val sleepHours = sleep.toDoubleOrNull()
        val workHours = work.toDoubleOrNull()
        if (sleepHours != null && sleepHours > 0) {
            TimeWindow("Sleep", sleepStart, sleepHours) { sleepStart = it }
        }
        if (workHours != null && workHours > 0) {
            TimeWindow("Work", workStart, workHours) { workStart = it }
        }
        Field("Body weight (${p.unit})", weight, number = true) { weight = it }
        Field("What's on your mind?", note, multi = true) { note = it }
        val validHours = listOf(sleep, work).all { it.isEmpty() || (it.toDoubleOrNull() ?: -1.0) in 0.0..24.0 }
        val kg = if (weight == initialWeight) day.weight else weight.toDoubleOrNull()?.let(p::kg)
        val validWeight = weight.isEmpty() || (kg != null && kg > 0 && kg <= 1000)
        if (!validHours) Detail("Use 0–24 hours.", Peach)
        if (!validWeight) Detail("Check the body weight.", Peach)
        Action("Save check-in", validHours && validWeight) {
            done(day.copy(mood = mood, energy = energy, soreness = soreness, sleep = sleep.toDoubleOrNull(),
                sleepStart = sleepStart.takeIf { (sleepHours ?: 0.0) > 0 },
                workStart = workStart.takeIf { (workHours ?: 0.0) > 0 },
                weight = kg, note = note.trim(), work = workHours))
        }
    }
}

@Composable
private fun TimeWindow(label: String, start: String?, duration: Double, set: (String?) -> Unit) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            val initial = start?.let { LocalTime.parse(it) } ?: LocalTime.now()
            TimePickerDialog(context, { _, hour, minute ->
                set(LocalTime.of(hour, minute).toString())
            }, initial.hour, initial.minute, true).show()
        }) {
            Text("$label  ·  ${timeWindow(start, duration) ?: "Add start time"}")
        }
        if (start != null) IconButton(onClick = { set(null) }) { Icon(Icons.Rounded.Close, "Clear $label time") }
    }
}

@Composable
private fun Rating(label: String, score: Int?, change: (Int?) -> Unit) {
    Label(label)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (1..5).forEach { n ->
            FilterChip(score == n, { change(if (score == n) null else n) }, label = { Text("$n") })
        }
    }
}

@Composable
private fun CycleEditor(current: Cycle?, date: String, close: () -> Unit, done: (Cycle) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current?.title.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(current?.start ?: date) }
    var end by rememberSaveable { mutableStateOf(current?.end) }
    var notes by rememberSaveable { mutableStateOf(current?.notes.orEmpty()) }
    Sheet("Cycle journal", close) {
        Field("Name", name) { name = it }
        DateButton(start, "Start  ") { start = it }
        if (end != null) {
            DateButton(end!!, "End  ") { end = it }
            TextButton(onClick = { end = null }) { Text("Clear end date") }
        } else OutlinedButton(onClick = { end = maxOf(start, date) }) { Text("Add end date") }
        Field("Notes and observations", notes, multi = true) { notes = it }
        Detail("These notes stay separate from training recommendations.")
        if ((end ?: start) < start) Detail("End date must be on or after the start.", Peach)
        Action("Save cycle", name.isNotBlank() && (end ?: start) >= start) {
            done(Cycle(name.trim(), start, end, notes.trim(), current?.id ?: id()))
        }
    }
}
