package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.SimulationFidelity
import com.example.ui.render.RealisticComponentRenderer
import com.example.ui.render.SchematicSymbolRenderer
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun ComponentInfoSheet(
  definition: ComponentDefinition,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = strings.componentCategory(definition.category),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textPrimary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          val fidelityColor =
            when (definition.fidelity) {
              SimulationFidelity.FULL_ELECTRICAL -> SuccessGreenColor
              SimulationFidelity.MIXED_SIGNAL -> MaterialTheme.colorScheme.primary
              SimulationFidelity.BEHAVIORAL_FIRMWARE -> WarningAmberColor
              SimulationFidelity.PASSIVE_HELPER -> tokens.textSecondary
            }
          Surface(
            color = fidelityColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, fidelityColor.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = strings.simulationFidelity(definition.fidelity),
              style = MaterialTheme.typography.labelSmall,
              color = fidelityColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
        Text(
          text = catalog.componentName(definition),
          style = MaterialTheme.typography.headlineMedium,
          color = tokens.textPrimary,
        )
        Text(
          text = catalog.componentSummary(definition),
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
        )
      }

      // Dual Visual Preview (Schematic Symbol vs Realistic Package)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ComponentPreviewCard(
          title = strings["info_preview_schematic"],
          definition = definition,
          realistic = false,
          modifier = Modifier.weight(1f),
        )
        ComponentPreviewCard(
          title = strings["info_preview_realistic"],
          definition = definition,
          realistic = true,
          modifier = Modifier.weight(1f),
        )
      }

      val info = catalog.educationalInfo(definition)
      EducationalSection(
        icon = Icons.Rounded.Science,
        title = strings["info_purpose_header"],
        body = info.purpose,
        secondaryBody = info.operatingPrinciple,
      )

      if (info.equations.isNotEmpty()) {
        VoltLabPanelCard(
          cornerRadius = 11.dp,
          containerColor = tokens.surfaceMuted,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(strings["info_equations_header"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            }
            info.equations.forEach { eq ->
              VoltLabFormulaCard(entry = eq)
            }
          }
        }
      }

      EducationalBulletsCard(
        icon = Icons.Rounded.Memory,
        title = strings["info_characteristics_header"],
        items = info.characteristics,
      )

      EducationalBulletsCard(
        icon = Icons.Rounded.AutoStories,
        title = strings["info_applications_header"],
        items = info.applications,
      )

      EducationalSection(
        icon = Icons.Rounded.Lightbulb,
        title = strings["info_example_header"],
        body = info.practicalExample,
        secondaryBody = strings.format("info_tradeoffs_prefix", info.advantagesAndLimitations),
      )

      if (definition.params.isNotEmpty()) {
        VoltLabPanelCard(
          cornerRadius = 11.dp,
          containerColor = tokens.surfaceMuted,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings["info_params_header"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            definition.params.forEachIndexed { idx, p ->
              val defaultDisplay =
                if (p.type == ParamType.CHOICE) strings.choiceLabel(p.defaultValue)
                else "${p.defaultValue} ${p.unit}".trim()
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
              ) {
                Text(
                  text = catalog.paramLabel(definition.typeId, p),
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textPrimary,
                  modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                Text(
                  text = defaultDisplay,
                  style = TabularMonoMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              if (idx < definition.params.lastIndex) {
                HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
              }
            }
          }
        }
      }

      if (info.datasheetReference.isNotBlank()) {
        HorizontalDivider(color = tokens.borderSubtle)
        Text(
          text = strings.format("info_reference_prefix", info.datasheetReference),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }

      Spacer(Modifier.height(20.dp))
    }
  }
}

@Composable
fun ComponentPreviewCard(
  title: String,
  definition: ComponentDefinition,
  realistic: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strokeColor = tokens.textPrimary
  val accentColor = MaterialTheme.colorScheme.primary
  val gridColor = tokens.canvasGridMinor
  val sampleComp =
    PlacedComponent(
      id = "preview",
      typeId = definition.typeId,
      label = definition.defaultPrefix + "1",
      x = 0f,
      y = 0f,
      params = definition.params.associate { it.key to it.defaultValue },
    )
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(tokens.canvasBg)
        .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
        .padding(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height(80.dp).clipToBounds()) {
      val step = 14f
      var gx = step
      while (gx < size.width) {
        drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 0.7f)
        gx += step
      }
      var gy = step
      while (gy < size.height) {
        drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 0.7f)
        gy += step
      }
      val (cellPx, tx, ty) = SchematicSymbolRenderer.computePreviewTransform(definition, size.width, size.height)
      translate(tx, ty) {
        if (realistic && definition.supportsRealisticMode) {
          with(RealisticComponentRenderer) {
            drawRealisticComponent(sampleComp, definition, cellPx, strokeColor, accentColor, null, 0f)
          }
        } else {
          with(SchematicSymbolRenderer) {
            drawSchematicComponent(sampleComp, definition, cellPx, strokeColor, accentColor, null, 0f)
          }
        }
      }
    }
    Text(title, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
  }
}

@Composable
private fun EducationalSection(
  icon: ImageVector,
  title: String,
  body: String,
  secondaryBody: String? = null,
) {
  val tokens = VoltLabThemeTokens.current
  VoltLabPanelCard(
    cornerRadius = 11.dp,
    containerColor = tokens.surfaceMuted,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      }
      VoltLabRichMathText(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textPrimary,
      )
      if (!secondaryBody.isNullOrBlank()) {
        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.7f))
        VoltLabRichMathText(
          text = secondaryBody,
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }
    }
  }
}

@Composable
private fun EducationalBulletsCard(
  icon: ImageVector,
  title: String,
  items: List<String>,
) {
  val tokens = VoltLabThemeTokens.current
  VoltLabPanelCard(
    cornerRadius = 11.dp,
    containerColor = tokens.surfaceMuted,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      }
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
          VoltLabBulletRow(
            text = item,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }
    }
  }
}
