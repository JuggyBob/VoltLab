package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.model.WarningSeverity
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.SignalProcessing
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.GroundColor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.NegativeRailColor
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoLarge
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlin.math.abs

private enum class BenchDmmMode(val uiKey: String) {
  DC_V("dmm_mode_dc_v"),
  AC_V("dmm_mode_ac_v"),
  DC_I("dmm_mode_dc_i"),
  AC_I("dmm_mode_ac_i"),
  RES("dmm_mode_res"),
  CONT("dmm_mode_cont"),
  DIODE("dmm_mode_diode"),
}

@Composable
fun MultimeterDiagnosticsSheet(
  components: List<PlacedComponent>,
  snapshot: SimulationSnapshot,
  onDismiss: () -> Unit,
  project: com.example.model.CircuitProject? = null,
  onRunDcSolve: (() -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val availableNets = remember(snapshot.nodeVoltages) { snapshot.nodeVoltages.keys.sorted() }
  var dmmMode by remember { mutableStateOf(BenchDmmMode.DC_V) }
  var posNet by remember(availableNets) { mutableIntStateOf(availableNets.firstOrNull { it > 0 } ?: 0) }
  var negNet by remember(availableNets) { mutableIntStateOf(0) }
  var selectedCompId by remember(components) { mutableStateOf(components.firstOrNull { it.typeId !in setOf("ground", "junction") }?.id) }

  val netLabelMap = project?.netLabels ?: emptyMap()
  fun netName(netId: Int): String {
    val custom = netLabelMap[netId.toString()]
    return when {
      netId == 0 -> strings["dmm_net_gnd"]
      !custom.isNullOrBlank() -> strings.format("dmm_net_named", custom, netId)
      else -> strings.format("dmm_net_generic", netId)
    }
  }

  // Compute interactive bench DMM measurement from real MNA & transient history
  val (primaryReadout, subReadout, readoutColor) =
    remember(dmmMode, posNet, negNet, selectedCompId, snapshot, project, strings, catalog) {
      when (dmmMode) {
        BenchDmmMode.DC_V -> {
          if (snapshot.nodeVoltages.isEmpty()) {
            Triple("— V", strings["dmm_tap_measure"], tokens.textSecondary)
          } else {
            val v = (snapshot.nodeVoltages[posNet] ?: 0.0) - (snapshot.nodeVoltages[negNet] ?: 0.0)
            Triple(UnitFormatter.formatSI(v, "V", 3), "${netName(posNet)} → ${netName(negNet)}", PositiveRailColor)
          }
        }
        BenchDmmMode.AC_V -> {
          val hist = snapshot.oscilloscopeHistory
          if (hist.size < 4) {
            Triple("— Vrms", strings["dmm_req_transient"], WarningAmberColor)
          } else {
            val diffs = hist.map { s -> (s.netVoltages[posNet] ?: 0.0) - (s.netVoltages[negNet] ?: 0.0) }
            val avg = diffs.average()
            val acRms = kotlin.math.sqrt(diffs.sumOf { (it - avg) * (it - avg) } / diffs.size)
            Triple(UnitFormatter.formatSI(acRms, "Vrms", 3), strings["dmm_true_rms"], Channel1Color)
          }
        }
        BenchDmmMode.DC_I -> {
          val comp = components.firstOrNull { it.id == selectedCompId }
          val st = comp?.let { snapshot.componentStates[it.id] }
          if (comp == null || st == null) {
            Triple("— A", strings["dmm_select_part_solve"], tokens.textSecondary)
          } else {
            Triple(UnitFormatter.formatSI(st.branchCurrentAmps, "A", 3), strings.format("dmm_series_branch", comp.label), Channel1Color)
          }
        }
        BenchDmmMode.AC_I -> {
          val comp = components.firstOrNull { it.id == selectedCompId }
          val hist = snapshot.oscilloscopeHistory
          if (comp == null || hist.size < 4) {
            Triple("— Arms", strings["dmm_req_trans_probe"], WarningAmberColor)
          } else {
            val (ts, iseries) = SignalProcessing.extractSeries(hist, comp.label, true)
            val m = SignalProcessing.measureWaveform(ts, iseries)
            Triple(UnitFormatter.formatSI(m.rms, "Arms", 3), strings.format("dmm_rms_in_part", comp.label), Channel1Color)
          }
        }
        BenchDmmMode.RES -> {
          if (project == null || posNet == negNet) {
            Triple(if (posNet == negNet) UnitFormatter.formatSI(0.0, "Ω", 2) else "— Ω", strings["dmm_select_distinct"], tokens.textSecondary)
          } else {
            val th = EquivalentCircuitSolver.computeTheveninNorton(project, posNet, negNet, catalog)
            if (th.isOpenCircuit) Triple(strings["dmm_ol_open"], strings["dmm_ol_gt5m"], WarningAmberColor)
            else Triple(UnitFormatter.formatSI(th.rThOhms, "Ω", 2), strings["dmm_eq_r_nets"], SuccessGreenColor)
          }
        }
        BenchDmmMode.CONT -> {
          if (project == null) {
            Triple("—", strings["dmm_cont_unavail"], tokens.textSecondary)
          } else if (posNet == negNet) {
            Triple(strings["dmm_cont_beep_zero"], strings["dmm_cont_same_node"], SuccessGreenColor)
          } else {
            val th = EquivalentCircuitSolver.computeTheveninNorton(project, posNet, negNet, catalog)
            if (!th.isOpenCircuit && th.rThOhms < 25.0) {
              Triple(strings.format("dmm_cont_beep", UnitFormatter.formatSI(th.rThOhms, "Ω", 1)), strings["dmm_cont_lt25"], SuccessGreenColor)
            } else {
              Triple(strings["dmm_cont_open_ol"], strings.format("dmm_cont_gt25", UnitFormatter.formatSI(th.rThOhms, "Ω", 1)), ErrorRedColor)
            }
          }
        }
        BenchDmmMode.DIODE -> {
          val target = components.firstOrNull { it.id == selectedCompId }
          val st = target?.let { snapshot.componentStates[it.id] }
          val vf = st?.voltageDropVolts
          when {
            target == null || st == null -> Triple("— V", strings["dmm_diode_select"], tokens.textSecondary)
            abs(vf ?: 0.0) < 0.03 -> Triple(strings["dmm_diode_short"], strings.format("dmm_diode_zero", target.label), WarningAmberColor)
            (vf ?: 0.0) in 0.05..3.8 -> Triple(strings.format("dmm_diode_fwd", String.format(strings.language.locale, "%.3f", vf)), strings.format("dmm_diode_fwd_sub", target.label), SuccessGreenColor)
            else -> Triple(strings["dmm_diode_ol"], strings.format("dmm_diode_rev_sub", target.label, String.format(strings.language.locale, "%.2f", vf ?: 0.0)), ErrorRedColor)
          }
        }
      }
    }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(strings["dmm_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        if (onRunDcSolve != null) {
          Button(
            onClick = onRunDcSolve,
            shape = RoundedCornerShape(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.testTag("dmm_solve_dc_btn"),
          ) {
            Text(strings["dmm_measure_btn"], style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      // Benchtop Digital Multimeter Card
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(strings["dmm_card_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)

          Surface(
            color = InstrumentScreenBg,
            border = BorderStroke(1.dp, tokens.borderStrong),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings[dmmMode.uiKey], style = MaterialTheme.typography.labelMedium, color = WarningAmberColor)
                Text(subReadout, style = MaterialTheme.typography.labelSmall, color = Color(0xFF8B949E))
              }
              Text(primaryReadout, style = TabularMonoLarge, color = readoutColor, modifier = Modifier.testTag("dmm_primary_readout"))
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            BenchDmmMode.entries.forEach { m ->
              VoltLabFilterChip(
                selected = dmmMode == m,
                label = strings[m.uiKey],
                onClick = { dmmMode = m },
                modifier = Modifier.testTag("dmm_mode_${m.name}"),
              )
            }
          }

          if (dmmMode in setOf(BenchDmmMode.DC_V, BenchDmmMode.AC_V, BenchDmmMode.RES, BenchDmmMode.CONT)) {
            if (availableNets.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(strings["dmm_red_probe"], style = MaterialTheme.typography.labelSmall, color = PositiveRailColor)
                availableNets.forEach { n ->
                  VoltLabFilterChip(selected = posNet == n, label = netName(n), onClick = { posNet = n })
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(strings["dmm_com_probe"], style = MaterialTheme.typography.labelSmall, color = GroundColor)
                availableNets.forEach { n ->
                  VoltLabFilterChip(selected = negNet == n, label = netName(n), onClick = { negNet = n })
                }
              }
            }
          } else {
            val probeable = components.filter { it.typeId !in setOf("ground", "junction") }
            if (probeable.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(strings["dmm_part_probe"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                probeable.forEach { c ->
                  VoltLabFilterChip(selected = selectedCompId == c.id, label = c.label, onClick = { selectedCompId = c.id })
                }
              }
            }
          }
        }
      }

      // Tabular Solver Summary Grid
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(
          label = strings["dmm_metric_power"],
          value = UnitFormatter.formatSI(snapshot.totalPowerWatts, "W", 3),
          valueColor = SuccessGreenColor,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["dmm_metric_time"],
          value = UnitFormatter.formatSI(snapshot.simTimeSec, "s", 3),
          valueColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(
          label = strings["dmm_metric_nodes"],
          value = "${snapshot.nodeVoltages.size}",
          valueColor = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["dmm_metric_iters"],
          value = "${snapshot.iterationCount}",
          valueColor = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
      }

      // Placed Bench Instruments
      val meters = components.filter { it.typeId in setOf("voltmeter", "ammeter", "ohmmeter", "multimeter", "wattmeter", "frequency_counter", "voltage_probe", "current_probe") }
      if (meters.isNotEmpty()) {
        VoltLabSectionHeader(title = strings["dmm_instruments_header"], trailing = strings.format("dmm_active_count", meters.size))
        meters.forEach { m ->
          val st = snapshot.componentStates[m.id]
          val fallbackTypeName = ComponentCatalog.find(m.typeId)?.let { catalog.componentName(it) } ?: m.typeId
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(m.label, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                Text(
                  text = st?.secondaryReading?.ifBlank { fallbackTypeName } ?: fallbackTypeName,
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                )
              }
              Text(
                text = st?.meterReading?.ifBlank { "—" } ?: "—",
                style = TabularMonoLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      // Node Voltages Table
      if (snapshot.nodeVoltages.isNotEmpty()) {
        VoltLabSectionHeader(title = strings["dmm_nodes_header"], trailing = strings.format("dmm_nets_count", snapshot.nodeVoltages.size))
        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val entries = snapshot.nodeVoltages.entries.sortedBy { it.key }
            entries.forEachIndexed { idx, (netId, volts) ->
              if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
              val vColor =
                when {
                  netId == 0 -> GroundColor
                  volts > 0.4 -> PositiveRailColor
                  volts < -0.4 -> NegativeRailColor
                  else -> tokens.textPrimary
                }
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = netName(netId),
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textPrimary,
                )
                Text(
                  text = UnitFormatter.formatSI(volts, "V", 3),
                  style = TabularMonoMedium,
                  color = vColor,
                )
              }
            }
          }
        }
      }

      // Diagnostics / Warnings
      if (snapshot.warnings.isNotEmpty()) {
        VoltLabSectionHeader(title = strings["dmm_warnings_header"], trailing = "${snapshot.warnings.size}")
        snapshot.warnings.forEach { w ->
          val col =
            when (w.severity) {
              WarningSeverity.ERROR -> ErrorRedColor
              WarningSeverity.WARNING -> WarningAmberColor
              WarningSeverity.INFO -> MaterialTheme.colorScheme.primary
            }
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(col.copy(alpha = 0.10f))
                .border(1.dp, col.copy(alpha = 0.32f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(w.title, style = MaterialTheme.typography.labelLarge, color = col)
            Text(w.message, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}
