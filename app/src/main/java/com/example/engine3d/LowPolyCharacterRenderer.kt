package com.example.engine3d

import com.example.model.CharacterAppearance
import com.example.model.LifeStage

/**
 * Shared GL mesh bundle holding the cohesive sculpted character kit for any renderer.
 * Built once per GL context and reused across every frame with zero per-frame allocations.
 */
internal class CharacterMeshSet {
    var head: GlMesh? = null; private set
    var hair: GlMesh? = null; private set
    var beard: GlMesh? = null; private set
    var helmet: GlMesh? = null; private set
    var torso: GlMesh? = null; private set
    var pelvisGlutes: GlMesh? = null; private set
    var shoulderGirdle: GlMesh? = null; private set
    var upperArm: GlMesh? = null; private set
    var forearm: GlMesh? = null; private set
    var thigh: GlMesh? = null; private set
    var calf: GlMesh? = null; private set
    var hand: GlMesh? = null; private set
    var bootUpper: GlMesh? = null; private set
    var bootSole: GlMesh? = null; private set
    var gearLoopL: GlMesh? = null; private set
    var gearLoopR: GlMesh? = null; private set

    fun init() {
        release()
        head = GlMesh(CharacterMeshBuilders.buildSculptedHeadMesh())
        hair = GlMesh(CharacterMeshBuilders.buildHairMesh())
        beard = GlMesh(CharacterMeshBuilders.buildBeardMesh())
        helmet = GlMesh(CharacterMeshBuilders.buildHelmetMesh())
        torso = GlMesh(CharacterMeshBuilders.buildTorsoMesh())
        pelvisGlutes = GlMesh(CharacterMeshBuilders.buildPelvisGlutesMesh())
        shoulderGirdle = GlMesh(CharacterMeshBuilders.buildShoulderGirdleMesh())
        upperArm = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.062f, 0.056f, 0.048f, midT = 0.42f))
        forearm = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.050f, 0.046f, 0.035f, midT = 0.34f))
        thigh = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.092f, 0.084f, 0.064f, midT = 0.44f))
        calf = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.066f, 0.064f, 0.044f, midT = 0.36f))
        hand = GlMesh(CharacterMeshBuilders.buildHandMesh())
        bootUpper = GlMesh(CharacterMeshBuilders.buildBootUpperMesh())
        bootSole = GlMesh(CharacterMeshBuilders.buildBootSoleMesh())
        gearLoopL = GlMesh(CharacterMeshBuilders.buildGearLoopMesh(-1f))
        gearLoopR = GlMesh(CharacterMeshBuilders.buildGearLoopMesh(1f))
    }

    fun release() {
        head?.release(); head = null
        hair?.release(); hair = null
        beard?.release(); beard = null
        helmet?.release(); helmet = null
        torso?.release(); torso = null
        pelvisGlutes?.release(); pelvisGlutes = null
        shoulderGirdle?.release(); shoulderGirdle = null
        upperArm?.release(); upperArm = null
        forearm?.release(); forearm = null
        thigh?.release(); thigh = null
        calf?.release(); calf = null
        hand?.release(); hand = null
        bootUpper?.release(); bootUpper = null
        bootSole?.release(); bootSole = null
        gearLoopL?.release(); gearLoopL = null
        gearLoopR?.release(); gearLoopR = null
    }
}

/**
 * Shared sculpted faceted character renderer matching the 4-stage progression reference
 * (Screenshot_20261220-153044) across ALL scenes (ClimbingGLRenderer, BelayFpvGLRenderer, SlacklineGLRenderer):
 * - Single-piece continuous lofted head (jawline, chin taper, cheeks, nose wedge, ears) + crisp face marks
 * - Cohesive sculpted hair cap with layered bangs, sideburns & crown tufts
 * - Optional sculpted jaw-hugging beard + mustache
 * - Molded slate-charcoal helmet (dome, visor bill, rear lip, top ridge, headlamp clip, chin straps)
 * - Athletic V-tapered torso + muscular mid-belly limb segments
 * - Distinct life-stage outfits:
 *   - CHILD_6: green tee, dark shorts, chunky laced boots
 *   - CHILD_10: blue tee, dark shorts, waist belt with brass buckle, chunky boots
 *   - TEEN_16: red tee, cuffed dark trousers, full harness + curved yellow gear loops + chalk bag + beard
 *   - ADULT_PRO: orange/charcoal alpine jacket (dark shoulders, elbow patches, wrist cuffs, high collar,
 *     black chest/shoulder straps & compact pack), cuffed dark trousers, helmet, full harness + yellow gear loops
 */
internal object LowPolyCharacterRenderer {

    data class OutfitPalette(
        val skinR: Float, val skinG: Float, val skinB: Float,
        val hairR: Float, val hairG: Float, val hairB: Float,
        val shirtR: Float, val shirtG: Float, val shirtB: Float,
        val sleeveR: Float, val sleeveG: Float, val sleeveB: Float,
        val pantR: Float, val pantG: Float, val pantB: Float,
        val shoeR: Float, val shoeG: Float, val shoeB: Float,
        val isProStage: Boolean,
        val isChildStage: Boolean,
        val hasLongPants: Boolean,
        val hasWaistBelt: Boolean,
        val isSwimwear: Boolean,
        val wearsHarness: Boolean,
        val wearsHelmet: Boolean,
        val hasBeard: Boolean
    )

    private val beardedIds = setOf("jonas", "lukas", "felix", "ben", "max", "leo")

    fun resolvePalette(
        characterId: String?,
        appearance: CharacterAppearance?,
        stage: LifeStage?,
        fallbackHasHarness: Boolean = false
    ): OutfitPalette {
        val skinR = appearance?.skinR ?: 0.85f
        val skinG = appearance?.skinG ?: 0.68f
        val skinB = appearance?.skinB ?: 0.53f
        val hairR = appearance?.hairR ?: 0.20f
        val hairG = appearance?.hairG ?: 0.14f
        val hairB = appearance?.hairB ?: 0.10f
        val baseShirtR = appearance?.shirtR ?: 0.78f
        val baseShirtG = appearance?.shirtG ?: 0.22f
        val baseShirtB = appearance?.shirtB ?: 0.20f
        val isSwimwear = stage?.isSwimwear ?: false
        val wearsHelmet = stage?.wearsHelmet ?: false
        // Always equip classic climbing harness with gear loops & chalk bag outside swimwear
        val wearsHarness = if (isSwimwear) false else true
        // Never use the boxy dark-navy/orange hazmat pro jacket: always use classic sport-climbing apparel!
        val isProStage = false
        val isChildStage = stage == LifeStage.CHILD_6 || stage == LifeStage.CHILD_10
        val hasLongPants = !isSwimwear
        val hasWaistBelt = !isSwimwear

        val shirtR: Float; val shirtG: Float; val shirtB: Float
        val pantR: Float; val pantG: Float; val pantB: Float
        when (stage) {
            LifeStage.CHILD_6 -> {
                shirtR = 0.24f; shirtG = 0.62f; shirtB = 0.34f // Alpine green climbing tee
                pantR = 0.46f; pantG = 0.42f; pantB = 0.34f  // Warm khaki boulder pants
            }
            LifeStage.CHILD_10 -> {
                shirtR = 0.16f; shirtG = 0.50f; shirtB = 0.78f // Sky-blue climbing tee
                pantR = 0.44f; pantG = 0.41f; pantB = 0.34f  // Sand-stone climbing pants
            }
            LifeStage.TEEN_16 -> {
                shirtR = 0.80f; shirtG = 0.27f; shirtB = 0.22f // Boulder coral-red tee
                pantR = 0.38f; pantG = 0.41f; pantB = 0.34f  // Olive climbing trousers
            }
            LifeStage.ADULT_PRO -> {
                shirtR = 0.16f; shirtG = 0.56f; shirtB = 0.58f // Alpine teal sport-climbing tee
                pantR = 0.44f; pantG = 0.40f; pantB = 0.32f  // Classic khaki-ochre boulder pants
            }
            null -> {
                shirtR = if (baseShirtR + baseShirtG + baseShirtB > 0.35f) baseShirtR else 0.16f
                shirtG = if (baseShirtR + baseShirtG + baseShirtB > 0.35f) baseShirtG else 0.56f
                shirtB = if (baseShirtR + baseShirtG + baseShirtB > 0.35f) baseShirtB else 0.58f
                pantR = 0.43f; pantG = 0.40f; pantB = 0.33f  // Classic earthy boulder pants
            }
        }

        val torsoR = if (isSwimwear) skinR else shirtR
        val torsoG = if (isSwimwear) skinG else shirtG
        val torsoB = if (isSwimwear) skinB else shirtB
        val sleeveR = torsoR
        val sleeveG = torsoG
        val sleeveB = torsoB
        val bottomR = if (isSwimwear) shirtR else pantR
        val bottomG = if (isSwimwear) shirtG else pantG
        val bottomB = if (isSwimwear) shirtB else pantB

        // Bright downturn sport-climbing shoes with dark sticky rubber sole
        val shoeR = if (isSwimwear) skinR else 0.86f
        val shoeG = if (isSwimwear) skinG else 0.32f
        val shoeB = if (isSwimwear) skinB else 0.18f

        val adultAge = stage == LifeStage.TEEN_16 || stage == LifeStage.ADULT_PRO
        val idLower = characterId?.lowercase().orEmpty()
        val hasBeard = adultAge && (beardedIds.any { idLower.contains(it) })

        return OutfitPalette(
            skinR = skinR, skinG = skinG, skinB = skinB,
            hairR = hairR, hairG = hairG, hairB = hairB,
            shirtR = torsoR, shirtG = torsoG, shirtB = torsoB,
            sleeveR = sleeveR, sleeveG = sleeveG, sleeveB = sleeveB,
            pantR = bottomR, pantG = bottomG, pantB = bottomB,
            shoeR = shoeR, shoeG = shoeG, shoeB = shoeB,
            isProStage = isProStage,
            isChildStage = isChildStage,
            hasLongPants = hasLongPants,
            hasWaistBelt = hasWaistBelt,
            isSwimwear = isSwimwear,
            wearsHarness = wearsHarness,
            wearsHelmet = wearsHelmet,
            hasBeard = hasBeard
        )
    }

    /**
     * Renders the unified sculpted head, face details, layered hair cap, optional beard,
     * and optional slate-charcoal climbing helmet with chin straps.
     * [faceSignZ] = -1f when character faces the wall (-Z), +1f when facing the camera (+Z).
     */
    fun drawDetailedHead(
        meshes: CharacterMeshSet,
        headPos: Vec3,
        headMult: Float,
        faceSignZ: Float,
        palette: OutfitPalette,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit
    ) {
        val m = headMult
        val rotY = if (faceSignZ < 0f) 180f else 0f
        val sR = palette.skinR; val sG = palette.skinG; val sB = palette.skinB
        val hR = palette.hairR; val hG = palette.hairG; val hB = palette.hairB

        // 1. Unified sculpted head loft (chin, jaw, cheeks, brow, crown, nose wedge, ears)
        meshes.head?.let {
            drawMesh(it, headPos, m, m, m, rotY, sR, sG, sB, 0.68f)
        }

        // 2. Crisp stylized brows, eyes & mouth tucked cleanly onto sculpted face plane
        val fz = 0.098f * m * faceSignZ
        // Expressive dark eyebrows
        drawBox(headPos + Vec3(-0.035f * m, 0.034f * m, fz), 0.034f * m, 0.011f * m, 0.014f * m, hR * 0.88f, hG * 0.88f, hB * 0.88f, 0.88f)
        drawBox(headPos + Vec3( 0.035f * m, 0.034f * m, fz), 0.034f * m, 0.011f * m, 0.014f * m, hR * 0.88f, hG * 0.88f, hB * 0.88f, 0.88f)
        // Eye whites + dark pupils
        drawBox(headPos + Vec3(-0.035f * m, 0.014f * m, fz), 0.025f * m, 0.020f * m, 0.010f * m, 0.96f, 0.96f, 0.96f, 0.35f)
        drawBox(headPos + Vec3( 0.035f * m, 0.014f * m, fz), 0.025f * m, 0.020f * m, 0.010f * m, 0.96f, 0.96f, 0.96f, 0.35f)
        drawBox(headPos + Vec3(-0.033f * m, 0.014f * m, fz + 0.005f * m * faceSignZ), 0.014f * m, 0.016f * m, 0.006f * m, 0.10f, 0.10f, 0.12f, 0.25f)
        drawBox(headPos + Vec3( 0.033f * m, 0.014f * m, fz + 0.005f * m * faceSignZ), 0.014f * m, 0.016f * m, 0.006f * m, 0.10f, 0.10f, 0.12f, 0.25f)
        if (!palette.hasBeard) {
            drawBox(headPos + Vec3(0f, -0.056f * m, 0.088f * m * faceSignZ), 0.038f * m, 0.008f * m, 0.008f * m, sR * 0.62f, sG * 0.44f, sB * 0.40f, 0.78f)
        }

        // 3. Optional jaw-hugging sculpted beard & mustache (male TEEN_16 / ADULT_PRO)
        if (palette.hasBeard) {
            meshes.beard?.let {
                drawMesh(it, headPos, m, m, m, rotY, hR * 0.92f, hG * 0.92f, hB * 0.92f, 0.92f)
            }
        }

        // 4. Unified cohesive hair cap (nape, crown, bangs, sideburns, tufts)
        meshes.hair?.let {
            val hairScaleY = if (palette.wearsHelmet) m * 0.90f else m
            val hairScaleXZ = if (palette.wearsHelmet) m * 0.96f else m
            drawMesh(it, headPos, hairScaleXZ, hairScaleY, hairScaleXZ, rotY, hR, hG, hB, 0.88f)
        }

        // 5. Clean matte alpine sport-climbing helmet (bright chalk-white/ice-grey) + chin straps
        if (palette.wearsHelmet) {
            meshes.helmet?.let {
                drawMesh(it, headPos, m, m, m, rotY, 0.86f, 0.89f, 0.92f, 0.36f)
            }
            drawCyl(headPos + Vec3(-0.098f * m, 0.036f * m, 0f), headPos + Vec3(-0.044f * m, -0.090f * m, 0.040f * m * faceSignZ), 0.009f * m, 0.18f, 0.20f, 0.24f, 0.88f)
            drawCyl(headPos + Vec3( 0.098f * m, 0.036f * m, 0f), headPos + Vec3( 0.044f * m, -0.090f * m, 0.040f * m * faceSignZ), 0.009f * m, 0.18f, 0.20f, 0.24f, 0.88f)
        }
    }

    /**
     * Renders waist belt (Stage 2 CHILD_10 & up), climbing harness with brass buckle,
     * sculpted curved yellow/gold gear loops, and rear chalk bag.
     */
    fun drawHarnessDetails(
        meshes: CharacterMeshSet,
        pelvis: Vec3,
        hs: Float,
        muscle: Float,
        pelvisBulk: Float,
        bagSideZ: Float,
        palette: OutfitPalette,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawEllipsoid: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit
    ) {
        if (!palette.hasWaistBelt && !palette.wearsHarness) return
        val hW = 0.144f * muscle * pelvisBulk
        val beltColR = if (palette.wearsHarness) 0.11f else 0.24f
        val beltColG = if (palette.wearsHarness) 0.12f else 0.18f
        val beltColB = if (palette.wearsHarness) 0.14f else 0.14f
        // Padded waist belt wrapping hip cleanly
        drawBox(pelvis + Vec3(0f, 0.044f * hs, 0f), hW * 2.04f, 0.056f * pelvisBulk, 0.195f * muscle * pelvisBulk, beltColR, beltColG, beltColB, 0.90f)
        // Brass/gold front buckle
        drawBox(pelvis + Vec3(0f, 0.044f * hs, -bagSideZ * 0.105f * muscle * pelvisBulk), 0.052f * pelvisBulk, 0.048f * pelvisBulk, 0.026f * pelvisBulk, 0.92f, 0.74f, 0.20f, 0.24f)

        if (!palette.wearsHarness) return

        // Sculpted curved C-shaped yellow/gold gear loops hugging left & right hips
        val gR = if (palette.isProStage) 0.95f else 0.88f
        val gG = if (palette.isProStage) 0.76f else 0.68f
        val gB = if (palette.isProStage) 0.15f else 0.18f
        val loopScale = pelvisBulk * (0.94f + if (palette.isProStage) 0.14f else 0f)
        meshes.gearLoopL?.let {
            drawMesh(it, pelvis + Vec3(-hW * 0.98f, 0.028f * hs, 0f), loopScale, loopScale, loopScale, 0f, gR, gG, gB, 0.42f)
        }
        meshes.gearLoopR?.let {
            drawMesh(it, pelvis + Vec3( hW * 0.98f, 0.028f * hs, 0f), loopScale, loopScale, loopScale, 0f, gR, gG, gB, 0.42f)
        }

        // Chalk bag tucked on lower back
        val bagPos = pelvis + Vec3(0.025f * hs, -0.01f * hs, bagSideZ * 0.132f * muscle * pelvisBulk)
        drawCyl(bagPos + Vec3(0f, -0.064f * pelvisBulk, 0f), bagPos + Vec3(0f, 0.054f * pelvisBulk, 0f), 0.050f * pelvisBulk, 0.22f, 0.25f, 0.29f, 0.94f)
        drawEllipsoid(bagPos + Vec3(0f, 0.056f * pelvisBulk, 0f), 0.046f * pelvisBulk, 0.020f * pelvisBulk, 0.046f * pelvisBulk, 0.94f, 0.93f, 0.90f, 1.0f)
    }

    /**
     * Draws detailed alpine jacket high collar, shoulder/chest harness straps & compact pack (ADULT_PRO).
     */
    fun drawProJacketDetails(
        pelvis: Vec3,
        chest: Vec3,
        hs: Float,
        torsoBulk: Float,
        backSignZ: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit
    ) {
        // Dark charcoal high alpine collar
        drawCyl(chest + Vec3(0f, -0.01f * hs, 0f), chest + Vec3(0f, 0.088f * hs, 0f), 0.088f * torsoBulk, 0.15f, 0.17f, 0.20f, 0.88f)
        // Contrasting black shoulder/chest harness straps (both front & back)
        for (side in listOf(-1f, 1f)) {
            drawCyl(
                pelvis + Vec3(side * 0.090f * torsoBulk, 0.10f * hs, backSignZ * 0.092f * torsoBulk),
                chest + Vec3(side * 0.112f * torsoBulk, 0.02f * hs, backSignZ * 0.090f * torsoBulk),
                0.023f * torsoBulk, 0.13f, 0.14f, 0.17f, 0.86f
            )
            drawCyl(
                pelvis + Vec3(side * 0.090f * torsoBulk, 0.10f * hs, -backSignZ * 0.092f * torsoBulk),
                chest + Vec3(side * 0.112f * torsoBulk, 0.02f * hs, -backSignZ * 0.090f * torsoBulk),
                0.023f * torsoBulk, 0.13f, 0.14f, 0.17f, 0.86f
            )
        }
        // Horizontal chest strap across back & front
        drawBox(chest + Vec3(0f, -0.075f * hs, backSignZ * 0.096f * torsoBulk), 0.25f * torsoBulk, 0.032f * torsoBulk, 0.022f * torsoBulk, 0.13f, 0.14f, 0.17f, 0.86f)
        drawBox(chest + Vec3(0f, -0.075f * hs, -backSignZ * 0.096f * torsoBulk), 0.25f * torsoBulk, 0.032f * torsoBulk, 0.022f * torsoBulk, 0.13f, 0.14f, 0.17f, 0.86f)
        // Compact alpine daypack silhouette on back
        drawBox(pelvis + (chest - pelvis) * 0.60f + Vec3(0f, 0f, backSignZ * 0.118f * torsoBulk), 0.185f * torsoBulk, 0.23f * hs, 0.070f * torsoBulk, 0.17f, 0.19f, 0.22f, 0.90f)
    }

    /**
     * Renders a sculpted grabbing climbing hand (palm wedge, curled fingers, angled thumb).
     */
    fun drawHand(
        meshes: CharacterMeshSet,
        handPos: Vec3,
        pelvisBulk: Float,
        forwardSignZ: Float,
        r: Float, g: Float, b: Float,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        val rotY = if (forwardSignZ < 0f) 180f else 0f
        val hm = meshes.hand
        if (hm != null) {
            drawMesh(hm, handPos + Vec3(0f, -0.032f * pelvisBulk, 0f), pelvisBulk * 0.96f, pelvisBulk * 0.96f, pelvisBulk * 0.96f, rotY, r, g, b, 0.84f)
        } else {
            drawBox(handPos, 0.068f * pelvisBulk, 0.080f * pelvisBulk, 0.044f * pelvisBulk, r, g, b, 0.84f)
        }
    }

    /**
     * Renders a sculpted chunky hiking/climbing boot (ankle collar, sloped instep, rounded toe box + thick rubber lugged sole).
     */
    fun drawBoot(
        meshes: CharacterMeshSet,
        footPos: Vec3,
        pelvisBulk: Float,
        forwardSignZ: Float,
        palette: OutfitPalette,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        val rotY = if (forwardSignZ < 0f) 180f else 0f
        if (palette.isSwimwear) {
            drawBox(footPos + Vec3(0f, 0f, forwardSignZ * 0.04f * pelvisBulk), 0.078f * pelvisBulk, 0.050f * pelvisBulk, 0.15f * pelvisBulk, palette.skinR, palette.skinG, palette.skinB, 0.80f)
            return
        }
        val bu = meshes.bootUpper
        val bs = meshes.bootSole
        if (bu != null && bs != null) {
            drawMesh(bu, footPos, pelvisBulk, pelvisBulk, pelvisBulk, rotY, palette.shoeR, palette.shoeG, palette.shoeB, 0.72f)
            drawMesh(bs, footPos, pelvisBulk, pelvisBulk, pelvisBulk, rotY, 0.09f, 0.10f, 0.11f, 0.94f)
        } else {
            val fz = forwardSignZ * 0.042f * pelvisBulk
            drawBox(footPos + Vec3(0f, 0.008f * pelvisBulk, fz), 0.088f * pelvisBulk, 0.068f * pelvisBulk, 0.172f * pelvisBulk, palette.shoeR, palette.shoeG, palette.shoeB, 0.72f)
            drawBox(footPos + Vec3(0f, -0.028f * pelvisBulk, fz), 0.094f * pelvisBulk, 0.023f * pelvisBulk, 0.182f * pelvisBulk, 0.09f, 0.10f, 0.11f, 0.92f)
        }
    }
}
