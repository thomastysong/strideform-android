package app.strideform

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun WorkoutHero(j: Journal, date: String, today: String, save: Save, open: () -> Unit) {
    val current = j.active
    val planned = j.schedule[date]
    val routine = current?.routine ?: planned ?: j.advise(date).plan
    val label = when {
        current != null -> "In progress   /   ${current.lifts.size} sets"
        planned != null -> "On your schedule"
        else -> "Recommended   /   ${j.settings.focus}"
    }
    Box(Modifier.fillMaxWidth().clip(Shape)) {
        Image(painterResource(if (current == null) R.drawable.lift else R.drawable.rack), null,
            Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            listOf(Color(0xf6091114), Color(0xaa0d1012), Color(0x230d1012)))))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(label, Lime)
            Title(routine.name, 38)
            Detail("${routine.moves.size} exercises   •   ${routine.sets} sets × ${routine.reps} reps", White)
            Spacer(Modifier.height(14.dp))
            val future = date > today
            val button = when {
                current != null -> "Resume workout"
                future && planned != null -> "Clear scheduled workout"
                future -> "Schedule workout"
                else -> "Start workout"
            }
            Action(button, icon = if (future && current == null) Icons.Rounded.CalendarMonth else Icons.Rounded.PlayArrow) {
                if (current == null) save {
                    when {
                        future && planned != null -> it.copy(schedule = it.schedule - date)
                        future -> it.copy(schedule = it.schedule + (date to routine))
                        it.active == null -> it.copy(active = Workout(date, routine))
                        else -> it
                    }
                }
                open()
            }
            if (!future && current == null && planned != null) {
                TextButton(onClick = {
                    save { it.copy(schedule = it.schedule - date) }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Clear scheduled workout")
                }
            }
        }
    }
}

@Composable
fun Training(j: Journal, date: String, today: String, save: Save, scroll: ScrollState, onFinish: () -> Unit) {
    var demo by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Routine?>(null) }
    var builder by rememberSaveable { mutableStateOf(false) }
    var cardio by rememberSaveable { mutableStateOf(false) }
    var library by rememberSaveable { mutableStateOf("Routines") }
    if (j.active != null) {
        ActiveWorkout(j, j.active, save, scroll, onFinish) { demo = it }
    } else {
        WorkoutHero(j, date, today, save) {}
        val suggested = j.schedule[date] ?: j.advise(date).plan
        TextButton(onClick = { preview = suggested }) { Text("View exercises & form") }
        GoalCard(j, date, today, save)
        if (date <= today) {
            Tile {
                LineRow("Log cardio", "Run, walk, cycle or swim", Icons.AutoMirrored.Rounded.DirectionsRun, Aqua) { cardio = true }
            }
        }
        Choices(listOf("Routines", "Exercises"), library) { library = it }
        if (library == "Routines") {
            Action("Create routine", icon = Icons.Rounded.Add) { builder = true }
            if (j.routines.isNotEmpty()) {
                Title("My routines")
                Tile {
                    j.routines.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { RoutineRow(r) { preview = r } }
                            Remove(r.name) { save { it.copy(routines = it.routines - r) } }
                        }
                    }
                }
            }
            Title("Ready to train")
            Tile { programs.forEach { r -> RoutineRow(r) { preview = r } } }
        } else {
            Tile {
                ExerciseList("Use this exercise") { name ->
                    preview = Routine(name, listOf(name), reps = j.settings.targetReps())
                }
            }
        }
        if (cardio) CardioEditor(date, { cardio = false }) { entry ->
            save { it.copy(cardio = it.cardio + entry) }
            cardio = false
        }
        if (builder) Builder(j.routines, { builder = false }) { routine ->
            save { it.copy(routines = it.routines + routine) }
            builder = false
            preview = routine
        }
        preview?.let { r ->
            Sheet(r.name, { preview = null }) {
                Detail("${r.sets} sets × ${r.reps} reps per exercise")
                r.moves.forEach { name ->
                    LineRow(name, exercises.getValue(name).muscle, Icons.Rounded.PlayCircleOutline) { demo = name }
                }
                if (date <= today) Action("Start workout") {
                    save { if (it.active == null) it.copy(active = Workout(date, r)) else it }
                    preview = null
                }
                var whenToTrain by remember { mutableStateOf(maxOf(date, today)) }
                DateButton(whenToTrain, "Plan for ") { whenToTrain = it }
                OutlinedButton(onClick = {
                    save { journal ->
                        if (whenToTrain == date && journal.schedule[date] == r) journal
                        else journal.copy(schedule = journal.schedule + (whenToTrain to r.copy(planId = null)))
                    }
                    preview = null
                }, enabled = whenToTrain >= today) {
                    Text(if (whenToTrain in j.schedule) "Replace scheduled workout" else "Add to schedule")
                }
            }
        }
    }
    demo?.let { FormGuide(exercises.getValue(it)) { demo = null } }
}

@Composable
private fun RoutineRow(r: Routine, click: () -> Unit) {
    LineRow(r.name, "${r.moves.size} exercises   •   ${r.sets} × ${r.reps}", Icons.Rounded.FitnessCenter, action = click)
}

@Composable
private fun ExerciseList(action: String, selected: List<String> = emptyList(),
                         selectedAction: String = "Remove from routine", pick: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var equipment by rememberSaveable { mutableStateOf("All equipment") }
    var muscle by rememberSaveable { mutableStateOf("All muscles") }
    var goal by rememberSaveable { mutableStateOf("All goals") }
    var guide by rememberSaveable { mutableStateOf<String?>(null) }
    Field("Search exercise, muscle or equipment", search) { search = it }
    Choices(listOf("All goals", "Muscle", "Strength", "Endurance"), goal) { goal = it }
    Choices(listOf("All equipment", "Free weights", "Machines", "Cables", "Calisthenics"), equipment) { equipment = it }
    Choices(listOf("All muscles") + exercises.values.map { it.muscle }.distinct().sorted(), muscle) { muscle = it }
    val results = exercises.values.filter {
        (equipment == "All equipment" || it.category == equipment) &&
            (muscle == "All muscles" || it.muscle == muscle) && it.matches(goal) &&
            "${it.name} ${it.muscle} ${it.gear} ${it.category}".contains(search.trim(), true)
    }
    Label(if (results.isEmpty()) "No matching exercises" else "${results.size} exercises  /  Tap to see form", Aqua)
    results.forEach { item ->
        val chosen = item.name in selected
        val label = if (chosen) selectedAction else action
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                LineRow(item.name, "${item.muscle}   •   ${item.gear}", Icons.Rounded.PlayCircleOutline,
                    if (chosen) Lime else Aqua) { guide = item.name }
            }
            IconButton({ pick(item.name) }) {
                Icon(if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                    "$label · ${item.name}", tint = if (chosen) Lime else White)
            }
        }
    }
    guide?.let { name ->
        FormGuide(exercises.getValue(name), if (name in selected) selectedAction else action, {
            guide = null
            pick(name)
        }) { guide = null }
    }
}

@Composable
private fun Builder(routines: List<Routine>, close: () -> Unit, create: (Routine) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var moves by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sets by rememberSaveable { mutableStateOf("3") }
    var reps by rememberSaveable { mutableStateOf("10") }
    Sheet("New routine", close) {
        Field("Routine name", name) { name = it.take(40) }
        Row(horizontalArrangement = Gap) {
            Field("Sets", sets, Modifier.weight(1f), true) { sets = it }
            Field("Reps", reps, Modifier.weight(1f), true) { reps = it }
        }
        val unique = (routines + programs).none { it.name.equals(name.trim(), true) }
        val valid = sets.toIntOrNull() in 1..20 && reps.toIntOrNull() in 1..999
        if (!unique) Detail("Choose another name.", Peach)
        if (!valid) Detail("Use 1–20 sets and 1–999 reps.", Peach)
        Action("Save routine  ·  ${moves.size} selected", valid && unique && name.isNotBlank() && moves.isNotEmpty()) {
            create(Routine(name.trim(), moves, sets.toInt(), reps.toInt()))
        }
        Detail(if (moves.isEmpty()) "Add exercises in training order" else moves.joinToString("  →  "))
        ExerciseList("Add to routine", moves) { moves = if (it in moves) moves - it else moves + it }
    }
}

@Composable
private fun CardioEditor(date: String, close: () -> Unit, done: (Cardio) -> Unit) {
    var activity by rememberSaveable { mutableStateOf("Run") }
    var duration by rememberSaveable { mutableStateOf("") }
    var distance by rememberSaveable { mutableStateOf("") }
    Sheet("Log cardio", close) {
        Choices(listOf("Run","Walk","Cycle","Swim","Hike","Other"), activity) { activity = it }
        Field("Minutes", duration, number = true) { duration = it }
        Field("Distance (km, optional)", distance, number = true) { distance = it }
        Action("Log activity", duration.toIntOrNull() in 1..1440 &&
            (distance.isEmpty() || distance.toDoubleOrNull() != null)) {
            done(Cardio(date, activity, duration.toInt(), distance.toDoubleOrNull() ?: 0.0))
        }
    }
}

@Composable
private fun ActiveWorkout(j: Journal, session: Workout, save: Save, scroll: ScrollState,
                          onFinish: () -> Unit, show: (String) -> Unit) {
    val p = j.settings
    val plan = session.routine
    var move by rememberSaveable(session.id) { mutableStateOf(plan.moves.first()) }
    LaunchedEffect(move) { scroll.scrollTo(0) }
    var finish by rememberSaveable { mutableStateOf(false) }
    var add by rememberSaveable { mutableStateOf(false) }
    val sets = session.lifts.filter { it.move == move }
    val previous = j.lastLift(move, session.date)
    val last = sets.lastOrNull() ?: previous
    var weight by rememberSaveable(move, p.unit) { mutableStateOf(last?.let { p.display(it.kg).fmt(2) } ?: "0") }
    var reps by rememberSaveable(move) { mutableStateOf(plan.reps.toString()) }
    fun edit(change: (Workout) -> Workout) = save { state ->
        if (state.active?.id == session.id) state.copy(active = change(state.active)) else state
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label("${session.date}   /   ${session.lifts.size} sets", Lime)
            Title(plan.name, 34)
        }
        Remove("workout") { save { it.copy(active = null) } }
    }
    RestTimer(session) { seconds -> edit { it.copy(restUntil = System.currentTimeMillis() + seconds * 1000L) } }
    Tile {
        Label("Exercise ${plan.moves.indexOf(move) + 1} of ${plan.moves.size}")
        LineRow(move, "Watch form  •  ${exercises.getValue(move).muscle}", Icons.Rounded.PlayCircle) { show(move) }
        HorizontalDivider(color = Line)
        Detail("Target  ${plan.sets} × ${plan.reps} reps", White)
        previous?.let { Detail("Last session  ${p.display(it.kg).fmt(2)} ${p.unit} × ${it.reps} reps", Aqua) }
        sets.forEachIndexed { index, lift ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Lime)
                Spacer(Modifier.width(8.dp))
                Text("${index + 1}     ${p.display(lift.kg).fmt(2)} ${p.unit} × ${lift.reps} reps", Modifier.weight(1f))
                IconButton(onClick = { edit { it.copy(lifts = it.lifts - lift) } }) {
                    Icon(Icons.Rounded.Close, "Undo set ${index + 1}", tint = Muted)
                }
            }
        }
        Row(horizontalArrangement = Gap) {
            Field("Load (${p.unit})", weight, Modifier.weight(1f), true) { weight = it }
            Field("Reps", reps, Modifier.weight(1f), true) { reps = it }
        }
        Detail("Use 0 for bodyweight.")
        val load = weight.toDoubleOrNull()
        Action("Log set ${sets.size + 1}", load != null && load <= 3000 && reps.toIntOrNull() in 1..999,
            Icons.Rounded.Check) {
            val lift = Lift(move, p.kg(weight.toDouble()), reps.toInt())
            edit { it.copy(lifts = it.lifts + lift, restUntil = System.currentTimeMillis() + p.rest * 1000L) }
        }
        plan.moves.getOrNull(plan.moves.indexOf(move) + 1)?.let { next ->
            TextButton(onClick = { move = next }) { Text("Next  →  $next") }
        }
    }
    Action("Finish workout", session.lifts.isNotEmpty()) { finish = true }
    Title("Session")
    Tile {
        plan.moves.forEach { name ->
            val count = session.lifts.count { it.move == name }
            LineRow(name, "$count / ${plan.sets} sets",
                if (count >= plan.sets) Icons.Rounded.CheckCircle else Icons.Rounded.FitnessCenter,
                if (name == move || count >= plan.sets) Lime else Muted) { move = name }
        }
        OutlinedButton(onClick = { add = true }) { Text("Add exercise") }
    }
    if (add) Sheet("Choose exercise", { add = false }) {
        ExerciseList("Add to workout", plan.moves, "Go to exercise") { name ->
            if (name !in plan.moves) edit { it.copy(routine = plan.copy(moves = plan.moves + name)) }
            move = name
            add = false
        }
    }
    if (finish) Sheet("How did it feel?", { finish = false }) {
        var rating by rememberSaveable { mutableStateOf("") }
        var notes by rememberSaveable { mutableStateOf("") }
        val ratings = listOf("Too hard", "Just right", "Too easy")
        Detail("${session.lifts.size} sets   •   ${p.display(session.volume).fmt()} ${p.unit} volume")
        Choices(ratings, rating) { rating = it }
        Field("Session notes", notes, multi = true) { notes = it }
        Detail("The coach uses your rating and daily check-in to adjust the next suggested routine.")
        Action("Save workout", rating in ratings) {
            save { it.complete(session, ratings.indexOf(rating) - 1, notes, System.currentTimeMillis()) }
            finish = false
            onFinish()
        }
    }
}

@Composable
private fun RestTimer(session: Workout, adjust: (Int) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val remaining = ((session.restUntil - now + 999) / 1000).coerceAtLeast(0).toInt()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${((now - session.start)/60000).coerceAtLeast(0)} min", Modifier.weight(1f))
        if (remaining > 0) {
            Text("Rest  ${remaining}s", fontWeight = FontWeight.Bold, color = Aqua)
            TextButton(onClick = { adjust(remaining + 15) }) { Text("+15s") }
            TextButton(onClick = { adjust(0) }) { Text("Skip") }
        } else if (session.lifts.isNotEmpty()) Detail("Rest complete", Lime)
    }
}
