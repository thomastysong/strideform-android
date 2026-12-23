package app.strideform

// Region IDs are stored per vertex in athlete.mesh. Some groups contain several heads.
internal enum class Muscle(val label: String, vararg val regions: Int) {
    QUADS("Quadriceps", 1),
    HAMS("Hamstrings", 2),
    GLUTES("Gluteals", 3),
    CALVES("Gastrocnemius & soleus", 4),
    CHEST("Pectoralis major", 5),
    SHOULDERS("Front & side deltoids", 6, 7),
    FRONT_DELTS("Front deltoids", 7),
    REAR_DELTS("Rear deltoids", 8),
    BICEPS("Biceps brachii", 9),
    TRICEPS("Triceps brachii", 10),
    ABS("Abdominals", 11),
    UPPER_BACK("Trapezius & rhomboids", 12),
    SPINE("Spinal erectors", 13),
    LATS("Latissimus dorsi", 14),
    FLEXORS("Brachialis & brachioradialis", 15)
}

internal data class Anatomy(
    val target: Muscle,
    val helpers: List<Muscle>,
    val contact: String,
    val yaw: Float
) {
    val colors = FloatArray(18).apply {
        helpers.forEach { muscle -> muscle.regions.forEach { this[it] = 1f } }
        target.regions.forEach { this[it] = 2f }
    }
}

internal fun Exercise.anatomy(): Anatomy {
    val target = when (muscle) {
        "Quads" -> Muscle.QUADS
        "Hamstrings" -> Muscle.HAMS
        "Glutes" -> Muscle.GLUTES
        "Calves" -> Muscle.CALVES
        "Chest" -> Muscle.CHEST
        "Shoulders" -> if (pose == "raise") Muscle.FRONT_DELTS else Muscle.SHOULDERS
        "Biceps" -> if (name == "Hammer curl") Muscle.FLEXORS else Muscle.BICEPS
        "Triceps" -> Muscle.TRICEPS
        "Core" -> Muscle.ABS
        "Back" -> if (pose == "super") Muscle.SPINE else Muscle.LATS
        else -> error("Missing muscle mapping for $name")
    }
    val helpers = when (pose) {
        "squat", "lunge", "legPress" -> listOf(Muscle.GLUTES)
        "bridge" -> listOf(Muscle.HAMS, Muscle.ABS)
        "hinge" -> listOf(Muscle.GLUTES, Muscle.SPINE)
        "legCurl" -> listOf(Muscle.CALVES)
        "push", "kneePush", "bench", "chestPress" -> listOf(
            if (target == Muscle.CHEST) Muscle.TRICEPS else Muscle.CHEST, Muscle.FRONT_DELTS
        )
        "climber" -> listOf(Muscle.FRONT_DELTS, Muscle.QUADS)
        "super" -> listOf(Muscle.GLUTES, Muscle.HAMS)
        "row", "seatedRow" -> listOf(Muscle.UPPER_BACK, Muscle.REAR_DELTS, Muscle.BICEPS)
        "pullup", "pulldown" -> listOf(
            if (target == Muscle.BICEPS) Muscle.LATS else Muscle.BICEPS, Muscle.UPPER_BACK
        )
        "press", "machinePress" -> listOf(Muscle.TRICEPS)
        "raise" -> listOf(Muscle.CHEST)
        "curl" -> listOf(if (target == Muscle.BICEPS) Muscle.FLEXORS else Muscle.BICEPS)
        else -> emptyList()
    }
    val contact = when (pose) {
        "lunge" -> "Drive through the planted front foot."
        "calf" -> "Push through the balls of both feet."
        "squat", "hinge", "legPress" -> "Keep pressure across the heel and forefoot."
        "bridge" -> "Keep both heels planted as the hips rise."
        "push", "kneePush", "climber" -> "Spread pressure across both palms."
        "extension" -> "Press your lower shins into the pad."
        "legCurl" -> "Draw the pad back just above your heels."
        "super" -> "Keep the pelvis supported on the floor."
        "crunch" -> "Keep the lower back in contact with the floor."
        "bench", "press", "machinePress", "chestPress" -> "Keep the load over the heels of your hands."
        "row", "seatedRow", "pullup", "pulldown" -> "Grip firmly and pull through the elbows."
        else -> "Keep an even grip with straight wrists."
    }
    val yaw = when (pose) {
        "bridge", "crunch", "super", "push", "kneePush", "climber" -> 64f
        "bench" -> if (target == Muscle.TRICEPS) 114f else 39f
        "legPress", "extension" -> 54f
        "raise" -> 72f
        "curl" -> 63f
        "legCurl" -> 103f
        "row", "seatedRow", "pulldown", "hinge", "kick", "pushdown", "calf" -> 139f
        "pullup" -> if (name == "Chin-up") 33f else 152f
        "lunge" -> 58f
        else -> 33f
    }
    return Anatomy(target, helpers, contact, yaw)
}

internal fun Exercise.contacts(body: Posture): List<Point3> = when (pose) {
    "super" -> listOf(body.pelvis - up * 115f)
    "crunch" -> listOf(body.pelvis - up * 115f + body.spine * 116f)
    "lunge" -> listOf(body.sides.last().ankle - up * 66f + front * 45f)
    else -> body.sides.map { side ->
        val toe = side.sole
        val down = right.cross(toe)
        when (pose) {
            "squat", "hinge", "legPress" -> side.ankle + down * 72f + toe * 51f
            "bridge" -> side.ankle + down * 73f
            "calf" -> side.ankle + down * 72f + toe * 114f
            "extension", "legCurl" -> side.ankle.mix(side.knee, .18f) +
                toe * (if (pose == "extension") 51f else -51f)
            else -> side.grip
        }
    }
}
