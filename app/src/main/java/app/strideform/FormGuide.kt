package app.strideform

import android.opengl.GLSurfaceView
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun FormGuide(move: Exercise, action: String? = null, choose: (() -> Unit)? = null, close: () -> Unit) {
    val anatomy = remember(move) { move.anatomy() }
    var yaw by remember(move) { mutableFloatStateOf(anatomy.yaw) }
    var zoom by remember(move) { mutableStateOf(false) }
    var phase by remember(move) { mutableStateOf("Play") }
    Sheet(move.name, close) {
        Label("${move.muscle}  /  ${move.gear}", Lime)
        Athlete(move, phase, yaw, zoom) { yaw = (yaw + it) % 360 }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Choices(listOf("Play", "Start", "End"), phase) { phase = it }
            }
            IconButton({ yaw = (yaw + 90) % 360 }) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, "Rotate 90 degrees")
            }
            IconButton({ zoom = !zoom }) {
                Icon(if (zoom) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                    if (zoom) "Show full body" else "Zoom to muscles")
            }
        }
        Key(Lime, "Target", anatomy.target.label)
        if (anatomy.helpers.isNotEmpty()) {
            Key(Peach, "Assists", anatomy.helpers.joinToString(" · ") { it.label })
        }
        Key(Aqua, "Pressure", anatomy.contact)
        Text(move.cue)
        if (action != null && choose != null) Action(action, click = choose)
        var credits by remember { mutableStateOf(false) }
        TextButton(onClick = { credits = !credits }) { Text("3D model credits") }
        if (credits) {
            Detail("Adapted from BodyParts3D, © The Database Center for Life Science licensed under CC Attribution 4.0 International")
            Detail("https://creativecommons.org/licenses/by/4.0/")
        }
    }
}

@Composable
private fun Key(color: Color, title: String, text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).background(color, CircleShape))
        Box(Modifier.width(76.dp)) { Label(title, color) }
        Detail(text, White)
    }
}

@Composable
private fun Athlete(move: Exercise, phase: String, yaw: Float, zoom: Boolean, rotate: (Float) -> Unit) {
    val context = LocalContext.current
    val renderer = remember(move) { AthleteRenderer(context.resources, move) }
    val surface = remember(renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(surface, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surface.onResume()
                Lifecycle.Event.ON_PAUSE -> surface.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val progress = when (phase) {
        "Start" -> 0f
        "End" -> 1f
        else -> {
            val transition = rememberInfiniteTransition(label = "Form")
            val t by transition.animateFloat(0f, 1f,
                infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "Rep")
            t
        }
    }
    val scene = Scene(move.posture(progress), yaw, zoom)
    val drag by rememberUpdatedState(rotate)
    Box(Modifier.fillMaxWidth().height(322.dp)
        .semantics { contentDescription = "${move.name} 3D demonstration" }
        .pointerInput(move) {
            detectHorizontalDragGestures { change, delta ->
                change.consume()
                drag(-delta * 270 / size.width)
            }
        }) {
        key(renderer) {
            AndroidView(factory = { surface }, modifier = Modifier.fillMaxSize(), update = {
                renderer.scene = scene
                it.requestRender()
            })
        }
        Box(Modifier.padding(12.dp)) { Label("Drag to rotate", Muted) }
    }
}
