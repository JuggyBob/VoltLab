package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.UnitFormatter
import com.example.simulation.EquivalentCircuitSolver
import com.example.toolkit.ESeries
import com.example.toolkit.ElectronicsToolkitEngine
import com.example.toolkit.GeneratedSubcircuitBlueprint
import com.example.toolkit.ResistorBandColor
import com.example.toolkit.ToolkitCategory
import com.example.toolkit.ToolkitToolId
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale

@Composable
fun ToolkitSheet(
  onInsertSubcircuit: ((GeneratedSubcircuitBlueprint) -> Unit)? = null,
  onOpenBlueprintAsProject: ((GeneratedSubcircuitBlueprint) -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    val tokens = VoltLabThemeTokens.current
    val s = LocalStrings.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<ToolkitCategory?>(null) }
    var activeTool by rememberSaveable { mutableStateOf(ToolkitToolId.OHMS_LAW) }

    val visibleTools =
      remember(searchQuery, selectedCategory, s) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        ToolkitToolId.entries.filter { tool ->
          val catMatch = selectedCategory == null || tool.category == selectedCategory
          val title = s[tool.titleKey].lowercase(Locale.ROOT)
          val textMatch = q.isEmpty() || title.contains(q) || tool.name.lowercase(Locale.ROOT).contains(q) || tool.formulaLatex.lowercase(Locale.ROOT).contains(q)
          catMatch && textMatch
        }
      }

    val effectiveTool =
      if (activeTool in visibleTools) activeTool
      else visibleTools.firstOrNull() ?: activeTool

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp)
          .testTag("toolkit_sheet"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.accentSoftFill)
              .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(s["tk_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
          Text(s["tk_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        placeholder = { Text(s["tk_search_hint"]) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("tk_search_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        VoltLabFilterChip(
          selected = selectedCategory == null,
          label = s["tk_cat_all"],
          onClick = { selectedCategory = null },
        )
        ToolkitCategory.entries.forEach { cat ->
          VoltLabFilterChip(
            selected = selectedCategory == cat,
            label = s[cat.uiKey],
            onClick = { selectedCategory = cat },
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        visibleTools.forEach { tool ->
          VoltLabFilterChip(
            selected = effectiveTool == tool,
            label = s[tool.titleKey],
            onClick = { activeTool = tool },
            modifier = Modifier.testTag("tk_tool_${tool.name}"),
          )
        }
      }

      // Formula Card (LaTeX rendered cleanly via VoltLabRichMathText)
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(
          modifier = Modifier.padding(12.dp).animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(s[effectiveTool.titleKey], style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
          VoltLabRichMathText(
            text = effectiveTool.formulaLatex,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
          )
        }
      }

      val emitBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)? =
        when {
          onInsertSubcircuit != null -> { bp ->
            onInsertSubcircuit(bp)
            onDismiss()
          }
          onOpenBlueprintAsProject != null -> { bp ->
            onOpenBlueprintAsProject(bp)
            onDismiss()
          }
          else -> null
        }
      val actionLabel = if (onInsertSubcircuit != null) s["tk_insert_schematic"] else s["tk_open_as_circuit"]

      AnimatedContent(
        targetState = effectiveTool,
        transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
        modifier = Modifier.fillMaxWidth().animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
        label = "toolkit_active_card",
      ) { tool ->
        when (tool) {
          ToolkitToolId.OHMS_LAW -> OhmsLawCalculatorCard()
          ToolkitToolId.SERIES_PARALLEL -> SeriesParallelCalculatorCard()
          ToolkitToolId.VOLTAGE_DIVIDER -> VoltageDividerCalculatorCard(emitBlueprint, actionLabel)
          ToolkitToolId.RESISTOR_COLOR -> ResistorColorCodeCard()
          ToolkitToolId.LED_RESISTOR -> LedResistorCalculatorCard(emitBlueprint, actionLabel)
          ToolkitToolId.OPAMP_GAIN -> OpAmpGainCalculatorCard(emitBlueprint, actionLabel)
          ToolkitToolId.TIMER_555 -> Timer555CalculatorCard(emitBlueprint, actionLabel)
          ToolkitToolId.RC_RL_FILTER -> RcRlFilterCalculatorCard(emitBlueprint, actionLabel)
          ToolkitToolId.AC_IMPEDANCE -> AcImpedanceCalculatorCard()
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun OhmsLawCalculatorCard() {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var vText by rememberSaveable { mutableStateOf("5") }
  var iText by rememberSaveable { mutableStateOf("") }
  var rText by rememberSaveable { mutableStateOf("1k") }
  var pText by rememberSaveable { mutableStateOf("") }

  val v = vText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }
  val i = iText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }
  val r = rText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }
  val p = pText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }
  val res = remember(v, i, r, p) { ElectronicsToolkitEngine.solveOhmsLaw(v, i, r, p) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(s["tk_ohms_hint"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = vText, onValueChange = { vText = it }, label = { Text("V (V)") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = iText, onValueChange = { iText = it }, label = { Text("I (A)") }, singleLine = true, modifier = Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = rText, onValueChange = { rText = it }, label = { Text("R (Ω)") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = pText, onValueChange = { pText = it }, label = { Text("P (W)") }, singleLine = true, modifier = Modifier.weight(1f))
      }
      if (!res.valid) {
        val knownCount = listOf(v, i, r, p).count { it != null && it.isFinite() }
        val localizedErr =
          when {
            knownCount < 2 -> s["tk_err_ohms_need_two"]
            r != null && r <= 0.0 -> s["tk_err_ohms_r_pos"]
            v != null && i != null && kotlin.math.abs(i) < 1e-18 -> s["tk_err_ohms_i_zero"]
            v != null && p != null && kotlin.math.abs(v) < 1e-15 -> s["tk_err_ohms_v_zero"]
            i != null && p != null && kotlin.math.abs(i) < 1e-15 -> s["tk_err_ohms_ip_zero"]
            r != null && p != null && p < 0.0 -> s["tk_err_ohms_p_neg"]
            else -> s["tk_err_ohms_invalid"]
          }
        Text(localizedErr, style = MaterialTheme.typography.bodySmall, color = WarningAmberColor)
      } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile("V", UnitFormatter.formatSI(res.voltageV, "V", 3), PositiveRailColor, modifier = Modifier.weight(1f))
          VoltLabMetricTile("I", UnitFormatter.formatSI(res.currentA, "A", 3), Channel1Color, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile("R", UnitFormatter.formatSI(res.resistanceOhms, "Ω", 2), tokens.textPrimary, modifier = Modifier.weight(1f))
          VoltLabMetricTile("P", UnitFormatter.formatSI(res.powerW, "W", 3), WarningAmberColor, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun SeriesParallelCalculatorCard() {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var valuesText by rememberSaveable { mutableStateOf("1k, 2.2k, 4.7k") }
  var isCapMode by rememberSaveable { mutableStateOf(false) }

  val parsed =
    remember(valuesText) {
      valuesText.split(",").mapNotNull { tok ->
        tok.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }?.takeIf { it.isFinite() && it > 0.0 }
      }
    }
  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabFilterChip(selected = !isCapMode, label = s["tk_sp_resistors"], onClick = {
          isCapMode = false
          valuesText = "1k, 2.2k, 4.7k"
        })
        VoltLabFilterChip(selected = isCapMode, label = s["tk_sp_capacitors"], onClick = {
          isCapMode = true
          valuesText = "10u, 22u, 47u"
        })
      }
      OutlinedTextField(
        value = valuesText,
        onValueChange = { valuesText = it },
        label = { Text(s["studio_equiv_vals_label"]) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      val unit = if (isCapMode) "F" else "Ω"
      val serVal = if (isCapMode) EquivalentCircuitSolver.seriesCapacitors(parsed) else EquivalentCircuitSolver.seriesResistors(parsed)
      val parVal = if (isCapMode) EquivalentCircuitSolver.parallelCapacitors(parsed) else EquivalentCircuitSolver.parallelResistors(parsed)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(s["tk_series"], UnitFormatter.formatSI(serVal, unit, 3), tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile(s["tk_parallel"], UnitFormatter.formatSI(parVal, unit, 3), Channel1Color, modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun VoltageDividerCalculatorCard(
  onBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)?,
  actionLabel: String,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var vinText by rememberSaveable { mutableStateOf("9") }
  var r1Text by rememberSaveable { mutableStateOf("10k") }
  var r2Text by rememberSaveable { mutableStateOf("10k") }
  var rLoadText by rememberSaveable { mutableStateOf("") }

  val vin = UnitFormatter.parseSI(vinText) ?: 9.0
  val r1 = UnitFormatter.parseSI(r1Text)?.takeIf { it > 0.0 } ?: 10000.0
  val r2 = UnitFormatter.parseSI(r2Text)?.takeIf { it > 0.0 } ?: 10000.0
  val rL = rLoadText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }?.takeIf { it > 0.0 }
  val res = remember(vin, r1, r2, rL) { ElectronicsToolkitEngine.solveVoltageDivider(vin, r1, r2, rL) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = vinText, onValueChange = { vinText = it }, label = { Text("Vin (V)") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = rLoadText, onValueChange = { rLoadText = it }, label = { Text(s["tk_rload_opt"]) }, singleLine = true, modifier = Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = r1Text, onValueChange = { r1Text = it }, label = { Text("R1 (Ω)") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = r2Text, onValueChange = { r2Text = it }, label = { Text("R2 (Ω)") }, singleLine = true, modifier = Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile("Vout", UnitFormatter.formatSI(res.vOutUnloaded, "V", 3), PositiveRailColor, modifier = Modifier.weight(1f))
        VoltLabMetricTile(
          label = s["tk_div_loaded"],
          value = res.vOutLoaded?.let { UnitFormatter.formatSI(it, "V", 3) } ?: "—",
          valueColor = Channel1Color,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile("I_div", UnitFormatter.formatSI(res.totalCurrentA, "A", 2), tokens.textPrimary, modifier = Modifier.weight(1f))
      }
      Text(
        text = "E24: R1 ≈ ${UnitFormatter.formatSI(res.nearestR1E24, "Ω", 1)} (${UnitFormatter.formatSI(res.powerR1W, "W", 2)}), " +
          "R2 ≈ ${UnitFormatter.formatSI(res.nearestR2E24, "Ω", 1)} (${UnitFormatter.formatSI(res.powerR2W, "W", 2)})",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )
      if (onBlueprint != null) {
        InsertBlueprintButton(actionLabel) {
          onBlueprint(ElectronicsToolkitEngine.buildVoltageDividerSubcircuit(vin, r1, r2))
        }
      }
    }
  }
}

@Composable
private fun ResistorColorCodeCard() {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var bandCount by rememberSaveable { mutableIntStateOf(4) }
  var b1 by rememberSaveable { mutableStateOf(ResistorBandColor.BROWN) }
  var b2 by rememberSaveable { mutableStateOf(ResistorBandColor.BLACK) }
  var b3 by rememberSaveable { mutableStateOf(ResistorBandColor.BLACK) }
  var bMul by rememberSaveable { mutableStateOf(ResistorBandColor.RED) }
  var bTol by rememberSaveable { mutableStateOf(ResistorBandColor.GOLD) }
  var targetOhmsInput by rememberSaveable { mutableStateOf("1k") }
  var editingBandIdx by rememberSaveable { mutableIntStateOf(0) }

  val bands = if (bandCount == 5) listOf(b1, b2, b3, bMul, bTol) else listOf(b1, b2, bMul, bTol)
  val decoded = remember(bands) { ElectronicsToolkitEngine.decodeResistorBands(bands) }
  val e12Match = remember(decoded) { decoded?.let { ElectronicsToolkitEngine.nearestStandardValue(it.resistanceOhms, ESeries.E12) } }
  val e24Match = remember(decoded) { decoded?.let { ElectronicsToolkitEngine.nearestStandardValue(it.resistanceOhms, ESeries.E24) } }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        VoltLabFilterChip(selected = bandCount == 4, label = s["tk_4_band"], onClick = { bandCount = 4 })
        VoltLabFilterChip(selected = bandCount == 5, label = s["tk_5_band"], onClick = { bandCount = 5 })
      }

      // Visual Resistor Canvas
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surfaceCard)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
          val w = size.width
          val h = size.height
          // Leads
          drawLine(Color(0xFF9EA5B0), Offset(w * 0.08f, h * 0.5f), Offset(w * 0.92f, h * 0.5f), strokeWidth = 6f)
          // Body
          val bx = w * 0.22f
          val bw = w * 0.56f
          val bodyColor = if (bandCount == 5) Color(0xFF5FA8D3) else Color(0xFFD8BC8E)
          drawRoundRect(
            color = bodyColor,
            topLeft = Offset(bx, h * 0.16f),
            size = Size(bw, h * 0.68f),
            cornerRadius = CornerRadius(14f, 14f),
          )
          val slots = bands.size
          bands.forEachIndexed { idx, col ->
            val frac = if (idx == slots - 1) 0.84f else 0.16f + idx * (0.50f / (slots - 1))
            val rx = bx + bw * frac
            drawRect(
              color = Color(col.argb),
              topLeft = Offset(rx, h * 0.16f),
              size = Size(bw * 0.065f, h * 0.68f),
            )
          }
        }
      }

      Text(
        text = decoded?.formattedOhms ?: "—",
        style = MaterialTheme.typography.titleMedium,
        color = Channel1Color,
      )
      if (e12Match != null && e24Match != null) {
        Text(
          text = "E12: ${UnitFormatter.formatSI(e12Match.nearestValue, "Ω", 1)}  •  E24: ${UnitFormatter.formatSI(e24Match.nearestValue, "Ω", 1)}",
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }

      // Encode from numeric Ω
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          value = targetOhmsInput,
          onValueChange = { targetOhmsInput = it },
          label = { Text(s["tk_encode_ohms"]) },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(
          onClick = {
            val ohms = UnitFormatter.parseSI(targetOhmsInput) ?: return@OutlinedButton
            val enc = ElectronicsToolkitEngine.encodeResistorValue(ohms, bandCount, bTol.tolerancePct ?: 5.0)
            if (bandCount == 5 && enc.bands.size == 5) {
              b1 = enc.bands[0]; b2 = enc.bands[1]; b3 = enc.bands[2]; bMul = enc.bands[3]; bTol = enc.bands[4]
            } else if (enc.bands.size >= 4) {
              b1 = enc.bands[0]; b2 = enc.bands[1]; bMul = enc.bands[2]; bTol = enc.bands[3]
            }
          },
          shape = RoundedCornerShape(9.dp),
        ) {
          Text(s["tk_encode_btn"])
        }
      }

      // Band slot selector & Color Palette
      val slotLabels =
        if (bandCount == 5) listOf("D1", "D2", "D3", s["tk_band_mul"], s["tk_band_tol"])
        else listOf("D1", "D2", s["tk_band_mul"], s["tk_band_tol"])
      val safeSlot = editingBandIdx.coerceIn(0, slotLabels.lastIndex)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        slotLabels.forEachIndexed { idx, lbl ->
          VoltLabFilterChip(
            selected = safeSlot == idx,
            label = "$lbl: ${s["tk_band_color_${bands[idx].name.lowercase(Locale.ROOT)}"]}",
            onClick = { editingBandIdx = idx },
          )
        }
      }
      val eligibleColors =
        when {
          safeSlot < (if (bandCount == 5) 3 else 2) -> ResistorBandColor.entries.filter { it.digit != null && !(safeSlot == 0 && it.digit == 0) }
          safeSlot == (if (bandCount == 5) 3 else 2) -> ResistorBandColor.entries.filter { it.multiplier != null }
          else -> ResistorBandColor.entries.filter { it.tolerancePct != null }
        }
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        eligibleColors.forEach { col ->
          Surface(
            onClick = {
              when {
                bandCount == 5 ->
                  when (safeSlot) {
                    0 -> b1 = col
                    1 -> b2 = col
                    2 -> b3 = col
                    3 -> bMul = col
                    else -> bTol = col
                  }
                else ->
                  when (safeSlot) {
                    0 -> b1 = col
                    1 -> b2 = col
                    2 -> bMul = col
                    else -> bTol = col
                  }
              }
            },
            shape = RoundedCornerShape(8.dp),
            color = tokens.surfaceCard,
            border = BorderStroke(1.dp, if (bands[safeSlot] == col) InfoCyanColor else tokens.borderSubtle),
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(Modifier.size(12.dp).clip(CircleShape).background(Color(col.argb)).border(1.dp, tokens.borderStrong, CircleShape))
              Text(s["tk_band_color_${col.name.lowercase(Locale.ROOT)}"], style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LedResistorCalculatorCard(
  onBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)?,
  actionLabel: String,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var vsText by rememberSaveable { mutableStateOf("5") }
  var vfText by rememberSaveable { mutableStateOf("2.0") }
  var iMaText by rememberSaveable { mutableStateOf("15") }

  val vs = UnitFormatter.parseSI(vsText) ?: 5.0
  val vf = UnitFormatter.parseSI(vfText) ?: 2.0
  val iMa = iMaText.trim().replace(',', '.').toDoubleOrNull() ?: 15.0
  val res = remember(vs, vf, iMa) { ElectronicsToolkitEngine.solveLedResistor(vs, vf, iMa) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = vsText, onValueChange = { vsText = it }, label = { Text("Vs (V)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = vfText, onValueChange = { vfText = it }, label = { Text("Vf (V)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = iMaText, onValueChange = { iMaText = it }, label = { Text("I (mA)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      if (!res.valid) {
        Text(
          text = s.format("tk_err_led_voltage", UnitFormatter.formatNumber(vs, 2), UnitFormatter.formatNumber(vf, 2)),
          style = MaterialTheme.typography.bodySmall,
          color = ErrorRedColor,
        )
      } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile(s["tk_exact"], UnitFormatter.formatSI(res.exactOhms, "Ω", 1), tokens.textPrimary, modifier = Modifier.weight(1f))
          VoltLabMetricTile("E24", UnitFormatter.formatSI(res.nearestE24Ohms, "Ω", 1), SuccessGreenColor, modifier = Modifier.weight(1f))
          VoltLabMetricTile("E12", UnitFormatter.formatSI(res.nearestE12Ohms, "Ω", 1), Channel1Color, modifier = Modifier.weight(1f))
        }
        Text(
          text = "${s["tk_led_actual"]}: ${UnitFormatter.formatSI(res.actualCurrentA, "A", 2)}  •  " +
            "P = ${UnitFormatter.formatSI(res.resistorPowerW, "W", 3)} (≥ ${res.recommendedWattageW} W)",
          style = TabularMonoMedium,
          color = tokens.textSecondary,
        )
        if (onBlueprint != null) {
          InsertBlueprintButton(actionLabel) {
            onBlueprint(ElectronicsToolkitEngine.buildLedResistorSubcircuit(vs, res.nearestE24Ohms, vf, iMa))
          }
        }
      }
    }
  }
}

@Composable
private fun OpAmpGainCalculatorCard(
  onBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)?,
  actionLabel: String,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var isInverting by rememberSaveable { mutableStateOf(false) }
  var r1Text by rememberSaveable { mutableStateOf("10k") }
  var rfText by rememberSaveable { mutableStateOf("47k") }
  var vinText by rememberSaveable { mutableStateOf("0.5") }

  val r1 = UnitFormatter.parseSI(r1Text)?.takeIf { it > 0.0 } ?: 10000.0
  val rf = UnitFormatter.parseSI(rfText)?.takeIf { it >= 0.0 } ?: 47000.0
  val vin = UnitFormatter.parseSI(vinText) ?: 0.5
  val res = remember(isInverting, r1, rf, vin) { ElectronicsToolkitEngine.solveOpAmpGain(isInverting, r1, rf, vin) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabFilterChip(selected = !isInverting, label = s["tk_opamp_noninv"], onClick = { isInverting = false })
        VoltLabFilterChip(selected = isInverting, label = s["tk_opamp_inv"], onClick = { isInverting = true })
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = r1Text, onValueChange = { r1Text = it }, label = { Text("R1 (Ω)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = rfText, onValueChange = { rfText = it }, label = { Text("Rf (Ω)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = vinText, onValueChange = { vinText = it }, label = { Text("Vin (V)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(s["tk_gain_av"], "${UnitFormatter.formatNumber(res.gain, 2)} V/V", Channel1Color, modifier = Modifier.weight(1f))
        VoltLabMetricTile("dB", "${UnitFormatter.formatNumber(res.gainDb, 1)} dB", tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile("Vout", UnitFormatter.formatSI(res.vOutIdeal, "V", 3), PositiveRailColor, modifier = Modifier.weight(1f))
      }
      if (onBlueprint != null) {
        InsertBlueprintButton(actionLabel) {
          onBlueprint(ElectronicsToolkitEngine.buildOpAmpSubcircuit(isInverting, r1, rf, vin))
        }
      }
    }
  }
}

@Composable
private fun Timer555CalculatorCard(
  onBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)?,
  actionLabel: String,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var astable by rememberSaveable { mutableStateOf(true) }
  var r1Text by rememberSaveable { mutableStateOf("10k") }
  var r2Text by rememberSaveable { mutableStateOf("47k") }
  var cText by rememberSaveable { mutableStateOf("10u") }

  val r1 = UnitFormatter.parseSI(r1Text)?.takeIf { it > 0.0 } ?: 10000.0
  val r2 = UnitFormatter.parseSI(r2Text)?.takeIf { it > 0.0 } ?: 47000.0
  val c = UnitFormatter.parseSI(cText)?.takeIf { it > 0.0 } ?: 10e-6
  val res = remember(astable, r1, r2, c) { ElectronicsToolkitEngine.solveTimer555(astable, r1, r2, c) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabFilterChip(selected = astable, label = s["tk_555_astable"], onClick = { astable = true })
        VoltLabFilterChip(selected = !astable, label = s["tk_555_mono"], onClick = { astable = false })
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = r1Text, onValueChange = { r1Text = it }, label = { Text("R1 (Ω)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        if (astable) {
          OutlinedTextField(value = r2Text, onValueChange = { r2Text = it }, label = { Text("R2 (Ω)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = cText, onValueChange = { cText = it }, label = { Text("C (F)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (astable && res.frequencyHz != null) {
          VoltLabMetricTile("f", UnitFormatter.formatSI(res.frequencyHz, "Hz", 3), Channel1Color, modifier = Modifier.weight(1f))
          VoltLabMetricTile("T", UnitFormatter.formatSI(res.periodSec, "s", 3), tokens.textPrimary, modifier = Modifier.weight(1f))
          VoltLabMetricTile(s["tk_duty_cycle"], "${UnitFormatter.formatNumber(res.dutyCyclePct ?: 0.0, 1)}%", SuccessGreenColor, modifier = Modifier.weight(1f))
        } else {
          VoltLabMetricTile("t_pulse", UnitFormatter.formatSI(res.periodSec, "s", 3), Channel1Color, modifier = Modifier.weight(1f))
        }
      }
      if (onBlueprint != null) {
        InsertBlueprintButton(actionLabel) {
          onBlueprint(ElectronicsToolkitEngine.buildTimer555Subcircuit(astable, r1, r2, c))
        }
      }
    }
  }
}

@Composable
private fun RcRlFilterCalculatorCard(
  onBlueprint: ((GeneratedSubcircuitBlueprint) -> Unit)?,
  actionLabel: String,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var isRc by rememberSaveable { mutableStateOf(true) }
  var rText by rememberSaveable { mutableStateOf("10k") }
  var reactText by rememberSaveable { mutableStateOf("100n") }
  var fTestText by rememberSaveable { mutableStateOf("1k") }

  val r = UnitFormatter.parseSI(rText)?.takeIf { it > 0.0 } ?: 10000.0
  val xVal = UnitFormatter.parseSI(reactText)?.takeIf { it > 0.0 } ?: (if (isRc) 100e-9 else 10e-3)
  val fTest = fTestText.trim().takeIf { it.isNotEmpty() }?.let { UnitFormatter.parseSI(it) }?.takeIf { it > 0.0 }
  val res = remember(isRc, r, xVal, fTest) { ElectronicsToolkitEngine.solveRcRlFilter(isRc, r, xVal, fTest) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabFilterChip(selected = isRc, label = "RC", onClick = {
          isRc = true; reactText = "100n"
        })
        VoltLabFilterChip(selected = !isRc, label = "RL", onClick = {
          isRc = false; reactText = "10m"
        })
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = rText, onValueChange = { rText = it }, label = { Text("R (Ω)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = reactText, onValueChange = { reactText = it }, label = { Text(if (isRc) "C (F)" else "L (H)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = fTestText, onValueChange = { fTestText = it }, label = { Text("f (Hz)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile("fc (-3 dB)", UnitFormatter.formatSI(res.cutoffFreqHz, "Hz", 3), Channel1Color, modifier = Modifier.weight(1f))
        VoltLabMetricTile("τ", UnitFormatter.formatSI(res.tauSec, "s", 3), tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile("5τ", UnitFormatter.formatSI(res.settleTime5TauSec, "s", 2), SuccessGreenColor, modifier = Modifier.weight(1f))
      }
      if (res.gainDbAtTestFreq != null && res.phaseDegAtTestFreq != null) {
        Text(
          text = s.format("tk_filter_at_test_f", UnitFormatter.formatNumber(res.gainDbAtTestFreq, 2), UnitFormatter.formatNumber(res.phaseDegAtTestFreq, 1)),
          style = TabularMonoMedium,
          color = tokens.textSecondary,
        )
      }
      if (isRc && onBlueprint != null) {
        InsertBlueprintButton(actionLabel) {
          onBlueprint(ElectronicsToolkitEngine.buildRcFilterSubcircuit(r, xVal, fTest ?: res.cutoffFreqHz))
        }
      }
    }
  }
}

@Composable
private fun AcImpedanceCalculatorCard() {
  val tokens = VoltLabThemeTokens.current
  var fText by rememberSaveable { mutableStateOf("1k") }
  var rText by rememberSaveable { mutableStateOf("100") }
  var lText by rememberSaveable { mutableStateOf("10m") }
  var cText by rememberSaveable { mutableStateOf("100n") }

  val f = UnitFormatter.parseSI(fText)?.takeIf { it > 0.0 } ?: 1000.0
  val r = UnitFormatter.parseSI(rText)?.takeIf { it >= 0.0 } ?: 100.0
  val l = UnitFormatter.parseSI(lText)?.takeIf { it >= 0.0 } ?: 0.0
  val c = UnitFormatter.parseSI(cText)?.takeIf { it >= 0.0 } ?: 0.0
  val res = remember(f, r, l, c) { ElectronicsToolkitEngine.solveAcImpedance(f, r, l, c) }

  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = fText, onValueChange = { fText = it }, label = { Text("f (Hz)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = rText, onValueChange = { rText = it }, label = { Text("R (Ω)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = lText, onValueChange = { lText = it }, label = { Text("L (H)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = cText, onValueChange = { cText = it }, label = { Text("C (F)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile("XL", UnitFormatter.formatSI(res.xlOhms, "Ω", 2), WarningAmberColor, modifier = Modifier.weight(1f))
        VoltLabMetricTile("XC", UnitFormatter.formatSI(res.xcOhms, "Ω", 2), InfoCyanColor, modifier = Modifier.weight(1f))
        VoltLabMetricTile("|Z|", UnitFormatter.formatSI(res.impedanceMagOhms, "Ω", 2), Channel1Color, modifier = Modifier.weight(1f))
      }
      Text(
        text = "Z = ${UnitFormatter.formatNumber(r, 2)} ${if (res.netReactanceOhms >= 0) "+" else "−"} j${UnitFormatter.formatNumber(kotlin.math.abs(res.netReactanceOhms), 2)} Ω  (${UnitFormatter.formatNumber(res.impedancePhaseDeg, 1)}°)",
        style = TabularMonoMedium,
        color = tokens.textPrimary,
      )
      res.resonantFreqHz?.let { f0 ->
        Text(
          text = "f₀ = ${UnitFormatter.formatSI(f0, "Hz", 3)}" +
            (res.qualityFactor?.let { "  •  Q = ${UnitFormatter.formatNumber(it, 2)}" } ?: "") +
            (res.bandwidthHz?.let { "  •  BW = ${UnitFormatter.formatSI(it, "Hz", 2)}" } ?: ""),
          style = MaterialTheme.typography.labelSmall,
          color = SuccessGreenColor,
        )
      }
    }
  }
}

@Composable
private fun InsertBlueprintButton(
  label: String,
  onClick: () -> Unit,
) {
  Button(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth().testTag("tk_insert_schematic_btn"),
  ) {
    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(label)
  }
}
