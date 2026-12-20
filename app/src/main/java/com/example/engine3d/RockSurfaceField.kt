package com.example.engine3d

import com.example.model.ClimbingRoute
import com.example.model.Vec2
import com.example.model.WallAngle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val l = length()
        return if (l > 1e-6f) Vec3(x / l, y / l, z / l) else Vec3(0f, 0f, 1f)
    }
}

enum class BrushMode(val label: String) {
    GRIP_PLUS("Grip +"),
    GRIP_MINUS("Glätten"),
    CHALK_ONLY("Magnesia")
}

data class SurfaceSample(
    val z: Float,
    val normal: Vec3,
    val curvature: Float,
    val grip: Float,
    val chalk: Float,
    val slopeDegrees: Int,
    val featureName: String
)

data class DirectionalGripResult(
    val grip: Float,
    val angleToPlaneDeg: Int,
    val sizeFactor: Float,
    val normalResist: Float,
    val canGrab: Boolean,
    val featureName: String
)

/**
 * Single source of truth for the sculpted 3D climbing rock face:
 * - Deterministic geological heightfield z = surfaceZ(x, y)
 * - Logical surface analysis generating natural grip & chalk maps along ledges, edges, and cracks
 * - Live editable Brush Grip Map ("Pinsel-Tool") synced to the OpenGL ES 3.0 texture
 * - Exact 3D raycast intersection against the rock surface for brush painting & camera picking
 */
class RockSurfaceField(
    val route: ClimbingRoute,
    val mapWidth: Int = if (route.widthMeters >= 12f) 144 else 128,
    val mapHeight: Int = 256
) {
    val worldWidth: Float = route.widthMeters
    val worldHeight: Float = route.heightMeters

    // Slight stable seed per route so every cliff looks uniquely sculpted
    private val seed: Float = route.id.hashCode().toFloat() * 0.0173f

    // Precomputed geological & brush maps
    private val naturalGrip = FloatArray(mapWidth * mapHeight)
    private val curvatureMap = FloatArray(mapWidth * mapHeight)
    private val brushDelta = FloatArray(mapWidth * mapHeight)
    private val chalkMap = FloatArray(mapWidth * mapHeight)
    private val shadowMap = FloatArray(mapWidth * mapHeight) { 1f }

    @Volatile
    var textureDirty: Boolean = true
        private set

    // Cached RGBA bytes (mapWidth * mapHeight * 4) for fast GL texture upload
    val rgbaBytes: ByteArray = ByteArray(mapWidth * mapHeight * 4)

    // Profile curve z(y) capturing overhangs, slabs, and roofs cleanly
    private val profileSamples = 256
    private val profileZ = FloatArray(profileSamples)

    // Subtle rock feature hints derived from route structure (NO artificial holds — sculpted into rock!)
    private data class SculptedFeature(val x: Float, val y: Float, val rx: Float, val ry: Float, val depth: Float, val sharpness: Float)
    private val sculptedFeatures: List<SculptedFeature>

    // Fast O(1) bilinear height & normal lookup cache (100x faster than evaluating 50 features per frame!)
    private val cachedZ = FloatArray(mapWidth * mapHeight)
    private val cachedNx = FloatArray(mapWidth * mapHeight)
    private val cachedNy = FloatArray(mapWidth * mapHeight)
    private val cachedNz = FloatArray(mapWidth * mapHeight)

    init {
        val isBeginnerRock = route.difficultyLevel <= 2
        // Build smooth geological overhang/roof wall profile Z(y)
        var accZ = 0f
        val dy = worldHeight / (profileSamples - 1)
        for (i in 0 until profileSamples) {
            val y = i * dy
            val zone = route.zoneAt(y)
            val slopeDzDy = when (zone.angle) {
                WallAngle.SLAB -> if (isBeginnerRock) -0.18f else -0.14f
                WallAngle.VERTICAL -> if (isBeginnerRock) -0.02f else 0.02f
                WallAngle.STEEP -> if (isBeginnerRock) 0.14f else 0.24f
                WallAngle.OVERHANG -> if (isBeginnerRock) 0.24f else 0.44f
                WallAngle.ROOF -> 0.68f
            }
            if (i > 0) {
                accZ += slopeDzDy * dy
            }
            // Gently level out past summit lip so rock tapers into alpine ridge
            if (y > worldHeight - 0.8f) {
                val t = ((y - (worldHeight - 0.8f)) / 0.8f).coerceIn(0f, 1f)
                accZ -= t * 0.12f * dy
            }
            profileZ[i] = accZ.coerceIn(-1.6f, 3.8f)
        }

        // Convert logical route structure into authentic sculpted rock ledges, seams, and edges
        val depthMult = if (isBeginnerRock) 1.32f else 1.0f
        val sizeMult = if (isBeginnerRock) 1.12f else 1.0f
        val allRockFeatures = if (route.companionHolds.isNotEmpty()) {
            route.holds + route.companionHolds
        } else {
            route.holds
        }
        sculptedFeatures = allRockFeatures.map { h ->
            val depth = when (h.type) {
                com.example.model.HoldType.JUG -> 0.24f
                com.example.model.HoldType.LEDGE -> 0.28f
                com.example.model.HoldType.PINCH -> 0.20f
                com.example.model.HoldType.CRIMP -> 0.15f
                com.example.model.HoldType.SLOPER -> 0.21f
                com.example.model.HoldType.FOOTHOLD -> 0.14f
                com.example.model.HoldType.OVERHANG_HOLD -> 0.17f
            } * depthMult
            val sharpness = when (h.type) {
                com.example.model.HoldType.SLOPER -> 1.3f
                com.example.model.HoldType.CRIMP, com.example.model.HoldType.FOOTHOLD -> 3.4f
                com.example.model.HoldType.LEDGE -> 2.8f
                else -> 2.2f
            }
            SculptedFeature(
                x = h.x,
                y = h.y,
                rx = (h.width * 0.92f * sizeMult).coerceIn(0.28f, 0.80f),
                ry = (h.height * 0.90f * sizeMult).coerceIn(0.14f, 0.42f),
                depth = depth,
                sharpness = sharpness
            )
        }

        bakeHeightAndNormalCache()
        bakeSunCastShadows()
        analyzeGeologicalSurface()
        rebuildRgbaBuffer()
    }

    private fun bakeHeightAndNormalCache() {
        for (iy in 0 until mapHeight) {
            val y = (iy.toFloat() / (mapHeight - 1)) * worldHeight
            for (ix in 0 until mapWidth) {
                val x = (ix.toFloat() / (mapWidth - 1)) * worldWidth
                cachedZ[iy * mapWidth + ix] = rawSurfaceZ(x, y)
            }
        }
        val dxWorld = worldWidth / (mapWidth - 1)
        val dyWorld = worldHeight / (mapHeight - 1)
        for (iy in 0 until mapHeight) {
            val ym = (iy - 1).coerceAtLeast(0)
            val yp = (iy + 1).coerceAtMost(mapHeight - 1)
            for (ix in 0 until mapWidth) {
                val xm = (ix - 1).coerceAtLeast(0)
                val xp = (ix + 1).coerceAtMost(mapWidth - 1)
                val dzdx = (cachedZ[iy * mapWidth + xp] - cachedZ[iy * mapWidth + xm]) / ((xp - xm) * dxWorld)
                val dzdy = (cachedZ[yp * mapWidth + ix] - cachedZ[ym * mapWidth + ix]) / ((yp - ym) * dyWorld)
                val len = sqrt(dzdx * dzdx + dzdy * dzdy + 1f)
                val idx = iy * mapWidth + ix
                cachedNx[idx] = -dzdx / len
                cachedNy[idx] = -dzdy / len
                cachedNz[idx] = 1f / len
            }
        }
    }

    /**
     * Bakes soft directional terrain self-shadows along the alpine sun ray into [shadowMap].
     * Every protruding ledge, edge, and overhang casts a realistic shadow onto the rock below,
     * making grabbable shelves and rims immediately legible without artificial overlays.
     */
    private fun bakeSunCastShadows() {
        val sun = Vec3(0.58f, 0.80f, 0.42f).normalized()
        val steps = 12
        val maxDist = 1.65f
        val stepLen = maxDist / steps
        for (iy in 0 until mapHeight) {
            val y0 = (iy.toFloat() / (mapHeight - 1)) * worldHeight
            for (ix in 0 until mapWidth) {
                val x0 = (ix.toFloat() / (mapWidth - 1)) * worldWidth
                val idx = iy * mapWidth + ix
                val z0 = cachedZ[idx]
                var maxOcclusion = 0f
                for (s in 1..steps) {
                    val dist = s * stepLen
                    val sx = x0 + sun.x * dist
                    val sy = y0 + sun.y * dist
                    if (sx < 0f || sx > worldWidth || sy < 0f || sy > worldHeight) break
                    val expectedZ = z0 + sun.z * dist
                    val rockZ = sampleCachedZBilinear(sx, sy)
                    val excess = rockZ - expectedZ
                    if (excess > 0.015f) {
                        val weight = 1f - (s.toFloat() / (steps + 1)) * 0.55f
                        val occ = (excess * 3.8f * weight).coerceIn(0f, 1f)
                        if (occ > maxOcclusion) maxOcclusion = occ
                    }
                }
                shadowMap[idx] = (1f - maxOcclusion * 0.72f).coerceIn(0.28f, 1.0f)
            }
        }
    }

    private fun sampleCachedZBilinear(x: Float, y: Float): Float {
        val fx = (x / worldWidth) * (mapWidth - 1)
        val fy = (y / worldHeight) * (mapHeight - 1)
        val ix = fx.toInt().coerceIn(0, mapWidth - 2)
        val iy = fy.toInt().coerceIn(0, mapHeight - 2)
        val tx = fx - ix
        val ty = fy - iy
        val r0 = iy * mapWidth
        val r1 = (iy + 1) * mapWidth
        val z0 = cachedZ[r0 + ix] + (cachedZ[r0 + ix + 1] - cachedZ[r0 + ix]) * tx
        val z1 = cachedZ[r1 + ix] + (cachedZ[r1 + ix + 1] - cachedZ[r1 + ix]) * tx
        return z0 + (z1 - z0) * ty
    }

    /**
     * Fast O(1) bilinear-interpolated surface Z lookup (falls back cleanly for outer cliff wings).
     */
    fun surfaceZ(x: Float, y: Float): Float {
        if (x < 0f || x > worldWidth || y < 0f || y > worldHeight) {
            return rawSurfaceZ(x, y)
        }
        val fx = (x / worldWidth) * (mapWidth - 1)
        val fy = (y / worldHeight) * (mapHeight - 1)
        val ix = fx.toInt().coerceIn(0, mapWidth - 2)
        val iy = fy.toInt().coerceIn(0, mapHeight - 2)
        val tx = fx - ix
        val ty = fy - iy
        val r0 = iy * mapWidth
        val r1 = (iy + 1) * mapWidth
        val z00 = cachedZ[r0 + ix]
        val z10 = cachedZ[r0 + ix + 1]
        val z01 = cachedZ[r1 + ix]
        val z11 = cachedZ[r1 + ix + 1]
        val z0 = z00 + (z10 - z00) * tx
        val z1 = z01 + (z11 - z01) * tx
        return z0 + (z1 - z0) * ty
    }

    private fun rawSurfaceZ(x: Float, y: Float): Float {
        val clampedY = y.coerceIn(0f, worldHeight)
        val clampedX = x.coerceIn(-2f, worldWidth + 2f)

        // 1. Base macro wall profile (slab / vertical / steep / overhang / roof)
        var z = sampleProfileZ(clampedY)

        // 2. Curved natural cliff buttress rounding toward the far left/right flanks
        val isWideCrag = worldWidth >= 12f
        val centerDx = (clampedX - worldWidth * 0.5f) / (worldWidth * if (isWideCrag) 0.64f else 0.55f)
        z -= (centerDx * centerDx) * (if (isWideCrag) 0.42f else 0.85f)

        // 3. Large geological rock faces & bulges
        z += (fbm2D(clampedX * 0.42f + seed, clampedY * 0.34f - seed, 3) - 0.5f) * 0.92f

        // 4. Horizontal limestone strata / bedding planes (creates realistic natural ledges across the wall!)
        val strataPhase = clampedY * 2.15f + sin(clampedX * 0.75f + seed) * 0.55f
        val strataWave = sin(strataPhase) * 0.5f + 0.5f
        val strataLedge = (strataWave * strataWave * (3f - 2f * strataWave)) - 0.5f
        val strataAmp = if (route.difficultyLevel <= 2) 0.22f else 0.16f
        z += strataLedge * strataAmp

        // 5. Vertical dihedral fissures / rock cracks (ridges that give natural pinches & corners)
        val crackNoise = abs(fbm2D(clampedX * 1.15f - seed * 0.5f, clampedY * 0.48f + seed, 3) - 0.5f)
        val ridge = (1f - (crackNoise * 3.2f).coerceIn(0f, 1f))
        z += (ridge * ridge) * 0.14f - if (crackNoise < 0.045f) 0.10f else 0f

        // 6. Fine crisp granite relief micro-facets
        z += (valueNoise2D(clampedX * 3.6f + seed, clampedY * 3.9f) - 0.5f) * 0.055f

        // 7. Sculpted natural route rock ledges & protruding edges (blended seamlessly into cliff!)
        for (f in sculptedFeatures) {
            val dx = (clampedX - f.x) / f.rx
            val dy = (clampedY - f.y) / f.ry
            if (abs(dx) > 2.0f || abs(dy) > 2.0f) continue
            val r2 = dx * dx + dy * dy
            if (r2 < 3.6f) {
                val step = if (dy > 0f) {
                    exp(-(r2 * f.sharpness * 0.85f))
                } else {
                    exp(-(r2 * f.sharpness * 0.48f))
                }
                z += f.depth * step
            }
        }

        if (clampedY < 0.35f) {
            val groundT = 1f - (clampedY / 0.35f)
            z += groundT * groundT * 0.35f
        }

        return z
    }

    private fun sampleProfileZ(y: Float): Float {
        val f = (y / worldHeight).coerceIn(0f, 1f) * (profileSamples - 1)
        val i0 = floor(f).toInt().coerceIn(0, profileSamples - 2)
        val t = f - i0
        return profileZ[i0] * (1f - t) + profileZ[i0 + 1] * t
    }

    /**
     * Smooth O(1) bilinearly interpolated surface normal lookup (eliminates discrete grid-cell jumps).
     */
    fun surfaceNormal(x: Float, y: Float): Vec3 {
        if (x < 0f || x > worldWidth || y < 0f || y > worldHeight) {
            val eps = 0.08f
            val dzdx = (rawSurfaceZ(x + eps, y) - rawSurfaceZ(x - eps, y)) / (2f * eps)
            val dzdy = (rawSurfaceZ(x, y + eps) - rawSurfaceZ(x, y - eps)) / (2f * eps)
            return Vec3(-dzdx, -dzdy, 1f).normalized()
        }
        val fx = (x / worldWidth) * (mapWidth - 1)
        val fy = (y / worldHeight) * (mapHeight - 1)
        val ix = fx.toInt().coerceIn(0, mapWidth - 2)
        val iy = fy.toInt().coerceIn(0, mapHeight - 2)
        val tx = fx - ix
        val ty = fy - iy
        val i00 = iy * mapWidth + ix
        val i10 = i00 + 1
        val i01 = i00 + mapWidth
        val i11 = i01 + 1

        val nx0 = cachedNx[i00] + (cachedNx[i10] - cachedNx[i00]) * tx
        val nx1 = cachedNx[i01] + (cachedNx[i11] - cachedNx[i01]) * tx
        val ny0 = cachedNy[i00] + (cachedNy[i10] - cachedNy[i00]) * tx
        val ny1 = cachedNy[i01] + (cachedNy[i11] - cachedNy[i01]) * tx
        val nz0 = cachedNz[i00] + (cachedNz[i10] - cachedNz[i00]) * tx
        val nz1 = cachedNz[i01] + (cachedNz[i11] - cachedNz[i01]) * tx
        return Vec3(
            nx0 + (nx1 - nx0) * ty,
            ny0 + (ny1 - ny0) * ty,
            nz0 + (nz1 - nz0) * ty
        ).normalized()
    }

    /**
     * Computes logical rock ridge/edge curvature (positive = convex edge/protrusion, negative = recess/crack).
     */
    private fun surfaceCurvature(x: Float, y: Float): Float {
        val eps = 0.14f
        val zc = surfaceZ(x, y)
        val avg = (
            surfaceZ(x + eps, y) + surfaceZ(x - eps, y) +
                surfaceZ(x, y + eps) + surfaceZ(x, y - eps)
            ) * 0.25f
        return ((zc - avg) * 7.5f).coerceIn(-1f, 1f)
    }

    /**
     * Logically analyzes every texel of the 3D rock model to paint realistic grip & light chalk onto
     * flat plates/ledges and sharp convex edges — while keeping smooth vertical/overhanging rock low-grip.
     */
    private fun analyzeGeologicalSurface() {
        for (iy in 0 until mapHeight) {
            val y = (iy.toFloat() / (mapHeight - 1)) * worldHeight
            for (ix in 0 until mapWidth) {
                val x = (ix.toFloat() / (mapWidth - 1)) * worldWidth
                val idx = iy * mapWidth + ix
                val n = surfaceNormal(x, y)
                val curv = surfaceCurvature(x, y)
                curvatureMap[idx] = curv

                // Flat upward-facing plates & ledges give dramatically better friction!
                val plateFactor = ((n.y - 0.02f) / 0.62f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                // Crisp convex rock edges & corners offer positive finger/sidepull grip
                val edgeFactor = ((curv - 0.08f) / 0.48f).coerceIn(0f, 1f)
                // Sideways vertical facets (sidepulls!) offer usable grip when leaning laterally
                val sideFactor = (abs(n.x) - 0.16f).coerceIn(0f, 0.72f) * 0.68f
                // Steep smooth/vertical walls & downward overhangs drop sharply toward zero grip!
                val smoothPenalty = if (abs(curv) < 0.14f && n.y < 0.12f && abs(n.x) < 0.24f) 0.16f else 0f
                val overhangPenalty = ((-n.y - 0.02f) * 0.85f).coerceIn(0f, 0.42f)
                val mineralGrain = valueNoise2D(x * 4.2f, y * 4.2f) * 0.05f

                val rawGrip = (0.10f + plateFactor * 0.78f + edgeFactor * 0.32f + sideFactor + mineralGrain - smoothPenalty - overhangPenalty)
                    .coerceIn(0.05f, 0.98f)
                naturalGrip[idx] = rawGrip

                // Subtle realistic magnesia chalk dusting only on grabbed edges & high-grip plates
                val chalkHint = if (rawGrip > 0.60f && (curv > 0.12f || n.y > 0.28f)) {
                    ((rawGrip - 0.56f) * 1.45f).coerceIn(0f, 0.72f)
                } else 0f
                chalkMap[idx] = chalkHint
            }
        }
    }

    /**
     * Interactive Brush Tool ("Pinsel-Tool"): paints additional grip/chalk or smooths rock directly
     * on the 3D cliff surface. Logically amplifies friction stronger along protruding edges & ledges!
     */
    fun applyBrush(
        worldX: Float,
        worldY: Float,
        radiusMeters: Float,
        strength: Float,
        mode: BrushMode
    ) {
        val r = radiusMeters.coerceIn(0.18f, 1.35f)
        val xMin = ((worldX - r) / worldWidth * (mapWidth - 1)).toInt().coerceIn(0, mapWidth - 1)
        val xMax = ((worldX + r) / worldWidth * (mapWidth - 1)).toInt().coerceIn(0, mapWidth - 1)
        val yMin = ((worldY - r) / worldHeight * (mapHeight - 1)).toInt().coerceIn(0, mapHeight - 1)
        val yMax = ((worldY + r) / worldHeight * (mapHeight - 1)).toInt().coerceIn(0, mapHeight - 1)

        var changed = false
        for (iy in yMin..yMax) {
            val ty = (iy.toFloat() / (mapHeight - 1)) * worldHeight
            val dy = ty - worldY
            for (ix in xMin..xMax) {
                val tx = (ix.toFloat() / (mapWidth - 1)) * worldWidth
                val dx = tx - worldX
                val dist = hypot(dx, dy)
                if (dist > r) continue

                val falloff = (1f - dist / r)
                val smooth = falloff * falloff * (3f - 2f * falloff)
                val idx = iy * mapWidth + ix
                val curv = curvatureMap[idx]
                // Edge-aware brush physics: ridges/edges absorb chalk & grip noticeably better!
                val featureAffinity = (0.72f + (curv + 0.2f).coerceIn(0f, 1f) * 0.65f)

                when (mode) {
                    BrushMode.GRIP_PLUS -> {
                        val delta = smooth * strength * 0.24f * featureAffinity
                        brushDelta[idx] = (brushDelta[idx] + delta).coerceIn(-0.45f, 0.58f)
                        chalkMap[idx] = (chalkMap[idx] + smooth * strength * 0.36f * featureAffinity).coerceIn(0f, 1f)
                    }
                    BrushMode.GRIP_MINUS -> {
                        val delta = smooth * strength * 0.24f
                        brushDelta[idx] = (brushDelta[idx] - delta).coerceIn(-0.45f, 0.58f)
                        chalkMap[idx] = (chalkMap[idx] - smooth * strength * 0.38f).coerceIn(0f, 1f)
                    }
                    BrushMode.CHALK_ONLY -> {
                        chalkMap[idx] = (chalkMap[idx] + smooth * strength * 0.40f).coerceIn(0f, 1f)
                        brushDelta[idx] = (brushDelta[idx] + smooth * strength * 0.08f).coerceIn(-0.45f, 0.58f)
                    }
                }
                changed = true
            }
        }
        if (changed) {
            rebuildRgbaBuffer()
        }
    }

    /**
     * Resets all user-painted brush strokes back to pure automatic geological edge/ledge analysis.
     */
    fun resetBrushToAuto() {
        brushDelta.fill(0f)
        analyzeGeologicalSurface()
        rebuildRgbaBuffer()
    }

    /**
     * Exports brush delta bytes for local persistence per route.
     */
    fun exportBrushState(): FloatArray = brushDelta.copyOf()

    fun exportChalkState(): FloatArray = chalkMap.copyOf()

    fun importBrushState(savedDelta: FloatArray, savedChalk: FloatArray?) {
        if (savedDelta.size == brushDelta.size) {
            System.arraycopy(savedDelta, 0, brushDelta, 0, brushDelta.size)
        }
        if (savedChalk != null && savedChalk.size == chalkMap.size) {
            System.arraycopy(savedChalk, 0, chalkMap, 0, chalkMap.size)
        }
        rebuildRgbaBuffer()
    }

    fun markTextureUploaded() {
        textureDirty = false
    }

    private fun rebuildRgbaBuffer() {
        var o = 0
        for (i in naturalGrip.indices) {
            val grip = (naturalGrip[i] + brushDelta[i]).coerceIn(0.12f, 1.0f)
            val chalk = chalkMap[i].coerceIn(0f, 1f)
            val edge = (curvatureMap[i] * 0.5f + 0.5f).coerceIn(0f, 1f)
            val castShadow = shadowMap[i].coerceIn(0f, 1f)
            rgbaBytes[o++] = (grip * 255f).toInt().toByte()
            rgbaBytes[o++] = (chalk * 255f).toInt().toByte()
            rgbaBytes[o++] = (edge * 255f).toInt().toByte()
            rgbaBytes[o++] = (castShadow * 255f).toInt().toByte()
        }
        textureDirty = true
    }

    /**
     * Samples the exact physical & visual surface properties at any (x, y) point on the 3D cliff.
     */
    fun sampleSurface(worldX: Float, worldY: Float): SurfaceSample {
        val x = worldX.coerceIn(0f, worldWidth)
        val y = worldY.coerceIn(0f, worldHeight)
        val fx = (x / worldWidth) * (mapWidth - 1)
        val fy = (y / worldHeight) * (mapHeight - 1)
        val ix = fx.toInt().coerceIn(0, mapWidth - 2)
        val iy = fy.toInt().coerceIn(0, mapHeight - 2)
        val tx = fx - ix
        val ty = fy - iy
        val i00 = iy * mapWidth + ix
        val i10 = i00 + 1
        val i01 = i00 + mapWidth
        val i11 = i01 + 1

        fun bilerp(arr: FloatArray): Float {
            val a = arr[i00] + (arr[i10] - arr[i00]) * tx
            val b = arr[i01] + (arr[i11] - arr[i01]) * tx
            return a + (b - a) * ty
        }

        val z = surfaceZ(x, y)
        val n = surfaceNormal(x, y)
        val curv = bilerp(curvatureMap)
        val grip = (bilerp(naturalGrip) + bilerp(brushDelta)).coerceIn(0.12f, 1.0f)
        val chalk = bilerp(chalkMap).coerceIn(0f, 1f)

        // Wall inclination relative to vertical (90° = vertical, >90° = overhang, <90° = slab)
        val slopeDeg = (90f - (Math.toDegrees(kotlin.math.asin(n.y.coerceIn(-1f, 1f).toDouble())).toFloat())).toInt()

        val name = when {
            grip >= 0.80f && n.y > 0.14f -> "Vorsprung"
            grip >= 0.72f && curv > 0.16f -> "Felskante"
            slopeDeg >= 108 -> "Überhang"
            grip >= 0.56f && curv < -0.10f -> "Riss / Fuge"
            grip >= 0.54f -> "Leiste"
            grip >= 0.38f -> "Reibung"
            else -> "Glattfels"
        }

        return SurfaceSample(
            z = z,
            normal = n,
            curvature = curv,
            grip = grip,
            chalk = chalk,
            slopeDegrees = slopeDeg,
            featureName = name
        )
    }

    /**
     * Evaluates realistic polygon-normal grip relative to the ACTUAL force vector exerted by
     * the limb onto the rock surface ([forceOnRockDir]):
     * - A surface whose plane lies at 90° to [forceOnRockDir] (i.e. normal == -forceDir) yields up to 100% grip,
     *   provided the supporting surface patch is large enough for the hand/foot ([sizeFactor]).
     * - Purely vertical surfaces yield ~0% mechanical grip under vertical load,
     *   but gain strong sidepull grip when the climber's body leans far sideways so the load turns lateral!
     */
    fun sampleDirectionalGrip(
        worldX: Float,
        worldY: Float,
        forceOnRockDir: Vec3,
        isHand: Boolean
    ): DirectionalGripResult {
        val x = worldX.coerceIn(0f, worldWidth)
        val y = worldY.coerceIn(0f, worldHeight)
        val fDir = forceOnRockDir.normalized()
        val resistTarget = Vec3(-fDir.x, -fDir.y, -fDir.z)

        val fx = (x / worldWidth) * (mapWidth - 1)
        val fy = (y / worldHeight) * (mapHeight - 1)
        val ix = fx.toInt().coerceIn(0, mapWidth - 1)
        val iy = fy.toInt().coerceIn(0, mapHeight - 1)
        val idx = iy * mapWidth + ix

        val centerN = surfaceNormal(x, y)
        val centerResist = centerN.dot(resistTarget)
        val curv = curvatureMap[idx]
        val chalk = chalkMap[idx].coerceIn(0f, 1f)
        val brushBonus = brushDelta[idx]

        // Check actual contact patch size around (x, y) so micro-bumps too small for a hand/foot are penalized!
        val patchR = if (isHand) 0.085f else 0.060f
        var neighborSum = 0f
        var bestResist = centerResist
        val samples = arrayOf(
            surfaceNormal((x + patchR).coerceIn(0f, worldWidth), y),
            surfaceNormal((x - patchR).coerceIn(0f, worldWidth), y),
            surfaceNormal(x, (y + patchR).coerceIn(0f, worldHeight)),
            surfaceNormal(x, (y - patchR).coerceIn(0f, worldHeight))
        )
        for (sn in samples) {
            val sr = sn.dot(resistTarget).coerceIn(0f, 1f)
            neighborSum += sr
            if (sr > bestResist) bestResist = sr
        }
        val avgNeighborResist = neighborSum * 0.25f
        val effectiveResist = (centerResist.coerceIn(0f, 1f) * 0.65f + avgNeighborResist * 0.35f)
            .coerceIn(0f, 1f)

        // Feature size adequacy (broad shelf/sidepull = 1.0, razor-tiny spike = ~0.35)
        val sizeFactor = if (bestResist > 0.08f) {
            (0.32f + (avgNeighborResist / bestResist.coerceAtLeast(0.18f)).coerceIn(0f, 1f) * 0.68f).coerceIn(0.32f, 1.0f)
        } else {
            0.35f
        }

        // Convert dot(normal, -forceDir) into the angle between force vector and the rock plane (90° = ideal!)
        val angleToPlaneDeg = Math.toDegrees(kotlin.math.asin(centerResist.coerceIn(-1f, 1f).toDouble())).toInt()

        // Positive convex edge/pocket bonus when fingers can curl behind a lip even on steep ground
        val lipBonus = if (isHand && curv > 0.14f) ((curv - 0.14f) * 0.52f).coerceIn(0f, 0.28f) else 0f

        // Direct polygon-normal directional grip (90° perpendicular to force & big enough = 100%!)
        val mechanicalGrip = (Math.pow(effectiveResist.toDouble(), 0.78).toFloat() * sizeFactor) + lipBonus

        // Minimal rubber/skin smear friction ONLY on rough dry rock (barely anything for hands on vertical walls!)
        val smearBase = if (isHand) 0.04f else 0.15f
        val chalkBoost = if (mechanicalGrip > 0.08f || !isHand) chalk * 0.12f else chalk * 0.04f

        val finalGrip = (mechanicalGrip + smearBase + chalkBoost + brushBonus * 0.65f).coerceIn(0f, 1.0f)
        val minThreshold = if (isHand) 0.28f else 0.22f
        val canGrab = finalGrip >= minThreshold

        val isLateralForce = abs(fDir.x) > 0.42f
        val label = when {
            !canGrab && angleToPlaneDeg in -12..14 -> "Senkrecht (kein Halt)"
            !canGrab && sizeFactor < 0.52f -> "Zu klein"
            !canGrab -> "Zu wenig Grip"
            angleToPlaneDeg >= 55 && sizeFactor >= 0.68f -> "Fläche ${angleToPlaneDeg}°"
            isLateralForce && abs(centerN.x) >= 0.34f -> "Seitengriff ${angleToPlaneDeg}°"
            curv > 0.16f -> "Kante ${angleToPlaneDeg}°"
            else -> "Reibung ${angleToPlaneDeg}°"
        }

        return DirectionalGripResult(
            grip = finalGrip,
            angleToPlaneDeg = angleToPlaneDeg,
            sizeFactor = sizeFactor,
            normalResist = effectiveResist,
            canGrab = canGrab,
            featureName = label
        )
    }

    /**
     * Precision micro-settlement: nudges a released limb only within a very tight radius (~0.08m)
     * so players must genuinely aim precisely onto a usable ledge/sidepull!
     */
    fun settleOnNearestFeature(target: Vec2, radius: Float = 0.08f): Vec2 {
        var bestPos = target
        var bestScore = sampleSurface(target.x, target.y).grip
        val angles = 8
        for (a in 0 until angles) {
            val theta = (a.toFloat() / angles) * (2f * PI.toFloat())
            val cx = (target.x + cos(theta) * radius).coerceIn(0.45f, worldWidth - 0.45f)
            val cy = (target.y + sin(theta) * radius).coerceIn(0.25f, worldHeight - 0.25f)
            val s = sampleSurface(cx, cy)
            val score = s.grip - radius * 0.6f
            if (score > bestScore) {
                bestScore = score
                bestPos = Vec2(cx, cy)
            }
        }
        return bestPos
    }

    /**
     * Casts a 3D ray against the sculpted cliff heightfield with binary refinement.
     */
    fun raycast(origin: Vec3, dir: Vec3, maxDist: Float = 28f): Vec3? {
        val d = dir.normalized()
        var prevT = 0f
        var prevDiff = origin.z - surfaceZ(origin.x, origin.y)
        val step = 0.16f
        var t = step
        while (t <= maxDist) {
            val p = origin + d * t
            if (p.y >= -0.2f && p.y <= worldHeight + 0.2f && p.x >= -0.8f && p.x <= worldWidth + 0.8f) {
                val diff = p.z - surfaceZ(p.x, p.y)
                if (prevDiff > 0f && diff <= 0f) {
                    // Binary refine hit point along the exact rock triangle surface
                    var lo = prevT
                    var hi = t
                    repeat(7) {
                        val mid = (lo + hi) * 0.5f
                        val mp = origin + d * mid
                        if (mp.z - surfaceZ(mp.x, mp.y) > 0f) lo = mid else hi = mid
                    }
                    val hit = origin + d * ((lo + hi) * 0.5f)
                    return Vec3(
                        hit.x.coerceIn(0f, worldWidth),
                        hit.y.coerceIn(0f, worldHeight),
                        surfaceZ(hit.x, hit.y)
                    )
                }
                prevDiff = diff
            }
            prevT = t
            t += step
        }
        return null
    }

    // --- Fast deterministic geological noise functions ---
    private fun hash2(ix: Int, iy: Int): Float {
        var n = ix * 374761393 + iy * 668265263
        n = (n xor (n shr 13)) * 1274126177
        n = n xor (n shr 16)
        return ((n and 0x7fffffff).toFloat() / 2147483647f)
    }

    private fun valueNoise2D(x: Float, y: Float): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val u = fx * fx * (3f - 2f * fx)
        val v = fy * fy * (3f - 2f * fy)
        val a = hash2(ix, iy)
        val b = hash2(ix + 1, iy)
        val c = hash2(ix, iy + 1)
        val d = hash2(ix + 1, iy + 1)
        return (a * (1f - u) + b * u) * (1f - v) + (c * (1f - u) + d * u) * v
    }

    private fun fbm2D(x: Float, y: Float, octaves: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += valueNoise2D(x * freq, y * freq) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.04f
        }
        return if (norm > 0f) sum / norm else 0.5f
    }
}
