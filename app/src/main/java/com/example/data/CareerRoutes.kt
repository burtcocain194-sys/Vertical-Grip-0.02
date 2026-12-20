package com.example.data

import com.example.model.ClimbingRoute
import com.example.model.HoldType
import com.example.model.QuickdrawBolt
import com.example.model.RockHold
import com.example.model.WallAngle
import com.example.model.WallZone

object CareerRoutes {

    val all: List<ClimbingRoute> by lazy {
        listOf(
            spielplatzPyramide(),
            griechischeBucht(),
            halleTopRope(),
            halleVorstieg(),
            outdoorProFels(),
            boulderIndoor(),
            boulderOutdoor()
        )
    }

    fun get(id: String): ClimbingRoute? = all.firstOrNull { it.id == id }

    /**
     * Level 1 (6 Jahre): Spielplatz Seilpyramide — friendly wide pyramid rope grid, tutorial for limbs.
     */
    private fun spielplatzPyramide(): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType = HoldType.JUG, start: Boolean = false) {
            idx++
            holds += RockHold("py_$idx", x, y, 0.56f, 0.28f, type, 0f, 0.0f, start)
        }
        // Aligned precisely with the geodesic red rope intersections on the front pyramid net!
        h(2.74f, 0.62f, HoldType.LEDGE, start = true) // py_1 LF
        h(4.26f, 0.62f, HoldType.LEDGE, start = true) // py_2 RF
        h(2.86f, 1.48f, HoldType.JUG, start = true)   // py_3 LH
        h(4.14f, 1.48f, HoldType.JUG, start = true)   // py_4 RH

        h(3.50f, 0.62f, HoldType.FOOTHOLD)
        h(3.50f, 1.48f, HoldType.JUG)
        h(2.96f, 2.28f, HoldType.JUG)
        h(3.50f, 2.28f, HoldType.JUG)
        h(4.04f, 2.28f, HoldType.JUG)
        h(3.06f, 3.06f, HoldType.JUG)
        h(3.50f, 3.06f, HoldType.JUG)
        h(3.94f, 3.06f, HoldType.JUG)
        h(3.18f, 3.82f, HoldType.JUG)
        h(3.50f, 3.82f, HoldType.JUG)
        h(3.82f, 3.82f, HoldType.JUG)
        h(3.50f, 4.46f, HoldType.JUG)

        return ClimbingRoute(
            id = "karriere_l1_spielplatz",
            name = "Spielplatz-Pyramide",
            grade = "TUT",
            difficultyLevel = 1,
            cragArea = "Spielplatz · 6 Jahre",
            description = "Großes Klettergerüst mit Seilnetz zum spielerischen Lernen der Hand- und Fußsteuerung.",
            heightMeters = 5.6f,
            overhangPercent = 0,
            zones = listOf(WallZone(0f, 5.6f, WallAngle.SLAB, 0f)),
            holds = holds,
            bolts = listOf(QuickdrawBolt("py_top", 3.50f, 4.40f, isAnchor = true)),
            startLeftHand = "py_3",
            startRightHand = "py_4",
            startLeftFoot = "py_1",
            startRightFoot = "py_2"
        )
    }

    /**
     * Level 2 (10 Jahre): Griechische Bucht — LONG SIDEWAYS coastal traverse (~12m wide)
     * low over turquoise Aegean sea, finishing by climbing ALL THE WAY UP onto a flat rock plateau
     * where the climber stands proudly, cheers, and jumps into the water!
     */
    private fun griechischeBucht(): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType, w: Float = 0.62f, hgt: Float = 0.28f, start: Boolean = false) {
            idx++
            holds += RockHold("gb_$idx", x, y, w, hgt, type, 0f, 0.14f, start)
        }
        // Start on the FAR LEFT low above the sparkling turquoise sea
        h(1.22f, 0.62f, HoldType.LEDGE, start = true) // gb_1 LF
        h(1.98f, 0.66f, HoldType.LEDGE, start = true) // gb_2 RF
        h(1.28f, 1.62f, HoldType.JUG, start = true)   // gb_3 LH
        h(2.08f, 1.68f, HoldType.LEDGE, start = true) // gb_4 RH

        // Natural sideways traverse bands running ~8 meters across the limestone sea cliff!
        val traverseFeet = listOf(
            2.58f to 0.74f, 3.28f to 0.80f, 3.96f to 0.72f, 4.68f to 0.86f,
            5.42f to 0.96f, 6.18f to 0.88f, 6.92f to 1.00f, 7.64f to 1.08f,
            8.38f to 1.18f, 9.08f to 1.32f, 9.68f to 1.62f, 10.22f to 1.98f,
            9.76f to 2.38f, 10.34f to 2.66f
        )
        for ((fx, fy) in traverseFeet) {
            h(fx, fy, if (fy > 2.2f) HoldType.LEDGE else HoldType.FOOTHOLD, w = 0.68f, hgt = 0.26f)
        }

        val traverseHands = listOf(
            Triple(2.74f, 1.72f, HoldType.JUG),
            Triple(3.42f, 1.84f, HoldType.LEDGE),
            Triple(4.12f, 1.76f, HoldType.PINCH),
            Triple(4.84f, 1.88f, HoldType.JUG),
            Triple(5.58f, 1.98f, HoldType.LEDGE),
            Triple(6.32f, 1.90f, HoldType.SLOPER),
            Triple(7.08f, 2.02f, HoldType.JUG),
            Triple(7.80f, 2.12f, HoldType.LEDGE),
            Triple(8.52f, 2.22f, HoldType.JUG),
            Triple(9.22f, 2.40f, HoldType.LEDGE),
            // Final climb straight UP onto the flat top limestone rock plateau!
            Triple(9.62f, 2.86f, HoldType.JUG),
            Triple(10.38f, 2.94f, HoldType.JUG),
            Triple(9.98f, 3.24f, HoldType.LEDGE)
        )
        for ((hx, hy, type) in traverseHands) {
            h(hx, hy, type, w = 0.64f, hgt = 0.28f)
        }

        return ClimbingRoute(
            id = "karriere_l2_bucht",
            name = "Bucht von Zakynthos",
            grade = "DWS",
            difficultyLevel = 1,
            cragArea = "Mittelmeer · 10 Jahre",
            description = "Lange seitliche Querung über dem Meer ohne Seil. Klettere ganz hoch aufs Felsplateau und springe ins Wasser!",
            heightMeters = 4.6f,
            overhangPercent = 4,
            widthMeters = 12.0f,
            zones = listOf(
                WallZone(0f, 2.6f, WallAngle.VERTICAL, 0.0f),
                WallZone(2.6f, 4.6f, WallAngle.SLAB, 0.0f)
            ),
            holds = holds,
            bolts = listOf(QuickdrawBolt("gb_top", 10.05f, 3.18f, isAnchor = true)),
            startLeftHand = "gb_3",
            startRightHand = "gb_4",
            startLeftFoot = "gb_1",
            startRightFoot = "gb_2"
        )
    }

    /**
     * Level 3 (16 Jahre): Kletterhalle Top-Rope — escalating wall angle, NO clipping UI.
     */
    private fun halleTopRope(): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType, start: Boolean = false) {
            idx++
            holds += RockHold("ht_$idx", x, y, 0.50f, 0.25f, type, 0f, 0.55f, start)
        }
        h(3.06f, 0.58f, HoldType.LEDGE, start = true)
        h(3.92f, 0.62f, HoldType.LEDGE, start = true)
        h(2.94f, 1.88f, HoldType.JUG, start = true)
        h(4.06f, 1.96f, HoldType.JUG, start = true)

        h(3.48f, 1.28f, HoldType.FOOTHOLD)
        h(3.26f, 2.55f, HoldType.JUG)
        h(4.12f, 2.85f, HoldType.PINCH)
        h(2.90f, 3.22f, HoldType.LEDGE)
        h(3.60f, 3.68f, HoldType.CRIMP)
        h(4.24f, 4.18f, HoldType.JUG)
        h(3.10f, 4.66f, HoldType.SLOPER)
        h(3.78f, 5.18f, HoldType.JUG)
        h(2.96f, 5.68f, HoldType.CRIMP)
        h(3.98f, 6.22f, HoldType.PINCH)
        h(3.32f, 6.72f, HoldType.JUG)
        h(3.86f, 7.20f, HoldType.JUG)

        return ClimbingRoute(
            id = "karriere_l3_halle_top",
            name = "Halle Top-Rope",
            grade = "4c",
            difficultyLevel = 1,
            cragArea = "Kletterhalle · 16 Jahre",
            description = "Einsteigerfreundliche Hallenroute im Top-Rope ohne Klippen.",
            heightMeters = 8.6f,
            overhangPercent = 0,
            zones = listOf(
                WallZone(0f, 4.6f, WallAngle.SLAB, 0f),
                WallZone(4.6f, 8.6f, WallAngle.VERTICAL, 0.0f)
            ),
            holds = holds,
            bolts = listOf(QuickdrawBolt("ht_top", 3.52f, 7.10f, isAnchor = true)),
            startLeftHand = "ht_3",
            startRightHand = "ht_4",
            startLeftFoot = "ht_1",
            startRightFoot = "ht_2"
        )
    }

    /**
     * Level 4 (16 Jahre): Kletterhalle Vorstieg — introduces rope grabbing & curved-arc clipping!
     */
    private fun halleVorstieg(): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType, start: Boolean = false) {
            idx++
            holds += RockHold("hv_$idx", x, y, 0.50f, 0.24f, type, 0f, 0.65f, start)
        }
        h(3.06f, 0.58f, HoldType.LEDGE, start = true)
        h(3.92f, 0.62f, HoldType.LEDGE, start = true)
        h(2.94f, 1.88f, HoldType.JUG, start = true)
        h(4.06f, 1.96f, HoldType.JUG, start = true)

        h(3.50f, 1.28f, HoldType.FOOTHOLD)
        h(3.26f, 2.58f, HoldType.JUG)
        h(4.12f, 2.86f, HoldType.LEDGE)
        h(2.96f, 3.32f, HoldType.JUG)
        h(3.66f, 3.82f, HoldType.PINCH)
        h(4.24f, 4.35f, HoldType.JUG)
        h(3.08f, 4.86f, HoldType.CRIMP)
        h(3.74f, 5.42f, HoldType.JUG)
        h(2.98f, 5.96f, HoldType.SLOPER)
        h(4.06f, 6.46f, HoldType.JUG)
        h(3.40f, 7.02f, HoldType.LEDGE)
        h(3.86f, 7.62f, HoldType.JUG)
        h(3.50f, 8.20f, HoldType.JUG)

        val bolts = listOf(
            QuickdrawBolt("hv_b1", 3.55f, 2.95f),
            QuickdrawBolt("hv_b2", 3.60f, 5.15f),
            QuickdrawBolt("hv_b3", 3.45f, 7.25f),
            QuickdrawBolt("hv_top", 3.52f, 8.55f, isAnchor = true)
        )

        return ClimbingRoute(
            id = "karriere_l4_halle_vorstieg",
            name = "Vorstieg Arena",
            grade = "5a",
            difficultyLevel = 2,
            cragArea = "Kletterhalle · 16 Jahre",
            description = "Entspannte Einführung in das Vorstieg-Klippen per Bogenbewegung an den Exen.",
            heightMeters = 9.9f,
            overhangPercent = 6,
            zones = listOf(
                WallZone(0f, 4.8f, WallAngle.SLAB, 0.0f),
                WallZone(4.8f, 9.9f, WallAngle.VERTICAL, 0.08f)
            ),
            holds = holds,
            bolts = bolts,
            startLeftHand = "hv_3",
            startRightHand = "hv_4",
            startLeftFoot = "hv_1",
            startRightFoot = "hv_2"
        )
    }

    /**
     * Level 5 (Erwachsen/Profi): Echter Kletterfels Outdoor mit vollem Vorstieg.
     */
    private fun outdoorProFels(): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType, start: Boolean = false) {
            idx++
            holds += RockHold("op_$idx", x, y, 0.46f, 0.22f, type, 0f, 0.72f, start)
        }
        h(3.06f, 0.58f, HoldType.LEDGE, start = true)
        h(3.92f, 0.62f, HoldType.FOOTHOLD, start = true)
        h(2.92f, 1.94f, HoldType.JUG, start = true)
        h(4.06f, 2.04f, HoldType.PINCH, start = true)

        h(3.48f, 1.32f, HoldType.FOOTHOLD)
        h(3.26f, 2.66f, HoldType.CRIMP)
        h(4.18f, 3.04f, HoldType.OVERHANG_HOLD)
        h(2.86f, 3.52f, HoldType.SLOPER)
        h(3.64f, 4.02f, HoldType.JUG)
        h(4.32f, 4.54f, HoldType.CRIMP)
        h(3.02f, 5.12f, HoldType.OVERHANG_HOLD)
        h(3.84f, 5.66f, HoldType.JUG)
        h(2.94f, 6.24f, HoldType.PINCH)
        h(4.16f, 6.82f, HoldType.SLOPER)
        h(3.42f, 7.38f, HoldType.LEDGE)
        h(4.08f, 7.98f, HoldType.CRIMP)
        h(3.16f, 8.62f, HoldType.OVERHANG_HOLD)
        h(3.82f, 9.24f, HoldType.JUG)
        h(3.50f, 9.86f, HoldType.JUG)

        val bolts = listOf(
            QuickdrawBolt("op_b1", 3.55f, 3.15f),
            QuickdrawBolt("op_b2", 3.62f, 5.55f),
            QuickdrawBolt("op_b3", 3.45f, 7.85f),
            QuickdrawBolt("op_top", 3.52f, 10.25f, isAnchor = true)
        )

        return ClimbingRoute(
            id = "karriere_l5_fels_pro",
            name = "Gipfelgrat Outdoor",
            grade = "6b+",
            difficultyLevel = 4,
            cragArea = "Naturfels · Profi",
            description = "Anspruchsvoller Vorstieg am echten Kalkstein mit steilem Überhang.",
            heightMeters = 11.6f,
            overhangPercent = 38,
            zones = listOf(
                WallZone(0f, 3.6f, WallAngle.VERTICAL, 0.1f),
                WallZone(3.6f, 7.2f, WallAngle.OVERHANG, 0.62f),
                WallZone(7.2f, 11.6f, WallAngle.STEEP, 0.28f)
            ),
            holds = holds,
            bolts = bolts,
            startLeftHand = "op_3",
            startRightHand = "op_4",
            startLeftFoot = "op_1",
            startRightFoot = "op_2"
        )
    }

    private fun boulderIndoor(): ClimbingRoute = boulderingRoute("boulder_indoor", "Indoor Boulder", "Kletterhalle · Training")
    private fun boulderOutdoor(): ClimbingRoute = boulderingRoute("boulder_outdoor", "Outdoor Boulder", "Waldblock · Training")

    private fun boulderingRoute(id: String, name: String, area: String): ClimbingRoute {
        val holds = mutableListOf<RockHold>()
        var idx = 0
        fun h(x: Float, y: Float, type: HoldType, start: Boolean = false) {
            idx++
            holds += RockHold("${id}_$idx", x, y, 0.50f, 0.25f, type, 0f, 0.6f, start)
        }
        h(3.08f, 0.58f, HoldType.LEDGE, start = true)
        h(3.92f, 0.62f, HoldType.LEDGE, start = true)
        h(2.96f, 1.72f, HoldType.JUG, start = true)
        h(4.04f, 1.80f, HoldType.JUG, start = true)
        h(3.48f, 1.22f, HoldType.FOOTHOLD)
        h(3.16f, 2.38f, HoldType.LEDGE)
        h(4.06f, 2.66f, HoldType.JUG)
        h(2.88f, 3.06f, HoldType.JUG)
        h(3.72f, 3.48f, HoldType.JUG)
        h(3.48f, 3.92f, HoldType.LEDGE)

        return ClimbingRoute(
            id = id,
            name = name,
            grade = "Fb 4A",
            difficultyLevel = 1,
            cragArea = area,
            description = "Freies Einsteiger-Bouldern ohne Seil trainiert alle 7 Fähigkeiten gleichzeitig.",
            heightMeters = 5.0f,
            overhangPercent = 4,
            zones = listOf(
                WallZone(0f, 2.6f, WallAngle.SLAB, 0.0f),
                WallZone(2.6f, 5.0f, WallAngle.VERTICAL, 0.08f)
            ),
            holds = holds,
            bolts = listOf(QuickdrawBolt("${id}_top", 3.50f, 3.75f, isAnchor = true)),
            startLeftHand = "${id}_3",
            startRightHand = "${id}_4",
            startLeftFoot = "${id}_1",
            startRightFoot = "${id}_2"
        )
    }
}
