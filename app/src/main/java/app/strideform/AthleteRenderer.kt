package app.strideform

import android.content.res.Resources
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

internal data class Scene(val body: Posture, val yaw: Float, val zoom: Boolean)

// Frame the full rep from the side that exposes the working muscles.
internal class Camera(move: Exercise) {
    private val samples = (0..4).map { move.posture(it / 4f) }
    private val bounds = samples.flatMap { body ->
        listOf(body.pelvis + body.spine * 828f) + body.sides.flatMap {
            listOf(it.elbow, it.grip, it.ankle, it.knee, it.ankle + it.sole * 150f)
        }
    }
    private val center = Point3(0f,
        (bounds.maxOf { it.y } + bounds.minOf { it.y }) / 2,
        (bounds.maxOf { it.z } + bounds.minOf { it.z }) / 2)
    private val elevation = when (move.pose) {
        "bench", "crunch", "super" -> 39f
        "bridge" -> -14f
        "push", "kneePush", "climber" -> -26f
        else -> 8f
    }
    private val muscle = move.muscle

    private fun focus(body: Posture): Point3 {
        val knee = (body.sides.first().knee + body.sides.last().knee) * .5f
        return when (muscle) {
            "Calves" -> knee - up * 151f
            "Quads", "Hamstrings" -> body.pelvis.mix(knee, .5f)
            "Glutes" -> body.pelvis
            "Core" -> body.pelvis + body.spine * 214f
            "Biceps", "Triceps" -> {
                val elbows = (body.sides.first().elbow + body.sides.last().elbow) * .5f
                body.chest.mix(elbows, .5f)
            }
            "Shoulders" -> body.chest
            else -> body.pelvis + body.spine * 370f
        }
    }

    fun projection(scene: Scene, aspect: Float): FloatArray {
        val azimuth = tilt(scene.yaw)
        val view = Point3(azimuth.z, 0f, azimuth.y)
        val across = up.cross(view)
        val pitch = tilt(elevation)
        val vertical = up * pitch.y - view * pitch.z
        val depth = view * pitch.y + up * pitch.z
        val target = if (scene.zoom) focus(scene.body) else center
        val halfHeight = if (scene.zoom) 484f else bounds.maxOf {
            val offset = it - target
            max(abs(offset.dot(vertical)) + 144f, (abs(offset.dot(across)) + 125f) / aspect)
        }
        val x = across * (1 / (halfHeight * aspect))
        val y = vertical * (1 / halfHeight)
        val z = depth * (-1 / 4000f)
        return floatArrayOf(
            x.x, y.x, z.x, 0f, x.y, y.y, z.y, 0f, x.z, y.z, z.z, 0f,
            -target.dot(x), -target.dot(y), -target.dot(z), 1f
        )
    }
}

// Column-major transforms map the bind pose directly to the current world pose.
private fun FloatArray.transform(index: Int, origin: Point3, x: Point3, y: Point3, z: Point3) {
    var offset = 16 * index
    for (column in arrayOf(x, y, z, origin)) {
        this[offset++] = column.x
        this[offset++] = column.y
        this[offset++] = column.z
        this[offset++] = 0f
    }
    this[offset - 1] = 1f
}

private fun Posture.bones(): FloatArray {
    val result = FloatArray(16 * 11)
    result.transform(0, pelvis, right, spine, forward)
    fun segment(index: Int, bind: Point3, start: Point3, end: Point3, length: Float, axis: Point3 = right) {
        val y = (start - end) * (1f / length)
        val z = axis.cross(y).unit()
        val x = y.cross(z).unit()
        result.transform(index, start - x * bind.x - y * bind.y, x, y, z)
    }
    sides.forEachIndexed { i, side ->
        val base = 5 * i
        val sign = if (i == 0) -1f else 1f
        val arm = right * (sign * 190)
        val leg = right * (sign * 85)
        segment(base + 1, arm + up * 500f, side.shoulder, side.elbow, 300f)
        segment(base + 2, arm + up * 200f, side.elbow, side.grip, 300f, side.gripAxis)
        segment(base + 3, leg, side.hip, side.knee, 425f)
        segment(base + 4, leg - up * 425f, side.knee, side.ankle, 385f)
        val y = side.sole.cross(right)
        result.transform(base + 5, side.ankle - leg + y * 810f, right, y, side.sole)
    }
    return result
}

private const val VERTEX = """
    uniform mat4 camera;
    uniform mat4 bone[11];
    uniform float region[18];
    uniform vec3 equipment;
    attribute vec3 position;
    attribute vec3 normal;
    attribute vec4 skin;
    varying vec3 color;
    void main() {
        mat4 model = bone[int(skin.x)] * (1.0 - skin.z / 255.0)
                   + bone[int(skin.y)] * (skin.z / 255.0);
        vec3 n = normalize(mat3(model) * normal);
        vec3 eye = normalize(vec3(camera[0].z, camera[1].z, camera[2].z));
        vec3 light = normalize(vec3(-0.5, 1.0, 0.3) - eye * 0.85);
        float diffuse = max(dot(n, light), 0.0);
        float rim = pow(1.0 - abs(dot(eye, n)), 3.0);
        vec3 base = skin.w == 0.0 ? vec3(0.48,0.55,0.62) : vec3(0.63,0.70,0.77);
        if (skin.w == 17.0) base = vec3(0.22,0.29,0.36);
        float role = region[int(skin.w)];
        if (role == 1.0) base = vec3(1.0,0.54,0.25);
        if (role == 2.0) base = vec3(0.78,1.0,0.27);
        if (equipment.x > 0.0) base = equipment;
        float ambient = role > 0.0 ? 0.56 : 0.30;
        color = base * (ambient + 0.75 * diffuse) + vec3(0.22,0.28,0.34) * rim;
        gl_Position = camera * model * vec4(position * 0.1, 1.0);
        // Reveal a target underneath adjacent surface tissue (up to 25 mm).
        if (role == 2.0) gl_Position.z -= 0.00625;
    }
"""
private const val FRAGMENT = """
    precision mediump float;
    varying vec3 color;
    void main() { gl_FragColor = vec4(color, 1.0); }
"""

private const val CONTACT_VERTEX = """
    uniform mat4 camera;
    uniform vec3 center;
    uniform float diameter;
    void main() {
        gl_Position = camera * vec4(center, 1.0);
        // Clear the hand or pad itself, but let nearer limbs obscure far contacts.
        gl_Position.z -= 0.0375;
        gl_PointSize = diameter;
    }
"""
private const val CONTACT_FRAGMENT = """
    precision mediump float;
    void main() {
        float r = distance(gl_PointCoord, vec2(0.5)) * 2.0;
        if (r > 1.0) discard;
        vec3 aqua = vec3(0.44, 0.86, 0.92);
        float alpha = 0.18;
        if (r < 0.25 || (r > 0.62 && r < 0.76)) alpha = 1.0;
        if (r >= 0.25 && r < 0.4) {
            aqua = vec3(0.04, 0.07, 0.09);
            alpha = 1.0;
        }
        gl_FragColor = vec4(aqua, alpha);
    }
"""

private fun program(vertex: String, fragment: String): Int {
    val id = glCreateProgram()
    fun attach(type: Int, source: String) {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        val ok = IntArray(1)
        glGetShaderiv(shader, GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { glGetShaderInfoLog(shader) }
        glAttachShader(id, shader)
        glDeleteShader(shader)
    }
    attach(GL_VERTEX_SHADER, vertex)
    attach(GL_FRAGMENT_SHADER, fragment)
    glLinkProgram(id)
    val linked = IntArray(1)
    glGetProgramiv(id, GL_LINK_STATUS, linked, 0)
    check(linked[0] != 0) { glGetProgramInfoLog(id) }
    return id
}

// A capped unit cylinder, reused for plates, handles, cables and machine pads.
private fun cylinder(): ByteBuffer {
    val data = ByteBuffer.allocateDirect(24 * 12 * 24).order(ByteOrder.nativeOrder())
    fun vertex(point: Point3, normal: Point3) {
        data.putFloat(point.x * 10).putFloat(point.y * 10).putFloat(point.z * 10)
        data.putFloat(normal.x).putFloat(normal.y).putFloat(normal.z)
    }
    for (i in 0 until 24) {
        val a = tilt(15f * i)
        val b = tilt(15f * (i + 1))
        vertex(a, a)
        vertex(b, b)
        vertex(a + right, a)
        vertex(a + right, a)
        vertex(b, b)
        vertex(b + right, b)
        for (end in listOf(0f, 1f)) {
            val axis = right * end
            val normal = right * (2 * end - 1)
            vertex(axis, normal)
            vertex(axis + a, normal)
            vertex(axis + b, normal)
        }
    }
    data.rewind()
    return data
}

internal class AthleteRenderer(private val resources: Resources, private val move: Exercise) : GLSurfaceView.Renderer {
    private val camera = Camera(move)
    private val mapping = move.anatomy()
    @Volatile var scene = Scene(move.posture(0f), mapping.yaw, false)
    private var aspect = 1f
    private val buffers = IntArray(3)
    private var modelProgram = 0
    private var markerProgram = 0
    private var markerCamera = 0
    private var markerCenter = 0
    private var markerSize = 0
    private var indexCount = 0
    private var position = 0
    private var normal = 0
    private var skin = 0
    private var bone = 0
    private var projection = 0
    private var equipment = 0
    private val model = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        markerProgram = program(CONTACT_VERTEX, CONTACT_FRAGMENT)
        markerCamera = glGetUniformLocation(markerProgram, "camera")
        markerCenter = glGetUniformLocation(markerProgram, "center")
        markerSize = glGetUniformLocation(markerProgram, "diameter")
        val id = program(VERTEX, FRAGMENT)
        modelProgram = id
        glUseProgram(id)
        position = glGetAttribLocation(id, "position")
        normal = glGetAttribLocation(id, "normal")
        skin = glGetAttribLocation(id, "skin")
        bone = glGetUniformLocation(id, "bone[0]")
        projection = glGetUniformLocation(id, "camera")
        equipment = glGetUniformLocation(id, "equipment")
        glUniform1fv(glGetUniformLocation(id, "region[0]"), mapping.colors.size, mapping.colors, 0)
        glGenBuffers(3, buffers, 0)
        // Little-endian vertex and index counts, packed 16-byte vertices, unsigned short triangles.
        val bytes = resources.assets.open("athlete.mesh").use { it.readBytes() }
        val data = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN)
        data.put(bytes).rewind()
        val size = data.int * 16
        indexCount = data.int
        glBindBuffer(GL_ARRAY_BUFFER, buffers[0])
        glBufferData(GL_ARRAY_BUFFER, size, data, GL_STATIC_DRAW)
        data.position(8 + size)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indexCount * 2, data, GL_STATIC_DRAW)
        val shape = cylinder()
        glBindBuffer(GL_ARRAY_BUFFER, buffers[2])
        glBufferData(GL_ARRAY_BUFFER, shape.remaining(), shape, GL_STATIC_DRAW)
        glEnable(GL_DEPTH_TEST)
        glEnableVertexAttribArray(position)
        glEnableVertexAttribArray(normal)
        glClearColor(.046f, .066f, .083f, 1f)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        aspect = width.toFloat() / height.coerceAtLeast(1)
        glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val frame = scene
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val matrix = camera.projection(frame, aspect)
        glUseProgram(modelProgram)
        glUniformMatrix4fv(projection, 1, false, matrix, 0)
        glUniformMatrix4fv(bone, 11, false, frame.body.bones(), 0)
        glUniform3f(equipment, 0f, 0f, 0f)
        glBindBuffer(GL_ARRAY_BUFFER, buffers[0])
        glEnableVertexAttribArray(skin)
        glVertexAttribPointer(position, 3, GL_SHORT, false, 16, 0)
        glVertexAttribPointer(normal, 3, GL_BYTE, true, 16, 6)
        glVertexAttribPointer(skin, 4, GL_UNSIGNED_BYTE, false, 16, 9)
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_SHORT, 0)

        glBindBuffer(GL_ARRAY_BUFFER, buffers[2])
        glDisableVertexAttribArray(skin)
        glVertexAttrib4f(skin, 0f, 0f, 0f, 0f)
        glVertexAttribPointer(position, 3, GL_FLOAT, false, 24, 0)
        glVertexAttribPointer(normal, 3, GL_FLOAT, false, 24, 12)
        drawGear(move, frame.body, ::bar)
        glUseProgram(markerProgram)
        glUniformMatrix4fv(markerCamera, 1, false, matrix, 0)
        glUniform1f(markerSize, 26f * resources.displayMetrics.density)
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        // Floor contacts behind the trunk need to be visible through the body.
        if (move.pose == "super" || move.pose == "crunch") glDisable(GL_DEPTH_TEST)
        for (point in move.contacts(frame.body)) {
            glUniform3f(markerCenter, point.x, point.y, point.z)
            glDrawArrays(GL_POINTS, 0, 1)
        }
        glEnable(GL_DEPTH_TEST)
        glDisable(GL_BLEND)
    }

    private fun bar(start: Point3, end: Point3, radius: Float, shade: Float) {
        val axis = end - start
        val perpendicular = if (abs(axis.unit().y) < .95f) up else right
        val z = axis.cross(perpendicular).unit()
        val y = z.cross(axis).unit()
        model.transform(0, start, axis, y * radius, z * radius)
        glUniformMatrix4fv(bone, 1, false, model, 0)
        glUniform3f(equipment, shade * .76f, shade * .9f, shade)
        glDrawArrays(GL_TRIANGLES, 0, 24 * 12)
    }
}
