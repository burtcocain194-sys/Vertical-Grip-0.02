package com.example.ui.game

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BackHand
import androidx.compose.material.icons.filled.DoNotStep
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LimbState
import com.example.model.LimbType
import com.example.model.Vec2
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SlateDeep
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Corner climbing joystick for controlling one hand or foot:
 * - Touch & drag: immediately releases the limb and moves it toward target hold; release drops/grabs.
 * - Quick tap OR rapid back-and-forth swipe: triggers "Ausschütteln" (shake-out) for stamina recovery & grip boost.
 */
@Composable
fun LimbJoystick(
    limbType: LimbType,
    limbState: LimbState?,
    onDragStart: () -> Unit,
    onDrag: (Vec2) -> Unit,
    onRelease: () -> Unit,
    onShakeOut: (fromWiggle: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    joystickSize: androidx.compose.ui.unit.Dp = 88.dp,
    isClipping: Boolean = false,
    onDragScreenPos: ((Offset) -> Unit)? = null
) {
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnRelease by rememberUpdatedState(onRelease)
    val latestOnShakeOut by rememberUpdatedState(onShakeOut)
    val latestOnDragScreenPos by rememberUpdatedState(onDragScreenPos)
    val latestIsClipping by rememberUpdatedState(isClipping)
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isPressed by remember { mutableStateOf(false) }

    val stamina = (limbState?.stamina ?: 100f).coerceIn(0f, 100f)
    val isShaking = limbState?.isShaking == true
    val hasBoost = limbState?.hasShakeBoost == true
    val isLow = stamina < 28f

    val pulseTransition = rememberInfiniteTransition(label = "stamina_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "pulse"
    )

    // Smooth continuous traffic-light energy gradient: Red (0%) -> Yellow (50%) -> Green (100%)
    val staminaFrac = (stamina / 100f).coerceIn(0f, 1f)
    val trafficColor = if (staminaFrac >= 0.5f) {
        lerp(GripModerate, GripExcellent, (staminaFrac - 0.5f) * 2f)
    } else {
        lerp(GripOverhang, GripModerate, staminaFrac * 2f)
    }
    val ringColor = when {
        hasBoost || isShaking -> CarabinerGold
        stamina < 24f -> trafficColor.copy(alpha = pulseAlpha)
        else -> trafficColor
    }

    val cdLabel = stringResource(R.string.cd_joystick, limbType.displayName)
    val tag = "joystick_${limbType.shortLabel.lowercase()}"

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(joystickSize)
            .onGloballyPositioned { coords -> rootOrigin = coords.positionInRoot() }
            .testTag(tag)
            .semantics { contentDescription = cdLabel }
            .pointerInput(limbType) {
                val maxRadiusPx = size.width * 0.44f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startTimeMs = System.currentTimeMillis()
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    var dragStarted = false
                    var maxMoved = 0f

                    // Wiggle detection state (rapid horizontal reversals)
                    var lastX = down.position.x
                    var lastDir = 0f
                    var reversals = 0
                    var wiggleWindowStart = startTimeMs
                    var lastWiggleTriggerMs = 0L

                    isPressed = true

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()

                        val dx = change.position.x - center.x
                        val dy = change.position.y - center.y
                        val dist = hypot(dx, dy)
                        val deltaFromDown = hypot(change.position.x - down.position.x, change.position.y - down.position.y)
                        if (deltaFromDown > maxMoved) maxMoved = deltaFromDown

                        // Only release hold once finger drags past compact tap deadzone
                        if (!dragStarted && deltaFromDown > maxRadiusPx * 0.15f) {
                            dragStarted = true
                            latestOnDragStart()
                        }

                        // Detect rapid back-and-forth swipe for "Ausschütteln"
                        val stepX = change.position.x - lastX
                        if (abs(stepX) > 7.5f) {
                            val dir = sign(stepX)
                            val now = System.currentTimeMillis()
                            if (now - wiggleWindowStart > 620L) {
                                reversals = 0
                                wiggleWindowStart = now
                            }
                            if (lastDir != 0f && dir != lastDir) {
                                reversals++
                                if (reversals >= 2 && now - lastWiggleTriggerMs > 650L) {
                                    lastWiggleTriggerMs = now
                                    reversals = 0
                                    latestOnShakeOut(true)
                                }
                            }
                            lastDir = dir
                            lastX = change.position.x
                        }

                        val clampedDist = dist.coerceAtMost(maxRadiusPx)
                        val dirX = if (dist > 1e-3f) dx / dist else 0f
                        val dirY = if (dist > 1e-3f) dy / dist else 0f
                        val rawMag = (clampedDist / maxRadiusPx).coerceIn(0f, 1f)
                        knobOffset = Offset(dirX * clampedDist, dirY * clampedDist)

                        if (dragStarted) {
                            // Climbing: slightly softer/calmer response.
                            // Clipping: drastically softer, smoother, low-sensitivity precision curve!
                            val clipMode = latestIsClipping
                            val deadzone = if (clipMode) 0.08f else 0.06f
                            val shapedMag = if (rawMag <= deadzone) 0f else {
                                val t = ((rawMag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
                                if (clipMode) {
                                    (t * t * 0.72f + t * 0.28f) * 0.56f
                                } else {
                                    (t * t * 0.50f + t * 0.50f) * 0.88f
                                }
                            }
                            val outX = dirX * shapedMag
                            val outY = dirY * shapedMag
                            // Invert Y so dragging UP reaches UP on the rock wall!
                            latestOnDrag(Vec2(outX, -outY))
                            latestOnDragScreenPos?.invoke(rootOrigin + change.position)
                        }
                    }

                    val elapsed = System.currentTimeMillis() - startTimeMs
                    isPressed = false
                    knobOffset = Offset.Zero

                    if (dragStarted) {
                        latestOnRelease()
                    } else if (elapsed < 340L && maxMoved <= maxRadiusPx * 0.16f) {
                        // Quick tap -> Ausschütteln!
                        latestOnShakeOut(false)
                    }
                }
            }
    ) {
        // Outer frosted slate pad & radial stamina ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padRadius = size.minDimension * 0.44f
            val ringRadius = size.minDimension * 0.47f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)

            // Frosted dark athletic hardware pad backdrop
            drawCircle(
                color = SlateDeep.copy(alpha = if (isPressed) 0.78f else 0.56f),
                radius = padRadius,
                center = center
            )

            // Crisp hairline outer rim
            drawCircle(
                color = ChalkWhite.copy(alpha = 0.22f),
                radius = padRadius,
                center = center,
                style = Stroke(width = 1.6f)
            )

            // Subtle directional crosshair ticks
            val tick = padRadius * 0.20f
            val tickColor = ChalkWhite.copy(alpha = 0.24f)
            drawLine(tickColor, Offset(center.x, center.y - padRadius + 10f), Offset(center.x, center.y - padRadius + 10f + tick), 1.8f, StrokeCap.Round)
            drawLine(tickColor, Offset(center.x, center.y + padRadius - 10f), Offset(center.x, center.y + padRadius - 10f - tick), 1.8f, StrokeCap.Round)
            drawLine(tickColor, Offset(center.x - padRadius + 10f, center.y), Offset(center.x - padRadius + 10f + tick, center.y), 1.8f, StrokeCap.Round)
            drawLine(tickColor, Offset(center.x + padRadius - 10f, center.y), Offset(center.x + padRadius - 10f - tick, center.y), 1.8f, StrokeCap.Round)

            // Background stamina track
            drawArc(
                color = ChalkWhite.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = 4.5f)
            )
            // Live radial stamina arc
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * (stamina / 100f),
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
        }

        // Draggable thumb knob
        Surface(
            shape = RoundedCornerShape(50),
            color = when {
                isShaking -> CarabinerGold
                isPressed -> SafetyOrange
                else -> Color(0xFF283C45).copy(alpha = 0.92f)
            },
            tonalElevation = 6.dp,
            shadowElevation = if (isPressed) 8.dp else 4.dp,
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size((joystickSize.value * 0.44f).dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (limbType.isHand) Icons.Filled.BackHand else Icons.Filled.DoNotStep,
                    contentDescription = null,
                    tint = if (isShaking) SlateDeep else ChalkWhite,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            if (limbType.isLeft && limbType.isHand) scaleX = -1f
                            if (!limbType.isLeft && !limbType.isHand) scaleX = -1f
                        }
                )
            }
        }

        // Corner pill badge showing LH / RH / LF / RF (or pulsing "Schütteln!" when tired)
        val badgeText = when {
            isShaking -> "++"
            isLow -> stringResource(R.string.shake_out)
            else -> "${limbType.shortLabel} · ${stamina.roundToInt()}%"
        }
        Surface(
            color = when {
                isShaking -> CarabinerGold
                isLow -> GripOverhang
                else -> SlateDeep.copy(alpha = 0.88f)
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(if (limbType.isHand) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(vertical = 0.dp)
                .offset(y = if (limbType.isHand) 8.dp else (-8).dp)
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isShaking) SlateDeep else ChalkWhite,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}
