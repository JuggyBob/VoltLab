package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.LocalStrings
import com.example.model.AcFrequencyPoint
import com.example.model.CircuitProject
import com.example.model.UnitFormatter
import com.example.simulation.AcPhasorResult
import com.example.simulation.AcPhasorSolver
import com.example.simulation.PhasorConvention
import com.example.simulation.PhasorQuantity
import com.example.simulation.ReactiveBehavior
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.Channel3Color
import com.example.ui.theme.Channel4Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentGraticuleMajor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private enum class PhasorPlotDomain {
  VOLTAGES,
  CURRENTS,
}

private data class PlotVectorItem(
  val id: String,
  val label: String,
  val quantity: PhasorQuantity,
  val unit: String,
  val color: Color,
  val highlightComponentId: String? = null,
)

@Composable
fun AcPhasorSheet(
  project: CircuitProject,
  acSweepPoints: List<AcFrequencyPoint> = emptyList(),
  initialFrequencyHz: Double? = null,
  onHighlightComponent: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      AcPhasorPanel(
        project = project,
        acSweepPoints = acSweepPoints,
        initialFrequencyHz = initialFrequencyHz,
        onHighlightComponent = { cid ->
          onHighlightComponent(cid)
          onDismiss()
        },
      )
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun AcPhasorPanel(
  project: CircuitProject,
  acSweepPoints: List<AcFrequencyPoint> = emptyList(),
  initialFrequencyHz: Double? = null,
  onHighlightComponent: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current

  val defaultFreq = remember(project.id, initialFrequencyHz) {
    initialFrequencyHz?.takeIf { it.isFinite() && it > 0.0 } ?: AcPhasorSolver.defaultFrequencyFor(project)
  }
  var frequencyHz by rememberSaveable(project.id, initialFrequencyHz) { mutableDoubleStateOf(defaultFreq) }
  var freqInput by rememberSaveable(project.id, initialFrequencyHz) {
    mutableStateOf(UnitFormatter.formatNumber(defaultFreq, 3))
  }
  var convention by rememberSaveable(project.id) { mutableStateOf(PhasorConvention.RMS) }
  var plotDomain by rememberSaveable(project.id) { mutableStateOf(PhasorPlotDomain.VOLTAGES) }
  var selectedVectorIdx by rememberSaveable(project.id) { mutableIntStateOf(0) }
  var nodesExpanded by rememberSaveable(project.id) { mutableStateOf(true) }
  var impedancesExpanded by rememberSaveable(project.id) { mutableStateOf(true) }

  val result: AcPhasorResult =
    remember(project, frequencyHz, convention) {
      AcPhasorSolver.analyze(project, frequencyHz, convention)
    }

  val palette = listOf(Channel1Color, Channel2Color, Channel3Color, Channel4Color, WarningAmberColor, PositiveRailColor)

  val plotVectors: List<PlotVectorItem> =
    remember(result, plotDomain) {
      if (!result.converged) emptyList()
      else if (plotDomain == PhasorPlotDomain.VOLTAGES) {
        val nodeVecs =
          result.nodePhasors.mapIndexed { idx, np ->
            PlotVectorItem(
              id = "node_${np.netId}",
              label = "V(${np.netName.substringBefore(" (")})",
              quantity = np.voltagePhasor,
              unit = "V",
              color = palette[idx % palette.size],
            )
          }
        val compVecs =
          result.componentImpedances
            .filter { it.behavior != ReactiveBehavior.SOURCE && it.voltagePhasor.mag > 1e-9 }
            .take(4)
            .mapIndexed { idx, c ->
              PlotVectorItem(
                id = "compV_${c.componentId}",
                label = "V_${c.label}",
                quantity = c.voltagePhasor,
                unit = "V",
                color = palette[(idx + nodeVecs.size) % palette.size],
                highlightComponentId = c.componentId,
              )
            }
        (nodeVecs + compVecs).take(8)
      } else {
        result.componentImpedances
          .filter { it.currentPhasor.mag > 1e-12 }
          .take(8)
          .mapIndexed { idx, c ->
            PlotVectorItem(
              id = "compI_${c.componentId}",
              label = "I_${c.label}",
              quantity = c.currentPhasor,
              unit = "A",
              color = palette[idx % palette.size],
              highlightComponentId = c.componentId,
            )
          }
      }
    }

  val animDur = if (tokens.animationsEnabled) 180 else 0

  Column(
    modifier = modifier.fillMaxWidth().testTag("ac_phasor_panel"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Header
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
        Icon(
          imageVector = Icons.Rounded.Bolt,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = s["phasor_title"],
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "f = ${UnitFormatter.formatSI(result.frequencyHz, "Hz", 3)}  •  ω = ${UnitFormatter.formatSI(result.omegaRadPerSec, "rad/s", 2)}",
          style = TabularMonoMedium,
          color = tokens.textSecondary,
        )
      }
    }

    // 2. Excitation Frequency & Conventions Card
    VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        VoltLabSectionHeader(title = s["phasor_freq_section"])

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s["phasor_freq_label"],
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textSecondary,
          )
          Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = freqInput,
              onValueChange = { freqInput = it },
              singleLine = true,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp).testTag("phasor_freq_input"),
            )
            Button(
              onClick = {
                val parsed = UnitFormatter.parseSI(freqInput.trim())?.takeIf { it.isFinite() && it > 0.0 }
                if (parsed != null) {
                  frequencyHz = parsed.coerceIn(1e-3, 1e9)
                  freqInput = UnitFormatter.formatNumber(frequencyHz, 3)
                }
              },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 18.dp),
              modifier = Modifier.fillMaxHeight().heightIn(min = 56.dp).testTag("phasor_freq_apply_btn"),
            ) {
              Text(s["phasor_apply_btn"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
          }
        }

        // Quick frequency presets (+ resonance frequency if available)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val presets = buildList {
            add("50 Hz" to 50.0)
            add("60 Hz" to 60.0)
            add("1 kHz" to 1000.0)
            add("10 kHz" to 10000.0)
            result.resonance?.let { res ->
              add("f₀ (${UnitFormatter.formatSI(res.resonantFreqHz, "Hz", 2)})" to res.resonantFreqHz)
            }
          }
          presets.forEach { (label, f) ->
            VoltLabFilterChip(
              selected = abs(frequencyHz - f) / max(f, 1e-6) < 0.01,
              label = label,
              onClick = {
                frequencyHz = f
                freqInput = UnitFormatter.formatNumber(f, 3)
              },
              modifier = Modifier.minimumInteractiveComponentSize(),
            )
          }
        }

        // Scrubber across AC Bode frequency span if present
        if (acSweepPoints.size >= 2) {
          val fMin = acSweepPoints.minOf { it.frequencyHz }.coerceAtLeast(0.1)
          val fMax = acSweepPoints.maxOf { it.frequencyHz }.coerceAtLeast(fMin * 2.0)
          val logMin = log10(fMin)
          val logMax = log10(fMax)
          val curSlider = ((log10(frequencyHz.coerceIn(fMin, fMax)) - logMin) / (logMax - logMin).coerceAtLeast(1e-6)).toFloat().coerceIn(0f, 1f)
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s["phasor_sweep_scrub"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            Slider(
              value = curSlider,
              onValueChange = { frac ->
                val f = 10.0.pow(logMin + frac * (logMax - logMin))
                frequencyHz = f
                freqInput = UnitFormatter.formatNumber(f, 3)
              },
            )
          }
        }

        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))

        // Magnitude Convention (RMS/Peak) + Vector Plot Domain (Voltages/Currents)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          VoltLabFilterChip(
            selected = convention == PhasorConvention.RMS,
            label = s["phasor_mode_rms"],
            onClick = { convention = PhasorConvention.RMS },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("phasor_rms_chip"),
          )
          VoltLabFilterChip(
            selected = convention == PhasorConvention.PEAK,
            label = s["phasor_mode_peak"],
            onClick = { convention = PhasorConvention.PEAK },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("phasor_peak_chip"),
          )
          VerticalDivider(
            modifier = Modifier.height(24.dp).padding(horizontal = 4.dp),
            color = tokens.borderSubtle,
          )
          VoltLabFilterChip(
            selected = plotDomain == PhasorPlotDomain.VOLTAGES,
            label = s["phasor_plot_v"],
            onClick = {
              plotDomain = PhasorPlotDomain.VOLTAGES
              selectedVectorIdx = 0
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          )
          VoltLabFilterChip(
            selected = plotDomain == PhasorPlotDomain.CURRENTS,
            label = s["phasor_plot_i"],
            onClick = {
              plotDomain = PhasorPlotDomain.CURRENTS
              selectedVectorIdx = 0
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          )
        }
      }
    }

    if (result.limitations.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = WarningAmberColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          result.limitations.forEach { lim ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
              Icon(Icons.Rounded.Info, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(15.dp).padding(top = 2.dp))
              Text(lim, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }

    if (!result.converged) {
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = ErrorRedColor.copy(alpha = 0.10f)) {
        Text(
          text = result.errorMessage ?: s["phasor_solve_failed"],
          style = MaterialTheme.typography.bodySmall,
          color = ErrorRedColor,
          modifier = Modifier.padding(12.dp),
        )
      }
      return@Column
    }

    // 3. Polar Phasor Diagram + Legend + Readout Card
    VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PhasorDiagramCanvas(
          vectors = plotVectors,
          selectedIndex = selectedVectorIdx.coerceIn(0, (plotVectors.size - 1).coerceAtLeast(0)),
          onSelectIndex = { selectedVectorIdx = it },
          modifier = Modifier.fillMaxWidth().testTag("phasor_diagram_canvas"),
        )

        if (plotVectors.isNotEmpty()) {
          val activeIdx = selectedVectorIdx.coerceIn(0, plotVectors.lastIndex)
          val activeVec = plotVectors[activeIdx]
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            plotVectors.forEachIndexed { idx, v ->
              Surface(
                onClick = { selectedVectorIdx = idx },
                shape = RoundedCornerShape(8.dp),
                color = if (idx == activeIdx) tokens.accentSoftFill else tokens.surfaceCard,
                border = BorderStroke(1.dp, if (idx == activeIdx) v.color else tokens.borderSubtle),
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Box(Modifier.size(8.dp).clip(CircleShape).background(v.color))
                  Text(v.label, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary)
                }
              }
            }
          }

          Surface(
            color = tokens.surfaceCard,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            androidx.compose.animation.AnimatedContent(
              targetState = activeVec to convention,
              transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
              label = "active_phasor_readout",
            ) { (vec, conv) ->
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  text = "${vec.label} (${if (conv == PhasorConvention.RMS) s["phasor_mode_rms"] else s["phasor_mode_peak"]})",
                  style = MaterialTheme.typography.labelLarge,
                  color = vec.color,
                )
                Text(
                  text = "${s["phasor_polar"]}: ${vec.quantity.formatPolar(vec.unit, 3)}   •   ${s["phasor_rect"]}: ${vec.quantity.formatRect(vec.unit, 3)}",
                  style = TabularMonoMedium,
                  color = tokens.textPrimary,
                )
              }
            }
          }
        }
      }
    }

    // 4. Power & Resonance Summary Card
    val behaviorText =
      when (result.dominantPhaseCharacter) {
        ReactiveBehavior.CAPACITIVE -> s["phasor_char_leading"]
        ReactiveBehavior.INDUCTIVE -> s["phasor_char_lagging"]
        ReactiveBehavior.RESISTIVE -> s["phasor_char_resistive"]
        else -> s["phasor_char_resistive"]
      }
    VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile(
            label = s["phasor_real_power"],
            value = UnitFormatter.formatSI(result.totalRealPowerWatts, "W", 3),
            valueColor = WarningAmberColor,
            modifier = Modifier.weight(1f),
          )
          VoltLabMetricTile(
            label = s["phasor_reactive_power"],
            value = UnitFormatter.formatSI(result.totalReactivePowerVar, "VAR", 3),
            valueColor = InfoCyanColor,
            modifier = Modifier.weight(1f),
          )
          VoltLabMetricTile(
            label = s["phasor_pf"],
            value = result.powerFactor?.let { String.format(Locale.US, "%.3f", it) } ?: "—",
            valueColor = SuccessGreenColor,
            modifier = Modifier.weight(1f),
          )
        }
        Surface(
          color = tokens.surfaceCard,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${s["phasor_phase_behavior"]}: $behaviorText", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            result.resonance?.let { res ->
              Text(
                text = "${s["phasor_resonance_f0"]}: ${UnitFormatter.formatSI(res.resonantFreqHz, "Hz", 3)}" +
                  (res.qualityFactor?.let { "  •  Q ≈ ${UnitFormatter.formatNumber(it, 2)}" } ?: ""),
                style = TabularMonoMedium,
                color = Channel1Color,
              )
              Text(res.relationToSelectedFreq, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
          }
        }
      }
    }

    // 5. Collapsible Node Voltage Phasors Table
    if (result.nodePhasors.isNotEmpty()) {
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { nodesExpanded = !nodesExpanded }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "${s["phasor_nodes_hdr"]} (${result.nodePhasors.size})",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Icon(
              imageVector = if (nodesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
              contentDescription = if (nodesExpanded) s["common_collapse"] else s["common_expand"],
              tint = tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          AnimatedVisibility(
            visible = nodesExpanded,
            enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
            exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              result.nodePhasors.forEachIndexed { idx, np ->
                if (idx > 0) HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = np.netName,
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Column(horizontalAlignment = Alignment.End) {
                    Text(np.voltagePhasor.formatPolar("V", 3), style = TabularMonoMedium, color = Channel1Color)
                    Text(np.voltagePhasor.formatRect("V", 3), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  }
                }
              }
            }
          }
        }
      }
    }

    // 6. Collapsible Component Impedances Table
    if (result.componentImpedances.isNotEmpty()) {
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { impedancesExpanded = !impedancesExpanded }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "${s["phasor_impedances_hdr"]} (${result.componentImpedances.size})",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Icon(
              imageVector = if (impedancesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
              contentDescription = if (impedancesExpanded) s["common_collapse"] else s["common_expand"],
              tint = tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          AnimatedVisibility(
            visible = impedancesExpanded,
            enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
            exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              result.componentImpedances.forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .clickable { onHighlightComponent(entry.componentId) }
                      .padding(horizontal = 4.dp, vertical = 6.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = entry.label,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = tokens.textPrimary,
                      maxLines = 1,
                      overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Text(
                      text =
                        if (entry.behavior == ReactiveBehavior.SOURCE) s["phasor_source_tag"]
                        else "Z = ${entry.impedance.formatPolar("Ω", 2)}",
                      style = TabularMonoMedium,
                      color =
                        when (entry.behavior) {
                          ReactiveBehavior.CAPACITIVE -> Channel2Color
                          ReactiveBehavior.INDUCTIVE -> WarningAmberColor
                          ReactiveBehavior.SOURCE -> PositiveRailColor
                          else -> Channel1Color
                        },
                    )
                  }
                  if (entry.behavior != ReactiveBehavior.SOURCE) {
                    Text(
                      text = "R + jX = ${entry.impedance.formatRect("Ω", 2)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                  }
                  Text(
                    text = "V = ${entry.voltagePhasor.formatPolar("V", 2)}   •   I = ${entry.currentPhasor.formatPolar("A", 2)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PhasorDiagramCanvas(
  vectors: List<PlotVectorItem>,
  selectedIndex: Int,
  onSelectIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val measurer = rememberTextMeasurer()
  val dash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) }
  val maxMag = remember(vectors) { (vectors.maxOfOrNull { it.quantity.mag } ?: 1.0).coerceAtLeast(1e-6) }

  Box(
    modifier =
      modifier
        .height(230.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(InstrumentScreenBg)
        .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
        .pointerInput(vectors) {
          detectTapGestures { tap ->
            if (vectors.isEmpty()) return@detectTapGestures
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radius = minOf(size.width, size.height) * 0.39f
            var bestIdx = 0
            var bestDist = Float.POSITIVE_INFINITY
            vectors.forEachIndexed { idx, v ->
              val frac = (v.quantity.mag / maxMag).toFloat().coerceIn(0.05f, 1f)
              val rad = Math.toRadians(v.quantity.angleDeg)
              val tx = cx + (radius * frac * cos(rad)).toFloat()
              val ty = cy - (radius * frac * sin(rad)).toFloat()
              val d = hypot((tap.x - tx).toDouble(), (tap.y - ty).toDouble()).toFloat()
              if (d < bestDist) {
                bestDist = d
                bestIdx = idx
              }
            }
            onSelectIndex(bestIdx)
          }
        },
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width * 0.5f
      val cy = size.height * 0.5f
      val radius = minOf(size.width, size.height) * 0.39f

      // Polar reference rings
      drawCircle(InstrumentGraticule, radius = radius * 0.5f, center = Offset(cx, cy), style = Stroke(1f, pathEffect = dash))
      drawCircle(InstrumentGraticuleMajor, radius = radius, center = Offset(cx, cy), style = Stroke(1.3f))

      // Re / Im axes
      drawLine(InstrumentGraticuleMajor, Offset(cx - radius - 14f, cy), Offset(cx + radius + 14f, cy), 1.2f)
      drawLine(InstrumentGraticuleMajor, Offset(cx, cy - radius - 14f), Offset(cx, cy + radius + 14f), 1.2f)

      val axisStyle = TextStyle(color = Color(0xFF9EA5B0), fontSize = 9.sp, fontWeight = FontWeight.Medium)
      drawText(measurer, "0° (+Re)", Offset(cx + radius - 26f, cy + 4f), style = axisStyle)
      drawText(measurer, "+90° (+j)", Offset(cx + 4f, cy - radius - 14f), style = axisStyle)
      drawText(measurer, "-90° (-j)", Offset(cx + 4f, cy + radius + 2f), style = axisStyle)

      vectors.forEachIndexed { idx, v ->
        val mag = v.quantity.mag
        if (mag < 1e-12) return@forEachIndexed
        val frac = (mag / maxMag).toFloat().coerceIn(0.08f, 1f)
        val rad = Math.toRadians(v.quantity.angleDeg)
        val ex = cx + (radius * frac * cos(rad)).toFloat()
        val ey = cy - (radius * frac * sin(rad)).toFloat()
        val isSel = idx == selectedIndex
        val strokeW = if (isSel) 4.2f else 2.6f

        drawLine(
          color = v.color,
          start = Offset(cx, cy),
          end = Offset(ex, ey),
          strokeWidth = strokeW,
          cap = StrokeCap.Round,
        )

        // Arrowhead
        val angle = atan2((ey - cy).toDouble(), (ex - cx).toDouble())
        val headLen = if (isSel) 13f else 10f
        val leftX = ex - headLen * cos(angle - PI / 7.0).toFloat()
        val leftY = ey - headLen * sin(angle - PI / 7.0).toFloat()
        val rightX = ex - headLen * cos(angle + PI / 7.0).toFloat()
        val rightY = ey - headLen * sin(angle + PI / 7.0).toFloat()
        drawLine(v.color, Offset(ex, ey), Offset(leftX, leftY), strokeW, cap = StrokeCap.Round)
        drawLine(v.color, Offset(ex, ey), Offset(rightX, rightY), strokeW, cap = StrokeCap.Round)

        if (isSel) {
          drawCircle(Color.White.copy(alpha = 0.85f), radius = 4f, center = Offset(ex, ey))
        }
        val lblOffset = Offset((ex + 5f).coerceAtMost(size.width - 54f), (ey - 10f).coerceIn(4f, size.height - 16f))
        drawText(
          measurer,
          v.label,
          lblOffset,
          style = TextStyle(color = v.color, fontSize = 9.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium),
        )
      }
    }
  }
}
