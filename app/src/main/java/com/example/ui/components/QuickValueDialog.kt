package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.EngineeringValueHelper
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickValueEditDialog(
  component: PlacedComponent,
  definition: ComponentDefinition,
  onApplyValue: (paramKey: String, rawValue: String) -> Unit,
  onOpenFullInspector: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val spec = remember(definition.typeId, catalog) { EngineeringValueHelper.primaryParamFor(definition, catalog) }

  if (spec == null) {
    onOpenFullInspector()
    onDismiss()
    return
  }

  val isWiper = component.typeId in setOf("potentiometer", "trimmer", "variable_resistor")
  val currentRaw = UnitFormatter.getDouble(definition, component.params, spec.key)
  val initialSplit = remember(component.id, spec.key) {
    EngineeringValueHelper.splitValueAndUnit(currentRaw, spec.unitChoices)
  }

  var numberText by remember(component.id) { mutableStateOf(initialSplit.first) }
  var selectedUnit by remember(component.id) { mutableStateOf(initialSplit.second) }
  var wiperPos by remember(component.id) {
    mutableFloatStateOf(UnitFormatter.getDouble(definition, component.params, "wiperPos").toFloat().coerceIn(0.01f, 0.99f))
  }

  val combinedRaw = EngineeringValueHelper.combineToRawValue(numberText, selectedUnit)
  val validation =
    remember(combinedRaw, strings) {
      if (combinedRaw == null) null
      else UnitFormatter.validateParams(definition, component.params + (spec.key to combinedRaw), strings = strings)[spec.key]
    }
  val isValid = combinedRaw != null && validation?.isValid == true

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = strings.format("quick_title", component.label),
    subtitle = "${catalog.componentName(definition)} — ${spec.label}",
    buttons = {
      TextButton(
        onClick = {
          onDismiss()
          onOpenFullInspector()
        },
      ) { Text(strings["quick_all_props"]) }
      Spacer(Modifier.weight(1f))
      TextButton(onClick = onDismiss) { Text(strings["common_cancel"]) }
      Spacer(Modifier.width(4.dp))
      Button(
        enabled = isValid,
        onClick = {
          if (combinedRaw != null) {
            onApplyValue(spec.key, combinedRaw)
            if (isWiper) {
              onApplyValue("wiperPos", String.format(Locale.US, "%.2f", wiperPos))
            }
            onDismiss()
          }
        },
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.testTag("quick_value_apply_btn"),
      ) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(strings["common_apply"])
      }
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = numberText,
        onValueChange = { numberText = it },
        label = { Text(strings["quick_numeric_value"]) },
        singleLine = true,
        isError = !isValid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1f).testTag("quick_value_number_input"),
      )
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = tokens.accentSoftFill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.heightIn(min = 52.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = selectedUnit.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    if (validation != null && !validation.isValid && validation.errorMessage != null) {
      Text(
        text = validation.errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    if (spec.unitChoices.size > 1) {
      Text(strings["quick_unit_multiplier"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        spec.unitChoices.forEach { unitChoice ->
          VoltLabFilterChip(
            selected = selectedUnit == unitChoice,
            label = unitChoice.label,
            onClick = { selectedUnit = unitChoice },
            modifier = Modifier.weight(1f).testTag("quick_unit_${unitChoice.label}"),
          )
        }
      }
    }

    if (spec.presets.isNotEmpty()) {
      Text(strings["quick_presets"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        spec.presets.forEach { preset ->
          VoltLabFilterChip(
            selected = combinedRaw == preset.rawValue,
            label = preset.label,
            onClick = {
              val parsed = UnitFormatter.parseSI(preset.rawValue) ?: 0.0
              val split = EngineeringValueHelper.splitValueAndUnit(parsed, spec.unitChoices)
              numberText = split.first
              selectedUnit = split.second
            },
            modifier = Modifier.testTag("quick_preset_${preset.label.replace(" ", "_")}"),
          )
        }
      }
    }

    if (isWiper) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surfaceMuted)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
            .padding(10.dp),
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(strings["quick_wiper_pos"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
          Text("${(wiperPos * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = wiperPos, onValueChange = { wiperPos = it }, valueRange = 0.01f..0.99f)
      }
    }
  }
}

@Composable
fun ComponentContextMenuDialog(
  component: PlacedComponent,
  definition: ComponentDefinition,
  hasQuickValue: Boolean,
  onQuickValue: () -> Unit,
  onProperties: () -> Unit,
  onConnectPin: (pinId: String) -> Unit,
  onRotate: () -> Unit,
  onMirror: () -> Unit,
  onDuplicate: () -> Unit,
  onInfo: () -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = "${component.label} • ${catalog.componentName(definition)}",
    subtitle = strings["ctx_subtitle"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(strings["common_close"]) }
    },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (hasQuickValue) {
        MenuActionButton(
          icon = Icons.Rounded.Edit,
          label = strings["ctx_quick_value"],
          primary = true,
          onClick = { onDismiss(); onQuickValue() },
          modifier = Modifier.weight(1f),
        )
      }
      MenuActionButton(
        icon = Icons.Rounded.Tune,
        label = strings["ctx_properties"],
        onClick = { onDismiss(); onProperties() },
        modifier = Modifier.weight(1f),
      )
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MenuActionButton(
        icon = Icons.AutoMirrored.Rounded.RotateRight,
        label = strings["ctx_rotate_90"],
        onClick = { onRotate(); onDismiss() },
        modifier = Modifier.weight(1f),
      )
      MenuActionButton(
        icon = Icons.Rounded.Flip,
        label = strings["ctx_mirror"],
        onClick = { onMirror(); onDismiss() },
        modifier = Modifier.weight(1f),
      )
      MenuActionButton(
        icon = Icons.Rounded.ContentCopy,
        label = strings["common_duplicate"],
        onClick = { onDuplicate(); onDismiss() },
        modifier = Modifier.weight(1f),
      )
    }

    if (definition.pins.isNotEmpty()) {
      HorizontalDivider(color = tokens.borderSubtle)
      Text(strings["ctx_wire_terminal"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        definition.pins.take(4).forEach { pin ->
          OutlinedButton(
            onClick = {
              onDismiss()
              onConnectPin(pin.id)
            },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 40.dp),
          ) {
            Icon(Icons.Rounded.Cable, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(pin.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
          }
        }
      }
    }

    HorizontalDivider(color = tokens.borderSubtle)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MenuActionButton(
        icon = Icons.Rounded.Info,
        label = strings["ctx_info_formulas"],
        onClick = { onDismiss(); onInfo() },
        modifier = Modifier.weight(1f),
      )
      MenuActionButton(
        icon = Icons.Rounded.Delete,
        label = strings["common_delete"],
        tint = ErrorRedColor,
        onClick = { onDismiss(); onDelete() },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun MenuActionButton(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  primary: Boolean = false,
  tint: Color? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val fg = tint ?: if (primary) MaterialTheme.colorScheme.primary else tokens.textPrimary
  val bg = if (primary) tokens.accentSoftFill else tokens.surfaceMuted
  val border = if (primary) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else tokens.borderSubtle
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(9.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
    modifier = modifier.heightIn(min = 44.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(5.dp))
      Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
  }
}
