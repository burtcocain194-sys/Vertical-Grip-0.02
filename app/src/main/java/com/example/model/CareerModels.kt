package com.example.model

enum class SkillType(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    AUSDAUER("Ausdauer", "AUS", "Längeres Durchhalten ohne Pumpen"),
    KRAFT("Kraft", "KRF", "Höhere Zugkraft & Muskelmasse"),
    GELENKIGKEIT("Gelenkigkeit", "GLK", "Größerer Bewegungsumfang & hohe Tritte"),
    MUT("Mut", "MUT", "Ruhiger Kopf in großen Höhen & Vorstieg"),
    BALANCE("Balance", "BAL", "Stabilere Körperspannung & Gleichgewicht"),
    GRIFFKRAFT("Griffkraft", "GRF", "Besserer Halt an kleinen Leisten"),
    KONZENTRATION("Konzentration", "KON", "Präzisere Züge & schnellere Reaktion"),
    GEWICHT("Gewicht", "GEW", "Beeinflusst die nötige Halte- & Zugkraft")
}

data class CharacterSkills(
    val ausdauer: Float = 18f,
    val kraft: Float = 18f,
    val gelenkigkeit: Float = 18f,
    val mut: Float = 18f,
    val balance: Float = 18f,
    val griffkraft: Float = 18f,
    val konzentration: Float = 18f,
    val gewicht: Float = 26f
) {
    operator fun get(skill: SkillType): Float = when (skill) {
        SkillType.AUSDAUER -> ausdauer
        SkillType.KRAFT -> kraft
        SkillType.GELENKIGKEIT -> gelenkigkeit
        SkillType.MUT -> mut
        SkillType.BALANCE -> balance
        SkillType.GRIFFKRAFT -> griffkraft
        SkillType.KONZENTRATION -> konzentration
        SkillType.GEWICHT -> gewicht
    }

    fun add(skill: SkillType, delta: Float): CharacterSkills = when (skill) {
        SkillType.AUSDAUER -> copy(ausdauer = (ausdauer + delta).coerceIn(5f, 100f))
        SkillType.KRAFT -> copy(kraft = (kraft + delta).coerceIn(5f, 100f))
        SkillType.GELENKIGKEIT -> copy(gelenkigkeit = (gelenkigkeit + delta).coerceIn(5f, 100f))
        SkillType.MUT -> copy(mut = (mut + delta).coerceIn(5f, 100f))
        SkillType.BALANCE -> copy(balance = (balance + delta).coerceIn(5f, 100f))
        SkillType.GRIFFKRAFT -> copy(griffkraft = (griffkraft + delta).coerceIn(5f, 100f))
        SkillType.KONZENTRATION -> copy(konzentration = (konzentration + delta).coerceIn(5f, 100f))
        SkillType.GEWICHT -> copy(gewicht = (gewicht + delta).coerceIn(10f, 100f))
    }

    fun addAll(delta: Float): CharacterSkills = copy(
        ausdauer = (ausdauer + delta).coerceIn(5f, 100f),
        kraft = (kraft + delta).coerceIn(5f, 100f),
        gelenkigkeit = (gelenkigkeit + delta).coerceIn(5f, 100f),
        mut = (mut + delta).coerceIn(5f, 100f),
        balance = (balance + delta).coerceIn(5f, 100f),
        griffkraft = (griffkraft + delta).coerceIn(5f, 100f),
        konzentration = (konzentration + delta).coerceIn(5f, 100f)
    )

    val average: Float
        get() = (ausdauer + kraft + gelenkigkeit + mut + balance + griffkraft + konzentration) / 7f

    val muscleFactor: Float
        get() = 0.78f + ((kraft + griffkraft) / 200f) * 0.72f

    /** Load factor scaling gravity/hold fatigue proportionally to body weight (0.72x light .. 1.44x heavy). */
    val weightLoadFactor: Float
        get() = (0.72f + (gewicht / 100f) * 0.72f).coerceIn(0.72f, 1.44f)
}

data class CharacterAppearance(
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    val hairR: Float,
    val hairG: Float,
    val hairB: Float,
    val shirtR: Float,
    val shirtG: Float,
    val shirtB: Float,
    val pantsR: Float,
    val pantsG: Float,
    val pantsB: Float,
    val shoeR: Float,
    val shoeG: Float,
    val shoeB: Float,
    val baseHeightFactor: Float = 1.0f,
    val accentHex: Long = 0xFFE86A33
)

enum class LifeStage(
    val ageYears: Int,
    val label: String,
    val heightScale: Float,
    val headScale: Float,
    val stageMuscleMult: Float,
    val wearsHelmet: Boolean,
    val wearsHarness: Boolean,
    val isSwimwear: Boolean
) {
    CHILD_6(6, "Kind · 6 Jahre", 0.64f, 1.32f, 0.72f, false, false, false),
    CHILD_10(10, "Kind · 10 Jahre", 0.78f, 1.16f, 0.82f, false, false, false),
    TEEN_16(16, "Jugendlich · 16 Jahre", 0.93f, 1.03f, 0.96f, false, true, false),
    ADULT_PRO(24, "Erwachsen / Profi", 1.06f, 0.92f, 1.22f, true, true, false)
}

data class CareerCharacter(
    val id: String,
    val name: String,
    val archetype: String,
    val bio: String,
    val baseSkills: CharacterSkills,
    val appearance: CharacterAppearance
)

enum class EnvironmentTheme {
    PLAYGROUND_PYRAMID,
    MEDITERRANEAN_COVE,
    INDOOR_GYM,
    INDOOR_LEAD_ARENA,
    OUTDOOR_CRAG
}

enum class LevelGoalMode {
    PLAYGROUND_TOP,
    COVE_WATER_JUMP,
    INDOOR_TOPROPE,
    LEAD_CLIPPING_TUTORIAL,
    LEAD_OUTDOOR_PRO,
    FREE_BOULDER
}

data class CareerLevelDef(
    val levelNumber: Int,
    val routeId: String,
    val title: String,
    val subtitle: String,
    val locationLabel: String,
    val lifeStage: LifeStage,
    val environment: EnvironmentTheme,
    val goalMode: LevelGoalMode,
    val hasRope: Boolean,
    val hasClippingUI: Boolean,
    val showClipTutorialOverlay: Boolean = false,
    val maxWaterFallHeight: Float? = null,
    val completionTitle: String,
    val completionMessage: String
)

data class CharacterVisualProfile(
    val characterId: String,
    val lifeStage: LifeStage,
    val appearance: CharacterAppearance,
    val muscleScale: Float,
    val heightScale: Float
) {
    companion object {
        fun from(character: CareerCharacter, stage: LifeStage, skills: CharacterSkills): CharacterVisualProfile {
            val combinedMuscle = (stage.stageMuscleMult * skills.muscleFactor).coerceIn(0.62f, 1.48f)
            val finalHeight = (stage.heightScale * character.appearance.baseHeightFactor).coerceIn(0.58f, 1.14f)
            return CharacterVisualProfile(
                characterId = character.id,
                lifeStage = stage,
                appearance = character.appearance,
                muscleScale = combinedMuscle,
                heightScale = finalHeight
            )
        }
    }
}

object CareerCatalog {
    val characters: List<CareerCharacter> = listOf(
        CareerCharacter(
            id = "lina",
            name = "Lina",
            archetype = "Allrounderin",
            bio = "Beweglich und sicher auf jeder Wand.",
            baseSkills = CharacterSkills(ausdauer = 17f, kraft = 13f, gelenkigkeit = 25f, mut = 15f, balance = 24f, griffkraft = 14f, konzentration = 19f, gewicht = 26f),
            appearance = CharacterAppearance(0.86f, 0.68f, 0.56f, 0.45f, 0.28f, 0.14f, 0.18f, 0.58f, 0.62f, 0.18f, 0.22f, 0.27f, 0.90f, 0.36f, 0.20f, 0.98f, 0xFF2E949E)
        ),
        CareerCharacter(
            id = "ben",
            name = "Ben",
            archetype = "Krafttalent",
            bio = "Starke Unterarme, liebt steile Züge.",
            baseSkills = CharacterSkills(ausdauer = 16f, kraft = 26f, gelenkigkeit = 12f, mut = 22f, balance = 14f, griffkraft = 25f, konzentration = 13f, gewicht = 48f),
            appearance = CharacterAppearance(0.82f, 0.63f, 0.50f, 0.22f, 0.16f, 0.11f, 0.80f, 0.30f, 0.18f, 0.20f, 0.24f, 0.22f, 0.88f, 0.72f, 0.20f, 1.03f, 0xFFCC4D2E)
        ),
        CareerCharacter(
            id = "mila",
            name = "Mila",
            archetype = "Ausdauerwunder",
            bio = "Klettert lange Routen mit ruhigem Kopf.",
            baseSkills = CharacterSkills(ausdauer = 27f, kraft = 14f, gelenkigkeit = 19f, mut = 14f, balance = 19f, griffkraft = 16f, konzentration = 24f, gewicht = 22f),
            appearance = CharacterAppearance(0.76f, 0.54f, 0.40f, 0.12f, 0.09f, 0.08f, 0.26f, 0.52f, 0.32f, 0.17f, 0.19f, 0.24f, 0.84f, 0.34f, 0.42f, 0.97f, 0xFF428552)
        ),
        CareerCharacter(
            id = "noah",
            name = "Noah",
            archetype = "Dynamiker",
            bio = "Mutig bei weiten Sprüngen und Vorstieg.",
            baseSkills = CharacterSkills(ausdauer = 15f, kraft = 23f, gelenkigkeit = 16f, mut = 27f, balance = 16f, griffkraft = 19f, konzentration = 12f, gewicht = 44f),
            appearance = CharacterAppearance(0.62f, 0.42f, 0.30f, 0.10f, 0.08f, 0.07f, 0.88f, 0.64f, 0.18f, 0.18f, 0.20f, 0.26f, 0.20f, 0.68f, 0.82f, 1.04f, 0xFFE0A32E)
        ),
        CareerCharacter(
            id = "sofia",
            name = "Sofia",
            archetype = "Technikerin",
            bio = "Präzise Fußarbeit und feine Balance.",
            baseSkills = CharacterSkills(ausdauer = 16f, kraft = 12f, gelenkigkeit = 26f, mut = 16f, balance = 27f, griffkraft = 15f, konzentration = 21f, gewicht = 20f),
            appearance = CharacterAppearance(0.88f, 0.72f, 0.60f, 0.68f, 0.50f, 0.24f, 0.58f, 0.26f, 0.42f, 0.22f, 0.24f, 0.28f, 0.92f, 0.42f, 0.26f, 0.96f, 0xFF94426B)
        ),
        CareerCharacter(
            id = "tim",
            name = "Tim",
            archetype = "Fokussierer",
            bio = "Analysiert jeden Griff und bleibt ruhig.",
            baseSkills = CharacterSkills(ausdauer = 22f, kraft = 15f, gelenkigkeit = 15f, mut = 18f, balance = 17f, griffkraft = 18f, konzentration = 28f, gewicht = 36f),
            appearance = CharacterAppearance(0.84f, 0.65f, 0.52f, 0.34f, 0.22f, 0.13f, 0.20f, 0.38f, 0.66f, 0.20f, 0.20f, 0.22f, 0.90f, 0.36f, 0.18f, 1.01f, 0xFF3361A8)
        )
    )

    fun characterById(id: String): CareerCharacter =
        characters.firstOrNull { it.id == id } ?: characters.first()

    val levels: List<CareerLevelDef> = listOf(
        CareerLevelDef(
            levelNumber = 1,
            routeId = "karriere_l1_spielplatz",
            title = "Spielplatz-Pyramide",
            subtitle = "Lerne Hände & Füße im Klettergerüst",
            locationLabel = "Spielplatz · 6 Jahre",
            lifeStage = LifeStage.CHILD_6,
            environment = EnvironmentTheme.PLAYGROUND_PYRAMID,
            goalMode = LevelGoalMode.PLAYGROUND_TOP,
            hasRope = false,
            hasClippingUI = false,
            completionTitle = "Eltern-Lob!",
            completionMessage = "„Super geklettert! Du hast das ganze Gerüst ganz allein geschafft — Mama und Papa sind riesig stolz auf dich!“"
        ),
        CareerLevelDef(
            levelNumber = 2,
            routeId = "karriere_l2_bucht",
            title = "Griechische Bucht",
            subtitle = "Lange Querung über dem Meer · hoch bis aufs Felsplateau",
            locationLabel = "Mittelmeer · 10 Jahre",
            lifeStage = LifeStage.CHILD_10,
            environment = EnvironmentTheme.MEDITERRANEAN_COVE,
            goalMode = LevelGoalMode.COVE_WATER_JUMP,
            hasRope = false,
            hasClippingUI = false,
            maxWaterFallHeight = 2.4f,
            completionTitle = "Platsch! Perfekter Sprung!",
            completionMessage = "Du stehst stolz ganz oben auf dem Felsplateau, jubelst und springst glücklich ins türkise Meer!"
        ),
        CareerLevelDef(
            levelNumber = 3,
            routeId = "karriere_l3_halle_top",
            title = "Kletterhalle Top-Rope",
            subtitle = "Aufsteigende Schwierigkeit ohne Klippen",
            locationLabel = "Indoor-Halle · 16 Jahre",
            lifeStage = LifeStage.TEEN_16,
            environment = EnvironmentTheme.INDOOR_GYM,
            goalMode = LevelGoalMode.INDOOR_TOPROPE,
            hasRope = true,
            hasClippingUI = false,
            completionTitle = "Top-Rope gemeistert!",
            completionMessage = "Starke Leistung in der Halle! Du bist bereit für dein erstes Vorstieg-Training."
        ),
        CareerLevelDef(
            levelNumber = 4,
            routeId = "karriere_l4_halle_vorstieg",
            title = "Halle Vorstieg",
            subtitle = "Einführung ins Seil-Klippen per Bogenbewegung",
            locationLabel = "Vorstieg Arena · 16 Jahre",
            lifeStage = LifeStage.TEEN_16,
            environment = EnvironmentTheme.INDOOR_LEAD_ARENA,
            goalMode = LevelGoalMode.LEAD_CLIPPING_TUTORIAL,
            hasRope = true,
            hasClippingUI = true,
            showClipTutorialOverlay = true,
            completionTitle = "Vorstieg-Schein geschafft!",
            completionMessage = "Du hast jede Exe sauber im Bogen geklippt. Jetzt wartet der echte Kletterfels draußen!"
        ),
        CareerLevelDef(
            levelNumber = 5,
            routeId = "karriere_l5_fels_pro",
            title = "Outdoor Kletterfels",
            subtitle = "Echter Vorstieg am Fels als Profi",
            locationLabel = "Kalkstein-Wand · Profi",
            lifeStage = LifeStage.ADULT_PRO,
            environment = EnvironmentTheme.OUTDOOR_CRAG,
            goalMode = LevelGoalMode.LEAD_OUTDOOR_PRO,
            hasRope = true,
            hasClippingUI = true,
            completionTitle = "Fels-Gipfel bezwungen!",
            completionMessage = "Großartige Begehung am echten Fels! Deine Karriere als Sportkletter-Profi ist auf dem Höhepunkt."
        )
    )

    fun levelByNumber(num: Int): CareerLevelDef =
        levels.firstOrNull { it.levelNumber == num } ?: levels.first()

    fun levelByRouteId(routeId: String): CareerLevelDef? =
        levels.firstOrNull { it.routeId == routeId }
}
