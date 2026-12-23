package app.strideform

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class JournalUiTest {
    @get:Rule val ui = createComposeRule()
    private val state = mutableStateOf(Journal())
    private val date = LocalDate.now().toString()

    @Before fun render() {
        ui.setContent {
            MaterialTheme(colorScheme = scheme) {
                App(state.value) { change -> state.value = change(state.value) }
            }
        }
    }

    @Test fun setSurvivesTabSwitchAndRatingChangesNextPlan() {
        ui.onNodeWithText("Start workout").performClick()
        ui.onNodeWithText("Log set 1").performScrollTo().performClick()
        ui.onNodeWithText("Today").performClick()
        ui.onNodeWithText("Resume workout").performClick()
        ui.onNodeWithText("Log set 2").assertExists()
        ui.onNodeWithText("Finish workout").performScrollTo().performClick()
        ui.onNodeWithText("Too hard").performClick()
        ui.onNodeWithText("Save workout").performClick()
        ui.onNodeWithText("PERSONAL RECORDS").assertExists()
        ui.runOnIdle {
            assertNull(state.value.active)
            assertEquals(1, state.value.history.single().lifts.size)
            assertEquals(2, state.value.advise(date).plan.sets)
        }
    }

    @Test fun todaysPlanCanBeClearedAfterAnotherSession() {
        val other = Workout(date, programs[2], lifts = listOf(Lift("Bench press", 40.0, 8)))
        val tomorrow = LocalDate.parse(date).plusDays(1).toString()
        ui.runOnIdle {
            state.value = Journal(history = listOf(other),
                schedule = mapOf(date to programs[3], tomorrow to programs[0]))
        }
        ui.onNodeWithText("LOWER BODY").assertExists()
        ui.onNodeWithText("Start workout").assertExists()
        ui.onNodeWithText("Clear scheduled workout").performScrollTo().performClick()
        ui.onNodeWithText("Training logged").assertExists()
        ui.runOnIdle {
            assertEquals(mapOf(tomorrow to programs[0]), state.value.schedule)
            assertEquals(listOf(other), state.value.history)
            assertNull(state.value.active)
        }
    }

    @Test fun creatingLocalProfilePreservesJournal() {
        ui.onNodeWithContentDescription("Profile and backup").performClick()
        ui.onNodeWithText("Display name").performTextInput("Sam")
        ui.onNodeWithText("Create local profile").performClick()
        ui.runOnIdle {
            assertEquals("Sam", state.value.profile)
            assertNull(state.value.drive)
        }
    }

    @Test fun buildAMusclePlanWithScaledVegetarianMeals() {
        ui.onNodeWithText("Train").performClick()
        ui.onNodeWithText("Build a goal plan").performScrollTo().performClick()
        ui.onNodeWithText("Vegetarian").performScrollTo().performClick()
        ui.onNodeWithText("Daily calories (optional)").performScrollTo().performTextInput("2300")
        ui.onNodeWithText("Add plan to calendar").performScrollTo().performClick()
        ui.runOnIdle {
            val j = state.value
            assertEquals("Muscle", j.goal?.focus)
            assertEquals(12, j.schedule.size)
            assertEquals(112, j.meals.size)
            assertTrue(j.eaten(date).isEmpty())
            assertTrue(j.meals.none { "chicken" in it.name || "salmon" in it.name })
            assertEquals(2300.0, j.meals.filter { it.date == date }.sumOf { it.kcal }, 15.0)
        }
    }

    @Test fun planScalesOnlyUnfilledSlotsToRemainingCalories() {
        val tomorrow = LocalDate.parse(date).plusDays(1).toString()
        val breakfast = Meal(date, "Breakfast", "Omelet", 850.0, 40.0, 30.0, 50.0, false)
        val fruit = breakfast.copy(name = "Fruit", kcal = 150.0, planned = true, id = id())
        val full = breakfast.copy(date = tomorrow, kcal = 2100.0, planned = true, id = id())
        ui.runOnIdle { state.value = Journal(meals = listOf(breakfast, fruit, full)) }
        ui.onNodeWithText("Train").performClick()
        ui.onNodeWithText("Build a goal plan").performScrollTo().performClick()
        ui.onNodeWithText("Daily calories (optional)").performScrollTo().performTextInput("2000")
        ui.onNodeWithText("Add plan to calendar").performScrollTo().performClick()
        ui.runOnIdle {
            val today = state.value.meals.filter { it.date == date }
            assertEquals(listOf(breakfast, fruit), today.filter { it.slot == "Breakfast" })
            assertEquals(2000.0, today.sumOf { it.kcal }, 15.0)
            assertEquals(listOf(full), state.value.meals.filter { it.date == tomorrow })
        }
    }

    @Test fun confirmingTheSameScheduledDayPreservesGoalMembership() {
        val goal = Goal("Muscle", date, date)
        val session = programs.first().copy(planId = goal.id)
        ui.runOnIdle { state.value = Journal(goal = goal, schedule = mapOf(date to session)) }
        ui.onNodeWithText("Train").performClick()
        ui.onNodeWithText("View exercises & form").performScrollTo().performClick()
        ui.onNodeWithText("Replace scheduled workout").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(session, state.value.schedule[date])
            assertTrue(state.value.removeGoal(date).schedule.isEmpty())
        }
    }

    @Test fun previewMachineExerciseWhileCreatingRoutine() {
        ui.onNodeWithText("Train").performClick()
        ui.onNodeWithText("Create routine").performScrollTo().performClick()
        ui.onNodeWithText("Routine name").performTextInput("Quad day")
        ui.onNodeWithText("Machines").performScrollTo().performClick()
        ui.onNodeWithText("Leg extension").performScrollTo().performClick()
        ui.onNodeWithText("Quadriceps").assertExists()
        ui.onNodeWithText("Press your lower shins into the pad.").assertExists()
        ui.onNodeWithContentDescription("Rotate 90 degrees").performClick()
        ui.onNodeWithContentDescription("Zoom to muscles").performClick()
        ui.onNodeWithContentDescription("Show full body").performClick()
        ui.onNodeWithText("End").performScrollTo().performClick()
        ui.onNodeWithText("Add to routine").performScrollTo().performClick()
        ui.onNodeWithText("Save routine  ·  1 selected").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(listOf("Leg extension"), state.value.routines.single().moves) }
    }

    @Test fun plannedUsdaFoodOnlyCountsAfterEating() {
        ui.onNodeWithText("Food").performClick()
        ui.onNodeWithText("Plan a meal").performScrollTo().performClick()
        ui.waitUntil(10000) {
            ui.onAllNodesWithText("Bananas, raw").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Bananas, raw").performScrollTo().performClick()
        ui.onNodeWithText("Add to breakfast").performClick()
        ui.runOnIdle { assertTrue(state.value.eaten(date).isEmpty()) }
        ui.onNodeWithText("Mark eaten").performScrollTo().performClick()
        ui.runOnIdle {
            val eaten = state.value.eaten(date).single()
            assertEquals(89.0, eaten.kcal, 0.0)
            assertTrue(eaten.source.contains("173944"))
        }
    }

    @Test fun checkInIsAvailableWithoutGrantingHealthAccess() {
        ui.onNodeWithText("Life").performClick()
        ui.onNodeWithText("Check in").performClick()
        ui.onAllNodesWithText("4")[0].performClick()
        ui.onNodeWithText("Sleep (h)").performTextInput("5")
        ui.onNodeWithText("Save check-in").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(4, state.value.day(date).mood)
            assertEquals(5.0, state.value.day(date).hours)
            assertEquals(2, state.value.advise(date).plan.sets)
        }
    }
}
