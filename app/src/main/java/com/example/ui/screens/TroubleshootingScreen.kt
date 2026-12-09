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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catalog.TroubleshootingCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.EditorPreferences
import com.example.model.TroubleDifficulty
import com.example.model.TroubleshootingChallenge
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun TroubleshootingScreen(
  preferences: EditorPreferences,
  onOpenChallenge: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val allChallenges = remember { TroubleshootingCatalog.all }
  val categories = remember { TroubleshootingCatalog.categories }

  var searchQuery by remember { mutableStateOf("") }
  var selectedDiff by remember { mutableStateOf<TroubleDifficulty?>(null) }
  var selectedCategory by remember { mutableStateOf<String?>(null) }
  var showUnsolvedOnly by remember { mutableStateOf(false) }
  var showMultiFaultOnly by remember { mutableStateOf(false) }

  val solvedCount = remember(preferences.troubleSolvedIds, allChallenges) {
    allChallenges.count { it.id in preferences.troubleSolvedIds }
  }

  val filtered = remember(
    allChallenges,
    searchQuery,
    selectedDiff,
    selectedCategory,
    showUnsolvedOnly,
    showMultiFaultOnly,
    preferences.troubleSolvedIds,
    catalog,
  ) {
    val q = searchQuery.trim().lowercase()
    allChallenges.filter { c ->
      val loc = catalog.challenge(c)
      val diffOk = selectedDiff == null || c.difficulty == selectedDiff
      val catOk = selectedCategory == null || c.category == selectedCategory
      val unsolvedOk = !showUnsolvedOnly || c.id !in preferences.troubleSolvedIds
      val multiOk = !showMultiFaultOnly || c.faultCount > 1
      val searchOk =
        q.isEmpty() ||
          c.title.lowercase().contains(q) ||
          c.category.lowercase().contains(q) ||
          c.symptomSummary.lowercase().contains(q) ||
          loc.title.lowercase().contains(q) ||
          loc.category.lowercase().contains(q) ||
          loc.symptomSummary.lowercase().contains(q)
      diffOk && catOk && unsolvedOk && multiOk && searchOk
    }
  }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Spacer(Modifier.height(6.dp))

    // Top Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      VoltLabToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = strings["common_back"],
        onClick = onNavigateBack,
        modifier = Modifier.testTag("trouble_back_btn"),
      )
      Box(
        modifier =
          Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(WarningAmberColor.copy(alpha = 0.14f))
            .border(1.dp, WarningAmberColor.copy(alpha = 0.4f), RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Build, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(19.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(strings["trouble_title"], style = MaterialTheme.typography.headlineMedium, color = tokens.textPrimary)
        Text(
          strings.format("trouble_repaired_sub", solvedCount, allChallenges.size),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }
    }

    // Lab Progress Banner
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(strings["trouble_cert_header"], style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
            Text(
              strings["trouble_cert_sub"],
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
          }
          Spacer(Modifier.width(8.dp))
          Text(
            "${(solvedCount * 100 / allChallenges.size.coerceAtLeast(1))}%",
            style = MaterialTheme.typography.titleMedium,
            color = if (solvedCount == allChallenges.size) SuccessGreenColor else MaterialTheme.colorScheme.primary,
          )
        }
        LinearProgressIndicator(
          progress = { (solvedCount.toFloat() / allChallenges.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
          color = if (solvedCount == allChallenges.size) SuccessGreenColor else WarningAmberColor,
          trackColor = tokens.surfaceMuted,
        )
      }
    }

    VoltLabSearchField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = strings["trouble_search_placeholder"],
      testTag = "trouble_search_input",
    )

    // Difficulty & Mode Filter Row
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabFilterChip(
        selected = selectedDiff == null && !showUnsolvedOnly && !showMultiFaultOnly,
        label = strings.format("trouble_tab_all", allChallenges.size),
        onClick = {
          selectedDiff = null
          showUnsolvedOnly = false
          showMultiFaultOnly = false
        },
      )
      VoltLabFilterChip(
        selected = showUnsolvedOnly,
        label = strings.format("trouble_unsolved_chip", allChallenges.size - solvedCount),
        leadingColor = WarningAmberColor,
        onClick = { showUnsolvedOnly = !showUnsolvedOnly },
      )
      VoltLabFilterChip(
        selected = showMultiFaultOnly,
        label = strings.format("trouble_multifault_chip", allChallenges.count { it.faultCount > 1 }),
        leadingColor = ErrorRedColor,
        onClick = { showMultiFaultOnly = !showMultiFaultOnly },
        modifier = Modifier.testTag("trouble_filter_multifault"),
      )
      TroubleDifficulty.entries.forEach { diff ->
        VoltLabFilterChip(
          selected = selectedDiff == diff,
          label = "${strings.troubleDifficultyLabel(diff)} (${TroubleshootingCatalog.byDifficulty(diff).size})",
          leadingColor = difficultyColor(diff),
          onClick = { selectedDiff = if (selectedDiff == diff) null else diff },
          modifier = Modifier.testTag("trouble_filter_${diff.name.lowercase()}"),
        )
      }
    }

    // Topic Filter Strip
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      VoltLabFilterChip(
        selected = selectedCategory == null,
        label = strings["trouble_all_topics"],
        onClick = { selectedCategory = null },
      )
      categories.forEach { cat ->
        val locCat = remember(cat, catalog) {
          val sample = allChallenges.first { it.category == cat }
          catalog.challenge(sample).category
        }
        VoltLabFilterChip(
          selected = selectedCategory == cat,
          label = locCat,
          onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
        )
      }
    }

    VoltLabSectionHeader(title = strings["trouble_challenges_header"], trailing = strings.format("projects_shown_count", filtered.size))

    if (filtered.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        VoltLabEmptyState(
          icon = Icons.Rounded.Build,
          title = strings["trouble_empty_title"],
          subtitle = strings["trouble_empty_sub"],
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filtered, key = { it.id }) { challenge ->
          val solved = challenge.id in preferences.troubleSolvedIds
          val attempts = preferences.troubleAttempts[challenge.id] ?: 0
          ChallengeCard(
            challenge = challenge,
            solved = solved,
            attempts = attempts,
            onClick = { onOpenChallenge(challenge.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun ChallengeCard(
  challenge: TroubleshootingChallenge,
  solved: Boolean,
  attempts: Int,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locChallenge = remember(challenge, catalog) { catalog.challenge(challenge) }
  val diffCol = difficultyColor(challenge.difficulty)

  VoltLabPanelCard(
    onClick = onClick,
    cornerRadius = 12.dp,
    modifier = Modifier.fillMaxWidth().testTag("trouble_card_${challenge.id}"),
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = diffCol.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, diffCol.copy(alpha = 0.4f)),
          ) {
            Text(
              text = "${strings.troubleDifficultyBadge(challenge.difficulty)} • ${strings.troubleDifficultyLabel(challenge.difficulty)}",
              style = MaterialTheme.typography.labelSmall,
              color = diffCol,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
          ) {
            Text(
              text = locChallenge.category,
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          if (challenge.faultCount > 1) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = ErrorRedColor.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.35f)),
            ) {
              Text(
                text = strings.format("trouble_fault_count_badge", challenge.faultCount),
                style = MaterialTheme.typography.labelSmall,
                color = ErrorRedColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Spacer(Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (solved) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = strings["trouble_status_solved"], tint = SuccessGreenColor, modifier = Modifier.size(18.dp))
            Text(strings["trouble_status_solved"], style = MaterialTheme.typography.labelSmall, color = SuccessGreenColor)
          } else if (attempts > 0) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(15.dp))
            Text(strings.format("trouble_tries_count", attempts), style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
          }
          Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
        }
      }

      Text(locChallenge.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      Text(
        text = locChallenge.symptomSummary,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
      Text(
        text = strings.format("trouble_target_prefix", locChallenge.expectedBehavior),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private fun difficultyColor(diff: TroubleDifficulty): Color =
  when (diff) {
    TroubleDifficulty.BEGINNER -> SuccessGreenColor
    TroubleDifficulty.ELEMENTARY -> Color(0xFF38BDF8)
    TroubleDifficulty.INTERMEDIATE -> WarningAmberColor
    TroubleDifficulty.ADVANCED -> ErrorRedColor
  }
