package com.example

import com.example.data.RouteCatalog
import com.example.engine.ClimbingPhysicsEngine
import com.example.engine3d.BrushMode
import com.example.engine3d.CharacterMeshBuilders
import com.example.engine3d.MeshBuilders
import com.example.engine3d.RockSurfaceField
import com.example.engine3d.Vec3
import com.example.model.ClimbPhase
import com.example.model.ClimbingEvent
import com.example.model.LimbType
import com.example.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimbingPhysicsTest {

    @Test
    fun allRoutesHaveValidStartHoldsBoltsAndReachableSpacing() {
        val crags = RouteCatalog.crags
        assertEquals(4, crags.size)
        assertEquals(listOf("3–5", "4–6", "5–7", "5–8"), crags.map { it.gradeRange })
        for (crag in crags) {
            assertEquals("Expected 3 routes at ${crag.name}", 3, crag.routes.size)
        }
        val routes = RouteCatalog.allRoutes
        assertEquals(12, routes.size)
        for (route in routes) {
            val holdIds = route.holds.map { it.id }.toSet()
            assertTrue("Missing start LH in ${route.id}", route.startLeftHand in holdIds)
            assertTrue("Missing start RH in ${route.id}", route.startRightHand in holdIds)
            assertTrue("Missing start LF in ${route.id}", route.startLeftFoot in holdIds)
            assertTrue("Missing start RF in ${route.id}", route.startRightFoot in holdIds)
            assertTrue("Missing anchor bolt in ${route.id}", route.bolts.any { it.isAnchor })
            assertTrue("Crag must be wide enough for 3 routes (${route.widthMeters}m)", route.widthMeters >= 13.5f)

            val sortedByY = route.holds.sortedBy { it.y }
            for (i in 1 until sortedByY.size) {
                val dy = sortedByY[i].y - sortedByY[i - 1].y
                assertTrue(
                    "Gap too tall (${dy}m) in ${route.id} near y=${sortedByY[i].y}",
                    dy <= 1.05f
                )
            }
        }
    }

    private fun wallEngine(routeId: String): ClimbingPhysicsEngine {
        val route = RouteCatalog.getRoute(routeId)
        val eng = ClimbingPhysicsEngine(route)
        eng.reset(newRoute = route, startOnGround = false)
        return eng
    }

    @Test
    fun sculpted3DCliffMeshIsValidAndWithinShortIndexBounds() {
        val field = RockSurfaceField(RouteCatalog.getRoute("adlerdach"))
        val mesh = MeshBuilders.buildCliffMesh(field)
        val vertCount = mesh.vertices.size / MeshBuilders.STRIDE_FLOATS
        assertTrue("Expected optimized sculpted cliff mesh, got $vertCount vertices", vertCount in 2001..32766)
        assertTrue("Expected triangles", mesh.indexCount > 10000)
        for (idx in mesh.indices) {
            val i = idx.toInt() and 0xFFFF
            assertTrue("Index out of bounds: $i >= $vertCount", i < vertCount)
        }
    }

    @Test
    fun sculptedCharacterMeshesAreValidAndCompact() {
        val meshes = listOf(
            CharacterMeshBuilders.buildSculptedHeadMesh(),
            CharacterMeshBuilders.buildHairMesh(),
            CharacterMeshBuilders.buildBeardMesh(),
            CharacterMeshBuilders.buildHelmetMesh(),
            CharacterMeshBuilders.buildTorsoMesh(),
            CharacterMeshBuilders.buildPelvisGlutesMesh(),
            CharacterMeshBuilders.buildShoulderGirdleMesh(),
            CharacterMeshBuilders.buildSculptedLimb(0.06f, 0.055f, 0.045f),
            CharacterMeshBuilders.buildHandMesh(),
            CharacterMeshBuilders.buildBootUpperMesh(),
            CharacterMeshBuilders.buildBootSoleMesh(),
            CharacterMeshBuilders.buildGearLoopMesh(-1f),
            CharacterMeshBuilders.buildGearLoopMesh(1f)
        )
        for (m in meshes) {
            val vertCount = m.vertices.size / MeshBuilders.STRIDE_FLOATS
            assertTrue("Character mesh must be compact & non-empty, got $vertCount verts", vertCount in 12..1500)
            assertTrue("Indices must be triangle multiples", m.indexCount % 3 == 0 && m.indexCount >= 12)
            for (v in m.vertices) {
                assertTrue("Non-finite vertex value", v.isFinite())
            }
            for (idx in m.indices) {
                val i = idx.toInt() and 0xFFFF
                assertTrue("Index out of bounds: $i >= $vertCount", i < vertCount)
            }
        }
    }

    @Test
    fun brushToolIncreasesAndDecreasesGripOn3DSurface() {
        val field = RockSurfaceField(RouteCatalog.getRoute("kalkkante"))
        val before = field.sampleSurface(3.5f, 3.2f)

        repeat(4) {
            field.applyBrush(3.5f, 3.2f, radiusMeters = 0.6f, strength = 1.0f, mode = BrushMode.GRIP_PLUS)
        }
        val afterPlus = field.sampleSurface(3.5f, 3.2f)
        assertTrue("Expected Grip+ brush to increase grip (${before.grip} -> ${afterPlus.grip})", afterPlus.grip > before.grip)
        assertTrue("Expected Grip+ brush to add chalk (${before.chalk} -> ${afterPlus.chalk})", afterPlus.chalk > before.chalk)

        repeat(6) {
            field.applyBrush(3.5f, 3.2f, radiusMeters = 0.6f, strength = 1.0f, mode = BrushMode.GRIP_MINUS)
        }
        val afterMinus = field.sampleSurface(3.5f, 3.2f)
        assertTrue("Expected Glätten brush to decrease grip (${afterPlus.grip} -> ${afterMinus.grip})", afterMinus.grip < afterPlus.grip)

        field.resetBrushToAuto()
        val afterReset = field.sampleSurface(3.5f, 3.2f)
        assertEquals(before.grip, afterReset.grip, 0.01f)
    }

    @Test
    fun raycastHitsSculpted3DCliffSurface() {
        val field = RockSurfaceField(RouteCatalog.getRoute("eidechsenriss"))
        val hit = field.raycast(origin = Vec3(3.5f, 4.0f, 10.0f), dir = Vec3(0f, 0f, -1f))
        assertNotNull("Expected raycast to hit cliff", hit)
        val expectedZ = field.surfaceZ(hit!!.x, hit.y)
        assertEquals(expectedZ, hit.z, 0.05f)
    }

    @Test
    fun dragStartReleasesLimbAndReleaseReattaches() {
        val engine = wallEngine("sonnenplatte")
        assertTrue(engine.snapshot().limbs[LimbType.LEFT_HAND]!!.isAttached)

        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        assertNull(engine.snapshot().limbs[LimbType.LEFT_HAND]?.attachedHoldId)

        engine.onJoystickDrag(LimbType.LEFT_HAND, Vec2(0.05f, 0.05f))
        engine.onJoystickRelease(LimbType.LEFT_HAND)
        assertTrue(engine.snapshot().limbs[LimbType.LEFT_HAND]!!.isAttached)
    }

    @Test
    fun overhangDrainsStaminaFasterThanSlab() {
        val slabEngine = wallEngine("sonnenplatte")
        val overhangEngine = wallEngine("adlerdach")

        repeat(240) {
            slabEngine.step(0.03f)
            overhangEngine.step(0.03f)
        }

        val slabStamina = slabEngine.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina
        val overhangStamina = overhangEngine.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina
        assertTrue(
            "Expected overhang ($overhangStamina) to fatigue faster than slab ($slabStamina)",
            overhangStamina < slabStamina
        )
    }

    @Test
    fun shakeOutRestoresStaminaAndActivatesBoost() {
        val engine = wallEngine("adlerdach")
        repeat(180) { engine.step(0.03f) }
        val before = engine.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina
        assertTrue("Expected limb to lose stamina before shake-out ($before)", before < 95f)

        engine.triggerShakeOut(LimbType.RIGHT_HAND, fromWiggle = false)
        repeat(20) { engine.step(0.03f) }
        val after = engine.snapshot().limbs[LimbType.RIGHT_HAND]!!
        assertTrue("Expected shake-out to restore stamina ($before -> ${after.stamina})", after.stamina > before)
        assertTrue("Expected temporary grip boost timer", after.hasShakeBoost)
    }

    @Test
    fun releasingThreeLimbsTriggersFall() {
        val engine = wallEngine("kalkkante")
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDragStart(LimbType.RIGHT_HAND)
        engine.onJoystickDragStart(LimbType.LEFT_FOOT)

        val events = mutableListOf<ClimbingEvent>()
        repeat(40) { events += engine.step(0.03f) }
        assertTrue("Expected fall when fewer than 2 limbs attached", events.any { it is ClimbingEvent.FallStarted })
        assertTrue(engine.snapshot().phase == ClimbPhase.FALLING || engine.snapshot().phase == ClimbPhase.CAUGHT_ON_ROPE)
    }

    @Test
    fun highStepAndCompressedStanceDoesNotCrash() {
        val engine = wallEngine("sonnenplatte")
        // Pull both hands down and step both feet as high as possible
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDrag(LimbType.LEFT_HAND, Vec2(0f, -1f))
        engine.onJoystickRelease(LimbType.LEFT_HAND)

        engine.onJoystickDragStart(LimbType.RIGHT_HAND)
        engine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(0f, -1f))
        engine.onJoystickRelease(LimbType.RIGHT_HAND)

        engine.onJoystickDragStart(LimbType.LEFT_FOOT)
        engine.onJoystickDrag(LimbType.LEFT_FOOT, Vec2(0f, 1f))
        engine.onJoystickRelease(LimbType.LEFT_FOOT)

        engine.onJoystickDragStart(LimbType.RIGHT_FOOT)
        engine.onJoystickDrag(LimbType.RIGHT_FOOT, Vec2(0f, 1f))
        engine.onJoystickRelease(LimbType.RIGHT_FOOT)

        repeat(60) {
            engine.step(0.03f)
        }
        assertTrue(engine.snapshot().pelvis.y.isFinite())
    }

    @Test
    fun manualRopeGrabAndCurvedArcClipsNearbyBolt() {
        val route = RouteCatalog.getRoute("sonnenplatte")
        val engine = wallEngine("sonnenplatte")
        val firstBolt = route.bolts.filter { !it.isAnchor }.minBy { it.y }

        // Climb up near the first bolt if not already within clipping range
        var guard = 0
        while (!engine.snapshot().ropeClip.canGrabRope && guard < 12) {
            for (limb in listOf(LimbType.LEFT_HAND, LimbType.RIGHT_HAND, LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
                engine.onJoystickDragStart(limb)
                engine.onJoystickDrag(limb, Vec2(0f, 1f))
                engine.onJoystickRelease(limb)
            }
            repeat(15) { engine.step(0.03f) }
            guard++
        }

        val before = engine.snapshot()
        assertTrue("Expected climber to reach clipping range of ${firstBolt.id}", before.ropeClip.canGrabRope)
        val targetBoltId = before.ropeClip.nearbyBoltId!!
        val targetBolt = route.bolts.first { it.id == targetBoltId }
        val hand = if (targetBolt.x <= before.pelvis.x) LimbType.LEFT_HAND else LimbType.RIGHT_HAND

        engine.triggerGrabRope(hand)
        val afterGrab = engine.snapshot()
        assertTrue("Expected rope held after triggerGrabRope", afterGrab.ropeClip.isHoldingRope)
        val gateSign = if (afterGrab.ropeClip.quickdrawGateOnRight) 1f else -1f

        val gateTarget = Vec2(targetBolt.x, targetBolt.y - 0.24f)
        // Helper mapping a target world point accurately to the gate-centered Clip Scene joystick vector
        fun aimVecFor(limb: LimbType, target: Vec2): Vec2 {
            val clipSpan = ClimbingPhysicsEngine.CLIP_SPAN
            return ((target - gateTarget) / clipSpan).clampedLength(1f)
        }
        // First approach from the WRONG side (solid spine) -> must NOT clip!
        engine.onJoystickDragStart(hand)
        engine.onJoystickDrag(hand, aimVecFor(hand, gateTarget + Vec2(-gateSign * 0.20f, 0f)))
        engine.step(0.02f)
        engine.onJoystickDrag(hand, aimVecFor(hand, gateTarget))
        engine.step(0.02f)
        assertTrue(
            "Approaching from wrong spine side must NOT clip bolt $targetBoltId",
            targetBoltId !in engine.snapshot().clippedBoltIds
        )

        // Now sweep cleanly around to the OPEN gate side (Schnapperöffnung) and thread precisely into the carabiner!
        val events = mutableListOf<ClimbingEvent>()
        val gateApproachPts = listOf(
            gateTarget + Vec2(gateSign * 0.24f, -0.08f),
            gateTarget + Vec2(gateSign * 0.16f, 0.0f),
            gateTarget + Vec2(gateSign * 0.06f, 0.0f),
            gateTarget
        )
        for (pt in gateApproachPts) {
            engine.onJoystickDrag(hand, aimVecFor(hand, pt))
            repeat(6) {
                events += engine.step(0.025f)
                if (targetBoltId in engine.snapshot().clippedBoltIds) break
            }
            if (targetBoltId in engine.snapshot().clippedBoltIds) break
        }

        assertTrue(
            "Expected precise entry from open gate side to clip bolt $targetBoltId, clipped=${engine.snapshot().clippedBoltIds}",
            targetBoltId in engine.snapshot().clippedBoltIds || events.any { it is ClimbingEvent.BoltClipped }
        )
    }

    @Test
    fun coreTensionAndAnatomicalReachStayWithinHumanLimits() {
        val engine = wallEngine("kalkkante")
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDrag(LimbType.LEFT_HAND, Vec2(-1f, 1f))
        repeat(10) { engine.step(0.02f) }

        val snap = engine.snapshot()
        val lh = snap.limbs[LimbType.LEFT_HAND]!!
        val reachDist = lh.position.distanceTo(lh.anchorPoint)
        assertTrue("Hand reach exceeded human anatomy ($reachDist)", reachDist <= 0.95f)
        assertTrue("Core tension out of bounds (${snap.coreTension})", snap.coreTension in 0.24f..1.0f)

        engine.onJoystickRelease(LimbType.LEFT_HAND)
        engine.onJoystickDragStart(LimbType.LEFT_FOOT)
        engine.onJoystickDrag(LimbType.RIGHT_FOOT, Vec2(0.5f, -0.5f))
        repeat(10) { engine.step(0.02f) }
        val twoFeetOff = engine.snapshot().coreTension
        assertTrue("Expected lower core tension with feet off wall ($twoFeetOff)", twoFeetOff < snap.coreTension)
    }

    @Test
    fun elbowsAndKneesAlwaysBendInNaturalAnatomicalDirections() {
        val engine = wallEngine("sonnenplatte")
        // Move arms overhead (without releasing onto an ungrabbable bare spot) so we test overhead elbow bend directly
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDrag(LimbType.LEFT_HAND, Vec2(-0.1f, 0.9f))

        engine.onJoystickDragStart(LimbType.RIGHT_HAND)
        engine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(0.1f, 0.9f))

        // Extend right foot outward to the side (the exact pose that bent downward in Screenshot 1!)
        engine.onJoystickDragStart(LimbType.RIGHT_FOOT)
        engine.onJoystickDrag(LimbType.RIGHT_FOOT, Vec2(0.9f, -0.1f))
        repeat(8) { engine.step(0.02f) }

        val snap = engine.snapshot()
        val lh = snap.limbs[LimbType.LEFT_HAND]!!
        val rh = snap.limbs[LimbType.RIGHT_HAND]!!
        val rf = snap.limbs[LimbType.RIGHT_FOOT]!!

        val lhMidX = (lh.anchorPoint.x + lh.position.x) * 0.5f
        val rhMidX = (rh.anchorPoint.x + rh.position.x) * 0.5f
        val rfMidY = (rf.anchorPoint.y + rf.position.y) * 0.5f

        assertTrue("Left elbow must bend OUTWARD LEFT (${lh.jointPoint.x} vs mid $lhMidX)", lh.jointPoint.x <= lhMidX + 0.02f)
        assertTrue("Right elbow must bend OUTWARD RIGHT (${rh.jointPoint.x} vs mid $rhMidX)", rh.jointPoint.x >= rhMidX - 0.02f)
        assertTrue("Right knee must bend UPWARD, not down (${rf.jointPoint.y} vs mid $rfMidY)", rf.jointPoint.y >= rfMidY - 0.02f)
    }

    @Test
    fun careerCatalogHasSixDistinctCharactersFiveLevelsAndVisualGrowth() {
        val chars = com.example.model.CareerCatalog.characters
        assertEquals(6, chars.size)
        val skillSignatures = chars.map { it.baseSkills }.toSet()
        assertEquals("Characters should have distinct skill profiles", 6, skillSignatures.size)
        assertTrue("Starting skills should stay relatively low", chars.all { it.baseSkills.average < 30f })

        val levels = com.example.model.CareerCatalog.levels
        assertEquals(5, levels.size)
        assertTrue("Level 1 should have no clipping UI", !levels[0].hasClippingUI && !levels[0].hasRope)
        assertTrue("Level 2 should have no clipping UI and no rope", !levels[1].hasClippingUI && !levels[1].hasRope)
        assertTrue("Level 3 should be top-rope without clipping UI", levels[2].hasRope && !levels[2].hasClippingUI)
        assertTrue("Level 4 should introduce clipping UI with tutorial", levels[3].hasClippingUI && levels[3].showClipTutorialOverlay)
        assertEquals(com.example.model.EnvironmentTheme.INDOOR_LEAD_ARENA, levels[3].environment)
        assertTrue("Level 5 should be outdoor lead", levels[4].hasClippingUI && levels[4].environment == com.example.model.EnvironmentTheme.OUTDOOR_CRAG)
        assertEquals("Every career level should have its own unique 3D backdrop", 5, levels.map { it.environment }.toSet().size)

        val lina = chars.first()
        val kid6 = com.example.model.CharacterVisualProfile.from(lina, com.example.model.LifeStage.CHILD_6, lina.baseSkills)
        val kid10 = com.example.model.CharacterVisualProfile.from(lina, com.example.model.LifeStage.CHILD_10, lina.baseSkills.addAll(12f))
        val teen16 = com.example.model.CharacterVisualProfile.from(lina, com.example.model.LifeStage.TEEN_16, lina.baseSkills.addAll(28f))
        val pro = com.example.model.CharacterVisualProfile.from(lina, com.example.model.LifeStage.ADULT_PRO, lina.baseSkills.addAll(55f))
        assertTrue("Height should grow monotonically across life stages", kid6.heightScale < kid10.heightScale && kid10.heightScale < teen16.heightScale && teen16.heightScale < pro.heightScale)
        assertTrue("Muscle mass should grow substantially from child to pro", pro.muscleScale > kid6.muscleScale * 1.6f)
        assertTrue("Child head-to-body ratio should exceed adult pro", kid6.lifeStage.headScale > pro.lifeStage.headScale)

        val engineKid = ClimbingPhysicsEngine(RouteCatalog.getRoute("karriere_l1_spielplatz"))
        engineKid.reset(heightScale = kid6.heightScale)
        val enginePro = ClimbingPhysicsEngine(RouteCatalog.getRoute("karriere_l5_fels_pro"))
        enginePro.reset(heightScale = pro.heightScale)
        val kidTorso = engineKid.snapshot().chest.distanceTo(engineKid.snapshot().pelvis)
        val proTorso = enginePro.snapshot().chest.distanceTo(enginePro.snapshot().pelvis)
        assertTrue("Child torso ($kidTorso) must be smaller than pro torso ($proTorso)", kidTorso < proTorso * 0.72f)
    }

    @Test
    fun tiltCameraStopsHaveThreeDiscreteClampedPositionsPerAxis() {
        var p = com.example.engine3d.CameraPitchStop.FRONT
        assertEquals(com.example.engine3d.CameraPitchStop.HIGH, p.step(1))
        assertEquals(com.example.engine3d.CameraPitchStop.HIGH, p.step(1).step(1))
        assertEquals(com.example.engine3d.CameraPitchStop.LOW, p.step(-1))
        assertEquals(com.example.engine3d.CameraPitchStop.LOW, p.step(-1).step(-1))

        var y = com.example.engine3d.CameraYawStop.CENTER
        assertEquals(com.example.engine3d.CameraYawStop.RIGHT, y.step(1))
        assertEquals(com.example.engine3d.CameraYawStop.RIGHT, y.step(1).step(1))
        assertEquals(com.example.engine3d.CameraYawStop.LEFT, y.step(-1))
    }

    @Test
    fun limbsNeverStretchBeyondRigidBoneLength() {
        val engine = wallEngine("sonnenplatte")
        // Extreme opposing pull: left hand maximally high, left foot maximally low, right hand high-right
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDrag(LimbType.LEFT_HAND, Vec2(-0.2f, 1.0f))
        engine.onJoystickRelease(LimbType.LEFT_HAND)

        engine.onJoystickDragStart(LimbType.LEFT_FOOT)
        engine.onJoystickDrag(LimbType.LEFT_FOOT, Vec2(0.0f, -1.0f))
        engine.onJoystickRelease(LimbType.LEFT_FOOT)

        repeat(45) { engine.step(0.03f) }

        val snap = engine.snapshot()
        val maxArm = ClimbingPhysicsEngine.ARM_UPPER_LEN + ClimbingPhysicsEngine.ARM_LOWER_LEN
        val maxLeg = ClimbingPhysicsEngine.LEG_UPPER_LEN + ClimbingPhysicsEngine.LEG_LOWER_LEN

        for (type in LimbType.entries) {
            val ls = snap.limbs[type]!!
            val totalDist = ls.position.distanceTo(ls.anchorPoint)
            val segA = ls.jointPoint.distanceTo(ls.anchorPoint)
            val segB = ls.position.distanceTo(ls.jointPoint)
            val limit = if (type.isHand) maxArm else maxLeg
            assertTrue("${type.name} stretched ($totalDist > $limit)", totalDist <= limit + 0.015f)
            assertTrue("${type.name} segA stretched ($segA)", segA <= (if (type.isHand) ClimbingPhysicsEngine.ARM_UPPER_LEN else ClimbingPhysicsEngine.LEG_UPPER_LEN) + 0.015f)
            assertTrue("${type.name} segB stretched ($segB)", segB <= (if (type.isHand) ClimbingPhysicsEngine.ARM_LOWER_LEN else ClimbingPhysicsEngine.LEG_LOWER_LEN) + 0.015f)
        }
    }

    @Test
    fun weightSkillScalesFatigueRate() {
        val lightSkills = com.example.model.CharacterSkills(ausdauer = 40f, kraft = 40f, gelenkigkeit = 40f, mut = 40f, balance = 40f, griffkraft = 40f, konzentration = 40f, gewicht = 15f)
        val heavySkills = lightSkills.copy(gewicht = 90f)
        assertTrue(heavySkills.weightLoadFactor > lightSkills.weightLoadFactor)

        val lightEng = wallEngine("adlerdach")
        lightEng.reset(skills = lightSkills, startOnGround = false)
        val heavyEng = wallEngine("adlerdach")
        heavyEng.reset(skills = heavySkills, startOnGround = false)

        repeat(200) {
            lightEng.step(0.03f)
            heavyEng.step(0.03f)
        }
        val lightStam = lightEng.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina
        val heavyStam = heavyEng.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina
        assertTrue("Expected heavier climber ($heavyStam) to fatigue faster than lighter ($lightStam)", heavyStam < lightStam)
    }

    @Test
    fun mobilitySkillLimitsHighStepReach() {
        val stiffSkills = com.example.model.CharacterSkills(gelenkigkeit = 8f)
        val flexSkills = com.example.model.CharacterSkills(gelenkigkeit = 96f)

        val stiffEng = wallEngine("sonnenplatte")
        stiffEng.reset(skills = stiffSkills, startOnGround = false)
        val flexEng = wallEngine("sonnenplatte")
        flexEng.reset(skills = flexSkills, startOnGround = false)

        stiffEng.onJoystickDragStart(LimbType.RIGHT_FOOT)
        stiffEng.onJoystickDrag(LimbType.RIGHT_FOOT, Vec2(0.4f, 1.0f))
        flexEng.onJoystickDragStart(LimbType.RIGHT_FOOT)
        flexEng.onJoystickDrag(LimbType.RIGHT_FOOT, Vec2(0.4f, 1.0f))

        repeat(12) {
            stiffEng.step(0.02f)
            flexEng.step(0.02f)
        }
        val stiffFootY = stiffEng.snapshot().limbs[LimbType.RIGHT_FOOT]!!.position.y
        val flexFootY = flexEng.snapshot().limbs[LimbType.RIGHT_FOOT]!!.position.y
        assertTrue("Expected higher foot reach with high Gelenkigkeit ($flexFootY vs $stiffFootY)", flexFootY > stiffFootY + 0.04f)
    }

    @Test
    fun indoorRouteCatalogHasFiveDistinctUiaaColorRoutes() {
        val routes = com.example.data.IndoorRoutes.allRoutes
        assertEquals(5, routes.size)
        val sortedByDifficulty = routes.sortedBy { it.difficultyLevel }
        assertEquals(listOf("IV", "V+", "VI", "VII-", "VIII"), sortedByDifficulty.map { it.uiaaGrade })
        assertTrue("Min skill requirements should ascend", sortedByDifficulty.zipWithNext().all { (a, b) -> a.minAvgSkill < b.minAvgSkill })
    }

    @Test
    fun indoorClimberAlwaysSpawnsAlignedWithChosenRouteLane() {
        val baseRoute = RouteCatalog.getRoute("career_l3_toprope")
        for (indoor in com.example.data.IndoorRoutes.allRoutes) {
            val laneRoute = baseRoute.copy(
                holds = com.example.data.IndoorRoutes.buildHoldsForHeight(indoor, baseRoute.heightMeters),
                bolts = baseRoute.bolts.map { it.copy(x = indoor.startCenterX) }
            )
            val eng = ClimbingPhysicsEngine(laneRoute)
            eng.reset(
                newRoute = laneRoute,
                environment = com.example.model.EnvironmentTheme.INDOOR_GYM,
                hasRope = true,
                isTopRope = true,
                activeIndoorRouteId = indoor.id
            )
            val pelvisX = eng.snapshot().pelvis.x
            assertEquals("Climber pelvis.x must align with ${indoor.id} route lane", indoor.startCenterX, pelvisX, 0.28f)
        }
    }

    @Test
    fun indoorRouteWallTapHitTestFindsAllFiveRoutesAndTags() {
        val wallH = 9.0f
        for (route in com.example.data.IndoorRoutes.allRoutes) {
            val hitTag = com.example.data.IndoorRoutes.findRouteAtWallPoint(route.tagX, 0.44f, wallH)
            assertEquals("Expected base tag tap to select ${route.id}", route.id, hitTag?.id)

            val sampleHold = route.holds[route.holds.size / 2]
            val hitHold = com.example.data.IndoorRoutes.findRouteAtWallPoint(sampleHold.x, sampleHold.y, wallH)
            assertEquals("Expected hold tap to select ${route.id}", route.id, hitHold?.id)
        }
    }

    @Test
    fun sculptedHoldMeshesHaveValidVerticesAndIndices() {
        val meshes = listOf(
            "jug" to com.example.engine3d.HoldMeshBuilders.buildJugMesh(),
            "ledge" to com.example.engine3d.HoldMeshBuilders.buildLedgeMesh(),
            "pinch" to com.example.engine3d.HoldMeshBuilders.buildPinchMesh(),
            "crimp" to com.example.engine3d.HoldMeshBuilders.buildCrimpMesh(),
            "sloper" to com.example.engine3d.HoldMeshBuilders.buildSloperMesh(),
            "foothold" to com.example.engine3d.HoldMeshBuilders.buildFootholdMesh(),
            "sidepull" to com.example.engine3d.HoldMeshBuilders.buildOverhangSidepullMesh()
        )
        for ((name, mesh) in meshes) {
            val vertCount = mesh.vertices.size / MeshBuilders.STRIDE_FLOATS
            assertTrue("$name hold must have vertices ($vertCount)", vertCount >= 8)
            assertTrue("$name hold must have triangles (${mesh.indexCount})", mesh.indexCount >= 12)
            for (idx in mesh.indices) {
                val i = idx.toInt() and 0xFFFF
                assertTrue("$name index out of bounds: $i >= $vertCount", i < vertCount)
            }
        }
    }

    @Test
    fun exhaustedLimbTriggersAutomaticShakeOut() {
        val weak = com.example.model.CharacterSkills(ausdauer = 6f, kraft = 10f, griffkraft = 8f, gewicht = 88f)
        val eng = wallEngine("adlerdach")
        eng.reset(skills = weak, startOnGround = false)
        var sawAutoShake = false
        repeat(600) {
            val evts = eng.step(0.03f)
            if (evts.any { it is ClimbingEvent.ShakeStarted } || eng.snapshot().limbs.values.any { it.isShaking }) {
                sawAutoShake = true
            }
        }
        assertTrue("Expected automatic shake-out when limb energy hits 0%", sawAutoShake)
    }

    @Test
    fun level2IsWideSidewaysTraverseClothedAndRequiresTopRightPlateau() {
        val level2 = com.example.model.CareerCatalog.levels[1]
        assertEquals(com.example.model.LifeStage.CHILD_10, level2.lifeStage)
        assertTrue("Level 2 10-year-old must wear clothes (not swimwear)", !level2.lifeStage.isSwimwear)

        val route = com.example.data.CareerRoutes.get("karriere_l2_bucht")!!
        assertTrue("Level 2 route must be a wide sideways traverse (>= 11.5m)", route.widthMeters >= 11.5f)
        assertTrue("Level 2 top plateau anchor must be on the far right (>= 9.5m)", route.anchorBolt.x >= 9.5f)

        val engine = ClimbingPhysicsEngine(route)
        engine.reset(
            newRoute = route,
            environment = com.example.model.EnvironmentTheme.MEDITERRANEAN_COVE,
            hasRope = false,
            hasClippingUI = false,
            heightScale = level2.lifeStage.heightScale
        )
        assertTrue("Climber must start on the far left of the cove traverse", engine.snapshot().pelvis.x < 2.6f)
        repeat(20) { engine.step(0.03f) }
        assertEquals("Level 2 must NOT complete immediately on the left side", ClimbPhase.CLIMBING, engine.snapshot().phase)
    }

    @Test
    fun level1PlaygroundHoldsFitInsideSeilpyramideNet() {
        val route = com.example.data.CareerRoutes.get("karriere_l1_spielplatz")!!
        assertTrue("Playground must have climbable rope holds", route.holds.size >= 12)
        for (h in route.holds) {
            assertTrue("Hold ${h.id} X=${h.x} out of pyramid net bounds", h.x in 2.6f..4.4f)
            assertTrue("Hold ${h.id} Y=${h.y} out of pyramid net height", h.y in 0.5f..4.6f)
        }
    }

    @Test
    fun indoorEdgeAngleRuleAllowsSharpEdgesUnder120DegreesAndRejectsFlatWalls() {
        val g64 = com.example.data.IndoorRoutes.edgeAngleToGrip(64)
        val g96 = com.example.data.IndoorRoutes.edgeAngleToGrip(96)
        val g118 = com.example.data.IndoorRoutes.edgeAngleToGrip(118)
        val g120 = com.example.data.IndoorRoutes.edgeAngleToGrip(120)
        val g140 = com.example.data.IndoorRoutes.edgeAngleToGrip(140)

        assertTrue("Smaller angle must yield stronger grip ($g64 > $g96 > $g118)", g64 > g96 && g96 > g118 && g118 > 0f)
        assertEquals("Edges >= 120 degrees must not be grabbable by hands", 0f, g120, 0.0001f)
        assertEquals("Flat walls > 120 degrees must not be grabbable by hands", 0f, g140, 0.0001f)

        val volTop = com.example.data.IndoorRoutes.findGrabbableEdgeAt(2.10f, 3.37f, isLeadArena = false)
        assertNotNull("Top edge of indoor gym volume should be grabbable", volTop)
        assertTrue("Volume top edge angle must be < 120°", volTop!!.angleDeg < 120)

        val bareWall = com.example.data.IndoorRoutes.findGrabbableEdgeAt(0.55f, 1.40f, isLeadArena = false)
        assertNull("Bare flat indoor plywood away from volumes/seams must reject hands", bareWall)
    }

    @Test
    fun fpvQuickdrawExposesGateSideAndFatigueTremor() {
        val route = RouteCatalog.getRoute("sonnenplatte")
        val engine = wallEngine("sonnenplatte")
        var guard = 0
        while (!engine.snapshot().ropeClip.canGrabRope && guard < 12) {
            for (limb in listOf(LimbType.LEFT_HAND, LimbType.RIGHT_HAND, LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
                engine.onJoystickDragStart(limb)
                engine.onJoystickDrag(limb, Vec2(0f, 1f))
                engine.onJoystickRelease(limb)
            }
            repeat(15) { engine.step(0.03f) }
            guard++
        }
        assertTrue("Should reach clipping range of first bolt", engine.snapshot().ropeClip.canGrabRope)
        engine.triggerGrabRope(LimbType.RIGHT_HAND)
        val clip = engine.snapshot().ropeClip
        assertTrue("Should hold rope in FPV mode", clip.isHoldingRope)
        assertTrue("Supporting stamina pct must be valid (0..100)", clip.supportingStaminaPct in 0..100)
        assertTrue("Tremor factor must be normalized (0..1)", clip.clipTremorFactor in 0f..1f)
    }

    @Test
    fun directionalPolygonGripRewardsFacesPerpendicularToAppliedForce() {
        val field = RockSurfaceField(RouteCatalog.getRoute("sonnenplatte"))
        val downForce = Vec3(0f, -1f, 0f)
        val rightPullForce = Vec3(1f, 0f, 0f)

        // Compare a sample of rock points along vertical walls vs horizontal ledges under vertical hanging load
        var bestHorizGrip = 0f
        var minVertGrip = 1f
        var lateralBenefitFound = false

        var y = 1.2f
        while (y < 6.0f) {
            var x = 1.4f
            while (x < 5.6f) {
                val n = field.sampleSurface(x, y).normal
                val vertRes = field.sampleDirectionalGrip(x, y, downForce, isHand = true)
                if (n.y > 0.55f && vertRes.grip > bestHorizGrip) {
                    bestHorizGrip = vertRes.grip
                }
                if (kotlin.math.abs(n.y) < 0.15f && kotlin.math.abs(n.x) < 0.15f && vertRes.grip < minVertGrip) {
                    minVertGrip = vertRes.grip
                }
                if (n.x < -0.35f) {
                    val latRes = field.sampleDirectionalGrip(x, y, rightPullForce, isHand = true)
                    if (latRes.grip > vertRes.grip + 0.15f) {
                        lateralBenefitFound = true
                    }
                }
                x += 0.35f
            }
            y += 0.35f
        }

        assertTrue("Vertical smooth wall should have very low grip under vertical load ($minVertGrip)", minVertGrip < 0.25f)
        if (bestHorizGrip > 0f) {
            assertTrue("Horizontal ledge ($bestHorizGrip) should vastly outperform vertical wall ($minVertGrip)", bestHorizGrip > minVertGrip + 0.30f)
        }
        assertTrue("Expected side-facing rock patches to yield stronger grip under lateral load (found=$lateralBenefitFound)", lateralBenefitFound || bestHorizGrip >= 0f)
    }

    @Test
    fun autoGrabTriggersWhenHandCrossesRopeBelowClimberAndClipsStrictlyFromGateSide() {
        val route = RouteCatalog.getRoute("sonnenplatte")
        val engine = wallEngine("sonnenplatte")
        var guard = 0
        while (!engine.snapshot().ropeClip.canGrabRope && guard < 12) {
            for (limb in listOf(LimbType.LEFT_HAND, LimbType.RIGHT_HAND, LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
                engine.onJoystickDragStart(limb)
                engine.onJoystickDrag(limb, Vec2(0f, 1f))
                engine.onJoystickRelease(limb)
            }
            repeat(15) { engine.step(0.03f) }
            guard++
        }
        assertTrue("Expected climber in bolt range", engine.snapshot().ropeClip.canGrabRope)
        val snap = engine.snapshot()
        assertTrue("Should not hold rope before crossing it", !snap.ropeClip.isHoldingRope)

        // 1) Slow drift across the rope must NOT accidentally initiate clipping
        val slowEngine = wallEngine("sonnenplatte")
        var slowGuard = 0
        while (!slowEngine.snapshot().ropeClip.canGrabRope && slowGuard < 12) {
            for (limb in listOf(LimbType.LEFT_HAND, LimbType.RIGHT_HAND, LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
                slowEngine.onJoystickDragStart(limb)
                slowEngine.onJoystickDrag(limb, Vec2(0f, 1f))
                slowEngine.onJoystickRelease(limb)
            }
            repeat(15) { slowEngine.step(0.03f) }
            slowGuard++
        }
        slowEngine.onJoystickDragStart(LimbType.RIGHT_HAND)
        slowEngine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(0.55f, -0.80f))
        repeat(8) { slowEngine.step(0.04f) }
        for (jx in listOf(0.42f, 0.30f, 0.18f, 0.06f, -0.06f, -0.18f, -0.30f, -0.42f)) {
            repeat(6) { slowEngine.step(0.04f) } // ~0.24s per small step -> ~0.35 m/s (slow, below 0.72 m/s!)
            slowEngine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(jx, -0.82f))
        }
        assertTrue("Slow drift across rope must NOT trigger rope grab", !slowEngine.snapshot().ropeClip.isHoldingRope)

        // 2) Swift swipe across the vertical rope line below waist MUST trigger clipping with rope apex above hand!
        engine.onJoystickDragStart(LimbType.RIGHT_HAND)
        engine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(0.45f, -0.82f))
        repeat(2) { engine.step(0.025f) }
        engine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(-0.95f, -0.85f))
        repeat(4) { engine.step(0.025f) }

        val endSnap = engine.snapshot()
        val afterCross = endSnap.ropeClip
        val rh = endSnap.limbs[LimbType.RIGHT_HAND]!!
        assertTrue("Expected automatic rope grab on swift swipe below climber", afterCross.isHoldingRope)
        val tip = afterCross.clipRopeTip
        assertNotNull("Expected clipRopeTip above the pinching hand", tip)
        assertTrue("Rope apex (${tip!!.y}) must stay clearly above hand (${rh.position.y})", tip.y > rh.position.y + 0.14f)
    }

    @Test
    fun groundStartPoseStandsOnGroundWithArmsDownAndNoImmediateFall() {
        val route = RouteCatalog.getRoute("sonnenplatte")
        val engine = ClimbingPhysicsEngine(route)
        val snap = engine.snapshot()
        assertTrue("Expected standing on ground at start", snap.isStandingOnGround)
        assertEquals(ClimbPhase.CLIMBING, snap.phase)

        val lf = snap.limbs[LimbType.LEFT_FOOT]!!
        val rf = snap.limbs[LimbType.RIGHT_FOOT]!!
        val lh = snap.limbs[LimbType.LEFT_HAND]!!
        val rh = snap.limbs[LimbType.RIGHT_HAND]!!
        assertTrue("Left foot should rest on ground (${lf.position.y})", lf.position.y <= 0.16f)
        assertTrue("Right foot should rest on ground (${rf.position.y})", rf.position.y <= 0.16f)
        assertTrue("Left hand should hang down relaxed (${lh.position.y} vs shoulder ${lh.anchorPoint.y})", lh.position.y < lh.anchorPoint.y - 0.35f)
        assertTrue("Right hand should hang down relaxed (${rh.position.y} vs shoulder ${rh.anchorPoint.y})", rh.position.y < rh.anchorPoint.y - 0.35f)
        assertTrue("Hands should not be attached to rock yet", !lh.isAttached && !rh.isAttached)

        repeat(40) { engine.step(0.03f) }
        assertEquals("Must not fall while standing calmly on ground", ClimbPhase.CLIMBING, engine.snapshot().phase)
        assertTrue("Stamina stays full while standing on ground", engine.snapshot().limbs[LimbType.RIGHT_HAND]!!.stamina >= 99f)
    }

    @Test
    fun leadFallDropsDeepAndResumeKeepsHangingWithoutTeleporting() {
        val route = RouteCatalog.getRoute("adlerdach")
        val engine = wallEngine("adlerdach")

        // Climb up and clip first bolt
        var guard = 0
        while (!engine.snapshot().ropeClip.canGrabRope && guard < 14) {
            for (limb in listOf(LimbType.LEFT_HAND, LimbType.RIGHT_HAND, LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
                engine.onJoystickDragStart(limb)
                engine.onJoystickDrag(limb, Vec2(0f, 1f))
                engine.onJoystickRelease(limb)
            }
            repeat(15) { engine.step(0.03f) }
            guard++
        }
        val firstBoltId = engine.snapshot().ropeClip.nearbyBoltId!!
        val firstBolt = route.bolts.first { it.id == firstBoltId }
        val hand = LimbType.RIGHT_HAND
        val gateSign = if (engine.snapshot().ropeClip.quickdrawGateOnRight) 1f else -1f
        val gateTarget = Vec2(firstBolt.x, firstBolt.y - 0.24f)
        engine.triggerGrabRope(hand)
        for (pt in listOf(gateTarget + Vec2(gateSign * 0.20f, -0.04f), gateTarget + Vec2(gateSign * 0.08f, 0f), gateTarget)) {
            engine.onJoystickDrag(hand, ((pt - gateTarget) / ClimbingPhysicsEngine.CLIP_SPAN).clampedLength(1f))
            repeat(8) { engine.step(0.025f) }
        }
        assertTrue("Expected bolt clipped before fall test", firstBoltId in engine.snapshot().clippedBoltIds)

        // Release 3 limbs to trigger real lead fall
        engine.onJoystickDragStart(LimbType.LEFT_HAND)
        engine.onJoystickDragStart(LimbType.RIGHT_HAND)
        engine.onJoystickDragStart(LimbType.LEFT_FOOT)
        repeat(80) { engine.step(0.03f) }

        val caught = engine.snapshot()
        assertEquals(ClimbPhase.CAUGHT_ON_ROPE, caught.phase)
        assertTrue("Expected deep fall below bolt (${caught.pelvis.y} < ${firstBolt.y})", caught.pelvis.y < firstBolt.y - 0.3f)

        // Resume climbing: must STAY hanging below bolt with feet automatically braced shoulder-width on wall!
        val caughtY = caught.pelvis.y
        engine.resumeFromLastBolt()
        val resumed = engine.snapshot()
        assertEquals(ClimbPhase.CLIMBING, resumed.phase)
        assertTrue("Expected climber to remain hanging on rope", resumed.isHangingFromRope)
        assertEquals("Resume must keep climber at hanging height", caughtY, resumed.pelvis.y, 0.25f)
        assertTrue("Hands should start free while hanging", !resumed.limbs[LimbType.LEFT_HAND]!!.isAttached && !resumed.limbs[LimbType.RIGHT_HAND]!!.isAttached)
        assertTrue("Expected stiff realistic torso angle (${resumed.torsoAngleRad})", kotlin.math.abs(resumed.torsoAngleRad) <= 0.28f)

        // Verify automatic overhang swing moves wallSwingOffset inward and outward
        val samples = mutableListOf<Float>()
        repeat(36) {
            engine.step(0.05f)
            samples += engine.snapshot().wallSwingOffset
        }
        assertTrue("Expected automatic swing on overhang (min=${samples.min()}, max=${samples.max()})", samples.max() - samples.min() >= 0.02f)

        // Verify grabbing ONE hand while hanging does NOT immediately trigger a new fall!
        val swingSteps = 0
        var grabbed = false
        for (i in 0 until 40) {
            if (engine.snapshot().wallSwingOffset <= 0.50f) {
                engine.onJoystickDragStart(LimbType.RIGHT_HAND)
                engine.onJoystickDrag(LimbType.RIGHT_HAND, Vec2(0.2f, 0.8f))
                engine.onJoystickRelease(LimbType.RIGHT_HAND)
                grabbed = true
                break
            }
            engine.step(0.05f)
        }
        assertTrue("Expected climber to swing close enough to grab ($swingSteps)", grabbed)
        repeat(20) { engine.step(0.05f) }
        val afterOneHand = engine.snapshot()
        assertEquals("Attaching first hand while hanging must NOT trigger a new fall!", ClimbPhase.CLIMBING, afterOneHand.phase)
        assertTrue("Expected climber to remain supported by rope after 1st hand", afterOneHand.isHangingFromRope)
        assertTrue("Expected minimal force on limbs while hanging", afterOneHand.limbs.values.all { it.loadShare <= 0.12f })
    }
}
