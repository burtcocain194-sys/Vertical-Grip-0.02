package com.example.ui.training

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine3d.BelayFpvGLRenderer
import com.example.engine3d.BelayFpvState
import com.example.engine3d.BelayTetherMath
import com.example.model.CareerCatalog
import com.example.model.CareerCharacter
import com.example.model.CharacterVisualProfile
import com.example.model.LifeStage
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface

private enum class BelayExamPhase {
    CLIMBING,
    FALL_IN_PROGRESS,
    LOWERING,
    FAILED,
    PASSED
}

/**
 * First-Person Perspective Lead Belaying Exam ("Vorstieg sichern"):
 * - NO descriptive top banner or slack bar — read the physical rope sag & climber directly in 3D!
 * - MANUAL rope payout ONLY: swipe UP on the right rope strip to pay out rope, DOWN to take in slack / lower.
 * - NO auto-feeding and NO continuous touch required while climbing!
 * - Holding the rope strip is strictly mandatory ONLY during a fall (releasing during a fall = Bodensturz!).
 * - When the climber hits the end of paid-out rope, they physically stop, struggle upward, and a subtle
 *   red veil tints the taut rope until the player swipes UP to give more rope.
 */
@Composable
fun LeadBelayGameScreen(
    belayerVisual: CharacterVisualProfile,
    onUnlockSuccess: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val haptic = LocalHapticFeedback.current

    val partner: CareerCharacter = remember(belayerVisual.characterId) {
        CareerCatalog.characters.firstOrNull { it.id != belayerVisual.characterId }
            ?: CareerCatalog.characters.last()
    }

    var phase by remember { mutableStateOf(BelayExamPhase.CLIMBING) }
    var climberMeters by remember { mutableFloatStateOf(1.25f) }
    var ropeOutMeters by remember { mutableFloatStateOf(BelayTetherMath.neededRopeMeters(1.25f) + 0.55f) }
    var isTouchingRope by remember { mutableStateOf(false) }
    var ropeScrollOffset by remember { mutableFloatStateOf(0f) }
    var lastSwipeVel by remember { mutableFloatStateOf(0f) }
    var fallsDone by remember { mutableIntStateOf(0) }
    var fallTimer by remember { mutableFloatStateOf(0f) }
    var slipAccum by remember { mutableFloatStateOf(0f) }
    var lowerSpeed by remember { mutableFloatStateOf(0f) }
    var clippedDraws by remember { mutableIntStateOf(0) }
    var animTime by remember { mutableFloatStateOf(0f) }

    val quickdrawMeters = remember { listOf(2.88f, 4.42f, 6.10f, 7.78f) }

    val glRenderer = remember(partner.id) {
        BelayFpvGLRenderer(
            BelayFpvState(
                climberHeightMeters = climberMeters,
                ropeOutMeters = ropeOutMeters,
                clippedCount = clippedDraws,
                partnerId = partner.id,
                partnerAppearance = partner.appearance,
                partnerStage = LifeStage.TEEN_16
            )
        )
    }

    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    DisposableEffect(Unit) {
        onDispose { glViewRef?.onPause() }
    }

    fun restartExam() {
        climberMeters = 1.25f
        ropeOutMeters = BelayTetherMath.neededRopeMeters(1.25f) + 0.55f
        ropeScrollOffset = 0f
        lastSwipeVel = 0f
        fallsDone = 0
        fallTimer = 0f
        slipAccum = 0f
        lowerSpeed = 0f
        clippedDraws = 0
        phase = BelayExamPhase.CLIMBING
    }

    LaunchedEffect(phase) {
        var lastNanos = 0L
        while (phase != BelayExamPhase.PASSED && phase != BelayExamPhase.FAILED) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceIn(0.001f, 0.04f)
                lastNanos = nanos
                animTime += dt
                lastSwipeVel *= 0.84f

                val shortRoped = BelayTetherMath.isShortRoped(ropeOutMeters, climberMeters)

                when (phase) {
                    BelayExamPhase.CLIMBING -> {
                        // Climber is physically tethered to ropeOutMeters (NO auto-feed!)
                        if (!shortRoped) {
                            val climbSpeed = 0.52f // m/s
                            val maxByRope = ((ropeOutMeters - 1.15f) / 0.96f).coerceAtLeast(climberMeters)
                            climberMeters = (climberMeters + climbSpeed * dt).coerceAtMost(minOf(BelayTetherMath.MAX_CLIMBER_M, maxByRope))
                        }

                        if (clippedDraws < quickdrawMeters.size && climberMeters >= quickdrawMeters[clippedDraws]) {
                            clippedDraws++
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        if (fallsDone == 0 && climberMeters >= 4.65f) {
                            fallsDone = 1
                            fallTimer = 0f
                            slipAccum = 0f
                            phase = BelayExamPhase.FALL_IN_PROGRESS
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (fallsDone == 1 && climberMeters >= 7.20f) {
                            fallsDone = 2
                            fallTimer = 0f
                            slipAccum = 0f
                            phase = BelayExamPhase.FALL_IN_PROGRESS
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (climberMeters >= 8.45f && fallsDone >= 2) {
                            phase = BelayExamPhase.LOWERING
                            clippedDraws = quickdrawMeters.size
                        }
                    }

                    BelayExamPhase.FALL_IN_PROGRESS -> {
                        fallTimer += dt
                        if (isTouchingRope) {
                            // Mammut Smart locks cleanly as long as player holds the rope strip during the fall!
                            val slackNow = BelayTetherMath.slackMeters(ropeOutMeters, climberMeters)
                            val dropLimit = (0.45f + slackNow * 0.90f).coerceAtMost(2.8f)
                            if (fallTimer < 0.42f) {
                                val step = dropLimit * dt * 2.1f
                                climberMeters = (climberMeters - step).coerceAtLeast(1.1f)
                                ropeScrollOffset -= step * 180f
                            }
                        } else {
                            // Released rope during a fall -> rope shoots through uncatchably -> Bodensturz!
                            slipAccum += dt
                            val fallStep = 3.2f * dt
                            climberMeters = (climberMeters - fallStep).coerceAtLeast(0.85f)
                            ropeScrollOffset -= 940f * dt
                            if (slipAccum >= 0.48f || climberMeters <= 1.0f) {
                                phase = BelayExamPhase.FAILED
                            }
                        }

                        if (phase == BelayExamPhase.FALL_IN_PROGRESS && fallTimer >= 1.75f) {
                            // Reset rope slack slightly after climber regains the wall
                            ropeOutMeters = maxOf(ropeOutMeters, BelayTetherMath.neededRopeMeters(climberMeters) + 0.55f)
                            phase = BelayExamPhase.CLIMBING
                        }
                    }

                    BelayExamPhase.LOWERING -> {
                        if (isTouchingRope) {
                            val clamped = lowerSpeed.coerceIn(0f, 2.2f)
                            climberMeters = (climberMeters - clamped * dt).coerceAtLeast(1.0f)
                            ropeOutMeters = BelayTetherMath.neededRopeMeters(climberMeters) + 0.15f
                            ropeScrollOffset += clamped * 165f * dt
                        } else if (climberMeters > 1.35f) {
                            climberMeters = (climberMeters - 1.6f * dt).coerceAtLeast(1.0f)
                            ropeScrollOffset -= 620f * dt
                        }
                        lowerSpeed *= 0.88f
                        if (climberMeters <= 1.05f) {
                            phase = BelayExamPhase.PASSED
                            onUnlockSuccess()
                        }
                    }

                    BelayExamPhase.FAILED, BelayExamPhase.PASSED -> Unit
                }

                glRenderer.updateState(
                    BelayFpvState(
                        climberHeightMeters = climberMeters,
                        ropeOutMeters = ropeOutMeters,
                        clippedCount = clippedDraws,
                        isFalling = phase == BelayExamPhase.FALL_IN_PROGRESS,
                        isShortRoped = BelayTetherMath.isShortRoped(ropeOutMeters, climberMeters) && phase == BelayExamPhase.CLIMBING,
                        isLowering = phase == BelayExamPhase.LOWERING,
                        ropeSlipping = (phase == BelayExamPhase.FALL_IN_PROGRESS && !isTouchingRope),
                        elapsedSec = animTime,
                        partnerId = partner.id,
                        partnerAppearance = partner.appearance,
                        partnerStage = LifeStage.TEEN_16
                    )
                )
            }
        }
    }

    val isRopeSlipping = (phase == BelayExamPhase.FALL_IN_PROGRESS || phase == BelayExamPhase.LOWERING) && !isTouchingRope
    val smartLocked = phase == BelayExamPhase.FALL_IN_PROGRESS && isTouchingRope
    val shortRopedNow = phase == BelayExamPhase.CLIMBING && BelayTetherMath.isShortRoped(ropeOutMeters, climberMeters)

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Real-time 3D First-Person Perspective view of the climbing partner & physical rope sag
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(glRenderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Foreground First-Person Hands + Detailed Mammut Smart Assisted-Braking Belay Device
        MammutSmartFpvOverlay(
            belayerAppearance = belayerVisual.appearance,
            ropeScrollOffset = ropeScrollOffset,
            isTouchingRope = isTouchingRope,
            smartLocked = smartLocked,
            isSlipping = isRopeSlipping,
            isShortRoped = shortRopedNow,
            swipeVelocity = lastSwipeVel,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(250.dp)
        )

        // 3. Right-Edge Semi-Transparent Swipeable Climbing Rope Strip
        //    Manual payout ONLY: swipe UP (dy < 0) feeds rope out, swipe DOWN (dy > 0) pulls slack in / lowers.
        //    Touch is NOT forced while climbing — ONLY strictly mandatory during a fall!
        RopeSwipeStrip(
            scrollOffset = ropeScrollOffset,
            isTouching = isTouchingRope,
            isFallDanger = phase == BelayExamPhase.FALL_IN_PROGRESS && !isTouchingRope,
            isShortRoped = shortRopedNow,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp, top = 74.dp, bottom = 36.dp)
                .width(74.dp)
                .fillMaxHeight()
                .pointerInput(phase) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isTouchingRope = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        drag(down.id) { change ->
                            val dy = change.positionChange().y
                            change.consume()
                            ropeScrollOffset += dy
                            lastSwipeVel = dy
                            when (phase) {
                                BelayExamPhase.CLIMBING -> {
                                    // Swipe UP (dy < 0) gives real rope meters; swipe DOWN (dy > 0) pulls slack back in
                                    val minAllowed = BelayTetherMath.neededRopeMeters(climberMeters) - 0.05f
                                    ropeOutMeters = (ropeOutMeters - dy * 0.014f).coerceIn(minAllowed, 13.5f)
                                }
                                BelayExamPhase.LOWERING -> {
                                    if (dy > 0f) {
                                        lowerSpeed = (lowerSpeed + dy * 0.08f).coerceIn(0f, 2.4f)
                                    }
                                }
                                else -> Unit
                            }
                        }
                        isTouchingRope = false
                    }
                }
                .testTag("belay_rope_strip")
        )

        // 4. Minimal Top Controls ONLY (no descriptive status banner or SCHLAPPSEIL bar!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 10.dp, top = 6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = SlateDeep.copy(alpha = 0.76f)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("belay_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateDeep.copy(alpha = 0.76f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Text(
                    text = "$fallsDone / 2",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (fallsDone >= 2) GripExcellent else CarabinerGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Failed Card (released rope during fall -> Bodensturz!)
        if (phase == BelayExamPhase.FAILED) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateSurface.copy(alpha = 0.97f),
                border = BorderStroke(1.5.dp, GripOverhang),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(58.dp).clip(CircleShape).background(GripOverhang.copy(alpha = 0.22f))
                    ) {
                        Icon(Icons.Filled.WarningAmber, null, tint = GripOverhang, modifier = Modifier.size(32.dp))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("BODENSTURZ!", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = ChalkWhite, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Im Sturz musst du das Bremsseil sofort festhalten — sonst rutscht es unhaltbar durch!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { restartExam() },
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("belay_retry_button")
                    ) {
                        Icon(Icons.Filled.Refresh, null, tint = ChalkWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nochmal versuchen", color = ChalkWhite)
                    }
                }
            }
        }

        // Passed Card
        if (phase == BelayExamPhase.PASSED) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateSurface.copy(alpha = 0.97f),
                border = BorderStroke(1.5.dp, GripExcellent),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(62.dp).clip(CircleShape).background(GripExcellent.copy(alpha = 0.22f))
                    ) {
                        Icon(Icons.Filled.VerifiedUser, null, tint = GripExcellent, modifier = Modifier.size(34.dp))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("PRÜFUNG 1 BESTANDEN!", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = ChalkWhite, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Sichern mit dem Mammut Smart gemeistert!\n+2,0 Mut · +2,5 Konzentration",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = GripExcellent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("belay_done_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, tint = SlateDeep, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Zu den Lizenzen", color = SlateDeep, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/**
 * Semi-transparent vertical braided climbing rope swipe strip along the right screen edge.
 */
@Composable
private fun RopeSwipeStrip(
    scrollOffset: Float,
    isTouching: Boolean,
    isFallDanger: Boolean,
    isShortRoped: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = when {
            isFallDanger -> Color(0xFF7A1916).copy(alpha = 0.56f)
            isShortRoped -> Color(0xFF5A1A1A).copy(alpha = 0.48f)
            else -> SlateDeep.copy(alpha = if (isTouching) 0.50f else 0.36f)
        },
        border = BorderStroke(
            width = if (isTouching || isFallDanger) 2.5.dp else 1.5.dp,
            color = when {
                isFallDanger -> GripOverhang
                isShortRoped -> Color(0xFFE05248).copy(alpha = 0.78f)
                isTouching -> GripExcellent
                else -> Color.White.copy(alpha = 0.32f)
            }
        ),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 22.dp)) {
                val cx = size.width * 0.5f
                val ropeW = 28f
                drawLine(Color.Black.copy(alpha = 0.38f), Offset(cx + 3f, 0f), Offset(cx + 3f, size.height), ropeW + 6f, StrokeCap.Round)
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF9C221A), Color(0xFFD63228), Color(0xFFFF6856), Color(0xFFA8251C)),
                        startX = cx - ropeW * 0.5f,
                        endX = cx + ropeW * 0.5f
                    ),
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = ropeW,
                    cap = StrokeCap.Round
                )

                // Braided diamond sheath weave matching Bild 2 red/black rope!
                val pitch = 28f
                val phase = ((scrollOffset % pitch) + pitch) % pitch
                var y = phase - pitch
                while (y < size.height + pitch) {
                    drawLine(
                        color = Color(0xFF1F2227).copy(alpha = 0.68f),
                        start = Offset(cx - ropeW * 0.46f, y),
                        end = Offset(cx + ropeW * 0.46f, y + 14f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFF1F2227).copy(alpha = 0.42f),
                        start = Offset(cx + ropeW * 0.46f, y + 12f),
                        end = Offset(cx - ropeW * 0.46f, y + 26f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFFFFD8C2).copy(alpha = 0.35f),
                        start = Offset(cx + ropeW * 0.42f, y + 5f),
                        end = Offset(cx - ropeW * 0.42f, y + 18f),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                    y += pitch
                }
                // Subtle red veil tint on the rope strip when short-roped
                if (isShortRoped) {
                    drawLine(Color(0xFFFF382E).copy(alpha = 0.28f), Offset(cx, 0f), Offset(cx, size.height), ropeW + 18f, StrokeCap.Round)
                }
            }

            Text(
                text = "↑",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                color = ChalkWhite.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
            )
            Text(
                text = "↓",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                color = ChalkWhite.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
            )
        }
    }
}

/**
 * Detailed First-Person Perspective foreground view of the player's own hands
 * operating a Mammut Smart assisted-braking belay device + HMS carabiner.
 */
@Composable
private fun MammutSmartFpvOverlay(
    belayerAppearance: com.example.model.CharacterAppearance,
    ropeScrollOffset: Float,
    isTouchingRope: Boolean,
    smartLocked: Boolean,
    isSlipping: Boolean,
    isShortRoped: Boolean,
    swipeVelocity: Float,
    modifier: Modifier = Modifier
) {
    val skin = Color(belayerAppearance.skinR, belayerAppearance.skinG, belayerAppearance.skinB)
    val sleeve = Color(belayerAppearance.shirtR, belayerAppearance.shirtG, belayerAppearance.shirtB)

    Canvas(modifier = modifier) {
        val cx = size.width * 0.42f
        val devY = size.height * 0.48f + (if (smartLocked) 14f else 0f)
        val handShiftY = (swipeVelocity * 0.45f).coerceIn(-22f, 24f)

        if (isSlipping) {
            drawCircle(GripOverhang.copy(alpha = 0.45f), 84f, Offset(cx, devY))
        } else if (isShortRoped) {
            drawLine(Color(0xFFFF382E).copy(alpha = 0.24f), Offset(cx - 10f, -60f), Offset(cx - 4f, devY - 12f), 34f, StrokeCap.Round)
        }

        // Climber's live rope strand coming up into the Mammut Smart
        drawLine(Color(0xFFD63228), Offset(cx - 10f, -60f), Offset(cx - 4f, devY - 12f), 16f, StrokeCap.Round)
        // Brake strand leaving down to the right brake hand
        val brakeHandX = cx + 106f
        val brakeHandY = devY + (if (smartLocked) 78f else if (isTouchingRope) 46f else 18f) + handShiftY
        drawLine(Color(0xFFB82A22), Offset(cx + 20f, devY + 18f), Offset(brakeHandX, brakeHandY + 12f), 16f, StrokeCap.Round)
        val p = ((ropeScrollOffset % 24f) + 24f) % 24f
        drawCircle(Color(0xFF1E2228).copy(alpha = 0.65f), 4f, Offset(cx + 42f + p * 0.4f, devY + 26f + p * 0.25f))

        // Belayer harness tie-in loop + Steel HMS Locking Carabiner
        drawRoundRect(Color(0xFF1A1E24), Offset(cx - 64f, size.height - 26f), Size(128f, 34f), CornerRadius(12f, 12f))
        drawOval(
            color = Color(0xFFCFD6DC),
            topLeft = Offset(cx - 26f, devY + 16f),
            size = Size(52f, 70f),
            style = Stroke(width = 11f)
        )
        drawRect(CarabinerGold, Offset(cx + 18f, devY + 36f), Size(14f, 24f))

        // Detailed Mammut Smart Assisted-Braking Device Body
        val tilt = if (smartLocked) -18f else 0f
        val bodyPath = Path().apply {
            moveTo(cx - 44f, devY + 22f + tilt * 0.4f)
            lineTo(cx - 24f, devY - 46f)
            lineTo(cx + 22f, devY - 38f)
            lineTo(cx + 58f, devY - 22f)
            lineTo(cx + 52f, devY + 8f)
            lineTo(cx + 18f, devY + 28f)
            close()
        }
        drawPath(bodyPath, Color(0xFF2F343C))
        drawPath(bodyPath, Color(0xFF181B20), style = Stroke(width = 4f))
        val orangePlate = Path().apply {
            moveTo(cx - 22f, devY - 32f)
            lineTo(cx + 18f, devY - 26f)
            lineTo(cx + 12f, devY + 14f)
            lineTo(cx - 28f, devY + 12f)
            close()
        }
        drawPath(orangePlate, SafetyOrange)
        drawRoundRect(
            color = Color(0xFF15181C),
            topLeft = Offset(cx - 12f, devY - 20f),
            size = Size(20f, 34f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawCircle(Color(0xFFD8DEE4), 6.5f, Offset(cx - 2f, devY + 18f))

        // Left Guide Hand & Right Brake Hand
        drawLine(sleeve, Offset(cx - 175f, size.height + 24f), Offset(cx - 98f, devY + 42f), 42f, StrokeCap.Round)
        drawLine(skin, Offset(cx - 98f, devY + 42f), Offset(cx - 42f, devY + 4f), 30f, StrokeCap.Round)
        drawCircle(skin, 22f, Offset(cx - 38f, devY - 4f))

        drawLine(sleeve, Offset(brakeHandX + 122f, size.height + 26f), Offset(brakeHandX + 54f, brakeHandY + 44f), 42f, StrokeCap.Round)
        drawLine(skin, Offset(brakeHandX + 54f, brakeHandY + 44f), Offset(brakeHandX + 8f, brakeHandY + 8f), 32f, StrokeCap.Round)
        drawCircle(skin, 25f, Offset(brakeHandX, brakeHandY))
        drawCircle(
            color = when {
                isSlipping -> GripOverhang
                smartLocked -> GripExcellent
                isTouchingRope -> CarabinerGold
                else -> Color.White.copy(alpha = 0.25f)
            },
            radius = 29f,
            center = Offset(brakeHandX, brakeHandY),
            style = Stroke(width = 5f)
        )
    }
}
