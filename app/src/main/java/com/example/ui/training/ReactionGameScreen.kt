package com.example.ui.training

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CharacterVisualProfile
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Reaction Minigame (Konzentration):
 * Tap highlighted climbing targets across a 3x4 wall grid quickly to build focus skill!
 */
@Composable
fun ReactionGameScreen(
    characterName: String,
    characterVisual: CharacterVisualProfile,
    onFinish: (gainXp: Float, summary: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val totalRounds = 12
    var round by remember { mutableIntStateOf(0) }
    var activeIndex by remember { mutableIntStateOf(-1) }
    var roundStartMs by remember { mutableLongStateOf(0L) }
    var totalReactionMs by remember { mutableLongStateOf(0L) }
    var misses by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(round, finished) {
        if (finished || round >= totalRounds) return@LaunchedEffect
        activeIndex = -1
        delay((420L..900L).random())
        activeIndex = Random.nextInt(12)
        roundStartMs = System.currentTimeMillis()
    }

    fun handleTap(idx: Int) {
        if (finished || activeIndex < 0) return
        if (idx == activeIndex) {
            val delta = (System.currentTimeMillis() - roundStartMs).coerceIn(100L, 2500L)
            totalReactionMs += delta
            if (round + 1 >= totalRounds) {
                finished = true
                val avg = totalReactionMs / totalRounds
                val gain = ((1100f - avg) / 210f - misses * 0.25f).coerceIn(0.6f, 4.0f)
                onFinish(gain, "Reaktion: Ø $avg ms ($misses Fehler)")
            } else {
                round++
            }
        } else {
            misses++
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF3E4A56))) {
        // Unified low-poly triangulated indoor gym wall backdrop with M10 T-nut hole grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val panels = listOf(
                Triple(listOf(Offset(0f, 0f), Offset(w * 0.56f, 0f), Offset(w * 0.34f, h * 0.36f)), Color(0xFF9C8D76), 1f),
                Triple(listOf(Offset(w * 0.56f, 0f), Offset(w, 0f), Offset(w, h * 0.32f)), Color(0xFF4B6175), 1f),
                Triple(listOf(Offset(w * 0.56f, 0f), Offset(w, h * 0.32f), Offset(w * 0.34f, h * 0.36f)), Color(0xFF7B7060), 1f),
                Triple(listOf(Offset(0f, 0f), Offset(w * 0.34f, h * 0.36f), Offset(0f, h * 0.54f)), Color(0xFF5D6A5E), 1f),
                Triple(listOf(Offset(w * 0.34f, h * 0.36f), Offset(w, h * 0.32f), Offset(w * 0.72f, h * 0.72f)), Color(0xFF8C7E68), 1f),
                Triple(listOf(Offset(w, h * 0.32f), Offset(w, h), Offset(w * 0.72f, h * 0.72f)), Color(0xFF3B4E62), 1f),
                Triple(listOf(Offset(0f, h * 0.54f), Offset(w * 0.34f, h * 0.36f), Offset(w * 0.72f, h * 0.72f)), Color(0xFF4E6070), 1f),
                Triple(listOf(Offset(0f, h * 0.54f), Offset(w * 0.72f, h * 0.72f), Offset(0f, h)), Color(0xFF6B6356), 1f),
                Triple(listOf(Offset(0f, h), Offset(w * 0.72f, h * 0.72f), Offset(w, h)), Color(0xFF535D53), 1f)
            )
            for ((pts, col, _) in panels) {
                val p = Path().apply {
                    moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y); close()
                }
                drawPath(p, col)
                drawPath(p, Color(0xFF1D2228).copy(alpha = 0.45f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
            }
            // Subtle M10 T-nut hole grid matching Bild 2 top-left!
            val step = 64f
            var gy = 36f
            var row = 0
            while (gy < h) {
                var gx = if (row % 2 == 0) 32f else 64f
                while (gx < w) {
                    drawCircle(Color(0xFF181B20).copy(alpha = 0.38f), radius = 4.5f, center = Offset(gx, gy))
                    gx += step
                }
                gy += step
                row++
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
        ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("reaction_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("REAKTIONSSPIEL", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = ChalkWhite)
                Text("$characterName · Runde ${minOf(round + 1, totalRounds)}/$totalRounds · Fehler: $misses", style = MaterialTheme.typography.labelSmall, color = SandMuted)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(characterVisual.appearance.accentHex))
            ) {
                Text(characterName.take(1), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ChalkWhite)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Tippe den leuchtenden Griff so schnell wie möglich an!",
            style = MaterialTheme.typography.bodyMedium,
            color = CarabinerGold
        )
        Spacer(modifier = Modifier.height(18.dp))

        // 3 x 4 Reaction Hold Grid
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            for (r in 0 until 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        val isTarget = idx == activeIndex
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isTarget) SafetyOrange else Color(0xFF282E36).copy(alpha = 0.62f),
                            border = BorderStroke(
                                width = if (isTarget) 2.5.dp else 1.dp,
                                color = if (isTarget) CarabinerGold else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.1f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { handleTap(idx) }
                                .testTag("reaction_cell_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                // Low-poly faceted hold silhouette inside each cell
                                Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                                    val cx = size.width * 0.5f
                                    val cy = size.height * 0.5f
                                    val r = minOf(size.width, size.height) * 0.42f
                                    val holdPath = Path().apply {
                                        moveTo(cx - r * 0.88f, cy - r * 0.22f)
                                        lineTo(cx - r * 0.25f, cy - r * 0.85f)
                                        lineTo(cx + r * 0.72f, cy - r * 0.52f)
                                        lineTo(cx + r * 0.92f, cy + r * 0.34f)
                                        lineTo(cx + r * 0.18f, cy + r * 0.82f)
                                        lineTo(cx - r * 0.76f, cy + r * 0.56f)
                                        close()
                                    }
                                    drawPath(
                                        holdPath,
                                        if (isTarget) Color(0xFFFFB240) else Color(0xFF4C5662).copy(alpha = 0.75f)
                                    )
                                    // Recessed hex bolt socket
                                    drawCircle(Color(0xFF1F2329), radius = 6f, center = Offset(cx, cy))
                                }
                                if (isTarget) {
                                    Icon(Icons.Filled.TouchApp, "Ziel", tint = ChalkWhite, modifier = Modifier.size(30.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (finished) {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = GripExcellent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Zurück zur Trainingslobby", color = SlateDeep, style = MaterialTheme.typography.labelLarge)
            }
        }
        }
    }
}
