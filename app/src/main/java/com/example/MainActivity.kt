package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CareerRepository
import com.example.data.FelsgriffDatabase
import com.example.data.RouteProgressRepository
import com.example.engine3d.GripMapStorage
import com.example.model.CareerCatalog
import com.example.model.CharacterVisualProfile
import com.example.model.LifeStage
import com.example.model.SkillType
import com.example.ui.AppScreen
import com.example.ui.ClimbingViewModel
import com.example.ui.career.CareerHubScreen
import com.example.ui.career.IndoorHallPickerScreen
import com.example.ui.career.LicensesScreen
import com.example.ui.components.GuideDialog
import com.example.ui.game.ClimbingGameScreen
import com.example.ui.menu.RouteMenuScreen
import com.example.ui.theme.FelsgriffTheme
import com.example.ui.training.LeadBelayGameScreen
import com.example.ui.training.ReactionGameScreen
import com.example.ui.training.SlacklineGameScreen
import com.example.ui.training.TrainingLobbyScreen
import com.example.ui.training.TreadmillGameScreen

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: ClimbingViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = FelsgriffDatabase.getInstance(applicationContext)
        val repository = RouteProgressRepository(db.routeRecordDao())
        val careerRepository = CareerRepository(db.careerDao())
        val gripStorage = GripMapStorage(applicationContext)
        viewModel = ViewModelProvider(
            this,
            ClimbingViewModel.Factory(repository, careerRepository, gripStorage)
        )[ClimbingViewModel::class.java]

        setContent {
            FelsgriffTheme {
                val screen by viewModel.screen.collectAsStateWithLifecycle()
                val records by viewModel.routeRecords.collectAsStateWithLifecycle()
                val careerEntities by viewModel.careerEntities.collectAsStateWithLifecycle()
                val selectedCharId by viewModel.selectedCharacterId.collectAsStateWithLifecycle()
                val surfaceField by viewModel.surfaceField.collectAsStateWithLifecycle()
                val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
                val showGuide by viewModel.showGuide.collectAsStateWithLifecycle()
                val showFirstTip by viewModel.showFirstTip.collectAsStateWithLifecycle()
                val isNewBest by viewModel.isNewBest.collectAsStateWithLifecycle()
                val showGripHeatmap by viewModel.showGripHeatmap.collectAsStateWithLifecycle()
                val orbitYawDeg by viewModel.orbitYawDeg.collectAsStateWithLifecycle()
                val orbitPitchDeg by viewModel.orbitPitchDeg.collectAsStateWithLifecycle()
                val activeCareerLevel by viewModel.activeCareerLevel.collectAsStateWithLifecycle()
                val activeVisualProfile by viewModel.activeVisualProfile.collectAsStateWithLifecycle()
                val trainingBanner by viewModel.lastTrainingBanner.collectAsStateWithLifecycle()

                val activeCharacter = CareerCatalog.characterById(selectedCharId)
                val activeEntity = careerEntities[selectedCharId]
                val activeSkills = activeEntity?.toSkills() ?: activeCharacter.baseSkills
                val activeUnlockedLevel = activeEntity?.unlockedLevel ?: 1
                val activeStage = when {
                    activeUnlockedLevel <= 1 -> LifeStage.CHILD_6
                    activeUnlockedLevel == 2 -> LifeStage.CHILD_10
                    activeUnlockedLevel <= 4 -> LifeStage.TEEN_16
                    else -> LifeStage.ADULT_PRO
                }
                val currentVisual = CharacterVisualProfile.from(activeCharacter, activeStage, activeSkills)
                val belayExamPassed = activeEntity?.belayExamPassed ?: false
                val leadClipExamPassed = activeEntity?.leadClipExamPassed ?: false
                val vorstiegUnlocked = (activeEntity?.vorstiegUnlocked ?: false) || (belayExamPassed && leadClipExamPassed)

                when (screen) {
                    AppScreen.CareerHub -> {
                        CareerHubScreen(
                            selectedCharacterId = selectedCharId,
                            careerEntities = careerEntities,
                            trainingBanner = trainingBanner,
                            onSelectCharacter = viewModel::selectCharacter,
                            onStartCareerLevel = { lvl, routeId -> viewModel.startCareerLevel(lvl, routeId) },
                            onOpenIndoorHallPicker = { lvl -> viewModel.openIndoorHallPicker(lvl, isBoulder = false) },
                            onOpenLicenses = viewModel::openLicenses,
                            onOpenTrainingLobby = viewModel::openTrainingLobby,
                            onOpenFreeRoutes = viewModel::openRouteMenu,
                            onDismissBanner = viewModel::dismissTrainingBanner,
                            onOpenGuide = viewModel::openGuide
                        )
                    }

                    AppScreen.Licenses -> {
                        LicensesScreen(
                            characterName = activeCharacter.name,
                            belayExamPassed = belayExamPassed,
                            leadClipExamPassed = leadClipExamPassed,
                            vorstiegUnlocked = vorstiegUnlocked,
                            banner = trainingBanner,
                            onStartBelayExam = { viewModel.openTrainingMinigame(AppScreen.TrainingLeadBelay) },
                            onStartLeadClipExam = viewModel::launchLeadClipExam,
                            onDismissBanner = viewModel::dismissTrainingBanner,
                            onBack = viewModel::openCareerHub
                        )
                    }

                    AppScreen.RouteMenu -> {
                        BackHandler(onBack = viewModel::openCareerHub)
                        RouteMenuScreen(
                            routes = viewModel.routes,
                            records = records,
                            vorstiegUnlocked = vorstiegUnlocked,
                            onStartRoute = viewModel::startRoute,
                            onOpenLicenses = viewModel::openLicenses,
                            onOpenGuide = viewModel::openGuide
                        )
                    }

                    AppScreen.TrainingLobby -> {
                        TrainingLobbyScreen(
                            characterName = activeCharacter.name,
                            skills = activeSkills,
                            vorstiegUnlocked = vorstiegUnlocked,
                            banner = trainingBanner,
                            onStartBoulder = { indoor ->
                                if (indoor) viewModel.openIndoorHallPicker(levelNumber = null, isBoulder = true)
                                else viewModel.startBoulderTraining(false)
                            },
                            onStartLeadBelay = { viewModel.openTrainingMinigame(AppScreen.TrainingLeadBelay) },
                            onStartSlackline = { viewModel.openTrainingMinigame(AppScreen.TrainingSlackline) },
                            onStartReaction = { viewModel.openTrainingMinigame(AppScreen.TrainingReaction) },
                            onStartTreadmill = { viewModel.openTrainingMinigame(AppScreen.TrainingTreadmill) },
                            onBack = viewModel::openCareerHub
                        )
                    }

                    AppScreen.TrainingLeadBelay -> {
                        LeadBelayGameScreen(
                            belayerVisual = currentVisual,
                            onUnlockSuccess = { viewModel.markBelayExamPassedForActive() },
                            onBack = viewModel::openLicenses
                        )
                    }

                    is AppScreen.IndoorHallPicker -> {
                        val picker = screen as AppScreen.IndoorHallPicker
                        IndoorHallPickerScreen(
                            title = when {
                                picker.isBoulder -> "Kletterhalle · Bouldern wählen"
                                picker.levelNumber == 4 -> "Kletterhalle · Vorstieg-Route"
                                else -> "Kletterhalle · Top-Rope-Route"
                            },
                            isBoulder = picker.isBoulder,
                            isLeadLevel = picker.levelNumber == 4,
                            avgSkill = activeSkills.average,
                            onStartRoute = { routeId ->
                                if (picker.isBoulder) {
                                    viewModel.startBoulderTraining(true, routeId)
                                } else {
                                    viewModel.startCareerLevel(picker.levelNumber ?: 3, routeId)
                                }
                            },
                            onBack = {
                                if (picker.isBoulder) viewModel.openTrainingLobby()
                                else viewModel.openCareerHub()
                            }
                        )
                    }

                    AppScreen.TrainingSlackline -> {
                        SlacklineGameScreen(
                            balanceSkill = activeSkills.balance,
                            characterVisual = currentVisual,
                            onFinish = { gain, summary ->
                                viewModel.recordTrainingSkillGain(SkillType.BALANCE, gain, summary)
                                viewModel.openTrainingLobby()
                            },
                            onBack = viewModel::openTrainingLobby
                        )
                    }

                    AppScreen.TrainingReaction -> {
                        ReactionGameScreen(
                            characterName = activeCharacter.name,
                            characterVisual = currentVisual,
                            onFinish = { gain, summary ->
                                viewModel.recordTrainingSkillGain(SkillType.KONZENTRATION, gain, summary)
                                viewModel.openTrainingLobby()
                            },
                            onBack = viewModel::openTrainingLobby
                        )
                    }

                    AppScreen.TrainingTreadmill -> {
                        TreadmillGameScreen(
                            ausdauerSkill = activeSkills.ausdauer,
                            characterVisual = currentVisual,
                            onFinish = { gain, summary ->
                                viewModel.recordTrainingSkillGain(SkillType.AUSDAUER, gain, summary)
                                viewModel.openTrainingLobby()
                            },
                            onBack = viewModel::openTrainingLobby
                        )
                    }

                    is AppScreen.Climbing -> {
                        ClimbingGameScreen(
                            surfaceField = surfaceField,
                            snapshot = snapshot,
                            events = viewModel.events,
                            isNewBest = isNewBest,
                            showFirstTip = showFirstTip,
                            showGripHeatmap = showGripHeatmap,
                            orbitYawDeg = orbitYawDeg,
                            orbitPitchDeg = orbitPitchDeg,
                            careerLevel = activeCareerLevel,
                            characterVisual = activeVisualProfile,
                            onPhysicsStep = viewModel::stepPhysicsFromGL,
                            onJoystickDragStart = viewModel::onJoystickDragStart,
                            onJoystickDrag = viewModel::onJoystickDrag,
                            onJoystickRelease = viewModel::onJoystickRelease,
                            onJoystickShakeOut = viewModel::onJoystickShakeOut,
                            onCancelRopeClip = viewModel::onCancelRopeClip,
                            onToggleGripHeatmap = viewModel::toggleGripHeatmap,
                            onOrbitDrag = viewModel::orbitCameraBy,
                            onResetOrbit = viewModel::resetOrbitCamera,
                            onDismissFirstTip = viewModel::dismissFirstTip,
                            onResumeFromBolt = viewModel::resumeFromLastBolt,
                            onRestart = viewModel::restartCurrentRoute,
                            onNextRoute = viewModel::startNextRoute,
                            onBack = viewModel::backFromClimbing,
                            onOpenGuide = viewModel::openGuide
                        )
                    }
                }

                if (showGuide) {
                    GuideDialog(onDismiss = viewModel::closeGuide)
                }
            }
        }
    }
}
