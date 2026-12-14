package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.CustomComponentDefinition
import com.example.model.EditorPreferences
import com.example.model.PlacedComponent
import com.example.model.SimulationFidelity
import com.example.model.VisualizationMode
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.CustomComponentBuilderDialog
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.render.RealisticComponentRenderer
import com.example.ui.render.SchematicSymbolRenderer
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun LibraryScreen(
  visualizationMode: VisualizationMode,
  modifier: Modifier = Modifier,
  preferences: EditorPreferences = EditorPreferences(),
  onToggleFavorite: (String) -> Unit = {},
  onSaveCustomComponent: (CustomComponentDefinition) -> Unit = {},
  onDeleteCustomComponent: (String) -> Unit = {},
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  var query by rememberSaveable { mutableStateOf("") }
  var selectedCategory by rememberSaveable { mutableStateOf<ComponentCategory?>(null) }
  var showFavoritesOnly by rememberSaveable { mutableStateOf(false) }
  var showCustomOnly by rememberSaveable { mutableStateOf(false) }
  var showCustomBuilder by rememberSaveable { mutableStateOf(false) }
  var previewMode by rememberSaveable { mutableStateOf(visualizationMode) }
  var inspectedTypeId by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingDeleteCustomId by rememberSaveable { mutableStateOf<String?>(null) }
  val inspectedDef = remember(inspectedTypeId) { inspectedTypeId?.let { ComponentCatalog.find(it) } }

  val items =
    remember(query, selectedCategory, showFavoritesOnly, preferences.favoriteComponentIds, catalog) {
      ComponentCatalog.search(query, selectedCategory, catalog).let { list ->
        if (showFavoritesOnly) list.filter { it.typeId in preferences.favoriteComponentIds } else list
      }
    }

  val filteredCustom =
    remember(preferences.customComponents, query, strings) {
      val loc = strings.language.locale
      val q = query.trim().lowercase(loc)
      if (q.isEmpty()) preferences.customComponents
      else preferences.customComponents.filter { c ->
        c.name.lowercase(loc).contains(q) ||
          c.shortPrefix.lowercase(loc).contains(q) ||
          c.description.lowercase(loc).contains(q) ||
          strings.customBehaviorLabel(c.behavior).lowercase(loc).contains(q)
      }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.AutoMirrored.Rounded.MenuBook,
      title = strings["library_title"],
      subtitle = "${strings.format("library_models_count", ComponentCatalog.all.size)} • ${strings.format("palette_custom_count", preferences.customComponents.size)}",
      trailing = {
        Button(
          onClick = { showCustomBuilder = true },
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("library_new_custom_btn"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings["palette_custom_chip"].substringBefore(" ("), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
      },
    )

    VoltLabSegmentedControl(
      items = VisualizationMode.entries,
      selected = previewMode,
      labelProvider = { strings.format("library_preview_mode", strings.visModeLabel(it)) },
      onSelect = { previewMode = it },
    )

    VoltLabSearchField(
      value = query,
      onValueChange = { query = it },
      placeholder = strings["library_search_placeholder"],
      testTag = "library_search_input",
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabFilterChip(
        selected = selectedCategory == null && !showFavoritesOnly && !showCustomOnly,
        label = strings.format("common_all_count", ComponentCatalog.all.size),
        onClick = {
          selectedCategory = null
          showFavoritesOnly = false
          showCustomOnly = false
        },
      )
      VoltLabFilterChip(
        selected = showFavoritesOnly && !showCustomOnly,
        label = strings.format("palette_favorites_chip", preferences.favoriteComponentIds.size),
        leadingColor = WarningAmberColor,
        onClick = {
          showFavoritesOnly = !showFavoritesOnly
          showCustomOnly = false
        },
        modifier = Modifier.testTag("library_favorites_chip"),
      )
      VoltLabFilterChip(
        selected = showCustomOnly,
        label = strings.format("library_tab_custom", preferences.customComponents.size),
        onClick = {
          showCustomOnly = !showCustomOnly
          showFavoritesOnly = false
        },
        modifier = Modifier.testTag("library_custom_chip"),
      )
      ComponentCategory.entries.forEach { cat ->
        VoltLabFilterChip(
          selected = selectedCategory == cat && !showCustomOnly,
          label = strings.componentCategoryShort(cat),
          onClick = {
            selectedCategory = if (selectedCategory == cat) null else cat
            showCustomOnly = false
          },
        )
      }
    }

    VoltLabSectionHeader(
      title =
        when {
          showCustomOnly -> strings["library_custom_header"]
          showFavoritesOnly -> strings["library_favorites_header"]
          else -> selectedCategory?.let { strings.componentCategory(it).uppercase(strings.language.locale) } ?: strings["library_all_categories"]
        },
      trailing = if (showCustomOnly) strings.format("library_blocks_count", filteredCustom.size) else strings.format("library_models_count", items.size),
    )

    if (showCustomOnly) {
      if (preferences.customComponents.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          VoltLabEmptyState(
            icon = Icons.Rounded.Add,
            title = strings["library_custom_empty_title"],
            subtitle = strings["library_custom_empty_sub"],
          )
        }
      } else if (filteredCustom.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          VoltLabEmptyState(
            icon = Icons.Rounded.SearchOff,
            title = strings["library_empty_title"],
            subtitle = strings["library_empty_sub"],
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredCustom, key = { it.id }) { custom ->
            VoltLabPanelCard(cornerRadius = 11.dp, modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text("${custom.shortPrefix} • ${custom.name}", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                  Text("${strings.customBehaviorLabel(custom.behavior)} — ${custom.description}", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                }
                IconButton(
                  onClick = { pendingDeleteCustomId = custom.id },
                  modifier = Modifier.testTag("library_delete_custom_${custom.id}"),
                ) {
                  Icon(Icons.Rounded.Delete, contentDescription = strings["library_cd_delete_custom"], tint = ErrorRedColor)
                }
              }
            }
          }
        }
      }
    } else if (items.isEmpty()) {
      Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        VoltLabEmptyState(
          icon = Icons.Rounded.SearchOff,
          title = strings["library_empty_title"],
          subtitle = strings["library_empty_sub"],
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items, key = { it.typeId }) { def ->
          LibraryComponentCard(
            def = def,
            visualizationMode = previewMode,
            isFavorite = def.typeId in preferences.favoriteComponentIds,
            onToggleFavorite = { onToggleFavorite(def.typeId) },
            onClick = { inspectedTypeId = def.typeId },
          )
        }
      }
    }
  }

  inspectedDef?.let { def ->
    ComponentInfoSheet(definition = def, onDismiss = { inspectedTypeId = null })
  }

  if (showCustomBuilder) {
    CustomComponentBuilderDialog(
      onSaveCustomComponent = onSaveCustomComponent,
      onDismiss = { showCustomBuilder = false },
    )
  }

  pendingDeleteCustomId?.let { delId ->
    val target = preferences.customComponents.firstOrNull { it.id == delId }
    if (target != null) {
      VoltLabDialog(
        onDismissRequest = { pendingDeleteCustomId = null },
        title = strings["library_delete_custom_title"],
        subtitle = strings.format("library_delete_custom_sub", target.name),
        buttons = {
          TextButton(onClick = { pendingDeleteCustomId = null }) {
            Text(strings["common_cancel"])
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              onDeleteCustomComponent(target.id)
              pendingDeleteCustomId = null
            },
            colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.testTag("library_confirm_delete_custom_btn"),
          ) {
            Text(strings["common_delete"])
          }
        },
      ) {}
    } else {
      pendingDeleteCustomId = null
    }
  }
}

@Composable
private fun LibraryComponentCard(
  def: ComponentDefinition,
  visualizationMode: VisualizationMode,
  isFavorite: Boolean,
  onToggleFavorite: () -> Unit,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locName = remember(def.typeId, catalog) { catalog.componentName(def) }
  val locSummary = remember(def.typeId, catalog) { catalog.componentSummary(def) }
  val strokeColor = tokens.textPrimary
  val accentColor = MaterialTheme.colorScheme.primary
  val sample = remember(def.typeId) {
    PlacedComponent("lib", def.typeId, def.defaultPrefix, 0f, 0f, params = def.params.associate { it.key to it.defaultValue })
  }
  val fidelityColor =
    when (def.fidelity) {
      SimulationFidelity.FULL_ELECTRICAL -> SuccessGreenColor
      SimulationFidelity.MIXED_SIGNAL -> MaterialTheme.colorScheme.primary
      SimulationFidelity.BEHAVIORAL_FIRMWARE -> WarningAmberColor
      SimulationFidelity.PASSIVE_HELPER -> tokens.textSecondary
    }

  VoltLabPanelCard(
    onClick = onClick,
    cornerRadius = 11.dp,
    modifier = Modifier.fillMaxWidth().testTag("library_card_${def.typeId}"),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.canvasBg)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(50.dp).clipToBounds()) {
          val (cellPx, tx, ty) = SchematicSymbolRenderer.computePreviewTransform(def, size.width, size.height)
          translate(tx, ty) {
            if (visualizationMode == VisualizationMode.REALISTIC && def.supportsRealisticMode) {
              with(RealisticComponentRenderer) {
                drawRealisticComponent(sample, def, cellPx, strokeColor, accentColor, null, 0f)
              }
            } else {
              with(SchematicSymbolRenderer) {
                drawSchematicComponent(sample, def, cellPx, strokeColor, accentColor, null, 0f)
              }
            }
          }
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = locName,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            color = fidelityColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, fidelityColor.copy(alpha = 0.30f)),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = strings.simulationFidelity(def.fidelity),
              style = MaterialTheme.typography.labelSmall,
              color = fidelityColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = locSummary,
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = strings.format("library_card_meta", def.pins.size, def.params.size, strings.componentCategoryShort(def.category)),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary.copy(alpha = 0.85f),
        )
      }
      IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
        Icon(
          imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
          contentDescription = strings.format("palette_cd_fav", locName),
          tint = if (isFavorite) WarningAmberColor else tokens.textSecondary,
        )
      }
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = tokens.textSecondary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
