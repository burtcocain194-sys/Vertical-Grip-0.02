package com.example.data

import com.example.model.HoldType
import com.example.model.RockHold
import kotlin.math.hypot

data class IndoorRouteColor(
    val id: String,
    val name: String,
    val uiaaGrade: String,
    val difficultyLevel: Int,
    val minAvgSkill: Int,
    val characterLabel: String,
    val r: Float,
    val g: Float,
    val b: Float,
    val hex: Long,
    val holds: List<RockHold>
) {
    val startCenterX: Float
        get() {
            val starts = holds.filter { it.isStart }.ifEmpty { holds.take(4) }
            return if (starts.isEmpty()) 3.5f else starts.map { it.x }.average().toFloat()
        }

    val tagX: Float
        get() = startCenterX
}

/**
 * Multi-route color-coded indoor wall catalog using authentic UIAA grades (IV .. VIII).
 * Holds use real varied orientations (including 180° Untergriffe & ±75° Seitgriffe).
 */
object IndoorRoutes {

    val allRoutes: List<IndoorRouteColor> by lazy {
        listOf(
            blackRoute(),
            blueRoute(),
            greenRoute(),
            redRoute(),
            orangeRoute()
        )
    }

    fun byId(id: String): IndoorRouteColor =
        allRoutes.firstOrNull { it.id == id } ?: allRoutes.first { it.id == "green" }

    fun buildHoldsForHeight(route: IndoorRouteColor, wallHeight: Float): List<RockHold> =
        route.holds.filter { it.y <= wallHeight - 0.35f }

    /** Finds the closest route matching a 3D wall tap (checking both sculpted holds and route tag card!). */
    fun findRouteAtWallPoint(worldX: Float, worldY: Float, wallHeight: Float): IndoorRouteColor? {
        var best: IndoorRouteColor? = null
        var bestDist = 0.62f
        for (route in allRoutes) {
            // Check base tag card near mat
            val tagDist = hypot(worldX - route.tagX, worldY - 0.44f)
            if (tagDist < bestDist) {
                bestDist = tagDist
                best = route
            }
            for (h in route.holds) {
                if (h.y > wallHeight - 0.25f) continue
                val d = hypot(worldX - h.x, worldY - h.y)
                if (d < bestDist) {
                    bestDist = d
                    best = route
                }
            }
        }
        return best
    }

    /**
     * Shared 3D bolted climbing-hall volumes & structural edges (used by BOTH renderer and physics!).
     * Angles are measured in degrees where smaller angle = sharper/flatter edge = BETTER grip.
     * Hands in the hall may ONLY grab route holds OR edges with angle < 120°.
     */
    data class IndoorWallVolume(
        val id: String,
        val cx: Float,
        val cy: Float,
        val width: Float,
        val height: Float,
        val depth: Float,
        val topEdgeAngleDeg: Int,   // crisp flat top ledge (< 90°)
        val sideEdgeAngleDeg: Int,  // beveled side edge (90°..118°)
        val bottomEdgeAngleDeg: Int,// undercut bottom edge (>= 120° = ungrabbable slopy/under or 108°)
        val r: Float,
        val g: Float,
        val b: Float
    )

    data class IndoorEdgeHit(
        val angleDeg: Int,
        val grip: Float,
        val edgePos: com.example.model.Vec2,
        val label: String
    )

    val gymVolumes: List<IndoorWallVolume> = listOf(
        IndoorWallVolume("vol_1", 2.10f, 3.05f, 0.92f, 0.64f, 0.14f, 68, 96, 132, 0.64f, 0.58f, 0.46f),
        IndoorWallVolume("vol_2", 4.95f, 4.55f, 0.98f, 0.68f, 0.16f, 72, 102, 128, 0.25f, 0.36f, 0.48f),
        IndoorWallVolume("vol_3", 3.45f, 6.25f, 0.88f, 0.56f, 0.13f, 64, 94, 135, 0.72f, 0.64f, 0.50f),
        IndoorWallVolume("vol_4", 1.15f, 3.20f, 0.84f, 0.68f, 0.16f, 70, 98, 130, 0.48f, 0.50f, 0.44f),
        IndoorWallVolume("vol_5", 5.85f, 5.40f, 0.86f, 0.64f, 0.16f, 76, 104, 126, 0.58f, 0.54f, 0.45f),
        IndoorWallVolume("vol_6", 1.15f, 7.30f, 0.80f, 0.58f, 0.15f, 66, 95, 130, 0.80f, 0.64f, 0.28f)
    )

    /**
     * Checks if a hand position touches a grabbable wall volume/panel edge with angle < 120°.
     * Returns null on smooth flat wall faces (>= 120°).
     */
    fun findGrabbableEdgeAt(x: Float, y: Float, isLeadArena: Boolean): IndoorEdgeHit? {
        val vols = if (isLeadArena) gymVolumes.drop(3) else gymVolumes.take(3)
        var best: IndoorEdgeHit? = null
        val edgeTol = 0.22f
        for (v in vols) {
            val halfW = v.width * 0.5f
            val halfH = v.height * 0.5f
            val inX = x >= v.cx - halfW - edgeTol && x <= v.cx + halfW + edgeTol
            val inY = y >= v.cy - halfH - edgeTol && y <= v.cy + halfH + edgeTol
            if (!inX || !inY) continue

            // Top flat edge (best grip: smallest angle!)
            val dTop = kotlin.math.abs(y - (v.cy + halfH))
            if (dTop <= edgeTol && v.topEdgeAngleDeg < 120) {
                val g = edgeAngleToGrip(v.topEdgeAngleDeg)
                if (best == null || g > best.grip) {
                    best = IndoorEdgeHit(
                        angleDeg = v.topEdgeAngleDeg,
                        grip = g,
                        edgePos = com.example.model.Vec2(x.coerceIn(v.cx - halfW, v.cx + halfW), v.cy + halfH),
                        label = "Volumen-Kante ${v.topEdgeAngleDeg}°"
                    )
                }
            }
            // Side beveled edges (medium grip if < 120°)
            val dLeft = kotlin.math.abs(x - (v.cx - halfW))
            val dRight = kotlin.math.abs(x - (v.cx + halfW))
            if ((dLeft <= edgeTol || dRight <= edgeTol) && v.sideEdgeAngleDeg < 120) {
                val g = edgeAngleToGrip(v.sideEdgeAngleDeg)
                if (best == null || g > best.grip) {
                    val ex = if (dLeft <= dRight) v.cx - halfW else v.cx + halfW
                    best = IndoorEdgeHit(
                        angleDeg = v.sideEdgeAngleDeg,
                        grip = g,
                        edgePos = com.example.model.Vec2(ex, y.coerceIn(v.cy - halfH, v.cy + halfH)),
                        label = "Volumen-Kante ${v.sideEdgeAngleDeg}°"
                    )
                }
            }
        }

        // Also treat major angled wall seam/corner facets (< 120°) as real grab edges if close
        if (best == null) {
            val panelSeamYs = floatArrayOf(2.4f, 4.8f, 7.2f)
            for (sy in panelSeamYs) {
                if (kotlin.math.abs(y - sy) <= 0.14f) {
                    val angle = 108
                    best = IndoorEdgeHit(
                        angleDeg = angle,
                        grip = edgeAngleToGrip(angle),
                        edgePos = com.example.model.Vec2(x, sy),
                        label = "Wandkante $angle°"
                    )
                    break
                }
            }
        }
        return best
    }

    /** Smaller degree angle = sharper/flatter edge = stronger grip (120° -> ~0.22, 60° -> ~0.94). */
    fun edgeAngleToGrip(angleDeg: Int): Float {
        if (angleDeg >= 120) return 0f
        return (0.22f + ((120f - angleDeg) / 60f) * 0.72f).coerceIn(0.22f, 0.96f)
    }

    private fun blackRoute(): IndoorRouteColor = IndoorRouteColor(
        id = "black",
        name = "Schwarz",
        uiaaGrade = "VIII",
        difficultyLevel = 5,
        minAvgSkill = 62,
        characterLabel = "Kleine Leisten, Untergriffe & technische Sequenzen",
        r = 0.16f, g = 0.17f, b = 0.20f, hex = 0xFF282A32,
        holds = listOf(
            RockHold("in_k_1", 0.88f, 0.62f, 0.24f, 0.15f, HoldType.FOOTHOLD, -12f, 0.4f, true),
            RockHold("in_k_2", 1.56f, 0.68f, 0.24f, 0.15f, HoldType.FOOTHOLD, 10f, 0.4f, true),
            RockHold("in_k_3", 0.92f, 1.84f, 0.28f, 0.16f, HoldType.CRIMP, -16f, 0.55f, true),
            RockHold("in_k_4", 1.58f, 1.98f, 0.34f, 0.18f, HoldType.LEDGE, 174f, 0.55f, true), // Untergriff
            RockHold("in_k_5", 1.26f, 1.24f, 0.22f, 0.14f, HoldType.FOOTHOLD, 6f, 0.35f),
            RockHold("in_k_6", 1.02f, 2.72f, 0.30f, 0.20f, HoldType.OVERHANG_HOLD, -76f, 0.6f), // Seitgriff
            RockHold("in_k_7", 1.70f, 3.36f, 0.26f, 0.15f, HoldType.CRIMP, 8f, 0.6f),
            RockHold("in_k_8", 1.38f, 2.28f, 0.22f, 0.14f, HoldType.FOOTHOLD, -8f, 0.3f),
            RockHold("in_k_9", 1.10f, 4.18f, 0.36f, 0.24f, HoldType.SLOPER, 22f, 0.6f),
            RockHold("in_k_10", 1.66f, 4.92f, 0.32f, 0.18f, HoldType.LEDGE, 180f, 0.6f), // Untergriff
            RockHold("in_k_11", 1.22f, 3.68f, 0.22f, 0.14f, HoldType.FOOTHOLD, 14f, 0.3f),
            RockHold("in_k_12", 1.04f, 5.72f, 0.28f, 0.18f, HoldType.OVERHANG_HOLD, 80f, 0.6f),
            RockHold("in_k_13", 1.68f, 6.46f, 0.26f, 0.15f, HoldType.CRIMP, -6f, 0.6f),
            RockHold("in_k_14", 1.34f, 7.22f, 0.38f, 0.24f, HoldType.PINCH, -10f, 0.65f),
            RockHold("in_k_15", 1.44f, 8.20f, 0.38f, 0.24f, HoldType.PINCH, 6f, 0.65f)
        )
    )

    private fun blueRoute(): IndoorRouteColor = IndoorRouteColor(
        id = "blue",
        name = "Blau",
        uiaaGrade = "V+",
        difficultyLevel = 2,
        minAvgSkill = 20,
        characterLabel = "Zangen, geschwungene Henkel & erste Untergriffe",
        r = 0.15f, g = 0.44f, b = 0.80f, hex = 0xFF2670CC,
        holds = listOf(
            RockHold("in_b_1", 2.02f, 0.62f, 0.32f, 0.18f, HoldType.FOOTHOLD, 10f, 0.4f, true),
            RockHold("in_b_2", 2.74f, 0.70f, 0.32f, 0.18f, HoldType.FOOTHOLD, -8f, 0.4f, true),
            RockHold("in_b_3", 2.06f, 1.82f, 0.42f, 0.26f, HoldType.JUG, 14f, 0.55f, true),
            RockHold("in_b_4", 2.78f, 1.98f, 0.34f, 0.26f, HoldType.PINCH, -18f, 0.55f, true),
            RockHold("in_b_5", 2.38f, 1.28f, 0.26f, 0.16f, HoldType.FOOTHOLD, 0f, 0.3f),
            RockHold("in_b_6", 2.00f, 2.66f, 0.36f, 0.24f, HoldType.PINCH, 12f, 0.55f),
            RockHold("in_b_7", 2.66f, 3.16f, 0.42f, 0.24f, HoldType.LEDGE, 176f, 0.55f), // Untergriff
            RockHold("in_b_8", 2.18f, 2.28f, 0.24f, 0.15f, HoldType.FOOTHOLD, -6f, 0.3f),
            RockHold("in_b_9", 2.84f, 3.84f, 0.32f, 0.18f, HoldType.CRIMP, -10f, 0.5f),
            RockHold("in_b_10", 2.22f, 4.42f, 0.42f, 0.26f, HoldType.JUG, 12f, 0.55f),
            RockHold("in_b_11", 2.78f, 5.04f, 0.38f, 0.26f, HoldType.SLOPER, -16f, 0.55f),
            RockHold("in_b_12", 2.26f, 5.64f, 0.36f, 0.24f, HoldType.OVERHANG_HOLD, 74f, 0.55f),
            RockHold("in_b_13", 2.74f, 6.26f, 0.40f, 0.26f, HoldType.JUG, -8f, 0.55f),
            RockHold("in_b_14", 2.48f, 6.92f, 0.34f, 0.20f, HoldType.CRIMP, 6f, 0.5f),
            RockHold("in_b_15", 2.62f, 7.52f, 0.46f, 0.28f, HoldType.JUG, 0f, 0.6f),
            RockHold("in_b_16", 2.60f, 8.22f, 0.46f, 0.28f, HoldType.JUG, 0f, 0.6f)
        )
    )

    private fun greenRoute(): IndoorRouteColor = IndoorRouteColor(
        id = "green",
        name = "Grün",
        uiaaGrade = "IV",
        difficultyLevel = 1,
        minAvgSkill = 12,
        characterLabel = "Ergonomische Henkel & großzügige Tritte",
        r = 0.20f, g = 0.62f, b = 0.34f, hex = 0xFF339E57,
        holds = listOf(
            RockHold("in_g_1", 3.16f, 0.62f, 0.40f, 0.22f, HoldType.LEDGE, -4f, 0.4f, true),
            RockHold("in_g_2", 3.92f, 0.68f, 0.40f, 0.22f, HoldType.LEDGE, 6f, 0.4f, true),
            RockHold("in_g_3", 3.14f, 1.82f, 0.46f, 0.28f, HoldType.JUG, 10f, 0.55f, true),
            RockHold("in_g_4", 3.96f, 1.94f, 0.46f, 0.28f, HoldType.JUG, -10f, 0.55f, true),
            RockHold("in_g_5", 3.56f, 1.28f, 0.30f, 0.18f, HoldType.FOOTHOLD, 0f, 0.3f),
            RockHold("in_g_6", 3.28f, 2.54f, 0.44f, 0.26f, HoldType.JUG, 12f, 0.55f),
            RockHold("in_g_7", 3.98f, 2.94f, 0.44f, 0.26f, HoldType.JUG, -14f, 0.55f),
            RockHold("in_g_8", 3.48f, 2.18f, 0.28f, 0.17f, HoldType.FOOTHOLD, 6f, 0.3f),
            RockHold("in_g_9", 3.16f, 3.42f, 0.46f, 0.24f, HoldType.LEDGE, 4f, 0.55f),
            RockHold("in_g_10", 3.74f, 3.96f, 0.44f, 0.26f, HoldType.JUG, -8f, 0.55f),
            RockHold("in_g_11", 4.02f, 4.54f, 0.42f, 0.24f, HoldType.JUG, -16f, 0.55f),
            RockHold("in_g_12", 3.24f, 5.08f, 0.44f, 0.25f, HoldType.LEDGE, 8f, 0.55f),
            RockHold("in_g_13", 3.82f, 5.64f, 0.44f, 0.26f, HoldType.JUG, -6f, 0.55f),
            RockHold("in_g_14", 3.18f, 6.22f, 0.44f, 0.26f, HoldType.JUG, 10f, 0.55f),
            RockHold("in_g_15", 3.86f, 6.78f, 0.44f, 0.26f, HoldType.JUG, -8f, 0.55f),
            RockHold("in_g_16", 3.54f, 7.36f, 0.50f, 0.30f, HoldType.JUG, 0f, 0.6f),
            RockHold("in_g_17", 3.54f, 8.20f, 0.50f, 0.30f, HoldType.JUG, 0f, 0.6f)
        )
    )

    private fun redRoute(): IndoorRouteColor = IndoorRouteColor(
        id = "red",
        name = "Rot",
        uiaaGrade = "VII-",
        difficultyLevel = 4,
        minAvgSkill = 46,
        characterLabel = "Untergriffe, Seitgriffe & runde Aufleger",
        r = 0.78f, g = 0.20f, b = 0.22f, hex = 0xFFC73338,
        holds = listOf(
            RockHold("in_r_1", 4.30f, 0.62f, 0.26f, 0.16f, HoldType.FOOTHOLD, -6f, 0.4f, true),
            RockHold("in_r_2", 4.98f, 0.68f, 0.26f, 0.16f, HoldType.FOOTHOLD, 8f, 0.4f, true),
            RockHold("in_r_3", 4.26f, 1.86f, 0.32f, 0.17f, HoldType.LEDGE, 180f, 0.55f, true), // Untergriff
            RockHold("in_r_4", 4.98f, 1.98f, 0.36f, 0.22f, HoldType.SLOPER, -12f, 0.55f, true),
            RockHold("in_r_5", 4.62f, 1.24f, 0.24f, 0.15f, HoldType.FOOTHOLD, 0f, 0.3f),
            RockHold("in_r_6", 4.38f, 2.74f, 0.28f, 0.16f, HoldType.CRIMP, 8f, 0.55f),
            RockHold("in_r_7", 5.06f, 3.36f, 0.34f, 0.22f, HoldType.OVERHANG_HOLD, 80f, 0.6f), // Seitgriff
            RockHold("in_r_8", 4.32f, 4.02f, 0.36f, 0.23f, HoldType.SLOPER, 14f, 0.6f),
            RockHold("in_r_9", 4.98f, 4.68f, 0.28f, 0.16f, HoldType.CRIMP, -6f, 0.6f),
            RockHold("in_r_10", 4.34f, 5.34f, 0.32f, 0.24f, HoldType.PINCH, -14f, 0.6f),
            RockHold("in_r_11", 5.02f, 6.02f, 0.34f, 0.18f, HoldType.LEDGE, 176f, 0.6f), // Untergriff
            RockHold("in_r_12", 4.46f, 6.72f, 0.28f, 0.16f, HoldType.CRIMP, 6f, 0.55f),
            RockHold("in_r_13", 4.70f, 7.36f, 0.42f, 0.26f, HoldType.JUG, 0f, 0.6f),
            RockHold("in_r_14", 4.68f, 8.20f, 0.42f, 0.26f, HoldType.JUG, 0f, 0.6f)
        )
    )

    private fun orangeRoute(): IndoorRouteColor = IndoorRouteColor(
        id = "orange",
        name = "Orange",
        uiaaGrade = "VI",
        difficultyLevel = 3,
        minAvgSkill = 32,
        characterLabel = "Sportlich: Zangen, Aufleger & Leisten",
        r = 0.88f, g = 0.46f, b = 0.16f, hex = 0xFFE07529,
        holds = listOf(
            RockHold("in_o_1", 5.38f, 0.60f, 0.30f, 0.18f, HoldType.FOOTHOLD, -4f, 0.4f, true),
            RockHold("in_o_2", 6.08f, 0.68f, 0.30f, 0.18f, HoldType.FOOTHOLD, 8f, 0.4f, true),
            RockHold("in_o_3", 5.42f, 1.88f, 0.34f, 0.24f, HoldType.PINCH, 20f, 0.55f, true),
            RockHold("in_o_4", 6.10f, 1.98f, 0.32f, 0.18f, HoldType.CRIMP, -12f, 0.55f, true),
            RockHold("in_o_5", 5.74f, 1.32f, 0.26f, 0.16f, HoldType.FOOTHOLD, 0f, 0.3f),
            RockHold("in_o_6", 5.34f, 2.68f, 0.38f, 0.24f, HoldType.SLOPER, 14f, 0.55f),
            RockHold("in_o_7", 6.08f, 3.22f, 0.34f, 0.19f, HoldType.LEDGE, 180f, 0.55f), // Untergriff
            RockHold("in_o_8", 5.44f, 3.80f, 0.36f, 0.23f, HoldType.PINCH, -10f, 0.55f),
            RockHold("in_o_9", 6.06f, 4.44f, 0.38f, 0.23f, HoldType.SLOPER, -16f, 0.55f),
            RockHold("in_o_10", 5.38f, 5.06f, 0.30f, 0.18f, HoldType.CRIMP, 8f, 0.55f),
            RockHold("in_o_11", 6.04f, 5.70f, 0.38f, 0.24f, HoldType.JUG, -6f, 0.55f),
            RockHold("in_o_12", 5.42f, 6.32f, 0.32f, 0.20f, HoldType.OVERHANG_HOLD, -74f, 0.6f),
            RockHold("in_o_13", 5.76f, 6.94f, 0.36f, 0.24f, HoldType.PINCH, 10f, 0.6f),
            RockHold("in_o_14", 5.72f, 7.52f, 0.44f, 0.26f, HoldType.JUG, 0f, 0.6f),
            RockHold("in_o_15", 5.72f, 8.20f, 0.44f, 0.26f, HoldType.JUG, 0f, 0.6f)
        )
    )
}
