package app.strideform

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.math.RoundingMode
import java.util.UUID
import kotlin.math.roundToInt

fun id() = UUID.randomUUID().toString()

@Serializable
data class Settings(
    val unit: String = "kg",
    val gear: String = "Gym",
    val focus: String = "Muscle",
    val days: Int = 3,
    val rest: Int = 90,
    val kcal: Int? = null,
    val protein: Int? = null,
    val showCycles: Boolean = false
) {
    fun display(kg: Double) = if (unit == "lb") kg * 2.20462262 else kg
    fun kg(value: Double) = if (unit == "lb") value / 2.20462262 else value
}

fun Double.fmt(places: Int = 1): String = toBigDecimal().setScale(places, RoundingMode.HALF_UP)
    .stripTrailingZeros().toPlainString()

@Serializable
data class CheckIn(
    val sleep: Double? = null,
    val energy: Int? = null,
    val mood: Int? = null,
    val soreness: Int? = null,
    val weight: Double? = null,
    val work: Double? = null,
    val drinks: Int = 0,
    val water: Int = 0,
    val steps: Long? = null,
    val note: String = "",
    val sleepStart: String? = null,
    val workStart: String? = null,
    val importedSleep: Double? = null
) {
    val hours get() = sleep ?: importedSleep
}

fun timeWindow(start: String?, duration: Double?): String? {
    if (start == null || duration == null) return null
    val from = java.time.LocalTime.parse(start)
    val minutes = (duration * 60).roundToInt().toLong()
    val end = from.plusMinutes(minutes)
    val overnight = if (minutes > 0 && end <= from) " (+1 day)" else ""
    return "$from – $end$overnight"
}

@Serializable
data class Cycle(
    val title: String, val start: String, val end: String?, val notes: String, val id: String = id()
)

@Serializable
data class Meal(
    val date: String,
    val slot: String,
    val name: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val planned: Boolean,
    val source: String = "Manual",
    val fiber: Double? = null,
    val sodium: Double? = null,
    val id: String = id(),
    val planId: String? = null
)

@Serializable
data class Routine(val name: String, val moves: List<String>, val sets: Int = 3, val reps: Int = 10,
                   val planId: String? = null)

@Serializable
data class Lift(val move: String, val kg: Double, val reps: Int, val id: String = id())

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Workout(
    val date: String,
    val routine: Routine,
    // Omitting a same-millisecond default would reset the timer when restored.
    @EncodeDefault val start: Long = System.currentTimeMillis(),
    val lifts: List<Lift> = emptyList(),
    val restUntil: Long = 0,
    val minutes: Int = 0,
    val rating: Int = 0,
    val notes: String = "",
    val context: CheckIn = CheckIn(),
    val id: String = id()
) {
    val volume get() = lifts.sumOf { it.kg * it.reps }
}

@Serializable
data class Cardio(val date: String, val type: String, val minutes: Int, val km: Double, val id: String = id())

@Serializable
data class Journal(
    val settings: Settings = Settings(),
    val days: Map<String, CheckIn> = emptyMap(),
    val meals: List<Meal> = emptyList(),
    val cycles: List<Cycle> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val schedule: Map<String, Routine> = emptyMap(),
    val active: Workout? = null,
    val history: List<Workout> = emptyList(),
    val cardio: List<Cardio> = emptyList(),
    val profile: String = "",
    val drive: DriveLink? = null,
    val goal: Goal? = null
) {
    fun day(date: String) = days[date] ?: CheckIn()
    fun updateDay(date: String, change: (CheckIn) -> CheckIn) =
        copy(days = days + (date to change(day(date))))

    fun complete(workout: Workout, rating: Int, notes: String, now: Long): Journal {
        val current = active?.takeIf { it.id == workout.id && it.lifts.isNotEmpty() } ?: return this
        val check = day(current.date)
        val summary = current.copy(
            minutes = ((now - current.start) / 60000).toInt().coerceAtLeast(1),
            rating = rating, notes = notes,
            context = CheckIn(sleep = check.hours, mood = check.mood, energy = check.energy,
                soreness = check.soreness, work = check.work)
        )
        val planned = schedule[current.date]
        // The logger can append extra exercises to a routine during a session.
        val completedPlan = planned != null &&
            current.routine.copy(moves = current.routine.moves.take(planned.moves.size)) == planned
        return copy(active = null, history = history + summary,
            schedule = if (completedPlan) schedule - current.date else schedule)
    }

    fun lastLift(move: String, date: String): Lift? = history.asReversed()
        .filter { it.date <= date }
        .sortedByDescending { it.date }
        .firstNotNullOfOrNull { workout -> workout.lifts.lastOrNull { it.move == move } }

    fun trainingDays(from: LocalDate, until: LocalDate): Set<String> =
        (history.map { it.date } + cardio.map { it.date })
            .filter { it >= from.toString() && it <= until.toString() }.toSet()

    fun eaten(date: String) = meals.filter { it.date == date && !it.planned }
}

typealias Save = ((Journal) -> Journal) -> Unit
