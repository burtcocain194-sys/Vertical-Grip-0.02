package com.example.ui.training

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DoNotStep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine3d.SlacklineGLRenderer
import com.example.engine3d.SlacklineRenderState
import com.example.model.CharacterVisualProfile
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full 3D OpenGL ES 3.0 Slackline Minigame:
 * - Uses the EXACT original sculpted 3D human climber model from the climbing engine.
 * - Line length scales directly with the character's Balance skill level (5 m .. 23 m).
 * - Goal: walk all the way to the end post!
 * - Feet MUST physically lift off the slackline webbing using LF / RF sticks to step forward.
 * - Arms stay slightly raised in athletic balancing posture, controlled by center ARME stick.
 */
@Composable
fun SlacklineGameScreen(
    balanceSkill: Float,
    characterVisual: CharacterVisualProfile,
    onFinish: (gainXp: Float, summary: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val lineLengthMeters = remember(balanceSkill) {
        (5.0f + (balanceSkill.coerceIn(0f, 100f) / 100f) * 18.0f)
    }

    var uiDistance by remember { mutableFloatStateOf(0f) }
    var uiTilt by remember { mutableFloatStateOf(0f) }
    var uiSteps by remember { mutableIntStateOf(0) }
    var uiNextLeft by remember { mutableStateOf(true) }
    var uiLeftLifted by remember { mutableStateOf(false) }
    var uiRightLifted by remember { mutableStateOf(false) }
    var fallen by remember { mutableStateOf(false) }
    var reachedEnd by remember { mutableStateOf(false) }
    var runSeed by remember { mutableIntStateOf(0) }

    val sim = remember(lineLengthMeters, characterVisual, runSeed) {
        SlacklineSimState(
            balanceSkill = balanceSkill,
            lineLengthMeters = lineLengthMeters,
            visual = characterVisual
        )
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember { SlacklineGLRenderer(sim.toRenderState()) }
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 24, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            preserveEGLContextOnPause = true
        }
    }

    var lastHudPushMs by remember { mutableStateOf(0L) }
    renderer.setStepper { dt ->
        val rs = sim.step(dt)
        val now = System.currentTimeMillis()
        if (now - lastHudPushMs >= 50L || rs.fallen != fallen || rs.reachedEnd != reachedEnd) {
            lastHudPushMs = now
            uiDistance = rs.distanceMeters
            uiTilt = rs.torsoTilt
            uiSteps = sim.stepsTaken
            uiNextLeft = sim.nextStepLeft
            uiLeftLifted = rs.leftFootLift > 0.25f
            uiRightLifted = rs.rightFootLift > 0.25f
            if (rs.fallen && !fallen) fallen = true
            if (rs.reachedEnd && !reachedEnd) reachedEnd = true
        }
        rs
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun edgeColorFor(amount: Float): Color {
        val a = amount.coerceIn(0f, 1f)
        return if (a < 0.5f) lerp(GripExcellent, GripModerate, a * 2f)
        else lerp(GripModerate, GripOverhang, (a - 0.5f) * 2f)
    }

    val leftTilt = (-uiTilt).coerceIn(0f, 1f)
    val rightTilt = uiTilt.coerceIn(0f, 1f)
    val leftGlow = edgeColorFor(leftTilt)
    val rightGlow = edgeColorFor(rightTilt)
    val progress = (uiDistance / lineLengthMeters).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize().background(SlateDeep)) {
        // Real 3D OpenGL Slackline World with Original Sculpted Climber Model
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize().testTag("slackline_gl_view")
        )

        // Subtle Left & Right Screen-Edge Tilt Glow Vignettes
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(66.dp)
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(leftGlow.copy(alpha = (leftTilt * 0.68f).coerceIn(0f, 0.72f)), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(66.dp)
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color.Transparent, rightGlow.copy(alpha = (rightTilt * 0.68f).coerceIn(0f, 0.72f)))))
        )

        // Top HUD: Back button + Distance to End Progress + Balance-scaled Line Length
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Surface(shape = CircleShape, color = SlateDeep.copy(alpha = 0.85f), border = BorderStroke(1.dp, SlateBorder)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("slackline_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateDeep.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "SLACKLINE 3D · ${"%.1f".format(uiDistance)} / ${"%.1f".format(lineLengthMeters)} m",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = CarabinerGold
                            )
                            Text(
                                text = "$uiSteps Schr.",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SandMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = GripExcellent,
                            trackColor = Color(0xFF28343C),
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(shape = CircleShape, color = SlateDeep.copy(alpha = 0.85f), border = BorderStroke(1.dp, SlateBorder)) {
                    IconButton(
                        onClick = {
                            fallen = false
                            reachedEnd = false
                            uiDistance = 0f
                            uiTilt = 0f
                            uiSteps = 0
                            runSeed++
                        },
                        modifier = Modifier.testTag("slackline_restart_top")
                    ) {
                        Icon(Icons.Filled.Refresh, "Neustart", tint = ChalkWhite)
                    }
                }
            }

            if (!fallen && !reachedEnd) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateDeep.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    val hintText = when {
                        uiLeftLifted -> "LF angehoben → nach vorne führen & absetzen"
                        uiRightLifted -> "RF angehoben → nach vorne führen & absetzen"
                        uiNextLeft -> "Nächster Schritt: Linken Fuß (LF) nach oben anheben"
                        else -> "Nächster Schritt: Rechten Fuß (RF) nach oben anheben"
                    }
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ChalkWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Bottom Controls: LF (lift & step), ARME (raised arms counterweight with brisk snap-back), RF (lift & step)
        if (!fallen && !reachedEnd) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Slack3DStick(
                    label = "LF",
                    ringColor = if (uiNextLeft) GripExcellent else leftGlow,
                    highlight = uiNextLeft,
                    isCenterArms = false,
                    onVector = { vx, vy -> sim.setLeftFootInput(vx, vy) },
                    onRelease = { sim.releaseLeftFoot() },
                    testTag = "slackline_left_foot"
                )
                Slack3DStick(
                    label = "ARME",
                    ringColor = CarabinerGold,
                    highlight = false,
                    isCenterArms = true,
                    onVector = { vx, vy -> sim.setArmInput(vx, vy) },
                    onRelease = { sim.releaseArms() },
                    testTag = "slackline_arms_stick"
                )
                Slack3DStick(
                    label = "RF",
                    ringColor = if (!uiNextLeft) GripExcellent else rightGlow,
                    highlight = !uiNextLeft,
                    isCenterArms = false,
                    onVector = { vx, vy -> sim.setRightFootInput(vx, vy) },
                    onRelease = { sim.releaseRightFoot() },
                    testTag = "slackline_right_foot"
                )
            }
        }

        // Victory or Fall Result Overlay
        if (fallen || reachedEnd) {
            val pct = (progress * 100f).roundToInt()
            val gainXp = if (reachedEnd) {
                (2.2f + lineLengthMeters * 0.14f).coerceIn(2.4f, 5.5f)
            } else {
                (uiDistance * 0.22f).coerceIn(0.3f, 3.0f)
            }
            val summary = if (reachedEnd) {
                "Slackline geschafft! ${"%.1f".format(lineLengthMeters)} m in $uiSteps Schritten"
            } else {
                "Slackline: ${"%.1f".format(uiDistance)} / ${"%.1f".format(lineLengthMeters)} m ($pct%)"
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.56f)).padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SlateDeep,
                    border = BorderStroke(2.dp, if (reachedEnd) GripExcellent else SafetyOrange),
                    modifier = Modifier.fillMaxWidth().testTag("slackline_result_card")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(22.dp)) {
                        Icon(
                            imageVector = if (reachedEnd) Icons.Filled.EmojiEvents else Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = if (reachedEnd) CarabinerGold else SafetyOrange,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (reachedEnd) "ZIEL ERREICHT!" else "GLEICHGEWICHT VERLOREN",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = ChalkWhite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SandMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "+${"%.1f".format(gainXp)} Balance",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = GripExcellent
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    fallen = false
                                    reachedEnd = false
                                    uiDistance = 0f
                                    uiTilt = 0f
                                    uiSteps = 0
                                    runSeed++
                                },
                                border = BorderStroke(1.dp, SlateBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("slackline_retry")
                            ) {
                                Text("Nochmal", color = ChalkWhite)
                            }
                            Button(
                                onClick = { onFinish(gainXp, summary) },
                                colors = ButtonDefaults.buttonColors(containerColor = if (reachedEnd) GripExcellent else SafetyOrange),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.2f).height(48.dp).testTag("slackline_finish")
                            ) {
                                Text("XP sichern", color = SlateDeep, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private class SlacklineSimState(
    balanceSkill: Float,
    private val lineLengthMeters: Float,
    private val visual: CharacterVisualProfile
) {
    private val stabilityFactor = (1.12f - (balanceSkill / 100f) * 0.45f).coerceIn(0.62f, 1.12f)

    @Volatile private var tilt = 0f
    @Volatile private var tiltVel = 0f
    @Volatile private var armX = 0f
    @Volatile private var armY = 0f
    @Volatile private var armHeld = false

    @Volatile private var lfInputX = 0f
    @Volatile private var lfInputY = 0f
    @Volatile private var rfInputX = 0f
    @Volatile private var rfInputY = 0f

    @Volatile private var leftLift = 0f
    @Volatile private var rightLift = 0f
    @Volatile private var leftZ = 0.08f
    @Volatile private var rightZ = -0.08f

    @Volatile var distanceMeters = 0f
    @Volatile var stepsTaken = 0
    @Volatile var nextStepLeft = true
    @Volatile private var leftStepArmed = false
    @Volatile private var rightStepArmed = false
    @Volatile private var fallen = false
    @Volatile private var reachedEnd = false

    private var elapsedSec = 0f
    private var gustTimer = 0.8f
    private var gustDir = 1f

    fun setArmInput(vx: Float, vy: Float) {
        armHeld = true
        armX = vx.coerceIn(-1f, 1f)
        armY = vy.coerceIn(-1f, 1f)
    }

    fun releaseArms() {
        armHeld = false
    }

    fun setLeftFootInput(vx: Float, vy: Float) {
        lfInputX = vx.coerceIn(-1f, 1f)
        lfInputY = vy.coerceIn(-1f, 1f)
        if (-vy > 0.42f && rightLift < 0.2f) {
            leftStepArmed = true
        }
    }

    fun releaseLeftFoot() {
        if (leftStepArmed && !fallen && !reachedEnd) {
            completeStep(isLeft = true)
        }
        lfInputX = 0f
        lfInputY = 0f
        leftStepArmed = false
    }

    fun setRightFootInput(vx: Float, vy: Float) {
        rfInputX = vx.coerceIn(-1f, 1f)
        rfInputY = vy.coerceIn(-1f, 1f)
        if (-vy > 0.42f && leftLift < 0.2f) {
            rightStepArmed = true
        }
    }

    fun releaseRightFoot() {
        if (rightStepArmed && !fallen && !reachedEnd) {
            completeStep(isLeft = false)
        }
        rfInputX = 0f
        rfInputY = 0f
        rightStepArmed = false
    }

    private fun completeStep(isLeft: Boolean) {
        val advance = if (isLeft == nextStepLeft) 0.56f else 0.34f
        distanceMeters = (distanceMeters + advance).coerceAtMost(lineLengthMeters)
        stepsTaken++
        nextStepLeft = !isLeft
        // Planting a step injects a realistic micro weight-shift impulse
        tiltVel += (if (isLeft) -0.22f else 0.22f) * stabilityFactor
        if (distanceMeters >= lineLengthMeters - 0.02f) {
            distanceMeters = lineLengthMeters
            reachedEnd = true
            tiltVel = 0f
        }
    }

    fun step(dt: Float): SlacklineRenderState {
        if (fallen || reachedEnd) {
            // Smoothly settle feet on finish
            if (reachedEnd) {
                tilt *= (1f - dt * 5f).coerceIn(0f, 0.9f)
                leftLift *= (1f - dt * 8f).coerceIn(0f, 0.85f)
                rightLift *= (1f - dt * 8f).coerceIn(0f, 0.85f)
            }
            return toRenderState()
        }

        elapsedSec += dt

        // Briskly snap raised balancing arms back to neutral when released
        if (!armHeld) {
            armX *= (1f - dt * 11f).coerceIn(0f, 0.85f)
            armY *= (1f - dt * 11f).coerceIn(0f, 0.85f)
            if (abs(armX) < 0.01f) armX = 0f
            if (abs(armY) < 0.01f) armY = 0f
        }

        // Smooth foot lift animations driven directly by UP drag on LF/RF sticks
        val targetLeftLift = (-lfInputY).coerceIn(0f, 1f)
        val targetRightLift = (-rfInputY).coerceIn(0f, 1f)
        leftLift += (targetLeftLift - leftLift) * (dt * 12f).coerceIn(0.15f, 0.65f)
        rightLift += (targetRightLift - rightLift) * (dt * 12f).coerceIn(0.15f, 0.65f)

        val targetLZ = if (leftLift > 0.1f) -0.34f * leftLift else if (nextStepLeft) 0.10f else -0.10f
        val targetRZ = if (rightLift > 0.1f) -0.34f * rightLift else if (!nextStepLeft) 0.10f else -0.10f
        leftZ += (targetLZ - leftZ) * (dt * 10f).coerceIn(0.12f, 0.55f)
        rightZ += (targetRZ - rightZ) * (dt * 10f).coerceIn(0.12f, 0.55f)

        gustTimer -= dt
        if (gustTimer <= 0f) {
            gustTimer = 0.7f + Random.nextFloat() * 1.15f
            gustDir = if (Random.nextBoolean()) 1f else -1f
        }

        // Single-foot balance is naturally wobblier while lifting a foot to step!
        val singleFootMult = 1f + (maxOf(leftLift, rightLift) * 0.42f)
        val progressDifficulty = 0.58f + (distanceMeters / lineLengthMeters) * 0.42f

        val torsoMassTorque = tilt * 1.48f
        val armCounterTorque = -armX * 2.45f * (1f - abs(armY) * 0.22f)
        val footTorque = (lfInputX * 0.75f + rfInputX * 0.75f)
        val gust = gustDir * (0.36f + sin(elapsedSec * 2.1f) * 0.24f) * progressDifficulty * singleFootMult * stabilityFactor

        tiltVel += (torsoMassTorque + armCounterTorque + footTorque + gust) * dt
        tiltVel *= (1f - dt * 2.6f).coerceIn(0.82f, 0.98f)
        tilt += tiltVel * dt

        if (abs(tilt) >= 1.0f) {
            tilt = tilt.coerceIn(-1f, 1f)
            fallen = true
        }
        return toRenderState()
    }

    fun toRenderState(): SlacklineRenderState = SlacklineRenderState(
        distanceMeters = distanceMeters,
        lineLengthMeters = lineLengthMeters,
        torsoTilt = tilt,
        armInputX = armX,
        armInputY = armY,
        leftFootLift = leftLift,
        rightFootLift = rightLift,
        leftFootZ = leftZ,
        rightFootZ = rightZ,
        visual = visual,
        fallen = fallen,
        reachedEnd = reachedEnd,
        elapsedSec = elapsedSec
    )
}

@Composable
private fun Slack3DStick(
    label: String,
    ringColor: Color,
    highlight: Boolean,
    isCenterArms: Boolean,
    onVector: (Float, Float) -> Unit,
    onRelease: () -> Unit,
    testTag: String
) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val sizeDp = if (isCenterArms) 98.dp else 84.dp

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp)
                .testTag(testTag)
                .pointerInput(Unit) {
                    val maxR = size.width * 0.36f
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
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
                            val dist = hypot(dx, dy).coerceAtLeast(1e-3f)
                            val cl = dist.coerceAtMost(maxR)
                            val nx = (dx / dist) * (cl / maxR)
                            val ny = (dy / dist) * (cl / maxR)
                            knob = Offset(nx * maxR, ny * maxR)
                            onVector(nx, ny)
                        }
                        knob = Offset.Zero
                        onRelease()
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(SlateDeep.copy(alpha = 0.72f), size.minDimension * 0.45f)
                drawCircle(ringColor, size.minDimension * 0.47f, style = Stroke(width = if (highlight) 6f else 4.5f))
            }
            Surface(
                shape = CircleShape,
                color = if (isCenterArms) SafetyOrange else Color(0xFF283C45),
                modifier = Modifier
                    .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                    .size(if (isCenterArms) 46.dp else 40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isCenterArms) Icons.Filled.OpenWith else Icons.Filled.DoNotStep,
                        label,
                        tint = ChalkWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (highlight) GripExcellent else SandMuted
        )
    }
}
