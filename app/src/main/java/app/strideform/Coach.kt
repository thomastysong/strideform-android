package app.strideform

import java.time.LocalDate
import kotlin.math.pow

data class Exercise(val name: String, val muscle: String, val gear: String, val pose: String, val cue: String)

private const val BW = "Bodyweight"
private const val DB = "Dumbbells"
private const val BB = "Barbell"

val exercises = listOf(
    Exercise("Squat", "Quads", BW, "squat", "Stand with feet about shoulder width. Bend hips and knees together, keeping your heels down. Press through your whole foot to stand."),
    Exercise("Push-up", "Chest", BW, "push", "Stack hands below shoulders. Brace from head to heel. Lower your chest with elbows angled back, then press the floor away."),
    Exercise("Reverse lunge", "Quads", BW, "lunge", "Step one foot back. Lower your back knee toward the floor with the front heel planted. Push through the front foot. Alternate sides."),
    Exercise("Glute bridge", "Glutes", BW, "bridge", "Lie on your back with feet flat and knees bent. Brace your abdomen. Squeeze your glutes to align knees, hips and shoulders. Lower slowly."),
    Exercise("Calf raise", "Calves", BW, "calf", "Use a stable support for balance. Rise onto the balls of both feet. Pause, then slowly lower heels without bouncing."),
    Exercise("Crunch", "Core", BW, "crunch", "Lie down with knees bent. Exhale and curl your ribs toward your hips, lifting your shoulder blades slightly. Relax your neck and lower slowly."),
    Exercise("Superman", "Back", BW, "super", "Lie face down, arms reaching forward. Gently lift arms and legs a few inches. Keep your gaze down and lower under control."),
    Exercise("Goblet squat", "Quads", DB, "squat", "Hold one dumbbell at chest height. Sit down between your hips with knees tracking over toes. Keep your chest up and stand tall."),
    Exercise("Dumbbell row", "Back", DB, "row", "Hinge back with soft knees and a braced trunk. Let the weights hang. Pull elbows toward your hips without twisting. Lower fully."),
    Exercise("Floor press", "Chest", DB, "bench", "Lie on the floor, knees bent. Hold dumbbells above your chest. Lower until upper arms gently meet the floor, then press up."),
    Exercise("Shoulder press", "Shoulders", DB, "press", "Start with dumbbells at shoulder level. Keep ribs down, wrists stacked over elbows. Press overhead without leaning back and return slowly."),
    Exercise("Hammer curl", "Biceps", DB, "curl", "Stand tall, palms facing in. Keep elbows by your sides. Bend elbows without swinging your torso, then lower slowly."),
    Exercise("Dumbbell RDL", "Hamstrings", DB, "hinge", "Keep a soft bend in your knees. Slide the weights close to your legs as you push your hips back. Stop at a hamstring stretch and stand tall."),
    Exercise("Weighted lunge", "Quads", DB, "lunge", "Hold weights at your sides. Take a controlled step back, lower both knees, then drive up through the front foot. Switch sides."),
    Exercise("Back squat", "Quads", BB, "squat", "Set rack safeties. Rest the bar on your upper back. Brace, bend knees and hips together, keeping the bar over midfoot. Drive up evenly."),
    Exercise("Bench press", "Chest", BB, "bench", "Use safeties or a spotter. Plant feet, draw shoulder blades back. Lower to mid chest with forearms vertical and press up smoothly."),
    Exercise("Barbell row", "Back", BB, "row", "Hinge at your hips and brace. Keep your spine steady. Pull the bar to your lower ribs, then extend your arms slowly."),
    Exercise("Romanian deadlift", "Hamstrings", BB, "hinge", "Start standing with the bar against your thighs. Hinge back, knees soft, bar close. Stop before your back rounds. Drive your hips forward."),
    Exercise("Overhead press", "Shoulders", BB, "press", "Brace glutes and abdomen. Press the bar from your upper chest, moving your chin slightly back to clear it. Finish over midfoot."),
    Exercise("Barbell curl", "Biceps", BB, "curl", "Keep wrists straight and elbows close to your torso. Curl toward your shoulders without leaning back. Lower with control.")
).associateBy { it.name }

val programs = listOf(
    Routine("Full body A", listOf("Back squat", "Bench press", "Barbell row", "Glute bridge", "Crunch")),
    Routine("Full body B", listOf("Romanian deadlift", "Overhead press", "Reverse lunge", "Dumbbell row", "Push-up")),
    Routine("Upper body", listOf("Bench press", "Dumbbell row", "Shoulder press", "Hammer curl")),
    Routine("Lower body", listOf("Back squat", "Romanian deadlift", "Weighted lunge", "Calf raise")),
    Routine("Dumbbell A", listOf("Goblet squat", "Floor press", "Dumbbell row", "Dumbbell RDL")),
    Routine("Dumbbell B", listOf("Weighted lunge", "Shoulder press", "Hammer curl", "Glute bridge")),
    Routine("Home circuit", listOf("Squat", "Push-up", "Glute bridge", "Superman", "Crunch")),
    Routine("No gear B", listOf("Reverse lunge", "Push-up", "Calf raise", "Superman"))
)

data class Advice(val plan: Routine, val reason: String, val samples: Int)

// Distance-weighted k nearest neighbors. A missing measurement adds no evidence either way.
private fun distance(day: CheckIn, previous: CheckIn): Double {
    fun difference(a: Number?, b: Number?, scale: Double) =
        if (a == null || b == null) 0.0 else ((a.toDouble() - b.toDouble()) / scale).pow(2)
    return difference(day.hours, previous.hours, 2.0) + difference(day.mood, previous.mood, 2.0) +
        difference(day.energy, previous.energy, 2.0) + difference(day.soreness, previous.soreness, 2.0) +
        difference(day.work, previous.work, 5.0)
}

fun Journal.advise(date: String): Advice {
    val day = day(date)
    val past = history.asReversed().filter { it.date <= date }.sortedByDescending { it.date }
    val pair = when (settings.gear) {
        BW -> programs.takeLast(2)
        DB -> programs.slice(4..5)
        else -> programs.take(2)
    }
    val cutoff = LocalDate.parse(date).minusDays(1).toString()
    val stressed = past.filter { it.date >= cutoff }.flatMap { it.lifts }.map { exercises[it.move]?.muscle }
    val base = pair.minBy { routine ->
        val overlap = routine.moves.sumOf { move -> stressed.count { exercises[move]?.muscle == it } }
        overlap + if (routine.name == past.firstOrNull()?.routine?.name) 1 else 0
    }
    val neighbors = past.take(60).map {
        val same = it.routine.name == base.name
        val weight = 1.0 / (1.0 + distance(day, it.context) + if (same) 0.0 else 1.0)
        weight to it.rating
    }.sortedByDescending { it.first }.take(5)
    // Ratings range from -1 (too hard) through 1 (too easy).
    val forecast = neighbors.sumOf { it.first * it.second } / (0.5 + neighbors.sumOf { it.first })
    val reps = when (settings.focus) {
        "Strength" -> 6
        "Endurance" -> 15
        else -> 10
    }
    val tired = (day.hours ?: 8.0) < 6 || (day.energy ?: 3) < 3 || (day.soreness ?: 1) >= 4
    val reduce = tired || forecast < -0.3
    val extra = !reduce && forecast > 0.3
    val plan = base.copy(sets = if (reduce) 2 else 3, reps = if (extra) reps + 1 else reps)
    val reason = when {
        tired -> "Your sleep, energy or soreness suggests a lighter day. Try two easy sets or take a rest day."
        reduce -> "Similar sessions felt tough. Try two sets per move and leave a few reps in reserve."
        extra -> "Similar sessions felt easy. Try one more rep per set with the same weight and steady form."
        neighbors.isEmpty() -> "Start with a comfortable effort. Rate your session afterward to personalize your next workout."
        else -> "Keep your usual effort. Compare each set with your last one and stop before your form slips."
    }
    return Advice(plan, reason, neighbors.size)
}
