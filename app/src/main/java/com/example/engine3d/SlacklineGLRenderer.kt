package com.example.engine3d

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.CharacterVisualProfile
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

data class SlacklineRenderState(
    val distanceMeters: Float = 0f,
    val lineLengthMeters: Float = 10f,
    val torsoTilt: Float = 0f,          // -1 (left fall) .. +1 (right fall)
    val armInputX: Float = 0f,          // -1 .. +1 counterweight tilt
    val armInputY: Float = 0f,          // -1 .. +1 raise/lower arms
    val leftFootLift: Float = 0f,       // 0 on line .. 1 lifted high
    val rightFootLift: Float = 0f,      // 0 on line .. 1 lifted high
    val leftFootZ: Float = 0f,          // local offset relative to climber forward Z (-forward)
    val rightFootZ: Float = 0f,
    val visual: CharacterVisualProfile,
    val fallen: Boolean = false,
    val reachedEnd: Boolean = false,
    val elapsedSec: Float = 0f
)

/**
 * Genuine OpenGL ES 3.0 3D Slackline Renderer:
 * - Renders the exact original sculpted 3D human climber model (same meshes, proportions,
 *   muscle mass, age stage, clothing, hair, harness & helmet as the climbing renderer!).
 * - Sunlit park meadow, sky gradient, framing trees, wooden anchor posts & taut yellow webbing
 *   stretching the exact dynamic lineLengthMeters based on the character's Balance skill.
 * - Behind-and-slightly-above 3rd-person camera tracks the climber forward to the end post.
 */
class SlacklineGLRenderer(
    initialState: SlacklineRenderState
) : GLSurfaceView.Renderer {

    private val stateRef = AtomicReference(initialState)
    private var stepCallback: ((Float) -> SlacklineRenderState)? = null
    private var lastFrameNanos = 0L

    private var solidProgram = 0
    private var skyProgram = 0
    private var skyVao = 0
    private var solidU: SolidUniforms? = null
    private val textures = ProceduralTextureSet()
    private val charMeshes = CharacterMeshSet()

    // Lean scenery meshes + shared sculpted character bundle
    private var sphereMesh: GlMesh? = null
    private var cylinderMesh: GlMesh? = null
    private var coneMesh: GlMesh? = null
    private var boxMesh: GlMesh? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var curCamPos = Vec3(0f, 2.25f, 3.3f)
    private var curTarget = Vec3(0f, 1.35f, -1.6f)
    private val sunDir = Vec3(0.48f, 0.78f, 0.42f).normalized()

    fun setStepper(cb: (Float) -> SlacklineRenderState) {
        stepCallback = cb
    }

    fun updateState(state: SlacklineRenderState) {
        stateRef.set(state)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.42f, 0.66f, 0.86f, 1f)

        solidProgram = ClimbingShaders.linkProgram(ClimbingShaders.SOLID_VERTEX, ClimbingShaders.SOLID_FRAGMENT)
        skyProgram = ClimbingShaders.linkProgram(ClimbingShaders.SKY_VERTEX, ClimbingShaders.SKY_FRAGMENT)
        solidU = SolidUniforms(solidProgram)

        val skyVaos = IntArray(1)
        GLES30.glGenVertexArrays(1, skyVaos, 0)
        skyVao = skyVaos[0]

        sphereMesh = GlMesh(MeshBuilders.buildSphere(8, 10))
        cylinderMesh = GlMesh(MeshBuilders.buildCylinder(10))
        coneMesh = GlMesh(MeshBuilders.buildCone(10))
        boxMesh = GlMesh(MeshBuilders.buildBox())
        charMeshes.init()
        textures.init()
        lastFrameNanos = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, w, h)
        Matrix.perspectiveM(projMatrix, 0, 52f, w.toFloat() / h.toFloat(), 0.2f, 90f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1e9f).coerceIn(0.001f, 0.045f)
        lastFrameNanos = now

        val st = stepCallback?.invoke(dt) ?: stateRef.get()
        val lineLen = st.lineLengthMeters.coerceAtLeast(4f)
        val climberZ = -st.distanceMeters.coerceIn(0f, lineLen)

        // Smooth behind-and-above 3rd person camera tracking the climber toward the finish tree
        val desiredCam = Vec3(st.torsoTilt * 0.28f, 2.28f, climberZ + 3.25f)
        val desiredTarget = Vec3(st.torsoTilt * 0.14f, 1.32f, climberZ - 1.85f)
        val camLerp = (dt * 8.5f).coerceIn(0.12f, 0.45f)
        curCamPos += (desiredCam - curCamPos) * camLerp
        curTarget += (desiredTarget - curTarget) * camLerp

        Matrix.setLookAtM(viewMatrix, 0, curCamPos.x, curCamPos.y, curCamPos.z, curTarget.x, curTarget.y, curTarget.z, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Bright sunny park sky gradient
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUseProgram(skyProgram)
        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        val su = solidU ?: return
        GLES30.glUseProgram(solidProgram)
        GLES30.glUniform3f(su.uCamPos, curCamPos.x, curCamPos.y, curCamPos.z)
        GLES30.glUniform3f(su.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform1f(su.uAlpha, 1f)

        // 2. Park lawn, dirt path under slackline, anchor trees & finish banner
        renderParkAndSlackline(su, lineLen, climberZ, st.torsoTilt, st.elapsedSec)

        // 3. EXACT Original 3D Sculpted Human Climber Model!
        renderHumanOnSlackline(su, st, lineLen, climberZ)
    }

    private fun renderParkAndSlackline(
        su: SolidUniforms,
        lineLen: Float,
        climberZ: Float,
        torsoTilt: Float,
        elapsedSec: Float
    ) {
        val midZ = -lineLen * 0.5f
        // Expansive textured sunlit grass lawn & worn dirt strip (matching Playground/Outdoor textures!)
        su.bindWorldTex(textures.parkGrass, 0.35f, 0.65f)
        drawBox(su, Vec3(0f, -0.06f, midZ), 38f, 0.12f, lineLen + 36f, 0.28f, 0.48f, 0.22f, 0.96f)
        su.bindWorldTex(textures.outdoorGround, 0.58f, 0.68f)
        drawBox(su, Vec3(0f, 0.005f, midZ), 1.4f, 0.01f, lineLen + 2.2f, 0.48f, 0.44f, 0.34f, 0.96f)
        su.bindNoTex()

        // Soft ambient shadow ellipse beneath climber on the grass
        drawEllipsoid(su, Vec3(torsoTilt * 0.20f, 0.018f, climberZ), 0.38f, 0.01f, 0.28f, 0.10f, 0.18f, 0.08f, 1f)

        // Start & End thick park trees / wooden anchor posts
        renderAnchorTree(su, z = 0.7f, isFinish = false)
        renderAnchorTree(su, z = -lineLen - 0.55f, isFinish = true)

        // Taut slackline webbing with slight bounce sag right under the climber's feet
        val lineY = 0.62f
        val sagAmount = (0.09f + sin(elapsedSec * 4.5f) * 0.008f) * (1f - kotlin.math.abs(torsoTilt) * 0.25f)
        val segments = 24
        val dz = (lineLen + 1.0f) / segments
        var prev = Vec3(0f, lineY, 0.5f)
        for (i in 1..segments) {
            val z = 0.5f - dz * i
            val dToClimber = kotlin.math.abs(z - climberZ)
            val sag = sagAmount * (1f - (dToClimber / (lineLen * 0.65f + 1.5f)).coerceIn(0f, 1f))
            val cur = Vec3(sin((z / lineLen) * PI.toFloat()) * torsoTilt * 0.035f, lineY - sag, z)
            val center = (prev + cur) * 0.5f
            drawBox(su, center, 0.068f, 0.014f, dz + 0.02f, 0.95f, 0.72f, 0.14f, 0.62f)
            prev = cur
        }

        // Meter marker stripes on the grass beside the line so progress feels super tangible!
        val totalMeters = lineLen.toInt()
        for (m in 1 until totalMeters) {
            val mz = -m.toFloat()
            val isGoalClose = m >= totalMeters - 1
            val mr = if (isGoalClose) 0.18f else 0.88f
            val mg = if (isGoalClose) 0.82f else 0.86f
            val mb = if (isGoalClose) 0.36f else 0.78f
            drawBox(su, Vec3(-0.78f, 0.02f, mz), 0.32f, 0.02f, 0.05f, mr, mg, mb, 0.8f)
            drawBox(su, Vec3(0.78f, 0.02f, mz), 0.32f, 0.02f, 0.05f, mr, mg, mb, 0.8f)
        }

        // Framing low-poly layered pine trees matching outdoor scenery style
        var tz = 2f
        var idx = 0
        while (tz > -lineLen - 14f) {
            val side = if (idx % 2 == 0) -1f else 1f
            val xOff = side * (4.6f + (idx % 3) * 1.4f)
            su.bindWorldTex(textures.woodGrain, 1.1f, 0.55f)
            drawCylSegment(su, Vec3(xOff, 0f, tz), Vec3(xOff, 1.8f + (idx % 2) * 0.3f, tz), 0.22f, 0.34f, 0.22f, 0.14f, 0.95f)
            su.bindNoTex()
            val sc = 1.65f + (idx % 2) * 0.35f
            coneMesh?.let { cm ->
                for ((yOff, rad, col) in listOf(
                    Triple(1.5f, 0.95f, Triple(0.16f, 0.36f, 0.18f)),
                    Triple(2.4f, 0.72f, Triple(0.20f, 0.42f, 0.20f)),
                    Triple(3.2f, 0.48f, Triple(0.26f, 0.48f, 0.22f))
                )) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, xOff, yOff, tz)
                    Matrix.scaleM(modelMatrix, 0, rad * sc, 1.1f * sc * 0.75f, rad * sc)
                    drawSolidMesh(su, cm, col.first, col.second, col.third, 0.92f)
                }
            }
            tz -= 5.0f
            idx++
        }
    }

    private fun renderAnchorTree(su: SolidUniforms, z: Float, isFinish: Boolean) {
        // Textured wooden post trunk
        su.bindWorldTex(textures.woodGrain, 1.1f, 0.60f)
        drawCylSegment(su, Vec3(0f, 0f, z), Vec3(0f, 2.6f, z), 0.28f, 0.38f, 0.26f, 0.16f, 0.92f)
        su.bindNoTex()
        // Webbing anchor sling wrapped around post
        drawCylSegment(su, Vec3(0f, 0.57f, z), Vec3(0f, 0.67f, z), 0.31f, 0.14f, 0.14f, 0.16f, 0.85f)
        if (isFinish) {
            // Goal green-gold finish ribbon & banner above the end post!
            drawBox(su, Vec3(0f, 2.25f, z + 0.05f), 1.25f, 0.34f, 0.06f, 0.16f, 0.72f, 0.34f, 0.55f)
            drawBox(su, Vec3(0f, 2.25f, z + 0.09f), 1.05f, 0.12f, 0.03f, 0.96f, 0.78f, 0.22f, 0.45f)
            coneMesh?.let { cm ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, 2.8f, z)
                Matrix.scaleM(modelMatrix, 0, 1.4f, 2.1f, 1.4f)
                drawSolidMesh(su, cm, 0.18f, 0.44f, 0.18f, 0.92f)
            }
        }
    }

    private fun renderHumanOnSlackline(
        su: SolidUniforms,
        st: SlacklineRenderState,
        lineLen: Float,
        climberZ: Float
    ) {
        val visual = st.visual
        val stage = visual.lifeStage
        val app = visual.appearance
        val hs = visual.heightScale.coerceIn(0.62f, 1.12f)
        val muscle = visual.muscleScale.coerceIn(0.65f, 1.45f)
        val limbBulk = (0.58f + muscle * 0.42f) * (0.72f + hs * 0.28f)
        val headMult = stage.headScale * hs.coerceIn(0.76f, 1.06f)
        val pelvisBulk = 0.72f + hs * 0.28f
        val torsoBulk = (0.58f + muscle * 0.45f) * pelvisBulk

        val pal = LowPolyCharacterRenderer.resolvePalette(
            characterId = visual.characterId,
            appearance = app,
            stage = stage,
            fallbackHasHarness = stage.wearsHarness
        )
        val skinR = pal.skinR; val skinG = pal.skinG; val skinB = pal.skinB
        val shirtR = pal.shirtR; val shirtG = pal.shirtG; val shirtB = pal.shirtB
        val pantR = pal.pantR; val pantG = pal.pantG; val pantB = pal.pantB
        val shoeR = pal.shoeR; val shoeG = pal.shoeG; val shoeB = pal.shoeB

        val lineY = 0.56f
        val fallDrop = if (st.fallen) 0.34f else 0f
        val tiltRad = st.torsoTilt * 0.62f
        val sinT = sin(tiltRad)
        val cosT = cos(tiltRad)

        // Hip sits cleanly above the slackline with realistic leg length
        val legHeight = 0.86f * hs
        val pelvis3 = Vec3(sinT * 0.16f + (if (st.fallen) st.torsoTilt * 0.35f else 0f), lineY + legHeight - fallDrop, climberZ)

        val spineLen = 0.48f * hs
        val chest3 = pelvis3 + Vec3(sinT * spineLen, cosT * spineLen, 0f)
        val neckBase3 = chest3 + Vec3(sinT * 0.05f, cosT * 0.05f, 0f)
        val head3 = neckBase3 + Vec3(sinT * 0.17f * hs, cosT * 0.17f * hs, 0f)

        val dMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, rotY, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, mesh, r, g, b, ro)
        }
        val dBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            drawBox(su, p, sx, sy, sz, r, g, b, ro)
        }
        val dEll: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, rx, ry, rz, r, g, b, ro ->
            drawEllipsoid(su, p, rx, ry, rz, r, g, b, ro)
        }
        val dCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit = { a, b, rad, r, g, bl, ro ->
            drawCylSegment(su, a, b, rad, r, g, bl, ro)
        }

        // Pelvis & Rounded Glutes + Shared Detailed Harness
        su.bindNoTex()
        charMeshes.pelvisGlutes?.let { gm ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pelvis3.x, pelvis3.y, pelvis3.z)
            Matrix.rotateM(modelMatrix, 0, (-Math.toDegrees(tiltRad.toDouble())).toFloat() * 0.45f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, 180f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, muscle * pelvisBulk * 0.96f, hs * 1.02f, muscle * pelvisBulk * 1.04f)
            drawSolidMesh(su, gm, pantR, pantG, pantB, 0.90f)
        } ?: drawEllipsoid(su, pelvis3, 0.14f * muscle * pelvisBulk, 0.105f * hs, 0.098f * muscle * pelvisBulk, pantR, pantG, pantB, 0.90f)
        LowPolyCharacterRenderer.drawHarnessDetails(charMeshes, pelvis3, hs, muscle, pelvisBulk, 1f, pal, dMesh, dBox, dEll, dCyl)

        // Torso & Rounded Deltoid Shoulder Girdle
        charMeshes.torso?.let { tm ->
            drawTaperedSegment(su, tm, pelvis3 + Vec3(0f, 0.02f * hs, 0f), chest3, shirtR, shirtG, shirtB, 0.86f, torsoBulk)
        }
        if (pal.isProStage) {
            LowPolyCharacterRenderer.drawProJacketDetails(pelvis3, chest3, hs, torsoBulk, 1f, dBox, dCyl)
        }
        val shHalfW = 0.18f * hs * (0.72f + muscle * 0.28f)
        val lSh3 = chest3 + Vec3(-cosT * shHalfW, sinT * shHalfW - 0.01f * hs, 0f)
        val rSh3 = chest3 + Vec3(cosT * shHalfW, -sinT * shHalfW - 0.01f * hs, 0f)
        val shoulderRad = 0.068f * torsoBulk
        charMeshes.shoulderGirdle?.let { sg ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, chest3.x - sinT * 0.02f * hs, chest3.y - cosT * 0.02f * hs, chest3.z)
            Matrix.rotateM(modelMatrix, 0, (-Math.toDegrees(tiltRad.toDouble())).toFloat(), 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, 180f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, torsoBulk * 0.98f, hs * 1.02f, torsoBulk * 0.98f)
            drawSolidMesh(su, sg, if (pal.isProStage) pal.sleeveR else shirtR, if (pal.isProStage) pal.sleeveG else shirtG, if (pal.isProStage) pal.sleeveB else shirtB, 0.86f)
        } ?: drawCylSegment(su, lSh3, rSh3, shoulderRad, if (pal.isProStage) pal.sleeveR else shirtR, if (pal.isProStage) pal.sleeveG else shirtG, if (pal.isProStage) pal.sleeveB else shirtB, 0.86f)
        drawSphere(su, lSh3, shoulderRad * 1.04f, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f)
        drawSphere(su, rSh3, shoulderRad * 1.04f, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f)

        // Shared Sculpted Head, Hair, Beard & Helmet
        drawCylSegment(su, neckBase3, head3 + Vec3(0f, -0.05f * headMult, 0f), 0.046f * pelvisBulk, skinR, skinG, skinB, 0.78f)
        LowPolyCharacterRenderer.drawDetailedHead(charMeshes, head3, headMult, -1f, pal, dMesh, dBox, dCyl)

        // SLIGHTLY RAISED ATHLETIC BALANCING ARMS (responding directly to center ARME stick!)
        val upperLen = 0.35f * hs
        val foreLen = 0.33f * hs
        val cheerRaise = if (st.reachedEnd) 0.55f else 0f
        val baseRaise = 0.36f + st.armInputY * -0.45f + cheerRaise

        val lElbow = lSh3 + Vec3(-upperLen * 0.92f, upperLen * (baseRaise - st.armInputX * 0.48f), -0.06f * hs)
        val lHand = lElbow + Vec3(-foreLen * 0.82f, foreLen * (0.48f - st.armInputX * 0.55f + cheerRaise * 0.4f), -0.05f * hs)
        val rElbow = rSh3 + Vec3(upperLen * 0.92f, upperLen * (baseRaise + st.armInputX * 0.48f), -0.06f * hs)
        val rHand = rElbow + Vec3(foreLen * 0.82f, foreLen * (0.48f + st.armInputX * 0.55f + cheerRaise * 0.4f), -0.05f * hs)

        renderArm(su, lSh3, lElbow, lHand, pal, limbBulk, pelvisBulk, dMesh, dBox)
        renderArm(su, rSh3, rElbow, rHand, pal, limbBulk, pelvisBulk, dMesh, dBox)

        // LEGS & LIFTED STEPPING FEET (feet physically lift off the yellow slackline webbing!)
        val hipSep = 0.105f * pelvisBulk
        val lHip = pelvis3 + Vec3(-hipSep, -0.04f * hs, 0f)
        val rHip = pelvis3 + Vec3(hipSep, -0.04f * hs, 0f)
        drawSphere(su, lHip, 0.082f * muscle * pelvisBulk, pantR, pantG, pantB, 0.90f)
        drawSphere(su, rHip, 0.082f * muscle * pelvisBulk, pantR, pantG, pantB, 0.90f)

        val lFootLiftY = st.leftFootLift.coerceIn(0f, 1f) * 0.36f * hs
        val rFootLiftY = st.rightFootLift.coerceIn(0f, 1f) * 0.36f * hs

        val lFoot = Vec3(-0.025f - st.leftFootLift * 0.09f, lineY + 0.04f + lFootLiftY, climberZ + st.leftFootZ)
        val rFoot = Vec3(0.025f + st.rightFootLift * 0.09f, lineY + 0.04f + rFootLiftY, climberZ + st.rightFootZ)

        val lKnee = Vec3(
            (lHip.x + lFoot.x) * 0.5f - 0.04f - st.leftFootLift * 0.06f,
            (lHip.y + lFoot.y) * 0.5f + 0.05f + st.leftFootLift * 0.14f,
            (lHip.z + lFoot.z) * 0.5f - 0.10f - st.leftFootLift * 0.12f
        )
        val rKnee = Vec3(
            (rHip.x + rFoot.x) * 0.5f + 0.04f + st.rightFootLift * 0.06f,
            (rHip.y + rFoot.y) * 0.5f + 0.05f + st.rightFootLift * 0.14f,
            (rHip.z + rFoot.z) * 0.5f - 0.10f - st.rightFootLift * 0.12f
        )

        renderLeg(su, lHip, lKnee, lFoot, pal, limbBulk, pelvisBulk, dMesh, dBox)
        renderLeg(su, rHip, rKnee, rFoot, pal, limbBulk, pelvisBulk, dMesh, dBox)
    }

    private fun renderArm(
        su: SolidUniforms,
        shoulder: Vec3,
        elbow: Vec3,
        hand: Vec3,
        pal: LowPolyCharacterRenderer.OutfitPalette,
        limbBulk: Float,
        pelvisBulk: Float,
        dMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        dBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        val uArm = charMeshes.upperArm
        val fArm = charMeshes.forearm
        if (uArm != null && fArm != null) {
            if (!pal.isSwimwear) {
                val sleeveEnd = shoulder + (elbow - shoulder) * (if (pal.isProStage) 0.94f else 0.48f)
                drawTaperedSegment(su, uArm, shoulder, sleeveEnd, pal.sleeveR, pal.sleeveG, pal.sleeveB, 0.86f, limbBulk * 1.08f)
                drawTaperedSegment(su, uArm, sleeveEnd, elbow, if (pal.isProStage) pal.sleeveR else pal.skinR, if (pal.isProStage) pal.sleeveG else pal.skinG, if (pal.isProStage) pal.sleeveB else pal.skinB, 0.80f, limbBulk)
            } else {
                drawTaperedSegment(su, uArm, shoulder, elbow, pal.skinR, pal.skinG, pal.skinB, 0.78f, limbBulk)
            }
            drawSphere(su, elbow, 0.048f * limbBulk, if (pal.isProStage) 0.28f else pal.skinR, if (pal.isProStage) 0.24f else pal.skinG, if (pal.isProStage) 0.22f else pal.skinB, 0.86f)
            if (pal.isProStage) {
                val patchEnd = elbow + (hand - elbow) * 0.26f
                val cuffStart = elbow + (hand - elbow) * 0.78f
                drawTaperedSegment(su, fArm, elbow, patchEnd, 0.30f, 0.25f, 0.22f, 0.90f, limbBulk * 1.04f)
                drawTaperedSegment(su, fArm, patchEnd, cuffStart, pal.shirtR, pal.shirtG, pal.shirtB, 0.86f, limbBulk * 1.02f)
                drawTaperedSegment(su, fArm, cuffStart, hand, 0.16f, 0.18f, 0.21f, 0.86f, limbBulk * 0.96f)
            } else {
                drawTaperedSegment(su, fArm, elbow, hand, pal.skinR, pal.skinG, pal.skinB, 0.78f, limbBulk)
            }
        }
        LowPolyCharacterRenderer.drawHand(charMeshes, hand, pelvisBulk, -1f, pal.skinR, pal.skinG, pal.skinB, dMesh, dBox)
    }

    private fun renderLeg(
        su: SolidUniforms,
        hip: Vec3,
        knee: Vec3,
        foot: Vec3,
        pal: LowPolyCharacterRenderer.OutfitPalette,
        limbBulk: Float,
        pelvisBulk: Float,
        dMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        dBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        val thighM = charMeshes.thigh
        val calfM = charMeshes.calf
        if (thighM != null && calfM != null) {
            if (pal.isChildStage && !pal.isSwimwear) {
                val shortsEnd = hip + (knee - hip) * 0.72f
                drawTaperedSegment(su, thighM, hip, shortsEnd, pal.pantR, pal.pantG, pal.pantB, 0.90f, limbBulk * 1.06f)
                drawTaperedSegment(su, thighM, shortsEnd, knee, pal.skinR, pal.skinG, pal.skinB, 0.80f, limbBulk * 0.94f)
            } else {
                drawTaperedSegment(su, thighM, hip, knee, pal.pantR, pal.pantG, pal.pantB, 0.90f, limbBulk)
            }
            val kneeColR = if (pal.isChildStage || pal.isSwimwear) pal.skinR else pal.pantR
            val kneeColG = if (pal.isChildStage || pal.isSwimwear) pal.skinG else pal.pantG
            val kneeColB = if (pal.isChildStage || pal.isSwimwear) pal.skinB else pal.pantB
            drawSphere(su, knee, 0.056f * limbBulk, kneeColR, kneeColG, kneeColB, 0.88f)
            if (pal.hasLongPants) {
                val cuffStart = knee + (foot - knee) * 0.78f
                drawTaperedSegment(su, calfM, knee, cuffStart, pal.pantR * 0.92f, pal.pantG * 0.92f, pal.pantB * 0.92f, 0.92f, limbBulk * 1.05f)
                drawTaperedSegment(su, calfM, cuffStart, foot, pal.pantR * 0.80f, pal.pantG * 0.80f, pal.pantB * 0.80f, 0.92f, limbBulk * 1.16f)
            } else {
                drawTaperedSegment(su, calfM, knee, foot, pal.skinR, pal.skinG, pal.skinB, 0.82f, limbBulk * 0.96f)
            }
        }
        LowPolyCharacterRenderer.drawBoot(charMeshes, foot, pelvisBulk, -1f, pal, dMesh, dBox)
    }

    private fun drawBox(su: SolidUniforms, pos: Vec3, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawSolidMesh(su, boxMesh!!, r, g, b, rough)
    }

    private fun drawSphere(su: SolidUniforms, pos: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
        drawSolidMesh(su, sphereMesh!!, r, g, b, rough)
    }

    private fun drawEllipsoid(su: SolidUniforms, pos: Vec3, rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, rx, ry, rz)
        drawSolidMesh(su, sphereMesh!!, r, g, b, rough)
    }

    private fun drawCylSegment(su: SolidUniforms, from: Vec3, to: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        val dir = diff * (1f / len)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(dir)
        Matrix.scaleM(modelMatrix, 0, radius, len, radius)
        drawSolidMesh(su, cylinderMesh!!, r, g, b, rough)
    }

    private fun drawTaperedSegment(
        su: SolidUniforms,
        mesh: GlMesh,
        from: Vec3,
        to: Vec3,
        r: Float, g: Float, b: Float,
        rough: Float,
        thicknessScale: Float
    ) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        val dir = diff * (1f / len)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(dir)
        Matrix.scaleM(modelMatrix, 0, thicknessScale, len, thicknessScale)
        drawSolidMesh(su, mesh, r, g, b, rough)
    }

    private fun orientYTo(dir: Vec3) {
        val dot = dir.y.coerceIn(-1f, 1f)
        if (dot < -0.9999f) {
            Matrix.rotateM(modelMatrix, 0, 180f, 1f, 0f, 0f)
        } else if (dot < 0.9999f) {
            val angleDeg = Math.toDegrees(acos(dot.toDouble())).toFloat()
            Matrix.rotateM(modelMatrix, 0, angleDeg, dir.z, 0f, -dir.x)
        }
    }

    private fun drawSolidMesh(su: SolidUniforms, mesh: GlMesh, r: Float, g: Float, b: Float, rough: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(su.uColor, r, g, b)
        GLES30.glUniform1f(su.uRoughness, rough)
        mesh.draw()
    }
}
