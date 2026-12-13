package app.strideform

import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.roundToInt

@Serializable
data class Goal(val focus: String, val start: String, val end: String, val id: String = id())

internal val equipmentOptions = listOf("Gym", "Dumbbells", "Bodyweight", "Machines")

internal val machineRoutines = listOf(
    Routine("Machine A", listOf("Leg press", "Chest press", "Lat pulldown", "Seated leg curl")),
    Routine("Machine B", listOf("Leg extension", "Seated cable row", "Machine shoulder press", "Seated leg curl"))
)

private fun Settings.templates(): List<Routine> {
    if (days <= 3) return when (gear) {
        "Bodyweight" -> programs.takeLast(2)
        "Dumbbells" -> programs.slice(4..5)
        "Machines" -> machineRoutines
        else -> listOf(programs[0], programs[1], machineRoutines[0])
    }
    val (upper, lower) = when (gear) {
        "Bodyweight" -> listOf("Push-up", "Superman", "Close-grip push-up", "Crunch") to
            listOf("Squat", "Reverse lunge", "Glute bridge", "Calf raise")
        "Dumbbells" -> listOf("Floor press", "Dumbbell row", "Shoulder press", "Hammer curl") to
            listOf("Goblet squat", "Weighted lunge", "Dumbbell RDL", "Dumbbell calf raise")
        "Machines" -> listOf("Chest press", "Lat pulldown", "Machine shoulder press", "Seated cable row") to
            listOf("Leg press", "Seated leg curl", "Leg extension")
        else -> return programs.slice(2..3)
    }
    return listOf(Routine("Upper body", upper), Routine("Lower body", lower))
}

internal data class PlanOptions(
    val focus: String, val gear: String, val start: LocalDate, val weeks: Int,
    val weekdays: Set<Int>, val menu: String, val calories: Int?
)

fun Journal.removeGoal(today: String): Journal {
    val current = goal ?: return this
    return copy(goal = null,
        schedule = schedule.filterNot { (date, routine) -> date >= today && routine.planId == current.id },
        meals = meals.filterNot { it.date >= today && it.planned && it.planId == current.id })
}

internal fun Journal.buildPlan(options: PlanOptions, today: String, catalog: Map<String, Food>): Journal {
    val days = options.weeks * 7
    require(options.start >= LocalDate.parse(today) && options.weeks in listOf(1, 2, 4))
    require(options.weekdays.isNotEmpty() && options.weekdays.all { it in 1..7 })
    val goal = Goal(options.focus, options.start.toString(), options.start.plusDays(days - 1L).toString())
    val prefs = settings.copy(focus = options.focus, gear = options.gear, days = options.weekdays.size,
        kcal = if (options.menu == "None") settings.kcal else options.calories)
    val previous = removeGoal(today)
    val schedule = previous.schedule.toMutableMap()
    val occupied = previous.history.map { it.date }.toSet() + listOfNotNull(active?.date)
    val savedMeals = previous.meals.groupBy { it.date }
    val meals = previous.meals.toMutableList()
    val templates = prefs.templates()
    var index = 0
    repeat(days) { offset ->
        val day = options.start.plusDays(offset.toLong())
        val date = day.toString()
        if (day.dayOfWeek.value in options.weekdays && date !in schedule && date !in occupied) {
            val base = templates[index++ % templates.size]
            val week = offset / 7
            val sets = when {
                week == 3 -> 2
                prefs.focus == "Strength" -> 4
                prefs.focus == "Endurance" -> 2
                else -> 3
            }
            val progression = if (week == 3) 0 else week
            schedule[date] = base.copy(sets = sets, reps = prefs.targetReps() + progression, planId = goal.id)
        }
        if (options.menu != "None") {
            meals += dailyMenu(options, catalog, date, offset, goal.id, savedMeals[date].orEmpty())
        }
    }
    return previous.copy(settings = prefs, schedule = schedule, meals = meals, goal = goal)
}

private data class Ingredient(val id: String, val name: String, val grams: Int)

// Each ID is an SR Legacy entry from the offline food catalog.
private fun dailyMenu(options: PlanOptions, foods: Map<String, Food>, date: String,
                      offset: Int, planId: String, saved: List<Meal>): List<Meal> {
    val remaining = options.calories?.minus(saved.sumOf { it.kcal })
    if (remaining != null && remaining <= 0.0) return emptyList()
    val alternate = offset % 2 == 1
    val vegetarian = options.menu == "Vegetarian"
    val highProtein = options.focus == "Muscle"
    val endurance = options.focus == "Endurance"
    val berries = Ingredient("171711", "Blueberries", 120)
    val banana = Ingredient("173944", "Banana", 120)
    val broccoli = Ingredient("169967", "Boiled broccoli", 150)
    val oil = Ingredient("171413", "Olive oil", 12)
    val grain = if (alternate) Ingredient("168917", "Cooked quinoa", if (endurance) 300 else 200)
        else Ingredient("168878", "Cooked rice", if (endurance) 300 else 200)
    val roast = if (vegetarian) Ingredient("172475", "Firm tofu", if (highProtein) 230 else 170)
        else Ingredient("171477", "Roast chicken", if (highProtein) 170 else 120)
    val main = if (vegetarian) Ingredient("172421", "Cooked lentils", if (highProtein) 290 else 220)
        else Ingredient("175168", "Baked salmon", if (highProtein) 180 else 140)
    val potato = if (alternate) Ingredient("170093", "Baked potato", 260)
        else Ingredient("168483", "Baked sweet potato", 250)
    val menu = mapOf(
        "Breakfast" to listOf(Ingredient("169705", "Oats", if (endurance) 100 else 70),
            Ingredient("170894", "Greek yogurt", if (highProtein) 250 else 180), if (alternate) banana else berries),
        "Lunch" to listOf(if (alternate) main else roast, grain, broccoli, oil),
        "Dinner" to listOf(if (alternate) roast else main, potato, broccoli, oil),
        "Snack" to listOf(if (alternate) berries else banana, Ingredient("170567", "Almonds", 30),
            Ingredient("172182", "Cottage cheese", if (highProtein) 180 else 100))
    ).filterKeys { slot -> saved.none { it.slot == slot } }
    if (menu.isEmpty()) return emptyList()
    val kcal = menu.values.flatten().sumOf { foods.getValue(it.id).per100g[0]!! * it.grams / 100 }
    val scale = remaining?.div(kcal) ?: 1.0
    return menu.map { (slot, items) ->
        val portions = items.map { ingredient ->
            val grams = (ingredient.grams * scale).roundToInt().coerceAtLeast(1)
            val portion = foods.getValue(ingredient.id).portion(date, slot, grams.toDouble(), true)
            portion.copy(name = "${ingredient.name} $grams g")
        }
        Meal(date, slot, portions.joinToString(" · ") { it.name }, portions.sumOf { it.kcal },
            portions.sumOf { it.protein }, portions.sumOf { it.carbs }, portions.sumOf { it.fat }, true,
            source = "USDA FDC · " + items.joinToString { it.id }, planId = planId)
    }
}
