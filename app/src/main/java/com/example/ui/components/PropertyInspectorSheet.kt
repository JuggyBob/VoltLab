package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Thermostat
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.ComponentRuntimeState
import com.example.model.ComponentToleranceSpec
import com.example.model.EngineeringValueHelper
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.ToleranceDistribution
import com.example.model.UnitFormatter
import com.example.simulation.ComponentStressReport
import com.example.simulation.ComponentToleranceEngine
import com.example.simulation.StressLevel
import com.example.simulation.ThermalStatus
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
  onSaveSubcircuitToLibrary: (() -> Unit)? = null,
  onCopySubcircuit: (() -> Unit)? = null,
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
      onSaveSubcircuitToLibrary = onSaveSubcircuitToLibrary,
      onCopySubcircuit = onCopySubcircuit,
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
  onSaveSubcircuitToLibrary: (() -> Unit)? = null,
  onCopySubcircuit: (() -> Unit)? = null,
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

  val haptic = rememberVoltLabHaptic()
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 4.dp)
        .animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
    verticalArrangement = Arrangement.spacedBy(7.dp),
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

    if (component.typeId == HierarchicalSubcircuitDef.TYPE_ID && (onEnterSubcircuit != null || onSaveSubcircuitToLibrary != null || onCopySubcircuit != null)) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (onEnterSubcircuit != null) {
          OutlinedButton(
            onClick = onEnterSubcircuit,
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("inspector_enter_subcircuit_btn"),
          ) {
            Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings["sub_enter_btn"])
          }
        }
        if (onSaveSubcircuitToLibrary != null || onCopySubcircuit != null) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onSaveSubcircuitToLibrary != null) {
              OutlinedButton(
                onClick = onSaveSubcircuitToLibrary,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inspector_save_sub_lib_btn"),
              ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["sublib_save_btn"], maxLines = 1)
              }
            }
            if (onCopySubcircuit != null) {
              OutlinedButton(
                onClick = onCopySubcircuit,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inspector_copy_sub_btn"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["sublib_copy_btn"], maxLines = 1)
              }
            }
          }
        }
      }
    }

    // One-tap Reset / Replace card for tripped breakers and blown fuses
    val isProtectionTripped =
      component.typeId in setOf("fuse", "circuit_breaker") && (runtimeState?.blown == true || editedParams["blown"].equals("true", true))
    AnimatedVisibility(
      visible = isProtectionTripped,
      enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 180),
      exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 140),
    ) {
      val isFuse = component.typeId == "fuse"
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = ErrorRedColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("inspector_tripped_banner"),
      ) {
        Row(
          modifier = Modifier.padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VoltLabPulseDot(color = ErrorRedColor, active = isProtectionTripped, size = 10.dp)
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isFuse) strings["fail_fuse_blown_title"] else strings["fail_breaker_tripped_title"],
              style = MaterialTheme.typography.labelLarge,
              color = ErrorRedColor,
            )
            Text(
              text = if (isFuse) strings["fail_fuse_blown_sub"] else strings["fail_breaker_tripped_sub"],
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
          Button(
            onClick = {
              haptic.confirm()
              editedParams["blown"] = "false"
              onSave(label.trim(), annotation.trim(), editedParams.toMap())
            },
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("inspector_reset_protection_btn"),
          ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (isFuse) strings["fail_replace_fuse"] else strings["fail_reset_breaker"])
          }
        }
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
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(chk.dimensionLabel, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(chk.explanation, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
          overstressReport.thermal?.let { th ->
            if (th.status != ThermalStatus.UNKNOWN || th.explanation.isNotBlank()) {
              val thColor =
                when (th.status) {
                  ThermalStatus.THERMAL_RUNAWAY_RISK -> ErrorRedColor
                  ThermalStatus.OVERHEATING -> ErrorRedColor
                  ThermalStatus.WARM -> WarningAmberColor
                  ThermalStatus.NORMAL -> SuccessGreenColor
                  ThermalStatus.UNKNOWN -> tokens.textSecondary
                }
              HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Rounded.Thermostat, contentDescription = null, tint = thColor, modifier = Modifier.size(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                  val headerTxt =
                    when (th.status) {
                      ThermalStatus.THERMAL_RUNAWAY_RISK -> strings["thermal_runaway_label"]
                      ThermalStatus.OVERHEATING -> strings["thermal_overheating_label"]
                      ThermalStatus.WARM -> strings["thermal_warm_label"]
                      ThermalStatus.NORMAL -> strings["thermal_normal_label"]
                      ThermalStatus.UNKNOWN -> strings["thermal_unknown_label"]
                    }
                  Text(
                    text = if (th.estimatedTempC != null) "$headerTxt • ~${th.estimatedTempC.toInt()} °C" else headerTxt,
                    style = MaterialTheme.typography.labelSmall,
                    color = thColor,
                  )
                  Text(
                    text = th.explanation,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                }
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

    val params = definition.params
    var pIdx = 0
    while (pIdx < params.size) {
      val param = params[pIdx]
      val nextParam = params.getOrNull(pIdx + 1)
      val canPairWithNext =
        (param.type == ParamType.DOUBLE || param.type == ParamType.INT) &&
          param.key != "wiperPos" &&
          param.key != "resistance" &&
          nextParam != null &&
          (nextParam.type == ParamType.DOUBLE || nextParam.type == ParamType.INT) &&
          nextParam.key != "wiperPos" &&
          nextParam.key != "resistance" &&
          catalog.paramHelper(definition.typeId, param).isBlank() &&
          catalog.paramHelper(definition.typeId, nextParam).isBlank() &&
          validation[param.key]?.errorMessage == null &&
          validation[nextParam.key]?.errorMessage == null

      if (canPairWithNext && nextParam != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          listOf(param, nextParam).forEach { item ->
            val currentVal = editedParams[item.key] ?: item.defaultValue
            val valResult = validation[item.key]
            val itemLabel = catalog.paramLabel(definition.typeId, item)
            OutlinedTextField(
              value = currentVal,
              onValueChange = { editedParams[item.key] = it },
              label = { Text(itemLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              suffix =
                if (item.unit.isNotBlank()) {
                  { Text(item.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                } else null,
              supportingText =
                valResult?.errorMessage?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error) } },
              isError = valResult?.isValid == false,
              singleLine = true,
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = if (item.type == ParamType.INT) KeyboardType.Number else KeyboardType.Decimal,
                ),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).testTag("param_${item.key}"),
            )
          }
        }
        pIdx += 2
        continue
      }

      val currentVal = editedParams[param.key] ?: param.defaultValue
      val valResult = validation[param.key]
      val paramLabel = catalog.paramLabel(definition.typeId, param)
      val paramHelper = catalog.paramHelper(definition.typeId, param)
      when (param.type) {
        ParamType.BOOLEAN -> {
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(paramLabel, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
              Switch(
                checked = currentVal.equals("true", ignoreCase = true),
                onCheckedChange = { editedParams[param.key] = it.toString() },
              )
            }
          }
        }
        ParamType.CHOICE -> {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(paramLabel, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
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
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(paramLabel, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
            val errMsg = valResult?.errorMessage
            OutlinedTextField(
              value = currentVal,
              onValueChange = { editedParams[param.key] = it },
              label = { Text(paramLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              suffix =
                if (param.unit.isNotBlank()) {
                  { Text(param.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                } else null,
              supportingText =
                when {
                  errMsg != null -> ({ Text(errMsg, color = MaterialTheme.colorScheme.error) })
                  paramHelper.isNotBlank() -> ({ Text(paramHelper, color = tokens.textSecondary) })
                  else -> null
                },
              isError = valResult?.isValid == false,
              singleLine = true,
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = if (param.type == ParamType.INT) KeyboardType.Number else KeyboardType.Decimal,
                ),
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
                    onClick = { editedParams[param.key] = EngineeringValueHelper.formatPlainNumber(e12.nearestValue) },
                  )
                  VoltLabFilterChip(
                    selected = kotlin.math.abs(parsedOhms - e24.nearestValue) / e24.nearestValue < 0.005,
                    label = "E24 ${UnitFormatter.formatSI(e24.nearestValue, "Ω", 1)}",
                    onClick = { editedParams[param.key] = EngineeringValueHelper.formatPlainNumber(e24.nearestValue) },
                  )
                }
              }
            }
          }
        }
      }
      pIdx++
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
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(strings["tol_section_hdr"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("apply_properties_button"),
    ) {
      Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(strings["inspector_apply"])
    }

    Spacer(Modifier.height(16.dp))
  }
}
