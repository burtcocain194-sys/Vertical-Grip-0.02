package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Water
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.IndoorRoutes
import com.example.engine3d.EnvironmentRenderer
import com.example.engine3d.RenderOverlayState
import com.example.engine3d.RockSurfaceField
import com.example.model.CareerLevelDef
import com.example.model.CharacterVisualProfile
import com.example.model.ClimbPhase
import com.example.model.ClimbingEvent
import com.example.model.EnvironmentTheme
import com.example.model.LimbType
import com.example.model.PhysicsSnapshot
import com.example.model.Vec2
import com.example.ui.formatClimbTime
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.roundToInt

@Composable
fun ClimbingGameScreen(
    surfaceField: RockSurfaceField,
    snapshot: PhysicsSnapshot,
    events: SharedFlow<ClimbingEvent>,
    isNewBest: Boolean,
    showFirstTip: Boolean,
    showGripHeatmap: Boolean,
    orbitYawDeg: Float,
    orbitPitchDeg: Float,
    careerLevel: CareerLevelDef?,
    characterVisual: CharacterVisualProfile?,
    onPhysicsStep: (Float) -> PhysicsSnapshot,
    onJoystickDragStart: (LimbType) -> Unit,
    onJoystickDrag: (LimbType, Vec2) -> Unit,
    onJoystickRelease: (LimbType) -> Unit,
    onJoystickShakeOut: (LimbType, Boolean) -> Unit,
    onCancelRopeClip: () -> Unit,
    onToggleGripHeatmap: () -> Unit,
    onOrbitDrag: (Float, Float) -> Unit,
    onResetOrbit: () -> Unit,
    onDismissFirstTip: () -> Unit,
    onResumeFromBolt: () -> Unit,
    onRestart: () -> Unit,
    onNextRoute: () -> Unit,
    onBack: () -> Unit,
    onOpenGuide: () -> Unit
) {
    BackHandler(onBack = onBack)

    val haptic = LocalHapticFeedback.current

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is ClimbingEvent.HoldGrabbed -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                is ClimbingEvent.ShakeStarted -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                is ClimbingEvent.BoltClipped -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                is ClimbingEvent.LimbSlipped,
                ClimbingEvent.FallStarted -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ClimbingEvent.SummitReached -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                else -> Unit
            }
        }
    }

    val overlayState = RenderOverlayState(
        snapshot = snapshot,
        showHeatmap = showGripHeatmap,
        brushActive = false,
        orbitYawDeg = orbitYawDeg,
        orbitPitchDeg = orbitPitchDeg,
        characterVisual = characterVisual
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Real OpenGL ES 3.0 3D World Engine (physics runs directly on GL vsync)
        ClimbingGLView(
            surfaceField = surfaceField,
            overlayState = overlayState,
            onPhysicsStep = onPhysicsStep,
            onOrbitDrag = onOrbitDrag,
            onResetOrbit = onResetOrbit,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Clean Broadcast Telemetry Header (NO Pinsel button, NO Camera View button!)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateDeep.copy(alpha = 0.84f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("game_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = ChalkWhite
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = (careerLevel?.title ?: snapshot.route.name).uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (careerLevel != null) CarabinerGold else SafetyOrange
                            ) {
                                Text(
                                    text = if (careerLevel != null) "L${careerLevel.levelNumber}" else snapshot.route.grade,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (careerLevel != null) SlateDeep else ChalkWhite,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinearProgressIndicator(
                                progress = { snapshot.progressFraction },
                                color = CarabinerGold,
                                trackColor = ChalkWhite.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${snapshot.altitudeMeters.roundToInt()}/${snapshot.route.anchorBolt.y.roundToInt()}m · ${formatClimbTime(snapshot.elapsedMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SandMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = onRestart,
                        modifier = Modifier.testTag("game_restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.cd_restart), tint = ChalkWhite)
                    }

                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.testTag("game_guide_button")
                    ) {
                        Icon(Icons.Filled.HelpOutline, stringResource(R.string.cd_guide), tint = ChalkWhite)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val slopeColor = when {
                    snapshot.surfaceSlopeDegrees >= 106 -> GripOverhang
                    snapshot.surfaceSlopeDegrees >= 96 -> GripModerate
                    else -> GripExcellent
                }
                val clippedIntermediate = snapshot.route.bolts.count { !it.isAnchor && it.id in snapshot.clippedBoltIds }
                val totalIntermediate = snapshot.route.bolts.count { !it.isAnchor }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateDeep.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (snapshot.environmentTheme == EnvironmentTheme.PLAYGROUND_PYRAMID) {
                                "SEILNETZ"
                            } else {
                                "${snapshot.surfaceSlopeDegrees}°"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = slopeColor
                        )
                        if (snapshot.hasClippingUI && totalIntermediate > 0) {
                            Text("  ·  EXEN $clippedIntermediate/$totalIntermediate", style = MaterialTheme.typography.labelSmall, color = SandMuted)
                        }
                        if (snapshot.activeIndoorRouteId != null) {
                            val rDef = IndoorRoutes.byId(snapshot.activeIndoorRouteId)
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(rDef.hex))
                            )
                            Text(" ${rDef.name} (${rDef.uiaaGrade})", style = MaterialTheme.typography.labelSmall, color = ChalkWhite)
                        }
                        Text(
                            text = "  ·  ${orbitPitchDeg.roundToInt()}° / ${orbitYawDeg.roundToInt()}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = SandMuted
                        )
                    }
                }

                // Show Grip Heatmap Analysis only on natural rock cliff themes (NO Pinsel, NO Camera View buttons!)
                if (snapshot.environmentTheme != EnvironmentTheme.PLAYGROUND_PYRAMID &&
                    !EnvironmentRenderer.isIndoor(snapshot.environmentTheme)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (showGripHeatmap) GripExcellent.copy(alpha = 0.90f) else SlateDeep.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, if (showGripHeatmap) GripExcellent else Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleGripHeatmap)
                            .testTag("tool_analysis_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Filled.Layers, stringResource(R.string.tool_analysis), tint = if (showGripHeatmap) SlateDeep else ChalkWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tool_analysis), style = MaterialTheme.typography.labelSmall, color = if (showGripHeatmap) SlateDeep else ChalkWhite)
                        }
                    }
                }
            }
        }

        // Subtle live target surface grip pill while dragging a hand/foot
        val featureName = snapshot.activeDragFeatureName
        val gripPct = snapshot.activeDragGripPct
        val rcTop = snapshot.ropeClip
        if (snapshot.phase == ClimbPhase.CLIMBING && !rcTop.isHoldingRope && snapshot.isHangingFromRope) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 112.dp)
                    .testTag("hanging_status_pill")
            ) {
                Text(
                    text = if (snapshot.wallSwingOffset > 0.45f) {
                        "Im Seil gesichert · schwingt zur Wand..."
                    } else {
                        "Im Seil gesichert (kaum Kraft) · ruhig greifen"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = CarabinerGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.isStandingOnGround) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateDeep.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, GripExcellent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 112.dp)
                    .testTag("ground_start_pill")
            ) {
                Text(
                    text = "Auf festem Boden · Hände & Füße an den Fels",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChalkWhite,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        } else if (featureName != null && gripPct != null && snapshot.phase == ClimbPhase.CLIMBING && snapshot.environmentTheme != EnvironmentTheme.PLAYGROUND_PYRAMID) {
            val gCol = when {
                gripPct >= 72 -> GripExcellent
                gripPct >= 48 -> GripModerate
                else -> GripOverhang
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateDeep.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, gCol.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 112.dp)
            ) {
                Text(
                    text = "$featureName · GRIP $gripPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = gCol,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Subtle pulsing strain/pump edge vignette while clipping with fatigued supporting limbs!
        if (snapshot.phase == ClimbPhase.CLIMBING && rcTop.isHoldingRope && rcTop.clipTremorFactor > 0.35f) {
            val vigAlpha = ((rcTop.clipTremorFactor - 0.35f) * 0.42f).coerceIn(0f, 0.28f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(Color.Transparent, GripOverhang.copy(alpha = vigAlpha)),
                            radius = 900f
                        )
                    )
            )
        }

        // Top-Rope 1.0s hold progress pill when touching the top hold!
        if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.isTopRope && snapshot.topHoldProgress > 0f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateDeep.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, CarabinerGold),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 148.dp)
                    .testTag("toprope_hold_pill")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "TOP HALTEN ${(snapshot.topHoldProgress * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = CarabinerGold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { snapshot.topHoldProgress },
                        color = GripExcellent,
                        trackColor = ChalkWhite.copy(alpha = 0.18f),
                        modifier = Modifier
                            .width(128.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // Animated Arc/Hook Clipping Tutorial Overlay for Level 4 first 2 quickdraws!
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.CLIMBING &&
                snapshot.hasClippingUI &&
                snapshot.showClipTutorialOverlay &&
                (snapshot.ropeClip.canGrabRope || snapshot.ropeClip.isHoldingRope),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 80.dp)
        ) {
            ClipArcTutorialOverlay(isHoldingRope = snapshot.ropeClip.isHoldingRope)
        }

        // 3. Lower Ergonomic Stacked Control Deck (LH above LF, RH above RF)
        if (snapshot.phase == ClimbPhase.CLIMBING) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                // Left Stack: LH directly above LF
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    LimbJoystick(
                        limbType = LimbType.LEFT_HAND,
                        limbState = snapshot.limbs[LimbType.LEFT_HAND],
                        onDragStart = { onJoystickDragStart(LimbType.LEFT_HAND) },
                        onDrag = { onJoystickDrag(LimbType.LEFT_HAND, it) },
                        onRelease = { onJoystickRelease(LimbType.LEFT_HAND) },
                        onShakeOut = { onJoystickShakeOut(LimbType.LEFT_HAND, it) },
                        joystickSize = 104.dp,
                        isClipping = rcTop.isHoldingRope
                    )
                    LimbJoystick(
                        limbType = LimbType.LEFT_FOOT,
                        limbState = snapshot.limbs[LimbType.LEFT_FOOT],
                        onDragStart = { onJoystickDragStart(LimbType.LEFT_FOOT) },
                        onDrag = { onJoystickDrag(LimbType.LEFT_FOOT, it) },
                        onRelease = { onJoystickRelease(LimbType.LEFT_FOOT) },
                        onShakeOut = { onJoystickShakeOut(LimbType.LEFT_FOOT, it) },
                        joystickSize = 104.dp
                    )
                }

                // Center: Optional Abbrechen button while clipping + compact SPANNUNG telemetry pill
                val tensionPct = (snapshot.coreTension * 100f).roundToInt()
                val showCancelClipBtn = snapshot.hasClippingUI && !snapshot.isTopRope && rcTop.isHoldingRope
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    if (showCancelClipBtn) {
                        OutlinedButton(
                            onClick = onCancelRopeClip,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, GripOverhang.copy(alpha = 0.85f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SlateDeep.copy(alpha = 0.88f),
                                contentColor = ChalkWhite
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cancel_clip_button")
                        ) {
                            Text(
                                text = "Abbrechen",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if (!rcTop.isHoldingRope) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SlateDeep.copy(alpha = 0.84f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = "SPANNUNG $tensionPct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = if (tensionPct >= 60) GripExcellent else GripOverhang,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Right Stack: RH directly above RF
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    LimbJoystick(
                        limbType = LimbType.RIGHT_HAND,
                        limbState = snapshot.limbs[LimbType.RIGHT_HAND],
                        onDragStart = { onJoystickDragStart(LimbType.RIGHT_HAND) },
                        onDrag = { onJoystickDrag(LimbType.RIGHT_HAND, it) },
                        onRelease = { onJoystickRelease(LimbType.RIGHT_HAND) },
                        onShakeOut = { onJoystickShakeOut(LimbType.RIGHT_HAND, it) },
                        joystickSize = 104.dp,
                        isClipping = rcTop.isHoldingRope
                    )
                    LimbJoystick(
                        limbType = LimbType.RIGHT_FOOT,
                        limbState = snapshot.limbs[LimbType.RIGHT_FOOT],
                        onDragStart = { onJoystickDragStart(LimbType.RIGHT_FOOT) },
                        onDrag = { onJoystickDrag(LimbType.RIGHT_FOOT, it) },
                        onRelease = { onJoystickRelease(LimbType.RIGHT_FOOT) },
                        onShakeOut = { onJoystickShakeOut(LimbType.RIGHT_FOOT, it) },
                        joystickSize = 104.dp
                    )
                }
            }
        }

        // First-climb compact hint pill
        AnimatedVisibility(
            visible = showFirstTip && snapshot.phase == ClimbPhase.CLIMBING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 152.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onDismissFirstTip)
                    .testTag("first_climb_tip")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Hand/Fuß ziehen · Mittig wischen für Kamera (2× Tippen = Reset)", style = MaterialTheme.typography.labelSmall, color = ChalkWhite, textAlign = TextAlign.Center)
                    if (snapshot.hasClippingUI) {
                        Text("An Exen: Zügig über das Seil unterhalb wischen → Seilspitze in den Schnapper", style = MaterialTheme.typography.labelSmall, color = CarabinerGold, textAlign = TextAlign.Center)
                    } else if (snapshot.environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE) {
                        Text("Suche Kanten im Fels und erreiche den Vorsprung!", style = MaterialTheme.typography.labelSmall, color = CarabinerGold)
                    }
                }
            }
        }

        // 4. Caught on Rope / Fell in Water Overlay Card
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.CAUGHT_ON_ROPE,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val isWater = snapshot.fellInWater || snapshot.environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 12.dp,
                modifier = Modifier.padding(horizontal = 28.dp).fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background((if (isWater) Color(0xFF1A96B8) else GripOverhang).copy(alpha = 0.22f))
                    ) {
                        Icon(
                            if (isWater) Icons.Filled.Water else Icons.Filled.WarningAmber,
                            null,
                            tint = if (isWater) Color(0xFF42C5E8) else GripOverhang,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isWater) "Platsch! Ins Meer!" else stringResource(R.string.fallen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChalkWhite
                    )
                    Text(
                        text = if (isWater) "Kein Problem — schwimm zurück an den Fels und versuch es nochmal!" else stringResource(R.string.fallen_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    if (snapshot.hasRope) {
                        Button(
                            onClick = onResumeFromBolt,
                            colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("resume_bolt_button")
                        ) {
                            Text(stringResource(R.string.continue_climbing), style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallen_restart_button")
                    ) {
                        Text(if (isWater) "Nochmal klettern" else stringResource(R.string.restart_route), color = ChalkWhite)
                    }
                }
            }
        }

        // 5. Summit / Career Milestone Overlay Card (Eltern-Lob, Water Jump, Vorstieg-Schein, etc.)
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.SUMMIT,
            enter = fadeIn() + scaleIn(initialScale = 0.90f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateSurface.copy(alpha = 0.97f),
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 14.dp,
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp).clip(CircleShape).background(CarabinerGold.copy(alpha = 0.22f))) {
                        Icon(
                            if (snapshot.environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE) Icons.Filled.Water else Icons.Filled.EmojiEvents,
                            null,
                            tint = CarabinerGold,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (isNewBest || careerLevel != null) {
                        Surface(shape = RoundedCornerShape(6.dp), color = CarabinerGold) {
                            Text(
                                text = if (careerLevel != null) "LEVEL ${careerLevel.levelNumber} GESCHAFFT · +2,8 SKILLS" else stringResource(R.string.new_best),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SlateDeep,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = careerLevel?.completionTitle ?: stringResource(R.string.summit_reached),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChalkWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = careerLevel?.completionMessage ?: "${snapshot.route.name} · ${snapshot.route.grade}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SlateDeep).padding(vertical = 14.dp)
                    ) {
                        SummitStat(stringResource(R.string.label_time), formatClimbTime(snapshot.elapsedMs))
                        SummitStat(stringResource(R.string.label_falls), snapshot.falls.toString())
                        SummitStat("Energie", "${snapshot.averageStamina.roundToInt()}%")
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onNextRoute,
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("summit_next_route_button")
                    ) {
                        Text(
                            text = when {
                                careerLevel != null && careerLevel.levelNumber < 5 -> "Nächstes Karriere-Level"
                                careerLevel != null -> "Zur Karriere-Übersicht"
                                else -> stringResource(R.string.next_route)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onRestart,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("summit_restart_button")
                        ) {
                            Text(stringResource(R.string.restart_route), color = ChalkWhite)
                        }
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("summit_routes_button")
                        ) {
                            Text("Zurück", color = ChalkWhite)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipArcTutorialOverlay(isHoldingRope: Boolean) {
    val transition = rememberInfiniteTransition(label = "clip_arc")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "arc_progress"
    )
    // Completely transparent overlay so the 3D wall and Exe stay 100% visible!
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SlateDeep.copy(alpha = 0.52f),
            border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.65f))
        ) {
            Text(
                text = if (!isHoldingRope) "1. Hand über das Seil unter dir ziehen" else "2. Präzise durch den Schnapper führen!",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = CarabinerGold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(modifier = Modifier.size(width = 188.dp, height = 96.dp)) {
            val start = Offset(size.width * 0.20f, size.height * 0.84f)
            val ctrl = Offset(size.width * 0.88f, size.height * 0.56f)
            val end = Offset(size.width * 0.52f, size.height * 0.14f)

            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
            }
            // Subtle dark outline underneath for readability over bright rock/holds with ZERO card background
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.42f),
                style = Stroke(width = 9f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 11f)))
            )
            drawPath(
                path = path,
                color = ChalkWhite.copy(alpha = 0.88f),
                style = Stroke(width = 4.5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 11f)))
            )
            // Exe target ring with subtle contrast halo
            drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 17f, center = end, style = Stroke(width = 7f))
            drawCircle(color = CarabinerGold, radius = 17f, center = end, style = Stroke(width = 3.5f))

            // Animated hand-with-rope dot following the curved hook path
            val inv = 1f - t
            val px = inv * inv * start.x + 2f * inv * t * ctrl.x + t * t * end.x
            val py = inv * inv * start.y + 2f * inv * t * ctrl.y + t * t * end.y
            drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 15f, center = Offset(px, py))
            drawCircle(color = SafetyOrange, radius = 12.5f, center = Offset(px, py))
            drawCircle(color = ChalkWhite, radius = 5f, center = Offset(px, py))
        }
    }
}

@Composable
private fun SummitStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = ChalkWhite)
        Text(label, style = MaterialTheme.typography.labelSmall, color = SandMuted)
    }
}
