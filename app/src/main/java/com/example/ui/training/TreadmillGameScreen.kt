package com.example.ui.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CharacterVisualProfile
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateDeep
import kotlin.math.roundToInt

/**
 * Treadmill Endurance Minigame (Ausdauer):
 * - Top-down view showing the EXACT selected character's shoes & legs running on the moving belt.
 * - Multi-touch finger walking/running directly ON the belt itself (left half = left foot, right half = right foot)!
 * - Live Heart Rate (BPM): 140-170 optimal zone develops Ausdauer; >= 190 auto-aborts.
 */
@Composable
fun TreadmillGameScreen(
    ausdauerSkill: Float,
    characterVisual: CharacterVisualProfile,
    onFinish: (gainXp: Float, summary: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var speedKmh by remember { mutableFloatStateOf(9.5f) }
    var bpm by remember { mutableFloatStateOf(112f) }
    var beltOffset by remember { mutableFloatStateOf(0f) }
    var leftFootY by remember { mutableFloatStateOf(0f) }
    var rightFootY by remember { mutableFloatStateOf(0.8f) }
    var expectLeft by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var optimalZoneSec by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(false) }

    val fatigueResist = (0.72f + (ausdauerSkill / 100f) * 0.58f).coerceIn(0.72f, 1.30f)

    LaunchedEffect(finished) {
        if (finished) return@LaunchedEffect
        var lastNanos = 0L
        while (!finished) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceIn(0.001f, 0.04f)
                lastNanos = nanos
                elapsedSec += dt
                beltOffset = (beltOffset + speedKmh * 42f * dt) % 80f

                val drift = (speedKmh * 0.055f + (elapsedSec * 0.004f / fatigueResist)) * dt
                leftFootY = (leftFootY + drift).coerceIn(0f, 1f)
                rightFootY = (rightFootY + drift).coerceIn(0f, 1f)

                val targetBpm = 88f + speedKmh * 6.8f + (elapsedSec * 0.42f / fatigueResist)
                bpm += (targetBpm - bpm) * (dt * 0.55f).coerceAtMost(1f)

                if (bpm in 140f..170f) optimalZoneSec += dt

                if (bpm >= 190f) {
                    finished = true
                    val gain = (optimalZoneSec * 0.16f).coerceIn(0f, 4.5f)
                    onFinish(gain, "Puls 190 erreicht — Abbruch! Optimalzone: ${"%.0f".format(optimalZoneSec)} s")
                }
            }
        }
    }

    fun stepFoot(isLeft: Boolean) {
        if (finished) return
        val sluggishness = (1.0f - (elapsedSec / (90f * fatigueResist))).coerceIn(0.58f, 1.0f)
        val strideBonus = if (expectLeft == isLeft) 0.48f * sluggishness else 0.22f * sluggishness
        if (isLeft) {
            leftFootY = (leftFootY - strideBonus).coerceIn(0f, 1f)
            expectLeft = false
        } else {
            rightFootY = (rightFootY - strideBonus).coerceIn(0f, 1f)
            expectLeft = true
        }
        bpm = (bpm + 0.65f).coerceAtMost(195f)
    }

    val app = characterVisual.appearance
    val shoeBaseColor = Color(app.shoeR, app.shoeG, app.shoeB)
    val pantColor = Color(app.pantsR, app.pantsG, app.pantsB)

    val bpmInt = bpm.roundToInt()
    val hrColor = when {
        bpmInt >= 180 -> GripOverhang
        bpmInt in 140..170 -> GripExcellent
        bpmInt >= 120 -> GripModerate
        else -> SandMuted
    }
    val hrStatus = when {
        bpmInt >= 180 -> "WARNUNG: KURZ VOR 190!"
        bpmInt in 140..170 -> "PERFEKTE ZONE (140–170)"
        bpmInt >= 120 -> "Etwas schneller laufen"
        else -> "Unter 120 — kein Skill-Gewinn"
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF15191D))) {
        // Top-down treadmill belt & EXACT selected character's shoes with direct multi-touch finger running!
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(finished) {
                    if (finished) return@pointerInput
                    awaitPointerScopeLoop@ awaitPointerEventScope {
                        val pointerAccumY = mutableMapOf<PointerId, Float>()
                        while (true) {
                            val event = awaitPointerEvent()
                            val midX = size.width * 0.5f
                            for (change in event.changes) {
                                if (change.pressed) {
                                    val dy = change.position.y - change.previousPosition.y
                                    if (dy > 0f) {
                                        val acc = (pointerAccumY[change.id] ?: 0f) + dy
                                        if (acc >= 38f) {
                                            pointerAccumY[change.id] = 0f
                                            stepFoot(isLeft = change.position.x < midX)
                                        } else {
                                            pointerAccumY[change.id] = acc
                                        }
                                    }
                                    change.consume()
                                } else {
                                    pointerAccumY.remove(change.id)
                                }
                            }
                        }
                    }
                }
                .testTag("treadmill_belt_surface")
        ) {
            val w = size.width
            val h = size.height
            val beltW = w * 0.68f
            val beltLeft = (w - beltW) * 0.5f

            // Low-poly indoor gym floor tiles around treadmill matching Bild 2 hall floor mat!
            drawRect(Color(0xFF23282F), Offset(0f, 0f), Size(w, h))
            val tileStep = 140f
            var fy = 0f
            while (fy < h) {
                drawLine(Color(0xFF14181D), Offset(0f, fy), Offset(w, fy), 3f)
                fy += tileStep
            }
            var fx = 0f
            while (fx < w) {
                drawLine(Color(0xFF14181D), Offset(fx, 0f), Offset(fx, h), 3f)
                fx += tileStep
            }

            // Treadmill deck rails
            drawRect(Color(0xFF343B43), Offset(beltLeft - 24f, 0f), Size(beltW + 48f, h))
            drawLine(Color(0xFFE06B24).copy(alpha = 0.72f), Offset(beltLeft - 12f, 0f), Offset(beltLeft - 12f, h), 5f)
            drawLine(Color(0xFFE06B24).copy(alpha = 0.72f), Offset(beltLeft + beltW + 12f, 0f), Offset(beltLeft + beltW + 12f, h), 5f)
            // Running rubber belt with subtle textured tread stripes
            drawRect(Color(0xFF1B2025), Offset(beltLeft, 0f), Size(beltW, h))
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), 3f)

            var sy = -80f + beltOffset
            while (sy < h + 80f) {
                drawLine(Color(0xFF2B3238), Offset(beltLeft, sy), Offset(beltLeft + beltW, sy), 6f)
                drawLine(Color(0xFF121619), Offset(beltLeft, sy + 4f), Offset(beltLeft + beltW, sy + 4f), 2f)
                sy += 80f
            }

            // Selected character's legs & faceted boots matching LowPolyCharacterRenderer
            val shoeW = beltW * 0.28f
            val shoeH = 148f
            val lx = beltLeft + beltW * 0.25f - shoeW * 0.5f
            val rx = beltLeft + beltW * 0.75f - shoeW * 0.5f
            val ly = h * 0.32f + leftFootY * h * 0.28f
            val ry = h * 0.32f + rightFootY * h * 0.28f

            val leftActive = expectLeft && !finished
            val rightActive = !expectLeft && !finished

            // Subtle calves / pants behind heels
            drawRoundRect(pantColor, Offset(lx + shoeW * 0.16f, ly + shoeH * 0.52f), Size(shoeW * 0.68f, 92f), CornerRadius(14f, 14f))
            drawRoundRect(pantColor, Offset(rx + shoeW * 0.16f, ry + shoeH * 0.52f), Size(shoeW * 0.68f, 92f), CornerRadius(14f, 14f))

            // Chunky dark rubber boot soles + upper shoe body
            drawRoundRect(Color(0xFF0E1012), Offset(lx - 4f, ly - 4f), Size(shoeW + 8f, shoeH + 8f), CornerRadius(24f, 24f))
            drawRoundRect(Color(0xFF0E1012), Offset(rx - 4f, ry - 4f), Size(shoeW + 8f, shoeH + 8f), CornerRadius(24f, 24f))
            drawRoundRect(
                color = if (leftActive) shoeBaseColor else shoeBaseColor.copy(alpha = 0.60f),
                topLeft = Offset(lx, ly),
                size = Size(shoeW, shoeH),
                cornerRadius = CornerRadius(20f, 20f)
            )
            drawRoundRect(
                color = if (rightActive) shoeBaseColor else shoeBaseColor.copy(alpha = 0.60f),
                topLeft = Offset(rx, ry),
                size = Size(shoeW, shoeH),
                cornerRadius = CornerRadius(20f, 20f)
            )
            // Toe rand accent stripes
            drawRoundRect(Color(0xFF20242A), Offset(lx + 8f, ly + 8f), Size(shoeW - 16f, 28f), CornerRadius(10f, 10f))
            drawRoundRect(Color(0xFF20242A), Offset(rx + 8f, ry + 8f), Size(shoeW - 16f, 28f), CornerRadius(10f, 10f))
        }

        // Subtle instruction badge above belt
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SlateDeep.copy(alpha = 0.78f),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 260.dp)
        ) {
            Text(
                text = "Mit 2 Fingern abwechselnd ↓ über das Laufband wischen",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = ChalkWhite,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        // Top Live Heart-Rate HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("treadmill_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateDeep.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, hrColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Favorite, null, tint = hrColor, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("$bpmInt BPM", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = hrColor)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${"%.0f".format(elapsedSec)} s · Zone ${"%.0f".format(optimalZoneSec)} s", style = MaterialTheme.typography.labelSmall, color = ChalkWhite)
                            Text(hrStatus, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = hrColor)
                        }
                    }
                }
            }
        }

        // Bottom Speed Control & Finish Button
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SlateDeep.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("GESCHWINDIGKEIT", style = MaterialTheme.typography.labelSmall, color = SandMuted)
                    Text("${"%.1f".format(speedKmh)} km/h", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = CarabinerGold)
                }
                Slider(
                    value = speedKmh,
                    onValueChange = { speedKmh = it },
                    valueRange = 5.0f..16.0f,
                    colors = SliderDefaults.colors(thumbColor = CarabinerGold, activeTrackColor = CarabinerGold),
                    modifier = Modifier.testTag("treadmill_speed_slider")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        if (!finished) {
                            finished = true
                            val gain = if (optimalZoneSec >= 2f) (optimalZoneSec * 0.16f).coerceIn(0.3f, 4.5f) else 0f
                            val msg = if (gain > 0f) {
                                "Laufband beendet (${"%.0f".format(optimalZoneSec)} s in Zone)"
                            } else {
                                "Zu kurz oder Puls unter 120 — kein Skill-Gewinn"
                            }
                            onFinish(gain, msg)
                        }
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("treadmill_finish_button")
                ) {
                    Text("Training beenden & Ausdauer sichern", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
