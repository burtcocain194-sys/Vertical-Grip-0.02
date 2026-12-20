package com.example.engine3d

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.IndoorRoutes
import com.example.model.CharacterAppearance
import com.example.model.HoldType
import com.example.model.LifeStage
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

object BelayTetherMath {
    const val MIN_CLIMBER_M = 1.0f
    const val MAX_CLIMBER_M = 8.6f

    /** Physical rope length required from Mammut Smart device up to the climber's tie-in knot. */
    fun neededRopeMeters(climberHeightMeters: Float): Float =
        1.05f + climberHeightMeters.coerceIn(0f, MAX_CLIMBER_M + 1f) * 0.96f

    /** Excess paid-out slack in meters (drives real 3D rope catenary sag). */
    fun slackMeters(ropeOutMeters: Float, climberHeightMeters: Float): Float =
        (ropeOutMeters - neededRopeMeters(climberHeightMeters)).coerceAtLeast(0f)

    /** True when the climber physically hits the end of the manually paid-out rope. */
    fun isShortRoped(ropeOutMeters: Float, climberHeightMeters: Float): Boolean =
        ropeOutMeters <= neededRopeMeters(climberHeightMeters) + 0.10f
}

data class BelayFpvState(
    val climberHeightMeters: Float = 1.2f,
    val ropeOutMeters: Float = 2.65f,
    val clippedCount: Int = 0,
    val isFalling: Boolean = false,
    val isShortRoped: Boolean = false,
    val isLowering: Boolean = false,
    val ropeSlipping: Boolean = false,
    val elapsedSec: Float = 0f,
    val partnerId: String = "jonas",
    val partnerAppearance: CharacterAppearance,
    val partnerStage: LifeStage = LifeStage.TEEN_16
)

/**
 * Real-time OpenGL ES 3.0 First-Person Perspective renderer for the Mammut Smart belay exam.
 * Shares the exact same ProceduralTextureSet, flat-faceted shaders, triangulated indoor wall,
 * grainy polyurethane holds, braided rope texture, and LowPolyCharacterRenderer as main gameplay!
 */
class BelayFpvGLRenderer(initialState: BelayFpvState) : GLSurfaceView.Renderer {

    private val stateRef = AtomicReference(initialState)

    private var solidProgram = 0
    private var solidU: SolidUniforms? = null
    private val textures = ProceduralTextureSet()
    private val charMeshes = CharacterMeshSet()

    private var boxMesh: GlMesh? = null
    private var sphereMesh: GlMesh? = null
    private var cylMesh: GlMesh? = null
    private var jugMesh: GlMesh? = null
    private var ledgeMesh: GlMesh? = null
    private var pinchMesh: GlMesh? = null
    private var crimpMesh: GlMesh? = null
    private var sloperMesh: GlMesh? = null
    private var footholdMesh: GlMesh? = null
    private var sidepullMesh: GlMesh? = null
    private var triWallMeshes: List<TriPanel> = emptyList()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private val sunDir = Vec3(0.45f, 0.72f, 0.65f).normalized()
    private var camPos = Vec3(3.55f, 1.58f, 3.85f)
    private var curLookY = 2.6f

    private val wallW = 7.0f
    private val wallH = 9.8f
    private val quickdrawHeightsNorm = floatArrayOf(0.24f, 0.44f, 0.66f, 0.88f)

    private data class TriPanel(val mesh: GlMesh, val r: Float, val g: Float, val b: Float)

    fun updateState(state: BelayFpvState) {
        stateRef.set(state)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.24f, 0.27f, 0.32f, 1f)

        solidProgram = ClimbingShaders.linkProgram(ClimbingShaders.SOLID_VERTEX, ClimbingShaders.SOLID_FRAGMENT)
        solidU = SolidUniforms(solidProgram)

        boxMesh = GlMesh(MeshBuilders.buildBox())
        sphereMesh = GlMesh(MeshBuilders.buildSphere(8, 10))
        cylMesh = GlMesh(MeshBuilders.buildCylinder(10))
        charMeshes.init()
        jugMesh = GlMesh(HoldMeshBuilders.buildJugMesh())
        ledgeMesh = GlMesh(HoldMeshBuilders.buildLedgeMesh())
        pinchMesh = GlMesh(HoldMeshBuilders.buildPinchMesh())
        crimpMesh = GlMesh(HoldMeshBuilders.buildCrimpMesh())
        sloperMesh = GlMesh(HoldMeshBuilders.buildSloperMesh())
        footholdMesh = GlMesh(HoldMeshBuilders.buildFootholdMesh())
        sidepullMesh = GlMesh(HoldMeshBuilders.buildOverhangSidepullMesh())

        textures.init()
        buildTriangulatedWall()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, w, h)
        val aspect = w.toFloat() / h.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, aspect, 0.15f, 60f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val s = stateRef.get()
        val su = solidU ?: return
        val laneX = 3.55f
        val climberWorldY = s.climberHeightMeters.coerceIn(0.8f, 8.9f)
        val slackM = BelayTetherMath.slackMeters(s.ropeOutMeters, s.climberHeightMeters)

        // Smooth FPV head-tilt looking up at the partner from the belayer's eyes
        val fallShake = if (s.isFalling || s.ropeSlipping) sin(s.elapsedSec * 42f) * 0.07f else 0f
        val targetLookY = (climberWorldY + 0.18f).coerceIn(2.0f, 8.6f)
        curLookY += (targetLookY - curLookY) * 0.12f
        camPos = Vec3(laneX + 0.12f + fallShake, 1.56f, 3.65f)

        Matrix.setLookAtM(
            viewMatrix, 0,
            camPos.x, camPos.y, camPos.z,
            laneX, curLookY, 0.1f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(solidProgram)
        GLES30.glUniform3f(su.uCamPos, camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(su.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform1f(su.uAlpha, 1f)

        // 1. Hall ceiling, textured rubber/textile floor mat & side steel columns
        su.bindWorldTex(textures.hallMat, 0.45f, 0.62f)
        drawBox(su, Vec3(wallW * 0.5f, -0.15f, 2.2f), 14f, 0.3f, 7.0f, 0.22f, 0.36f, 0.54f, 0.92f)
        su.bindNoTex()
        drawBox(su, Vec3(wallW * 0.5f, wallH + 0.15f, 2.5f), 14f, 0.3f, 8.0f, 0.24f, 0.26f, 0.30f, 0.95f)
        drawBox(su, Vec3(-0.15f, wallH * 0.5f, 0.1f), 0.3f, wallH, 0.6f, 0.20f, 0.22f, 0.26f, 0.8f)
        drawBox(su, Vec3(wallW + 0.15f, wallH * 0.5f, 0.1f), 0.3f, wallH, 0.6f, 0.20f, 0.22f, 0.26f, 0.8f)

        // 2. Textured triangulated indoor wall panels (M10 T-nut + matte friction panels!)
        drawBox(su, Vec3(wallW * 0.5f, wallH * 0.5f, -0.04f), wallW + 0.1f, wallH + 0.1f, 0.05f, 0.10f, 0.11f, 0.13f, 0.98f)
        Matrix.setIdentityM(modelMatrix, 0)
        triWallMeshes.forEachIndexed { i, p ->
            val texId = if ((i % 3) != 0) textures.plywoodTnut else textures.plywoodPlain
            su.bindWorldTex(texId, 0.72f, 0.72f)
            drawMesh(su, p.mesh, p.r, p.g, p.b, 0.90f)
        }

        // Textured bolted plywood volumes
        su.bindWorldTex(textures.plywoodPlain, 0.9f, 0.62f)
        for (v in IndoorRoutes.gymVolumes.take(3)) {
            drawBox(su, Vec3(v.cx, v.cy, v.depth * 0.42f), v.width, v.height, v.depth, v.r, v.g, v.b, 0.90f)
        }

        // 3. Textured grainy polyurethane climbing holds
        su.bindWorldTex(textures.holdResin, 2.8f, 0.58f)
        for (route in IndoorRoutes.allRoutes) {
            val isMain = route.id == "green"
            val dim = if (isMain) 1.0f else 0.58f
            for (h in route.holds) {
                if (h.y > wallH - 0.35f) continue
                val mesh = when (h.type) {
                    HoldType.JUG -> jugMesh
                    HoldType.LEDGE -> ledgeMesh
                    HoldType.PINCH -> pinchMesh
                    HoldType.CRIMP -> crimpMesh
                    HoldType.SLOPER -> sloperMesh
                    HoldType.FOOTHOLD -> footholdMesh
                    HoldType.OVERHANG_HOLD -> sidepullMesh
                } ?: continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, h.x, h.y, 0.04f)
                if (h.rotationDeg != 0f) Matrix.rotateM(modelMatrix, 0, h.rotationDeg, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, h.width * 0.44f, h.height * 0.44f, 0.09f)
                drawMesh(su, mesh, route.r * dim + (if (isMain) 0f else 0.12f), route.g * dim + (if (isMain) 0f else 0.12f), route.b * dim + (if (isMain) 0f else 0.12f), 0.72f)
            }
        }
        su.bindNoTex()

        // 4. Quickdraws along the partner's lead line
        val drawYs = FloatArray(quickdrawHeightsNorm.size) { 1.05f + quickdrawHeightsNorm[it] * 7.65f }
        for (i in drawYs.indices) {
            val qy = drawYs[i]
            val clipped = i < s.clippedCount
            drawSphere(su, Vec3(laneX, qy, 0.07f), 0.036f, 0.78f, 0.80f, 0.84f, 0.18f)
            drawBox(
                su, Vec3(laneX, qy - 0.11f, 0.12f), 0.034f, 0.16f, 0.015f,
                if (clipped) 0.24f else 0.90f,
                if (clipped) 0.78f else 0.56f,
                if (clipped) 0.45f else 0.18f,
                0.85f
            )
            drawSphere(
                su, Vec3(laneX, qy - 0.22f, 0.15f), if (clipped) 0.045f else 0.040f,
                if (clipped) 0.24f else 0.84f,
                if (clipped) 0.84f else 0.86f,
                if (clipped) 0.48f else 0.88f,
                0.18f
            )
        }

        // 5. Partner Climber rendered via shared LowPolyCharacterRenderer!
        // When short-roped (taut at end of manually paid-out rope), climber visibly struggles & reaches upward!
        val struggle = if (s.isShortRoped && !s.isFalling && !s.isLowering) sin(s.elapsedSec * 11.5f) else 0f
        val bobX = when {
            s.isFalling || s.isLowering -> 0f
            s.isShortRoped -> sin(s.elapsedSec * 9.0f) * 0.045f
            else -> sin(s.elapsedSec * 2.4f) * 0.18f
        }
        val bobY = if (s.isShortRoped) abs(struggle) * 0.055f else 0f
        val pelvis = Vec3(laneX + bobX, climberWorldY + bobY, 0.30f)
        val chest = Vec3(laneX + bobX, climberWorldY + 0.50f + bobY * 0.8f, 0.28f)
        val head = Vec3(laneX + bobX, climberWorldY + 0.76f + bobY * 0.6f, 0.26f)

        val pal = LowPolyCharacterRenderer.resolvePalette(
            characterId = s.partnerId,
            appearance = s.partnerAppearance,
            stage = s.partnerStage,
            fallbackHasHarness = true
        )
        val dMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, rotY, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawMesh(su, mesh, r, g, b, ro)
        }
        val dBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            drawBox(su, p, sx, sy, sz, r, g, b, ro)
        }
        val dEll: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, rx, ry, rz, r, g, b, ro ->
            drawEllipsoid(su, p, rx, ry, rz, r, g, b, ro)
        }
        val dCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit = { a, b, rad, r, g, bl, ro ->
            drawCyl(su, a, b, rad, r, g, bl, ro)
        }

        charMeshes.torso?.let { tm ->
            drawTapered(su, tm, pelvis + Vec3(0f, 0.02f, 0f), chest, pal.shirtR, pal.shirtG, pal.shirtB, 0.86f, 1.0f)
        }
        if (pal.isProStage) {
            LowPolyCharacterRenderer.drawProJacketDetails(pelvis, chest, 1f, 1f, 1f, dBox, dCyl)
        }
        charMeshes.pelvisGlutes?.let { gm ->
            dMesh(gm, pelvis, 0.96f, 1.02f, 1.04f, 180f, pal.pantR, pal.pantG, pal.pantB, 0.90f)
        } ?: drawEllipsoid(su, pelvis, 0.14f, 0.105f, 0.098f, pal.pantR, pal.pantG, pal.pantB, 0.90f)
        LowPolyCharacterRenderer.drawHarnessDetails(charMeshes, pelvis, 1f, 1f, 1f, 1f, pal, dMesh, dBox, dEll, dCyl)

        drawCyl(su, chest + Vec3(0f, 0.04f, 0f), head + Vec3(0f, -0.05f, 0f), 0.046f, pal.skinR, pal.skinG, pal.skinB, 0.78f)
        LowPolyCharacterRenderer.drawDetailedHead(charMeshes, head, 1.0f, -1f, pal, dMesh, dBox, dCyl)

        // Animated arms & legs (explicit reaching/kicking struggle when physically blocked by short rope!)
        val stride = when {
            s.isFalling -> 0.32f
            s.isLowering -> 0.05f
            s.isShortRoped -> struggle * 0.28f
            else -> sin(s.elapsedSec * 4.8f) * 0.22f
        }
        val reachExtra = if (s.isShortRoped) 0.16f + abs(struggle) * 0.10f else 0f
        val lSh = chest + Vec3(-0.18f, -0.01f, 0f)
        val rSh = chest + Vec3(0.18f, -0.01f, 0f)
        val lHand = Vec3(laneX - 0.34f, chest.y + 0.44f + reachExtra + stride * 0.6f, 0.10f)
        val rHand = Vec3(laneX + 0.34f, chest.y + 0.44f + reachExtra - stride * 0.6f, 0.10f)
        val lElbow = (lSh + lHand) * 0.5f + Vec3(-0.14f, -0.06f, 0.14f)
        val rElbow = (rSh + rHand) * 0.5f + Vec3(0.14f, -0.06f, 0.14f)

        charMeshes.shoulderGirdle?.let { sg ->
            dMesh(sg, chest + Vec3(0f, -0.02f, 0f), 0.98f, 1.02f, 0.98f, 180f, if (pal.isProStage) pal.sleeveR else pal.shirtR, if (pal.isProStage) pal.sleeveG else pal.shirtG, if (pal.isProStage) pal.sleeveB else pal.shirtB, 0.86f)
        } ?: drawCyl(su, lSh, rSh, 0.066f, if (pal.isProStage) pal.sleeveR else pal.shirtR, if (pal.isProStage) pal.sleeveG else pal.shirtG, if (pal.isProStage) pal.sleeveB else pal.shirtB, 0.86f)
        drawSphere(su, lSh, 0.068f, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f)
        drawSphere(su, rSh, 0.068f, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f)

        val uArm = charMeshes.upperArm
        val fArm = charMeshes.forearm
        if (uArm != null && fArm != null) {
            for ((sh, el, hd) in listOf(Triple(lSh, lElbow, lHand), Triple(rSh, rElbow, rHand))) {
                val slvEnd = sh + (el - sh) * (if (pal.isProStage) 0.94f else 0.48f)
                drawTapered(su, uArm, sh, slvEnd, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f, 1.12f)
                drawTapered(su, uArm, slvEnd, el, if (pal.isProStage) pal.sleeveR else pal.skinR, if (pal.isProStage) pal.sleeveG else pal.skinG, if (pal.isProStage) pal.sleeveB else pal.skinB, 0.80f, 1.0f)
                drawSphere(su, el, 0.048f, if (pal.isProStage) 0.28f else pal.skinR, if (pal.isProStage) 0.24f else pal.skinG, if (pal.isProStage) 0.22f else pal.skinB, 0.86f)
                if (pal.isProStage) {
                    val patchEnd = el + (hd - el) * 0.26f
                    val cuffStart = el + (hd - el) * 0.78f
                    drawTapered(su, fArm, el, patchEnd, 0.30f, 0.25f, 0.22f, 0.90f, 1.04f)
                    drawTapered(su, fArm, patchEnd, cuffStart, pal.shirtR, pal.shirtG, pal.shirtB, 0.86f, 1.02f)
                    drawTapered(su, fArm, cuffStart, hd, 0.16f, 0.18f, 0.21f, 0.86f, 0.96f)
                } else {
                    drawTapered(su, fArm, el, hd, pal.skinR, pal.skinG, pal.skinB, 0.78f, 1.0f)
                }
                LowPolyCharacterRenderer.drawHand(charMeshes, hd, 1f, -1f, pal.skinR, pal.skinG, pal.skinB, dMesh, dBox)
            }
        }

        val lHip = pelvis + Vec3(-0.11f, -0.04f, 0f)
        val rHip = pelvis + Vec3(0.11f, -0.04f, 0f)
        val kickBack = if (s.isShortRoped) abs(struggle) * 0.16f else 0f
        val lFoot = Vec3(laneX - 0.26f, pelvis.y - 0.72f - stride * 0.45f, 0.10f + kickBack)
        val rFoot = Vec3(laneX + 0.26f, pelvis.y - 0.72f + stride * 0.45f, 0.10f + kickBack * 0.7f)
        val lKnee = (lHip + lFoot) * 0.5f + Vec3(-0.16f, 0.10f, 0.14f)
        val rKnee = (rHip + rFoot) * 0.5f + Vec3(0.16f, 0.10f, 0.14f)

        val thighM = charMeshes.thigh
        val calfM = charMeshes.calf
        if (thighM != null && calfM != null) {
            for ((hp, kn, ft) in listOf(Triple(lHip, lKnee, lFoot), Triple(rHip, rKnee, rFoot))) {
                drawSphere(su, hp, 0.082f, pal.pantR, pal.pantG, pal.pantB, 0.90f)
                drawTapered(su, thighM, hp, kn, pal.pantR, pal.pantG, pal.pantB, 0.90f, 1.06f)
                drawSphere(su, kn, 0.056f, pal.pantR, pal.pantG, pal.pantB, 0.90f)
                if (pal.hasLongPants) {
                    val cuffStart = kn + (ft - kn) * 0.78f
                    drawTapered(su, calfM, kn, cuffStart, pal.pantR * 0.92f, pal.pantG * 0.92f, pal.pantB * 0.92f, 0.92f, 1.05f)
                    drawTapered(su, calfM, cuffStart, ft, pal.pantR * 0.80f, pal.pantG * 0.80f, pal.pantB * 0.80f, 0.92f, 1.16f)
                } else {
                    drawTapered(su, calfM, kn, ft, pal.skinR, pal.skinG, pal.skinB, 0.82f, 0.96f)
                }
                LowPolyCharacterRenderer.drawBoot(charMeshes, ft, 1f, -1f, pal, dMesh, dBox)
            }
        }

        // 6. Real Physical Braided Climbing Rope with Dynamic Slack Sag & Red Tight-Rope Veil!
        val deviceAnchor = Vec3(camPos.x - 0.08f, camPos.y - 0.52f, camPos.z - 0.72f)
        val taut = s.isFalling || s.isShortRoped
        val pts = mutableListOf(deviceAnchor)
        for (i in 0 until s.clippedCount.coerceAtMost(drawYs.size)) {
            pts += Vec3(laneX, drawYs[i] - 0.22f, 0.17f)
        }
        pts += pelvis + Vec3(0f, 0.02f, 0.12f)

        // Real quadratic/catenary sag grows directly with excess paid-out slackMeters!
        val mainSag = if (taut) 0f else (slackM * 0.72f).coerceIn(0f, 2.35f)
        val segList = mutableListOf<Pair<Vec3, Vec3>>()
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val localSag = when {
                taut -> 0f
                i == 0 -> mainSag
                i == pts.lastIndex - 1 -> mainSag * 0.36f
                else -> mainSag * 0.14f
            }
            var prev = a
            val segs = 10
            for (k in 1..segs) {
                val t = k.toFloat() / segs
                val dip = sin(t * PI.toFloat()) * localSag
                val sway = if (taut) 0f else sin(t * PI.toFloat() * 2f) * (slackM * 0.08f).coerceAtMost(0.24f)
                val p = Vec3(
                    a.x + (b.x - a.x) * t + sway,
                    a.y + (b.y - a.y) * t - dip,
                    a.z + (b.z - a.z) * t + dip * 0.42f
                )
                segList += prev to p
                prev = p
            }
        }

        // Draw core braided rope using Bild 2 indoor red/black kernmantle weave!
        su.bindUvTex(textures.ropeIndoor, 2.4f, 0.88f)
        val rCol = if (s.isShortRoped) 1.0f else if (taut) 0.98f else 0.92f
        val gCol = if (s.isShortRoped) 0.24f else if (taut) 0.52f else 0.44f
        val bCol = if (s.isShortRoped) 0.22f else if (taut) 0.24f else 0.22f
        for ((p0, p1) in segList) {
            drawCyl(su, p0, p1, 0.023f, rCol, gCol, bCol, 0.78f)
        }
        su.bindNoTex()

        // Subtle translucent red veil around the taut rope whenever the climber is short-roped!
        if (s.isShortRoped && !s.isFalling) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glUniform1f(su.uAlpha, 0.28f + 0.08f * abs(sin(s.elapsedSec * 5.0f)))
            for ((p0, p1) in segList) {
                drawCyl(su, p0, p1, 0.068f, 0.95f, 0.14f, 0.12f, 1.0f)
            }
            GLES30.glUniform1f(su.uAlpha, 1f)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun buildTriangulatedWall() {
        val palette = listOf(
            Triple(0.70f, 0.62f, 0.50f),
            Triple(0.56f, 0.50f, 0.42f),
            Triple(0.46f, 0.49f, 0.42f),
            Triple(0.32f, 0.42f, 0.52f),
            Triple(0.24f, 0.34f, 0.46f)
        )
        val cols = 4; val rows = 4
        val dx = wallW / cols; val dy = wallH / rows
        val built = mutableListOf<TriPanel>()
        var idx = 0
        for (ry in 0 until rows) {
            for (cx in 0 until cols) {
                fun jitter(ix: Int, iy: Int): Vec3 {
                    val ex = ix == 0 || ix == cols
                    val ey = iy == 0 || iy == rows
                    val jx = if (ex) 0f else sin((ix * 13 + iy * 7).toFloat()) * dx * 0.16f
                    val jy = if (ey) 0f else cos((ix * 5 + iy * 17).toFloat()) * dy * 0.14f
                    val jz = if (ex || ey) 0.02f else 0.02f + abs(sin((ix * 3 + iy * 11).toFloat())) * 0.025f
                    return Vec3(ix * dx + jx, iy * dy + jy, jz)
                }
                val bl = jitter(cx, ry); val br = jitter(cx + 1, ry)
                val tl = jitter(cx, ry + 1); val tr = jitter(cx + 1, ry + 1)
                val c1 = palette[(idx++) % palette.size]
                val c2 = palette[(idx++) % palette.size]
                if (((cx + ry) and 1) == 0) {
                    built += TriPanel(GlMesh(MeshBuilders.buildTriangle(bl, br, tr)), c1.first, c1.second, c1.third)
                    built += TriPanel(GlMesh(MeshBuilders.buildTriangle(bl, tr, tl)), c2.first, c2.second, c2.third)
                } else {
                    built += TriPanel(GlMesh(MeshBuilders.buildTriangle(bl, br, tl)), c1.first, c1.second, c1.third)
                    built += TriPanel(GlMesh(MeshBuilders.buildTriangle(br, tr, tl)), c2.first, c2.second, c2.third)
                }
            }
        }
        triWallMeshes = built
    }

    private fun drawBox(su: SolidUniforms, pos: Vec3, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(su, boxMesh!!, r, g, b, rough)
    }

    private fun drawSphere(su: SolidUniforms, pos: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
        drawMesh(su, sphereMesh!!, r, g, b, rough)
    }

    private fun drawEllipsoid(su: SolidUniforms, pos: Vec3, rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, rx, ry, rz)
        drawMesh(su, sphereMesh!!, r, g, b, rough)
    }

    private fun drawCyl(su: SolidUniforms, from: Vec3, to: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(diff * (1f / len))
        Matrix.scaleM(modelMatrix, 0, radius, len, radius)
        drawMesh(su, cylMesh!!, r, g, b, rough)
    }

    private fun drawTapered(su: SolidUniforms, mesh: GlMesh, from: Vec3, to: Vec3, r: Float, g: Float, b: Float, rough: Float, thickness: Float) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(diff * (1f / len))
        Matrix.scaleM(modelMatrix, 0, thickness, len, thickness)
        drawMesh(su, mesh, r, g, b, rough)
    }

    private fun orientYTo(dir: Vec3) {
        val dot = dir.y.coerceIn(-1f, 1f)
        if (dot < -0.9999f) Matrix.rotateM(modelMatrix, 0, 180f, 1f, 0f, 0f)
        else if (dot < 0.9999f) Matrix.rotateM(modelMatrix, 0, Math.toDegrees(acos(dot.toDouble())).toFloat(), dir.z, 0f, -dir.x)
    }

    private fun drawMesh(su: SolidUniforms, mesh: GlMesh, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(su.uColor, r, g, b)
        GLES30.glUniform1f(su.uRoughness, rough)
        mesh.draw()
    }
}
