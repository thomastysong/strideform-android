package app.strideform

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun Trends(j: Journal, date: String, save: Save) {
    var metric by rememberSaveable { mutableStateOf("Sets") }
    val p = j.settings
    val end = LocalDate.parse(date)
    val dates = (6 downTo 0).map { end.minusDays(it.toLong()).toString() }
    val history = j.history.filter { it.date <= date }.sortedByDescending { it.date }
    val week = history.filter { it.date in dates }
    val activities = j.cardio.filter { it.date in dates }
    val trained = j.trainingDays(end.minusDays(6), end)
    val lifts = week.flatMap { it.lifts }
    val volume = p.display(week.sumOf { it.volume })
    Tile {
        Label("Last 7 days", Lime)
        Title("${trained.size} training days", 32)
        Detail("${lifts.size} sets   •   ${volume.fmt()} ${p.unit} volume   •   ${activities.sumOf { it.minutes }} min cardio")
        Choices(listOf("Sets", "Sleep", "Mood", "Weight", "Steps", "Work", "Drinks", "Protein"), metric) { metric = it }
        val values = dates.map { d ->
            val day = j.days[d]
            when (metric) {
                "Sleep" -> day?.hours
                "Mood" -> day?.mood?.toDouble()
                "Weight" -> day?.weight?.let(p::display)
                "Steps" -> day?.steps?.toDouble()
                "Work" -> day?.work
                "Drinks" -> day?.drinks?.toDouble()
                "Protein" -> j.eaten(d).takeIf { it.isNotEmpty() }?.sumOf { it.protein }
                else -> week.filter { it.date == d }.sumOf { it.lifts.size }.toDouble()
            }
        }
        val maximum = (values.filterNotNull().maxOrNull() ?: 1.0).coerceAtLeast(1.0)
        val color = when (metric) {
            "Sets" -> Lime
            "Sleep", "Mood" -> Lilac
            else -> Aqua
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            dates.forEachIndexed { i, d ->
                val value = values[i]
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Detail(value?.fmt() ?: "—")
                    Box(Modifier.width(18.dp).height((3 + 82 * (value ?: 0.0) / maximum).dp)
                        .background(if (value == null || value == 0.0) Line else color, RoundedCornerShape(5.dp)))
                    Detail(LocalDate.parse(d).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()))
                }
            }
        }
        Detail(when (metric) {
            "Sleep", "Work" -> "Hours per day"
            "Mood" -> "Daily mood out of 5"
            "Weight" -> "Body weight in ${p.unit}"
            "Protein" -> "Grams consumed"
            else -> "$metric per day"
        })
    }
    val groups = lifts.groupingBy { exercises.getValue(it.move).muscle }.eachCount()
    if (groups.isNotEmpty()) {
        Title("Muscle balance")
        Tile {
            groups.toList().sortedByDescending { it.second }.forEach { (muscle, count) ->
                Detail("$muscle   ·   $count sets", White)
                LinearProgressIndicator(progress = { count.toFloat() / lifts.size }, Modifier.fillMaxWidth(),
                    color = Lilac, trackColor = Line)
            }
        }
    }
    val records = history.flatMap { it.lifts }.groupBy { it.move }
    if (records.isNotEmpty()) {
        Title("Personal records")
        Tile {
            records.forEach { (move, sets) ->
                val best = sets.maxWith(compareBy<Lift> { it.kg }.thenBy { it.reps })
                val load = if (best.kg == 0.0) "Bodyweight" else "${p.display(best.kg).fmt(2)} ${p.unit}"
                LineRow(move, "$load × ${best.reps}", Icons.Rounded.EmojiEvents, Lime)
            }
        }
    }
    Title("History")
    val cardio = j.cardio.filter { it.date <= date }.sortedByDescending { it.date }
    if (history.isEmpty() && cardio.isEmpty()) Detail("Finish a workout or log cardio to start your history.")
    history.forEach { session ->
        key(session.id) {
            var expanded by rememberSaveable { mutableStateOf(false) }
            Tile {
                LineRow(session.routine.name, "${session.date}   •   ${session.minutes} min   •   ${session.lifts.size} sets",
                    Icons.Rounded.FitnessCenter) { expanded = !expanded }
                if (expanded) {
                    session.lifts.groupBy { it.move }.forEach { (move, sets) ->
                        Text(move)
                        Detail(sets.joinToString("   /   ") { "${p.display(it.kg).fmt(2)} ${p.unit} × ${it.reps}" })
                    }
                    Detail(listOf("Too hard", "Just right", "Too easy")[session.rating + 1], Lime)
                    if (session.notes.isNotBlank()) Text(session.notes)
                    Remove("session") { save { it.copy(history = it.history - session) } }
                }
            }
        }
    }
    cardio.forEach { activity ->
        key(activity.id) {
            Tile {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        LineRow(activity.type, "${activity.date}  •  ${activity.minutes} min  •  ${activity.km.fmt()} km",
                            Icons.AutoMirrored.Rounded.DirectionsRun, Aqua)
                    }
                    Remove("activity") { save { it.copy(cardio = it.cardio - activity) } }
                }
            }
        }
    }
}
