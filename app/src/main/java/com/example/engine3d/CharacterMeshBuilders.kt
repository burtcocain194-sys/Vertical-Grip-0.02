package com.example.engine3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Cohesive, sculpted anatomical 3D character mesh kit faithfully modeled after the 4-stage
 * progression reference (Screenshot_20261220-153044):
 * - Single-piece continuous lofted head (jawline, chin taper, cheeks, forehead, brow, ears, nose)
 * - Cohesive sculpted hair cap with layered bangs, sideburns, crown volume & nape taper
 * - Jaw-hugging sculpted beard + mustache (adult male archetypes)
 * - Molded climbing helmet shell with curved visor, rear lip & side ear cutouts
 * - Athletic V-tapered torso loft (waist -> ribcage -> chest -> shoulders -> neck collar)
 * - Flared short/long sleeve cuffs & trouser/shorts folded hem cuffs
 * - Sculpted grabbing hand with angled thumb & curled finger block
 * - Sculpted hiking/approach boot (collar, instep slope, rounded toe box, heel & rubber sole)
 * - Curved C-shaped tubular harness gear loops
 *
 * Every mesh is compact (80–180 triangles) with crisp flat-chiseled or smooth sculpted normals
 * so the character looks dramatically sharper AND renders in far fewer draw calls for silky FPS.
 */
object CharacterMeshBuilders {

    private class Builder {
        val verts = ArrayList<Float>(1024)
        val inds = ArrayList<Short>(1024)

        fun addTri(a: Vec3, b: Vec3, c: Vec3, smoothNormal: Vec3? = null, u0: Float = 0f, v0: Float = 0f) {
            val n = smoothNormal ?: ((b - a).cross(c - a)).normalized()
            val base = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            for (p in arrayOf(a, b, c)) {
                verts.add(p.x); verts.add(p.y); verts.add(p.z)
                verts.add(n.x); verts.add(n.y); verts.add(n.z)
                verts.add(u0); verts.add(v0)
            }
            inds.add(base)
            inds.add((base + 1).toShort())
            inds.add((base + 2).toShort())
        }

        fun addQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3) {
            addTri(a, b, c)
            addTri(a, c, d)
        }

        /** Adds a closed loft connecting horizontal cross-section rings (bottom to top), outward CCW winding. */
        fun addLoft(rings: List<List<Vec3>>, capBottom: Boolean = true, capTop: Boolean = true, smoothRings: Boolean = false) {
            val sides = rings.first().size
            if (!smoothRings) {
                // Crisp chiseled flat-faceted character look matching Screenshot_20261220-153044!
                for (r in 0 until rings.size - 1) {
                    val r0 = rings[r]
                    val r1 = rings[r + 1]
                    for (i in 0 until sides) {
                        val j = (i + 1) % sides
                        addQuad(r0[j], r0[i], r1[i], r1[j])
                    }
                }
            } else {
                val baseIdx = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
                for (r in rings.indices) {
                    val ring = rings[r]
                    var cy = 0f; var cx = 0f; var cz = 0f
                    for (p in ring) { cx += p.x; cy += p.y; cz += p.z }
                    cx /= sides; cy /= sides; cz /= sides
                    val v = r.toFloat() / (rings.size - 1).coerceAtLeast(1)
                    for (i in 0 until sides) {
                        val p = ring[i]
                        val n = Vec3(p.x - cx, (p.y - cy) * 0.25f, p.z - cz).normalized()
                        verts.add(p.x); verts.add(p.y); verts.add(p.z)
                        verts.add(n.x); verts.add(n.y); verts.add(n.z)
                        verts.add(i.toFloat() / sides); verts.add(v)
                    }
                }
                for (r in 0 until rings.size - 1) {
                    val o0 = (baseIdx + r * sides).toShort()
                    val o1 = (baseIdx + (r + 1) * sides).toShort()
                    for (i in 0 until sides) {
                        val j = (i + 1) % sides
                        inds.add((o0 + j).toShort()); inds.add((o0 + i).toShort()); inds.add((o1 + i).toShort())
                        inds.add((o0 + j).toShort()); inds.add((o1 + i).toShort()); inds.add((o1 + j).toShort())
                    }
                }
            }
            if (capBottom) {
                val bot = rings.first()
                var cx = 0f; var cy = 0f; var cz = 0f
                for (p in bot) { cx += p.x; cy += p.y; cz += p.z }
                val c = Vec3(cx / sides, cy / sides, cz / sides)
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    addTri(c, bot[i], bot[j], Vec3(0f, -1f, 0f))
                }
            }
            if (capTop) {
                val top = rings.last()
                var cx = 0f; var cy = 0f; var cz = 0f
                for (p in top) { cx += p.x; cy += p.y; cz += p.z }
                val c = Vec3(cx / sides, cy / sides, cz / sides)
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    addTri(c, top[j], top[i], Vec3(0f, 1f, 0f))
                }
            }
        }

        fun addWedgeBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, topScaleX: Float = 1f, topScaleZ: Float = 1f, shiftZTop: Float = 0f) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val tx = hx * topScaleX; val tz = hz * topScaleZ
            val b0 = Vec3(cx - hx, cy - hy, cz + hz)
            val b1 = Vec3(cx + hx, cy - hy, cz + hz)
            val b2 = Vec3(cx + hx, cy - hy, cz - hz)
            val b3 = Vec3(cx - hx, cy - hy, cz - hz)
            val t0 = Vec3(cx - tx, cy + hy, cz + tz + shiftZTop)
            val t1 = Vec3(cx + tx, cy + hy, cz + tz + shiftZTop)
            val t2 = Vec3(cx + tx, cy + hy, cz - tz + shiftZTop)
            val t3 = Vec3(cx - tx, cy + hy, cz - tz + shiftZTop)
            addQuad(b0, b1, t1, t0) // +Z front
            addQuad(b2, b3, t3, t2) // -Z back
            addQuad(b1, b2, t2, t1) // +X right
            addQuad(b3, b0, t0, t3) // -X left
            addQuad(t0, t1, t2, t3) // +Y top
            addQuad(b3, b2, b1, b0) // -Y bottom
        }

        /** Adds a closed curved tube along a list of 3D centerline points. */
        fun addTube(points: List<Vec3>, radius: Float, sides: Int = 6) {
            if (points.size < 2) return
            val rings = ArrayList<List<Vec3>>(points.size)
            for (k in points.indices) {
                val p = points[k]
                val tang = when (k) {
                    0 -> (points[1] - p).normalized()
                    points.lastIndex -> (p - points[k - 1]).normalized()
                    else -> (points[k + 1] - points[k - 1]).normalized()
                }
                val ref = if (kotlin.math.abs(tang.y) < 0.85f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
                val u = tang.cross(ref).normalized()
                val v = tang.cross(u).normalized()
                val ring = ArrayList<Vec3>(sides)
                for (i in 0 until sides) {
                    val a = (2.0 * PI * i / sides).toFloat()
                    ring.add(p + u * (cos(a) * radius) + v * (sin(a) * radius))
                }
                rings.add(ring)
            }
            addLoft(rings, capBottom = true, capTop = true, smoothRings = false)
        }

        fun build(): MeshData = MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /** Generates an 8-point sculpted ellipse ring at height y with optional front (+Z) cheek/chin shaping. */
    private fun ringOct(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float = 0f, chinPinch: Float = 0f): List<Vec3> {
        val sides = 10
        val out = ArrayList<Vec3>(sides)
        for (i in 0 until sides) {
            val a = (2.0 * PI * i / sides).toFloat()
            // Angle 0 at +X, pi/2 at +Z (face forward!)
            val sa = sin(a)
            val ca = cos(a)
            val rz = if (sa >= 0f) rzFront else rzBack
            val pinch = if (sa > 0.35f) (1f - chinPinch * sa) else 1f
            out.add(Vec3(ca * rx * pinch, y, zOff + sa * rz))
        }
        return out
    }

    /**
     * Unified sculpted human head facing **+Z** (nose & eyes at +Z; rotate 180° around Y to face -Z wall!).
     * Exact proportions matching the 4 reference figures: defined chin, sculpted jaw, nose bridge,
     * cheekbones, subtle brow ridge & recessed temples + attached ears.
     */
    fun buildSculptedHeadMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(-0.108f, 0.036f, 0.056f, 0.020f, zOff = 0.018f, chinPinch = 0.35f), // pointed chin
            ringOct(-0.078f, 0.066f, 0.088f, 0.052f, zOff = 0.012f, chinPinch = 0.18f), // jawline
            ringOct(-0.038f, 0.086f, 0.102f, 0.084f, zOff = 0.004f, chinPinch = 0.06f), // cheeks / lower ear
            ringOct( 0.010f, 0.094f, 0.106f, 0.102f, zOff = 0.000f),                    // eye / cheekbone plane
            ringOct( 0.055f, 0.096f, 0.106f, 0.106f, zOff = -0.004f),                   // brow / forehead
            ringOct( 0.094f, 0.086f, 0.094f, 0.098f, zOff = -0.008f),                   // upper forehead
            ringOct( 0.120f, 0.056f, 0.062f, 0.068f, zOff = -0.010f)                    // crown
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = false)

        // Sculpted nose bridge wedge protruding cleanly along +Z
        b.addWedgeBox(0f, -0.008f, 0.114f, 0.026f, 0.052f, 0.032f, topScaleX = 0.62f, topScaleZ = 0.48f, shiftZTop = -0.006f)

        // Left & right sculpted ears tucked neatly onto skull sides
        b.addWedgeBox(-0.095f, -0.004f, -0.008f, 0.020f, 0.046f, 0.028f, topScaleX = 0.78f, topScaleZ = 1.1f)
        b.addWedgeBox( 0.095f, -0.004f, -0.008f, 0.020f, 0.046f, 0.028f, topScaleX = 0.78f, topScaleZ = 1.1f)

        return b.build()
    }

    /**
     * Sculpted cohesive hair cap facing +Z: wraps crown, sides, nape, with crisp layered bangs & sideburns.
     */
    fun buildHairMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(0.018f, 0.096f, 0.022f, 0.110f, zOff = -0.044f), // nape & lower back
            ringOct(0.056f, 0.104f, 0.092f, 0.114f, zOff = -0.016f), // temples & forehead rim
            ringOct(0.096f, 0.102f, 0.104f, 0.112f, zOff = -0.012f), // mid hair mass
            ringOct(0.128f, 0.080f, 0.082f, 0.088f, zOff = -0.010f), // sculpted crown
            ringOct(0.144f, 0.038f, 0.040f, 0.044f, zOff = -0.008f)  // hair crest
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = false)

        // Layered front bangs hanging slightly over forehead (+Z)
        b.addWedgeBox(-0.042f, 0.068f, 0.096f, 0.052f, 0.048f, 0.038f, topScaleX = 1.15f, shiftZTop = -0.008f)
        b.addWedgeBox( 0.016f, 0.072f, 0.102f, 0.058f, 0.042f, 0.036f, topScaleX = 1.12f, shiftZTop = -0.010f)
        b.addWedgeBox( 0.062f, 0.066f, 0.086f, 0.044f, 0.046f, 0.036f, topScaleX = 1.05f, shiftZTop = -0.008f)

        // Sideburn locks framing ears (left & right)
        b.addWedgeBox(-0.089f, 0.024f, 0.024f, 0.024f, 0.066f, 0.038f, topScaleX = 0.85f)
        b.addWedgeBox( 0.089f, 0.024f, 0.024f, 0.024f, 0.066f, 0.038f, topScaleX = 0.85f)

        // Subtle crown tuft ridges for authentic stylized silhouette
        b.addWedgeBox(-0.022f, 0.132f, 0.024f, 0.068f, 0.034f, 0.062f, topScaleX = 0.55f, topScaleZ = 0.65f, shiftZTop = 0.012f)
        b.addWedgeBox( 0.032f, 0.128f, -0.026f, 0.066f, 0.032f, 0.064f, topScaleX = 0.55f, topScaleZ = 0.62f, shiftZTop = -0.014f)

        return b.build()
    }

    /**
     * Jaw-hugging sculpted beard & mustache facing +Z (matches 3rd adult male figure in red tee!).
     */
    fun buildBeardMesh(): MeshData {
        val b = Builder()
        // Chin cup & jaw wrap
        b.addWedgeBox(0f, -0.080f, 0.056f, 0.118f, 0.062f, 0.088f, topScaleX = 1.18f, topScaleZ = 0.96f)
        // Left & right jawline straps sweeping up to sideburns
        b.addWedgeBox(-0.072f, -0.038f, 0.032f, 0.032f, 0.082f, 0.076f, topScaleX = 0.82f)
        b.addWedgeBox( 0.072f, -0.038f, 0.032f, 0.032f, 0.082f, 0.076f, topScaleX = 0.82f)
        // Mustache bar above upper lip
        b.addWedgeBox(0f, -0.038f, 0.098f, 0.074f, 0.020f, 0.024f, topScaleX = 0.82f)
        return b.build()
    }

    /**
     * Molded matte charcoal climbing helmet shell facing +Z (matches 4th Pro figure!).
     */
    fun buildHelmetMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(0.038f, 0.116f, 0.118f, 0.130f, zOff = -0.008f), // flared brim rim
            ringOct(0.072f, 0.122f, 0.122f, 0.128f, zOff = -0.006f), // mid shell
            ringOct(0.112f, 0.112f, 0.110f, 0.116f, zOff = -0.006f), // upper curve
            ringOct(0.144f, 0.082f, 0.082f, 0.086f, zOff = -0.006f), // top dome
            ringOct(0.158f, 0.040f, 0.040f, 0.044f, zOff = -0.006f)  // apex cap
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = false)
        // Molded front visor bill
        b.addWedgeBox(0f, 0.044f, 0.118f, 0.156f, 0.020f, 0.056f, topScaleX = 0.84f, shiftZTop = -0.012f)
        // Subtle rear protective lip
        b.addWedgeBox(0f, 0.042f, -0.124f, 0.146f, 0.022f, 0.036f, topScaleX = 0.86f, shiftZTop = 0.008f)
        // Top reinforcement ridge
        b.addWedgeBox(0f, 0.154f, 0.0f, 0.042f, 0.016f, 0.158f, topScaleX = 0.72f, topScaleZ = 0.82f)
        // Front headlamp clip
        b.addWedgeBox(0f, 0.076f, 0.126f, 0.038f, 0.026f, 0.018f)
        return b.build()
    }

    /**
     * Athletic V-tapered torso loft from y=0 (waist/pelvis join) to y=1 (shoulder/neck base).
     */
    fun buildTorsoMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(0.00f, 0.126f, 0.086f, 0.086f), // bottom hem / waist
            ringOct(0.32f, 0.132f, 0.092f, 0.090f), // lower ribcage
            ringOct(0.72f, 0.172f, 0.114f, 0.106f), // broad chest / lats
            ringOct(0.92f, 0.168f, 0.102f, 0.098f), // shoulder crest
            ringOct(1.00f, 0.094f, 0.074f, 0.074f)  // collar / neck base
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = false)
        return b.build()
    }

    /**
     * Muscular sculpted limb segment along Y axis (y=0 anchor -> y=1 tip) with anatomical mid-belly bulge.
     */
    fun buildSculptedLimb(rStart: Float, rMid: Float, rEnd: Float, midT: Float = 0.44f): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(0.00f, rStart, rStart * 0.96f, rStart * 0.96f),
            ringOct(midT,  rMid,   rMid * 1.04f,   rMid * 0.98f),
            ringOct(0.84f, rEnd * 1.08f, rEnd * 1.06f, rEnd * 1.04f),
            ringOct(1.00f, rEnd,   rEnd * 0.96f,   rEnd * 0.96f)
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = false)
        return b.build()
    }

    /**
     * Sculpted climbing hand facing +Z (palm + angled thumb + curled tapered fingers block!).
     */
    fun buildHandMesh(): MeshData {
        val b = Builder()
        // Wrist-to-palm wedge
        b.addWedgeBox(0f, 0.015f, 0.0f, 0.068f, 0.074f, 0.036f, topScaleX = 1.08f, topScaleZ = 0.88f)
        // Curled finger block (4 sculpted grouped fingers wrapping forward toward rock hold!)
        b.addWedgeBox(0f, 0.074f, 0.010f, 0.064f, 0.056f, 0.030f, topScaleX = 0.78f, topScaleZ = 0.72f, shiftZTop = 0.012f)
        // Angled grabbing thumb on the side
        b.addWedgeBox(0.044f, 0.028f, 0.018f, 0.024f, 0.048f, 0.024f, topScaleX = 0.70f, topScaleZ = 0.72f, shiftZTop = 0.010f)
        return b.build()
    }

    /**
     * Sculpted hiking/climbing boot upper facing +Z (ankle collar, sloped instep, rounded toe box, heel counter).
     */
    fun buildBootUpperMesh(): MeshData {
        val b = Builder()
        // Sole-to-upper body
        b.addWedgeBox(0f, 0.020f, 0.036f, 0.094f, 0.056f, 0.178f, topScaleX = 0.84f, topScaleZ = 0.80f, shiftZTop = -0.014f)
        // Rounded toe cap
        b.addWedgeBox(0f, 0.014f, 0.118f, 0.082f, 0.042f, 0.064f, topScaleX = 0.74f, topScaleZ = 0.68f, shiftZTop = -0.012f)
        // Padded ankle collar rising snugly around shin
        b.addWedgeBox(0f, 0.062f, -0.016f, 0.082f, 0.054f, 0.088f, topScaleX = 0.90f, topScaleZ = 0.88f)
        return b.build()
    }

    /**
     * Thick rugged rubber lugged sole plate matching buildBootUpperMesh() facing +Z.
     */
    fun buildBootSoleMesh(): MeshData {
        val b = Builder()
        b.addWedgeBox(0f, -0.016f, 0.038f, 0.102f, 0.026f, 0.194f, topScaleX = 0.96f, topScaleZ = 0.96f)
        // Subtle raised heel lug block
        b.addWedgeBox(0f, -0.026f, -0.028f, 0.098f, 0.014f, 0.058f)
        return b.build()
    }

    /**
     * Sculpted human pelvis & dual-rounded glutes (buttocks) facing +Z so the hips feel full
     * and both thighs emerge organically from inside the hip sockets with zero stuck-on look.
     */
    fun buildPelvisGlutesMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(-0.115f, 0.148f, 0.088f, 0.118f, zOff = -0.014f), // lower glute curve / seat
            ringOct(-0.045f, 0.168f, 0.104f, 0.136f, zOff = -0.018f), // fullest hip / buttocks contour
            ringOct( 0.032f, 0.158f, 0.098f, 0.112f, zOff = -0.008f), // upper iliac crest
            ringOct( 0.092f, 0.134f, 0.090f, 0.092f, zOff =  0.000f)  // smooth waist join matching torso bottom!
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = true)
        return b.build()
    }

    /**
     * Sculpted upper-chest / trapezius / rounded deltoid shoulder girdle so arms flow smoothly
     * out of the torso instead of looking like pegs plugged onto a stick!
     */
    fun buildShoulderGirdleMesh(): MeshData {
        val b = Builder()
        val rings = listOf(
            ringOct(-0.068f, 0.184f, 0.108f, 0.106f), // upper chest / under-arm base
            ringOct( 0.000f, 0.230f, 0.104f, 0.104f), // wide rounded deltoid shoulder caps
            ringOct( 0.056f, 0.172f, 0.088f, 0.088f), // trapezius slope
            ringOct( 0.096f, 0.092f, 0.072f, 0.072f)  // collar / neck base
        )
        b.addLoft(rings, capBottom = true, capTop = true, smoothRings = true)
        return b.build()
    }

    /**
     * Curved C-shaped tubular gear loop hanging from left (-1) or right (+1) hip of the climbing harness.
     */
    fun buildGearLoopMesh(side: Float): MeshData {
        val b = Builder()
        val pts = listOf(
            Vec3(0f, 0.020f, -0.062f),
            Vec3(side * 0.038f, -0.052f, -0.044f),
            Vec3(side * 0.056f, -0.092f, 0.0f),
            Vec3(side * 0.038f, -0.052f, 0.048f),
            Vec3(0f, 0.020f, 0.064f)
        )
        b.addTube(pts, radius = 0.014f, sides = 6)
        return b.build()
    }
}
