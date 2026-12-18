package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CustomLabRepository
import com.example.i18n.LocalStrings
import com.example.model.CustomLabRecord
import com.example.model.CustomLabStatus
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabStatusPill
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch
import java.util.Locale

private enum class SavedLabsFilter {
  ALL,
  ACTIVE,
  SOLVED,
}

@Composable
fun SavedCustomLabsScreen(
  customLabRepository: CustomLabRepository,
  onOpenStudy: (String) -> Unit,
  onOpenBench: (String) -> Unit,
  onCreateNew: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val scope = rememberCoroutineScope()

  val savedLabs by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = emptyList())
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableStateOf(SavedLabsFilter.ALL) }
  var pendingDeleteLab by remember { mutableStateOf<CustomLabRecord?>(null) }

  val solvedCount = remember(savedLabs) { savedLabs.count { it.status == CustomLabStatus.SOLVED } }
  val activeCount = remember(savedLabs) { savedLabs.count { it.status != CustomLabStatus.SOLVED } }
  val cleanQuery = searchQuery.trim().lowercase(Locale.ROOT)

  val filteredLabs =
    remember(savedLabs, filter, cleanQuery) {
      savedLabs.filter { record ->
        val statusOk =
          when (filter) {
            SavedLabsFilter.ALL -> true
            SavedLabsFilter.ACTIVE -> record.status != CustomLabStatus.SOLVED
            SavedLabsFilter.SOLVED -> record.status == CustomLabStatus.SOLVED
          }
        val queryOk =
          cleanQuery.isEmpty() ||
            record.spec.title.lowercase(Locale.ROOT).contains(cleanQuery) ||
            record.spec.topicPrompt.lowercase(Locale.ROOT).contains(cleanQuery) ||
            record.spec.category.lowercase(Locale.ROOT).contains(cleanQuery) ||
            record.spec.summary.lowercase(Locale.ROOT).contains(cleanQuery)
        statusOk && queryOk
      }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.Bookmarks,
      title = strings["custom_labs_saved_header"],
      subtitle = strings.format("custom_labs_subtitle_stats", savedLabs.size, solvedCount),
      leading = {
        VoltLabToolbarIconButton(
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings["common_back"],
          onClick = onNavigateBack,
          modifier = Modifier.testTag("saved_labs_back_btn"),
        )
      },
      trailing = {
        VoltLabToolbarIconButton(
          icon = Icons.Rounded.AutoAwesome,
          contentDescription = strings["custom_lab_saved_create_btn"],
          onClick = onCreateNew,
          modifier = Modifier.testTag("saved_labs_create_btn"),
        )
      },
    )

    if (savedLabs.isNotEmpty()) {
      VoltLabSearchField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = strings["custom_lab_saved_search_placeholder"],
        testTag = "saved_custom_labs_search_input",
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        VoltLabFilterChip(
          selected = filter == SavedLabsFilter.ALL,
          label = strings.format("trouble_tab_all", savedLabs.size),
          onClick = { filter = SavedLabsFilter.ALL },
          modifier = Modifier.testTag("custom_labs_filter_all"),
        )
        VoltLabFilterChip(
          selected = filter == SavedLabsFilter.ACTIVE,
          label = strings.format("custom_labs_filter_active", activeCount),
          leadingColor = WarningAmberColor,
          onClick = { filter = SavedLabsFilter.ACTIVE },
          modifier = Modifier.testTag("custom_labs_filter_active"),
        )
        VoltLabFilterChip(
          selected = filter == SavedLabsFilter.SOLVED,
          label = strings.format("custom_labs_filter_solved", solvedCount),
          leadingColor = SuccessGreenColor,
          onClick = { filter = SavedLabsFilter.SOLVED },
          modifier = Modifier.testTag("custom_labs_filter_solved"),
        )
      }

      VoltLabSectionHeader(
        title = strings["custom_labs_saved_header"],
        trailing = strings.format("projects_shown_count", filteredLabs.size),
      )
    }

    if (filteredLabs.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        VoltLabEmptyState(
          icon = Icons.Rounded.AutoAwesome,
          title = strings["custom_labs_empty_title"],
          subtitle = if (savedLabs.isEmpty()) strings["custom_labs_empty_sub"] else strings["custom_lab_saved_empty_filtered"],
          action =
            if (savedLabs.isEmpty()) {
              {
                Button(
                  onClick = onCreateNew,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("saved_labs_empty_create_btn"),
                ) {
                  Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(strings["custom_lab_saved_create_btn"])
                }
              }
            } else null,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filteredLabs, key = { it.spec.id }) { record ->
          SavedCustomLabCard(
            record = record,
            onOpenStudy = { onOpenStudy(record.spec.id) },
            onOpenBench = { onOpenBench(record.spec.id) },
            onDelete = { pendingDeleteLab = record },
          )
        }
      }
    }
  }

  pendingDeleteLab?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteLab = null },
      containerColor = tokens.surfaceElevated,
      title = { Text(strings["custom_lab_delete_title"], color = tokens.textPrimary) },
      text = { Text(strings.format("custom_lab_delete_msg", target.spec.title), color = tokens.textSecondary) },
      confirmButton = {
        TextButton(
          onClick = {
            scope.launch { customLabRepository.deleteLab(target.spec.id) }
            pendingDeleteLab = null
          },
          modifier = Modifier.testTag("custom_lab_confirm_delete_btn"),
        ) {
          Text(strings["common_delete"], color = ErrorRedColor)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteLab = null }) {
          Text(strings["common_cancel"])
        }
      },
    )
  }
}

@Composable
private fun SavedCustomLabCard(
  record: CustomLabRecord,
  onOpenStudy: () -> Unit,
  onOpenBench: () -> Unit,
  onDelete: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val diffCol = customLabDifficultyColor(record.spec.difficulty)
  val knowCol = knowledgeLevelColor(record.spec.knowledgeLevel, tokens.isLight)
  val statusCol = customLabStatusColor(record.status, tokens.isLight)

  VoltLabPanelCard(
    onClick = onOpenBench,
    cornerRadius = 14.dp,
    modifier = Modifier.fillMaxWidth().testTag("custom_lab_card_${record.spec.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CompactBadge(text = strings.customLabDifficultyLabel(record.spec.difficulty), color = diffCol)
          CompactBadge(text = strings.knowledgeLevelLabel(record.spec.knowledgeLevel), color = knowCol)
        }
        Spacer(Modifier.width(6.dp))
        VoltLabStatusPill(
          text = strings.customLabStatusLabel(record.status),
          color = statusCol,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = record.spec.title,
          style = MaterialTheme.typography.titleSmall,
          color = tokens.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = record.spec.summary.ifBlank { record.spec.topicPrompt },
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = strings.format("custom_lab_card_meta", record.spec.category, record.attempts),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.7f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onOpenStudy,
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_study_btn_${record.spec.id}"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(5.dp))
          Text(strings["custom_lab_btn_study"], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = onOpenBench,
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_open_btn_${record.spec.id}"),
        ) {
          Icon(
            imageVector = if (record.status == CustomLabStatus.SOLVED) Icons.Rounded.Build else Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = if (record.status == CustomLabStatus.SOLVED) strings["custom_lab_btn_reopen"] else strings["custom_lab_btn_open_lab"],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        VoltLabToolbarIconButton(
          icon = Icons.Rounded.DeleteOutline,
          contentDescription = strings["common_delete"],
          tint = ErrorRedColor,
          buttonSize = 48.dp,
          onClick = onDelete,
          modifier = Modifier.testTag("custom_lab_delete_btn_${record.spec.id}"),
        )
      }
    }
  }
}
