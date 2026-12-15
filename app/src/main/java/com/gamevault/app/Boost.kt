package com.gamevault.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val Magenta = Color(0xFFFF34BE)
private val Violet = Color(0xFF8B5CFF)
private val Cyan = Color(0xFF00E5FF)

private class Particle(val angle: Float, val phase: Float, val hue: Float, val size: Float)

private fun hueColor(h: Float): Color =
    if (h < 0.5f) lerp(Magenta, Violet, h * 2f) else lerp(Violet, Cyan, (h - 0.5f) * 2f)

private fun hexPath(c: Offset, r: Float): Path = Path().apply {
    for (k in 0..5) {
        val a = (PI / 3.0 * k - PI / 2.0).toFloat()
        val x = c.x + r * cos(a)
        val y = c.y + r * sin(a)
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * গেম চালানোর আগের "boost" অ্যানিমেশন।
 * onFinished(true) = গেম চালু করো, onFinished(false) = বাতিল।
 */
@Composable
fun BoostOverlay(game: AppItem, onFinished: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val finish by rememberUpdatedState(onFinished)
    val progress = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }
    var freedMb by remember { mutableStateOf(0L) }
    var icon by remember { mutableStateOf(IconCache.peek(game.pkg)) }
    val particles = remember {
        List(70) {
            Particle(
                angle = Random.nextFloat() * 2f * PI.toFloat(),
                phase = Random.nextFloat(),
                hue = Random.nextFloat(),
                size = 2.5f + Random.nextFloat() * 3.5f
            )
        }
    }

    BackHandler { finish(false) }

    LaunchedEffect(game.pkg) {
        val cleaning = async(Dispatchers.IO) { Booster.clean(ctx, game.pkg) }
        launch { icon = withContext(Dispatchers.IO) { IconCache.load(ctx, game.pkg) } }
        progress.animateTo(1f, tween(2600, easing = FastOutSlowInEasing))
        freedMb = cleaning.await()
        ready = true
        launch { burst.animateTo(1f, tween(750)) }
        delay(950)
        finish(true)
    }

    val fx = rememberInfiniteTransition(label = "fx")
    val t by fx.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "t"
    )
    val rot by fx.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "rot"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A0420), Color(0xFF1B0F3F))))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { finish(true) }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.40f
            val c = Offset(cx, cy)
            val base = size.minDimension * 0.30f
            val maxR = size.maxDimension * 0.6f
            val p = progress.value

            // soft aura
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Violet.copy(alpha = 0.45f), Color.Transparent),
                    center = c,
                    radius = base * 1.9f
                ),
                radius = base * 1.9f,
                center = c
            )

            // particles streaming into the core (the "cleaning" feel)
            for (pt in particles) {
                val k = (t + pt.phase) % 1f
                val r = maxR - (maxR - base * 1.15f) * k
                val dx = cos(pt.angle)
                val dy = sin(pt.angle)
                val x = cx + dx * r
                val y = cy + dy * r
                val a = (sin(k * PI.toFloat()) * 0.85f).coerceIn(0f, 1f)
                val col = hueColor(pt.hue).copy(alpha = a)
                val trail = 30f * (1f - k) + 6f
                drawLine(
                    color = col.copy(alpha = a * 0.6f),
                    start = Offset(x, y),
                    end = Offset(x + dx * trail, y + dy * trail),
                    strokeWidth = pt.size * 0.6f,
                    cap = StrokeCap.Round
                )
                drawCircle(col, radius = pt.size * (1.1f - 0.6f * k), center = Offset(x, y))
            }

            // progress ring
            val pr = base * 1.3f
            drawCircle(Color(0x22FFFFFF), radius = pr, center = c, style = Stroke(10f))
            rotate(-90f, c) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(Magenta, Violet, Cyan, Magenta), center = c),
                    startAngle = 0f,
                    sweepAngle = 360f * p,
                    useCenter = false,
                    topLeft = Offset(cx - pr, cy - pr),
                    size = Size(pr * 2f, pr * 2f),
                    style = Stroke(12f, cap = StrokeCap.Round)
                )
            }

            // rotating hexagons
            rotate(rot, c) {
                drawPath(
                    hexPath(c, base * 1.08f),
                    Cyan.copy(alpha = 0.85f),
                    style = Stroke(4f, join = StrokeJoin.Round)
                )
            }
            rotate(-rot * 0.6f, c) {
                drawPath(
                    hexPath(c, base * 1.18f),
                    Magenta.copy(alpha = 0.45f),
                    style = Stroke(3f, join = StrokeJoin.Round)
                )
            }

            // counter-rotating arcs
            val ar = base * 0.92f
            rotate(-rot * 1.7f, c) {
                for (i in 0 until 3) {
                    drawArc(
                        color = Violet,
                        startAngle = i * 120f,
                        sweepAngle = 55f,
                        useCenter = false,
                        topLeft = Offset(cx - ar, cy - ar),
                        size = Size(ar * 2f, ar * 2f),
                        style = Stroke(6f, cap = StrokeCap.Round)
                    )
                }
            }

            // core + game icon
            val pulse = 1f + 0.05f * sin(t * 2f * PI.toFloat())
            drawCircle(Color(0xFF14082F), radius = base * 0.72f * pulse, center = c)
            drawCircle(
                Cyan.copy(alpha = 0.6f),
                radius = base * 0.72f * pulse,
                center = c,
                style = Stroke(3f)
            )
            icon?.let { img ->
                val s = (base * 0.82f * pulse).toInt()
                drawImage(
                    image = img,
                    dstOffset = IntOffset((cx - s / 2f).toInt(), (cy - s / 2f).toInt()),
                    dstSize = IntSize(s, s)
                )
            }

            // final burst
            val b = burst.value
            if (b > 0f) {
                drawCircle(
                    Cyan.copy(alpha = (1f - b) * 0.8f),
                    radius = base * (1.3f + 2.2f * b),
                    center = c,
                    style = Stroke(6f * (1f - b) + 1f)
                )
            }
        }

        Column(
            modifier = Modifier.align(BiasAlignment(0f, -0.84f)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "LAUNCHING",
                color = Color(0xFFB9A6FF),
                fontSize = 13.sp,
                letterSpacing = 4.sp
            )
            Text(
                game.label,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        ProgressTexts(
            progress = progress,
            ready = ready,
            freedMb = freedMb,
            modifier = Modifier.align(BiasAlignment(0f, 0.52f))
        )

        Text(
            "Tap to skip",
            color = Color(0x66FFFFFF),
            fontSize = 12.sp,
            modifier = Modifier.align(BiasAlignment(0f, 0.93f))
        )
    }
}

@Composable
private fun ProgressTexts(
    progress: Animatable<Float, *>,
    ready: Boolean,
    freedMb: Long,
    modifier: Modifier
) {
    val pct by remember { derivedStateOf { (progress.value * 100f).toInt() } }
    val status = when {
        ready -> "READY TO PLAY"
        pct < 30 -> "Clearing RAM..."
        pct < 60 -> "Closing background apps..."
        pct < 90 -> "Optimizing performance..."
        else -> "Almost ready..."
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (ready) "100%" else "$pct%",
            color = Color.White,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = status,
            color = if (ready) Cyan else Color(0xFFD9CCFF),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp
        )
        if (ready) {
            Text(
                text = if (freedMb > 0L) "Freed $freedMb MB of RAM" else "Phone is already optimized",
                color = Color(0xCCFFFFFF),
                fontSize = 13.sp
            )
        }
    }
}
