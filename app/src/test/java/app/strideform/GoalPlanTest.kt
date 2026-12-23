package app.strideform

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class GoalPlanTest {
    private val monday = LocalDate.parse("2026-12-14")
    private val today = monday.toString()
    private val options = PlanOptions("Muscle", "Gym", monday, 4, setOf(1, 3, 5), "None", null)

    @Test fun allTemplatesRespectEquipmentProgressionAndCalendar() {
        for (gear in equipmentOptions) {
            for (goal in listOf("Muscle", "Strength", "Endurance")) {
                for (days in 1..7) {
                    val config = options.copy(gear = gear, focus = goal, weekdays = (1..days).toSet())
                    val j = Journal().buildPlan(config, today, emptyMap())
                    assertEquals(4 * days, j.schedule.size)
                    assertEquals(days, j.settings.days)
                    j.schedule.forEach { (date, plan) ->
                        assertTrue(LocalDate.parse(date).dayOfWeek.value <= days)
                        assertTrue(plan.moves.all { move ->
                            val exercise = exercises.getValue(move)
                            when (gear) {
                                "Bodyweight" -> exercise.gear == "Bodyweight"
                                "Dumbbells" -> exercise.gear in listOf("Dumbbells", "Bodyweight")
                                "Machines" -> exercise.gear in listOf("Machine", "Cable")
                                else -> true
                            }
                        })
                    }
                    val starting = j.settings.targetReps()
                    assertEquals(starting, j.schedule.getValue(today).reps)
                    assertEquals(starting + 2, j.schedule.getValue(monday.plusDays(14).toString()).reps)
                    assertEquals(2, j.schedule.getValue(monday.plusDays(21).toString()).sets)
                }
            }
        }
    }

    @Test fun rebuildingAndEndingPlansPreservesIndependentSchedulesAndCompletedMeals() {
        val custom = mapOf(today to programs[3])
        val first = Journal(schedule = custom).buildPlan(options, today, emptyMap())
        assertEquals(programs[3], first.schedule[today])
        val snack = Meal(today, "Snack", "Yogurt", 100.0, 10.0, 10.0, 2.0, true, planId = first.goal!!.id)
        val eaten = snack.copy(planned = false, id = id())
        val manual = snack.copy(planId = null, id = id())
        val second = first.copy(meals = listOf(snack, eaten, manual))
            .buildPlan(options.copy(weeks = 1), today, emptyMap())
        assertEquals(3, second.schedule.size)
        assertEquals(listOf(eaten, manual), second.meals)
        assertEquals(custom, second.removeGoal(today).schedule)
        assertEquals(second, readBackup(second.archive().inputStream()).journal)
    }
}
