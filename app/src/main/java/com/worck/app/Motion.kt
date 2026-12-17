package com.worck.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ---------------------------------------------------------------- Clock

/** True when nothing should move: Android's animations are off, or battery saver is on. */
val LocalStill = staticCompositionLocalOf { false }

fun wantsStillness(context: Context): Boolean {
    val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    return scale == 0f || context.getSystemService(PowerManager::class.java).isPowerSaveMode
}

/** Seconds, ticking with the screen. It stops by itself while the app is not visible. */
@Composable
fun rememberClock(): State<Double> {
    val still = LocalStill.current
    return produceState(1000.0, still) {
        if (!still) while (true) withInfiniteAnimationFrameNanos { value = it / 1e9 }
    }
}

/** Grows from zero to [target], then follows it. */
@Composable
fun rememberGrowth(target: Float): State<Float> {
    val still = LocalStill.current
    val growth = remember { Animatable(if (still) target else 0f) }
    LaunchedEffect(target) { growth.animateTo(target, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)) }
    return growth.asState()
}

// ---------------------------------------------------------------- Background

/**
 * Black with soft red light, and thin lines running from the bottom left to the
 * top right. The waves travel the same way, mirrored on both sides of that diagonal.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val clock = rememberClock()
    val line = remember { Path() }
    Canvas(modifier.fillMaxSize().background(Theme.ink)) {
        drawRect(Brush.radialGradient(
            listOf(Theme.midRed.copy(alpha = 0.62f), Theme.deepRed.copy(alpha = 0.35f), Color.Transparent),
            Offset(size.width * 0.1f, size.height * -0.05f), 460.dp.toPx()
        ))
        drawRect(Brush.radialGradient(
            listOf(Theme.midRed.copy(alpha = 0.30f), Color.Transparent), Offset(size.width * 1.1f, size.height * 0.82f), 360.dp.toPx()
        ))

        val time = clock.value
        val u = density
        val length = hypot(size.width, size.height)
        val sides = 8
        val spacing = size.width * size.height / length / sides
        val shade = Brush.linearGradient(
            listOf(Theme.red.copy(alpha = 0.15f), Color(1f, 0.42f, 0.45f), Theme.red.copy(alpha = 0.15f)),
            Offset(-length / 2, 0f), Offset(length / 2, 0f)
        )
        withTransform({
            translate(size.width / 2, size.height / 2)
            rotate(-Math.toDegrees(atan2(size.height, size.width).toDouble()).toFloat(), Offset.Zero)
        }) {
            for (order in 0 until sides) for (side in intArrayOf(-1, 1)) {
                line.rewind()
                var x = -length / 2
                while (x <= length / 2 + 8 * u) {
                    val along = x / u
                    // "along minus time" is what makes the wave move up the diagonal.
                    val wave = sin(along / 88 - time * 0.8 + order * 0.45) * 17 + cos(along / 47 - time * 0.95 - order * 0.6) * 6
                    val y = side * (spacing * (order + 0.6f) + wave.toFloat() * u)
                    if (line.isEmpty) line.moveTo(x, y) else line.lineTo(x, y)
                    x += 8 * u
                }
                drawPath(line, shade, alpha = 0.42f - order * 0.025f, style = Stroke(1.2f * u))
            }
        }
    }
}

// ---------------------------------------------------------------- Water

/** Follows the tilt of the phone with a little spring, so water overshoots and settles. */
class TiltSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private var speed = 0f
    /** About -1 (left side down) to 1 (right side down). */
    @Volatile var tilt = 0f
        private set

    fun start() {
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() { manager?.unregisterListener(this) }

    override fun onSensorChanged(event: SensorEvent) {
        val target = -event.values[0] / SensorManager.GRAVITY_EARTH
        speed = (speed + (target - tilt) * 0.12f) * 0.90f
        tilt = (tilt + speed).coerceIn(-1.2f, 1.2f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/** Red water filled up to [level] (0 to 1). It tilts with the phone, and splashes when [splash] changes. */
@Composable
fun Water(level: Float, splash: Int, modifier: Modifier = Modifier) {
    val clock = rememberClock()
    val context = LocalContext.current
    val sensor = remember { TiltSensor(context) }
    val burst = remember { Animatable(0f) }
    DisposableEffect(Unit) {
        sensor.start()
        onDispose { sensor.stop() }
    }
    LaunchedEffect(splash) {
        if (splash > 0) {
            burst.snapTo(1f)
            burst.animateTo(0f, tween(2600))
        }
    }
    Canvas(modifier) {
        val time = clock.value
        val u = density
        val rest = size.height * (1 - level)
        // Keep waves inside a nearly full or nearly empty bar.
        val room = minOf(rest, size.height * level, 14 * u) + 3 * u
        val kick = burst.value * burst.value

        fun surface(phase: Double, lift: Float) = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width + 2 * u) {
                val across = x / size.width - 0.5
                val slosh = across * ((sin(time * 2.1 + phase) * 5 + sin(time * 9) * 20 * kick) * u - sensor.tilt * size.width * 0.9)
                val ripple = sin(across * 7 + time * 3 + phase) * (1.6 + 5 * kick) * u
                lineTo(x, rest - lift + (slosh + ripple).toFloat().coerceIn(-room, room))
                x += 2 * u
            }
            lineTo(size.width + 2 * u, size.height)
            close()
        }
        drawPath(surface(2.4, 3 * u), Color(1f, 0.45f, 0.47f, 0.75f))
        val front = surface(0.0, 0f)
        drawPath(front, Brush.verticalGradient(listOf(Color(0.97f, 0.17f, 0.22f), Color(0.62f, 0.02f, 0.09f)), rest, size.height))
        clipPath(front) {
            for (bubble in 0 until 6) {
                val life = (time * (0.16 + bubble * 0.025) + bubble * 0.37) % 1.0
                val radius = (1.1f + bubble % 3 * 0.7f) * u
                val x = size.width * (0.2f + 0.12f * bubble) + sin(time * 2 + bubble).toFloat() * 2 * u
                val y = size.height - life.toFloat() * size.height * level
                drawCircle(Color.White.copy(alpha = (0.55 * (1 - life)).toFloat()), radius, Offset(x, y))
            }
        }
    }
}

/** A bar whose top has snapped off along a jagged crack. Today's bar also leaks. */
@Composable
fun BrokenBar(fill: Brush, leaks: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberClock()
    Canvas(modifier) {
        val u = density
        val crack = floatArrayOf(0.55f, 0.1f, 0.8f, 0.25f, 1f, 0.35f, 0.7f)
        fun piece(isLid: Boolean) = Path().apply {
            crack.forEachIndexed { index, value ->
                val x = size.width * index / (crack.size - 1)
                val y = (12 + value * 12) * u
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
            val edge = if (isLid) 0f else size.height
            val radius = minOf(10 * u, size.width / 2)
            val bend = if (isLid) radius else -radius
            lineTo(size.width, edge + bend)
            quadraticTo(size.width, edge, size.width - radius, edge)
            lineTo(radius, edge)
            quadraticTo(0f, edge, 0f, edge + bend)
            close()
        }
        fun shard(x: Float, y: Float, s: Float) = Path().apply { moveTo(x, y + s); lineTo(x + s * 0.65f, y); lineTo(x + s, y + s * 0.8f); close() }

        drawPath(piece(false), fill)
        translate(2 * u, -7 * u) { rotate(13f, Offset(size.width, size.height * 0.1f)) { drawPath(piece(true), fill) } }
        drawPath(shard(-3 * u, 4 * u, 6 * u), fill)
        drawPath(shard(-6 * u, -5 * u, 4 * u), fill)

        if (leaks) for (drop in 0 until 6) {
            val life = ((clock.value * 0.55 + drop / 6.0) % 1.0).toFloat()
            val side = if (drop % 2 == 0) 1 else -1
            val x = size.width / 2 + side * (8 + life * (16 + drop * 1.5f)) * u
            val y = (6 - 46 * life + 92 * life * life) * u
            drawOval(Theme.red.copy(alpha = 1 - life), Offset(x, y), Size(4.4f * u * (1 - life / 2), 5.5f * u * (1 - life / 2)))
        }
    }
}

// ---------------------------------------------------------------- Small touches

/** Finished share of the day as an audio waveform: the done part plays. */
@Composable
fun Waveform(progress: Float, modifier: Modifier = Modifier) {
    val clock = rememberClock()
    Canvas(modifier.fillMaxWidth().height(38.dp).describe("${(progress * 100).toInt()} percent done")) {
        val count = 40
        val step = size.width / count
        val time = clock.value
        for (index in 0 until count) {
            val shape = 0.5 + 0.5 * sin(index * 1.7) * cos(index * 0.6)
            val isDone = index < progress * count
            val beat = if (isDone) 0.5 + 0.5 * sin(time * 3.2 + index * 0.9) * cos(time * 1.3 - index * 0.35) else 0.14
            val height = size.height * (0.22 + 0.42 * shape + 0.36 * beat).toFloat()
            drawRoundRect(
                if (isDone) Theme.red else Color.White.copy(alpha = 0.2f), Offset(index * step + step * 0.2f, (size.height - height) / 2),
                Size(step * 0.6f, height), CornerRadius(step * 0.3f)
            )
        }
    }
}

/** Round tick that throws sparks when a job is finished. */
@Composable
fun TickButton(isDone: Boolean, label: String, onClick: () -> Unit) {
    val burst = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        Modifier.size(48.dp).describe(label).pointerInput(isDone) {
            detectTapGestures {
                if (!isDone) {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    scope.launch {
                        burst.snapTo(0f)
                        burst.animateTo(1f, tween(700))
                        burst.snapTo(0f)
                    }
                }
                onClick()
            }
        }, contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(30.dp)) {
            val u = density
            if (isDone) {
                drawCircle(Theme.redGradient)
                val tick = Path().apply { moveTo(9.5f * u, 15.5f * u); lineTo(13.5f * u, 19.5f * u); lineTo(20.5f * u, 10.5f * u) }
                drawPath(tick, Color.White, style = Stroke(2.4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            } else {
                drawCircle(Color.White.copy(alpha = 0.55f), style = Stroke(1.5f * u))
            }
            val p = burst.value
            if (p > 0f && p < 1f) for (spark in 0 until 10) rotate(spark * 36f) {
                val far = center.y - (14 + 22 * p) * u
                drawLine(
                    (if (spark % 2 == 0) Theme.red else Color.White).copy(alpha = 1 - p * 0.6f),
                    Offset(center.x, far), Offset(center.x, far - (9 * (1 - p) + 1) * u), 3 * u, androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Launch

/** The hourglass turns over, its top snaps off, and the app opens through it. */
@Composable
fun LaunchAnimation(onFinish: () -> Unit) {
    val still = LocalStill.current
    val turn = remember { Animatable(if (still) 1f else 0f) }
    val snap = remember { Animatable(if (still) 1f else 0f) }
    val open = remember { Animatable(0f) }
    val body = ImageBitmap.imageResource(R.drawable.logo_body)
    val lid = ImageBitmap.imageResource(R.drawable.logo_lid)
    LaunchedEffect(Unit) {
        if (still) delay(400) else {
            turn.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            snap.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f))
        }
        open.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
        onFinish()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1 - open.value }.background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(260.dp)) {
            val whole = IntSize(size.width.toInt(), size.height.toInt())
            // The artwork is drawn on a 1024 grid.
            val unit = size.width / 1024
            scale(0.75f + 0.25f * turn.value + 0.5f * open.value) {
                rotate(-180 * (1 - turn.value)) {
                    drawImage(body, dstSize = whole)
                    translate(18 * unit * snap.value, -14 * unit * snap.value) {
                        rotate(-24 * snap.value, Offset(572 * unit, 286 * unit)) { drawImage(lid, dstSize = whole) }
                    }
                }
            }
            if (open.value > 0f) drawCircle(Theme.red.copy(alpha = 1 - open.value), size.minDimension / 2 * (1 + 2.2f * open.value), style = Stroke(3.dp.toPx()))
        }
    }
}
