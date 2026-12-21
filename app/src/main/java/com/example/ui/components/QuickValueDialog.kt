package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.EngineeringValueHelper
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.toolkit.ESeries
import com.example.toolkit.ElectronicsToolkitEngine
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun QuickValueEditDialog(
  component: PlacedComponent,
  definition: ComponentDefinition,
  onApplyValue: (paramKey: String, rawValue: String) -> Unit,
  onOpenFullInspector: () -> Unit,
  onDismiss: () -> Unit,
  onApplyParams: ((Map<String, String>) -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val spec = remember(definition.typeId, catalog) { EngineeringValueHelper.primaryParamFor(definition, catalog) }

  if (spec == null) {
    LaunchedEffect(component.id, definition.typeId) {
      onOpenFullInspector()
      onDismiss()
    }
    return
  }

  val isWiper = component.typeId in setOf("potentiometer", "trimmer", "variable_resistor")
  val currentRaw = UnitFormatter.getDouble(definition, component.params, spec.key).let { if (it.isFinite()) it else 0.0 }
  val unitKey = remember(spec.unitChoices) { spec.unitChoices.joinToString("|") { "${it.label}:${it.suffix}" } }
  val stateKey = "${component.id}|${definition.typeId}|${spec.key}|$unitKey|$currentRaw"
  val initialSplit = remember(stateKey) {
    EngineeringValueHelper.splitValueAndUnit(currentRaw, spec.unitChoices)
  }

  var numberText by rememberSaveable(stateKey) { mutableStateOf(initialSplit.first) }
  var selectedUnitIndex by rememberSaveable(stateKey) {
    mutableIntStateOf(spec.unitChoices.indexOf(initialSplit.second).coerceAtLeast(0))
  }
  val selectedUnit = spec.unitChoices.getOrElse(selectedUnitIndex) { initialSplit.second }
  val rawWiper = UnitFormatter.getDouble(definition, component.params, "wiperPos").let { if (it.isFinite()) it.toFloat() else 0.5f }.coerceIn(0.01f, 0.99f)
  var wiperPos by rememberSaveable("${component.id}|${definition.typeId}|$rawWiper") {
    mutableFloatStateOf(rawWiper)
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
            val updates = buildMap {
              put(spec.key, combinedRaw)
              if (isWiper) {
                put("wiperPos", String.format(Locale.US, "%.2f", wiperPos.coerceIn(0.01f, 0.99f)))
              }
            }
            if (onApplyParams != null) {
              onApplyParams(updates)
            } else {
              updates.forEach { (k, v) -> onApplyValue(k, v) }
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
    Column(
      modifier = Modifier.fillMaxWidth().imePadding(),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = strings["quick_numeric_value"],
        style = MaterialTheme.typography.labelMedium,
        color = tokens.textSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = numberText,
          onValueChange = { numberText = it },
          placeholder = { Text("0") },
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
          modifier = Modifier.fillMaxHeight().widthIn(min = 56.dp),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = selectedUnit.label,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }

    val haptic = rememberVoltLabHaptic()
    AnimatedVisibility(
      visible = validation != null && !validation.isValid && validation.errorMessage != null,
      enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 140),
      exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 110),
    ) {
      Text(
        text = validation?.errorMessage.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    if (spec.unitChoices.size > 1) {
      Text(strings["quick_unit_multiplier"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        spec.unitChoices.forEachIndexed { idx, unitChoice ->
          VoltLabFilterChip(
            selected = selectedUnitIndex == idx,
            label = unitChoice.label,
            onClick = {
              haptic.tick()
              selectedUnitIndex = idx
            },
            modifier = Modifier.weight(1f).testTag("quick_unit_${unitChoice.label}"),
          )
        }
      }
    }

    if (spec.presets.isNotEmpty()) {
      Text(strings["quick_presets"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        spec.presets.forEach { preset ->
          VoltLabFilterChip(
            selected = combinedRaw == preset.rawValue,
            label = preset.label,
            onClick = {
              haptic.tick()
              val parsed = UnitFormatter.parseSI(preset.rawValue)
              if (parsed != null && parsed.isFinite()) {
                val split = EngineeringValueHelper.splitValueAndUnit(parsed, spec.unitChoices)
                numberText = split.first
                val idx = spec.unitChoices.indexOf(split.second)
                if (idx >= 0) selectedUnitIndex = idx
              }
            },
            modifier = Modifier.testTag("quick_preset_${preset.label.replace(" ", "_")}"),
          )
        }
      }
    }

    if (spec.key == "resistance") {
      val curOhms = combinedRaw?.let { UnitFormatter.parseSI(it) }?.takeIf { it.isFinite() && it > 0.0 } ?: currentRaw.coerceAtLeast(1.0)
      val e12 = remember(curOhms) { ElectronicsToolkitEngine.nearestStandardValue(curOhms, ESeries.E12) }
      val e24 = remember(curOhms) { ElectronicsToolkitEngine.nearestStandardValue(curOhms, ESeries.E24) }
      val e12Delta = ((e12.nearestValue - curOhms) / curOhms.coerceAtLeast(1e-9)) * 100.0
      val e24Delta = ((e24.nearestValue - curOhms) / curOhms.coerceAtLeast(1e-9)) * 100.0
      Text(strings["tk_e_series_helper"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(
          Triple("E12", e12.nearestValue, e12Delta),
          Triple("E24", e24.nearestValue, e24Delta),
        ).distinctBy { UnitFormatter.formatSI(it.second, "Ω", 1) }.forEach { (seriesLbl, ohms, delta) ->
          val deltaSuffix =
            if (kotlin.math.abs(delta) < 0.5) ""
            else String.format(Locale.US, " (%s%.1f%%)", if (delta >= 0) "+" else "", delta)
          val lbl = "$seriesLbl: ${UnitFormatter.formatSI(ohms, "Ω", 1)}$deltaSuffix"
          VoltLabFilterChip(
            selected = kotlin.math.abs(curOhms - ohms) / ohms.coerceAtLeast(1.0) < 0.005,
            label = lbl,
            onClick = {
              val split = EngineeringValueHelper.splitValueAndUnit(ohms, spec.unitChoices)
              numberText = split.first
              val idx = spec.unitChoices.indexOf(split.second)
              if (idx >= 0) selectedUnitIndex = idx
            },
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
      definition.pins.chunked(4).forEach { pinRow ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          pinRow.forEach { pin ->
            OutlinedButton(
              onClick = {
                onDismiss()
                onConnectPin(pin.id)
              },
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.Cable, contentDescription = null, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Text(pin.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(5.dp))
      Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
