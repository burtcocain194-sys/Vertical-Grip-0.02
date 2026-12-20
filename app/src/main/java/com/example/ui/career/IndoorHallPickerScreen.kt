package com.example.ui.career

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.IndoorRouteColor
import com.example.data.IndoorRoutes
import com.example.data.RouteCatalog
import com.example.engine.ClimbingPhysicsEngine
import com.example.engine3d.RenderOverlayState
import com.example.engine3d.RockSurfaceField
import com.example.model.EnvironmentTheme
import com.example.ui.game.ClimbingGLView
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import kotlin.math.roundToInt

/**
 * Interactive 3D Indoor Climbing Hall Route Browser:
 * - Players pan & look around the real 3D climbing wall with all 5 sculpted color-coded routes.
 * - Tap directly on any route's sculpted holds or base route tag card (3D raycast!) or jump via color chips.
 * - Displays UIAA difficulty, hold character, skill recommendation, and Start / Browse-Other options.
 */
@Composable
fun IndoorHallPickerScreen(
    title: String,
    isBoulder: Boolean,
    isLeadLevel: Boolean,
    avgSkill: Float,
    onStartRoute: (indoorRouteId: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val envTheme = when {
        isBoulder -> EnvironmentTheme.INDOOR_GYM
        isLeadLevel -> EnvironmentTheme.INDOOR_LEAD_ARENA
        else -> EnvironmentTheme.INDOOR_GYM
    }
    val baseRoute = remember(isBoulder, isLeadLevel) {
        RouteCatalog.getRoute(
            when {
                isBoulder -> "boulder_indoor"
                isLeadLevel -> "career_l4_lead_gym"
                else -> "career_l3_toprope"
            }
        )
    }
    val previewField = remember(baseRoute) { RockSurfaceField(baseRoute) }
    val previewSnapshot = remember(baseRoute, envTheme) {
        val engine = ClimbingPhysicsEngine(baseRoute)
        engine.reset(
            newRoute = baseRoute,
            existingSurface = previewField,
            environment = envTheme,
            hasRope = !isBoulder,
            hasClippingUI = false,
            isTopRope = !isBoulder && !isLeadLevel,
            activeIndoorRouteId = null
        )
        engine.snapshot()
    }

    var selectedRoute by remember { mutableStateOf<IndoorRouteColor?>(null) }
    var hallPanX by remember { mutableFloatStateOf(3.5f) }
    var yawDeg by remember { mutableFloatStateOf(0f) }
    var pitchDeg by remember { mutableFloatStateOf(4f) }
    var heightOffset by remember { mutableFloatStateOf(if (isBoulder) -0.45f else 0.15f) }

    val overlay = RenderOverlayState(
        snapshot = previewSnapshot,
        orbitYawDeg = yawDeg,
        orbitPitchDeg = pitchDeg,
        cameraHeightOffset = heightOffset,
        hallBrowseMode = true,
        hallPanX = hallPanX,
        hallSelectedRouteId = selectedRoute?.id
    )

    Box(modifier = Modifier.fillMaxSize().background(SlateDeep)) {
        ClimbingGLView(
            surfaceField = previewField,
            overlayState = overlay,
            onPhysicsStep = { previewSnapshot },
            onOrbitDrag = { deltaYaw, deltaPitch ->
                // Pan horizontally across all 5 side-by-side indoor routes + gentle vertical & yaw look
                hallPanX = (hallPanX + deltaYaw * 0.085f).coerceIn(1.05f, baseRoute.widthMeters - 1.05f)
                yawDeg = (yawDeg + deltaYaw * 0.18f).coerceIn(-36f, 36f)
                pitchDeg = (pitchDeg + deltaPitch * 0.42f).coerceIn(-18f, 26f)
                heightOffset = (heightOffset + deltaPitch * 0.018f).coerceIn(-0.9f, (baseRoute.heightMeters - 4.2f).coerceAtLeast(0.4f))
            },
            onResetOrbit = {
                hallPanX = 3.5f
                yawDeg = 0f
                pitchDeg = 4f
            },
            onTapWallPlane = { hit ->
                val found = IndoorRoutes.findRouteAtWallPoint(hit.x, hit.y, baseRoute.heightMeters)
                if (found != null) {
                    selectedRoute = found
                    hallPanX = found.startCenterX
                    yawDeg = 0f
                    pitchDeg = 2f
                }
            },
            modifier = Modifier.fillMaxSize().testTag("indoor_hall_3d_view")
        )

        // Top Bar + Quick Route Color Chips
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Surface(shape = CircleShape, color = SlateDeep.copy(alpha = 0.85f), border = BorderStroke(1.dp, SlateBorder)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("hall_picker_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateDeep.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ChalkWhite
                        )
                        Text(
                            text = "Wischen zum Umschauen · Route direkt antippen",
                            style = MaterialTheme.typography.labelSmall,
                            color = SandMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                for (r in IndoorRoutes.allRoutes) {
                    val isSel = selectedRoute?.id == r.id
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSel) SlateCard else SlateDeep.copy(alpha = 0.82f),
                        border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color(r.hex) else SlateBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                selectedRoute = r
                                hallPanX = r.startCenterX
                                yawDeg = 0f
                                pitchDeg = 2f
                            }
                            .testTag("hall_chip_${r.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(r.hex))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${r.name} · ${r.uiaaGrade}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isSel) ChalkWhite else SandMuted
                            )
                        }
                    }
                }
            }
        }

        // Bottom Hint Pill (when no route is selected yet)
        if (selectedRoute == null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Filled.TouchApp, null, tint = CarabinerGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Tippe eine Route oder ihr Schild an der Wand an",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ChalkWhite
                    )
                }
            }
        }

        // Slide-up Route Info Card when a route is selected
        AnimatedVisibility(
            visible = selectedRoute != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            val route = selectedRoute ?: return@AnimatedVisibility
            val locked = (avgSkill + 3f) < route.minAvgSkill

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SlateDeep.copy(alpha = 0.95f),
                border = BorderStroke(2.dp, Color(route.hex)),
                modifier = Modifier.fillMaxWidth().testTag("hall_route_info_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(route.hex))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Route ${route.name} · UIAA ${route.uiaaGrade}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite
                            )
                            Text(
                                text = route.characterLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = SandMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (locked) GripModerate else GripExcellent).copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (locked) "Ab Ø ${route.minAvgSkill}" else "Offen",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (locked) GripModerate else GripExcellent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (locked) {
                            "Empfohlen ab Skill-Ø ${route.minAvgSkill} (aktuell: ${avgSkill.roundToInt()}). Trainiere in der Lobby für mehr Halt!"
                        } else {
                            "Startposition liegt direkt unter den ${route.name.lowercase()}en Startgriffen. Greife nur deine Farbe!"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SandMuted
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { selectedRoute = null },
                            border = BorderStroke(1.dp, SlateBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("hall_pick_other")
                        ) {
                            Text("Andere Route", color = ChalkWhite)
                        }
                        Button(
                            onClick = { onStartRoute(route.id) },
                            enabled = !locked,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (locked) SlateCard else SafetyOrange,
                                disabledContainerColor = SlateCard
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.35f).height(48.dp).testTag("hall_start_route")
                        ) {
                            if (locked) {
                                Icon(Icons.Filled.Lock, null, tint = SandMuted, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gesperrt", color = SandMuted)
                            } else {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ROUTE KLETTERN", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
