package com.example.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Float = 0f, val y: Float = 0f) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)
    operator fun div(scalar: Float) = if (scalar != 0f) Vec2(x / scalar, y / scalar) else Vec2()

    fun length(): Float = hypot(x, y)
    fun lengthSq(): Float = x * x + y * y
    fun distanceTo(other: Vec2): Float = hypot(x - other.x, y - other.y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-5f) Vec2(x / len, y / len) else Vec2(0f, 0f)
    }

    fun clampedLength(maxLen: Float): Vec2 {
        val len = length()
        return if (len > maxLen && len > 1e-5f) this * (maxLen / len) else this
    }

    fun lerp(target: Vec2, t: Float): Vec2 = Vec2(
        x + (target.x - x) * t,
        y + (target.y - y) * t
    )

    companion object {
        fun fromAngle(angleRad: Float, length: Float = 1f): Vec2 =
            Vec2(cos(angleRad) * length, sin(angleRad) * length)

        fun angleBetween(from: Vec2, to: Vec2): Float =
            atan2(to.y - from.y, to.x - from.x)
    }
}

enum class LimbType(
    val shortLabel: String,
    val displayName: String,
    val isHand: Boolean,
    val isLeft: Boolean
) {
    LEFT_HAND("LH", "Linke Hand", isHand = true, isLeft = true),
    RIGHT_HAND("RH", "Rechte Hand", isHand = true, isLeft = false),
    LEFT_FOOT("LF", "Linker Fuß", isHand = false, isLeft = true),
    RIGHT_FOOT("RF", "Rechter Fuß", isHand = false, isLeft = false)
}

enum class HoldType(
    val displayName: String,
    val shortDesc: String,
    val handGrip: Float,
    val footGrip: Float,
    val baseDrainPerSec: Float
) {
    JUG(
        displayName = "Henkel",
        shortDesc = "Sehr guter Halt, ideal zum Rasten",
        handGrip = 1.00f,
        footGrip = 0.92f,
        baseDrainPerSec = 2.6f
    ),
    LEDGE(
        displayName = "Vorsprung / Band",
        shortDesc = "Breiter Absatz für Hände & Füße",
        handGrip = 0.94f,
        footGrip = 1.00f,
        baseDrainPerSec = 3.0f
    ),
    PINCH(
        displayName = "Zange",
        shortDesc = "Mittlerer Halt, benötigt Körperspannung",
        handGrip = 0.68f,
        footGrip = 0.72f,
        baseDrainPerSec = 7.4f
    ),
    CRIMP(
        displayName = "Leiste",
        shortDesc = "Schmaler Griff — hoher Kraftverbrauch",
        handGrip = 0.50f,
        footGrip = 0.74f,
        baseDrainPerSec = 12.2f
    ),
    SLOPER(
        displayName = "Aufleger",
        shortDesc = "Rund & schmierig, schwer im Überhang",
        handGrip = 0.44f,
        footGrip = 0.52f,
        baseDrainPerSec = 13.8f
    ),
    FOOTHOLD(
        displayName = "Tritt",
        shortDesc = "Präziser Tritt für die Kletterschuhe",
        handGrip = 0.34f,
        footGrip = 0.92f,
        baseDrainPerSec = 3.8f
    ),
    OVERHANG_HOLD(
        displayName = "Überhang-Griff",
        shortDesc = "Schwerer Halt in steiler Felswand",
        handGrip = 0.46f,
        footGrip = 0.60f,
        baseDrainPerSec = 15.6f
    );

    fun gripFor(isHand: Boolean): Float = if (isHand) handGrip else footGrip
}

enum class WallAngle(
    val displayName: String,
    val gravityOutwardFactor: Float,
    val handLoadBias: Float,
    val fatigueMultiplier: Float,
    val shadowIntensity: Float
) {
    SLAB("Platte", 0.65f, 0.30f, 0.70f, 0.0f),
    VERTICAL("Wand", 1.00f, 0.46f, 1.00f, 0.14f),
    STEEP("Steilwand", 1.28f, 0.62f, 1.38f, 0.30f),
    OVERHANG("Überhang", 1.56f, 0.76f, 1.78f, 0.46f),
    ROOF("Dach", 1.85f, 0.88f, 2.20f, 0.60f)
}

data class RockHold(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val type: HoldType,
    val rotationDeg: Float = 0f,
    val chalkLevel: Float = 0.65f,
    val isStart: Boolean = false
) {
    val position: Vec2 get() = Vec2(x, y)
    val snapRadius: Float get() = (width.coerceAtLeast(height) * 0.68f).coerceIn(0.32f, 0.62f)
}

data class QuickdrawBolt(
    val id: String,
    val x: Float,
    val y: Float,
    val isAnchor: Boolean = false
) {
    val position: Vec2 get() = Vec2(x, y)
}

data class WallZone(
    val yStart: Float,
    val yEnd: Float,
    val angle: WallAngle,
    val overhangDepth: Float = 0f
)

data class ClimbingRoute(
    val id: String,
    val name: String,
    val grade: String,
    val difficultyLevel: Int, // 1..5
    val cragArea: String,
    val description: String,
    val heightMeters: Float,
    val overhangPercent: Int,
    val widthMeters: Float = 7.0f,
    val zones: List<WallZone>,
    val holds: List<RockHold>,
    val bolts: List<QuickdrawBolt>,
    val startLeftHand: String,
    val startRightHand: String,
    val startLeftFoot: String,
    val startRightFoot: String,
    val cragId: String = "",
    val cragName: String = "",
    val cragGradeRange: String = "",
    val laneCenterX: Float = widthMeters * 0.5f,
    val companionHolds: List<RockHold> = emptyList(),
    val companionBolts: List<QuickdrawBolt> = emptyList()
) {
    val anchorBolt: QuickdrawBolt get() = bolts.first { it.isAnchor }

    fun zoneAt(y: Float): WallZone =
        zones.firstOrNull { y >= it.yStart && y <= it.yEnd }
            ?: zones.last()
}

data class CragArea(
    val id: String,
    val name: String,
    val gradeRange: String,
    val description: String,
    val routes: List<ClimbingRoute>
)

data class LimbState(
    val type: LimbType,
    val position: Vec2,
    val restOffset: Vec2,
    val attachedHoldId: String? = null,
    val isSmearing: Boolean = false,
    val stamina: Float = 100f,
    val isDragging: Boolean = false,
    val isShaking: Boolean = false,
    val shakeTimer: Float = 0f,
    val shakePhase: Float = 0f,
    val shakeBoostTimer: Float = 0f,
    val slipWarningTimer: Float = 0f,
    val loadShare: Float = 0.25f,
    val gripQuality: Float = 0.9f,
    val candidateHoldId: String? = null,
    val anchorPoint: Vec2 = Vec2(),
    val jointPoint: Vec2 = Vec2()
) {
    val isAttached: Boolean get() = attachedHoldId != null || isSmearing
    val isLowStamina: Boolean get() = stamina < 28f
    val hasShakeBoost: Boolean get() = shakeBoostTimer > 0f
}

data class Particle(
    val position: Vec2,
    val velocity: Vec2,
    val life: Float,
    val maxLife: Float,
    val radius: Float,
    val kind: ParticleKind
)

enum class ParticleKind {
    CHALK,
    PEBBLE,
    SPARK
}

data class FloatingCallout(
    val id: Long,
    val text: String,
    val position: Vec2,
    val life: Float,
    val maxLife: Float,
    val style: CalloutStyle
)

enum class CalloutStyle {
    POSITIVE,
    WARNING,
    GOLD
}

enum class ClimbPhase {
    CLIMBING,
    FALLING,
    CAUGHT_ON_ROPE,
    SUMMIT
}

sealed interface ClimbingEvent {
    data class HoldGrabbed(val limb: LimbType, val holdType: HoldType?) : ClimbingEvent
    data class HoldReleased(val limb: LimbType) : ClimbingEvent
    data class LimbSlipped(val limb: LimbType) : ClimbingEvent
    data class ShakeStarted(val limb: LimbType) : ClimbingEvent
    data class BoltClipped(val boltId: String, val isAnchor: Boolean) : ClimbingEvent
    data object FallStarted : ClimbingEvent
    data object RopeCaught : ClimbingEvent
    data object SummitReached : ClimbingEvent
}

data class RopeClipState(
    val nearbyBoltId: String? = null,
    val nearbyBoltPos: Vec2? = null,
    val isAnchor: Boolean = false,
    val holdingRopeLimb: LimbType? = null,
    val arcProgress: Float = 0f,
    val hasCurvedArc: Boolean = false,
    val quickdrawGateOnRight: Boolean = true,
    val clipTremorFactor: Float = 0f,
    val supportingStaminaPct: Int = 100,
    val wrongSideWarningTimer: Float = 0f,
    val clipRopeTip: Vec2? = null
) {
    val canGrabRope: Boolean get() = nearbyBoltId != null && holdingRopeLimb == null
    val isHoldingRope: Boolean get() = holdingRopeLimb != null && nearbyBoltId != null
}

data class PhysicsSnapshot(
    val route: ClimbingRoute,
    val phase: ClimbPhase = ClimbPhase.CLIMBING,
    val pelvis: Vec2 = Vec2(3.5f, 1.5f),
    val pelvisVelocity: Vec2 = Vec2(),
    val chest: Vec2 = Vec2(3.5f, 2.02f),
    val head: Vec2 = Vec2(3.5f, 2.34f),
    val torsoAngleRad: Float = 0f,
    val limbs: Map<LimbType, LimbState> = emptyMap(),
    val clippedBoltIds: Set<String> = emptySet(),
    val ropeLength: Float = 2.0f,
    val ropeTension: Float = 0f,
    val coreTension: Float = 1.0f,
    val elapsedMs: Long = 0L,
    val falls: Int = 0,
    val maxHeightReached: Float = 0f,
    val currentZone: WallAngle = WallAngle.VERTICAL,
    val cameraY: Float = 2.5f,
    val particles: List<Particle> = emptyList(),
    val callouts: List<FloatingCallout> = emptyList(),
    val screenShake: Float = 0f,
    val activeDragLimb: LimbType? = null,
    val surfaceSlopeDegrees: Int = 90,
    val activeDragFeatureName: String? = null,
    val activeDragGripPct: Int? = null,
    val ropeClip: RopeClipState = RopeClipState(),
    val environmentTheme: EnvironmentTheme = EnvironmentTheme.OUTDOOR_CRAG,
    val hasRope: Boolean = true,
    val hasClippingUI: Boolean = true,
    val showClipTutorialOverlay: Boolean = false,
    val fellInWater: Boolean = false,
    val jumpAnimationProgress: Float = 0f,
    val isTopRope: Boolean = false,
    val topHoldProgress: Float = 0f, // 0..1f over 1.0s hold requirement on Top-Rope!
    val activeIndoorRouteId: String? = null,
    val isStandingOnGround: Boolean = false,
    val isHangingFromRope: Boolean = false,
    val wallSwingOffset: Float = 0f
) {
    val altitudeMeters: Float get() = (chest.y.coerceAtLeast(0f)).coerceAtMost(route.heightMeters)
    val progressFraction: Float
        get() = (altitudeMeters / route.anchorBolt.y).coerceIn(0f, 1f)
    val averageStamina: Float
        get() = if (limbs.isEmpty()) 100f else limbs.values.map { it.stamina }.average().toFloat()
}

/**
 * Solves a 2-segment analytical inverse kinematics joint (elbow or knee) using an anatomical
 * pole vector so joints NEVER invert across the head or bend backwards/downwards unnaturally.
 */
fun solveTwoBoneIKWithPole(
    origin: Vec2,
    target: Vec2,
    lenA: Float,
    lenB: Float,
    preferredPole: Vec2
): Vec2 {
    val delta = target - origin
    val rawDist = delta.length().coerceAtLeast(1e-4f)
    val maxReach = (lenA + lenB) * 0.992f
    val minReach = kotlin.math.abs(lenA - lenB) + 0.04f
    val d = rawDist.coerceIn(minReach, maxReach)
    val dir = delta / rawDist

    val perpA = Vec2(-dir.y, dir.x)
    val perpB = Vec2(dir.y, -dir.x)
    val dotA = perpA.x * preferredPole.x + perpA.y * preferredPole.y
    val dotB = perpB.x * preferredPole.x + perpB.y * preferredPole.y
    val perp = if (dotA >= dotB) perpA else perpB

    val along = (lenA * lenA - lenB * lenB + d * d) / (2f * d)
    val heightSq = (lenA * lenA - along * along).coerceAtLeast(0f)
    val height = sqrt(heightSq)

    return origin + dir * along + perp * height
}

/**
 * Backward-compatible 2-bone IK solver.
 */
fun solveTwoBoneIK(
    origin: Vec2,
    target: Vec2,
    lenA: Float,
    lenB: Float,
    bendSign: Float
): Vec2 {
    val delta = target - origin
    val rawDist = delta.length().coerceAtLeast(1e-4f)
    val maxReach = (lenA + lenB) * 0.995f
    val minReach = kotlin.math.abs(lenA - lenB) + 0.02f
    val d = rawDist.coerceIn(minReach, maxReach)
    val dir = delta / rawDist
    val perp = Vec2(-dir.y * bendSign, dir.x * bendSign)

    val along = (lenA * lenA - lenB * lenB + d * d) / (2f * d)
    val heightSq = (lenA * lenA - along * along).coerceAtLeast(0f)
    val height = sqrt(heightSq)

    return origin + dir * along + perp * height
}
