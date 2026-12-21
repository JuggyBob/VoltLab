package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.GuidedLearningCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.data.CustomLabRepository
import com.example.data.PreferencesRepository
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CustomLabStatus
import com.example.model.EditorPreferences
import com.example.model.LearningLevel
import com.example.model.LearningProgress
import com.example.model.TroubleDifficulty
import com.example.toolkit.GeneratedSubcircuitBlueprint
import com.example.ui.components.ToolkitSheet
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabPulseDot
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun LearnScreen(
  preferences: EditorPreferences,
  preferencesRepository: PreferencesRepository,
  customLabRepository: CustomLabRepository? = null,
  onOpenLesson: (String) -> Unit,
  onOpenCurriculum: () -> Unit = {},
  onOpenCustomLabs: () -> Unit = {},
  onOpenSavedCustomLabs: () -> Unit = {},
  onOpenCustomLabBench: (String) -> Unit = {},
  onOpenTroubleshoot: () -> Unit = {},
  onOpenQuickDrills: () -> Unit = {},
  dueDrillCount: Int = 0,
  onOpenPhysics: () -> Unit = {},
  physicsCompletedCount: Int = 0,
  physicsTotalCount: Int = 100,
  physicsModuleCount: Int = 10,
  onOpenBlueprintAsProject: ((GeneratedSubcircuitBlueprint) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val loadedProgress by preferencesRepository.learningProgress.collectAsStateWithLifecycle(initialValue = null)
  val customLabs =
    if (customLabRepository != null) {
      val collected by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = emptyList())
      collected
    } else {
      emptyList()
    }

  if (loadedProgress == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }

  val progress = loadedProgress ?: LearningProgress()
  val allLessons = GuidedLearningCatalog.allLessons
  val completedCount = allLessons.count { progress.isLessonCompleted(it.id) }
  val allCompleted = allLessons.isNotEmpty() && completedCount == allLessons.size
  val allTroubles = TroubleshootingCatalog.all
  val solvedTroubles = allTroubles.count { it.id in preferences.troubleSolvedIds }
  val multiFaultCount = allTroubles.count { it.faultCount > 1 }
  val solvedCustomLabs = customLabs.count { it.status == CustomLabStatus.SOLVED }
  val recentCustomLab = customLabs.firstOrNull()

  var showToolkitSheet by rememberSaveable { mutableStateOf(false) }

  val resumeLesson =
    remember(progress, allLessons) {
      if (allLessons.isEmpty()) null
      else {
        GuidedLearningCatalog.findLesson(progress.currentLessonId ?: "")
          ?: allLessons.firstOrNull { !progress.isLessonCompleted(it.id) }
          ?: allLessons.firstOrNull()
      }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.School,
      title = strings["nav_learn"],
      subtitle = strings.format("learn_hub_subtitle", completedCount + solvedTroubles + solvedCustomLabs + physicsCompletedCount),
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Primary Continue Learning Card
      if (resumeLesson != null) {
        item(key = "continue_card") {
          val locResumeLesson = remember(resumeLesson, catalog) { catalog.lesson(resumeLesson) }
          VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text =
                      when {
                        allCompleted -> strings["learn_all_complete_badge"]
                        completedCount == 0 -> strings.format("learn_next_up_badge", strings.learningLevelBadge(resumeLesson.level))
                        else -> strings.format("learn_resume_badge", strings.learningLevelBadge(resumeLesson.level))
                      },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (allCompleted) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = locResumeLesson.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = strings.format("learn_subtitle_progress", completedCount, allLessons.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                }
                Spacer(Modifier.width(10.dp))
                Button(
                  onClick = { onOpenLesson(resumeLesson.id) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("learn_resume_btn"),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(
                    text =
                      when {
                        allCompleted -> strings["learn_review_btn"]
                        completedCount == 0 -> strings["learn_start_btn"]
                        else -> strings["lesson_btn_resume"]
                      },
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }
              LinearProgressIndicator(
                progress = { (completedCount.toFloat() / allLessons.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = if (allCompleted) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                trackColor = tokens.surfaceMuted,
              )
            }
          }
        }
      }

      item(key = "section_personalized") {
        VoltLabSectionHeader(title = strings["learn_section_personalized"])
      }

      // Featured AI Custom Labs Card — uses theme-aware card surface (never alpha-overridden white)
      item(key = "ai_custom_labs_card") {
        val subtleBorder = MaterialTheme.colorScheme.primary.copy(alpha = if (tokens.isLight) 0.22f else 0.18f)
        val interactionBg = tokens.surfaceCard
        Surface(
          onClick = onOpenCustomLabs,
          shape = RoundedCornerShape(14.dp),
          color = interactionBg,
          border = BorderStroke(1.dp, subtleBorder),
          tonalElevation = 0.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_custom_labs_btn"),
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              IconTile(
                icon = Icons.Rounded.AutoAwesome,
                color = MaterialTheme.colorScheme.primary,
              )
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = strings["custom_labs_title"],
                  style = MaterialTheme.typography.titleMedium,
                  color = tokens.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = strings["learn_custom_labs_desc"],
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = tokens.textSecondary,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                onClick = if (customLabs.isNotEmpty()) onOpenSavedCustomLabs else onOpenCustomLabs,
                shape = RoundedCornerShape(8.dp),
                color = tokens.surfaceMuted,
                border = BorderStroke(1.dp, tokens.borderSubtle),
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp).testTag("learn_saved_custom_labs_btn"),
              ) {
                Box(
                  modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = strings.format("custom_labs_subtitle_stats", customLabs.size, solvedCustomLabs),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                  )
                }
              }
              Spacer(Modifier.weight(1f))
              if (recentCustomLab != null) {
                Surface(
                  onClick = { onOpenCustomLabBench(recentCustomLab.spec.id) },
                  shape = RoundedCornerShape(8.dp),
                  color = tokens.accentSoftFill,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                  modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp).testTag("learn_resume_custom_lab_btn"),
                ) {
                  Box(
                    modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = strings["learn_open_recent"],
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item(key = "section_paths") {
        VoltLabSectionHeader(title = strings["learn_section_paths"])
      }

      // Physics of Electronics Learning Path Entry Card
      item(key = "physics_card") {
        val physicsComplete = physicsTotalCount > 0 && physicsCompletedCount >= physicsTotalCount
        VoltLabPanelCard(
          onClick = onOpenPhysics,
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_physics_btn"),
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              IconTile(
                icon = Icons.Rounded.Science,
                color = InfoCyanColor,
              )
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = strings["physics_path_title"],
                  style = MaterialTheme.typography.titleSmall,
                  color = tokens.textPrimary,
                )
                Text(
                  text = strings.format("physics_learn_card_desc", physicsModuleCount, physicsTotalCount),
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
              }
              Text(
                text = "$physicsCompletedCount/$physicsTotalCount",
                style = MaterialTheme.typography.labelLarge,
                color = if (physicsComplete) SuccessGreenColor else InfoCyanColor,
              )
              Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary)
            }
            LinearProgressIndicator(
              progress = { (physicsCompletedCount.toFloat() / physicsTotalCount.coerceAtLeast(1)).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
              color = if (physicsComplete) SuccessGreenColor else InfoCyanColor,
              trackColor = tokens.surfaceMuted,
            )
          }
        }
      }

      // Guided Learning Curriculum Destination Card
      item(key = "curriculum_card") {
        VoltLabPanelCard(
          onClick = onOpenCurriculum,
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_curriculum_btn"),
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              IconTile(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                color = MaterialTheme.colorScheme.primary,
              )
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = strings["learn_title"],
                  style = MaterialTheme.typography.titleSmall,
                  color = tokens.textPrimary,
                )
                Text(
                  text = strings.format("learn_curriculum_desc", LearningLevel.entries.size, allLessons.size),
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
              }
              Text(
                text = "$completedCount/${allLessons.size}",
                style = MaterialTheme.typography.labelLarge,
                color = if (allCompleted) SuccessGreenColor else MaterialTheme.colorScheme.primary,
              )
              Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary)
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              LearningLevel.entries.forEach { level ->
                val lvlLessons = GuidedLearningCatalog.lessonsForLevel(level)
                val done = lvlLessons.count { progress.isLessonCompleted(it.id) }
                val lvlDone = lvlLessons.isNotEmpty() && done == lvlLessons.size
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = if (lvlDone) SuccessGreenColor.copy(alpha = 0.14f) else tokens.surfaceMuted,
                  border = BorderStroke(1.dp, if (lvlDone) SuccessGreenColor.copy(alpha = 0.4f) else tokens.borderSubtle),
                ) {
                  Text(
                    text = "L${level.number} $done/${lvlLessons.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lvlDone) SuccessGreenColor else tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }
        }
      }

      // Troubleshooting Lab Destination Card
      item(key = "troubleshoot_card") {
        VoltLabPanelCard(
          onClick = onOpenTroubleshoot,
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_troubleshoot_btn"),
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              IconTile(
                icon = Icons.Rounded.Build,
                color = WarningAmberColor,
              )
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = strings["learn_trouble_card_title"],
                  style = MaterialTheme.typography.titleSmall,
                  color = tokens.textPrimary,
                )
                Text(
                  text = strings.format("learn_trouble_summary", solvedTroubles, allTroubles.size, multiFaultCount),
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
              }
              Text(
                text = "$solvedTroubles/${allTroubles.size}",
                style = MaterialTheme.typography.labelLarge,
                color = if (allTroubles.isNotEmpty() && solvedTroubles == allTroubles.size) SuccessGreenColor else WarningAmberColor,
              )
              Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary)
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              TroubleDifficulty.entries.forEach { diff ->
                val count = TroubleshootingCatalog.byDifficulty(diff).size
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = tokens.surfaceMuted,
                  border = BorderStroke(1.dp, tokens.borderSubtle),
                ) {
                  Text(
                    text = "${strings.troubleDifficultyShort(diff)} $count",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }
        }
      }

      item(key = "quick_drill_card") {
        VoltLabPanelCard(
          onClick = onOpenQuickDrills,
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_quick_drill_btn"),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            IconTile(
              icon = Icons.Rounded.Bolt,
              color = SuccessGreenColor,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = strings["drill_title"],
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
              )
              Text(
                text = strings["drill_card_desc"],
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (dueDrillCount > 0) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = SuccessGreenColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, SuccessGreenColor.copy(alpha = 0.45f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  VoltLabPulseDot(color = SuccessGreenColor, active = true, size = 6.dp)
                  Text(
                    text = strings.format("drill_due_badge", dueDrillCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreenColor,
                  )
                }
              }
            }
            Icon(
              imageVector = Icons.Rounded.ChevronRight,
              contentDescription = null,
              tint = tokens.textSecondary,
            )
          }
        }
      }

      item(key = "section_tools") {
        VoltLabSectionHeader(title = strings["learn_section_tools"])
      }

      // Electronics Toolkit Destination Card
      item(key = "toolkit_card") {
        VoltLabPanelCard(
          onClick = { showToolkitSheet = true },
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("learn_open_toolkit_btn"),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            IconTile(
              icon = Icons.Rounded.Calculate,
              color = InfoCyanColor,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = strings["tk_title"],
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
              )
              Text(
                text = strings["tk_subtitle"],
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Icon(
              imageVector = Icons.Rounded.ChevronRight,
              contentDescription = null,
              tint = tokens.textSecondary,
            )
          }
        }
      }
    }
  }

  if (showToolkitSheet) {
    ToolkitSheet(
      onOpenBlueprintAsProject = { bp ->
        showToolkitSheet = false
        onOpenBlueprintAsProject?.invoke(bp)
      },
      onDismiss = { showToolkitSheet = false },
    )
  }
}

@Composable
private fun IconTile(
  icon: ImageVector,
  color: Color,
) {
  Box(
    modifier =
      Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(color.copy(alpha = 0.14f))
        .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
  }
}
