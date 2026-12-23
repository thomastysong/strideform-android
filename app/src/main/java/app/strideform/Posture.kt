package app.strideform

import kotlin.math.*

// Millimetres, Y up, Z forward. The mesh binds with arms and legs pointing down.
internal data class Point3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(v: Point3) = Point3(x + v.x, y + v.y, z + v.z)
    operator fun minus(v: Point3) = Point3(x - v.x, y - v.y, z - v.z)
    operator fun times(t: Float) = Point3(x * t, y * t, z * t)
    fun dot(v: Point3) = x * v.x + y * v.y + z * v.z
    fun cross(v: Point3) = Point3(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x)
    fun length() = sqrt(dot(this))
    fun unit() = this * (1f / length().coerceAtLeast(.001f))
    fun mix(v: Point3, t: Float) = this + (v - this) * t
}

internal val right = Point3(1f, 0f, 0f)
internal val up = Point3(0f, 1f, 0f)
internal val front = Point3(0f, 0f, 1f)
internal fun tilt(degrees: Float): Point3 {
    val a = degrees * (PI.toFloat() / 180)
    return up * cos(a) + front * sin(a)
}

internal data class Limb(
    val shoulder: Point3, val elbow: Point3, val grip: Point3,
    val hip: Point3, val knee: Point3, val ankle: Point3, val sole: Point3,
    val gripAxis: Point3
)
internal data class Posture(val pelvis: Point3, val spine: Point3, val sides: List<Limb>) {
    val chest = pelvis + spine * 500f
    val forward = right.cross(spine)
    val hands = (sides.first().grip + sides.last().grip) * .5f
}

// Solve a two-link chain with a preferred bend direction and a fixed contact point.
private fun joint(delta: Point3, bend: Point3, upper: Float, lower: Float): Point3 {
    val axis = delta.unit()
    val distance = delta.length().coerceIn(abs(upper - lower) + 1, upper + lower)
    val along = (upper * upper - lower * lower + distance * distance) / (2 * distance)
    val normal = (bend - axis * bend.dot(axis)).unit()
    return axis * along + normal * sqrt(max(0f, upper * upper - along * along))
}

internal fun Exercise.posture(t: Float): Posture {
    val floorPress = name == "Floor press"
    val hammer = name == "Hammer curl"
    val close = name.startsWith("Close-grip")
    val plank = pose in listOf("push", "kneePush", "climber")
    val lying = pose == "crunch" || pose == "bridge" || floorPress
    val seated = pose in listOf("extension", "legCurl", "chestPress", "machinePress", "pulldown", "seatedRow")
    val step = (t * 3).coerceAtMost(1f)
    val drop = ((t - .33f) * 1.5f).coerceIn(0f, 1f)
    // Pivot the straight chain around the fixed support. Heights include the
    // mesh below the knee joint or below the ankle with the toes tucked.
    val onKnees = pose == "kneePush"
    val supportHeight = if (onKnees) 55f else 193f
    val supportToHip = if (onKnees) 425f else 810f
    val supportToShoulder = supportToHip + 500f
    val initialRise = 647f - supportHeight
    val supportZ = 525f - sqrt(supportToShoulder * supportToShoulder - initialRise * initialRise)
    val overhead = if (pose == "pulldown") 1 - t else t
    val angle = when (pose) {
        "squat" -> 31f * t
        "lunge" -> 9f * drop
        "hinge" -> 68f * t
        "row", "kick" -> 62f
        "bench" -> -90f
        "crunch" -> -90f + 23f * t
        "bridge" -> -90f - 24f * t
        "super" -> 90f - 11f * t
        "legPress" -> -40f
        "pullup" -> -10f * t
        else -> 0f
    }
    val spine = if (plank) {
        val dropAtShoulder = if (pose == "climber") 0f else 417f * t
        val vertical = (initialRise - dropAtShoulder) / supportToShoulder
        Point3(0f, vertical, sqrt(1f - vertical * vertical))
    } else tilt(angle)
    val forward = right.cross(spine)
    val pelvis = when {
        plank -> Point3(0f, supportHeight, supportZ) + spine * supportToHip
        pose == "squat" -> Point3(0f, 882 - 410 * t, -235 * t)
        pose == "lunge" -> Point3(0f, 882 - 105 * step - 270 * drop, -266 * step)
        pose == "hinge" -> Point3(0f, 885 - 130 * t, -272 * t)
        pose == "row" || pose == "kick" -> Point3(0f, 745f, -255f)
        pose == "calf" -> Point3(0f, 884 + 61 * t, 35 * t)
        pose == "pullup" -> Point3(0f, 940 + 523 * t, 0f)
        pose == "bridge" -> Point3(0f, 131 - spine.y * 500, -75f * t)
        pose == "super" -> Point3(0f, 158f, -145f)
        lying -> Point3(0f, 132f, 0f)
        pose == "bench" -> Point3(0f, 520f, 0f)
        pose == "legPress" -> Point3(0f, 295f, -145f)
        seated -> Point3(0f, 514f, if (pose == "seatedRow") -285f else -145f)
        else -> up * 884f
    }
    val sides = listOf(-1f, 1f).map { sign ->
        val out = right * sign
        val hip = pelvis + out * 85f
        val shoulder = pelvis + spine * 500f + out * 190f
        val rear = pose == "lunge" && sign < 0
        val moving = pose == "climber" && sign > 0
        val extend = if (pose == "legCurl") 1 - t else t
        var sole = front
        var knee: Point3? = null
        val ankle = when {
            onKnees -> {
                knee = hip - spine * 425f
                sole = tilt(170f)
                knee + tilt(-66f) * 385f
            }
            moving -> {
                val start = atan2(-spine.z, -spine.y) * (180f / PI.toFloat())
                knee = hip + tilt(start - t * (start + 226f)) * 425f + out * (92 * t)
                sole = tilt(155f + 4f * t)
                knee + tilt(start - t * (start + 71f)) * 385f
            }
            plank -> {
                sole = tilt(155f)
                knee = hip - spine * 425f
                hip - spine * 810f
            }
            pose == "super" -> {
                sole = tilt(-98f)
                hip + tilt(-90f + t * 10f) * 810f
            }
            pose == "extension" || pose == "legCurl" -> {
                knee = hip + front * 425f
                sole = tilt(90f - 87 * extend)
                knee + tilt(180f - 87 * extend) * 385f
            }
            pose == "legPress" -> {
                sole = tilt(-42f)
                hip + tilt(48f) * (795 - 310 * t) + out * 70f
            }
            pose == "seatedRow" -> hip + Point3(0f, -123f, 775f)
            seated || (pose == "bench" && !floorPress) -> hip + Point3(0f, 80 - hip.y, 452f) + out * 70f
            lying -> Point3(sign * 135, 80f, if (pose == "bridge") 513f else 657f)
            rear -> {
                sole = tilt(90f + 58 * step)
                Point3(-115f, 80 + 88 * step, -646 * step)
            }
            pose == "calf" -> {
                sole = tilt(90 + 30 * t)
                hip - up * 804f + out * 35f
            }
            pose == "pullup" -> hip - up * 802f - front * 60f
            else -> Point3(sign * (if (pose == "squat") 180f else 123f), 80f, 0f)
        }
        val bend = if (pose == "legPress") tilt(-42f) else if (seated) tilt(47f) else
            if (lying || pose == "bench") up else front + out * (if (pose == "squat") .28f else 0f)
        val leg = knee ?: (hip + joint(ankle - hip, bend, 425f, 385f))

        var pole = forward * -1f + out * .25f
        val resting = up * -594f + out * 57f + front * 46f
        val arm = when {
            plank -> {
                pole = spine * -1f + out * (if (close) .12f else .65f)
                Point3(sign * (if (close) 153f else 245f), 52f, 525f) - shoulder
            }
            pose == "bench" || pose == "chestPress" -> {
                pole = spine * -1f + out * (if (close) .18f else 1.6f)
                val width = if (close) 0f else 143f
                val low = if (floorPress) {
                    // The mesh extends 44 mm below the elbow. Stack the hand
                    // over that joint when the back of the arm meets the floor.
                    val descent = shoulder.y - 44f
                    val spread = sqrt(300f * 300f - descent * descent)
                    pole.unit() * spread + up * (300f - descent)
                } else {
                    out * width + forward * 210f - spine * (if (close) 234f else 150f)
                }
                val high = forward * 591f + out * (if (gear == "Dumbbells") 12f else width)
                low.mix(high, if (pose == "bench") 1 - t else t)
            }
            pose == "pullup" -> {
                pole = out * .75f - front - up
                Point3(sign * (if (name == "Chin-up") 195f else 305f), 2020f, 151f) - shoulder
            }
            pose == "press" || pose == "machinePress" || pose == "pulldown" -> {
                pole = out * .9f - up - front * .2f
                val width = if (pose == "pulldown") 155f else 92f
                out * width + up * (46 + 541 * overhead) + front * (218 - 174 * overhead)
            }
            pose == "curl" || pose == "pushdown" -> {
                val flex = if (pose == "curl") 13 + 125 * t else 92 - 78 * t
                // Leave room for the hammer curl plates beside the thighs.
                val upperArm = if (hammer) out * 72f - up * sqrt(300f * 300f - 72f * 72f)
                    else up * -300f + out * 28f
                pole = if (hammer) upperArm else up * -1f
                upperArm + tilt(180f - flex) * 300f
            }
            pose == "raise" -> tilt(169f - 79 * t) * 594f + out * 34f
            pose == "kick" -> spine * -300f + tilt(-174f + 56 * t) * 300f + out * 44f
            pose == "row" && gear == "Kettlebell" && sign < 0 -> up * -590f
            pose == "row" -> {
                pole = spine * -1f + up
                Point3(0f, -593f, 0f).mix(Point3(0f, -241f, -192f), t) + out * 47f
            }
            pose == "seatedRow" -> Point3(-sign * 71f, -138 - 56 * t, 573 - 362 * t)
            pose == "super" -> spine * 595f + out * 73f
            pose == "bridge" -> {
                pole = out
                Point3(sign * 261, 52f, 71f) - shoulder
            }
            pose == "crunch" || (pose == "hinge" && gear == "Bodyweight") -> {
                pole = spine * -1f + out
                forward * 188f - out * 215f - spine * 111f
            }
            pose == "hinge" -> {
                val narrow = gear == "Kettlebell"
                val z = 161 - 111 * t - shoulder.z
                Point3(if (narrow) -124 * sign else 46 * sign, -sqrt(339000 - z * z), z)
            }
            (pose == "lunge" || pose == "squat") && gear == "Barbell" -> {
                pole = spine * -1f - forward
                out * 212f - forward * 118f + spine * 36f
            }
            pose == "squat" && gear == "Bodyweight" -> front * 595f
            pose == "squat" -> {
                pole = spine * -1f
                forward * 260f - out * 121f - spine * 24f
            }
            seated || pose == "legPress" -> spine * -474f + out * 45f + forward * 158f
            else -> resting
        }
        val elbow = shoulder + joint(arm, pole, 300f, 300f)
        val grip = shoulder + arm
        // Turn both palms inward and keep the handles perpendicular to the forearms.
        val gripAxis = if (hammer) out.cross(elbow - grip).unit() else right
        Limb(shoulder, elbow, grip, hip, leg, ankle, sole, gripAxis)
    }
    return Posture(pelvis, spine, sides)
}
