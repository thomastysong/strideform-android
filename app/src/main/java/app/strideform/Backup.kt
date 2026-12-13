package app.strideform

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime

@Serializable
data class DriveFile(val id: String, val version: String)

@Serializable
data class DriveLink(
    val subject: String,
    val email: String,
    val file: DriveFile? = null,
    val backedUp: Long = 0,
    val pending: Boolean = true,
    val problem: String? = null
)

@Serializable
data class Backup(val format: String, val created: Long, val journal: Journal)

private const val FORMAT = "strideform/1"
private const val MAX_BYTES = 16 * 1024 * 1024

fun Journal.archive(): ByteArray {
    val backup = Backup(FORMAT, System.currentTimeMillis(), copy(drive = null))
    return Json.encodeToString(Backup.serializer(), backup).encodeToByteArray().also {
        require(it.size <= MAX_BYTES)
    }
}

fun readBackup(input: InputStream): Backup {
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(bytes.size() + count <= MAX_BYTES)
        bytes.write(buffer, 0, count)
    }
    val backup = Json.decodeFromString<Backup>(bytes.toByteArray().decodeToString(throwOnInvalidSequence = true))
    require(backup.format == FORMAT && backup.created > 0)
    val j = backup.journal
    require(j.drive == null && j.settings.days in 1..7 && j.settings.rest > 0)
    require((j.settings.kcal ?: 1) > 0 && (j.settings.protein ?: 1) > 0)
    val workouts = j.history + listOfNotNull(j.active)
    val dates = j.days.keys + j.schedule.keys + j.meals.map { it.date } +
        j.cardio.map { it.date } + workouts.map { it.date } +
        j.cycles.flatMap { listOfNotNull(it.start, it.end) }
    dates.forEach { LocalDate.parse(it) }
    j.goal?.let { require(LocalDate.parse(it.start) <= LocalDate.parse(it.end) && it.id.isNotBlank()) }
    j.days.values.forEach { day ->
        day.sleepStart?.let { LocalTime.parse(it) }
        day.workStart?.let { LocalTime.parse(it) }
        require(listOfNotNull(day.energy, day.mood, day.soreness).all { it in 1..5 })
    }
    for (routine in j.routines + j.schedule.values + workouts.map { it.routine }) {
        require(routine.sets in 1..20 && routine.reps in 1..999)
        require(routine.moves.isNotEmpty() && routine.moves.all { it in exercises })
    }
    require(workouts.all { w -> w.rating in -1..1 && w.lifts.all { it.move in w.routine.moves } })
    require(workouts.distinctBy { it.id }.size == workouts.size)
    require(j.meals.all { it.slot in listOf("Breakfast", "Lunch", "Dinner", "Snack") })
    return backup
}

fun Journal.edited(change: (Journal) -> Journal): Journal {
    val next = change(this)
    return if (next == this || drive == null || next.drive != drive) next
        else next.copy(drive = drive.copy(pending = true))
}
