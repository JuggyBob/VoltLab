package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedTextField
import com.example.catalog.ComponentCatalog
import com.example.data.SavedSubcircuitRecord
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.CustomComponentDefinition
import com.example.model.EditorPreferences
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationFidelity
import com.example.model.VisualizationMode
import com.example.subcircuit.SubcircuitClipboard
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
  savedSubcircuits: List<SavedSubcircuitRecord> = emptyList(),
  onToggleFavorite: (String) -> Unit = {},
  onSaveCustomComponent: (CustomComponentDefinition) -> Unit = {},
  onDeleteCustomComponent: (String) -> Unit = {},
  onToggleSubcircuitFavorite: (String, Boolean) -> Unit = { _, _ -> },
  onUpdateSubcircuitMetadata: (id: String, name: String, category: String, tags: List<String>, description: String) -> Unit = { _, _, _, _, _ -> },
  onDeleteSubcircuit: (String) -> Unit = {},
  onCopySubcircuitToClipboard: (HierarchicalSubcircuitDef) -> Unit = { SubcircuitClipboard.copy(it) },
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  var query by rememberSaveable { mutableStateOf("") }
  var selectedCategory by rememberSaveable { mutableStateOf<ComponentCategory?>(null) }
  var showFavoritesOnly by rememberSaveable { mutableStateOf(false) }
  var showCustomOnly by rememberSaveable { mutableStateOf(false) }
  var showSubcircuitsOnly by rememberSaveable { mutableStateOf(false) }
  var showCustomBuilder by rememberSaveable { mutableStateOf(false) }
  var previewMode by rememberSaveable { mutableStateOf(visualizationMode) }
  var inspectedTypeId by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingDeleteCustomId by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingDeleteSubId by rememberSaveable { mutableStateOf<String?>(null) }
  var editingSubId by rememberSaveable { mutableStateOf<String?>(null) }
  var copiedSubToastId by rememberSaveable { mutableStateOf<String?>(null) }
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

  val filteredSubcircuits =
    remember(savedSubcircuits, query, strings) {
      val loc = strings.language.locale
      val q = query.trim().lowercase(loc)
      if (q.isEmpty()) savedSubcircuits
      else savedSubcircuits.filter { s ->
        s.name.lowercase(loc).contains(q) ||
          s.shortPrefix.lowercase(loc).contains(q) ||
          s.category.lowercase(loc).contains(q) ||
          s.description.lowercase(loc).contains(q) ||
          s.tags.any { it.lowercase(loc).contains(q) }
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
          Text(
            text = strings["palette_custom_chip"].substringBefore(" ("),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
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
        selected = selectedCategory == null && !showFavoritesOnly && !showCustomOnly && !showSubcircuitsOnly,
        label = strings.format("common_all_count", ComponentCatalog.all.size),
        onClick = {
          selectedCategory = null
          showFavoritesOnly = false
          showCustomOnly = false
          showSubcircuitsOnly = false
        },
      )
      VoltLabFilterChip(
        selected = showFavoritesOnly && !showCustomOnly && !showSubcircuitsOnly,
        label = strings.format("palette_favorites_chip", preferences.favoriteComponentIds.size),
        leadingColor = WarningAmberColor,
        onClick = {
          showFavoritesOnly = !showFavoritesOnly
          showCustomOnly = false
          showSubcircuitsOnly = false
        },
        modifier = Modifier.testTag("library_favorites_chip"),
      )
      VoltLabFilterChip(
        selected = showSubcircuitsOnly,
        label = strings.format("sublib_tab_label", savedSubcircuits.size),
        leadingColor = MaterialTheme.colorScheme.primary,
        onClick = {
          showSubcircuitsOnly = !showSubcircuitsOnly
          showCustomOnly = false
          showFavoritesOnly = false
        },
        modifier = Modifier.testTag("library_subcircuits_chip"),
      )
      VoltLabFilterChip(
        selected = showCustomOnly,
        label = strings.format("library_tab_custom", preferences.customComponents.size),
        onClick = {
          showCustomOnly = !showCustomOnly
          showFavoritesOnly = false
          showSubcircuitsOnly = false
        },
        modifier = Modifier.testTag("library_custom_chip"),
      )
      ComponentCategory.entries.forEach { cat ->
        VoltLabFilterChip(
          selected = selectedCategory == cat && !showCustomOnly && !showSubcircuitsOnly,
          label = strings.componentCategoryShort(cat),
          onClick = {
            selectedCategory = if (selectedCategory == cat) null else cat
            showCustomOnly = false
            showSubcircuitsOnly = false
          },
        )
      }
    }

    VoltLabSectionHeader(
      title =
        when {
          showSubcircuitsOnly -> strings["sublib_header"]
          showCustomOnly -> strings["library_custom_header"]
          showFavoritesOnly -> strings["library_favorites_header"]
          else -> selectedCategory?.let { strings.componentCategory(it).uppercase(strings.language.locale) } ?: strings["library_all_categories"]
        },
      trailing =
        when {
          showSubcircuitsOnly -> strings.format("sublib_count", filteredSubcircuits.size)
          showCustomOnly -> strings.format("library_blocks_count", filteredCustom.size)
          else -> strings.format("library_models_count", items.size)
        },
    )

    if (showSubcircuitsOnly) {
      if (filteredSubcircuits.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          VoltLabEmptyState(
            icon = Icons.Rounded.Memory,
            title = if (savedSubcircuits.isEmpty()) strings["sublib_empty_title"] else strings["library_empty_title"],
            subtitle = if (savedSubcircuits.isEmpty()) strings["sublib_empty_sub"] else strings["library_empty_sub"],
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredSubcircuits, key = { it.id }) { rec ->
            val favHaptic = com.example.ui.components.rememberVoltLabHaptic()
            val favTint by animateColorAsState(
              targetValue = if (rec.isFavorite) WarningAmberColor else tokens.textSecondary,
              animationSpec = com.example.ui.components.VoltLabMotion.spec(tokens.animationsEnabled, 180),
              label = "sub_fav_tint_${rec.id}",
            )
            val favScale by animateFloatAsState(
              targetValue = if (rec.isFavorite) 1.15f else 1f,
              animationSpec = com.example.ui.components.VoltLabMotion.snappySpring(tokens.animationsEnabled),
              label = "sub_fav_scale_${rec.id}",
            )
            VoltLabPanelCard(
              cornerRadius = 12.dp,
              modifier = Modifier.fillMaxWidth().animateItem().testTag("sublib_card_${rec.id}"),
            ) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = "${rec.shortPrefix} • ${rec.name} (v${rec.version})",
                      style = MaterialTheme.typography.titleSmall,
                      color = tokens.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${rec.category} • ${rec.definition.pins.size} pins • ${rec.definition.internalComponents.size} parts • ${strings.format("sublib_used_count", rec.usageCount)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                  }
                  IconButton(
                    onClick = {
                      favHaptic.tick()
                      onToggleSubcircuitFavorite(rec.id, rec.isFavorite)
                    },
                  ) {
                    Icon(
                      imageVector = if (rec.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                      contentDescription = strings["sublib_cd_fav"],
                      tint = favTint,
                      modifier = Modifier.scale(favScale),
                    )
                  }
                }
                if (rec.description.isNotBlank()) {
                  Text(rec.description, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (rec.tags.isNotEmpty()) {
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    rec.tags.forEach { t ->
                      Surface(shape = RoundedCornerShape(6.dp), color = tokens.accentSoftFill) {
                        Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                      }
                    }
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Button(
                    onClick = {
                      favHaptic.confirm()
                      onCopySubcircuitToClipboard(rec.definition)
                      copiedSubToastId = rec.id
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("sublib_copy_${rec.id}"),
                  ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (copiedSubToastId == rec.id) strings["sublib_copied"] else strings["sublib_copy_btn"], style = MaterialTheme.typography.labelMedium)
                  }
                  IconButton(onClick = { editingSubId = rec.id }) {
                    Icon(Icons.Rounded.Edit, contentDescription = strings["sublib_edit_title"], tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                  }
                  IconButton(onClick = { pendingDeleteSubId = rec.id }) {
                    Icon(Icons.Rounded.Delete, contentDescription = strings["common_delete"], tint = ErrorRedColor, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
      }
    } else if (showCustomOnly) {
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

  editingSubId?.let { editId ->
    val target = savedSubcircuits.firstOrNull { it.id == editId }
    if (target != null) {
      var name by rememberSaveable(editId) { mutableStateOf(target.name) }
      var category by rememberSaveable(editId) { mutableStateOf(target.category) }
      var tagsStr by rememberSaveable(editId) { mutableStateOf(target.tags.joinToString(", ")) }
      var desc by rememberSaveable(editId) { mutableStateOf(target.description) }
      VoltLabDialog(
        onDismissRequest = { editingSubId = null },
        title = strings["sublib_edit_title"],
        subtitle = strings.format("sublib_edit_sub", target.version + 1),
        buttons = {
          TextButton(onClick = { editingSubId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(6.dp))
          Button(
            onClick = {
              onUpdateSubcircuitMetadata(
                target.id,
                name,
                category,
                tagsStr.split(",").map { it.trim() }.filter { it.isNotBlank() },
                desc,
              )
              editingSubId = null
            },
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_save"]) }
        },
      ) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings["sublib_field_name"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(strings["sublib_field_category"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tagsStr, onValueChange = { tagsStr = it }, label = { Text(strings["sublib_field_tags"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings["sublib_field_desc"]) }, minLines = 2, modifier = Modifier.fillMaxWidth())
      }
    } else {
      editingSubId = null
    }
  }

  pendingDeleteSubId?.let { delId ->
    val target = savedSubcircuits.firstOrNull { it.id == delId }
    if (target != null) {
      VoltLabDialog(
        onDismissRequest = { pendingDeleteSubId = null },
        title = strings["sublib_delete_title"],
        subtitle = strings.format("sublib_delete_sub", target.name),
        buttons = {
          TextButton(onClick = { pendingDeleteSubId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(6.dp))
          Button(
            onClick = {
              onDeleteSubcircuit(target.id)
              pendingDeleteSubId = null
            },
            colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_delete"]) }
        },
      ) {}
    } else {
      pendingDeleteSubId = null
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
      IconButton(onClick = onToggleFavorite) {
        Icon(
          imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
          contentDescription = strings.format("palette_cd_fav", locName),
          tint = if (isFavorite) WarningAmberColor else tokens.textSecondary,
          modifier = Modifier.size(20.dp),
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
