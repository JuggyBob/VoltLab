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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catalog.DemoCircuitsCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.DemoCircuit
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun DemosScreen(
  onOpenDemo: (DemoCircuit) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val categories = remember { DemoCircuitsCatalog.all.map { it.category }.distinct() }
  var selectedCategory by remember { mutableStateOf<String?>(null) }

  val filtered =
    remember(selectedCategory) {
      if (selectedCategory == null) DemoCircuitsCatalog.all
      else DemoCircuitsCatalog.all.filter { it.category == selectedCategory }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        modifier =
          Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(tokens.accentSoftFill)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
      }
      Column {
        Text(strings["demos_title"], style = MaterialTheme.typography.headlineMedium, color = tokens.textPrimary)
        Text(
          strings.format("demos_subtitle", DemoCircuitsCatalog.all.size),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabFilterChip(
        selected = selectedCategory == null,
        label = strings.format("demos_cat_all", DemoCircuitsCatalog.all.size),
        onClick = { selectedCategory = null },
      )
      categories.forEach { cat ->
        val locCat = remember(cat, catalog) {
          val sample = DemoCircuitsCatalog.all.first { it.category == cat }
          catalog.demo(sample).category
        }
        VoltLabFilterChip(
          selected = selectedCategory == cat,
          label = locCat,
          onClick = { selectedCategory = cat },
        )
      }
    }

    val selectedCatLabel =
      remember(selectedCategory, catalog) {
        val cat = selectedCategory ?: return@remember null
        val sample = DemoCircuitsCatalog.all.firstOrNull { it.category == cat }
        if (sample != null) catalog.demo(sample).category else cat
      }
    VoltLabSectionHeader(
      title = selectedCatLabel?.uppercase(strings.language.locale) ?: strings["demos_header_all"],
      trailing = strings.format("demos_circuits_count", filtered.size),
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(filtered, key = { it.id }) { demo ->
        DemoCard(demo = demo, onOpen = { onOpenDemo(demo) })
      }
    }
  }
}

@Composable
private fun DemoCard(
  demo: DemoCircuit,
  onOpen: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locDemo = remember(demo, catalog) { catalog.demo(demo) }
  val diffColor =
    when (demo.difficulty) {
      "Beginner" -> SuccessGreenColor
      "Intermediate" -> MaterialTheme.colorScheme.primary
      else -> WarningAmberColor
    }

  VoltLabPanelCard(
    onClick = onOpen,
    cornerRadius = 12.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = locDemo.category,
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textPrimary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Surface(
            color = diffColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, diffColor.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = locDemo.difficulty,
              style = MaterialTheme.typography.labelSmall,
              color = diffColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Text(
          text = strings.format("library_parts_count", demo.project.components.size),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircuitThumbnail(
          project = demo.project,
          showGrid = true,
          modifier =
            Modifier
              .weight(0.36f)
              .height(84.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(tokens.canvasBg)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
              .padding(5.dp),
        )
        Column(modifier = Modifier.weight(0.64f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = locDemo.title,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = locDemo.description,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.surfaceMuted)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Visibility,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp).padding(top = 1.dp),
        )
        Text(
          text = strings.format("demos_observe_inline", locDemo.whatToObserve),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textPrimary,
        )
      }

      Button(
        onClick = onOpen,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).testTag("open_demo_${demo.id}"),
      ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings["demos_open_run"], style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
