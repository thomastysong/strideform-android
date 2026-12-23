package app.strideform

internal fun drawGear(
    move: Exercise, body: Posture,
    bar: (Point3, Point3, Float, Float) -> Unit
) {
    fun crossbar(center: Point3, width: Float, radius: Float, shade: Float = .58f) {
        bar(center - right * width, center + right * width, radius, shade)
    }
    fun weight(center: Point3, dumbbell: Boolean, axis: Point3 = right) {
        val offset = if (dumbbell) 94f else 581f
        val plate = if (dumbbell) 83f else 166f
        val halfHandle = axis * (offset + 79)
        bar(center - halfHandle, center + halfHandle, 16f, .84f)
        for (sign in listOf(1f, -1f)) {
            val side = axis * sign
            val start = center + side * offset
            bar(start, start + side * 53f, plate, .36f)
            bar(start + side * 53f, start + side * 60f, plate * .73f, .52f)
        }
    }
    val hands = body.hands
    val seat = body.pelvis - up * 133f
    val back = body.pelvis - body.forward * 143f
    when (move.gear) {
        "Barbell" -> weight(hands, false)
        "Dumbbells" -> when (move.pose) {
            "squat" -> {
                bar(hands, hands - up * 200f, 17f, .73f)
                for (y in listOf(0f, 191f)) {
                    val top = hands - up * y
                    bar(top, top - up * 40f, 94f, .49f)
                }
            }
            else -> body.sides.forEach { weight(it.grip, true, it.gripAxis) }
        }
        "Kettlebell" -> {
            val handle = if (move.pose == "row") body.sides.last().grip else hands
            crossbar(handle, 80f, 15f)
            for (sign in listOf(-1f, 1f)) {
                val edge = handle + right * (sign * 80)
                bar(edge, edge - up * 110f, 15f, .54f)
            }
            bar(handle - up * 87f, handle - up * 218f, 97f, .47f)
            if (move.pose == "row") crossbar(body.sides.first().grip - up * 82f, 140f, 52f)
        }
        "Pull-up bar" -> crossbar(hands, 505f, 18f)
        "Cable" -> {
            crossbar(hands, body.sides.last().grip.x + 50f, 16f)
            val pulley = when (move.pose) {
                "pulldown" -> Point3(0f, 1860f, 88f)
                "seatedRow" -> Point3(0f, 710f, 675f)
                "pushdown" -> Point3(0f, 1760f, 473f)
                else -> Point3(0f, 85f, 415f)
            }
            bar(hands, pulley, 6f, .72f)
            crossbar(pulley, 18f, 48f)
        }
        "Machine" -> {
            bar(back, back + body.spine * 561f, 74f, .32f)
            when (move.pose) {
                "legPress" -> {
                    val foot = body.sides.first()
                    val center = foot.ankle + right * 155f + right.cross(foot.sole) * 110f
                    for (i in -1..2) crossbar(center + foot.sole * (74f * i), 299f, 43f, .42f)
                }
                "extension", "legCurl" -> {
                    val foot = body.sides.first()
                    val offset = if (move.pose == "extension") 92f else -92f
                    val pad = foot.ankle.mix(foot.knee, .18f) + foot.sole * offset
                    crossbar(Point3(0f, pad.y, pad.z), 212f, 51f)
                    val outside = right * -104f
                    bar(foot.knee + outside, pad + outside, 21f, .6f)
                }
                else -> body.sides.forEach {
                    crossbar(it.grip, 80f, 18f)
                    val edge = it.grip + right * (if (it.grip.x > 0) 80f else -80f)
                    bar(edge, edge - up * 433f, 18f, .43f)
                }
            }
        }
    }
    if (move.pose == "bench" && move.name != "Floor press") {
        bar(seat - front * 800f, seat + front * 180f, 86f, .34f)
        for (z in listOf(-664f, 100f)) bar(seat + front * z, front * z, 34f, .45f)
    } else if (move.gear == "Machine" || move.pose == "seatedRow" || move.pose == "pulldown") {
        for (i in 0..2) crossbar(seat + front * (i * 108f), 182f, 60f, .36f)
        bar(seat, seat - up * seat.y, 48f, .48f)
    }
}
