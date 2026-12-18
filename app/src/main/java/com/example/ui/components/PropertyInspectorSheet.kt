package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.ComponentRuntimeState
import com.example.model.ComponentToleranceSpec
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.ToleranceDistribution
import com.example.model.UnitFormatter
import com.example.simulation.ComponentStressReport
import com.example.simulation.ComponentToleranceEngine
import com.example.simulation.StressLevel
import com.example.toolkit.ESeries
import com.example.toolkit.ElectronicsToolkitEngine
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale
import kotlin.math.roundToInt

private val stringMapSaver =
  listSaver<SnapshotStateMap<String, String>, String>(
    save = { m -> m.entries.flatMap { listOf(it.key, it.value) } },
    restore = { items ->
      SnapshotStateMap<String, String>().apply {
        items.chunked(2).forEach { pair ->
          if (pair.size == 2) put(pair[0], pair[1])
        }
      }
    },
  )

@Composable
fun PropertyInspectorSheet(
  component: PlacedComponent,
  definition: ComponentDefinition,
  runtimeState: ComponentRuntimeState?,
  onSave: (label: String, annotation: String, params: Map<String, String>) -> Unit,
  onOpenEducationalInfo: () -> Unit,
  onDismiss: () -> Unit,
  overstressReport: ComponentStressReport? = null,
  toleranceSpec: ComponentToleranceSpec? = null,
  onUpdateTolerance: ((ComponentToleranceSpec?) -> Unit)? = null,
  onEnterSubcircuit: (() -> Unit)? = null,
  existingLabels: Set<String> = emptySet(),
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    PropertyInspectorContent(
      component = component,
      definition = definition,
      runtimeState = runtimeState,
      onSave = { lbl, ann, p ->
        onSave(lbl, ann, p)
        onDismiss()
      },
      onOpenEducationalInfo = onOpenEducationalInfo,
      overstressReport = overstressReport,
      toleranceSpec = toleranceSpec,
      onUpdateTolerance = onUpdateTolerance,
      onEnterSubcircuit = onEnterSubcircuit,
      existingLabels = existingLabels,
    )
  }
}

@Composable
fun PropertyInspectorContent(
  component: PlacedComponent,
  definition: ComponentDefinition,
  runtimeState: ComponentRuntimeState?,
  onSave: (label: String, annotation: String, params: Map<String, String>) -> Unit,
  onOpenEducationalInfo: () -> Unit,
  overstressReport: ComponentStressReport? = null,
  toleranceSpec: ComponentToleranceSpec? = null,
  onUpdateTolerance: ((ComponentToleranceSpec?) -> Unit)? = null,
  onEnterSubcircuit: (() -> Unit)? = null,
  existingLabels: Set<String> = emptySet(),
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val paramsFingerprint = remember(component.params) {
    component.params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
  }
  val formKey = "${component.id}|${definition.typeId}|${component.label}|${component.annotation}|$paramsFingerprint"
  var label by rememberSaveable(formKey) { mutableStateOf(component.label) }
  var annotation by rememberSaveable(formKey) { mutableStateOf(component.annotation) }
  val editedParams = rememberSaveable(formKey, saver = stringMapSaver) {
    mutableStateMapOf<String, String>().apply {
      definition.params.forEach { p -> put(p.key, component.params[p.key] ?: p.defaultValue) }
    }
  }

  val validation =
    UnitFormatter.validateParams(
      definition = definition,
      params = editedParams,
      labelResolver = { catalog.paramLabel(definition.typeId, it) },
      strings = strings,
    )
  val trimmedLabel = label.trim()
  val isLabelBlank = trimmedLabel.isEmpty()
  val isLabelDuplicate = trimmedLabel.isNotEmpty() && existingLabels.any { it.equals(trimmedLabel, ignoreCase = true) }
  val allValid = validation.values.all { it.isValid } && !isLabelBlank && !isLabelDuplicate

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(catalog.componentName(definition), style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        Text(strings.simulationFidelity(definition.fidelity), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
      }
      VoltLabToolbarIconButton(
        icon = Icons.Rounded.Info,
        contentDescription = strings["inspector_cd_info"],
        onClick = onOpenEducationalInfo,
      )
    }

    if (component.typeId == HierarchicalSubcircuitDef.TYPE_ID && onEnterSubcircuit != null) {
      OutlinedButton(
        onClick = onEnterSubcircuit,
        modifier = Modifier.fillMaxWidth().testTag("inspector_enter_subcircuit_btn"),
      ) {
        Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(strings["sub_enter_btn"])
      }
    }

    if (runtimeState != null && runtimeState.meterReading.isNotBlank()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        VoltLabMetricTile(
          label = strings["inspector_tile_reading"],
          value = runtimeState.meterReading,
          valueColor = SuccessGreenColor,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["inspector_tile_vdrop"],
          value = UnitFormatter.formatSI(runtimeState.voltageDropVolts, "V"),
          valueColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["inspector_tile_power"],
          value = UnitFormatter.formatSI(runtimeState.powerWatts, "W"),
          valueColor = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (overstressReport != null) {
      val (badgeColor, badgeIcon, badgeText) =
        when (overstressReport.overallStatus) {
          StressLevel.EXCEEDING -> Triple(ErrorRedColor, Icons.Rounded.ErrorOutline, strings["stress_exceeding"])
          StressLevel.APPROACHING -> Triple(WarningAmberColor, Icons.Rounded.Warning, strings["stress_approaching"])
          StressLevel.SAFE -> Triple(SuccessGreenColor, Icons.Rounded.Check, strings["stress_safe"])
          StressLevel.UNKNOWN -> Triple(tokens.textSecondary, Icons.AutoMirrored.Rounded.HelpOutline, strings["stress_unknown"])
        }
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = badgeColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth().testTag("inspector_overstress_card"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(badgeIcon, contentDescription = badgeText, tint = badgeColor, modifier = Modifier.size(16.dp))
            Text(
              text = "${strings["stress_header"]}: $badgeText",
              style = MaterialTheme.typography.labelLarge,
              color = badgeColor,
              modifier = Modifier.weight(1f),
            )
            overstressReport.maxUtilizationRatio?.takeIf { it.isFinite() }?.let { r ->
              Text(String.format(strings.language.locale, "%.1f%%", r * 100.0), style = TabularMonoMedium, color = badgeColor)
            }
          }
          overstressReport.checks.forEach { chk ->
            val ratio = chk.ratio
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(chk.dimensionLabel, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary)
                Text(chk.explanation, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
              }
              if (ratio != null) {
                LinearProgressIndicator(
                  progress = { ratio.toFloat().coerceIn(0f, 1f) },
                  color =
                    when (chk.status) {
                      StressLevel.EXCEEDING -> ErrorRedColor
                      StressLevel.APPROACHING -> WarningAmberColor
                      else -> SuccessGreenColor
                    },
                  trackColor = tokens.borderSubtle,
                  modifier = Modifier.fillMaxWidth().height(4.dp),
                )
              }
            }
          }
          if (overstressReport.ratingSource.isNotBlank()) {
            Text(overstressReport.ratingSource, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          }
        }
      }
    }

    HorizontalDivider(color = tokens.borderSubtle)

    OutlinedTextField(
      value = label,
      onValueChange = { label = it },
      label = { Text(strings["inspector_designator"]) },
      isError = isLabelBlank || isLabelDuplicate,
      supportingText =
        when {
          isLabelBlank -> ({ Text(strings["inspector_err_label_blank"]) })
          isLabelDuplicate -> ({ Text(strings["inspector_err_label_dup"]) })
          else -> null
        },
      singleLine = true,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("inspector_label_input"),
    )

    definition.params.forEach { param ->
      val currentVal = editedParams[param.key] ?: param.defaultValue
      val valResult = validation[param.key]
      val paramLabel = catalog.paramLabel(definition.typeId, param)
      val paramHelper = catalog.paramHelper(definition.typeId, param)
      when (param.type) {
        ParamType.BOOLEAN -> {
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(paramLabel, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
              Switch(
                checked = currentVal.equals("true", ignoreCase = true),
                onCheckedChange = { editedParams[param.key] = it.toString() },
              )
            }
          }
        }
        ParamType.CHOICE -> {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(paramLabel, style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              param.choices.forEach { choice ->
                VoltLabFilterChip(
                  selected = currentVal == choice,
                  label = strings.choiceLabel(choice),
                  onClick = { editedParams[param.key] = choice },
                )
              }
            }
          }
        }
        ParamType.DOUBLE, ParamType.INT -> {
          if (param.key == "wiperPos") {
            val floatVal = currentVal.replace(',', '.').toFloatOrNull()?.coerceIn(0.01f, 0.99f) ?: 0.5f
            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(paramLabel, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                  Text("${(floatVal * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                  value = floatVal,
                  onValueChange = { editedParams[param.key] = String.format(Locale.US, "%.2f", it) },
                  valueRange = 0.01f..0.99f,
                )
              }
            }
          } else {
            OutlinedTextField(
              value = currentVal,
              onValueChange = { editedParams[param.key] = it },
              label = { Text(if (param.unit.isNotBlank()) "$paramLabel (${param.unit})" else paramLabel) },
              supportingText = {
                val err = valResult?.errorMessage
                if (err != null) Text(err, color = MaterialTheme.colorScheme.error)
                else if (paramHelper.isNotBlank()) Text(paramHelper, color = tokens.textSecondary)
              },
              isError = valResult?.isValid == false,
              singleLine = true,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("param_${param.key}"),
            )
            if (param.key == "resistance") {
              val parsedOhms = UnitFormatter.parseSI(currentVal)?.takeIf { it.isFinite() && it > 0.0 }
              if (parsedOhms != null) {
                val e12 = ElectronicsToolkitEngine.nearestStandardValue(parsedOhms, ESeries.E12)
                val e24 = ElectronicsToolkitEngine.nearestStandardValue(parsedOhms, ESeries.E24)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  VoltLabFilterChip(
                    selected = kotlin.math.abs(parsedOhms - e12.nearestValue) / e12.nearestValue < 0.005,
                    label = "E12 ${UnitFormatter.formatSI(e12.nearestValue, "Ω", 1)}",
                    onClick = { editedParams[param.key] = UnitFormatter.formatNumber(e12.nearestValue, 4) },
                  )
                  VoltLabFilterChip(
                    selected = kotlin.math.abs(parsedOhms - e24.nearestValue) / e24.nearestValue < 0.005,
                    label = "E24 ${UnitFormatter.formatSI(e24.nearestValue, "Ω", 1)}",
                    onClick = { editedParams[param.key] = UnitFormatter.formatNumber(e24.nearestValue, 4) },
                  )
                }
              }
            }
          }
        }
      }
    }

    val tolInfo = remember(component.id, component.typeId) { ComponentToleranceEngine.tolerableParamFor(component) }
    val tolFormKey = "${component.id}|${definition.typeId}|${toleranceSpec?.percentTolerance}|${toleranceSpec?.distribution?.name}"
    var stagedTolPct by rememberSaveable(tolFormKey) {
      mutableDoubleStateOf(toleranceSpec?.percentTolerance ?: tolInfo?.defaultPercent ?: 5.0)
    }
    var stagedTolDist by rememberSaveable(tolFormKey) {
      mutableStateOf(toleranceSpec?.distribution ?: ToleranceDistribution.NORMAL)
    }
    var toleranceDirty by rememberSaveable(tolFormKey) { mutableStateOf(false) }

    if (tolInfo != null && onUpdateTolerance != null) {
      val currentPct = stagedTolPct
      val currentDist = stagedTolDist
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings["tol_section_hdr"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Text("±${UnitFormatter.formatNumber(currentPct, 1)}%", style = TabularMonoMedium, color = MaterialTheme.colorScheme.primary)
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(1.0, 2.0, 5.0, 10.0, 20.0).forEach { pct ->
              VoltLabFilterChip(
                selected = kotlin.math.abs(currentPct - pct) < 0.05,
                label = "±${pct.toInt()}%",
                onClick = {
                  stagedTolPct = pct
                  toleranceDirty = true
                },
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToleranceDistribution.entries.forEach { dist ->
              VoltLabFilterChip(
                selected = currentDist == dist,
                label = dist.label,
                onClick = {
                  stagedTolDist = dist
                  toleranceDirty = true
                },
              )
            }
          }
        }
      }
    }

    OutlinedTextField(
      value = annotation,
      onValueChange = { annotation = it },
      label = { Text(strings["inspector_note_label"]) },
      keyboardOptions = VoltLabSentenceKeyboardOptions,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    Button(
      onClick = {
        if (tolInfo != null && onUpdateTolerance != null && toleranceDirty) {
          onUpdateTolerance(
            ComponentToleranceSpec(
              componentId = component.id,
              paramKey = tolInfo.paramKey,
              percentTolerance = stagedTolPct,
              distribution = stagedTolDist,
            )
          )
        }
        onSave(label.trim(), annotation.trim(), editedParams.toMap())
      },
      enabled = allValid,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("apply_properties_button"),
    ) {
      Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(strings["inspector_apply"])
    }

    Spacer(Modifier.height(16.dp))
  }
}
