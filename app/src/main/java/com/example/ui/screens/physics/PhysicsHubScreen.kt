package com.example.ui.screens.physics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.physics.PhysicsModuleInfo
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsProgressState
import com.example.physics.PhysicsRepository
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.Channel3Color
import com.example.ui.theme.Channel4Color
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

internal fun physicsModuleIcon(key: String): ImageVector =
  when (key) {
    "bolt" -> Icons.Rounded.Bolt
    "hub" -> Icons.Rounded.Hub
    "layers" -> Icons.Rounded.Layers
    "waves" -> Icons.Rounded.Waves
    "speed" -> Icons.Rounded.Speed
    "chart" -> Icons.AutoMirrored.Rounded.ShowChart
    "eq" -> Icons.Rounded.GraphicEq
    "memory" -> Icons.Rounded.Memory
    "amp" -> Icons.Rounded.ElectricBolt
    "advanced" -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.Science
  }

internal fun physicsModuleAccent(key: String, primary: Color): Color =
  when (key) {
    "cyan" -> Channel1Color
    "amber" -> WarningAmberColor
    "green" -> SuccessGreenColor
    "coral" -> Channel4Color
    "gold" -> Channel2Color
    "emerald" -> Channel3Color
    "info" -> InfoCyanColor
    else -> primary
  }

@Composable
fun PhysicsHubScreen(
  progressRepository: PhysicsProgressRepository,
  onOpenModule: (Int) -> Unit,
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
  val progress by progressRepository.progress.collectAsStateWithLifecycle(initialValue = PhysicsProgressState())
  val totalLessons = index.lessons.size.coerceAtLeast(1)
  val completedCount = index.lessons.count { progress.isCompleted(it.id) }
  val overallPct = (completedCount * 100f / totalLessons).toInt()
  val resumeSummary = remember(progress.lastLessonId, completedCount, index) {
    progress.lastLessonId?.let { index.lessonSummary(it) }
      ?: index.lessons.firstOrNull { !progress.isCompleted(it.id) }
      ?: index.lessons.firstOrNull()
  }
  val recentLessons = remember(progress.visitedLessonIds, index) {
    progress.visitedLessonIds.mapNotNull { index.lessonSummary(it) }.take(6)
  }

  var headerVisible by remember { mutableStateOf(!tokens.animationsEnabled) }
  LaunchedEffect(Unit) { headerVisible = true }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.Science,
      title = strings["physics_path_title"],
      subtitle = strings.format("physics_hub_subtitle", completedCount, index.lessons.size),
      leading = {
        VoltLabToolbarIconButton(
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings["common_back"],
          onClick = onNavigateBack,
          modifier = Modifier.testTag("physics_hub_back_btn"),
        )
      },
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "overview_hero") {
        AnimatedVisibility(
          visible = headerVisible,
          enter = if (tokens.animationsEnabled) fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 8 } else fadeIn(tween(0)),
        ) {
          VoltLabPanelCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = strings["physics_path_tagline"],
                    style = MaterialTheme.typography.labelSmall,
                    color = InfoCyanColor,
                  )
                  Text(
                    text = strings["physics_overview_desc"],
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                  )
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = "$overallPct%",
                    style = TabularMonoMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (completedCount == index.lessons.size && index.lessons.isNotEmpty()) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "$completedCount/${index.lessons.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                }
              }

              LinearProgressIndicator(
                progress = { progress.overallFraction(index.lessons.size) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = if (completedCount == index.lessons.size && index.lessons.isNotEmpty()) SuccessGreenColor else InfoCyanColor,
                trackColor = tokens.surfaceMuted,
              )

              if (resumeSummary != null) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = strings.format("physics_lesson_number_badge", resumeSummary.globalNumber, index.lessons.size),
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                    Text(
                      text = resumeSummary.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = tokens.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Spacer(Modifier.width(10.dp))
                  Button(
                    onClick = { onOpenLesson(resumeSummary.id) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("physics_resume_btn"),
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                      text = if (progress.lastLessonId == null) strings["learn_start_btn"] else strings["lesson_btn_resume"],
                      maxLines = 1,
                      softWrap = false,
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (recentLessons.isNotEmpty()) {
        item(key = "recent_header") {
          VoltLabSectionHeader(title = strings["physics_recent_section"])
        }
        item(key = "recent_row") {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            recentLessons.forEach { summary ->
              val done = progress.isCompleted(summary.id)
              Surface(
                onClick = { onOpenLesson(summary.id) },
                shape = RoundedCornerShape(10.dp),
                color = tokens.surfaceCard,
                border = BorderStroke(1.dp, if (done) SuccessGreenColor.copy(alpha = 0.45f) else tokens.borderSubtle),
                modifier = Modifier.heightIn(min = 48.dp).testTag("physics_recent_${summary.id}"),
              ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "M${summary.moduleNumber} · #${summary.globalNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) SuccessGreenColor else InfoCyanColor,
                  )
                  Text(
                    text = summary.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      item(key = "modules_header") {
        VoltLabSectionHeader(
          title = strings["physics_modules_section"],
          trailing = strings.format("physics_modules_count", index.modules.size),
        )
      }

      itemsIndexed(index.modules, key = { _, m -> m.id }) { _, module ->
        PhysicsModuleCard(
          module = module,
          completedCount = progress.completedInModule(module.lessonIds),
          totalCount = module.lessonIds.size,
          onClick = { onOpenModule(module.number) },
        )
      }
    }
  }
}

@Composable
private fun PhysicsModuleCard(
  module: PhysicsModuleInfo,
  completedCount: Int,
  totalCount: Int,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val accent = physicsModuleAccent(module.accentKey, MaterialTheme.colorScheme.primary)
  val icon = physicsModuleIcon(module.iconKey)
  val done = totalCount > 0 && completedCount == totalCount

  VoltLabPanelCard(
    onClick = onClick,
    cornerRadius = 14.dp,
    modifier = Modifier.fillMaxWidth().testTag("physics_module_card_${module.number}"),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier =
            Modifier
              .size(42.dp)
              .clip(RoundedCornerShape(10.dp))
              .background((if (done) SuccessGreenColor else accent).copy(alpha = 0.14f))
              .border(1.dp, (if (done) SuccessGreenColor else accent).copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(icon, contentDescription = null, tint = if (done) SuccessGreenColor else accent, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "M${module.number} · ${module.subtitle}",
            style = MaterialTheme.typography.labelSmall,
            color = if (done) SuccessGreenColor else accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = module.title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = "$completedCount/$totalCount",
          style = TabularMonoMedium,
          color = if (done) SuccessGreenColor else tokens.textSecondary,
        )
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary)
      }

      Text(
        text = module.description,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      LinearProgressIndicator(
        progress = { if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        color = if (done) SuccessGreenColor else accent,
        trackColor = tokens.surfaceMuted,
      )
    }
  }
}
