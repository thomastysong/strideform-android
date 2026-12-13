package app.strideform

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class JournalTest {
    @Test fun hammerCurlTurnsHandsAndDumbbellsTogether() {
        val hammer = exercises.getValue("Hammer curl")
        val regular = exercises.getValue("Dumbbell curl")
        for (step in 0..20) {
            val t = step / 20f
            val body = hammer.posture(t)
            val handles = mutableListOf<Point3>()
            drawGear(hammer, body) { start, end, radius, _ ->
                if (radius == 16f) handles += (end - start).unit()
            }
            assertEquals(2, handles.size)
            for ((side, axis) in body.sides.zip(handles)) {
                assertEquals(0f, axis.x, .001f)
                assertEquals(1f, axis.dot(side.gripAxis), .001f)
                val forearm = (side.elbow - side.grip).unit()
                assertEquals(0f, axis.dot(forearm), .001f)
                assertTrue(axis.cross(forearm).x * side.grip.x < 0f)
            }
            assertTrue(regular.posture(t).sides.all { it.gripAxis == right })
        }
    }

    @Test fun floorPressStopsWithUpperArmsOnFloorAndForearmsVertical() {
        val press = exercises.getValue("Floor press")
        for (step in 0..20) {
            for (side in press.posture(step / 20f).sides) {
                assertTrue(side.elbow.y >= 43.9f)
                if (step == 20) {
                    assertEquals(44f, side.elbow.y, .1f)
                    assertEquals(side.elbow.x, side.grip.x, .1f)
                    assertEquals(side.elbow.z, side.grip.z, .1f)
                }
            }
        }
    }

    @Test fun pushUpSupportsStayPlantedThroughTheRep() {
        for (name in listOf("Push-up", "Close-grip push-up", "Knee push-up")) {
            val exercise = exercises.getValue(name)
            val start = exercise.posture(0f)
            for (step in 1..20) {
                val body = exercise.posture(step / 20f)
                for ((before, now) in start.sides.zip(body.sides)) {
                    assertEquals(name, 0f, (now.grip - before.grip).length(), .01f)
                    if (name == "Knee push-up") {
                        assertEquals(name, 0f, (now.knee - before.knee).length(), .01f)
                    } else {
                        assertEquals(name, before.sole, now.sole)
                        assertEquals(name, 0f, (now.ankle - before.ankle).length(), .01f)
                    }
                }
            }
        }
    }

    @Test fun eachExerciseHasTwoAnimatedPosesAndCues() {
        assertEquals(45, exercises.size)
        for (exercise in exercises.values) {
            val anatomy = exercise.anatomy()
            assertTrue(anatomy.colors.any { it == 2f })
            assertNotEquals(exercise.name, exercise.posture(0f), exercise.posture(1f))
            val camera = Camera(exercise)
            for (step in 0..20) {
                val body = exercise.posture(step / 20f)
                val markers = exercise.contacts(body)
                assertTrue(markers.isNotEmpty())
                assertTrue(markers.all { it.length().isFinite() })
                for (side in body.sides) {
                    assertEquals(exercise.name, 300f, (side.elbow - side.shoulder).length(), 1f)
                    assertEquals(exercise.name, 300f, (side.elbow - side.grip).length(), 22f)
                    assertEquals(exercise.name, 425f, (side.knee - side.hip).length(), 15f)
                    assertEquals(exercise.name, 385f, (side.knee - side.ankle).length(), 22f)
                }
                val scene = Scene(body, anatomy.yaw, false)
                assertTrue(camera.projection(scene, 1f).all { it.isFinite() })
            }
            assertTrue(exercise.cue.isNotBlank())
        }
    }

    private val date = "2026-06-09"
    private val yesterday = "2026-06-08"
    private val plan = programs.first()
    private val workout = Workout(yesterday, plan, start = 1000, lifts = listOf(Lift("Back squat", 45.0, 8)))

    @Test fun newJournalHasNoPersonalDefaults() {
        val journal = Journal()
        assertTrue(journal.days.isEmpty() && journal.cycles.isEmpty() && journal.history.isEmpty())
        assertNull(journal.settings.kcal)
        assertNull(journal.settings.protein)
        assertFalse(journal.settings.showCycles)
    }

    @Test fun finishingTwiceCommitsOnceAndCapturesOnlyCoachingInputs() {
        val journal = Journal(active = workout, schedule = mapOf(yesterday to plan),
            days = mapOf(yesterday to CheckIn(note = "private", importedSleep = 7.5, work = 8.0)))
        val done = journal.complete(workout, -1, "heavy", 121000)
        assertEquals(done, done.complete(workout, -1, "heavy", 121000))
        val session = done.history.single()
        assertEquals(360.0, session.volume, 0.0)
        assertEquals(2, session.minutes)
        assertEquals(CheckIn(sleep = 7.5, work = 8.0), session.context)
        assertNull(done.active)
        assertTrue(done.schedule.isEmpty())
        assertEquals(workout.lifts.last(), done.lastLift("Back squat", date))
    }

    @Test fun finishingAnotherRoutinePreservesThePlanForThatDay() {
        val schedule = mapOf(yesterday to programs[3], date to programs[0])
        val other = workout.copy(routine = programs[2], lifts = listOf(Lift("Bench press", 40.0, 8)))
        val done = Journal(active = other, schedule = schedule).complete(other, 0, "", 121000)
        assertEquals(schedule, done.schedule)
        assertEquals(other.routine, done.history.single().routine)
    }

    @Test fun addingAnExerciseStillCompletesTheScheduledRoutine() {
        val extended = workout.copy(routine = plan.copy(moves = plan.moves + "Calf raise"))
        val done = Journal(active = extended, schedule = mapOf(yesterday to plan))
            .complete(extended, 0, "", 121000)
        assertTrue(done.schedule.isEmpty())
    }

    @Test fun similarFeedbackOutweighsOppositeFeedbackOnDifferentDays() {
        val good = CheckIn(energy = 5, sleep = 9.0, soreness = 1)
        val low = CheckIn(energy = 1, sleep = 4.0, soreness = 5)
        val journal = Journal(days = mapOf(date to good), history = listOf(
            workout.copy(context = good, rating = 1), workout.copy(context = low, rating = -1)))
        assertEquals(11, journal.advise(date).plan.reps)
        val tired = journal.updateDay(date) { low }
        assertEquals(2, tired.advise(date).plan.sets)
        assertEquals(10, tired.advise(date).plan.reps)
        assertEquals(2, Journal(history = listOf(workout.copy(rating = -1))).advise(date).plan.sets)
    }

    @Test fun recommendationsRespectEquipmentAndExcludeFutureRatings() {
        val j = Journal(settings = Settings(gear = "Bodyweight", focus = "Strength"),
            history = listOf(workout.copy(date = "2026-06-10", rating = 1)))
        val advice = j.advise(date)
        assertEquals(0, advice.samples)
        assertEquals(6, advice.plan.reps)
        assertTrue(advice.plan.moves.all { exercises.getValue(it).gear == "Bodyweight" })
        assertTrue(programs.all { r -> r.moves.all { it in exercises } })
    }

    @Test fun plannedMealsDoNotCountUntilConsumed() {
        val food = Meal(date, "Lunch", "Soup", 160.0, 15.0, 16.0, 4.0, true)
        val journal = Journal(meals = listOf(food, food.copy(planned = false, date = yesterday)))
        assertTrue(journal.eaten(date).isEmpty())
        assertEquals(160.0, journal.eaten(yesterday).single().kcal, 0.0)
    }

    @Test fun trainingDaysDeduplicateLiftingAndCardio() {
        val d = LocalDate.parse(yesterday)
        val j = Journal(history = listOf(workout), cardio = listOf(Cardio(yesterday,"Run", 25, 4.0)))
        assertEquals(setOf(yesterday), j.trainingDays(d, d))
        assertTrue(j.trainingDays(d.plusDays(1), d.plusDays(7)).isEmpty())
    }

    @Test fun reimportReplacesTotalsAndPreservesManualInput() {
        val day = CheckIn(sleep = 6.0, water = 250, importedSleep = 7.0, steps = 150)
        val j = Journal(days = mapOf(date to day)).updateDay(date) { it.copy(importedSleep = 8.0, steps = 210) }
        assertEquals(6.0, j.day(date).hours)
        assertEquals(210L, j.day(date).steps)
        assertEquals(8.0, j.day(date).copy(sleep = null).hours)
        assertEquals(250, j.day(date).water)
    }

    @Test fun processRestartRetainsDraftAndCycleWithoutChangingRecommendations() = runBlocking {
        val j = Journal(active = workout, cycles = listOf(Cycle("Journal", yesterday, null, "test")))
        val bytes = ByteArrayOutputStream()
        JournalSerializer.writeTo(j, bytes)
        val restored = JournalSerializer.readFrom(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(j, restored)
        assertEquals(Journal().advise(date), restored.advise(date))
    }

    @Test fun weightUnitsPreserveStoredLoad() {
        val p = Settings(unit = "lb")
        assertEquals(100.0, p.kg(p.display(100.0)), 0.0001)
        assertEquals("220.5", p.display(100.0).fmt())
        assertEquals("1.25", p.display(p.kg(1.25)).fmt(2))
    }

    @Test fun sleepAndWorkCanCrossMidnight() {
        assertEquals("23:15 – 06:45 (+1 day)", timeWindow("23:15", 7.5))
        assertEquals("08:30 – 16:30", timeWindow("08:30", 8.0))
        assertNull(timeWindow(null, 3.0))
    }
}
