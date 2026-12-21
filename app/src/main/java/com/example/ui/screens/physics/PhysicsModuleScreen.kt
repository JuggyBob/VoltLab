package com.example.ui.screens.physics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.physics.PhysicsDemoMode
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsProgressState
import com.example.physics.PhysicsRepository
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens

@Composable
fun PhysicsModuleScreen(
  moduleNumber: Int,
  progressRepository: PhysicsProgressRepository,
  onOpenLesson: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val lang = LocalAppLanguage.current
  val index = remember(lang) { PhysicsRepository.loadIndex(context, lang) }
  val module = remember(index, moduleNumber) { index.moduleByNumber(moduleNumber) }
  val lessons = remember(index, module) { module?.let { index.lessonsForModule(it.id) }.orEmpty() }
  val progress by progressRepository.progress.collectAsStateWithLifecycle(initialValue = PhysicsProgressState())

  if (module == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      VoltLabEmptyState(
        icon = Icons.Rounded.Science,
        title = strings["nav_item_not_found_title"],
        subtitle = strings["nav_item_not_found_sub"],
      )
    }
    return
  }

  val accent = physicsModuleAccent(module.accentKey, MaterialTheme.colorScheme.primary)
  val completedCount = lessons.count { progress.isCompleted(it.id) }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = physicsModuleIcon(module.iconKey),
      title = module.title,
      subtitle = "M${module.number} · $completedCount/${lessons.size}",
      leading = {
        VoltLabToolbarIconButton(
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings["common_back"],
          onClick = onNavigateBack,
          modifier = Modifier.testTag("physics_module_back_btn"),
        )
      },
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "module_overview") {
        VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(module.description, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            if (module.prerequisites.isNotBlank()) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = tokens.surfaceMuted,
                border = BorderStroke(1.dp, tokens.borderSubtle),
              ) {
                Text(
                  text = strings.format("physics_prereq_format", module.prerequisites),
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                )
              }
            }
            LinearProgressIndicator(
              progress = { if (lessons.isEmpty()) 0f else (completedCount.toFloat() / lessons.size).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
              color = if (lessons.isNotEmpty() && completedCount == lessons.size) SuccessGreenColor else accent,
              trackColor = tokens.surfaceMuted,
            )
          }
        }
      }

      items(lessons, key = { it.id }) { lesson ->
        val done = progress.isCompleted(lesson.id)
        val bestScore = progress.bestScore(lesson.id)
        val totalQ = progress.totalQuestions(lesson.id)
        val isSim = lesson.demoMode == PhysicsDemoMode.LIVE_SIMULATOR
        val modeColor = if (isSim) SuccessGreenColor else InfoCyanColor

        VoltLabPanelCard(
          onClick = { onOpenLesson(lesson.id) },
          cornerRadius = 12.dp,
          modifier = Modifier.fillMaxWidth().testTag("physics_lesson_card_${lesson.id}"),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (done) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = strings["lesson_cd_done"], tint = SuccessGreenColor, modifier = Modifier.size(24.dp))
            } else {
              Box(
                modifier =
                  Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(tokens.surfaceMuted)
                    .border(1.dp, tokens.borderStrong, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Text("${lesson.globalNumber}", style = TabularMonoMedium, color = tokens.textSecondary)
              }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                text = lesson.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = lesson.summary,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = modeColor.copy(alpha = 0.14f),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                  ) {
                    Icon(if (isSim) Icons.Rounded.Bolt else Icons.Rounded.Science, contentDescription = null, tint = modeColor, modifier = Modifier.size(11.dp))
                    Text(
                      text = if (isSim) strings["physics_badge_sim"] else strings["physics_badge_model"],
                      style = MaterialTheme.typography.labelSmall,
                      color = modeColor,
                    )
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                  Icon(Icons.Rounded.Schedule, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(12.dp))
                  Text(strings.format("learn_duration_short", lesson.durationMinutes), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                }
                if (bestScore != null && totalQ != null && totalQ > 0) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = tokens.accentSoftFill,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                  ) {
                    Text(
                      text = strings.format("learn_quiz_score_summary", bestScore, totalQ),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
