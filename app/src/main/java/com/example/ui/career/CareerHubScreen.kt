package com.example.ui.career

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CareerCharacterEntity
import com.example.model.CareerCatalog
import com.example.model.CareerCharacter
import com.example.model.CareerLevelDef
import com.example.model.CharacterSkills
import com.example.model.CharacterVisualProfile
import com.example.model.FeatureFlags
import com.example.model.LifeStage
import com.example.model.SkillType
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import kotlin.math.roundToInt

@Composable
fun CareerHubScreen(
    selectedCharacterId: String,
    careerEntities: Map<String, CareerCharacterEntity>,
    trainingBanner: String?,
    onSelectCharacter: (String) -> Unit,
    onStartCareerLevel: (Int, String?) -> Unit,
    onOpenIndoorHallPicker: (Int) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenTrainingLobby: () -> Unit,
    onOpenFreeRoutes: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val activeChar = CareerCatalog.characterById(selectedCharacterId)
    val entity = careerEntities[selectedCharacterId]
    val skills = entity?.toSkills() ?: activeChar.baseSkills
    val unlockedLevel = entity?.unlockedLevel ?: 1
    val completedLevels = entity?.completedLevels ?: 0
    val belayExamPassed = entity?.belayExamPassed ?: false
    val leadClipExamPassed = entity?.leadClipExamPassed ?: false
    val vorstiegUnlocked = (entity?.vorstiegUnlocked ?: false) || (belayExamPassed && leadClipExamPassed)

    val currentStage = when {
        unlockedLevel <= 1 -> LifeStage.CHILD_6
        unlockedLevel == 2 -> LifeStage.CHILD_10
        unlockedLevel <= 4 -> LifeStage.TEEN_16
        else -> LifeStage.ADULT_PRO
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.img_crag_hero),
                    contentDescription = "Felsgriff Karriere",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.25f), SlateDeep.copy(alpha = 0.94f))
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "FELSGRIFF",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = ChalkWhite
                    )
                    IconButton(onClick = onOpenGuide, modifier = Modifier.testTag("career_guide_button")) {
                        Icon(Icons.Filled.HelpOutline, "Anleitung", tint = ChalkWhite)
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = CarabinerGold) {
                        Text(
                            text = "KARRIEREMODUS · ${currentStage.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SlateDeep,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Vom Spielplatz bis zum Outdoor-Profi",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChalkWhite
                    )
                }
            }
        }

        // Training XP Banner if returned from minigame
        if (trainingBanner != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GripExcellent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, GripExcellent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clickable(onClick = onDismissBanner)
                ) {
                    Text(
                        text = trainingBanner,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = GripExcellent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // 6-Character Selector Row
        item {
            Text(
                text = "CHARAKTER WÄHLEN (6)",
                style = MaterialTheme.typography.labelLarge,
                color = SandMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(CareerCatalog.characters, key = { it.id }) { character ->
                    CharacterPillCard(
                        character = character,
                        selected = character.id == selectedCharacterId,
                        avgSkill = (careerEntities[character.id]?.toSkills() ?: character.baseSkills).average,
                        onClick = { onSelectCharacter(character.id) }
                    )
                }
            }
        }

        // Active Character 7-Skill Panel
        item {
            CharacterSkillsCard(
                character = activeChar,
                stage = currentStage,
                skills = skills,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        // Quick Actions: Training Lobby, Lizenzen & Free Outdoor Routes
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Button(
                    onClick = onOpenTrainingLobby,
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("open_training_lobby_button")
                ) {
                    Icon(Icons.Filled.FitnessCenter, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Training", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenLicenses,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (vorstiegUnlocked) GripExcellent else CarabinerGold),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("open_licenses_button")
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        null,
                        tint = if (vorstiegUnlocked) GripExcellent else CarabinerGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Lizenzen",
                        color = if (vorstiegUnlocked) GripExcellent else CarabinerGold,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = onOpenFreeRoutes,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("open_free_routes_button")
                ) {
                    Icon(Icons.Filled.Terrain, null, tint = ChalkWhite, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Kletterplätze", color = ChalkWhite, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // 5 Career Story Levels
        item {
            Text(
                text = "KARRIERE-LEVEL",
                style = MaterialTheme.typography.labelLarge,
                color = SandMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
            )
        }

        items(CareerCatalog.levels, key = { it.levelNumber }) { lvl ->
            val unlockedByProgress = FeatureFlags.UNLOCK_ALL_FOR_TESTING || (lvl.levelNumber <= unlockedLevel)
            val needsBelayExam = !FeatureFlags.UNLOCK_ALL_FOR_TESTING && (
                (lvl.levelNumber == 4 && unlockedByProgress && !belayExamPassed) ||
                    (lvl.levelNumber == 5 && unlockedByProgress && !vorstiegUnlocked)
                )
            val completed = lvl.levelNumber <= completedLevels
            CareerLevelCard(
                level = lvl,
                unlocked = unlockedByProgress,
                needsBelayExam = needsBelayExam,
                completed = completed,
                onClick = {
                    when {
                        needsBelayExam -> onOpenLicenses()
                        lvl.levelNumber == 3 || lvl.levelNumber == 4 -> onOpenIndoorHallPicker(lvl.levelNumber)
                        else -> onStartCareerLevel(lvl.levelNumber, null)
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun CharacterPillCard(
    character: CareerCharacter,
    selected: Boolean,
    avgSkill: Float,
    onClick: () -> Unit
) {
    val accent = Color(character.appearance.accentHex)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) SlateSurface else SlateCard,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) CarabinerGold else SlateBorder),
        modifier = Modifier
            .width(102.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("character_card_${character.id}")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.90f))
            ) {
                Text(
                    text = character.name.take(1),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = ChalkWhite
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(character.name, style = MaterialTheme.typography.labelLarge, color = ChalkWhite)
            Text(
                text = "Ø ${avgSkill.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) CarabinerGold else SandMuted
            )
        }
    }
}

@Composable
private fun CharacterSkillsCard(
    character: CareerCharacter,
    stage: LifeStage,
    skills: CharacterSkills,
    modifier: Modifier = Modifier
) {
    val profile = CharacterVisualProfile.from(character, stage, skills)
    val heightCm = (profile.heightScale * 176f).roundToInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Live character figure preview reacting to Age, Height & Muscle Mass!
                CharacterGrowthPreview(
                    profile = profile,
                    modifier = Modifier
                        .size(width = 86.dp, height = 114.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateDeep)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${character.name} · ${character.archetype}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ChalkWhite
                    )
                    Text(character.bio, style = MaterialTheme.typography.labelSmall, color = SandMuted)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(7.dp), color = SlateDeep) {
                            Text(
                                text = "$heightCm cm",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(7.dp), color = SlateDeep) {
                            Text(
                                text = "Muskel ${(profile.muscleScale * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CarabinerGold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    // Non-selectable live career age badge automatically driven by career progress
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CarabinerGold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("career_stage_readonly_badge")
                    ) {
                        Text(
                            text = "Alter: ${stage.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CarabinerGold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            val rows = SkillType.entries.chunked(2)
            for (pair in rows) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    for (skill in pair) {
                        val value = skills[skill]
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(skill.displayName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = SandMuted)
                                Text("${value.roundToInt()}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = ChalkWhite)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            LinearProgressIndicator(
                                progress = { (value / 100f).coerceIn(0f, 1f) },
                                color = when {
                                    value >= 60f -> GripExcellent
                                    value >= 35f -> CarabinerGold
                                    else -> GripModerate
                                },
                                trackColor = SlateDeep,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CharacterGrowthPreview(
    profile: CharacterVisualProfile,
    modifier: Modifier = Modifier
) {
    val app = profile.appearance
    val stage = profile.lifeStage
    val hs = profile.heightScale.coerceIn(0.58f, 1.14f)
    val muscle = profile.muscleScale.coerceIn(0.62f, 1.48f)

    val skin = Color(app.skinR, app.skinG, app.skinB)
    val hair = Color(app.hairR, app.hairG, app.hairB)
    val stageShirt = when (stage) {
        LifeStage.CHILD_6 -> Color(0xFF388E3C)
        LifeStage.CHILD_10 -> Color(0xFF2E70C7)
        LifeStage.ADULT_PRO -> Color(0xFFE06B24)
        else -> Color(app.shirtR, app.shirtG, app.shirtB)
    }
    val shirt = if (stage.isSwimwear) skin else stageShirt
    val pants = if (stage.isSwimwear) stageShirt else Color(0xFF343840)
    val shoe = if (stage.isSwimwear) skin else Color(app.shoeR, app.shoeG, app.shoeB)

    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val groundY = size.height * 0.90f
        // Subtle height ruler ticks on the right edge
        for (tick in 1..4) {
            val ty = groundY - size.height * 0.18f * tick
            drawLine(
                color = Color.White.copy(alpha = 0.12f),
                start = Offset(size.width * 0.80f, ty),
                end = Offset(size.width * 0.93f, ty),
                strokeWidth = 2f
            )
        }
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(size.width * 0.14f, groundY),
            end = Offset(size.width * 0.86f, groundY),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )

        val figH = size.height * 0.72f * (hs / 1.06f)
        val limbBulk = (0.58f + muscle * 0.42f) * (0.72f + hs * 0.28f)
        val shoulderW = figH * 0.34f * (0.64f + muscle * 0.38f)
        val hipW = figH * 0.23f * (0.74f + muscle * 0.24f)
        val headR = figH * 0.115f * stage.headScale

        val footY = groundY - 2f
        val hipY = footY - figH * 0.44f
        val shoulderY = hipY - figH * 0.30f
        val headY = shoulderY - headR * 1.15f

        val legStroke = 6.5f * limbBulk
        val armStroke = 5.4f * limbBulk
        val legSep = hipW * 0.55f

        // Legs (thigh + calf)
        drawLine(pants, Offset(cx - legSep, hipY), Offset(cx - legSep * 1.15f, footY - 4f), legStroke, StrokeCap.Round)
        drawLine(pants, Offset(cx + legSep, hipY), Offset(cx + legSep * 1.15f, footY - 4f), legStroke, StrokeCap.Round)
        // Shoes / bare feet
        drawCircle(shoe, legStroke * 0.65f, Offset(cx - legSep * 1.18f, footY - 2f))
        drawCircle(shoe, legStroke * 0.65f, Offset(cx + legSep * 1.18f, footY - 2f))

        // Arms (slight athletic flex showing biceps/forearms!)
        val elbowY = shoulderY + figH * 0.16f
        val handY = hipY + figH * 0.04f
        val sleeveColor = if (stage.isSwimwear) skin else shirt
        drawLine(sleeveColor, Offset(cx - shoulderW * 0.52f, shoulderY + 3f), Offset(cx - shoulderW * 0.72f, elbowY), armStroke * 1.08f, StrokeCap.Round)
        drawLine(skin, Offset(cx - shoulderW * 0.72f, elbowY), Offset(cx - shoulderW * 0.60f, handY), armStroke * 0.90f, StrokeCap.Round)
        drawLine(sleeveColor, Offset(cx + shoulderW * 0.52f, shoulderY + 3f), Offset(cx + shoulderW * 0.72f, elbowY), armStroke * 1.08f, StrokeCap.Round)
        drawLine(skin, Offset(cx + shoulderW * 0.72f, elbowY), Offset(cx + shoulderW * 0.60f, handY), armStroke * 0.90f, StrokeCap.Round)

        // Torso
        drawRoundRect(
            color = shirt,
            topLeft = Offset(cx - shoulderW * 0.5f, shoulderY),
            size = Size(shoulderW, (hipY - shoulderY) * 1.06f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Swim trunks / climbing shorts band
        drawRoundRect(
            color = pants,
            topLeft = Offset(cx - hipW * 0.56f, hipY - 5f),
            size = Size(hipW * 1.12f, figH * 0.11f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        // Climbing Harness (Teen 16 & Pro)
        if (stage.wearsHarness) {
            drawRect(
                color = Color(0xFF1A1E24),
                topLeft = Offset(cx - hipW * 0.60f, hipY - 6f),
                size = Size(hipW * 1.20f, 6f)
            )
            drawCircle(CarabinerGold, 3.5f, Offset(cx, hipY - 3f))
        }

        // Head, hair & optional alpine helmet (Pro)
        drawCircle(skin, headR, Offset(cx, headY))
        drawArc(
            color = hair,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - headR * 1.03f, headY - headR * 1.06f),
            size = Size(headR * 2.06f, headR * 1.55f)
        )
        if (stage.wearsHelmet) {
            drawArc(
                color = Color(0xFFECEEE8),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headR * 1.18f, headY - headR * 1.22f),
                size = Size(headR * 2.36f, headR * 1.65f)
            )
            drawLine(
                color = SafetyOrange,
                start = Offset(cx, headY - headR * 1.20f),
                end = Offset(cx, headY - headR * 0.48f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }
}


@Composable
private fun CareerLevelCard(
    level: CareerLevelDef,
    unlocked: Boolean,
    needsBelayExam: Boolean,
    completed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) SlateCard else SlateCard.copy(alpha = 0.50f),
        border = BorderStroke(
            1.dp,
            when {
                completed -> GripExcellent.copy(alpha = 0.7f)
                needsBelayExam -> CarabinerGold.copy(alpha = 0.85f)
                unlocked -> SlateBorder
                else -> SlateBorder.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = unlocked, onClick = onClick)
            .testTag("career_level_${level.levelNumber}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            completed -> GripExcellent.copy(alpha = 0.22f)
                            needsBelayExam -> CarabinerGold.copy(alpha = 0.20f)
                            unlocked -> SafetyOrange.copy(alpha = 0.20f)
                            else -> SlateDeep
                        }
                    )
            ) {
                if (completed) {
                    Icon(Icons.Filled.CheckCircle, null, tint = GripExcellent)
                } else if (!unlocked || needsBelayExam) {
                    Icon(Icons.Filled.Lock, null, tint = if (needsBelayExam) CarabinerGold else SandMuted)
                } else {
                    Text(
                        text = "L${level.levelNumber}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SafetyOrange
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(level.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = if (unlocked) ChalkWhite else SandMuted)
                Text(
                    text = if (needsBelayExam) "Vorstiegschein erforderlich!" else level.locationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = CarabinerGold
                )
                Text(
                    text = if (needsBelayExam) "Tippen zum Öffnen von Lizenzen & Prüfungen" else level.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = SandMuted
                )
            }
            if (unlocked) {
                Icon(Icons.Filled.PlayArrow, "Starten", tint = if (needsBelayExam) CarabinerGold else ChalkWhite)
            }
        }
    }
}
