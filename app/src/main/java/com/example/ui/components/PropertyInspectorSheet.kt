package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.ComponentRuntimeState
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PropertyInspectorSheet(
  component: PlacedComponent,
  definition: ComponentDefinition,
  runtimeState: ComponentRuntimeState?,
  onSave: (label: String, annotation: String, params: Map<String, String>) -> Unit,
  onOpenEducationalInfo: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  var label by remember(component.id) { mutableStateOf(component.label) }
  var annotation by remember(component.id) { mutableStateOf(component.annotation) }
  val editedParams = remember(component.id) {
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
  val allValid = validation.values.all { it.isValid }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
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

      HorizontalDivider(color = tokens.borderSubtle)

      OutlinedTextField(
        value = label,
        onValueChange = { label = it },
        label = { Text(strings["inspector_designator"]) },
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
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            }
          }
        }
      }

      OutlinedTextField(
        value = annotation,
        onValueChange = { annotation = it },
        label = { Text(strings["inspector_note_label"]) },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      Button(
        onClick = {
          onSave(label.trim(), annotation.trim(), editedParams.toMap())
          onDismiss()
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
}
