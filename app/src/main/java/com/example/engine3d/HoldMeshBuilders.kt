package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural sculpted 3D climbing hold geometries matching real indoor resin holds:
 * - JUG (Henkel): curved bucket pocket with prominent positive lip
 * - LEDGE (Leiste / Untergriff): broad beveled edge bar (rotate 180° for true Untergriff!)
 * - PINCH (Zange): vertical hourglass dual-ridge pinch block
 * - CRIMP (Kleine Leiste): low razor-flat incut micro-edge
 * - SLOPER (Aufleger): asymmetric smooth rounded dome
 * - FOOTHOLD (Kleiner Tritt): tiny chiseled triangular jib
 * - OVERHANG_HOLD (Seitgriff / Horn): asymmetric sculpted pull-horn
 *
 * All meshes sit with their flat mounting base on z = 0 and protrude toward +Z.
 */
object HoldMeshBuilders {

    private fun buildGridDeformedHold(
        slices: Int,
        rings: Int,
        evalPoint: (u: Float, v: Float) -> Vec3
    ): MeshData {
        val grid = Array(rings + 1) { Array(slices + 1) { Vec3(0f, 0f, 0f) } }
        for (r in 0..rings) {
            val v = r.toFloat() / rings // 0 = base (z=0), 1 = crown
            for (s in 0..slices) {
                val u = s.toFloat() / slices // 0..1 around perimeter
                grid[r][s] = evalPoint(u, v)
            }
        }

        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()

        for (r in 0..rings) {
            for (s in 0..slices) {
                val p = grid[r][s]
                val pL = grid[r][(s - 1 + slices) % slices]
                val pR = grid[r][(s + 1) % slices]
                val pD = grid[(r - 1).coerceAtLeast(0)][s]
                val pU = grid[(r + 1).coerceAtMost(rings)][s]
                val tangentU = pR - pL
                val tangentV = pU - pD
                val nRaw = Vec3(
                    tangentU.y * tangentV.z - tangentU.z * tangentV.y,
                    tangentU.z * tangentV.x - tangentU.x * tangentV.z,
                    tangentU.x * tangentV.y - tangentU.y * tangentV.x
                )
                val nLen = nRaw.length()
                val n = if (nLen > 1e-5f) nRaw * (1f / nLen) else Vec3(0f, 0f, 1f)
                // Ensure outward-facing normals for the front face
                val nf = if (r == rings && n.z < 0f) n * -1f else n
                verts.add(p.x); verts.add(p.y); verts.add(p.z)
                verts.add(nf.x); verts.add(nf.y); verts.add(nf.z)
                verts.add(s.toFloat() / slices); verts.add(r.toFloat() / rings)
            }
        }

        val stride = slices + 1
        for (r in 0 until rings) {
            for (s in 0 until slices) {
                val a = (r * stride + s).toShort()
                val b = (r * stride + s + 1).toShort()
                val c = ((r + 1) * stride + s).toShort()
                val d = ((r + 1) * stride + s + 1).toShort()
                inds.add(a); inds.add(b); inds.add(d)
                inds.add(a); inds.add(d); inds.add(c)
            }
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /** Deep positive bucket pocket (Henkel): crisp faceted low-poly bucket lip + pocket. */
    fun buildJugMesh(): MeshData = buildGridDeformedHold(slices = 7, rings = 4) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val radScale = (1f - v * 0.62f).coerceAtLeast(0.06f)
        // Wide kidney bean footprint
        val x = ca * radScale * 1.15f
        val yCurve = sa * radScale * 0.66f - (ca * ca) * 0.14f * (1f - v)
        // Deep top-facing bucket scoop behind the positive front rim
        val lipBulge = if (sa < 0f) (-sa) * 0.48f * sin(v * PI.toFloat()) else 0f
        val scoop = if (sa > 0.15f && v > 0.45f) -0.45f * sa * (v - 0.3f) else 0f
        val z = (sin(v * PI.toFloat() * 0.5f) * 1.0f + lipBulge + scoop).coerceAtLeast(0f)
        Vec3(x, yCurve, z)
    }

    /** Beveled incut bar (Leiste — rotate 180° for authentic Untergriff!). */
    fun buildLedgeMesh(): MeshData = buildGridDeformedHold(slices = 7, rings = 3) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        // Elongated rectangular-pill footprint with flat crisp grabbing top edge
        val sq = (abs(ca).coerceAtLeast(0.01f) + abs(sa).coerceAtLeast(0.01f))
        val ex = (ca / sqrt(sq)) * 1.38f
        val ey = (sa / sqrt(sq)) * 0.48f
        val rad = (1f - v * 0.48f).coerceAtLeast(0.08f)
        val x = ex * rad
        // Undercut/incut tilt: top edge projects forward sharply, bottom bevels back
        val y = ey * rad + (if (sa > 0f) 0.12f * v else -0.05f * v)
        val incutBoost = if (sa > 0f) 0.32f * sa * v else 0f
        val z = (v.powApprox(0.68f) * 0.88f + incutBoost).coerceAtLeast(0f)
        Vec3(x, y, z)
    }

    /** Tall hourglass block (Zange) with opposing thumb/finger grip ridges. */
    fun buildPinchMesh(): MeshData = buildGridDeformedHold(slices = 7, rings = 3) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val waist = 0.72f + 0.32f * abs(sa) // narrower waist on sides for thumb/finger pinch!
        val rad = (1f - v * 0.42f).coerceAtLeast(0.08f)
        val x = ca * 0.56f * waist * rad
        val y = sa * 1.24f * rad
        // Dual slightly flat bevelled side faces
        val ridge = abs(ca) * 0.25f * sin(v * PI.toFloat())
        val z = (sin(v * PI.toFloat() * 0.5f) * 0.96f - ridge * 0.35f).coerceAtLeast(0f)
        Vec3(x, y, z)
    }

    /** Thin flat-topped micro-edge (Kleine Leiste / Crimp). */
    fun buildCrimpMesh(): MeshData = buildGridDeformedHold(slices = 6, rings = 3) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val rad = (1f - v * 0.38f).coerceAtLeast(0.06f)
        val x = ca * 1.20f * rad
        val y = sa * 0.38f * rad
        // Sharp crisp flat front platform
        val z = (v * 0.62f + if (v > 0.5f) 0.14f else 0f).coerceAtMost(0.76f)
        Vec3(x, y, z)
    }

    /** Broad asymmetric rounded dome (Aufleger / Sloper). */
    fun buildSloperMesh(): MeshData = buildGridDeformedHold(slices = 8, rings = 4) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val asym = 1f + 0.18f * sin(ang * 2f + 0.6f)
        val sinTheta = cos(v * PI.toFloat() * 0.5f)
        val zDome = sin(v * PI.toFloat() * 0.5f)
        // Smooth sweeping shoulder curving softly away from climber
        val x = ca * 1.06f * asym * sinTheta
        val y = sa * 0.88f * asym * sinTheta - (zDome * 0.14f)
        val z = zDome * 0.92f
        Vec3(x, y, z)
    }

    /** Crisp tiny chiseled triangular jib (Kleiner Tritt). */
    fun buildFootholdMesh(): MeshData = buildGridDeformedHold(slices = 6, rings = 4) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val rad = (1f - v * 0.52f).coerceAtLeast(0.08f)
        val tri = 0.84f + 0.24f * cos(ang * 3f)
        val x = ca * 0.78f * tri * rad
        val y = sa * 0.44f * tri * rad
        // Flat top micro-shelf for climbing shoe toe!
        val z = (v.powApprox(0.55f) * 0.58f + if (sa > 0.2f) 0.12f * v else 0f).coerceAtLeast(0f)
        Vec3(x, y, z)
    }

    /** Asymmetric canted pull-horn / sidepull (Seitgriff / Überhang). */
    fun buildOverhangSidepullMesh(): MeshData = buildGridDeformedHold(slices = 7, rings = 3) { u, v ->
        val ang = u * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val rad = (1f - v * 0.50f).coerceAtLeast(0.08f)
        val x = (ca * 0.82f + v * 0.24f) * rad
        val y = (sa * 0.96f - ca * 0.18f) * rad
        val horn = if (ca > 0f) ca * 0.36f * sin(v * PI.toFloat()) else -0.08f * v
        val z = (sin(v * PI.toFloat() * 0.5f) * 0.88f + horn).coerceAtLeast(0f)
        Vec3(x, y, z)
    }

    private fun Float.powApprox(exp: Float): Float =
        kotlin.math.exp(exp * kotlin.math.ln(this.coerceAtLeast(1e-4f)))
}
