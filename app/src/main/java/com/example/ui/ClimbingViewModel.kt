package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CareerCharacterEntity
import com.example.data.CareerRepository
import com.example.data.IndoorRoutes
import com.example.data.RouteCatalog
import com.example.data.RouteProgressRepository
import com.example.data.RouteRecord
import com.example.engine.ClimbingPhysicsEngine
import com.example.engine3d.EnvironmentRenderer
import com.example.engine3d.GripMapStorage
import com.example.engine3d.RockSurfaceField
import com.example.model.CareerCatalog
import com.example.model.CareerLevelDef
import com.example.model.CharacterSkills
import com.example.model.CharacterVisualProfile
import com.example.model.ClimbingEvent
import com.example.model.ClimbingRoute
import com.example.model.EnvironmentTheme
import com.example.model.FeatureFlags
import com.example.model.LifeStage
import com.example.model.LimbType
import com.example.model.PhysicsSnapshot
import com.example.model.SkillType
import com.example.model.Vec2
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object CareerHub : AppScreen
    data object Licenses : AppScreen
    data object RouteMenu : AppScreen
    data object TrainingLobby : AppScreen
    data object TrainingSlackline : AppScreen
    data object TrainingReaction : AppScreen
    data object TrainingTreadmill : AppScreen
    data object TrainingLeadBelay : AppScreen
    data class IndoorHallPicker(
        val levelNumber: Int? = null,
        val isBoulder: Boolean = false
    ) : AppScreen
    data class Climbing(
        val routeId: String,
        val careerLevelNumber: Int? = null,
        val isBoulderTraining: Boolean = false,
        val indoorRouteId: String? = null
    ) : AppScreen
}

class ClimbingViewModel(
    private val repository: RouteProgressRepository,
    private val careerRepository: CareerRepository,
    private val gripMapStorage: GripMapStorage? = null
) : ViewModel() {

    val routes: List<ClimbingRoute> = RouteCatalog.allRoutes

    val routeRecords: StateFlow<Map<String, RouteRecord>> = repository.allRecords
        .map { list -> list.associateBy { it.routeId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val careerEntities: StateFlow<Map<String, CareerCharacterEntity>> = careerRepository.allCharacters
        .map { list -> list.associateBy { it.characterId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _selectedCharacterId = MutableStateFlow(CareerCatalog.characters.first().id)
    val selectedCharacterId: StateFlow<String> = _selectedCharacterId.asStateFlow()

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.CareerHub)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _showGuide = MutableStateFlow(false)
    val showGuide: StateFlow<Boolean> = _showGuide.asStateFlow()

    private val _showFirstTip = MutableStateFlow(true)
    val showFirstTip: StateFlow<Boolean> = _showFirstTip.asStateFlow()

    private val _isNewBest = MutableStateFlow(false)
    val isNewBest: StateFlow<Boolean> = _isNewBest.asStateFlow()

    private val _activeCareerLevel = MutableStateFlow<CareerLevelDef?>(null)
    val activeCareerLevel: StateFlow<CareerLevelDef?> = _activeCareerLevel.asStateFlow()

    private val _activeVisualProfile = MutableStateFlow<CharacterVisualProfile?>(null)
    val activeVisualProfile: StateFlow<CharacterVisualProfile?> = _activeVisualProfile.asStateFlow()

    private val _showGripHeatmap = MutableStateFlow(false)
    val showGripHeatmap: StateFlow<Boolean> = _showGripHeatmap.asStateFlow()

    // Smooth continuous touch-drag camera orbit angles (Yaw: -72..72 deg, Pitch: -35..42 deg)
    private val _orbitYawDeg = MutableStateFlow(0f)
    val orbitYawDeg: StateFlow<Float> = _orbitYawDeg.asStateFlow()

    private val _orbitPitchDeg = MutableStateFlow(0f)
    val orbitPitchDeg: StateFlow<Float> = _orbitPitchDeg.asStateFlow()

    private val _lastTrainingBanner = MutableStateFlow<String?>(null)
    val lastTrainingBanner: StateFlow<String?> = _lastTrainingBanner.asStateFlow()

    private var engine = ClimbingPhysicsEngine(routes.first())

    private val _surfaceField = MutableStateFlow(engine.rockSurface)
    val surfaceField: StateFlow<RockSurfaceField> = _surfaceField.asStateFlow()

    private val _snapshot = MutableStateFlow(engine.snapshot())
    val snapshot: StateFlow<PhysicsSnapshot> = _snapshot.asStateFlow()

    private val _events = MutableSharedFlow<ClimbingEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ClimbingEvent> = _events.asSharedFlow()

    private var summitSavedForRun = false

    fun currentSkills(charId: String = _selectedCharacterId.value): CharacterSkills {
        val entity = careerEntities.value[charId]
        return entity?.toSkills() ?: CareerCatalog.characterById(charId).baseSkills
    }

    fun currentUnlockedLevel(charId: String = _selectedCharacterId.value): Int {
        return careerEntities.value[charId]?.unlockedLevel ?: 1
    }

    fun currentCompletedLevels(charId: String = _selectedCharacterId.value): Int {
        return careerEntities.value[charId]?.completedLevels ?: 0
    }

    fun isVorstiegUnlocked(charId: String = _selectedCharacterId.value): Boolean {
        if (FeatureFlags.UNLOCK_ALL_FOR_TESTING) return true
        val e = careerEntities.value[charId] ?: return false
        return e.vorstiegUnlocked || (e.belayExamPassed && e.leadClipExamPassed)
    }

    fun isBelayExamPassed(charId: String = _selectedCharacterId.value): Boolean =
        FeatureFlags.UNLOCK_ALL_FOR_TESTING || (careerEntities.value[charId]?.belayExamPassed ?: false)

    fun isLeadClipExamPassed(charId: String = _selectedCharacterId.value): Boolean =
        careerEntities.value[charId]?.leadClipExamPassed ?: false

    fun markBelayExamPassedForActive() {
        val charId = _selectedCharacterId.value
        viewModelScope.launch {
            careerRepository.markBelayExamPassed(charId)
        }
        _lastTrainingBanner.value = "Prüfung 1 bestanden: Sicherung (Mammut Smart)! Starte jetzt Prüfung 2."
    }

    fun unlockVorstiegForActive() = markBelayExamPassedForActive()

    fun selectCharacter(characterId: String) {
        _selectedCharacterId.value = characterId
        viewModelScope.launch {
            careerRepository.selectCharacter(characterId)
        }
    }

    fun openRouteMenu() {
        _screen.value = AppScreen.RouteMenu
    }

    fun openCareerHub() {
        _activeCareerLevel.value = null
        _screen.value = AppScreen.CareerHub
    }

    fun openLicenses() {
        _screen.value = AppScreen.Licenses
    }

    fun launchLeadClipExam() {
        if (!FeatureFlags.UNLOCK_ALL_FOR_TESTING && !isBelayExamPassed()) {
            _lastTrainingBanner.value = "Absolviere zuerst Prüfung 1 (Sichern mit dem Mammut Smart)!"
            _screen.value = AppScreen.Licenses
            return
        }
        startCareerLevel(4, "green")
    }

    fun openTrainingLobby() {
        _screen.value = AppScreen.TrainingLobby
    }

    fun openTrainingMinigame(target: AppScreen) {
        _lastTrainingBanner.value = null
        _screen.value = target
    }

    fun openIndoorHallPicker(levelNumber: Int?, isBoulder: Boolean = false) {
        _lastTrainingBanner.value = null
        _screen.value = AppScreen.IndoorHallPicker(levelNumber = levelNumber, isBoulder = isBoulder)
    }

    fun dismissTrainingBanner() {
        _lastTrainingBanner.value = null
    }

    fun recordTrainingSkillGain(skill: SkillType, amount: Float, label: String) {
        val charId = _selectedCharacterId.value
        val clamped = amount.coerceAtLeast(0f)
        if (clamped <= 0f) {
            _lastTrainingBanner.value = label
            return
        }
        viewModelScope.launch {
            careerRepository.applySkillGain(charId, skill, clamped)
        }
        _lastTrainingBanner.value = "$label (+${"%.1f".format(clamped)} ${skill.displayName})"
    }

    fun startCareerLevel(levelNumber: Int, indoorRouteId: String? = null) {
        val def = CareerCatalog.levelByNumber(levelNumber)
        val baseRoute = RouteCatalog.getRoute(def.routeId)
        val isIndoor = EnvironmentRenderer.isIndoor(def.environment)
        val chosenIndoorId = if (isIndoor) (indoorRouteId ?: "green") else null
        val route = if (chosenIndoorId != null) {
            val indoorDef = IndoorRoutes.byId(chosenIndoorId)
            val laneX = indoorDef.startCenterX
            baseRoute.copy(
                holds = IndoorRoutes.buildHoldsForHeight(indoorDef, baseRoute.heightMeters),
                bolts = baseRoute.bolts.map { it.copy(x = laneX) }
            )
        } else baseRoute

        val char = CareerCatalog.characterById(_selectedCharacterId.value)
        val skills = currentSkills(char.id)
        val visual = CharacterVisualProfile.from(char, def.lifeStage, skills)

        val field = RockSurfaceField(route)
        summitSavedForRun = false
        _isNewBest.value = false
        _showFirstTip.value = true
        _orbitYawDeg.value = 0f
        _orbitPitchDeg.value = 0f
        _activeCareerLevel.value = def
        _activeVisualProfile.value = visual

        engine.reset(
            newRoute = route,
            existingSurface = field,
            environment = def.environment,
            hasRope = def.hasRope,
            hasClippingUI = def.hasClippingUI,
            showClipTutorialOverlay = def.showClipTutorialOverlay,
            skills = skills,
            heightScale = visual.heightScale,
            isTopRope = (def.goalMode == com.example.model.LevelGoalMode.INDOOR_TOPROPE),
            activeIndoorRouteId = chosenIndoorId
        )
        _surfaceField.value = field
        _snapshot.value = engine.snapshot()
        _screen.value = AppScreen.Climbing(route.id, careerLevelNumber = def.levelNumber, indoorRouteId = chosenIndoorId)
    }

    fun startBoulderTraining(indoor: Boolean, indoorRouteId: String? = null) {
        val routeId = if (indoor) "boulder_indoor" else "boulder_outdoor"
        val env = if (indoor) EnvironmentTheme.INDOOR_GYM else EnvironmentTheme.OUTDOOR_CRAG
        val baseRoute = RouteCatalog.getRoute(routeId)
        val chosenIndoorId = if (indoor) (indoorRouteId ?: "green") else null
        val route = if (chosenIndoorId != null) {
            val indoorDef = IndoorRoutes.byId(chosenIndoorId)
            val laneX = indoorDef.startCenterX
            baseRoute.copy(
                holds = IndoorRoutes.buildHoldsForHeight(indoorDef, baseRoute.heightMeters),
                bolts = baseRoute.bolts.map { it.copy(x = laneX) }
            )
        } else baseRoute

        val char = CareerCatalog.characterById(_selectedCharacterId.value)
        val skills = currentSkills(char.id)
        val stage = if (currentUnlockedLevel(char.id) >= 5) LifeStage.ADULT_PRO else LifeStage.TEEN_16
        val visual = CharacterVisualProfile.from(char, stage, skills)

        val field = RockSurfaceField(route)
        summitSavedForRun = false
        _isNewBest.value = false
        _showFirstTip.value = false
        _orbitYawDeg.value = 0f
        _orbitPitchDeg.value = 0f
        _activeCareerLevel.value = null
        _activeVisualProfile.value = visual

        engine.reset(
            newRoute = route,
            existingSurface = field,
            environment = env,
            hasRope = false,
            hasClippingUI = false,
            showClipTutorialOverlay = false,
            skills = skills,
            heightScale = visual.heightScale,
            isTopRope = false,
            activeIndoorRouteId = chosenIndoorId
        )
        _surfaceField.value = field
        _snapshot.value = engine.snapshot()
        _screen.value = AppScreen.Climbing(route.id, careerLevelNumber = null, isBoulderTraining = true, indoorRouteId = chosenIndoorId)
    }

    fun startRoute(routeId: String) {
        if (!FeatureFlags.UNLOCK_ALL_FOR_TESTING && !isVorstiegUnlocked()) {
            _lastTrainingBanner.value = "Vorstiegschein erforderlich! Bestehe beide Prüfungen unter Lizenzen."
            _screen.value = AppScreen.Licenses
            return
        }
        val route = RouteCatalog.getRoute(routeId)
        val char = CareerCatalog.characterById(_selectedCharacterId.value)
        val skills = currentSkills(char.id)
        val visual = CharacterVisualProfile.from(char, LifeStage.ADULT_PRO, skills)

        val field = RockSurfaceField(route)
        gripMapStorage?.loadInto(route.id, field)

        summitSavedForRun = false
        _isNewBest.value = false
        _orbitYawDeg.value = 0f
        _orbitPitchDeg.value = 0f
        _activeCareerLevel.value = null
        _activeVisualProfile.value = visual

        engine.reset(
            newRoute = route,
            existingSurface = field,
            environment = EnvironmentTheme.OUTDOOR_CRAG,
            hasRope = true,
            hasClippingUI = true,
            showClipTutorialOverlay = false,
            skills = skills,
            heightScale = visual.heightScale,
            isTopRope = false,
            activeIndoorRouteId = null
        )
        _surfaceField.value = field
        _snapshot.value = engine.snapshot()
        _screen.value = AppScreen.Climbing(route.id)
        viewModelScope.launch {
            repository.recordAttempt(route.id)
        }
    }

    fun restartCurrentRoute() {
        val climbing = _screen.value as? AppScreen.Climbing ?: return
        when {
            climbing.careerLevelNumber != null -> startCareerLevel(climbing.careerLevelNumber, climbing.indoorRouteId)
            climbing.isBoulderTraining -> startBoulderTraining(climbing.routeId == "boulder_indoor", climbing.indoorRouteId)
            else -> startRoute(climbing.routeId)
        }
    }

    fun startNextRoute() {
        val climbing = _screen.value as? AppScreen.Climbing ?: return
        if (climbing.careerLevelNumber != null) {
            val nextLvl = climbing.careerLevelNumber + 1
            if (nextLvl <= 5) {
                startCareerLevel(nextLvl)
            } else {
                openCareerHub()
            }
        } else if (climbing.isBoulderTraining) {
            openTrainingLobby()
        } else {
            val idx = routes.indexOfFirst { it.id == climbing.routeId }
            val next = routes.getOrNull(idx + 1) ?: routes.first()
            startRoute(next.id)
        }
    }

    fun backFromClimbing() {
        val climbing = _screen.value as? AppScreen.Climbing
        when {
            climbing?.careerLevelNumber != null -> openCareerHub()
            climbing?.isBoulderTraining == true -> openTrainingLobby()
            else -> openRouteMenu()
        }
    }

    fun resumeFromLastBolt() {
        engine.resumeFromLastBolt()
        _snapshot.value = engine.snapshot()
    }

    fun toggleGripHeatmap() {
        _showGripHeatmap.value = !_showGripHeatmap.value
    }

    fun orbitCameraBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        _orbitYawDeg.value = (_orbitYawDeg.value + deltaYawDeg).coerceIn(-72f, 72f)
        _orbitPitchDeg.value = (_orbitPitchDeg.value + deltaPitchDeg).coerceIn(-35f, 42f)
    }

    fun resetOrbitCamera() {
        _orbitYawDeg.value = 0f
        _orbitPitchDeg.value = 0f
    }

    fun openGuide() {
        _showGuide.value = true
    }

    fun closeGuide() {
        _showGuide.value = false
    }

    fun dismissFirstTip() {
        _showFirstTip.value = false
    }

    fun onJoystickDragStart(limb: LimbType) {
        _showFirstTip.value = false
        engine.onJoystickDragStart(limb)
        _snapshot.value = engine.snapshot()
    }

    fun onJoystickDrag(limb: LimbType, normalizedVector: Vec2) {
        engine.onJoystickDrag(limb, normalizedVector)
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastUiEmitMs >= 28L) {
            lastUiEmitMs = nowMs
            _snapshot.value = engine.snapshot()
        }
    }

    fun onJoystickRelease(limb: LimbType) {
        engine.onJoystickRelease(limb)
        _snapshot.value = engine.snapshot()
    }

    fun onJoystickShakeOut(limb: LimbType, fromWiggle: Boolean) {
        _showFirstTip.value = false
        engine.triggerShakeOut(limb, fromWiggle)
        _snapshot.value = engine.snapshot()
    }

    fun onGrabRopePad(preferredLimb: LimbType? = null) {
        _showFirstTip.value = false
        engine.triggerGrabRope(preferredLimb)
        _snapshot.value = engine.snapshot()
    }

    fun onCancelRopeClip() {
        engine.cancelRopeClip()
        _snapshot.value = engine.snapshot()
    }

    @Volatile
    private var lastUiEmitMs: Long = 0L

    fun stepPhysicsFromGL(dtSeconds: Float): PhysicsSnapshot {
        if (_showGuide.value) return engine.snapshot()
        val emitted = engine.step(dtSeconds)
        val snap = engine.snapshot()

        val nowMs = System.currentTimeMillis()
        if (emitted.isNotEmpty() || nowMs - lastUiEmitMs >= 30L) {
            lastUiEmitMs = nowMs
            _snapshot.value = snap
        }

        for (event in emitted) {
            _events.tryEmit(event)
            if (event is ClimbingEvent.SummitReached && !summitSavedForRun) {
                summitSavedForRun = true
                val climbing = _screen.value as? AppScreen.Climbing
                val charId = _selectedCharacterId.value
                viewModelScope.launch {
                    when {
                        climbing?.careerLevelNumber != null -> {
                            careerRepository.completeCareerLevel(charId, climbing.careerLevelNumber)
                            if (climbing.careerLevelNumber == 4) {
                                careerRepository.markLeadClipExamPassed(charId)
                                _lastTrainingBanner.value = "Vorstiegschein komplett bestanden! Alle Vorstieg-Routen sind frei!"
                            }
                            _isNewBest.value = true
                        }
                        climbing?.isBoulderTraining == true -> {
                            careerRepository.applyHolisticGain(charId, 1.8f)
                            _lastTrainingBanner.value = "Bouldern abgeschlossen! Alle 7 Skills +1,8"
                        }
                        else -> {
                            val best = repository.recordSummit(snap.route.id, snap.elapsedMs, snap.falls)
                            _isNewBest.value = best
                        }
                    }
                }
            }
        }
        return snap
    }

    fun tickFrame(dtSeconds: Float) {
        stepPhysicsFromGL(dtSeconds)
    }

    class Factory(
        private val repository: RouteProgressRepository,
        private val careerRepository: CareerRepository,
        private val gripMapStorage: GripMapStorage? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClimbingViewModel(repository, careerRepository, gripMapStorage) as T
        }
    }
}

fun formatClimbTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
    return "%d:%02d.%d".format(mins, secs, tenths)
}
