package com.example.ui.career

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.FeatureFlags
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface

/**
 * Dedicated Licenses section ("Lizenzen") where climbers earn the two-part Vorstiegschein:
 *  - Prüfung 1: Sicherungs-Minispiel (FPV · Mammut Smart)
 *  - Prüfung 2: Erste Vorstieg-Route mit Klippen (Halle Vorstieg)
 * Passing both unlocks ALL clipping levels & outdoor lead routes.
 */
@Composable
fun LicensesScreen(
    characterName: String,
    belayExamPassed: Boolean,
    leadClipExamPassed: Boolean,
    vorstiegUnlocked: Boolean,
    banner: String?,
    onStartBelayExam: () -> Unit,
    onStartLeadClipExam: () -> Unit,
    onDismissBanner: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("licenses_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = ChalkWhite)
                }
                Column {
                    Text(
                        text = "LIZENZEN & SCHEINE",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = ChalkWhite
                    )
                    Text(
                        text = "$characterName · Voraussetzung für alle Vorstieg-Routen",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandMuted
                    )
                }
            }
        }

        if (banner != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarabinerGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, CarabinerGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismissBanner)
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = CarabinerGold,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Master License Status Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SlateCard,
                border = BorderStroke(1.5.dp, if (vorstiegUnlocked) GripExcellent else CarabinerGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background((if (vorstiegUnlocked) GripExcellent else CarabinerGold).copy(alpha = 0.20f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = "Vorstiegschein",
                                tint = if (vorstiegUnlocked) GripExcellent else CarabinerGold,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (vorstiegUnlocked) GripExcellent else CarabinerGold
                            ) {
                                Text(
                                    text = if (vorstiegUnlocked) "LIZENZ ERWORBEN" else "IN ARBEIT",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = SlateDeep,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Vorstiegschein",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite
                            )
                            Text(
                                text = "Pflicht für alle Level und freien Felsrouten mit Exen-Klippen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SandMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    val doneCount = (if (belayExamPassed) 1 else 0) + (if (leadClipExamPassed) 1 else 0)
                    Text(
                        text = "Fortschritt: $doneCount / 2 Prüfungen bestanden",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (vorstiegUnlocked) GripExcellent else ChalkWhite
                    )
                }
            }
        }

        // Exam 1: Belay Minigame (FPV Mammut Smart)
        item {
            LicenseExamCard(
                stepLabel = "PRÜFUNG 1",
                title = "Sichern mit dem Mammut Smart",
                subtitle = "First-Person-Perspektive · Seilstrang rechts immer berühren, Schlappseil dosieren & 2 Stürze sicher halten.",
                icon = Icons.Filled.Security,
                accent = SafetyOrange,
                passed = belayExamPassed,
                unlocked = true,
                buttonText = if (belayExamPassed) "Nochmal üben" else "Prüfung 1 starten",
                testTag = "license_exam_belay_button",
                onStart = onStartBelayExam
            )
        }

        // Exam 2: First Lead Climbing Route with FPV Clipping
        item {
            val exam2Unlocked = FeatureFlags.UNLOCK_ALL_FOR_TESTING || belayExamPassed
            LicenseExamCard(
                stepLabel = "PRÜFUNG 2",
                title = "Erste Vorstieg-Route (Klippen)",
                subtitle = if (exam2Unlocked) {
                    "Klettere als Vorsteiger und klippe jede Exe sauber über die Schnapperöffnung in der FPV-Ansicht."
                } else {
                    "Wird freigeschaltet, sobald Prüfung 1 (Sichern) bestanden ist."
                },
                icon = Icons.Filled.Link,
                accent = CarabinerGold,
                passed = leadClipExamPassed,
                unlocked = exam2Unlocked,
                buttonText = if (leadClipExamPassed) "Nochmal klettern" else "Prüfung 2 starten",
                testTag = "license_exam_lead_button",
                onStart = onStartLeadClipExam
            )
        }
    }
}

@Composable
private fun LicenseExamCard(
    stepLabel: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    passed: Boolean,
    unlocked: Boolean,
    buttonText: String,
    testTag: String,
    onStart: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) SlateSurface else SlateCard.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                passed -> GripExcellent
                unlocked -> SlateBorder
                else -> SlateBorder.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                passed -> GripExcellent.copy(alpha = 0.22f)
                                unlocked -> accent.copy(alpha = 0.22f)
                                else -> SlateDeep
                            }
                        )
                ) {
                    Icon(
                        imageVector = when {
                            passed -> Icons.Filled.CheckCircle
                            !unlocked -> Icons.Filled.Lock
                            else -> icon
                        },
                        contentDescription = null,
                        tint = when {
                            passed -> GripExcellent
                            !unlocked -> SandMuted
                            else -> accent
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (passed) "$stepLabel · BESTANDEN" else stepLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (passed) GripExcellent else accent
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (unlocked) ChalkWhite else SandMuted
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SandMuted
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onStart,
                enabled = unlocked,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (passed) GripExcellent.copy(alpha = 0.85f) else accent,
                    disabledContainerColor = SlateDeep
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = if (passed || accent == CarabinerGold) SlateDeep else ChalkWhite,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = buttonText,
                    color = if (passed || accent == CarabinerGold) SlateDeep else ChalkWhite,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
