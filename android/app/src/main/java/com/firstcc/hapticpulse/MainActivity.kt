package com.firstcc.hapticpulse

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val WORLD = 720f
private const val PLAYER_RADIUS = 18f
private const val CORE_RADIUS = 16f
private const val HAZARD_RADIUS = 44f
private const val ROUND_SECONDS = 45.0

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent {
            MaterialTheme {
                HapticPulseGame()
            }
        }
    }
}

private data class P(val x: Float, val y: Float) {
    fun distance(other: P): Float = hypot(x - other.x, y - other.y)

    companion object {
        fun random(padding: Float): P {
            return P(
                padding + Random.nextFloat() * (WORLD - padding * 2),
                padding + Random.nextFloat() * (WORLD - padding * 2)
            )
        }
    }
}

private data class Hazard(val point: P)

private data class GameState(
    val running: Boolean = false,
    val score: Int = 0,
    val timeLeft: Double = ROUND_SECONDS,
    val lives: Int = 3,
    val player: P = P(WORLD / 2, WORLD / 2),
    val velocity: P = P(0f, 0f),
    val core: P = P.random(70f),
    val hazards: List<Hazard> = listOf(Hazard(P.random(100f)), Hazard(P.random(100f)), Hazard(P.random(100f))),
    val message: String = "用触觉寻找核心，避开裂隙。"
)

private enum class Direction {
    Up,
    Down,
    Left,
    Right
}

private class AndroidHaptics(context: Context) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun directionTap() = vibrate(longArrayOf(0, 18), intArrayOf(0, 80))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun coreMedium() = vibrate(longArrayOf(0, 36), intArrayOf(0, 110))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun coreNear() = vibrate(longArrayOf(0, 35, 30, 35, 30, 70), intArrayOf(0, 120, 0, 140, 0, 210))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun hazardWarning() = vibrate(longArrayOf(0, 180, 55, 220), intArrayOf(0, 230, 0, 255))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun collected() = vibrate(longArrayOf(0, 28, 24, 28, 24, 120), intArrayOf(0, 120, 0, 160, 0, 255))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun damaged() = vibrate(longArrayOf(0, 240, 60, 240), intArrayOf(0, 255, 0, 240))

    @RequiresPermission(Manifest.permission.VIBRATE)
    fun gameOver() = vibrate(longArrayOf(0, 80, 50, 80, 120, 260), intArrayOf(0, 140, 0, 180, 0, 255))

    @RequiresPermission(Manifest.permission.VIBRATE)
    private fun vibrate(timings: LongArray, amplitudes: IntArray) {
        val target = vibrator ?: return
        if (!target.hasVibrator()) return
        target.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }
}

@Composable
private fun HapticPulseGame() {
    val context = LocalContext.current
    val haptics = remember { AndroidHaptics(context) }
    var state by remember { mutableStateOf(GameState()) }
    var lastSenseNanos by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        var lastFrame = 0L
        while (true) {
            val frame = withFrameNanos { it }
            val dt = if (lastFrame == 0L) 0.0 else min(0.04, (frame - lastFrame) / 1_000_000_000.0)
            lastFrame = frame
            state = tick(state, dt, frame, haptics) { updated ->
                lastSenseNanos = sense(updated, frame, lastSenseNanos, haptics)
            }
        }
    }

    Surface(color = Color(0xFF0A0F13), modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0A0F13), Color(0xFF151208))))
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Header(state)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                GameCanvas(
                    state = state,
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .pointerInput(state.running) {
                            var lastDrag = Offset.Zero
                            detectDragGestures(
                                onDragStart = { lastDrag = it },
                                onDrag = { change, _ ->
                                    if (!state.running) return@detectDragGestures
                                    val dx = change.position.x - lastDrag.x
                                    val dy = change.position.y - lastDrag.y
                                    if (hypot(dx, dy) < 22f) return@detectDragGestures
                                    state = setDirection(state, if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                        if (dx > 0) Direction.Right else Direction.Left
                                    } else {
                                        if (dy > 0) Direction.Down else Direction.Up
                                    }, haptics)
                                    lastDrag = change.position
                                }
                            )
                        }
                )

                if (!state.running) {
                    Overlay(
                        message = state.message,
                        buttonText = if (state.score == 0) "开始" else "再来一局",
                        onStart = {
                            state = GameState(running = true)
                            haptics.collected()
                        }
                    )
                }
            }
            Controls(
                onDirection = { direction -> state = setDirection(state, direction, haptics) },
                onTest = { haptics.collected() }
            )
        }
    }
}

@Composable
private fun Header(state: GameState) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Column {
            Text("Native vibration", color = Color(0xFF42E8C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("脉冲潜行", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Stat("分数", state.score.toString())
            Stat("时间", ceil(state.timeLeft).toInt().coerceAtLeast(0).toString())
            Stat("能量", state.lives.toString())
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(
        modifier = Modifier
            .size(width = 54.dp, height = 46.dp)
            .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(8.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, color = Color(0xFF8EA2A6), fontSize = 11.sp)
        Text(value, color = Color(0xFFFFD166), fontSize = 17.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun GameCanvas(state: GameState, modifier: Modifier) {
    Canvas(modifier = modifier.background(Color(0xFF071012), RoundedCornerShape(8.dp))) {
        val factor = size.minDimension / WORLD
        scale(factor, factor) {
            drawWorld(state)
        }
    }
}

private fun DrawScope.drawWorld(state: GameState) {
    drawRect(Brush.linearGradient(listOf(Color(0xFF071214), Color(0xFF17140A))))
    for (i in 60..660 step 60) {
        drawLine(Color.White.copy(alpha = 0.08f), Offset(i.toFloat(), 0f), Offset(i.toFloat(), WORLD), strokeWidth = 1f)
        drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, i.toFloat()), Offset(WORLD, i.toFloat()), strokeWidth = 1f)
    }
    state.hazards.forEach { hazard ->
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xCCFF5D7D), Color.Transparent), center = Offset(hazard.point.x, hazard.point.y), radius = HAZARD_RADIUS * 1.8f),
            radius = HAZARD_RADIUS * 1.8f,
            center = Offset(hazard.point.x, hazard.point.y)
        )
        drawCircle(Color(0xAAFF5D7D), radius = HAZARD_RADIUS, center = Offset(hazard.point.x, hazard.point.y), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
    }
    drawCircle(Color(0xFF42E8C5), radius = CORE_RADIUS, center = Offset(state.core.x, state.core.y))
    drawCircle(Color(0xAAB9F26D), radius = 32f, center = Offset(state.core.x, state.core.y), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
    drawCircle(Color.White, radius = PLAYER_RADIUS, center = Offset(state.player.x, state.player.y))
    drawCircle(Color(0xFF42E8C5), radius = PLAYER_RADIUS + 8f, center = Offset(state.player.x, state.player.y), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
}

@Composable
private fun Overlay(message: String, buttonText: String, onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.86f)
            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(message, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF42E8C5), contentColor = Color.Black),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(buttonText, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun Controls(onDirection: (Direction) -> Unit, onTest: () -> Unit) {
    Row(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PadButton("↑") { onDirection(Direction.Up) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PadButton("←") { onDirection(Direction.Left) }
                PadButton("→") { onDirection(Direction.Right) }
            }
            PadButton("↓") { onDirection(Direction.Down) }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onTest, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("测试震动", fontWeight = FontWeight.Bold)
            }
            Text("Android 使用 VibrationEffect 波形震动", color = Color(0xFF8EA2A6), fontSize = 12.sp)
        }
    }
}

@Composable
private fun PadButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.10f), contentColor = Color.White),
        modifier = Modifier.size(width = 56.dp, height = 50.dp)
    ) {
        Text(text, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

private fun setDirection(state: GameState, direction: Direction, haptics: AndroidHaptics): GameState {
    if (!state.running) return state
    val speed = 210f
    haptics.directionTap()
    val velocity = when (direction) {
        Direction.Up -> P(0f, -speed)
        Direction.Down -> P(0f, speed)
        Direction.Left -> P(-speed, 0f)
        Direction.Right -> P(speed, 0f)
    }
    return state.copy(velocity = velocity)
}

private fun tick(
    state: GameState,
    dt: Double,
    frame: Long,
    haptics: AndroidHaptics,
    afterUpdate: (GameState) -> Unit
): GameState {
    if (!state.running) return state

    var next = state.copy(timeLeft = state.timeLeft - dt)
    if (next.timeLeft <= 0) {
        haptics.gameOver()
        return next.copy(running = false, message = "时间到。你的最终分数是 ${next.score}。")
    }

    val step = dt.toFloat()
    val player = P(
        (next.player.x + next.velocity.x * step).coerceIn(PLAYER_RADIUS, WORLD - PLAYER_RADIUS),
        (next.player.y + next.velocity.y * step).coerceIn(PLAYER_RADIUS, WORLD - PLAYER_RADIUS)
    )
    val movingHazards = next.hazards.map {
        val t = frame / 1_000_000_000.0
        Hazard(P(
            it.point.x + (sin(t + it.point.y) * 0.22).toFloat(),
            it.point.y + (cos(t + it.point.x) * 0.22).toFloat()
        ))
    }
    next = next.copy(
        player = player,
        velocity = P(next.velocity.x * 0.988f, next.velocity.y * 0.988f),
        hazards = movingHazards
    )

    val hitHazard = next.hazards.any { next.player.distance(it.point) < PLAYER_RADIUS + HAZARD_RADIUS * 0.72f }
    if (hitHazard) {
        haptics.damaged()
        next = next.copy(
            lives = next.lives - 1,
            player = P(WORLD / 2, WORLD / 2),
            velocity = P(0f, 0f)
        )
        if (next.lives <= 0) {
            haptics.gameOver()
            return next.copy(running = false, message = "能量耗尽。你的最终分数是 ${next.score}。")
        }
    }

    if (next.player.distance(next.core) < PLAYER_RADIUS + CORE_RADIUS) {
        haptics.collected()
        val extraHazards = if ((next.score + 1) % 3 == 0 && next.hazards.size < 6) {
            next.hazards + Hazard(P.random(100f))
        } else {
            next.hazards
        }
        next = next.copy(
            score = next.score + 1,
            timeLeft = minOf(ROUND_SECONDS, next.timeLeft + 3.2),
            core = placeCore(extraHazards),
            hazards = extraHazards
        )
    }

    afterUpdate(next)
    return next
}

private fun sense(state: GameState, frame: Long, lastSenseNanos: Long, haptics: AndroidHaptics): Long {
    if (frame - lastSenseNanos < 430_000_000L) return lastSenseNanos
    val coreDistance = state.player.distance(state.core)
    val hazardDistance = state.hazards.minOf { state.player.distance(it.point) }
    when {
        hazardDistance < 94f -> haptics.hazardWarning()
        coreDistance < 76f -> haptics.coreNear()
        coreDistance < 260f -> haptics.coreMedium()
    }
    return frame
}

private fun placeCore(hazards: List<Hazard>): P {
    var next = P.random(70f)
    var attempts = 0
    while (attempts < 80 && hazards.any { it.point.distance(next) < 130f }) {
        next = P.random(70f)
        attempts += 1
    }
    return next
}
