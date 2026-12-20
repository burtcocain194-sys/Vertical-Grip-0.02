package com.example.ui.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RouteCatalog
import com.example.data.RouteRecord
import com.example.model.ClimbingRoute
import com.example.model.CragArea
import com.example.model.FeatureFlags
import com.example.model.WallAngle
import com.example.ui.formatClimbTime
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripGood
import com.example.ui.theme.GripHard
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import kotlin.math.roundToInt

private fun difficultyColor(level: Int): Color = when (level) {
    1 -> GripExcellent
    2 -> GripGood
    3 -> GripModerate
    4 -> GripHard
    else -> GripOverhang
}

@Composable
fun RouteMenuScreen(
    routes: List<ClimbingRoute>,
    records: Map<String, RouteRecord>,
    vorstiegUnlocked: Boolean,
    onStartRoute: (String) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val toppedCount = routes.count { (records[it.id]?.completedCount ?: 0) > 0 }
    val effectiveUnlocked = FeatureFlags.UNLOCK_ALL_FOR_TESTING || vorstiegUnlocked
    val crags = remember(routes) { RouteCatalog.crags }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDeep)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Hero Crag Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(258.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_crag_hero),
                        contentDescription = stringResource(R.string.cd_hero_crag),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        SlateDeep.copy(alpha = 0.45f),
                                        SlateDeep.copy(alpha = 0.25f),
                                        SlateDeep.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = SlateDeep.copy(alpha = 0.65f),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            IconButton(
                                onClick = onOpenGuide,
                                modifier = Modifier.testTag("menu_guide_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HelpOutline,
                                    contentDescription = stringResource(R.string.cd_guide),
                                    tint = ChalkWhite
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomStart)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SafetyOrange.copy(alpha = 0.92f)
                            ) {
                                Text(
                                    text = stringResource(R.string.topped_summary, toppedCount, routes.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ChalkWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.app_name).uppercase(),
                                style = MaterialTheme.typography.displayLarge,
                                color = ChalkWhite
                            )
                            Text(
                                text = "${crags.size} Kletterplätze · ${routes.size} Routen",
                                style = MaterialTheme.typography.bodyLarge,
                                color = SandMuted
                            )
                        }
                    }
                }
            }

            // Section Title
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.routes_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChalkWhite
                    )
                    Text(
                        text = "UIAA 3–8",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = CarabinerGold
                    )
                }
            }

            if (!effectiveUnlocked) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CarabinerGold.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenLicenses)
                            .testTag("routes_license_gate_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Filled.Lock, null, tint = CarabinerGold, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Outdoor-Vorstieg erfordert den Vorstiegschein. Tippen für Lizenzen.",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = CarabinerGold
                            )
                        }
                    }
                }
            }

            // 4 Kletterplatz Cards (each containing 3 routes on one wide sculpted rock face!)
            items(crags, key = { it.id }) { crag ->
                CragSectionCard(
                    crag = crag,
                    records = records,
                    locked = !effectiveUnlocked,
                    onStartRoute = { routeId ->
                        if (effectiveUnlocked) onStartRoute(routeId) else onOpenLicenses()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun CragSectionCard(
    crag: CragArea,
    records: Map<String, RouteRecord>,
    locked: Boolean,
    onStartRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val toppedInCrag = crag.routes.count { (records[it.id]?.completedCount ?: 0) > 0 }
    val representative = crag.routes.getOrNull(1) ?: crag.routes.first()
    val accent = difficultyColor(representative.difficultyLevel)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.65f)),
        tonalElevation = 2.dp,
        modifier = modifier.testTag("crag_card_${crag.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Kletterplatz Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateCard.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 66.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateDeep)
                ) {
                    RouteSlopePreview(
                        route = representative,
                        accent = accent,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 9.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = crag.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ChalkWhite,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = "UIAA ${crag.gradeRange}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = crag.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = SandMuted,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatChip(Icons.Filled.Height, "${representative.heightMeters.roundToInt()} m Wand")
                        StatChip(Icons.Filled.CheckCircle, "$toppedInCrag/${crag.routes.size} Top", tint = if (toppedInCrag == crag.routes.size) GripExcellent else SandMuted)
                    }
                }
            }

            // 3 Route Rows inside this Kletterplatz
            crag.routes.forEachIndexed { idx, route ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = SlateBorder.copy(alpha = 0.45f),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                CragRouteRow(
                    route = route,
                    record = records[route.id],
                    locked = locked,
                    onStart = { onStartRoute(route.id) }
                )
            }
        }
    }
}

@Composable
private fun CragRouteRow(
    route: ClimbingRoute,
    record: RouteRecord?,
    locked: Boolean,
    onStart: () -> Unit
) {
    val gradeColor = difficultyColor(route.difficultyLevel)
    val isTopped = (record?.completedCount ?: 0) > 0

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onStart)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("route_card_${route.id}")
    ) {
        // Grade Badge
        Surface(
            color = gradeColor,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(width = 46.dp, height = 38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = route.grade,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = SlateDeep
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = ChalkWhite
                )
                if (isTopped) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Geschafft",
                        tint = GripExcellent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = route.description,
                style = MaterialTheme.typography.bodySmall,
                color = SandMuted,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatChip(Icons.Filled.TrendingUp, "${route.overhangPercent}% Üb.")
                record?.bestTimeMs?.let { best ->
                    StatChip(Icons.Filled.Timer, formatClimbTime(best), tint = CarabinerGold)
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Button(
            onClick = onStart,
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (locked) SlateCard else SafetyOrange,
                contentColor = if (locked) CarabinerGold else ChalkWhite
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("play_route_${route.id}")
        ) {
            Icon(
                imageVector = if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow,
                contentDescription = if (locked) "Vorstiegschein erforderlich" else stringResource(R.string.play_button),
                modifier = Modifier.size(if (locked) 20.dp else 24.dp)
            )
        }
    }
}

@Composable
private fun StatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color = SandMuted
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

@Composable
private fun RouteSlopePreview(
    route: ClimbingRoute,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        var curX = w * 0.28f
        val path = Path().apply { moveTo(curX, h) }
        val totalH = route.heightMeters.coerceAtLeast(1f)

        for (zone in route.zones) {
            val dyNorm = ((zone.yEnd - zone.yStart) / totalH)
            val dx = when (zone.angle) {
                WallAngle.SLAB -> -w * 0.14f * dyNorm
                WallAngle.VERTICAL -> w * 0.04f * dyNorm
                WallAngle.STEEP -> w * 0.34f * dyNorm
                WallAngle.OVERHANG -> w * 0.72f * dyNorm
                WallAngle.ROOF -> w * 1.15f * dyNorm
            }
            curX = (curX + dx).coerceIn(w * 0.12f, w * 0.90f)
            val targetY = h * (1f - (zone.yEnd / totalH))
            path.lineTo(curX, targetY)
        }

        drawLine(
            color = SlateBorder,
            start = Offset(w * 0.28f, h),
            end = Offset(w * 0.28f, 0f),
            strokeWidth = 2f
        )
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = CarabinerGold,
            radius = 4.5f,
            center = Offset(curX, 0f)
        )
    }
}
