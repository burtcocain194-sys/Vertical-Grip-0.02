package com.example.engine3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooth, high-detail 3D meshes for a realistic sport-climbing quickdraw (Expressschlinge):
 * - Expansion bolt hanger eye & contoured mounting plate (Bohrhakenlasche)
 * - Upper straight-gate D-shaped forged aluminum carabiner
 * - Lower bent-gate D-shaped rope carabiner
 * - Flat rounded sewn nylon dogbone webbing sling (Bandschlinge)
 *
 * All carabiner meshes are built in the XY plane with the gate opening on +X;
 * to face the gate left (-X), rotate 180° around Y (NEVER scaleX = -1f!) so CCW winding stays valid.
 */
internal object QuickdrawMeshBuilders {

    /**
     * Forged aluminum D-shaped carabiner frame centered around (0, 0, 0).
     * Height ~0.145m, width ~0.088m, gate gap between y = -0.044f (hinge) and y = +0.044f (nose).
     */
    fun buildCarabinerFrame(isLowerRopeBiner: Boolean): MeshData {
        val wSpine = if (isLowerRopeBiner) -0.048f else -0.042f
        val topW = if (isLowerRopeBiner) 0.038f else 0.034f
        val botW = if (isLowerRopeBiner) 0.036f else 0.032f
        val radius = if (isLowerRopeBiner) 0.0086f else 0.0076f

        val pts = listOf(
            // Hinge lug bottom-right
            Vec3(botW, -0.042f, 0f),
            // Smooth bottom rope basket
            Vec3(botW * 0.56f, -0.068f, 0f),
            Vec3(-0.006f, -0.074f, 0f),
            Vec3(wSpine * 0.72f, -0.062f, 0f),
            // Long sleek back spine
            Vec3(wSpine, -0.028f, 0f),
            Vec3(wSpine, 0.024f, 0f),
            Vec3(wSpine * 0.78f, 0.056f, 0f),
            // Broad smooth top basket into keylock nose
            Vec3(-0.006f, 0.074f, 0f),
            Vec3(topW * 0.62f, 0.068f, 0f),
            Vec3(topW, 0.044f, 0f)
        )
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = radius,
            radialSlices = 14,
            subdivisionsPerSpan = 7,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Smooth carabiner gate bar spanning from the hinge lug to the keylock nose.
     * Lower rope carabiner features a distinctly curved ergonomic bent gate.
     */
    fun buildCarabinerGate(isBent: Boolean): MeshData {
        val pts = if (isBent) {
            listOf(
                Vec3(0.036f, -0.042f, 0f),
                Vec3(0.044f, -0.016f, 0f),
                Vec3(0.049f, 0.004f, 0f),
                Vec3(0.044f, 0.026f, 0f),
                Vec3(0.038f, 0.044f, 0f)
            )
        } else {
            listOf(
                Vec3(0.032f, -0.042f, 0f),
                Vec3(0.033f, 0.001f, 0f),
                Vec3(0.034f, 0.044f, 0f)
            )
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = if (isBent) 0.0068f else 0.0060f,
            radialSlices = 12,
            subdivisionsPerSpan = 6,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Smooth rounded U-loop for the stainless steel Bohrhaken eye sticking out from the hanger plate.
     */
    fun buildBoltHangerEye(): MeshData {
        val pts = listOf(
            Vec3(-0.022f, 0.0f, 0.0f),
            Vec3(-0.024f, -0.010f, 0.028f),
            Vec3(-0.014f, -0.014f, 0.048f),
            Vec3(0.0f, -0.015f, 0.054f),
            Vec3(0.014f, -0.014f, 0.048f),
            Vec3(0.024f, -0.010f, 0.028f),
            Vec3(0.022f, 0.0f, 0.0f)
        )
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0072f,
            radialSlices = 12,
            subdivisionsPerSpan = 6,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Contoured flat sewn nylon dogbone webbing sling (Bandschlinge) connecting upper and lower carabiners.
     * Oriented along Y from -halfLen to +halfLen, slightly cinched in the middle for authentic silhouette.
     */
    fun buildDogboneSling(
        halfLength: Float = 0.068f,
        maxHalfWidth: Float = 0.016f,
        minHalfWidth: Float = 0.0125f,
        halfThickness: Float = 0.0052f,
        lengthSteps: Int = 10,
        ringSlices: Int = 16
    ): MeshData {
        val stride = MeshBuilders.STRIDE_FLOATS
        val cols = ringSlices + 1
        val verts = FloatArray((lengthSteps + 1) * cols * stride)
        val inds = ShortArray(lengthSteps * ringSlices * 6)

        var vi = 0
        for (i in 0..lengthSteps) {
            val u = i.toFloat() / lengthSteps
            val y = -halfLength + u * (halfLength * 2f)
            // Gently cinched waist with rounded sewn ends
            val endTaper = kotlin.math.sqrt((1f - (u * 2f - 1f) * (u * 2f - 1f) * 0.25f).coerceAtLeast(0.05f))
            val waist = 1f - kotlin.math.sin(u * PI).toFloat() * ((maxHalfWidth - minHalfWidth) / maxHalfWidth)
            val rx = maxHalfWidth * waist * endTaper
            val rz = halfThickness * (0.92f + 0.14f * (1f - kotlin.math.abs(u * 2f - 1f)))

            for (j in 0..ringSlices) {
                val theta = (2.0 * PI * j / ringSlices).toFloat()
                val ct = cos(theta)
                val st = sin(theta)
                // Superellipse flattening for crisp realistic webbing strap cross-section
                val sx = kotlin.math.sign(ct) * kotlin.math.abs(ct).let { kotlin.math.sqrt(it) }
                val sz = kotlin.math.sign(st) * kotlin.math.abs(st).let { kotlin.math.sqrt(it) }
                val px = sx * rx
                val pz = sz * rz
                val n = Vec3(ct / rx.coerceAtLeast(1e-4f), 0f, st / rz.coerceAtLeast(1e-4f)).normalized()
                verts[vi++] = px
                verts[vi++] = y
                verts[vi++] = pz
                verts[vi++] = n.x
                verts[vi++] = n.y
                verts[vi++] = n.z
                verts[vi++] = j.toFloat() / ringSlices
                verts[vi++] = u
            }
        }

        var ii = 0
        for (i in 0 until lengthSteps) {
            for (j in 0 until ringSlices) {
                val a = (i * cols + j).toShort()
                val b = ((i + 1) * cols + j).toShort()
                val c = ((i + 1) * cols + j + 1).toShort()
                val d = (i * cols + j + 1).toShort()
                inds[ii++] = a; inds[ii++] = b; inds[ii++] = c
                inds[ii++] = a; inds[ii++] = c; inds[ii++] = d
            }
        }
        return MeshData(verts, inds, inds.size)
    }
}
