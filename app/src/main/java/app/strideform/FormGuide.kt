package app.strideform

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.min

// Side view in a 200 x 170 viewport. Head, shoulder, elbow, wrist, hip, knee, ankle.
private fun pose(vararg xy: Int) = xy.toList().chunked(2).map { Offset(it[0].toFloat(), it[1].toFloat()) }

internal fun frames(move: Exercise): Pair<List<Offset>, List<Offset>> {
    val standing = pose(100,39, 99,54, 99,74, 101,94, 99,94, 99,122, 99,150)
    val lying = pose(43,140, 58,142, 76,127, 93,115, 100,142, 120,117, 136,150)
    val bent = pose(129,90, 115,91, 114,112, 112,132, 77,101, 104,120, 99,150)
    val seated = pose(75,55, 75,70, 94,79, 114,76, 75,110, 106,110, 106,146)
    val straight = pose(75,55, 75,70, 94,79, 114,76, 75,110, 106,110, 142,110)
    return when (move.pose) {
        "squat" -> {
            val arm = when (move.gear) {
                "Barbell" -> pose(91,73, 96,54)
                "Dumbbells", "Kettlebell" -> pose(117,70, 114,51)
                else -> pose(119,54, 139,54)
            }
            val low = pose(113,65, 104,78, 0,0, 0,0, 82,113, 114,120, 99,150).toMutableList()
            val high = standing.toMutableList()
            for (i in 0..1) {
                high[i + 2] = arm[i]
                low[i + 2] = arm[i] + Offset(5f, 24f)
            }
            high to low
        }
        "lunge" -> if (move.gear == "Barbell") {
            pose(100,39, 99,54, 91,73, 96,54, 99,94, 99,122, 99,150) to
                pose(87,64, 86,79, 78,98, 83,79, 86,119, 118,119, 117,150)
        } else standing to pose(87,64, 86,79, 86,99, 86,119, 86,119, 118,119, 117,150)
        "kneePush" -> pose(160,98, 145,107, 145,128, 145,150, 109,130, 78,150, 46,135) to
            pose(168,132, 153,137, 132,133, 145,150, 112,144, 78,150, 46,135)
        "climber" -> pose(160,100, 145,107, 145,128, 145,150, 103,120, 70,131, 37,142) to
            pose(160,100, 145,107, 145,128, 145,150, 103,120, 129,140, 94,142)
        "pullup" -> pose(99,26, 99,41, 111,25, 118,10, 99,81, 99,114, 99,146) to
            pose(104,10, 103,24, 118,31, 118,10, 103,64, 103,97, 103,129)
        "raise" -> standing to pose(100,39, 99,54, 119,54, 139,54, 99,94, 99,122, 99,150)
        "kick" -> pose(129,90, 115,91, 94,96, 97,116, 77,101, 104,120, 99,150) to
            pose(129,90, 115,91, 94,96, 74,101, 77,101, 104,120, 99,150)
        "extension" -> seated to straight
        "legCurl" -> straight to seated
        "legPress" -> pose(32,81, 44,94, 58,108, 77,114, 68,127, 102,110, 136,93) to
            pose(32,81, 44,94, 58,108, 77,114, 68,127, 69,89, 106,105)
        "chestPress" -> pose(75,55, 75,70, 65,87, 83,77, 75,110, 106,110, 106,146) to
            pose(75,55, 75,70, 95,71, 115,71, 75,110, 106,110, 106,146)
        "machinePress" -> pose(75,55, 75,70, 92,80, 92,60, 75,110, 106,110, 106,146) to
            pose(75,55, 75,70, 83,51, 82,31, 75,110, 106,110, 106,146)
        "pulldown" -> pose(75,55, 75,70, 82,51, 93,34, 75,110, 106,110, 106,146) to
            pose(75,55, 75,70, 73,90, 91,77, 75,110, 106,110, 106,146)
        "seatedRow" -> pose(75,55, 75,70, 95,76, 115,82, 75,110, 110,100, 145,114) to
            pose(75,55, 75,70, 66,88, 86,89, 75,110, 110,100, 145,114)
        "pushdown" -> pose(100,39, 99,54, 99,74, 119,74, 99,94, 99,122, 99,150) to standing
        "hinge" -> standing to bent
        "row" -> bent to pose(129,90, 115,91, 94,86, 101,105, 77,101, 104,120, 99,150)
        "press" -> pose(100,39, 99,54, 116,65, 116,45, 99,94, 99,122, 99,150) to
            pose(100,39, 99,54, 105,34, 100,14, 99,94, 99,122, 99,150)
        "curl" -> standing to pose(100,39, 99,54, 100,74, 114,58, 99,94, 99,122, 99,150)
        "calf" -> standing to standing.map { it - Offset(0f, 7f) }
        "push" -> pose(160,100, 145,107, 145,128, 145,150, 103,120, 70,131, 37,142) to
            pose(168,131, 153,137, 132,133, 145,150, 109,139, 73,141, 37,142)
        "bridge" -> pose(43,140, 58,142, 79,146, 100,146, 100,142, 120,117, 136,150) to
            pose(43,140, 58,142, 79,146, 100,146, 96,124, 125,111, 136,150)
        "crunch" -> lying to pose(66,104, 72,117, 93,111, 113,110, 100,142, 120,117, 136,150)
        "super" -> pose(133,140, 118,142, 139,144, 160,144, 78,142, 47,143, 16,144) to
            pose(132,122, 118,129, 138,122, 158,115, 78,142, 48,135, 18,127)
        "bench" -> {
            val body = if (move.name != "Floor press") pose(43,110, 58,110, 60,90, 60,70, 100,110, 131,117, 136,150)
                else pose(43,140, 58,142, 60,122, 60,102, 100,142, 120,117, 136,150)
            val low = body.toMutableList()
            low[2] = body[1] + Offset(16f, 5f)
            low[3] = body[1] + Offset(16f, -15f)
            body to low
        }
        else -> error("Missing form guide")
    }
}

@Composable
fun FormGuide(move: Exercise, action: String? = null, choose: (() -> Unit)? = null, close: () -> Unit) {
    val (start, end) = remember(move) { frames(move) }
    val transition = rememberInfiniteTransition(label = "Form")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1650), RepeatMode.Reverse), label = "Rep")
    var phase by remember { mutableStateOf("Play") }
    Sheet(move.name, close) {
        Label("${move.muscle}  /  ${move.gear}", Lime)
        Canvas(Modifier.fillMaxWidth().height(225.dp).background(Ink, Shape)) {
            val t = when (phase) { "Start" -> 0f; "End" -> 1f; else -> progress }
            val points = start.indices.map { lerp(start[it], end[it], t) }
            val scale = min(size.width / 200f, size.height / 170f)
            withTransform({
                translate((size.width - 200 * scale) / 2, (size.height - 170 * scale) / 2)
                scale(scale, scale, Offset.Zero)
            }) {
                drawLine(Line, Offset(12f,155f), Offset(188f,155f), 2f)
                if (move.pose == "bench" && move.name != "Floor press") {
                    drawLine(Muted, Offset(30f,119f), Offset(106f,119f), 6f)
                    drawLine(Muted, Offset(64f,119f), Offset(64f,154f), 6f)
                }
                if (move.gear == "Machine" || move.pose in listOf("seatedRow", "pulldown")) {
                    val seat = points[4] + Offset(0f, 8f)
                    drawLine(Muted, seat - Offset(12f,0f), seat + Offset(24f,0f), 6f)
                    drawLine(Muted, seat, Offset(seat.x,154f), 6f)
                    if (move.gear == "Machine") drawLine(Muted, points[1] - Offset(10f,0f), seat - Offset(10f,0f), 7f)
                }
                if (move.pose == "legPress") {
                    drawLine(Muted, Offset(98f,110f), Offset(164f,78f), 3f)
                    drawLine(Lime, points[6] - Offset(4f,17f), points[6] + Offset(12f,15f), 5f)
                }
                if (move.pose == "extension" || move.pose == "legCurl") drawCircle(Aqua, 8f, points[6])
                if (move.gear == "Cable") {
                    val anchor = when (move.pose) {
                        "curl" -> Offset(148f,150f)
                        "pulldown" -> Offset(99f,12f)
                        "seatedRow" -> Offset(169f,81f)
                        else -> Offset(150f,14f)
                    }
                    drawLine(Muted, anchor, points[3], 2f)
                    drawCircle(Aqua, 6f, anchor)
                }
                if (move.pose == "pullup") drawLine(Muted, Offset(78f,10f), Offset(145f,10f), 5f)
                if (move.pose == "climber") drawLine(Muted, points[4], start[6], 7f)
                if (move.pose == "lunge") {
                    val knee = lerp(start[5], Offset(70f,145f), t)
                    val foot = lerp(start[6], Offset(40f,143f), t)
                    drawLine(Muted, points[4], knee, 8f, StrokeCap.Round)
                    drawLine(Muted, knee, foot, 7f, StrokeCap.Round)
                    drawLine(Muted, foot, foot + Offset(6f, 8f), 5f)
                }
                fun limb(a: Int, b: Int, w: Float) =
                    drawLine(White, points[a], points[b], w, StrokeCap.Round)
                limb(0,1,5f)
                limb(1,4,13f)
                limb(4,5,10f)
                limb(5,6,7f)
                val toe = when (move.pose) {
                    "super", "kneePush" -> points[6] - Offset(9f, 0f)
                    "legCurl", "extension", "seatedRow", "legPress" -> points[6] + Offset(6f,-9f)
                    "pullup" -> points[6] + Offset(9f, 3f)
                    else -> Offset(points[6].x + 11, 151f)
                }
                drawLine(White, points[6], toe, 6f, StrokeCap.Round)
                drawCircle(White,9f,points[0])
                drawLine(Aqua,points[1],points[2],6f, StrokeCap.Round)
                drawLine(Aqua,points[2],points[3],6f, StrokeCap.Round)
                for (i in 1..6) drawCircle(Lime, 3f, points[i])
                if (move.category == "Free weights") {
                    drawCircle(Lime, if (move.gear == "Barbell") 10f else 7f, points[3])
                    drawCircle(Ink, 3f, points[3])
                }
            }
        }
        Choices(listOf("Play", "Start", "End"), phase) { phase = it }
        Detail("Side view · simplified motion")
        Text(move.cue)
        if (action != null && choose != null) Action(action, click = choose)
    }
}
