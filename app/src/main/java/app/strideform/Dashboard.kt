package app.strideform

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun Dashboard(j: Journal, date: String, today: String, save: Save, pick: (String) -> Unit,
              go: (Int) -> Unit, profile: () -> Unit) {
    val selected = LocalDate.parse(date)
    val monday = selected.minusDays(selected.dayOfWeek.value - 1L)
    val trained = j.trainingDays(monday, monday.plusDays(6))
    if (j.profile.isNotBlank() && date == today) Label("${j.profile}  /  ${j.settings.focus}", Aqua)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(7) { i ->
            val day = monday.plusDays(i.toLong())
            val active = selected == day
            val palette = if (active) Ink else White
            Column(Modifier.weight(1f).padding(horizontal = 2.dp)
                .background(if (active) Lime else Panel, RoundedCornerShape(14.dp))
                .clickable { pick(day.toString()) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), color = if (active) Ink else Muted,
                    fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(day.dayOfMonth.toString(), color = palette, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                val dot = when (day.toString()) {
                    in trained -> if (active) Ink else Lime
                    in j.schedule -> if (active) Ink else Lilac
                    else -> Color.Transparent
                }
                Box(Modifier.size(5.dp).background(dot, CircleShape))
            }
        }
    }
    val recovery = j.goal?.let { date in it.start..it.end } == true && date !in trained &&
        date !in j.schedule && j.active == null
    if (recovery) {
        Tile {
            Label("Goal plan", Lime)
            Title("Recovery day")
            val next = j.schedule.keys.filter { it > date }.minOrNull()
            if (next != null) LineRow(j.schedule.getValue(next).name, next, Icons.Rounded.CalendarMonth) { pick(next) }
            TextButton({ go(1) }) { Text("Train anyway") }
        }
    } else if (date in trained && date !in j.schedule && j.active == null) {
        Tile {
            LineRow("Training logged", "Review your sets and progress", Icons.Rounded.CheckCircle) { go(4) }
            OutlinedButton(onClick = { go(1) }) { Text("Train again") }
        }
    } else WorkoutHero(j, date, today, save) { go(1) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Title("Daily snapshot", 25) }
        Detail("${trained.size}/${j.settings.days} days this week", Lime)
    }
    val day = j.day(date)
    val meals = if (date > today) j.meals.filter { it.date == date } else j.eaten(date)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(Icons.Rounded.LocalFireDepartment, Peach, meals.sumOf { it.kcal }.roundToInt().toString(),
            if (date > today) "Planned kcal" else "Calories") { go(2) }
        Stat(Icons.Rounded.Restaurant, Aqua, "${meals.sumOf { it.protein }.roundToInt()}g", "Protein") { go(2) }
        Stat(Icons.Rounded.Bedtime, Lilac, day.hours?.let { "${it.fmt()}h" } ?: "—", "Sleep") { go(3) }
    }
    if (date == today && j.profile.isBlank() && j.drive == null) {
        Tile {
            LineRow("Set up your profile", "Create a local profile or restore a backup",
                Icons.Rounded.AccountCircle, Aqua, profile)
        }
    }
    if (date <= today) {
        Tile {
            LineRow(if (day.mood == null) "How are you feeling?" else "Mood  ${day.mood}/5",
                "Sleep, energy and daily check-in", Icons.Rounded.SentimentSatisfiedAlt, Lilac) { go(3) }
        }
        if (!recovery && date !in trained && date !in j.schedule && j.active == null) {
            val advice = j.advise(date)
            Tile {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Gap) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Lime)
                    Label("Training coach", Lime)
                }
                Text(advice.reason)
                if (advice.samples > 0) Detail("Based on your check-in and ${advice.samples} rated session(s).")
            }
        }
    }
    Tile {
        LineRow("Meals", "${j.meals.count { it.date == date && it.planned }} planned", Icons.Rounded.RestaurantMenu, Peach) { go(2) }
        if (date <= today) {
            HorizontalDivider(color = Line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    LineRow("Water", "${day.water} ml", Icons.Rounded.WaterDrop, Aqua) { go(3) }
                }
                OutlinedButton(onClick = { save { it.updateDay(date) { d -> d.copy(water = d.water + 250) } } }) { Text("+250 ml") }
            }
        }
    }
}

@Composable
private fun RowScope.Stat(icon: ImageVector, color: Color, value: String, label: String, tap: () -> Unit) {
    Column(Modifier.weight(1f).background(Panel, Shape).clickable(onClick = tap)
        .padding(horizontal = 12.dp, vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = color)
        Title(value, 29)
        Detail(label)
    }
}
