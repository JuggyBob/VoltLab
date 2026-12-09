package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.example.model.PlacedComponent
import com.example.model.VisualizationMode
import com.example.ui.render.RealisticComponentRenderer
import com.example.ui.render.SchematicSymbolRenderer
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun ComponentPaletteSheet(
  visualizationMode: VisualizationMode,
  onSelectComponent: (ComponentDefinition) -> Unit,
  onInspectInfo: (ComponentDefinition) -> Unit,
  onDismiss: () -> Unit,
  favoriteIds: Set<String> = emptySet(),
  recentIds: List<String> = emptyList(),
  customComponents: List<CustomComponentDefinition> = emptyList(),
  onToggleFavorite: (String) -> Unit = {},
  onSelectCustomComponent: ((CustomComponentDefinition) -> Unit)? = null,
  onCreateCustomComponent: (() -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<ComponentCategory?>(null) }
  var showFavoritesOnly by remember { mutableStateOf(false) }
  var showCustomTab by remember { mutableStateOf(false) }

  val filtered =
    remember(query, selectedCategory, showFavoritesOnly, favoriteIds, catalog) {
      ComponentCatalog.search(query, selectedCategory, catalog).let { list ->
        if (showFavoritesOnly) list.filter { it.typeId in favoriteIds } else list
      }
    }
  val recentDefs = remember(recentIds) { recentIds.mapNotNull { ComponentCatalog.find(it) }.take(5) }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(strings["palette_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
          Text(strings["palette_subtitle"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
        Text(
          text =
            if (showCustomTab) strings.format("palette_custom_count", customComponents.size)
            else strings.format("palette_models_count", filtered.size),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      VoltLabSearchField(
        value = query,
        onValueChange = { query = it; showCustomTab = false },
        placeholder = strings["palette_search_placeholder"],
        testTag = "palette_search_input",
      )

      if (recentDefs.isNotEmpty() && query.isBlank() && !showCustomTab) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings["palette_recent"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          recentDefs.forEach { def ->
            VoltLabFilterChip(
              selected = false,
              label = "+ ${catalog.componentName(def)}",
              onClick = { onSelectComponent(def) },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        VoltLabFilterChip(
          selected = selectedCategory == null && !showFavoritesOnly && !showCustomTab,
          label = strings.format("common_all_count", ComponentCatalog.all.size),
          onClick = {
            selectedCategory = null
            showFavoritesOnly = false
            showCustomTab = false
          },
        )
        VoltLabFilterChip(
          selected = showFavoritesOnly && !showCustomTab,
          label = strings.format("palette_favorites_chip", favoriteIds.size),
          leadingColor = WarningAmberColor,
          onClick = {
            showFavoritesOnly = !showFavoritesOnly
            showCustomTab = false
          },
          modifier = Modifier.testTag("palette_favorites_chip"),
        )
        VoltLabFilterChip(
          selected = showCustomTab,
          label = strings.format("palette_custom_chip", customComponents.size),
          onClick = {
            showCustomTab = !showCustomTab
            showFavoritesOnly = false
          },
          modifier = Modifier.testTag("palette_custom_chip"),
        )
        ComponentCategory.entries.forEach { cat ->
          VoltLabFilterChip(
            selected = selectedCategory == cat && !showCustomTab,
            label = strings.componentCategoryShort(cat),
            onClick = {
              selectedCategory = if (selectedCategory == cat) null else cat
              showCustomTab = false
            },
          )
        }
      }

      if (showCustomTab) {
        Column(modifier = Modifier.fillMaxWidth().height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (onCreateCustomComponent != null) {
            OutlinedButton(
              onClick = onCreateCustomComponent,
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.fillMaxWidth().testTag("palette_new_custom_btn"),
            ) {
              Icon(Icons.Rounded.Add, null)
              Text(strings["palette_new_custom_btn"])
            }
          }
          if (customComponents.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
              Text(strings["palette_custom_empty"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
          } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              items(customComponents, key = { it.id }) { custom ->
                VoltLabPanelCard(
                  onClick = { onSelectCustomComponent?.invoke(custom) },
                  cornerRadius = 10.dp,
                  containerColor = tokens.surfaceMuted,
                ) {
                  Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                      Text("${custom.shortPrefix} • ${custom.name}", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                      Text(strings.customBehaviorLabel(custom.behavior), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    }
                    Icon(Icons.Rounded.Add, contentDescription = strings["palette_cd_insert"], tint = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }
          }
        }
      } else if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
          VoltLabEmptyState(
            icon = Icons.Rounded.SearchOff,
            title = strings["palette_empty_title"],
            subtitle = strings["palette_empty_sub"],
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(390.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filtered, key = { it.typeId }) { def ->
            PaletteItemRow(
              def = def,
              displayName = catalog.componentName(def),
              displaySummary = catalog.componentSummary(def),
              visualizationMode = visualizationMode,
              isFavorite = def.typeId in favoriteIds,
              onToggleFavorite = { onToggleFavorite(def.typeId) },
              onInsert = { onSelectComponent(def) },
              onInfo = { onInspectInfo(def) },
            )
          }
          item { Spacer(Modifier.height(16.dp)) }
        }
      }
    }
  }
}

@Composable
private fun PaletteItemRow(
  def: ComponentDefinition,
  displayName: String,
  displaySummary: String,
  visualizationMode: VisualizationMode,
  isFavorite: Boolean,
  onToggleFavorite: () -> Unit,
  onInsert: () -> Unit,
  onInfo: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val strokeColor = tokens.textPrimary
  val accentColor = MaterialTheme.colorScheme.primary
  val sample = remember(def.typeId) {
    PlacedComponent("p", def.typeId, def.defaultPrefix, 0f, 0f, params = def.params.associate { it.key to it.defaultValue })
  }
  VoltLabPanelCard(
    onClick = onInsert,
    cornerRadius = 10.dp,
    containerColor = tokens.surfaceMuted,
    modifier = Modifier.fillMaxWidth().testTag("palette_item_${def.typeId}"),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.canvasBg)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(44.dp).clipToBounds()) {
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
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(displaySummary, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
        Icon(
          imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
          contentDescription = strings.format("palette_cd_fav", displayName),
          tint = if (isFavorite) WarningAmberColor else tokens.textSecondary,
        )
      }
      VoltLabToolbarIconButton(
        icon = Icons.Rounded.Info,
        contentDescription = strings.format("palette_cd_info", displayName),
        onClick = onInfo,
      )
      VoltLabToolbarIconButton(
        icon = Icons.Rounded.Add,
        contentDescription = strings.format("palette_cd_insert_named", displayName),
        tint = MaterialTheme.colorScheme.primary,
        active = true,
        onClick = onInsert,
      )
    }
  }
}
