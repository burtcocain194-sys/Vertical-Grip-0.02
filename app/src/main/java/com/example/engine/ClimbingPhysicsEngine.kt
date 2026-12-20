package com.example.engine

import com.example.engine3d.RockSurfaceField
import com.example.model.CalloutStyle
import com.example.model.CharacterSkills
import com.example.model.ClimbPhase
import com.example.model.ClimbingEvent
import com.example.model.ClimbingRoute
import com.example.model.EnvironmentTheme
import com.example.model.FloatingCallout
import com.example.model.HoldType
import com.example.model.LimbState
import com.example.model.LimbType
import com.example.model.Particle
import com.example.model.ParticleKind
import com.example.model.PhysicsSnapshot
import com.example.model.QuickdrawBolt
import com.example.model.RockHold
import com.example.model.RopeClipState
import com.example.model.Vec2
import com.example.model.WallAngle
import com.example.model.solveTwoBoneIKWithPole
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Thread-safe hold-free 3D climbing physics engine:
 * - Anatomically accurate human joint limits & limb spans
 * - Real core tension ("Körperspannung") pulling hips tight to the rock face
 * - Dynamic climbing moves (fast flick / dyno impulse + leg drive)
 * - Manual interactive rope-to-quickdraw clipping ("Seil greifen -> Bogen/Haken zur Exe")
 * - Shake-out recovery ("Ausschütteln") with chalk dust bursts and temporary grip boost
 */
class ClimbingPhysicsEngine(
    initialRoute: ClimbingRoute,
    private val random: Random = Random(42)
) {
    private val lock = Any()

    private var route: ClimbingRoute = initialRoute
    @Volatile
    var rockSurface: RockSurfaceField = RockSurfaceField(initialRoute)
        private set

    private var phase: ClimbPhase = ClimbPhase.CLIMBING
    private var pelvis: Vec2 = Vec2(3.5f, 1.35f)
    private var pelvisVel: Vec2 = Vec2()
    private var torsoAngle: Float = 0f
    private var torsoAngularVel: Float = 0f
    private var coreTension: Float = 1.0f

    private val limbs: MutableMap<LimbType, LimbState> = mutableMapOf()
    private val clippedBolts: MutableSet<String> = mutableSetOf()
    private var ropeLength: Float = 2.0f
    private var ropeTension: Float = 0f
    private var fallCatchTimer: Float = 0f

    private var elapsedMs: Long = 0L
    private var falls: Int = 0
    private var maxHeightReached: Float = 0f
    private var cameraY: Float = 2.4f
    private var screenShake: Float = 0f

    private val particles: MutableList<Particle> = mutableListOf()
    private val callouts: MutableList<FloatingCallout> = mutableListOf()
    private var nextCalloutId: Long = 1L

    private val pendingEvents: MutableList<ClimbingEvent> = mutableListOf()
    private var dragLimb: LimbType? = null
    private val activeJoystickVectors: MutableMap<LimbType, Vec2> = mutableMapOf()
    private val dragTargetPositions: MutableMap<LimbType, Vec2> = mutableMapOf()
    private var lastJoystickVec: Vec2 = Vec2()
    private var lastImpulseMs: Long = 0L
    private var physicsAccum: Float = 0f

    // Interactive Checkpoint Rope-Clipping State
    private var holdingRopeLimb: LimbType? = null
    private var ropeTargetBolt: QuickdrawBolt? = null
    private var ropeGrabOrigin: Vec2 = Vec2()
    private var maxArcOffset: Float = 0f
    private var hadGateApproach: Boolean = false
    private var wrongSideWarningTimer: Float = 0f
    private var wrongSideBounceCooldown: Float = 0f
    private val prevHandPos: MutableMap<LimbType, Vec2> = mutableMapOf()
    private val lastHandMoveTimeMs: MutableMap<LimbType, Long> = mutableMapOf()
    private val lastHandSwipeSpeed: MutableMap<LimbType, Float> = mutableMapOf()
    private var clipRopeTip: Vec2? = null

    // Career / environment & skill modifiers
    private var environmentTheme: EnvironmentTheme = EnvironmentTheme.OUTDOOR_CRAG
    private var hasRope: Boolean = true
    private var hasClippingUI: Boolean = true
    private var showClipTutorialOverlay: Boolean = false
    private var skills: CharacterSkills = CharacterSkills(50f, 50f, 50f, 50f, 50f, 50f, 50f)
    private var heightScale: Float = 1.0f
    private var fellInWater: Boolean = false
    private var jumpAnimProgress: Float = 0f
    private var isTopRope: Boolean = false
    private var topHoldTimer: Float = 0f
    private var activeIndoorRouteId: String? = null
    private var isStandingOnGround: Boolean = false
    private var isHangingFromRope: Boolean = false
    private var hangBaseY: Float = 0f
    private var hasPlacedBraceFeet: Boolean = false
    private var wallSwingOffset: Float = 0f
    private var hangSwingPhase: Float = 0f

    companion object {
        // Rigid human climbing proportions (~1.78m athlete) — MAX_*_REACH is strictly <= bone sum!
        const val TORSO_LENGTH = 0.50f
        const val SHOULDER_HALF_WIDTH = 0.20f
        const val HIP_HALF_WIDTH = 0.125f
        const val ARM_UPPER_LEN = 0.39f
        const val ARM_LOWER_LEN = 0.36f
        const val LEG_UPPER_LEN = 0.48f
        const val LEG_LOWER_LEN = 0.46f
        const val MAX_HAND_REACH = 0.74f // <= 0.39 + 0.36 = 0.75m rigid arm length
        const val MAX_FOOT_REACH = 0.92f // <= 0.48 + 0.46 = 0.94m rigid leg length
        const val GRAVITY = 9.2f
        const val SHAKE_BOOST_DURATION = 4.2f
        const val CLIP_INTERACT_RADIUS = 1.14f
        const val CLIP_SPAN = 0.36f
        const val ROPE_LOOP_HEIGHT = 0.22f
        const val MIN_ROPE_GRAB_SPEED = 0.72f
        const val GROUND_FLOOR_Y = 0.04f
        const val FIXED_DT = 1f / 120f
    }

    init {
        reset(initialRoute)
    }

    fun reset(
        newRoute: ClimbingRoute = route,
        existingSurface: RockSurfaceField? = null,
        environment: EnvironmentTheme = environmentTheme,
        hasRope: Boolean = this.hasRope,
        hasClippingUI: Boolean = this.hasClippingUI,
        showClipTutorialOverlay: Boolean = this.showClipTutorialOverlay,
        skills: CharacterSkills = this.skills,
        heightScale: Float = this.heightScale,
        isTopRope: Boolean = this.isTopRope,
        activeIndoorRouteId: String? = this.activeIndoorRouteId,
        startOnGround: Boolean = (newRoute.cragId.isNotEmpty() || environment == EnvironmentTheme.OUTDOOR_CRAG) &&
            !isTopRope &&
            environment != EnvironmentTheme.MEDITERRANEAN_COVE &&
            environment != EnvironmentTheme.PLAYGROUND_PYRAMID
    ) = synchronized(lock) {
        val routeChanged = newRoute.id != route.id
        route = newRoute
        environmentTheme = environment
        this.hasRope = hasRope
        this.hasClippingUI = hasClippingUI
        this.showClipTutorialOverlay = showClipTutorialOverlay
        this.skills = skills
        this.heightScale = heightScale.coerceIn(0.58f, 1.14f)
        this.isTopRope = isTopRope
        this.topHoldTimer = 0f
        this.activeIndoorRouteId = activeIndoorRouteId
        rockSurface = when {
            existingSurface != null -> existingSurface
            routeChanged -> RockSurfaceField(newRoute)
            else -> rockSurface
        }
        phase = ClimbPhase.CLIMBING
        clippedBolts.clear()
        particles.clear()
        callouts.clear()
        pendingEvents.clear()
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        physicsAccum = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        wrongSideBounceCooldown = 0f
        prevHandPos.clear()
        lastHandMoveTimeMs.clear()
        lastHandSwipeSpeed.clear()
        clipRopeTip = null
        elapsedMs = 0L
        falls = 0
        screenShake = 0f
        ropeTension = 0f
        coreTension = 1.0f
        fallCatchTimer = 0f
        fellInWater = false
        jumpAnimProgress = 0f
        topHoldTimer = 0f
        torsoAngle = 0f
        torsoAngularVel = 0f
        pelvisVel = Vec2()
        isHangingFromRope = false
        hangBaseY = 0f
        hasPlacedBraceFeet = false
        wallSwingOffset = 0f
        hangSwingPhase = 0f

        val hs = this.heightScale
        limbs.clear()
        if (startOnGround) {
            isStandingOnGround = true
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            pelvis = Vec2(laneX, 0.94f * hs)
            val shoulderY = pelvis.y + TORSO_LENGTH * hs
            val lfPos = Vec2(laneX - 0.14f * hs, GROUND_FLOOR_Y)
            val rfPos = Vec2(laneX + 0.14f * hs, GROUND_FLOOR_Y)
            val lhPos = Vec2(laneX - 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f))
            val rhPos = Vec2(laneX + 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f))

            maxHeightReached = pelvis.y + TORSO_LENGTH * hs
            cameraY = (pelvis.y + 0.68f).coerceAtLeast(1.45f)
            ropeLength = 1.4f

            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, clampToAnatomy(LimbType.LEFT_HAND, lhPos))
                .copy(attachedHoldId = null, isSmearing = false, gripQuality = 0f)
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, clampToAnatomy(LimbType.RIGHT_HAND, rhPos))
                .copy(attachedHoldId = null, isSmearing = false, gripQuality = 0f)
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, clampToAnatomy(LimbType.LEFT_FOOT, lfPos))
                .copy(attachedHoldId = "ground", isSmearing = false, gripQuality = 1f)
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, clampToAnatomy(LimbType.RIGHT_FOOT, rfPos))
                .copy(attachedHoldId = "ground", isSmearing = false, gripQuality = 1f)
        } else {
            isStandingOnGround = false
            val startHolds = route.holds.filter { it.isStart }.ifEmpty { route.holds.sortedBy { it.y }.take(4) }
            val sortedByY = startHolds.sortedBy { it.y }
            val lowerPair = sortedByY.take(2).sortedBy { it.x }
            val upperPair = sortedByY.drop(2).take(2).sortedBy { it.x }

            val lfPos = findHold(route.startLeftFoot)?.position ?: lowerPair.firstOrNull()?.position ?: Vec2(route.laneCenterX - 0.34f, 0.60f)
            val rfPos = findHold(route.startRightFoot)?.position ?: lowerPair.lastOrNull()?.position ?: Vec2(route.laneCenterX + 0.34f, 0.64f)
            val lhPos = findHold(route.startLeftHand)?.position ?: upperPair.firstOrNull()?.position ?: Vec2(route.laneCenterX - 0.46f, 1.85f)
            val rhPos = findHold(route.startRightHand)?.position ?: upperPair.lastOrNull()?.position ?: Vec2(route.laneCenterX + 0.46f, 1.89f)

            val avgFootY = (lfPos.y + rfPos.y) * 0.5f
            val avgHandY = (lhPos.y + rhPos.y) * 0.5f
            val avgX = (lhPos.x + rhPos.x + lfPos.x + rfPos.x) * 0.25f
            pelvis = Vec2(avgX.coerceIn(0.65f, route.widthMeters - 0.65f), (avgFootY + 0.72f).coerceAtMost(avgHandY - 0.52f))
            maxHeightReached = pelvis.y + TORSO_LENGTH * hs
            cameraY = pelvis.y + 0.65f
            ropeLength = pelvis.y + 0.6f

            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, clampToAnatomy(LimbType.LEFT_HAND, lhPos))
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, clampToAnatomy(LimbType.RIGHT_HAND, rhPos))
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, clampToAnatomy(LimbType.LEFT_FOOT, lfPos))
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, clampToAnatomy(LimbType.RIGHT_FOOT, rfPos))
        }

        recomputeKinematics()
    }

    /**
     * Resumes climbing directly FROM the hanging position in the rope (no teleporting above the bolt!).
     * On steep overhangs where the climber hangs beyond arm reach, an automatic pendulum swing brings
     * the climber back toward the rock so they can reach and grab holds again.
     */
    fun resumeFromLastBolt() = synchronized(lock) {
        val lastBolt = highestClippedBolt()
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        phase = ClimbPhase.CLIMBING
        pelvisVel = Vec2()
        torsoAngle = 0f
        torsoAngularVel = 0f
        coreTension = 0.48f
        fallCatchTimer = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        clipRopeTip = null
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        isStandingOnGround = false

        if (lastBolt == null) {
            // Fell without any clipped bolt: back on the solid ground ready to climb again
            isStandingOnGround = true
            isHangingFromRope = false
            hasPlacedBraceFeet = false
            wallSwingOffset = 0f
            ropeTension = 0f
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            pelvis = Vec2(laneX, 0.94f * hs)
            val shoulderY = pelvis.y + TORSO_LENGTH * hs
            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, Vec2(laneX - 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f)))
                .copy(attachedHoldId = null, isSmearing = false, stamina = 92f)
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, Vec2(laneX + 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f)))
                .copy(attachedHoldId = null, isSmearing = false, stamina = 92f)
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, Vec2(laneX - 0.14f * hs, GROUND_FLOOR_Y))
                .copy(attachedHoldId = "ground", isSmearing = false, stamina = 96f)
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, Vec2(laneX + 0.14f * hs, GROUND_FLOOR_Y))
                .copy(attachedHoldId = "ground", isSmearing = false, stamina = 96f)
            recomputeKinematics()
            addCallout("Wieder am Boden — greif an die Wand", pelvis + Vec2(0f, 0.9f), CalloutStyle.POSITIVE)
            return@synchronized
        }

        // Keep climber hanging right where the rope caught them, supported by the rope with feet braced shoulder-width!
        val hangY = pelvis.y.coerceIn(0.88f, (lastBolt.y - 0.35f).coerceAtLeast(0.88f))
        pelvis = Vec2(lastBolt.x, hangY)
        hangBaseY = hangY
        isHangingFromRope = true
        ropeTension = 0.82f
        val zone = route.zoneAt(hangY)
        val overhangGap = when (zone.angle) {
            WallAngle.ROOF -> zone.overhangDepth * 1.15f + 0.45f
            WallAngle.OVERHANG -> zone.overhangDepth * 0.92f + 0.28f
            WallAngle.STEEP -> zone.overhangDepth * 0.45f + 0.10f
            else -> 0.12f
        }
        wallSwingOffset = overhangGap
        hangSwingPhase = 0f

        for (type in LimbType.entries) {
            val restOffset = if (type.isHand) {
                Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f)
            } else {
                // Shoulder-width braced legs resting naturally against the wall
                Vec2(if (type.isLeft) -0.18f else 0.18f, -0.60f)
            }
            val pos = clampToAnatomy(type, anchorFor(type) + restOffset)
            limbs[type] = initialLimb(type, pos).copy(
                attachedHoldId = if (!type.isHand && overhangGap <= 0.46f) "wall_brace" else null,
                isSmearing = !type.isHand && overhangGap <= 0.46f,
                stamina = if (type.isHand) 84f else 92f,
                loadShare = if (!type.isHand) 0.04f else 0.02f
            )
        }
        hasPlacedBraceFeet = overhangGap <= 0.46f

        recomputeKinematics()
        val msg = if (overhangGap > 0.45f) "Hängt frei — schwingt zur Wand!" else "Im Seil — greif ruhig weiter"
        addCallout(msg, pelvis + Vec2(0f, 0.72f), CalloutStyle.POSITIVE)
    }

    private fun placeWallBraceFeet(hs: Float) {
        val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
        for (foot in listOf(LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
            val s = limbs[foot] ?: continue
            if (s.isDragging) continue
            val side = if (foot.isLeft) -1f else 1f
            val footTarget = Vec2(
                (pelvis.x + side * shoulderHalf).coerceIn(0.45f, route.widthMeters - 0.45f),
                (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)
            )
            val clamped = clampToAnatomy(foot, footTarget)
            limbs[foot] = s.copy(
                position = s.position.lerp(clamped, 0.65f),
                attachedHoldId = "wall_brace",
                isSmearing = true,
                gripQuality = 0.72f,
                isShaking = false,
                shakeTimer = 0f,
                loadShare = 0.04f
            )
        }
        hasPlacedBraceFeet = true
    }

    /**
     * Enforces realistic human joint limits so limbs never cross through the torso, hyperextend,
     * or bend into unnatural pretzel poses!
     */
    private fun clampToAnatomy(type: LimbType, target: Vec2): Vec2 {
        val anchor = anchorFor(type)
        val dx = target.x - anchor.x
        val dy = target.y - anchor.y

        val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val rigidArmLen = (ARM_UPPER_LEN + ARM_LOWER_LEN) * 0.985f * hs
        val rigidLegLen = (LEG_UPPER_LEN + LEG_LOWER_LEN) * 0.985f * hs

        val clampedDx: Float
        val clampedDy: Float
        val maxReach: Float
        if (type.isHand) {
            // Natural realistic shoulder reach without folding through the chest/ribcage
            val crossReach = (0.14f + flexNorm * 0.20f) * hs
            clampedDx = (if (type.isLeft) dx.coerceIn(-rigidArmLen, crossReach) else dx.coerceIn(-crossReach, rigidArmLen))
            clampedDy = dy.coerceIn((-0.68f - flexNorm * 0.06f) * hs, rigidArmLen)
            maxReach = rigidArmLen
        } else {
            // Realistic hip abduction & knee bend (no extreme rubber splits or inhuman high-steps!)
            val spreadScale = 0.32f + flexNorm * 0.42f
            val maxHighStep = (-0.26f + flexNorm * 0.46f) * hs
            val legCross = (0.04f + flexNorm * 0.10f) * hs
            clampedDx = if (type.isLeft) {
                dx.coerceIn(-rigidLegLen * spreadScale, legCross)
            } else {
                dx.coerceIn(-legCross, rigidLegLen * spreadScale)
            }
            clampedDy = dy.coerceIn(-rigidLegLen, maxHighStep)
            maxReach = rigidLegLen
        }

        val vec = Vec2(clampedDx, clampedDy).clampedLength(maxReach)
        val minY = if (type.isHand) 0.25f else GROUND_FLOOR_Y
        return Vec2(
            (anchor.x + vec.x).coerceIn(0.45f, route.widthMeters - 0.45f),
            (anchor.y + vec.y).coerceIn(minY, route.heightMeters - 0.22f)
        )
    }

    private fun initialLimb(type: LimbType, pos: Vec2): LimbState {
        val sample = rockSurface.sampleSurface(pos.x, pos.y)
        return LimbState(
            type = type,
            position = pos,
            restOffset = Vec2(if (type.isLeft) -0.38f else 0.38f, if (type.isHand) 0.56f else -0.68f),
            attachedHoldId = "surface",
            isSmearing = false,
            stamina = 100f,
            gripQuality = sample.grip
        )
    }

    private fun findHold(id: String?): RockHold? =
        if (id == null) null else route.holds.firstOrNull { it.id == id }

    private fun shoulderPos(isLeft: Boolean): Vec2 {
        val side = if (isLeft) -1f else 1f
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val chest = chestPos()
        val rightDir = Vec2(cos(torsoAngle), sin(torsoAngle))
        return chest + rightDir * (SHOULDER_HALF_WIDTH * hs * side)
    }

    private fun hipPos(isLeft: Boolean): Vec2 {
        val side = if (isLeft) -1f else 1f
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val rightDir = Vec2(cos(torsoAngle), sin(torsoAngle))
        return pelvis + rightDir * (HIP_HALF_WIDTH * hs * side)
    }

    private fun chestPos(): Vec2 {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val up = Vec2(-sin(torsoAngle), cos(torsoAngle))
        return pelvis + up * (TORSO_LENGTH * hs)
    }

    private fun headPos(): Vec2 {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val up = Vec2(-sin(torsoAngle), cos(torsoAngle))
        return pelvis + up * ((TORSO_LENGTH + 0.25f) * hs)
    }

    private fun highestClippedBolt() = route.bolts
        .filter { !it.isAnchor && it.id in clippedBolts }
        .maxByOrNull { it.y }

    private fun findNearbyUnclippedBolt(): QuickdrawBolt? {
        val chest = chestPos()
        val locked = ropeTargetBolt
        if (holdingRopeLimb != null && locked != null && locked.id !in clippedBolts) {
            if (locked.position.distanceTo(chest) <= 1.95f) return locked
        }
        val maxArmReach = (ARM_UPPER_LEN + ARM_LOWER_LEN) * heightScale.coerceIn(0.58f, 1.14f)
        val keepWindow = holdingRopeLimb != null || limbs.values.any { it.type.isHand && it.isDragging }
        val gateLimit = maxArmReach + if (keepWindow) 0.26f else 0.12f
        val boltLimit = CLIP_INTERACT_RADIUS + if (keepWindow) 0.18f else 0f
        return route.bolts
            .filter { it.id !in clippedBolts }
            .filter {
                val gatePos = if (it.isAnchor) Vec2(it.x, it.y - 0.18f) else Vec2(it.x, it.y - 0.24f)
                gatePos.distanceTo(chest) <= gateLimit &&
                    it.position.distanceTo(chest) <= boltLimit
            }
            .minByOrNull { it.position.distanceTo(chest) }
    }

    private fun anchorFor(type: LimbType): Vec2 =
        if (type.isHand) shoulderPos(type.isLeft) else hipPos(type.isLeft)

    private fun quickdrawGateOnRight(bolt: QuickdrawBolt): Boolean =
        (bolt.id.hashCode() and 1) == 0

    /**
     * Newton's 3rd law load vector exerted BY the limb ONTO the rock surface:
     * - Hanging straight down -> pure (0, -1, -0.18), rewarding horizontal ledges (normal = +Y).
     * - Leaning far left/right relative to the hold -> force turns lateral, unlocking vertical sidepulls!
     */
    private fun computeLimbForceOnRockDir(pos: Vec2, isHand: Boolean): com.example.engine3d.Vec3 {
        val centerOfMass = pelvis * 0.65f + chestPos() * 0.35f
        val lat = (centerOfMass.x - pos.x) * 1.18f
        val vert = if (isHand) -1.0f else -1.15f
        return com.example.engine3d.Vec3(lat, vert, -0.16f).normalized()
    }

    private fun distancePointToSegment(p: Vec2, a: Vec2, b: Vec2): Float {
        val ab = b - a
        val len2 = ab.x * ab.x + ab.y * ab.y
        if (len2 < 1e-6f) return p.distanceTo(a)
        val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
        val proj = Vec2(a.x + ab.x * t, a.y + ab.y * t)
        return p.distanceTo(proj)
    }

    private fun segmentsIntersect(p1: Vec2, p2: Vec2, q1: Vec2, q2: Vec2): Boolean {
        fun orient(a: Vec2, b: Vec2, c: Vec2): Float =
            (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        val o1 = orient(p1, p2, q1)
        val o2 = orient(p1, p2, q2)
        val o3 = orient(q1, q2, p1)
        val o4 = orient(q1, q2, p2)
        return (o1 * o2 <= 0f) && (o3 * o4 <= 0f)
    }

    private fun computeSupportingStamina(excludingLimb: LimbType?): Float {
        val others = limbs.values.filter { it.type != excludingLimb }
        return if (others.isEmpty()) 100f else others.map { it.stamina }.average().toFloat()
    }

    private fun computeClipTremorFactor(excludingLimb: LimbType?): Float {
        val avg = computeSupportingStamina(excludingLimb)
        val rawTremor = ((100f - avg) / 72f).coerceIn(0f, 1f)
        // Mut & Konzentration visibly steady the climber's clipping hand!
        val calmBonus = ((skills.mut * 0.55f + skills.konzentration * 0.45f) / 100f).coerceIn(0f, 1f)
        return (rawTremor * (1.28f - calmBonus * 0.72f)).coerceIn(0f, 1f)
    }

    fun cancelRopeClip() = synchronized(lock) {
        val hl = holdingRopeLimb ?: return@synchronized
        holdingRopeLimb = null
        ropeTargetBolt = null
        clipRopeTip = null
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        dragTargetPositions.remove(hl)
        limbs[hl]?.let { cur ->
            limbs[hl] = cur.copy(isDragging = false)
        }
        addCallout("Seil losgelassen", pelvis + Vec2(0f, 0.5f), CalloutStyle.WARNING)
    }

    private fun stagedClipHandPos(handType: LimbType, bolt: QuickdrawBolt): Vec2 {
        val gateSign = if (quickdrawGateOnRight(bolt)) 1f else -1f
        // ~2 quickdraw lengths (2 * ~0.24m = 0.48m) below lower carabiner, within strict rigid arm length
        val belowExe = Vec2(bolt.x + gateSign * 0.05f, bolt.y - 0.24f - 0.48f)
        return clampToAnatomy(handType, belowExe)
    }

    /**
     * Explicit grab-rope action (used internally/tests and automatically when reaching the rope).
     */
    fun triggerGrabRope(preferredLimb: LimbType? = null) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING || !hasClippingUI || !hasRope) return@synchronized
        val targetBolt = findNearbyUnclippedBolt() ?: return@synchronized
        val limb = when {
            preferredLimb != null && preferredLimb.isHand -> preferredLimb
            dragLimb != null && dragLimb!!.isHand -> dragLimb!!
            else -> if (targetBolt.x <= pelvis.x) LimbType.LEFT_HAND else LimbType.RIGHT_HAND
        }
        if (holdingRopeLimb == limb) return@synchronized
        val current = limbs[limb] ?: return@synchronized
        val stagedPos = stagedClipHandPos(limb, targetBolt)
        holdingRopeLimb = limb
        ropeTargetBolt = targetBolt
        ropeGrabOrigin = stagedPos
        clipRopeTip = clampToAnatomy(limb, stagedPos + Vec2(0f, ROPE_LOOP_HEIGHT))
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        wrongSideBounceCooldown = 0f
        dragTargetPositions[limb] = stagedPos
        val gateSide = if (quickdrawGateOnRight(targetBolt)) "RECHTS" else "LINKS"
        limbs[limb] = current.copy(attachedHoldId = null, isSmearing = false, isDragging = true)
        addCallout("Seil gegriffen · Seilspitze $gateSide einfädeln", targetBolt.position + Vec2(0f, 0.20f), CalloutStyle.GOLD)
        pendingEvents += ClimbingEvent.HoldReleased(limb)
    }

    fun onJoystickDragStart(type: LimbType) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val wasAttached = current.isAttached
        dragLimb = type
        activeJoystickVectors[type] = Vec2()
        dragTargetPositions[type] = current.position
        lastJoystickVec = Vec2()
        if (type.isHand) {
            prevHandPos[type] = current.position
            lastHandMoveTimeMs[type] = elapsedMs
            lastHandSwipeSpeed[type] = 0f
        }
        limbs[type] = current.copy(
            isDragging = true,
            isShaking = false,
            shakeTimer = 0f,
            attachedHoldId = null,
            isSmearing = false,
            candidateHoldId = null
        )
        if (wasAttached) {
            spawnChalkBurst(current.position, 4, 0.65f)
            pendingEvents += ClimbingEvent.HoldReleased(type)
        }
    }

    fun onJoystickDrag(type: LimbType, normalizedVector: Vec2) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val clamped = normalizedVector.clampedLength(1f)
        val deltaVec = clamped - lastJoystickVec
        lastJoystickVec = clamped
        activeJoystickVectors[type] = clamped

        // Dynamic climbing move powered strongly by KRAFT relative to GEWICHT
        val flickSpeed = deltaVec.length()
        if (flickSpeed > 0.42f && elapsedMs - lastImpulseMs > 380L) {
            val attachedFeetCount = limbs.values.count { !it.type.isHand && it.isAttached }
            val strengthRatio = ((0.52f + (skills.kraft / 100f) * 1.38f) / skills.weightLoadFactor).coerceIn(0.45f, 1.95f)
            val drivePower = (if (type.isHand && attachedFeetCount > 0) 2.15f else 1.15f) * strengthRatio
            val impulse = Vec2(deltaVec.x * drivePower * 0.78f, deltaVec.y * drivePower)
            pelvisVel += impulse.clampedLength(3.2f)
            lastImpulseMs = elapsedMs
        }

        val isClippingWithThisHand = holdingRopeLimb == type && type.isHand && hasClippingUI && hasRope
        val desired: Vec2
        val anatomicalPos: Vec2
        var activeRopeApex: Vec2? = null
        if (isClippingWithThisHand && ropeTargetBolt != null) {
            // In Clip Scene: user steers ONLY the rope apex through the carabiner gate!
            // The hand itself stays cleanly below/outside the carabiner pinching the rope strand.
            val bp = ropeTargetBolt!!
            val gateSign = if (quickdrawGateOnRight(bp)) 1f else -1f
            val gateCenter = if (bp.isAnchor) Vec2(bp.x, bp.y - 0.18f) else Vec2(bp.x, bp.y - 0.24f)
            val tremor = computeClipTremorFactor(type)
            val tremorOffset = if (tremor > 0.12f) {
                val tSec = elapsedMs * 0.001f
                Vec2(
                    (sin(tSec * 20.0f) * 0.65f + cos(tSec * 33.0f) * 0.35f) * tremor * 0.032f,
                    (cos(tSec * 24.0f) * 0.60f + sin(tSec * 37.0f) * 0.40f) * tremor * 0.026f
                )
            } else Vec2()
            val rawApex = gateCenter + Vec2(clamped.x * CLIP_SPAN, clamped.y * CLIP_SPAN) + tremorOffset
            val handBelowApex = rawApex - Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT)
            desired = handBelowApex
            anatomicalPos = clampToAnatomy(type, handBelowApex)
            // Keep rope apex attached directly above the reachable hand so the loop never floats detached!
            activeRopeApex = anatomicalPos + Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT)
            clipRopeTip = activeRopeApex
        } else {
            val anchor = anchorFor(type)
            val reach = if (type.isHand) MAX_HAND_REACH else MAX_FOOT_REACH
            val handBiasY = if (type.isHand) {
                if (clamped.y < 0f) 0.06f + clamped.y * 0.14f else 0.14f
            } else {
                -0.24f
            }
            val naturalBias = Vec2(
                if (type.isLeft) -0.14f else 0.14f,
                handBiasY
            )
            desired = anchor + naturalBias + Vec2(clamped.x * reach, clamped.y * reach)
            anatomicalPos = clampToAnatomy(type, desired)
        }

        if (type.isHand) {
            val prevPos = prevHandPos[type] ?: current.position
            val prevMs = lastHandMoveTimeMs[type] ?: elapsedMs
            val dtSec = ((elapsedMs - prevMs).coerceAtLeast(16L)) * 0.001f
            val moveDist = prevPos.distanceTo(anatomicalPos)
            val speed = moveDist / dtSec
            lastHandSwipeSpeed[type] = speed
            lastHandMoveTimeMs[type] = elapsedMs
        }

        dragTargetPositions[type] = anatomicalPos
        val dirForce = computeLimbForceOnRockDir(anatomicalPos, type.isHand)
        val dirGrip = rockSurface.sampleDirectionalGrip(anatomicalPos.x, anatomicalPos.y, dirForce, type.isHand)

        limbs[type] = current.copy(
            isDragging = true,
            gripQuality = dirGrip.grip
        )

        // Check swift swipe rope-grab & precision gate clipping (rope apex enters gate, NOT hand!)
        if (type.isHand && hasClippingUI && hasRope) {
            updateRopeClipGesture(type, activeRopeApex ?: anatomicalPos, anatomicalPos)
        }
        if (type.isHand) {
            prevHandPos[type] = anatomicalPos
        }
    }

    /**
     * Tracks:
     * 1) Brisk/swift swipe of the hand joystick across the rope segment BELOW the climber automatically
     *    grabs the rope and positions the hand ~2 quickdraw lengths beneath the nearby quickdraw.
     * 2) Precision clipping: ONLY the rope apex (above the pinching fingers) curves around the open gate
     *    side (Schnapperöffnung) and slides into the carabiner — the hand stays below/outside the carabiner!
     */
    private fun updateRopeClipGesture(handType: LimbType, testPoint: Vec2, handPos: Vec2) {
        val nearby = findNearbyUnclippedBolt()
        if (nearby == null) {
            if (holdingRopeLimb == handType) {
                holdingRopeLimb = null
                ropeTargetBolt = null
                clipRopeTip = null
                hadGateApproach = false
            }
            return
        }

        // Step 1: Automatic grab requires a SWIFT swipe crossing/touching the rope segment BELOW the climber!
        if (holdingRopeLimb == null) {
            val tieIn = pelvis + Vec2(0f, 0.06f)
            val prevBolt = highestClippedBolt()
            val ropeBelowEnd = if (prevBolt != null) {
                Vec2(prevBolt.x, prevBolt.y - 0.24f)
            } else {
                Vec2(pelvis.x, GROUND_FLOOR_Y)
            }
            val prevPos = prevHandPos[handType] ?: handPos
            val swipeDist = prevPos.distanceTo(handPos)
            val swipeSpeed = lastHandSwipeSpeed[handType] ?: 0f
            val isSwiftSwipe = swipeSpeed >= MIN_ROPE_GRAB_SPEED || swipeDist >= 0.18f
            val isBelowWaist = handPos.y <= pelvis.y + 0.16f
            val crossedRope = isBelowWaist && isSwiftSwipe && (
                segmentsIntersect(prevPos, handPos, tieIn, ropeBelowEnd) ||
                    distancePointToSegment(handPos, tieIn, ropeBelowEnd) <= 0.26f
                )
            if (crossedRope) {
                val stagedPos = stagedClipHandPos(handType, nearby)
                val gateSign = if (quickdrawGateOnRight(nearby)) 1f else -1f
                holdingRopeLimb = handType
                ropeTargetBolt = nearby
                ropeGrabOrigin = stagedPos
                clipRopeTip = stagedPos + Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT)
                maxArcOffset = 0f
                hadGateApproach = false
                wrongSideWarningTimer = 0f
                wrongSideBounceCooldown = 0f
                dragTargetPositions[handType] = stagedPos
                val gateSide = if (quickdrawGateOnRight(nearby)) "RECHTS" else "LINKS"
                addCallout("Seil gegriffen · Seilspitze $gateSide einfädeln", nearby.position + Vec2(0f, 0.18f), CalloutStyle.GOLD)
                pendingEvents += ClimbingEvent.HoldReleased(handType)
                return
            }
        }

        // Step 2: While holding rope, ONLY the rope apex (testPoint) enters through the Schnapperöffnung!
        if (holdingRopeLimb == handType) {
            val targetPos = if (nearby.isAnchor) Vec2(nearby.x, nearby.y - 0.18f) else Vec2(nearby.x, nearby.y - 0.24f)
            val line = targetPos - ropeGrabOrigin
            val lineLen = line.length().coerceAtLeast(0.05f)
            val perp = Vec2(-line.y / lineLen, line.x / lineLen)
            val rel = testPoint - ropeGrabOrigin
            val arcOff = abs(rel.x * perp.x + rel.y * perp.y)
            if (arcOff > maxArcOffset) maxArcOffset = arcOff

            val gateOnRight = quickdrawGateOnRight(nearby)
            val gateSign = if (gateOnRight) 1f else -1f
            val sideOffset = (testPoint.x - targetPos.x) * gateSign
            val vertOffset = abs(testPoint.y - targetPos.y)
            val distToBolt = testPoint.distanceTo(targetPos)

            // Mark valid gate-opening approach when the rope apex lines up on the OPEN gate side
            val focusBonus = (skills.konzentration / 100f) * 0.10f
            if (sideOffset in 0.03f..(0.56f + focusBonus) && vertOffset <= (0.34f + focusBonus)) {
                hadGateApproach = true
            }

            // Accurate clip of the rope apex strictly into the carabiner gate opening (Schnapperöffnung)
            val clipDist = 0.18f + focusBonus * 0.4f
            if (distToBolt <= clipDist) {
                if (nearby.isAnchor || (hadGateApproach && sideOffset >= -0.04f)) {
                    clipBolt(nearby.id, nearby.isAnchor)
                    holdingRopeLimb = null
                    ropeTargetBolt = null
                    clipRopeTip = null
                    maxArcOffset = 0f
                    hadGateApproach = false
                    wrongSideWarningTimer = 0f
                } else if (wrongSideBounceCooldown <= 0f) {
                    wrongSideWarningTimer = 1.05f
                    wrongSideBounceCooldown = 0.50f
                    val gateName = if (gateOnRight) "rechts" else "links"
                    addCallout("Seilspitze durch Schnapper $gateName!", targetPos + Vec2(0f, 0.24f), CalloutStyle.WARNING)
                    val pushedApex = targetPos + Vec2(-gateSign * 0.34f, 0f)
                    val pushedHand = clampToAnatomy(handType, pushedApex - Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT))
                    clipRopeTip = pushedHand + Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT)
                    val cur = limbs[handType]
                    if (cur != null) {
                        dragTargetPositions[handType] = pushedHand
                        limbs[handType] = cur.copy(position = pushedHand)
                    }
                }
            }
        }
    }

    private fun evaluateEffectiveGrip(rawGrip: Float): Float {
        // Griffkraft + Konzentration yield dramatically better purchase on small crimps & slopers!
        val gSkill = (skills.griffkraft / 100f).coerceIn(0f, 1f)
        val focusSkill = (skills.konzentration / 100f).coerceIn(0f, 1f)
        val bonus = gSkill * 0.58f + focusSkill * 0.10f
        return (rawGrip + bonus * (1f - rawGrip)).coerceIn(0.10f, 1.0f)
    }

    fun onJoystickRelease(type: LimbType) = synchronized(lock) {
        if (dragLimb == type) dragLimb = null
        activeJoystickVectors.remove(type)
        val snappedTarget = dragTargetPositions.remove(type)
        val rawCurrent = limbs[type] ?: return@synchronized
        val current = if (snappedTarget != null && phase == ClimbPhase.CLIMBING) {
            rawCurrent.copy(position = clampToAnatomy(type, rawCurrent.position.lerp(snappedTarget, 0.85f)))
        } else rawCurrent
        if (holdingRopeLimb == type) {
            holdingRopeLimb = null
            ropeTargetBolt = null
            clipRopeTip = null
            maxArcOffset = 0f
            hadGateApproach = false
        }
        if (phase != ClimbPhase.CLIMBING) {
            limbs[type] = current.copy(isDragging = false)
            return@synchronized
        }

        val isIndoorColored = activeIndoorRouteId != null &&
            (environmentTheme == EnvironmentTheme.INDOOR_GYM || environmentTheme == EnvironmentTheme.INDOOR_LEAD_ARENA)

        if (isIndoorColored) {
            val activeRouteId = activeIndoorRouteId!!
            val targetRoute = com.example.data.IndoorRoutes.byId(activeRouteId)
            val nearestValid = targetRoute.holds.minByOrNull { it.position.distanceTo(current.position) }
            val distValid = nearestValid?.position?.distanceTo(current.position) ?: 99f

            // Check if hand grabbed a hold belonging to a WRONG route color!
            if (type.isHand) {
                val wrongHold = com.example.data.IndoorRoutes.allRoutes
                    .filter { it.id != activeRouteId }
                    .flatMap { it.holds }
                    .filter { it.y <= route.heightMeters }
                    .minByOrNull { it.position.distanceTo(current.position) }
                val distWrong = wrongHold?.position?.distanceTo(current.position) ?: 99f
                if (wrongHold != null && distWrong < 0.24f && distWrong + 0.04f < distValid) {
                    addCallout("Falsche Farbe! Zurück zur Exe", current.position + Vec2(0f, 0.35f), CalloutStyle.WARNING)
                    pendingEvents += ClimbingEvent.LimbSlipped(type)
                    if (hasRope && highestClippedBolt() != null) {
                        resumeFromLastBolt()
                    } else {
                        limbs[type] = current.copy(attachedHoldId = null, isSmearing = false, isDragging = false)
                        pelvisVel += Vec2(0f, -1.6f)
                    }
                    return@synchronized
                }
            }

            // Tight precision hold hit radius indoors (0.28m)
            if (nearestValid != null && distValid <= 0.28f) {
                val rawGrip = nearestValid.type.gripFor(type.isHand)
                val boostMult = if (current.shakeBoostTimer > 0f) 1.24f else 1f
                val effGrip = (evaluateEffectiveGrip(rawGrip) * boostMult).coerceIn(0.14f, 1.15f)
                limbs[type] = current.copy(
                    position = clampToAnatomy(type, nearestValid.position),
                    attachedHoldId = nearestValid.id,
                    isSmearing = false,
                    isDragging = false,
                    gripQuality = effGrip
                )
                spawnChalkBurst(nearestValid.position, 5, 0.8f)
                pendingEvents += ClimbingEvent.HoldGrabbed(type, nearestValid.type)
                return@synchronized
            } else if (!type.isHand) {
                // Feet can smear cautiously against textured indoor wall panels using climbing rubber
                val effGrip = evaluateEffectiveGrip(0.38f)
                limbs[type] = current.copy(
                    position = clampToAnatomy(type, current.position),
                    attachedHoldId = null,
                    isSmearing = true,
                    isDragging = false,
                    gripQuality = effGrip
                )
                spawnChalkBurst(current.position, 2, 0.45f)
                pendingEvents += ClimbingEvent.HoldGrabbed(type, null)
                return@synchronized
            } else {
                // Indoor hand edge rule: hands may grab ONLY route holds OR wall/volume edges with angle < 120°!
                val edgeHit = com.example.data.IndoorRoutes.findGrabbableEdgeAt(
                    current.position.x,
                    current.position.y,
                    isLeadArena = environmentTheme == EnvironmentTheme.INDOOR_LEAD_ARENA
                )
                if (edgeHit != null && edgeHit.angleDeg < 120) {
                    val boostMult = if (current.shakeBoostTimer > 0f) 1.24f else 1f
                    val effGrip = (evaluateEffectiveGrip(edgeHit.grip) * boostMult).coerceIn(0.14f, 1.15f)
                    limbs[type] = current.copy(
                        position = clampToAnatomy(type, edgeHit.edgePos),
                        attachedHoldId = "edge_${edgeHit.angleDeg}",
                        isSmearing = false,
                        isDragging = false,
                        gripQuality = effGrip
                    )
                    spawnChalkBurst(edgeHit.edgePos, 4, 0.65f)
                    addCallout("Kante ${edgeHit.angleDeg}°", edgeHit.edgePos + Vec2(0f, 0.24f), CalloutStyle.POSITIVE)
                    pendingEvents += ClimbingEvent.HoldGrabbed(type, HoldType.CRIMP)
                    return@synchronized
                }
                // Bare wall panels (>= 120°) cannot be grabbed by hands!
                limbs[type] = current.copy(attachedHoldId = null, isSmearing = false, isDragging = false)
                addCallout("Kein Halt! Griff oder Kante < 120°", current.position + Vec2(0f, 0.28f), CalloutStyle.WARNING)
                pendingEvents += ClimbingEvent.LimbSlipped(type)
                return@synchronized
            }
        }

        // Outdoor precision directional grip evaluation (Konzentration widens subtle magnet settle radius!)
        val focusNorm = (skills.konzentration / 100f).coerceIn(0f, 1f)
        val beginnerBonusRadius = if (route.difficultyLevel <= 2) 0.10f else 0f
        val settleRadius = (0.06f + focusNorm * 0.14f + beginnerBonusRadius).coerceIn(0.06f, 0.28f)
        val settledRaw = rockSurface.settleOnNearestFeature(current.position, radius = settleRadius)
        val settledPos = clampToAnatomy(type, settledRaw)
        val forceDir = computeLimbForceOnRockDir(settledPos, type.isHand)
        val dirGrip = rockSurface.sampleDirectionalGrip(settledPos.x, settledPos.y, forceDir, type.isHand)
        val sample = rockSurface.sampleSurface(settledPos.x, settledPos.y)
        val boostMult = if (current.shakeBoostTimer > 0f) 1.24f else 1f
        val effectiveGrip = (evaluateEffectiveGrip(dirGrip.grip) * boostMult).coerceIn(0f, 1.15f)

        // Spots with too little directional grip or too small surface area CANNOT be grabbed!
        // Also when swinging far out from an extreme overhang, wait until the pendulum brings you close enough!
        if (isHangingFromRope && wallSwingOffset > 0.56f && type.isHand) {
            limbs[type] = current.copy(
                position = settledPos,
                attachedHoldId = null,
                isSmearing = false,
                isDragging = false,
                gripQuality = effectiveGrip
            )
            addCallout("Schwingt zur Wand — gleich greifen!", settledPos + Vec2(0f, 0.26f), CalloutStyle.GOLD)
            return@synchronized
        }

        if (!dirGrip.canGrab) {
            limbs[type] = current.copy(
                position = settledPos,
                attachedHoldId = null,
                isSmearing = false,
                isDragging = false,
                gripQuality = effectiveGrip
            )
            spawnChalkBurst(settledPos, 2, 0.4f)
            addCallout(dirGrip.featureName, settledPos + Vec2(0f, 0.26f), CalloutStyle.WARNING)
            pendingEvents += ClimbingEvent.LimbSlipped(type)
            return@synchronized
        }

        // Ground is a solid physical body: feet released close to ground rest solidly on it!
        if (!type.isHand && current.position.y <= GROUND_FLOOR_Y + 0.18f) {
            val groundedPos = clampToAnatomy(type, Vec2(current.position.x, GROUND_FLOOR_Y))
            limbs[type] = current.copy(
                position = groundedPos,
                attachedHoldId = "ground",
                isSmearing = false,
                isDragging = false,
                gripQuality = 1f
            )
            return@synchronized
        }

        val isStrongFeature = dirGrip.grip >= 0.56f
        limbs[type] = current.copy(
            position = settledPos,
            attachedHoldId = if (isStrongFeature) "edge" else "smear",
            isSmearing = !isStrongFeature,
            isDragging = false,
            gripQuality = effectiveGrip
        )
        // Transition out of ground-start once player grabs a handhold OR steps up onto the wall (> 0.22m)
        if (isStandingOnGround && (type.isHand || settledPos.y > 0.22f)) {
            isStandingOnGround = false
        }
        // Do NOT drop rope support on the very first hand grab while hanging!
        // Only resume live fall physics once the climber firmly establishes climbing (both hands + ≥1 foot attached)!
        if (isHangingFromRope) {
            val handsOn = limbs.values.count { it.type.isHand && it.isAttached && !it.isDragging }
            val feetOn = limbs.values.count { !it.type.isHand && it.isAttached && !it.isDragging }
            if (handsOn >= 2 && feetOn >= 1) {
                isHangingFromRope = false
                hasPlacedBraceFeet = false
                wallSwingOffset = 0f
                ropeTension = 0f
                addCallout("Weiter im Vorstieg!", pelvis + Vec2(0f, 0.55f), CalloutStyle.POSITIVE)
            }
        }

        spawnChalkBurst(settledPos, if (isStrongFeature) 6 else 3, if (isStrongFeature) 0.85f else 0.55f)

        val mappedType = when {
            dirGrip.angleToPlaneDeg >= 55 && dirGrip.sizeFactor >= 0.68f -> HoldType.LEDGE
            dirGrip.grip >= 0.72f -> HoldType.JUG
            sample.slopeDegrees >= 108 -> HoldType.OVERHANG_HOLD
            dirGrip.grip >= 0.54f -> HoldType.CRIMP
            else -> HoldType.SLOPER
        }
        pendingEvents += ClimbingEvent.HoldGrabbed(type, if (isStrongFeature) mappedType else null)
    }

    fun triggerShakeOut(type: LimbType, fromWiggle: Boolean = false) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val duration = if (fromWiggle) 0.92f else 0.78f
        val instantBoost = if (fromWiggle) 14f else 18f
        val newStamina = (current.stamina + instantBoost).coerceAtMost(100f)
        val wasShaking = current.isShaking

        limbs[type] = current.copy(
            isShaking = true,
            shakeTimer = duration,
            shakeBoostTimer = SHAKE_BOOST_DURATION,
            stamina = newStamina,
            slipWarningTimer = 0f
        )

        spawnChalkBurst(current.position, 6, 1.0f)
        if (!wasShaking) {
            addCallout(if (type.isHand) "Ausgeschüttelt" else "Entlastet", current.position + Vec2(0f, 0.34f), CalloutStyle.GOLD)
            pendingEvents += ClimbingEvent.ShakeStarted(type)
        }
    }

    fun step(rawDt: Float): List<ClimbingEvent> = synchronized(lock) {
        val frameDt = rawDt.coerceIn(0.001f, 0.050f)
        pendingEvents.clear()
        physicsAccum = (physicsAccum + frameDt).coerceAtMost(0.060f)

        // Fixed 120Hz physics sub-stepping eliminates choppy limb/pelvis motion across all refresh rates
        var subSteps = 0
        while (physicsAccum >= FIXED_DT && subSteps < 6) {
            physicsAccum -= FIXED_DT
            subSteps++
            advancePhysicsTick(FIXED_DT)
        }
        // Fallback so tiny test steps (e.g. 0.005s) still advance cleanly
        if (subSteps == 0) {
            advancePhysicsTick(frameDt)
            physicsAccum = 0f
        }

        val targetCamY = when (phase) {
            ClimbPhase.FALLING, ClimbPhase.CAUGHT_ON_ROPE -> pelvis.y + 0.6f
            ClimbPhase.SUMMIT -> route.anchorBolt.y - 0.8f
            ClimbPhase.CLIMBING -> (chestPos().y + 0.32f).coerceIn(2.0f, (route.heightMeters - 0.8f).coerceAtLeast(2.2f))
        }
        cameraY += (targetCamY - cameraY) * (frameDt * 8.2f).coerceAtMost(1f)
        screenShake = (screenShake - frameDt * 2.8f).coerceAtLeast(0f)
        wrongSideWarningTimer = (wrongSideWarningTimer - frameDt).coerceAtLeast(0f)
        wrongSideBounceCooldown = (wrongSideBounceCooldown - frameDt).coerceAtLeast(0f)

        return pendingEvents.toList()
    }

    private fun advancePhysicsTick(dt: Float) {
        if (phase == ClimbPhase.CLIMBING) {
            elapsedMs += (dt * 1000f).toLong()
            stepClimbingPhysics(dt)
        } else if (phase == ClimbPhase.FALLING) {
            elapsedMs += (dt * 1000f).toLong()
            stepFallPhysics(dt)
        } else if (phase == ClimbPhase.CAUGHT_ON_ROPE) {
            stepCaughtSwing(dt)
        } else if (phase == ClimbPhase.SUMMIT && environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE) {
            val prevJump = jumpAnimProgress
            jumpAnimProgress = (jumpAnimProgress + dt * 0.42f).coerceAtMost(1f)
            if (prevJump < 0.85f && jumpAnimProgress >= 0.85f) {
                spawnChalkBurst(Vec2(pelvis.x, 0.35f), 14, 1.5f)
                addCallout("Platsch!", Vec2(pelvis.x, 1.15f), CalloutStyle.POSITIVE)
            }
        }
        stepParticlesAndCallouts(dt)
        recomputeKinematics()
    }

    private fun stepClimbingPhysics(dt: Float) {
        val chestSample = rockSurface.sampleSurface(pelvis.x, chestPos().y)
        val zone = route.zoneAt(chestPos().y)
        val angle = zone.angle

        val attachedLimbs = limbs.values.filter { it.isAttached && !it.isDragging }
        val attachedHands = attachedLimbs.filter { it.type.isHand }
        val attachedFeet = attachedLimbs.filter { !it.type.isHand }

        // Dynamic core tension: higher with both feet loaded & good stamina; drops on tired overhangs
        val avgStamina = limbs.values.map { it.stamina }.average().toFloat() / 100f
        val footFactor = when (attachedFeet.size) {
            2 -> 1.0f
            1 -> 0.72f
            else -> 0.34f
        }
        // Smoothly glide any dragged limb toward its joystick target at 120Hz (zero touch-batch stutter!)
        // Clipping is drastically softer & calmer; regular climbing is slightly gentler.
        for ((dl, target) in dragTargetPositions) {
            val ls = limbs[dl] ?: continue
            if (!ls.isDragging) continue
            val isClippingHand = holdingRopeLimb == dl
            val baseSpeed = if (isClippingHand) 8.0f else 13.5f
            val skillSpeed = if (isClippingHand) {
                (skills.konzentration / 100f) * 3.0f
            } else {
                (skills.kraft / 100f) * 7.5f + (skills.gelenkigkeit / 100f) * 5.5f
            }
            val agilitySpeed = baseSpeed + skillSpeed
            val alpha = 1f - kotlin.math.exp((-agilitySpeed * dt).toDouble()).toFloat()
            val nextPos = clampToAnatomy(dl, ls.position.lerp(target, alpha))
            limbs[dl] = ls.copy(position = nextPos)
        }

        // Ground start state: stand calmly ON the solid floor with arms hanging straight down, zero fatigue, zero fall!
        if (isStandingOnGround) {
            val hs = heightScale.coerceIn(0.58f, 1.14f)
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            val targetPelvis = Vec2(laneX, 0.94f * hs)
            pelvis = pelvis.lerp(targetPelvis, (dt * 10f).coerceAtMost(1f))
            pelvisVel = Vec2()
            torsoAngle += (-torsoAngle) * (dt * 10f).coerceAtMost(1f)
            torsoAngularVel = 0f
            coreTension += (0.92f - coreTension) * (dt * 6f).coerceAtMost(1f)
            ropeTension = 0f
            for (type in LimbType.entries) {
                val s = limbs[type] ?: continue
                if (s.isDragging) continue
                // Keep any foot the climber already stepped onto the rock wall
                if (!type.isHand && s.isAttached && s.attachedHoldId != "ground") continue
                val restPos = if (type.isHand) {
                    val sh = shoulderPos(type.isLeft)
                    Vec2(sh.x + (if (type.isLeft) -0.04f else 0.04f) * hs, (sh.y - 0.72f * hs).coerceAtLeast(0.40f))
                } else {
                    Vec2(laneX + (if (type.isLeft) -0.14f else 0.14f) * hs, GROUND_FLOOR_Y)
                }
                limbs[type] = s.copy(
                    position = s.position.lerp(clampToAnatomy(type, restPos), (dt * 9f).coerceAtMost(1f)),
                    stamina = (s.stamina + 18f * dt).coerceAtMost(100f),
                    isShaking = false,
                    shakeTimer = 0f,
                    loadShare = 0f
                )
            }
            return
        }

        // Hanging-from-rope resume state:
        // - Rope bears ~95% of body weight (minimal force & slow stamina recovery on hands/feet!)
        // - NO accidental re-fall when setting the first hand!
        // - Feet automatically brace shoulder-width apart against the wall once within swing distance.
        // - Extreme overhangs automatically pendulum-swing back to the wall.
        if (isHangingFromRope) {
            val lastBolt = highestClippedBolt()
            if (lastBolt != null) {
                val hs = heightScale.coerceIn(0.58f, 1.14f)
                val hangY = pelvis.y.coerceIn(0.88f, (lastBolt.y - 0.35f).coerceAtLeast(0.88f))
                val zoneHere = route.zoneAt(hangY)
                val baseGap = when (zoneHere.angle) {
                    WallAngle.ROOF -> zoneHere.overhangDepth * 1.15f + 0.42f
                    WallAngle.OVERHANG -> zoneHere.overhangDepth * 0.90f + 0.24f
                    WallAngle.STEEP -> zoneHere.overhangDepth * 0.40f + 0.10f
                    else -> 0.12f
                }
                hangSwingPhase += dt * (if (baseGap > 0.38f) 2.9f else 1.5f)
                val lateralSway = sin(hangSwingPhase * 0.72f) * (if (baseGap > 0.38f) 0.16f else 0.03f)
                val targetX = if (attachedHands.isNotEmpty()) {
                    (attachedHands.map { it.position.x }.average().toFloat() * 0.45f + lastBolt.x * 0.55f)
                } else {
                    lastBolt.x + lateralSway
                }
                val targetPelvis = Vec2(targetX, hangY)
                pelvisVel += ((targetPelvis - pelvis) * 7.5f - pelvisVel * 4.2f) * dt
                pelvis += pelvisVel * dt
                wallSwingOffset = if (attachedHands.isNotEmpty()) {
                    wallSwingOffset * (1f - (dt * 6f).coerceAtMost(1f)) + 0.06f * (dt * 6f).coerceAtMost(1f)
                } else if (baseGap > 0.36f) {
                    val swingNorm = (0.5f + 0.5f * cos(hangSwingPhase)).coerceIn(0f, 1f)
                    (0.08f + swingNorm * (baseGap - 0.08f)).coerceAtLeast(0.06f)
                } else {
                    baseGap * (0.78f + 0.22f * cos(hangSwingPhase))
                }
                ropeTension = if (attachedHands.isNotEmpty()) 0.70f else 0.85f
                torsoAngle += ((-pelvisVel.x * 0.10f).coerceIn(-0.18f, 0.18f) - torsoAngle) * (dt * 7f).coerceAtMost(1f)
                coreTension += (0.70f - coreTension) * (dt * 5f).coerceAtMost(1f)

                if (!hasPlacedBraceFeet && wallSwingOffset <= 0.46f) {
                    placeWallBraceFeet(hs)
                }
                val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
                for (type in LimbType.entries) {
                    val s = limbs[type] ?: continue
                    if (s.isDragging) continue
                    // Preserve any rock hold the climber already placed while safely hanging!
                    if (s.isAttached && s.attachedHoldId != "wall_brace") {
                        limbs[type] = s.copy(
                            stamina = (s.stamina + 4.5f * dt).coerceAtMost(100f),
                            loadShare = 0.05f,
                            isShaking = false,
                            shakeTimer = 0f
                        )
                        continue
                    }
                    val restTarget = if (type.isHand) {
                        clampToAnatomy(type, anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f))
                    } else {
                        val side = if (type.isLeft) -1f else 1f
                        clampToAnatomy(type, Vec2(pelvis.x + side * shoulderHalf, (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)))
                    }
                    limbs[type] = s.copy(
                        position = s.position.lerp(restTarget, (dt * 6f).coerceAtMost(1f)),
                        attachedHoldId = if (!type.isHand && wallSwingOffset <= 0.46f) "wall_brace" else s.attachedHoldId,
                        isSmearing = !type.isHand && wallSwingOffset <= 0.46f,
                        stamina = (s.stamina + 5.5f * dt).coerceAtMost(96f),
                        loadShare = if (!type.isHand) 0.04f else 0.02f,
                        isShaking = false,
                        shakeTimer = 0f
                    )
                }
                return
            } else {
                isHangingFromRope = false
            }
        }

        val balanceNorm = (skills.balance / 100f).coerceIn(0f, 1f)
        val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
        val targetTension = (footFactor * (0.56f + avgStamina * 0.34f + balanceNorm * 0.20f + flexNorm * 0.10f) / angle.gravityOutwardFactor.coerceAtLeast(0.85f))
            .coerceIn(0.45f, 1.0f)
        coreTension += (targetTension - coreTension) * (dt * 6.0f).coerceAtMost(1f)

        val shouldFall = attachedLimbs.size < 2 ||
            (attachedHands.isEmpty() && angle.ordinal >= WallAngle.VERTICAL.ordinal && dragLimb == null)

        if (shouldFall) {
            startFall()
            return
        }

        var desiredPelvis = computeEquilibriumPelvis(attachedHands, attachedFeet, angle)
        dragLimb?.let { dl ->
            val jv = activeJoystickVectors[dl] ?: Vec2()
            val leanScale = 0.14f + flexNorm * 0.08f
            desiredPelvis += Vec2(jv.x * leanScale, jv.y * leanScale)
        }

        // Kraft strongly drives hip-lifting responsiveness & pull speed!
        val strengthToWeight = ((0.56f + (skills.kraft / 100f) * 1.34f) / skills.weightLoadFactor).coerceIn(0.46f, 1.86f)
        val stiffness = (if (attachedLimbs.size >= 3) 28f else 20f) * (0.72f + coreTension * 0.38f) * strengthToWeight
        val damping = if (attachedLimbs.size >= 3) 8.2f else 6.2f
        val accel = (desiredPelvis - pelvis) * stiffness - pelvisVel * damping
        pelvisVel += accel * dt
        pelvis += pelvisVel * dt

        pelvis = Vec2(
            pelvis.x.coerceIn(0.8f, route.widthMeters - 0.8f),
            pelvis.y.coerceIn(0.85f, route.heightMeters - 0.7f)
        )

        enforceRigidBoneConstraints()

        val currentHeight = chestPos().y
        if (currentHeight > maxHeightReached) maxHeightReached = currentHeight

        val targetTilt = computeTorsoTilt(attachedHands, attachedFeet)
        val balanceWobbleScale = (1.35f - balanceNorm * 0.90f).coerceIn(0.35f, 1.35f)
        val wobble = if (attachedLimbs.size < 4) sin(elapsedMs * 0.0085f) * 0.032f * balanceWobbleScale else 0f
        val tiltAccel = (targetTilt + wobble - torsoAngle) * (28f * (0.72f + coreTension * 0.38f)) - torsoAngularVel * 8.5f
        torsoAngularVel += tiltAccel * dt
        torsoAngle = (torsoAngle + torsoAngularVel * dt).coerceIn(-0.22f, 0.22f)

        enforceRigidBoneConstraints()

        updateLoadAndFatigue(dt, angle, chestSample.slopeDegrees, attachedHands, attachedFeet)

        // Top-Rope requires holding the top hold for 1.0 full second;
        // Level 2 Cove requires reaching the RIGHT-HAND top rock plateau before cheering & jumping;
        // other non-clipping modes complete on arrival.
        if (!hasClippingUI) {
            val topTargetX = route.anchorBolt.x
            val topTargetY = route.anchorBolt.y
            val handAtTop = limbs.values.any { it.type.isHand && it.isAttached && it.position.y >= topTargetY - 0.65f }
            if (isTopRope) {
                if (handAtTop) {
                    topHoldTimer = (topHoldTimer + dt).coerceAtMost(1.0f)
                    if (topHoldTimer >= 1.0f) {
                        clipBolt(route.anchorBolt.id, isAnchor = true)
                    }
                } else {
                    topHoldTimer = (topHoldTimer - dt * 1.4f).coerceAtLeast(0f)
                }
            } else if (environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE) {
                val handOnPlateau = limbs.values.any {
                    it.type.isHand && it.isAttached &&
                        it.position.x >= topTargetX - 1.25f &&
                        it.position.y >= topTargetY - 0.55f
                }
                val climbedOntoPlateau =
                    (pelvis.x >= topTargetX - 1.35f && pelvis.y >= topTargetY - 0.85f) ||
                        (handOnPlateau && pelvis.x >= topTargetX - 1.45f)
                if (climbedOntoPlateau) {
                    clipBolt(route.anchorBolt.id, isAnchor = true)
                }
            } else if (currentHeight >= topTargetY - 0.45f || (handAtTop && pelvis.y >= topTargetY - 1.1f)) {
                clipBolt(route.anchorBolt.id, isAnchor = true)
            }
        }
    }

    /**
     * Position-Based Dynamics rigid bone solver:
     * Pulls pelvis strictly inside the reachable sphere of every attached hand and foot so
     * NO bone can ever stretch like rubber during climbing, dyno flicks, or high-steps.
     */
    private fun enforceRigidBoneConstraints() {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val maxArm = (ARM_UPPER_LEN + ARM_LOWER_LEN) * 0.985f * hs
        val maxLeg = (LEG_UPPER_LEN + LEG_LOWER_LEN) * 0.985f * hs

        repeat(5) {
            for (type in LimbType.entries) {
                val ls = limbs[type] ?: continue
                if (!ls.isAttached || ls.isDragging) continue
                val anchor = anchorFor(type)
                val maxLen = if (type.isHand) maxArm else maxLeg
                val diff = ls.position - anchor
                val dist = diff.length()
                if (dist > maxLen && dist > 1e-4f) {
                    val pull = diff * ((dist - maxLen) / dist)
                    pelvis += pull * (if (type.isHand) 0.58f else 0.42f)
                }
            }
            val minPelvisY = if (isStandingOnGround) 0.70f * hs else 0.75f
            pelvis = Vec2(
                pelvis.x.coerceIn(0.6f, route.widthMeters - 0.6f),
                pelvis.y.coerceIn(minPelvisY, route.heightMeters - 0.65f)
            )
        }

        // Final hard guarantee: if opposing holds still exceed rigid anatomical span,
        // clamp the limb endpoint strictly onto the rigid bone sphere (zero rubber stretch!).
        for (type in LimbType.entries) {
            val ls = limbs[type] ?: continue
            val anchor = anchorFor(type)
            val maxLen = if (type.isHand) maxArm else maxLeg
            val diff = ls.position - anchor
            val dist = diff.length()
            if (dist > maxLen && dist > 1e-4f) {
                val rigidPos = anchor + diff * (maxLen / dist)
                limbs[type] = ls.copy(position = rigidPos)
            }
        }
    }

    private fun computeEquilibriumPelvis(
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>,
        angle: WallAngle
    ): Vec2 {
        val avgHandX = if (attachedHands.isNotEmpty()) attachedHands.map { it.position.x }.average().toFloat() else null
        val avgHandY = if (attachedHands.isNotEmpty()) attachedHands.map { it.position.y }.average().toFloat() else null
        val avgFootX = if (attachedFeet.isNotEmpty()) attachedFeet.map { it.position.x }.average().toFloat() else null
        val avgFootY = if (attachedFeet.isNotEmpty()) attachedFeet.map { it.position.y }.average().toFloat() else null

        val targetX = when {
            avgHandX != null && avgFootX != null -> avgHandX * 0.55f + avgFootX * 0.45f
            avgHandX != null -> avgHandX
            avgFootX != null -> avgFootX
            else -> pelvis.x
        }

        val sag = (when (angle) {
            WallAngle.SLAB -> 0.02f
            WallAngle.VERTICAL -> 0.05f
            WallAngle.STEEP -> 0.08f
            WallAngle.OVERHANG -> 0.11f
            WallAngle.ROOF -> 0.14f
        }) * (1.16f - coreTension * 0.40f)

        val targetY = when {
            avgHandY != null && avgFootY != null -> {
                val mid = (avgFootY + 0.72f) * 0.58f + (avgHandY - 0.72f) * 0.42f
                val minY = avgFootY + 0.34f
                val maxY = avgHandY - 0.40f
                if (minY <= maxY) {
                    (mid - sag).coerceIn(minY, maxY)
                } else {
                    ((minY + maxY) * 0.5f - sag * 0.5f).coerceAtLeast(0.85f)
                }
            }
            avgHandY != null -> avgHandY - 0.86f - sag
            avgFootY != null -> avgFootY + 0.68f
            else -> pelvis.y
        }

        return Vec2(targetX, targetY)
    }

    private fun computeTorsoTilt(
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>
    ): Float {
        var tilt = 0f
        if (attachedHands.size == 1) {
            val h = attachedHands.first()
            tilt += ((h.position.x - pelvis.x) * 0.22f).coerceIn(-0.14f, 0.14f)
        }
        dragLimb?.let { dl ->
            val jv = activeJoystickVectors[dl] ?: Vec2()
            tilt += jv.x * 0.09f
        }
        if (attachedFeet.size == 1) {
            val f = attachedFeet.first()
            tilt += ((pelvis.x - f.position.x) * 0.10f).coerceIn(-0.10f, 0.10f)
        }
        return tilt.coerceIn(-0.20f, 0.20f)
    }

    private fun updateLoadAndFatigue(
        dt: Float,
        angle: WallAngle,
        localSlopeDeg: Int,
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>
    ) {
        val totalHandShare = when {
            attachedHands.isEmpty() -> 0f
            attachedFeet.isEmpty() -> 1f
            else -> angle.handLoadBias.coerceIn(0.28f, 0.90f)
        }
        val totalFootShare = if (attachedFeet.isEmpty()) 0f else (1f - totalHandShare)

        val handLoadEach = if (attachedHands.isNotEmpty()) totalHandShare / attachedHands.size else 0f
        val footLoadEach = if (attachedFeet.isNotEmpty()) totalFootShare / attachedFeet.size else 0f
        val slopePenalty = ((localSlopeDeg - 82f) / 38f).coerceIn(0.75f, 2.0f)

        for (type in LimbType.entries) {
            val state = limbs[type] ?: continue
            var newStamina = state.stamina
            var newShakeTimer = (state.shakeTimer - dt).coerceAtLeast(0f)
            var newBoostTimer = (state.shakeBoostTimer - dt).coerceAtLeast(0f)
            var newSlipWarn = (state.slipWarningTimer - dt).coerceAtLeast(0f)
            var newIsShaking = state.isShaking && newShakeTimer > 0f
            var newShakePhase = if (newIsShaking) state.shakePhase + dt * 36f else 0f
            var newAttachedId = state.attachedHoldId
            var newSmearing = state.isSmearing
            var load = 0f
            var gripQuality = state.gripQuality

            if (newIsShaking) {
                val endRecBoost = 0.76f + (skills.ausdauer / 100f) * 0.85f
                newStamina = (newStamina + (if (type.isHand) 32f else 28f) * endRecBoost * dt).coerceAtMost(100f)
                if (random.nextFloat() < 0.14f) spawnChalkBurst(state.position, 1, 0.45f)
            } else if (state.isDragging || !state.isAttached) {
                val endRecBoost = 0.82f + (skills.ausdauer / 100f) * 0.65f
                newStamina = (newStamina + (if (state.isDragging) 10.5f else 13f) * endRecBoost * dt).coerceAtMost(100f)
            } else {
                val liveDirForce = computeLimbForceOnRockDir(state.position, type.isHand)
                val liveDirGrip = rockSurface.sampleDirectionalGrip(state.position.x, state.position.y, liveDirForce, type.isHand)
                gripQuality = liveDirGrip.grip
                val boostFactor = if (newBoostTimer > 0f) 0.52f else 1.0f
                load = if (type.isHand) handLoadEach else footLoadEach
                val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
                val highFootBonus = if (!type.isHand && state.position.y > pelvis.y - 0.55f) (0.86f - flexNorm * 0.28f) else 1.0f

                val isRestingLedge = gripQuality >= 0.72f &&
                    angle.ordinal <= WallAngle.VERTICAL.ordinal &&
                    load < 0.42f

                if (isRestingLedge) {
                    val restBonus = 0.80f + (skills.ausdauer / 100f) * 0.90f
                    newStamina = (newStamina + 5.6f * restBonus * dt).coerceAtMost(100f)
                } else {
                    // Strongly differentiated skill multipliers for Ausdauer, Balance, Mut, Kraft & Griffkraft!
                    val enduranceFactor = (1.44f - (skills.ausdauer / 100f) * 1.02f).coerceIn(0.42f, 1.44f)
                    val balancePenalty = if (attachedHands.size + attachedFeet.size < 4) {
                        (1.48f - (skills.balance / 100f) * 0.58f).coerceIn(0.90f, 1.48f)
                    } else 1.0f
                    val lastBoltY = highestClippedBolt()?.y ?: 0.5f
                    val runoutM = (pelvis.y - lastBoltY).coerceAtLeast(0f)
                    val exposurePenalty = if (hasRope && runoutM > 1.6f) (runoutM - 1.6f) * 0.14f else 0f
                    val courageMult = if (angle.ordinal >= WallAngle.STEEP.ordinal || exposurePenalty > 0f) {
                        ((1.34f + exposurePenalty) - (skills.mut / 100f) * 0.68f).coerceIn(0.68f, 1.55f)
                    } else 1.0f
                    val evalGrip = evaluateEffectiveGrip(gripQuality)
                    val baseDrain = ((1.15f - evalGrip) * 16.5f).coerceIn(1.8f, 18.0f)
                    val strengthRelief = (1.26f - (skills.kraft / 100f) * 0.52f).coerceIn(0.74f, 1.26f)
                    val effectiveLoad = (load * 2.15f * skills.weightLoadFactor * strengthRelief).coerceIn(0.24f, 3.0f)
                    val drain = baseDrain * effectiveLoad * angle.fatigueMultiplier *
                        slopePenalty * 0.38f * boostFactor * highFootBonus *
                        enduranceFactor * balancePenalty * courageMult
                    newStamina = (newStamina - drain * dt).coerceAtLeast(0f)
                }

                // Exhaustion triggers automatic shake-out (detaching that limb's load so remaining limbs must compensate!)
                if (newStamina <= 0.1f) {
                    newAttachedId = null
                    newSmearing = false
                    newIsShaking = true
                    newShakeTimer = 1.05f
                    newShakePhase = 0f
                    newSlipWarn = 1.0f
                    newStamina = 10f
                    screenShake = 0.5f
                    spawnChalkBurst(state.position, 6, 1.1f)
                    addCallout(
                        if (type.isHand) "Erschöpft — Auto-Schütteln!" else "Bein zittert — Entlastet!",
                        state.position + Vec2(0f, 0.34f),
                        CalloutStyle.WARNING
                    )
                    pendingEvents += ClimbingEvent.LimbSlipped(type)
                    pelvisVel += Vec2((random.nextFloat() - 0.5f) * 0.9f, -1.5f)
                }
            }

            var newPos = state.position
            if (!state.isDragging && newAttachedId == null && !newSmearing) {
                val dangleTarget = clampToAnatomy(
                    type,
                    anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, if (type.isHand) -0.42f else -0.78f)
                )
                newPos = state.position.lerp(dangleTarget, (dt * 6.5f).coerceAtMost(1f))
            }

            limbs[type] = state.copy(
                position = newPos,
                attachedHoldId = newAttachedId,
                isSmearing = newSmearing,
                stamina = newStamina,
                isShaking = newIsShaking,
                shakeTimer = newShakeTimer,
                shakePhase = newShakePhase,
                shakeBoostTimer = newBoostTimer,
                slipWarningTimer = newSlipWarn,
                loadShare = load,
                gripQuality = gripQuality
            )
        }
    }

    private fun startFall() {
        phase = ClimbPhase.FALLING
        falls++
        fallCatchTimer = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        isStandingOnGround = false
        isHangingFromRope = false
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        val bolt = highestClippedBolt()
        if (bolt != null) {
            // Realistic lead fall distance: ~2x fall distance above bolt plus elastic dynamic rope stretch!
            val aboveBolt = (pelvis.y - bolt.y).coerceAtLeast(0f)
            val dropBelowBolt = (aboveBolt * 1.15f + 0.95f).coerceIn(1.05f, 3.85f)
            ropeLength = dropBelowBolt
        } else {
            ropeLength = 99f // No clipped bolt yet — fall to the ground/crash pad
        }
        val zone = route.zoneAt(pelvis.y)
        wallSwingOffset = if (zone.angle.ordinal >= WallAngle.OVERHANG.ordinal) zone.overhangDepth * 0.65f + 0.16f else 0.10f
        screenShake = 0.85f
        addCallout("Sturz", pelvis + Vec2(0f, 0.7f), CalloutStyle.WARNING)
        pendingEvents += ClimbingEvent.FallStarted

        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            limbs[type] = s.copy(attachedHoldId = null, isSmearing = false, isDragging = false, isShaking = false)
        }
    }

    private fun stepFallPhysics(dt: Float) {
        val clippedBolt = highestClippedBolt()
        val anchorPos = clippedBolt?.position ?: Vec2(pelvis.x, 0.2f)
        pelvisVel += Vec2(0f, -GRAVITY) * dt
        pelvis += pelvisVel * dt

        val groundY = 0.85f
        val distToAnchor = pelvis.distanceTo(anchorPos)
        if (hasRope && clippedBolt != null && pelvis.y < anchorPos.y && distToAnchor >= ropeLength) {
            val dir = (pelvis - anchorPos).normalized()
            val stretch = distToAnchor - ropeLength
            val springForce = stretch * 28f
            ropeTension = (stretch * 1.6f).coerceIn(0f, 1f)
            pelvisVel -= dir * (springForce * dt)
            pelvisVel *= 0.95f
            torsoAngularVel += (-pelvisVel.x * 0.48f - torsoAngle * 6.5f) * dt
            torsoAngle = (torsoAngle + torsoAngularVel * dt).coerceIn(-0.28f, 0.28f)
            if (fallCatchTimer == 0f) {
                screenShake = 0.9f
                pendingEvents += ClimbingEvent.RopeCaught
            }
            fallCatchTimer += dt
            if (fallCatchTimer > 0.88f) {
                phase = ClimbPhase.CAUGHT_ON_ROPE
                placeWallBraceFeet(heightScale.coerceIn(0.58f, 1.14f))
            }
        } else if (pelvis.y <= groundY) {
            pelvis = Vec2(pelvis.x, groundY)
            pelvisVel = Vec2(pelvisVel.x * 0.45f, 0f)
            ropeTension = 0f
            if (environmentTheme == EnvironmentTheme.MEDITERRANEAN_COVE) {
                fellInWater = true
                spawnChalkBurst(Vec2(pelvis.x, 0.35f), 12, 1.4f)
                addCallout("Platsch! Ins Meer!", Vec2(pelvis.x, 1.25f), CalloutStyle.POSITIVE)
            }
            phase = ClimbPhase.CAUGHT_ON_ROPE
            pendingEvents += ClimbingEvent.RopeCaught
        }

        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val trailTarget = clampToAnatomy(
                type,
                anchorFor(type) + Vec2(if (type.isLeft) -0.28f else 0.28f, if (type.isHand) 0.28f else -0.60f)
            )
            limbs[type] = s.copy(position = s.position.lerp(trailTarget, (dt * 7f).coerceAtMost(1f)))
        }
    }

    private fun stepCaughtSwing(dt: Float) {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val clippedBolt = highestClippedBolt()
        if (clippedBolt != null) {
            val anchorPos = clippedBolt.position
            // Settle realistically DEEP below the last clipped quickdraw!
            val restPos = Vec2(anchorPos.x, (anchorPos.y - ropeLength * 0.92f).coerceAtLeast(0.88f))
            val accel = (restPos - pelvis) * 6.5f - pelvisVel * 4.0f
            pelvisVel += accel * dt
            pelvis += pelvisVel * dt
            ropeTension = 0.82f
        }
        torsoAngle += (-torsoAngle) * (dt * 5.5f)
        val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val hangTarget = if (type.isHand) {
                clampToAnatomy(type, anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f))
            } else {
                // Automatically set feet shoulder-width apart on the wall after a fall!
                val side = if (type.isLeft) -1f else 1f
                clampToAnatomy(type, Vec2(pelvis.x + side * shoulderHalf, (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)))
            }
            limbs[type] = s.copy(
                position = s.position.lerp(hangTarget, (dt * 6f).coerceAtMost(1f)),
                attachedHoldId = if (!type.isHand && clippedBolt != null) "wall_brace" else null,
                isSmearing = !type.isHand && clippedBolt != null,
                loadShare = if (!type.isHand) 0.04f else 0f
            )
        }
    }

    private fun clipBolt(boltId: String, isAnchor: Boolean) {
        if (!clippedBolts.add(boltId)) return
        val bolt = route.bolts.firstOrNull { it.id == boltId } ?: return
        SoundEffects.playCarabinerClick()
        spawnSparkBurst(bolt.position, if (isAnchor) 12 else 8)
        pendingEvents += ClimbingEvent.BoltClipped(boltId, isAnchor)
        if (isAnchor) {
            phase = ClimbPhase.SUMMIT
            addCallout("TOP!", bolt.position + Vec2(0f, 0.45f), CalloutStyle.GOLD)
            pendingEvents += ClimbingEvent.SummitReached
        } else {
            addCallout("Klick! Exe geklippt", bolt.position + Vec2(0f, 0.35f), CalloutStyle.POSITIVE)
        }
    }

    private fun recomputeKinematics() {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val anchor = anchorFor(type)
            val lenA = (if (type.isHand) ARM_UPPER_LEN else LEG_UPPER_LEN) * hs
            val lenB = (if (type.isHand) ARM_LOWER_LEN else LEG_LOWER_LEN) * hs
            val maxLen = (lenA + lenB) * 0.99f

            val baseClampedPos = anchor + (s.position - anchor).clampedLength(maxLen)
            val shakeOffset = if (s.isShaking) {
                Vec2(sin(s.shakePhase) * 0.06f, cos(s.shakePhase * 1.3f) * 0.03f)
            } else Vec2()
            val visualTarget = anchor + (baseClampedPos + shakeOffset - anchor).clampedLength(maxLen)
            val joint = if (type.isHand) {
                val sideOut = if (isStandingOnGround) 0.16f else 0.44f
                val pole = Vec2(if (type.isLeft) -sideOut else sideOut, -0.36f)
                solveTwoBoneIKWithPole(anchor, visualTarget, lenA, lenB, pole)
            } else {
                val isHighStep = visualTarget.y > pelvis.y - 0.48f * hs
                val kneeOut = when {
                    isStandingOnGround -> 0.08f
                    isHighStep -> 0.46f
                    else -> 0.22f
                }
                val pole = Vec2(if (type.isLeft) -kneeOut else kneeOut, if (isHighStep) 0.34f else 0.14f)
                solveTwoBoneIKWithPole(anchor, visualTarget, lenA, lenB, pole)
            }
            limbs[type] = s.copy(position = baseClampedPos, anchorPoint = anchor, jointPoint = joint)
        }
    }

    private fun spawnChalkBurst(origin: Vec2, count: Int, scale: Float) {
        repeat(count) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = (0.35f + random.nextFloat() * 1.0f) * scale
            particles += Particle(
                position = origin,
                velocity = Vec2(cos(angle) * speed, sin(angle) * speed * 0.7f - 0.2f),
                life = 0.45f + random.nextFloat() * 0.30f,
                maxLife = 0.75f,
                radius = (0.042f + random.nextFloat() * 0.055f) * scale,
                kind = ParticleKind.CHALK
            )
        }
    }

    private fun spawnSparkBurst(origin: Vec2, count: Int) {
        repeat(count) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = 0.8f + random.nextFloat() * 1.9f
            particles += Particle(
                position = origin,
                velocity = Vec2(cos(angle) * speed, sin(angle) * speed),
                life = 0.40f + random.nextFloat() * 0.28f,
                maxLife = 0.68f,
                radius = 0.036f + random.nextFloat() * 0.035f,
                kind = ParticleKind.SPARK
            )
        }
    }

    private fun addCallout(text: String, pos: Vec2, style: CalloutStyle) {
        callouts += FloatingCallout(nextCalloutId++, text, pos, life = 1.25f, maxLife = 1.25f, style = style)
        if (callouts.size > 4) callouts.removeAt(0)
    }

    private fun stepParticlesAndCallouts(dt: Float) {
        var pi = 0
        while (pi < particles.size) {
            val p = particles[pi]
            val nextLife = p.life - dt
            if (nextLife <= 0f) {
                particles.removeAt(pi)
            } else {
                val grav = when (p.kind) {
                    ParticleKind.CHALK -> -0.55f
                    ParticleKind.PEBBLE -> -6.8f
                    ParticleKind.SPARK -> -1.4f
                }
                val newVel = Vec2(p.velocity.x * 0.96f, p.velocity.y + grav * dt)
                particles[pi] = p.copy(position = p.position + newVel * dt, velocity = newVel, life = nextLife)
                pi++
            }
        }
        if (particles.size > 28) {
            particles.subList(0, particles.size - 28).clear()
        }

        var ci = 0
        while (ci < callouts.size) {
            val c = callouts[ci]
            val nextLife = c.life - dt
            if (nextLife <= 0f) {
                callouts.removeAt(ci)
            } else {
                callouts[ci] = c.copy(position = c.position + Vec2(0f, 0.35f * dt), life = nextLife)
                ci++
            }
        }
    }

    fun snapshot(): PhysicsSnapshot = synchronized(lock) {
        val sample = rockSurface.sampleSurface(pelvis.x, chestPos().y)
        val isIndoorColored = activeIndoorRouteId != null &&
            (environmentTheme == EnvironmentTheme.INDOOR_GYM || environmentTheme == EnvironmentTheme.INDOOR_LEAD_ARENA)
        val dragEdgeHit = dragLimb?.let { dl ->
            if (isIndoorColored && dl.isHand) {
                limbs[dl]?.position?.let {
                    com.example.data.IndoorRoutes.findGrabbableEdgeAt(
                        it.x, it.y, environmentTheme == EnvironmentTheme.INDOOR_LEAD_ARENA
                    )
                }
            } else null
        }
        val dragDirGrip = dragLimb?.let { dl ->
            limbs[dl]?.position?.let {
                rockSurface.sampleDirectionalGrip(it.x, it.y, computeLimbForceOnRockDir(it, dl.isHand), dl.isHand)
            }
        }
        val nearby = if (phase == ClimbPhase.CLIMBING) findNearbyUnclippedBolt() else null
        val gateOnRight = nearby?.let { quickdrawGateOnRight(it) } ?: true
        val activeClipTremor = if (holdingRopeLimb != null) computeClipTremorFactor(holdingRopeLimb) else 0f
        val supportPct = computeSupportingStamina(holdingRopeLimb).roundToInt().coerceIn(0, 100)
        val clipState = RopeClipState(
            nearbyBoltId = nearby?.id,
            nearbyBoltPos = nearby?.position,
            isAnchor = nearby?.isAnchor == true,
            holdingRopeLimb = holdingRopeLimb,
            arcProgress = if (holdingRopeLimb != null && nearby != null) {
                val h = limbs[holdingRopeLimb!!]?.position ?: pelvis
                val d = h.distanceTo(nearby.position)
                (1f - (d / 1.8f)).coerceIn(0f, 1f)
            } else 0f,
            hasCurvedArc = maxArcOffset >= 0.08f,
            quickdrawGateOnRight = gateOnRight,
            clipTremorFactor = activeClipTremor,
            supportingStaminaPct = supportPct,
            wrongSideWarningTimer = wrongSideWarningTimer,
            clipRopeTip = if (holdingRopeLimb != null) clipRopeTip else null
        )

        val readoutName = when {
            dragEdgeHit != null -> dragEdgeHit.label
            isIndoorColored && dragLimb?.isHand == true -> {
                val r = com.example.data.IndoorRoutes.byId(activeIndoorRouteId!!)
                val hp = limbs[dragLimb!!]?.position
                val nearHold = hp?.let { p -> r.holds.minByOrNull { it.position.distanceTo(p) }?.takeIf { it.position.distanceTo(p) <= 0.28f } }
                nearHold?.type?.displayName ?: "Glatte Wand (≥120°)"
            }
            else -> dragDirGrip?.featureName
        }
        val readoutGripPct = when {
            dragEdgeHit != null -> (evaluateEffectiveGrip(dragEdgeHit.grip) * 100f).roundToInt()
            isIndoorColored && dragLimb?.isHand == true -> {
                val r = com.example.data.IndoorRoutes.byId(activeIndoorRouteId!!)
                val hp = limbs[dragLimb!!]?.position
                val nearHold = hp?.let { p -> r.holds.minByOrNull { it.position.distanceTo(p) }?.takeIf { it.position.distanceTo(p) <= 0.28f } }
                nearHold?.let { (evaluateEffectiveGrip(it.type.gripFor(true)) * 100f).roundToInt() } ?: 0
            }
            else -> dragDirGrip?.let { (it.grip * 100f).roundToInt() }
        }

        return@synchronized PhysicsSnapshot(
            route = route,
            phase = phase,
            pelvis = pelvis,
            pelvisVelocity = pelvisVel,
            chest = chestPos(),
            head = headPos(),
            torsoAngleRad = torsoAngle,
            limbs = limbs.toMap(),
            clippedBoltIds = clippedBolts.toSet(),
            ropeLength = ropeLength,
            ropeTension = ropeTension,
            coreTension = coreTension,
            elapsedMs = elapsedMs,
            falls = falls,
            maxHeightReached = maxHeightReached,
            currentZone = route.zoneAt(chestPos().y).angle,
            cameraY = cameraY,
            particles = particles.toList(),
            callouts = callouts.toList(),
            screenShake = screenShake,
            activeDragLimb = dragLimb,
            surfaceSlopeDegrees = sample.slopeDegrees,
            activeDragFeatureName = readoutName,
            activeDragGripPct = readoutGripPct,
            ropeClip = clipState,
            environmentTheme = environmentTheme,
            hasRope = hasRope,
            hasClippingUI = hasClippingUI,
            showClipTutorialOverlay = showClipTutorialOverlay && clippedBolts.count { !it.endsWith("_top") } < 2,
            fellInWater = fellInWater,
            jumpAnimationProgress = jumpAnimProgress,
            isTopRope = isTopRope,
            topHoldProgress = (topHoldTimer / 1.0f).coerceIn(0f, 1f),
            activeIndoorRouteId = activeIndoorRouteId,
            isStandingOnGround = isStandingOnGround,
            isHangingFromRope = isHangingFromRope,
            wallSwingOffset = wallSwingOffset
        )
    }
}
