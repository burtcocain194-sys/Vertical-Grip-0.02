package com.example.data

import com.example.model.ClimbingRoute
import com.example.model.CragArea
import com.example.model.HoldType
import com.example.model.QuickdrawBolt
import com.example.model.RockHold
import com.example.model.WallAngle
import com.example.model.WallZone

object RouteCatalog {

    val crags: List<CragArea> by lazy {
        listOf(
            suedsektorCrag(),
            westwandCrag(),
            mittelpfeilerCrag(),
            ostgrotteCrag()
        )
    }

    val allRoutes: List<ClimbingRoute> by lazy {
        crags.flatMap { it.routes }
    }

    fun getRoute(id: String): ClimbingRoute =
        CareerRoutes.get(id) ?: allRoutes.firstOrNull { it.id == id } ?: allRoutes.first()

    /**
     * Kletterplatz 1: Südsektor · Sonnenplatten (UIAA 3–5)
     * Wide sunlit sandstone slab with 3 distinct side-by-side beginner & cruiser routes.
     */
    private fun suedsektorCrag(): CragArea {
        val width = 14.0f
        val height = 11.2f
        val cragId = "suedsektor"
        val cragName = "Südsektor · Sonnenplatten"
        val gradeRange = "3–5"

        val baseZones = listOf(
            WallZone(0f, 6.2f, WallAngle.SLAB, 0f),
            WallZone(6.2f, 9.0f, WallAngle.VERTICAL, 0f),
            WallZone(9.0f, height, WallAngle.SLAB, 0f)
        )

        val r1 = buildLaneRoute(
            id = "sp_morgenstrahl",
            name = "Morgenstrahl",
            grade = "3",
            difficultyLevel = 1,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Sehr flache Einsteiger-Platte mit tiefen Bändern und riesigen Henkeln zum Eingewöhnen.",
            width = width,
            height = height,
            laneX = 3.2f,
            anchorY = 9.4f,
            overhangPercent = 0,
            zones = baseZones,
            style = LaneHoldStyle.BEGINNER_JUGS
        )

        val r2 = buildLaneRoute(
            id = "sonnenplatte",
            name = "Sonnenplatte",
            grade = "4",
            difficultyLevel = 1,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Klassische Genuss-Platte mit breiten Griffen, griffigen Leisten und guten Rastpositionen.",
            width = width,
            height = height,
            laneX = 7.0f,
            anchorY = 9.6f,
            overhangPercent = 0,
            zones = baseZones,
            style = LaneHoldStyle.SLAB_CLASSIC
        )

        val r3 = buildLaneRoute(
            id = "sp_suedrippe",
            name = "Südliche Rippe",
            grade = "5",
            difficultyLevel = 2,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Steilere Abschlusskante im Südsektor mit präzisen Tritten und athletischen Zangen.",
            width = width,
            height = height,
            laneX = 10.8f,
            anchorY = 9.9f,
            overhangPercent = 6,
            zones = listOf(
                WallZone(0f, 4.6f, WallAngle.SLAB, 0f),
                WallZone(4.6f, 8.8f, WallAngle.VERTICAL, 0.08f),
                WallZone(8.8f, height, WallAngle.SLAB, 0f)
            ),
            style = LaneHoldStyle.VERTICAL_CRIMP
        )

        val routes = attachCompanionLines(listOf(r1, r2, r3))
        return CragArea(
            id = cragId,
            name = cragName,
            gradeRange = gradeRange,
            description = "Breiter, sonniger Sandsteinfels mit flachen Platten und klaren Einsteiger-Linien.",
            routes = routes
        )
    }

    /**
     * Kletterplatz 2: Westwand · Kalkkanten (UIAA 4–6)
     * Broad sculpted limestone wall progressing from slab to vertical technical face.
     */
    private fun westwandCrag(): CragArea {
        val width = 14.2f
        val height = 12.2f
        val cragId = "westwand"
        val cragName = "Westwand · Kalkkanten"
        val gradeRange = "4–6"

        val r1 = buildLaneRoute(
            id = "kk_band",
            name = "Kalkband",
            grade = "4",
            difficultyLevel = 1,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Gutmütige Kalkplatten mit ausgeprägten Querbändern und sicheren Rastpunkten.",
            width = width,
            height = height,
            laneX = 3.3f,
            anchorY = 10.2f,
            overhangPercent = 4,
            zones = listOf(
                WallZone(0f, 5.2f, WallAngle.SLAB, 0f),
                WallZone(5.2f, height, WallAngle.VERTICAL, 0.05f)
            ),
            style = LaneHoldStyle.SLAB_CLASSIC
        )

        val r2 = buildLaneRoute(
            id = "kalkkante",
            name = "Kalkkante",
            grade = "5",
            difficultyLevel = 2,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Abwechslungsreiche Kante mit Zangen, scharfen Leisten und kleinen Kristalltritten.",
            width = width,
            height = height,
            laneX = 7.1f,
            anchorY = 10.6f,
            overhangPercent = 12,
            zones = listOf(
                WallZone(0f, 4.4f, WallAngle.SLAB, 0f),
                WallZone(4.4f, 7.6f, WallAngle.VERTICAL, 0.10f),
                WallZone(7.6f, height, WallAngle.STEEP, 0.22f)
            ),
            style = LaneHoldStyle.VERTICAL_CRIMP
        )

        val r3 = buildLaneRoute(
            id = "kk_verschneidung",
            name = "Westverschneidung",
            grade = "6",
            difficultyLevel = 3,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Technische Verschneidung mit runden Auflegern und steilem Ausstieg im Kalk.",
            width = width,
            height = height,
            laneX = 10.9f,
            anchorY = 10.9f,
            overhangPercent = 22,
            zones = listOf(
                WallZone(0f, 3.6f, WallAngle.VERTICAL, 0.08f),
                WallZone(3.6f, 8.2f, WallAngle.STEEP, 0.30f),
                WallZone(8.2f, height, WallAngle.VERTICAL, 0.12f)
            ),
            style = LaneHoldStyle.STEEP_TECHNICAL
        )

        val routes = attachCompanionLines(listOf(r1, r2, r3))
        return CragArea(
            id = cragId,
            name = cragName,
            gradeRange = gradeRange,
            description = "Ausgedehnte Kalkwand mit Kanten, Verschneidungen und griffigem Lochfels.",
            routes = routes
        )
    }

    /**
     * Kletterplatz 3: Mittelpfeiler · Risse (UIAA 5–7)
     * Prominent steep limestone/sandstone pillar with cracks and a pronounced mid-wall overhang bulge.
     */
    private fun mittelpfeilerCrag(): CragArea {
        val width = 14.4f
        val height = 13.0f
        val cragId = "mittelpfeiler"
        val cragName = "Mittelpfeiler · Risse"
        val gradeRange = "5–7"

        val r1 = buildLaneRoute(
            id = "er_risskante",
            name = "Risskante",
            grade = "5",
            difficultyLevel = 2,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Strukturierte Risslinie mit solider Fußtechnik und einigen bequemen Bändern.",
            width = width,
            height = height,
            laneX = 3.4f,
            anchorY = 11.1f,
            overhangPercent = 16,
            zones = listOf(
                WallZone(0f, 5.0f, WallAngle.VERTICAL, 0.10f),
                WallZone(5.0f, 9.2f, WallAngle.STEEP, 0.28f),
                WallZone(9.2f, height, WallAngle.VERTICAL, 0.08f)
            ),
            style = LaneHoldStyle.VERTICAL_CRIMP
        )

        val r2 = buildLaneRoute(
            id = "eidechsenriss",
            name = "Eidechsenriss",
            grade = "6",
            difficultyLevel = 3,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Technische Risskletterei mit Auflegern und einem knackigen Überhang in der Mitte.",
            width = width,
            height = height,
            laneX = 7.2f,
            anchorY = 11.4f,
            overhangPercent = 34,
            zones = listOf(
                WallZone(0f, 4.1f, WallAngle.VERTICAL, 0.10f),
                WallZone(4.1f, 7.0f, WallAngle.OVERHANG, 0.62f),
                WallZone(7.0f, 9.8f, WallAngle.STEEP, 0.34f),
                WallZone(9.8f, height, WallAngle.VERTICAL, 0.10f)
            ),
            style = LaneHoldStyle.STEEP_TECHNICAL
        )

        val r3 = buildLaneRoute(
            id = "er_turm",
            name = "Pfeilerturm",
            grade = "7",
            difficultyLevel = 4,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Steile Ausdauerkante über den Hauptwulst. Verlangt Körperspannung und Ausschütteln.",
            width = width,
            height = height,
            laneX = 11.0f,
            anchorY = 11.6f,
            overhangPercent = 48,
            zones = listOf(
                WallZone(0f, 3.4f, WallAngle.STEEP, 0.26f),
                WallZone(3.4f, 8.0f, WallAngle.OVERHANG, 0.74f),
                WallZone(8.0f, 10.6f, WallAngle.STEEP, 0.36f),
                WallZone(10.6f, height, WallAngle.VERTICAL, 0.12f)
            ),
            style = LaneHoldStyle.OVERHANG_POWER
        )

        val routes = attachCompanionLines(listOf(r1, r2, r3))
        return CragArea(
            id = cragId,
            name = cragName,
            gradeRange = gradeRange,
            description = "Markanter Felspfeiler mit geschwungenen Rissen, Wulst und langen steilen Zügen.",
            routes = routes
        )
    }

    /**
     * Kletterplatz 4: Ostgrotte · Dächer (UIAA 5–8)
     * Dramatic overhanging grotto wall with space for a steep warm-up, an overhang testpiece, and an 8 roof line.
     */
    private fun ostgrotteCrag(): CragArea {
        val width = 14.6f
        val height = 14.4f
        val cragId = "ostgrotte"
        val cragName = "Ostgrotte · Dächer"
        val gradeRange = "5–8"

        val r1 = buildLaneRoute(
            id = "ad_bogen",
            name = "Grottenbogen",
            grade = "5",
            difficultyLevel = 2,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Athletischer Einstieg in die Grotte mit großzügigen Henkeln unter dem ersten Bogen.",
            width = width,
            height = height,
            laneX = 3.4f,
            anchorY = 12.1f,
            overhangPercent = 24,
            zones = listOf(
                WallZone(0f, 4.4f, WallAngle.VERTICAL, 0.10f),
                WallZone(4.4f, 8.6f, WallAngle.STEEP, 0.36f),
                WallZone(8.6f, height, WallAngle.VERTICAL, 0.10f)
            ),
            style = LaneHoldStyle.VERTICAL_CRIMP
        )

        val r2 = buildLaneRoute(
            id = "adlerdach",
            name = "Adlerdach",
            grade = "6+",
            difficultyLevel = 4,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Kräftiger Überhang mit Dachkante. Regelmäßiges Ausschütteln spart entscheidende Kraft.",
            width = width,
            height = height,
            laneX = 7.3f,
            anchorY = 12.6f,
            overhangPercent = 56,
            zones = listOf(
                WallZone(0f, 2.8f, WallAngle.STEEP, 0.30f),
                WallZone(2.8f, 5.6f, WallAngle.OVERHANG, 0.72f),
                WallZone(5.6f, 8.8f, WallAngle.ROOF, 0.92f),
                WallZone(8.8f, 11.8f, WallAngle.STEEP, 0.35f),
                WallZone(11.8f, height, WallAngle.VERTICAL, 0.10f)
            ),
            style = LaneHoldStyle.OVERHANG_POWER
        )

        val r3 = buildLaneRoute(
            id = "bergkoenig",
            name = "Bergkönig",
            grade = "8",
            difficultyLevel = 5,
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = gradeRange,
            description = "Lange Extrem-Linie durch Überhang und tiefes Dach. Verlangt maximale Kraft, Balance und Ruhe.",
            width = width,
            height = height,
            laneX = 11.2f,
            anchorY = 13.2f,
            overhangPercent = 66,
            zones = listOf(
                WallZone(0f, 3.0f, WallAngle.STEEP, 0.34f),
                WallZone(3.0f, 6.4f, WallAngle.OVERHANG, 0.78f),
                WallZone(6.4f, 10.2f, WallAngle.ROOF, 0.98f),
                WallZone(10.2f, 12.4f, WallAngle.OVERHANG, 0.68f),
                WallZone(12.4f, height, WallAngle.STEEP, 0.25f)
            ),
            style = LaneHoldStyle.ROOF_EXTREME
        )

        val routes = attachCompanionLines(listOf(r1, r2, r3))
        return CragArea(
            id = cragId,
            name = cragName,
            gradeRange = gradeRange,
            description = "Beeindruckende Überhang-Grotte mit tiefem Dach und viel Platz für drei anspruchsvolle Linien.",
            routes = routes
        )
    }

    private fun attachCompanionLines(routes: List<ClimbingRoute>): List<ClimbingRoute> =
        routes.map { route ->
            val others = routes.filter { it.id != route.id }
            route.copy(
                companionHolds = others.flatMap { it.holds },
                companionBolts = others.flatMap { it.bolts }
            )
        }

    private enum class LaneHoldStyle {
        BEGINNER_JUGS,
        SLAB_CLASSIC,
        VERTICAL_CRIMP,
        STEEP_TECHNICAL,
        OVERHANG_POWER,
        ROOF_EXTREME
    }

    private fun buildLaneRoute(
        id: String,
        name: String,
        grade: String,
        difficultyLevel: Int,
        cragId: String,
        cragName: String,
        cragGradeRange: String,
        description: String,
        width: Float,
        height: Float,
        laneX: Float,
        anchorY: Float,
        overhangPercent: Int,
        zones: List<WallZone>,
        style: LaneHoldStyle
    ): ClimbingRoute {
        val prefix = id.take(8)
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun addHold(
            dx: Float,
            y: Float,
            type: HoldType,
            w: Float,
            hgt: Float,
            rot: Float = 0f,
            start: Boolean = false
        ) {
            idx++
            holds += RockHold(
                id = "${prefix}_$idx",
                x = (laneX + dx).coerceIn(0.95f, width - 0.95f),
                y = y,
                width = w,
                height = hgt,
                type = type,
                rotationDeg = rot,
                chalkLevel = if (type == HoldType.FOOTHOLD) 0.36f else 0.72f,
                isStart = start
            )
        }

        // Start stance holds centered around laneX (low and easily reachable from ground start!)
        val startW = when (style) {
            LaneHoldStyle.BEGINNER_JUGS -> 0.68f
            LaneHoldStyle.SLAB_CLASSIC -> 0.62f
            LaneHoldStyle.VERTICAL_CRIMP -> 0.56f
            else -> 0.52f
        }
        addHold(-0.38f, 0.58f, HoldType.LEDGE, startW, 0.25f, -3f, start = true) // LF
        addHold(0.38f, 0.62f, HoldType.LEDGE, startW, 0.25f, 3f, start = true)   // RF
        addHold(-0.48f, 1.54f, HoldType.JUG, startW, 0.29f, -5f, start = true)   // LH
        addHold(0.48f, 1.62f, HoldType.JUG, startW, 0.29f, 5f, start = true)     // RH

        val stepPattern = when (style) {
            LaneHoldStyle.BEGINNER_JUGS -> listOf(
                HoldType.JUG, HoldType.LEDGE, HoldType.JUG, HoldType.LEDGE, HoldType.JUG, HoldType.PINCH
            )
            LaneHoldStyle.SLAB_CLASSIC -> listOf(
                HoldType.JUG, HoldType.LEDGE, HoldType.PINCH, HoldType.JUG, HoldType.LEDGE, HoldType.CRIMP
            )
            LaneHoldStyle.VERTICAL_CRIMP -> listOf(
                HoldType.JUG, HoldType.PINCH, HoldType.CRIMP, HoldType.LEDGE, HoldType.SLOPER, HoldType.CRIMP
            )
            LaneHoldStyle.STEEP_TECHNICAL -> listOf(
                HoldType.PINCH, HoldType.OVERHANG_HOLD, HoldType.SLOPER, HoldType.JUG, HoldType.CRIMP, HoldType.OVERHANG_HOLD
            )
            LaneHoldStyle.OVERHANG_POWER -> listOf(
                HoldType.OVERHANG_HOLD, HoldType.CRIMP, HoldType.JUG, HoldType.SLOPER, HoldType.OVERHANG_HOLD, HoldType.PINCH
            )
            LaneHoldStyle.ROOF_EXTREME -> listOf(
                HoldType.OVERHANG_HOLD, HoldType.CRIMP, HoldType.SLOPER, HoldType.OVERHANG_HOLD, HoldType.JUG, HoldType.CRIMP
            )
        }

        val laneSeed = id.hashCode().toFloat() * 0.13f
        var y = 1.08f
        var step = 0
        while (y < anchorY - 0.35f) {
            val wave = kotlin.math.sin(step * 1.15f + laneSeed) * 0.56f
            val side = if (step % 2 == 0) -1f else 1f
            // Main handhold on alternating left/right zigzag
            val type = stepPattern[step % stepPattern.size]
            val baseW = when (type) {
                HoldType.JUG -> if (style == LaneHoldStyle.BEGINNER_JUGS) 0.66f else 0.56f
                HoldType.LEDGE -> 0.68f
                HoldType.SLOPER -> 0.55f
                HoldType.CRIMP -> 0.44f
                HoldType.PINCH -> 0.48f
                HoldType.OVERHANG_HOLD -> 0.46f
                HoldType.FOOTHOLD -> 0.42f
            }
            val baseH = when (type) {
                HoldType.JUG, HoldType.SLOPER -> 0.29f
                HoldType.LEDGE -> 0.27f
                HoldType.PINCH -> 0.35f
                HoldType.CRIMP -> 0.19f
                HoldType.OVERHANG_HOLD -> 0.24f
                HoldType.FOOTHOLD -> 0.21f
            }
            val rot = side * (3f + (step % 4) * 2.5f)
            addHold(wave * 0.65f + side * 0.34f, y + 0.32f, type, baseW, baseH, rot)

            // Companion foothold positioned logically below/opposite
            addHold(
                -side * 0.36f + wave * 0.35f,
                y,
                HoldType.FOOTHOLD,
                if (difficultyLevel <= 2) 0.46f else 0.38f,
                0.21f,
                -side * 3f
            )

            // Extra friendly ledges on beginner/moderate routes for relaxed clipping stances
            if (difficultyLevel <= 2 && step % 3 == 1) {
                addHold(
                    0.05f * side,
                    y + 0.16f,
                    HoldType.LEDGE,
                    0.68f,
                    0.27f,
                    0f
                )
            }

            y += if (difficultyLevel <= 2) 0.62f else 0.66f
            step++
        }

        // Summit jug pair right beneath the anchor bolt
        addHold(-0.36f, anchorY - 0.38f, HoldType.JUG, 0.64f, 0.30f, -3f)
        addHold(0.36f, anchorY - 0.34f, HoldType.JUG, 0.64f, 0.30f, 3f)

        // Bolts placed cleanly along the lane up to the anchor
        val bolts = mutableListOf<QuickdrawBolt>()
        var by = 2.95f
        var bIdx = 1
        while (by < anchorY - 1.2f) {
            val swayX = kotlin.math.sin(bIdx * 1.4f + laneSeed) * 0.16f
            bolts += QuickdrawBolt("${prefix}_b$bIdx", laneX + swayX, by)
            by += 2.35f
            bIdx++
        }
        bolts += QuickdrawBolt("${prefix}_top", laneX, anchorY, isAnchor = true)

        return ClimbingRoute(
            id = id,
            name = name,
            grade = grade,
            difficultyLevel = difficultyLevel,
            cragArea = "$cragName · UIAA $grade",
            description = description,
            heightMeters = height,
            overhangPercent = overhangPercent,
            widthMeters = width,
            zones = zones,
            holds = holds,
            bolts = bolts,
            startLeftHand = "${prefix}_3",
            startRightHand = "${prefix}_4",
            startLeftFoot = "${prefix}_1",
            startRightFoot = "${prefix}_2",
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = cragGradeRange,
            laneCenterX = laneX
        )
    }
}
