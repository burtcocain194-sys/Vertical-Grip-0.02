package com.example.engine3d

import android.opengl.GLES30
import com.example.model.EnvironmentTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Modular 3D world scenery renderer giving EVERY Career Level its own authentic backdrop:
 * - PLAYGROUND_PYRAMID (Level 1): Sunlit park, sandbox, wooden fence, trees, red geodesic rope pyramid
 * - MEDITERRANEAN_COVE (Level 2): Turquoise Aegean sea, surf foam, distant island, sailboat, sunlit cliff & top ledge
 * - INDOOR_GYM (Level 3): Real modern birch/slate Kletterhalle with angled plywood panels, T-nuts, skylights, blue mats & side ropes
 * - INDOOR_LEAD_ARENA (Level 4): Dramatic dark charcoal/amber competition Lead Arena with volumes, truss gantry, floodlights & barrier rail
 * - OUTDOOR_CRAG (Level 5): Alpine limestone crag with mountain peaks, pine trees & crash pad
 */
object EnvironmentRenderer {

    fun clearColorFor(theme: EnvironmentTheme) {
        when (theme) {
            EnvironmentTheme.PLAYGROUND_PYRAMID -> GLES30.glClearColor(0.38f, 0.68f, 0.94f, 1f)
            EnvironmentTheme.MEDITERRANEAN_COVE -> GLES30.glClearColor(0.20f, 0.68f, 0.94f, 1f)
            EnvironmentTheme.INDOOR_GYM -> GLES30.glClearColor(0.76f, 0.79f, 0.82f, 1f) // Bright airy hall ceiling
            EnvironmentTheme.INDOOR_LEAD_ARENA -> GLES30.glClearColor(0.11f, 0.13f, 0.16f, 1f) // Dramatic comp arena
            EnvironmentTheme.OUTDOOR_CRAG -> GLES30.glClearColor(0.18f, 0.25f, 0.32f, 1f)
        }
    }

    fun isIndoor(theme: EnvironmentTheme): Boolean =
        theme == EnvironmentTheme.INDOOR_GYM || theme == EnvironmentTheme.INDOOR_LEAD_ARENA

    fun renderBackdrop(
        theme: EnvironmentTheme,
        elapsedMs: Long,
        worldWidth: Float,
        worldHeight: Float,
        drawBox: (pos: Vec3, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit,
        drawSphere: (pos: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit,
        drawCyl: (a: Vec3, b: Vec3, radius: Float, r: Float, g: Float, blue: Float, rough: Float) -> Unit,
        drawMountains: () -> Unit,
        drawRockCliff: () -> Unit,
        drawPine: (pos: Vec3, scale: Float) -> Unit = { _, _ -> },
        drawCloud: (pos: Vec3, scale: Float) -> Unit = { _, _ -> },
        drawTriangulatedWall: (w: Float, h: Float, isLeadArena: Boolean) -> Unit = { _, _, _ -> },
        textures: ProceduralTextureSet? = null,
        bindWorldTex: (Int, Float, Float) -> Unit = { _, _, _ -> },
        bindNoTex: () -> Unit = {}
    ) {
        val cx = worldWidth * 0.5f
        when (theme) {
            EnvironmentTheme.PLAYGROUND_PYRAMID -> renderPlayground(cx, drawBox, drawSphere, drawCyl, drawMountains, drawPine, drawCloud, textures, bindWorldTex, bindNoTex)
            EnvironmentTheme.MEDITERRANEAN_COVE -> renderGreekCove(cx, elapsedMs, drawBox, drawSphere, drawCyl, drawRockCliff, drawPine, textures, bindWorldTex, bindNoTex)
            EnvironmentTheme.INDOOR_GYM -> renderIndoorClimbingGym(cx, worldWidth, worldHeight, drawBox, drawCyl, drawTriangulatedWall, textures, bindWorldTex, bindNoTex)
            EnvironmentTheme.INDOOR_LEAD_ARENA -> renderIndoorLeadArena(cx, worldWidth, worldHeight, drawBox, drawSphere, drawCyl, drawTriangulatedWall, textures, bindWorldTex, bindNoTex)
            EnvironmentTheme.OUTDOOR_CRAG -> renderOutdoorCrag(cx, drawBox, drawMountains, drawRockCliff, drawPine, drawCloud, textures, bindWorldTex, bindNoTex)
        }
        bindNoTex()
    }

    private fun renderPlayground(
        cx: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawMountains: () -> Unit,
        drawPine: (Vec3, Float) -> Unit,
        drawCloud: (Vec3, Float) -> Unit,
        textures: ProceduralTextureSet?,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit
    ) {
        // Distant organic mountain range (soft wispy clouds rendered seamlessly inside SKY_FRAGMENT)
        drawMountains()

        // Manicured textured park lawn & calm blue lake strip behind the timber frame
        textures?.let { bindWorldTex(it.parkGrass, 0.35f, 0.65f) }
        drawBox(Vec3(cx, -0.36f, 1.5f), 34f, 0.40f, 22f, 0.32f, 0.58f, 0.26f, 0.96f)
        bindNoTex()
        drawBox(Vec3(cx, -0.14f, -6.5f), 36f, 0.14f, 8.2f, 0.16f, 0.52f, 0.78f, 0.30f)

        // Soft woodchip/gravel fall-protection safety zone framed by wooden timber sleepers
        textures?.let { bindWorldTex(it.outdoorGround, 0.55f, 0.48f) }
        drawBox(Vec3(cx, -0.09f, 0.62f), 6.8f, 0.18f, 5.9f, 0.80f, 0.67f, 0.47f, 0.98f)
        drawBox(Vec3(cx, -0.07f, 0.62f), 5.6f, 0.16f, 4.7f, 0.84f, 0.72f, 0.52f, 0.98f)
        textures?.let { bindWorldTex(it.woodGrain, 0.95f, 0.65f) }
        val timberR = 0.46f; val timberG = 0.31f; val timberB = 0.20f
        drawBox(Vec3(cx, 0.02f, -2.32f), 6.9f, 0.20f, 0.22f, timberR, timberG, timberB, 0.90f)
        drawBox(Vec3(cx, 0.02f, 3.56f), 6.9f, 0.20f, 0.22f, timberR, timberG, timberB, 0.90f)
        drawBox(Vec3(cx - 3.40f, 0.02f, 0.62f), 0.22f, 0.20f, 5.9f, timberR, timberG, timberB, 0.90f)
        drawBox(Vec3(cx + 3.40f, 0.02f, 0.62f), 0.22f, 0.20f, 5.9f, timberR, timberG, timberB, 0.90f)

        // Sturdy timber anchor frame flanking the pyramid (matches bottom-left reference!)
        for (side in listOf(-1f, 1f)) {
            val px = cx + side * 2.95f
            drawBox(Vec3(px, 2.35f, -0.35f), 0.26f, 4.9f, 0.26f, 0.38f, 0.26f, 0.18f, 0.92f)
            drawBox(Vec3(px, 4.82f, -0.35f), 0.34f, 0.16f, 0.34f, 0.28f, 0.20f, 0.14f, 0.90f)
        }
        bindNoTex()

        // Low-poly layered pine trees framing the scene
        drawPine(Vec3(cx - 5.2f, -0.15f, -3.6f), 1.35f)
        drawPine(Vec3(cx - 3.8f, -0.15f, -4.4f), 1.15f)
        drawPine(Vec3(cx + 3.9f, -0.15f, -4.2f), 1.28f)
        drawPine(Vec3(cx + 5.6f, -0.15f, -3.4f), 1.48f)

        // Detailed slatted wooden park bench on right flank
        val benchX = cx + 4.55f; val benchZ = -1.10f
        for (sz in listOf(-0.14f, 0.0f, 0.14f)) {
            drawBox(Vec3(benchX, 0.44f, benchZ + sz), 1.68f, 0.045f, 0.11f, 0.56f, 0.36f, 0.20f, 0.88f)
        }
        for (sy in listOf(0.68f, 0.84f)) {
            drawBox(Vec3(benchX, sy, benchZ - 0.21f), 1.68f, 0.10f, 0.045f, 0.52f, 0.33f, 0.18f, 0.88f)
        }
        for (lx in listOf(benchX - 0.70f, benchX + 0.70f)) {
            drawCyl(Vec3(lx, -0.12f, benchZ - 0.18f), Vec3(lx, 0.90f, benchZ - 0.22f), 0.032f, 0.18f, 0.20f, 0.23f, 0.42f)
            drawCyl(Vec3(lx, -0.12f, benchZ + 0.16f), Vec3(lx, 0.62f, benchZ + 0.16f), 0.032f, 0.18f, 0.20f, 0.23f, 0.42f)
        }

        // === HERO STRUCTURE: Low-Poly Red Braided Rope Net Pyramid (chunky crimson rope nodes!) ===
        val mastBottom = Vec3(cx, -0.05f, -0.56f)
        val mastTop = Vec3(cx, 5.12f, -0.34f)
        drawCyl(Vec3(cx, -0.12f, -0.56f), Vec3(cx, 0.14f, -0.56f), 0.38f, 0.60f, 0.62f, 0.64f, 0.90f)
        drawCyl(mastBottom, mastTop, 0.135f, 0.66f, 0.70f, 0.74f, 0.30f)
        for (t in listOf(0.24f, 0.48f, 0.72f, 0.90f)) {
            val cp = mastBottom + (mastTop - mastBottom) * t
            drawCyl(cp + Vec3(0f, -0.05f, 0f), cp + Vec3(0f, 0.05f, 0f), 0.29f, 0.20f, 0.23f, 0.27f, 0.40f)
        }
        drawCyl(Vec3(cx, 4.44f, -0.06f), Vec3(cx, 4.54f, -0.06f), 0.34f, 0.94f, 0.76f, 0.18f, 0.45f)
        drawSphere(mastTop + Vec3(0f, 0.14f, 0f), 0.22f, 0.80f, 0.16f, 0.14f, 0.45f)

        val ropeR = 0.78f; val ropeG = 0.16f; val ropeB = 0.14f
        val nodeR = 0.64f; val nodeG = 0.12f; val nodeB = 0.10f
        val spokes = 8
        val baseRadius = 2.68f
        val rings = listOf(0.0f, 0.23f, 0.46f, 0.69f, 0.90f)
        fun ringPt(ringT: Float, angle: Float): Vec3 {
            val rad = baseRadius * (1f - ringT * 0.86f)
            return Vec3(cx + cos(angle) * rad, ringT * 4.82f, -0.44f + sin(angle) * rad * 0.34f)
        }
        val topHub = mastBottom + (mastTop - mastBottom) * 0.90f
        for (s in 0 until spokes) {
            val a = (s.toFloat() / spokes) * 2f * PI.toFloat()
            val aNext = ((s + 1).toFloat() / spokes) * 2f * PI.toFloat()
            val anchorPt = ringPt(0f, a)
            drawCyl(anchorPt, topHub, 0.030f, ropeR, ropeG, ropeB, 0.88f)
            for (ri in 0 until rings.size - 1) {
                val p00 = ringPt(rings[ri], a)
                val p01 = ringPt(rings[ri], aNext)
                val p10 = ringPt(rings[ri + 1], a)
                val p11 = ringPt(rings[ri + 1], aNext)
                drawCyl(p00, p01, 0.028f, ropeR, ropeG, ropeB, 0.88f)
                drawCyl(p00, p11, 0.022f, ropeR, ropeG, ropeB, 0.88f)
                drawCyl(p01, p10, 0.022f, ropeR, ropeG, ropeB, 0.88f)
                drawSphere(p00, 0.068f, nodeR, nodeG, nodeB, 0.82f)
            }
        }

        // Front climbable rope web aligned EXACTLY with CareerRoutes.spielplatzPyramide()!
        val netRows = listOf(
            0.62f to listOf(cx - 0.76f, cx, cx + 0.76f),
            1.48f to listOf(cx - 0.64f, cx, cx + 0.64f),
            2.28f to listOf(cx - 0.54f, cx, cx + 0.54f),
            3.06f to listOf(cx - 0.44f, cx, cx + 0.44f),
            3.82f to listOf(cx - 0.32f, cx, cx + 0.32f),
            4.46f to listOf(cx)
        )
        val webZ = 0.028f
        for (ry in netRows.indices) {
            val (y, xs) = netRows[ry]
            for (ci in xs.indices) {
                val x = xs[ci]
                // Chunky faceted crimson rope junction node (matches bottom-left reference!)
                drawSphere(Vec3(x, y, webZ), 0.072f, nodeR, nodeG, nodeB, 0.80f)
                if (ci < xs.lastIndex) {
                    drawCyl(Vec3(x, y, webZ), Vec3(xs[ci + 1], y, webZ), 0.032f, ropeR, ropeG, ropeB, 0.88f)
                }
                if (ry < netRows.lastIndex) {
                    val (yUp, xsUp) = netRows[ry + 1]
                    if (xsUp.size == 1) {
                        drawCyl(Vec3(x, y, webZ), Vec3(xsUp[0], yUp, webZ), 0.028f, ropeR, ropeG, ropeB, 0.88f)
                    } else {
                        drawCyl(Vec3(x, y, webZ), Vec3(xsUp[ci], yUp, webZ), 0.028f, ropeR, ropeG, ropeB, 0.88f)
                        if (ci < xs.lastIndex) {
                            drawCyl(Vec3(x, y, webZ), Vec3(xsUp[ci + 1], yUp, webZ), 0.024f, ropeR, ropeG, ropeB, 0.88f)
                            drawCyl(Vec3(xs[ci + 1], y, webZ), Vec3(xsUp[ci], yUp, webZ), 0.024f, ropeR, ropeG, ropeB, 0.88f)
                        }
                    }
                }
            }
        }
    }

    private fun renderGreekCove(
        cx: Float,
        elapsedMs: Long,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawRockCliff: () -> Unit,
        drawPine: (Vec3, Float) -> Unit,
        textures: ProceduralTextureSet?,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit
    ) {
        val shimmer = sin(elapsedMs * 0.0028f) * 0.042f

        // Wide deep-turquoise glossy Aegean sea with sunlit specular sheen & animated surf foam
        drawBox(Vec3(cx, -0.05f, 4.4f), 48f, 0.25f, 26f, 0.05f, 0.36f + shimmer, 0.56f + shimmer * 1.2f, 0.08f)
        drawBox(Vec3(cx, 0.08f, 1.4f), 16f, 0.04f, 1.8f, 0.10f, 0.54f + shimmer, 0.72f + shimmer, 0.12f)
        drawBox(Vec3(cx, 0.095f, 0.62f + shimmer * 1.5f), 14.2f, 0.035f, 0.55f, 0.90f, 0.96f, 0.98f, 0.68f)

        // Distant Greek limestone headlands & Cycladic white cliffside houses
        textures?.let { bindWorldTex(it.rockDetail, 0.14f, 0.52f) }
        drawSphere(Vec3(cx - 10.5f, 1.5f, -12.0f), 4.8f, 0.72f, 0.69f, 0.63f, 0.95f)
        drawSphere(Vec3(cx + 11.2f, 2.0f, -13.2f), 5.4f, 0.69f, 0.66f, 0.60f, 0.95f)
        bindNoTex()
        for ((hx, hy, hz) in listOf(
            Triple(cx - 9.4f, 5.2f, -10.8f),
            Triple(cx - 8.7f, 5.0f, -10.5f),
            Triple(cx + 9.8f, 5.9f, -11.4f)
        )) {
            drawBox(Vec3(hx, hy, hz), 0.72f, 0.56f, 0.62f, 0.97f, 0.96f, 0.93f, 0.85f)
            drawSphere(Vec3(hx, hy + 0.40f, hz), 0.28f, 0.14f, 0.44f, 0.78f, 0.42f)
        }
        // Mediterranean pines crowning the sunlit rock rim
        for (ox in listOf(1.2f, 3.8f, 6.4f, 8.6f)) {
            drawPine(Vec3(ox, 4.15f, -0.55f), 0.85f)
        }
        val boatX = cx + 7.2f + sin(elapsedMs * 0.0005f) * 0.45f
        drawBox(Vec3(boatX, 0.22f, 9.2f), 0.95f, 0.18f, 0.38f, 0.95f, 0.94f, 0.90f, 0.48f)
        drawCyl(Vec3(boatX, 0.30f, 9.2f), Vec3(boatX, 1.50f, 9.2f), 0.025f, 0.85f, 0.85f, 0.85f, 0.32f)
        drawBox(Vec3(boatX + 0.19f, 0.94f, 9.2f), 0.36f, 0.84f, 0.04f, 0.98f, 0.97f, 0.94f, 0.78f)

        drawRockCliff()
        // Sunlit warm flat limestone jumping plateau on the TOP-RIGHT (matches anchorBolt at 10.05, 3.18)
        textures?.let { bindWorldTex(it.rockDetail, 0.45f, 0.65f) }
        drawBox(Vec3(10.15f, 3.05f, 0.32f), 3.2f, 0.26f, 1.45f, 0.86f, 0.81f, 0.72f, 0.88f)
        drawBox(Vec3(10.15f, 2.86f, 0.12f), 3.4f, 0.16f, 1.15f, 0.75f, 0.70f, 0.61f, 0.90f)
        bindNoTex()
    }

    /**
     * Level 3 — Faceted Low-Poly Indoor Climbing Gym (matching top-left of reference image!):
     * Large diagonal triangular plywood facets in warm taupe, pale sand, olive-grey & slate-blue,
     * shared bolted 3D climbing volumes (edge < 120° grabbable!), blue mats & trusses.
     */
    private fun renderIndoorClimbingGym(
        cx: Float,
        worldWidth: Float,
        worldHeight: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawTriangulatedWall: (Float, Float, Boolean) -> Unit,
        textures: ProceduralTextureSet?,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit
    ) {
        textures?.let { bindWorldTex(it.hallMat, 0.45f, 0.60f) }
        drawBox(Vec3(cx, -0.18f, 2.8f), 30f, 0.36f, 18f, 0.28f, 0.30f, 0.33f, 0.94f)
        drawBox(Vec3(cx, 0.10f, 1.65f), worldWidth + 4.8f, 0.32f, 3.3f, 0.24f, 0.36f, 0.52f, 0.92f)
        bindNoTex()
        for (mx in listOf(cx - 3.0f, cx - 1.5f, cx, cx + 1.5f, cx + 3.0f)) {
            drawBox(Vec3(mx, 0.262f, 1.65f), 0.018f, 0.012f, 3.28f, 0.11f, 0.24f, 0.42f, 0.94f)
        }
        drawBox(Vec3(cx, 0.265f, 3.28f), worldWidth + 4.8f, 0.04f, 0.12f, 0.92f, 0.74f, 0.18f, 0.84f)

        // Chalk bucket prop
        drawCyl(Vec3(cx + 2.35f, 0.26f, 1.55f), Vec3(cx + 2.35f, 0.56f, 1.55f), 0.12f, 0.22f, 0.25f, 0.29f, 0.90f)
        drawCyl(Vec3(cx + 2.35f, 0.55f, 1.55f), Vec3(cx + 2.35f, 0.60f, 1.55f), 0.112f, 0.94f, 0.93f, 0.90f, 0.98f)

        // Wooden rest benches along the mat edge
        textures?.let { bindWorldTex(it.woodGrain, 0.85f, 0.55f) }
        for (bx in listOf(cx - 2.6f, cx + 2.6f)) {
            drawBox(Vec3(bx, 0.44f, 3.85f), 1.65f, 0.07f, 0.42f, 0.64f, 0.50f, 0.34f, 0.88f)
            bindNoTex()
            drawBox(Vec3(bx - 0.66f, 0.22f, 3.85f), 0.09f, 0.42f, 0.36f, 0.24f, 0.26f, 0.30f, 0.60f)
            drawBox(Vec3(bx + 0.66f, 0.22f, 3.85f), 0.09f, 0.42f, 0.36f, 0.24f, 0.26f, 0.30f, 0.60f)
            textures?.let { bindWorldTex(it.woodGrain, 0.85f, 0.55f) }
        }
        bindNoTex()

        // Architectural side hall walls with daylight windows
        for (side in listOf(-1f, 1f)) {
            val wx = cx + side * 6.8f
            drawBox(Vec3(wx, 5.2f, 2.2f), 0.35f, 12.5f, 14f, 0.72f, 0.74f, 0.76f, 0.96f)
            for (wz in listOf(2.4f, 5.0f)) {
                drawBox(Vec3(wx - side * 0.20f, 5.4f, wz), 0.08f, 4.2f, 1.9f, 0.80f, 0.89f, 0.96f, 0.28f)
            }
        }

        // Hero triangulated faceted plywood wall (textured M10 T-nut + plain matte panels!)
        drawTriangulatedWall(worldWidth, worldHeight + 0.6f, false)

        // Shared 3D bolted volumes matching IndoorRoutes.gymVolumes (textured plain plywood!)
        textures?.let { bindWorldTex(it.plywoodPlain, 0.9f, 0.62f) }
        for (v in com.example.data.IndoorRoutes.gymVolumes.take(3)) {
            drawBox(Vec3(v.cx, v.cy, v.depth * 0.35f), v.width, v.height, v.depth, v.r, v.g, v.b, 0.92f)
        }
        bindNoTex()

        // Crisp numbered route base tag cards mounted neatly at each route lane
        for (route in com.example.data.IndoorRoutes.allRoutes) {
            drawBox(Vec3(route.tagX, 0.44f, 0.025f), 0.26f, 0.32f, 0.018f, 0.96f, 0.95f, 0.92f, 0.80f)
            drawBox(Vec3(route.tagX, 0.44f, 0.036f), 0.22f, 0.28f, 0.018f, route.r, route.g, route.b, 0.72f)
        }

        // Angled adjacent hall walls
        drawBox(Vec3(-1.4f, worldHeight * 0.5f, 0.9f), 2.2f, worldHeight + 1.0f, 0.30f, 0.26f, 0.37f, 0.48f, 0.92f)
        drawBox(Vec3(worldWidth + 1.4f, worldHeight * 0.5f, 0.9f), 2.2f, worldHeight + 1.0f, 0.30f, 0.60f, 0.54f, 0.44f, 0.92f)

        // Structural steel ceiling trusses & linear LED skylight strips
        drawBox(Vec3(cx, worldHeight + 1.65f, 2.8f), 16f, 0.20f, 12f, 0.66f, 0.68f, 0.72f, 0.96f)
        for (tx in listOf(-0.8f, cx, worldWidth + 0.8f)) {
            drawBox(Vec3(tx, worldHeight + 1.38f, 2.2f), 0.16f, 0.24f, 8.5f, 0.22f, 0.24f, 0.27f, 0.52f)
        }
        drawBox(Vec3(cx - 1.8f, worldHeight + 1.24f, 2.6f), 1.4f, 0.06f, 4.4f, 0.97f, 0.98f, 0.99f, 0.20f)
        drawBox(Vec3(cx + 1.8f, worldHeight + 1.24f, 2.6f), 1.4f, 0.06f, 4.4f, 0.97f, 0.98f, 0.99f, 0.20f)

        drawCyl(Vec3(-0.5f, worldHeight - 0.1f, 0.28f), Vec3(worldWidth + 0.5f, worldHeight - 0.1f, 0.28f), 0.055f, 0.35f, 0.38f, 0.42f, 0.35f)
        drawCyl(Vec3(1.1f, 0.26f, 0.25f), Vec3(1.1f, worldHeight - 0.1f, 0.25f), 0.018f, 0.18f, 0.62f, 0.50f, 0.86f)
        drawCyl(Vec3(worldWidth - 1.1f, 0.26f, 0.25f), Vec3(worldWidth - 1.1f, worldHeight - 0.1f, 0.25f), 0.018f, 0.82f, 0.36f, 0.24f, 0.86f)
    }

    /**
     * Level 4 — Faceted Competition Indoor Lead Arena:
     * Dramatic dark slate-blue, charcoal & taupe triangulated panels with amber highlights.
     */
    private fun renderIndoorLeadArena(
        cx: Float,
        worldWidth: Float,
        worldHeight: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawTriangulatedWall: (Float, Float, Boolean) -> Unit,
        textures: ProceduralTextureSet?,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit
    ) {
        textures?.let { bindWorldTex(it.hallMat, 0.45f, 0.65f) }
        drawBox(Vec3(cx, -0.18f, 2.5f), 30f, 0.36f, 18f, 0.14f, 0.15f, 0.18f, 0.94f)
        drawBox(Vec3(cx, 0.12f, 1.65f), worldWidth + 4.8f, 0.32f, 3.2f, 0.26f, 0.28f, 0.31f, 0.92f)
        bindNoTex()
        drawBox(Vec3(cx, 0.285f, 2.85f), worldWidth + 4.6f, 0.04f, 0.55f, 0.86f, 0.38f, 0.16f, 0.84f)

        drawBox(Vec3(cx - 6.8f, 5.2f, 2.0f), 0.35f, 12.5f, 14f, 0.14f, 0.16f, 0.20f, 0.96f)
        drawBox(Vec3(cx + 6.8f, 5.2f, 2.0f), 0.35f, 12.5f, 14f, 0.14f, 0.16f, 0.20f, 0.96f)

        drawCyl(Vec3(-2.0f, 0.95f, 3.2f), Vec3(worldWidth + 2.0f, 0.95f, 3.2f), 0.032f, 0.72f, 0.74f, 0.78f, 0.38f)
        for (px in listOf(-1.6f, 0.8f, worldWidth - 0.8f, worldWidth + 1.6f)) {
            drawCyl(Vec3(px, 0.15f, 3.2f), Vec3(px, 0.98f, 3.2f), 0.030f, 0.45f, 0.48f, 0.52f, 0.44f)
        }

        // Dramatic triangulated faceted plywood panels for the Lead Arena
        drawTriangulatedWall(worldWidth, worldHeight + 0.6f, true)

        // Shared 3D Lead Arena volumes matching IndoorRoutes.gymVolumes.drop(3)
        textures?.let { bindWorldTex(it.plywoodPlain, 0.9f, 0.62f) }
        for (v in com.example.data.IndoorRoutes.gymVolumes.drop(3)) {
            drawBox(Vec3(v.cx, v.cy, v.depth * 0.35f), v.width, v.height, v.depth, v.r, v.g, v.b, 0.90f)
        }
        bindNoTex()

        drawCyl(Vec3(-1.5f, worldHeight + 0.6f, 1.4f), Vec3(worldWidth + 1.5f, worldHeight + 0.6f, 1.4f), 0.085f, 0.66f, 0.68f, 0.72f, 0.34f)
        for (lx in listOf(1.6f, cx, worldWidth - 1.6f)) {
            drawSphere(Vec3(lx, worldHeight + 0.42f, 1.5f), 0.16f, 1.0f, 0.92f, 0.74f, 0.20f)
        }
        drawBox(Vec3(0.45f, worldHeight * 0.5f, 0.08f), 0.08f, worldHeight, 0.04f, 0.92f, 0.72f, 0.22f, 0.76f)
        drawBox(Vec3(worldWidth - 0.45f, worldHeight * 0.5f, 0.08f), 0.08f, worldHeight, 0.04f, 0.92f, 0.72f, 0.22f, 0.76f)
    }

    private fun renderOutdoorCrag(
        cx: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawMountains: () -> Unit,
        drawRockCliff: () -> Unit,
        drawPine: (Vec3, Float) -> Unit,
        drawCloud: (Vec3, Float) -> Unit,
        textures: ProceduralTextureSet?,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit
    ) {
        drawMountains()
        // Soft wispy cumulus clouds are rendered atmospherically in SKY_FRAGMENT

        // Outdoor forest dirt, gravel stones & roots floor (Bild 3 bottom-left!)
        textures?.let { bindWorldTex(it.outdoorGround, 0.42f, 0.78f) }
        drawBox(Vec3(cx, -0.35f, 2.2f), 28f, 0.4f, 16f, 0.52f, 0.48f, 0.40f, 0.98f)
        textures?.let { bindWorldTex(it.hallMat, 0.70f, 0.55f) }
        drawBox(Vec3(cx, -0.05f, 1.0f), 2.4f, 0.22f, 1.45f, 0.24f, 0.28f, 0.30f, 0.92f)
        bindNoTex()

        // Layered low-poly pine forest framing the limestone crag!
        drawPine(Vec3(-1.4f, -0.15f, -1.6f), 1.55f)
        drawPine(Vec3(-3.0f, -0.15f, -3.2f), 1.85f)
        drawPine(Vec3(-0.3f, -0.15f, -2.8f), 1.25f)
        drawPine(Vec3(cx + 4.4f, -0.15f, -1.8f), 1.65f)
        drawPine(Vec3(cx + 6.0f, -0.15f, -3.1f), 1.90f)
        drawRockCliff()
    }
}
