package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentGraticuleMajor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

private fun Double.finiteOr(fallback: Double): Double = if (isFinite()) this else fallback

internal fun generatorWaveformName(component: PlacedComponent, def: ComponentDefinition): String =
  when (component.typeId) {
    "function_generator" -> UnitFormatter.getString(def, component.params, "waveform")
    "clock_generator", "pulse_generator" -> "Pulse"
    else -> "Sine"
  }

internal fun evaluateGeneratorPreviewSample(
  component: PlacedComponent,
  def: ComponentDefinition,
  normPhase: Double,
): Double {
  val duty =
    (if (def.params.any { it.key == "dutyCycle" }) UnitFormatter.getDouble(def, component.params, "dutyCycle").finiteOr(50.0) else 50.0)
      .div(100.0)
      .coerceIn(0.01, 0.99)
  return when (component.typeId) {
    "clock_generator" -> {
      val vHigh = UnitFormatter.getDouble(def, component.params, "vHigh").finiteOr(5.0)
      if (normPhase < duty) vHigh else 0.0
    }
    "pulse_generator" -> {
      val vLow = UnitFormatter.getDouble(def, component.params, "vLow").finiteOr(0.0)
      val vHigh = UnitFormatter.getDouble(def, component.params, "vHigh").finiteOr(5.0)
      if (normPhase < duty) vHigh else vLow
    }
    else -> {
      val waveform = generatorWaveformName(component, def)
      val amp = UnitFormatter.getDouble(def, component.params, "amplitude").finiteOr(5.0)
      val offset = if (def.params.any { it.key == "offset" }) UnitFormatter.getDouble(def, component.params, "offset").finiteOr(0.0) else 0.0
      if (waveform == "DC") offset + amp
      else {
        val ac =
          when (waveform) {
            "Square" -> if (normPhase < duty) amp else -amp
            "Triangle" -> if (normPhase < 0.5) (-amp + 4.0 * amp * normPhase) else (amp - 4.0 * amp * (normPhase - 0.5))
            "Sawtooth" -> -amp + 2.0 * amp * normPhase
            "Pulse" -> if (normPhase < duty) amp else 0.0
            else -> amp * sin(2.0 * PI * normPhase)
          }
        offset + ac
      }
    }
  }
}

internal fun generatorPreviewVerticalSpan(
  component: PlacedComponent,
  def: ComponentDefinition,
): Double {
  val (vMin, vMax) =
    when (component.typeId) {
      "clock_generator" -> {
        val vHigh = UnitFormatter.getDouble(def, component.params, "vHigh").finiteOr(5.0)
        minOf(0.0, vHigh) to maxOf(0.0, vHigh)
      }
      "pulse_generator" -> {
        val vLow = UnitFormatter.getDouble(def, component.params, "vLow").finiteOr(0.0)
        val vHigh = UnitFormatter.getDouble(def, component.params, "vHigh").finiteOr(5.0)
        minOf(vLow, vHigh) to maxOf(vLow, vHigh)
      }
      else -> {
        val waveform = generatorWaveformName(component, def)
        val amp = UnitFormatter.getDouble(def, component.params, "amplitude").finiteOr(5.0)
        val offset = if (def.params.any { it.key == "offset" }) UnitFormatter.getDouble(def, component.params, "offset").finiteOr(0.0) else 0.0
        when (waveform) {
          "DC" -> minOf(0.0, offset + amp) to maxOf(0.0, offset + amp)
          "Pulse" -> minOf(offset, offset + amp) to maxOf(offset, offset + amp)
          else -> (offset - abs(amp)) to (offset + abs(amp))
        }
      }
    }
  return maxOf(abs(vMax), abs(vMin), 1.0) * 1.2
}

@Composable
fun FunctionGeneratorSheet(
  components: List<PlacedComponent>,
  onUpdateParams: (String, Map<String, String>) -> Unit,
  onAddFunctionGenerator: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val generators =
    remember(components) {
      components.filter { it.typeId in setOf("function_generator", "ac_voltage_source", "pulse_generator", "clock_generator") }
    }
  var selectedId by rememberSaveable { mutableStateOf<String?>(generators.firstOrNull()?.id) }
  LaunchedEffect(generators.map { it.id }) {
    if (selectedId == null || generators.none { it.id == selectedId }) {
      selectedId = generators.firstOrNull()?.id
    }
  }
  val activeComp = generators.firstOrNull { it.id == selectedId } ?: generators.firstOrNull()
  val def = activeComp?.let { ComponentCatalog.find(it.typeId) }
  val previewPath = remember { Path() }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(strings["fgen_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)

      if (activeComp == null || def == null) {
        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings["fgen_empty_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(
              strings["fgen_empty_sub"],
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
            Button(onClick = { onAddFunctionGenerator(); onDismiss() }, shape = RoundedCornerShape(9.dp)) {
              Text(strings["fgen_insert_btn"])
            }
          }
        }
      } else {
        if (generators.size > 1) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            generators.forEach { g ->
              VoltLabFilterChip(selected = g.id == activeComp.id, label = g.label, onClick = { selectedId = g.id })
            }
          }
        }

        val waveform = generatorWaveformName(activeComp, def)
        val amp = if (def.params.any { it.key == "amplitude" }) UnitFormatter.getDouble(def, activeComp.params, "amplitude").finiteOr(5.0) else 0.0
        val freq = UnitFormatter.getDouble(def, activeComp.params, "frequency").finiteOr(1000.0)
        val offset = if (def.params.any { it.key == "offset" }) UnitFormatter.getDouble(def, activeComp.params, "offset").finiteOr(0.0) else 0.0
        val duty = if (def.params.any { it.key == "dutyCycle" }) UnitFormatter.getDouble(def, activeComp.params, "dutyCycle").finiteOr(50.0) else 50.0
        val phaseDeg = if (def.params.any { it.key == "phase" }) UnitFormatter.getDouble(def, activeComp.params, "phase").finiteOr(0.0) else 0.0
        val vHighParam = def.params.firstOrNull { it.key == "vHigh" }
        val vLowParam = def.params.firstOrNull { it.key == "vLow" }

        val freqParam = def.params.firstOrNull { it.key == "frequency" }
        val ampParam = def.params.firstOrNull { it.key == "amplitude" }
        var freqInput by rememberSaveable(activeComp.id, activeComp.params["frequency"]) {
          mutableStateOf(activeComp.params["frequency"] ?: UnitFormatter.formatNumber(freq, 4))
        }
        var ampInput by rememberSaveable(activeComp.id, activeComp.params["amplitude"]) {
          mutableStateOf(activeComp.params["amplitude"] ?: UnitFormatter.formatNumber(amp, 4))
        }

        // Live Waveform Preview Screen
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(150.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(InstrumentScreenBg)
              .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
        ) {
          Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            for (i in 1..7) drawLine(InstrumentGraticule, Offset(w * i / 8f, 0f), Offset(w * i / 8f, h), 0.8f)
            drawLine(InstrumentGraticuleMajor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1.4f)

            val maxSpan = generatorPreviewVerticalSpan(activeComp, def).finiteOr(1.0).coerceAtLeast(1e-6)
            previewPath.reset()
            val samples = 160
            val phaseRad = Math.toRadians(phaseDeg)
            for (i in 0..samples) {
              val x = (i.toFloat() / samples) * w
              val cycles = 2.5
              val ph = ((i.toDouble() / samples) * cycles + phaseRad / (2.0 * PI)) % 1.0
              val normPh = if (ph < 0) ph + 1.0 else ph
              val v = evaluateGeneratorPreviewSample(activeComp, def, normPh).finiteOr(0.0)
              val y = (h * 0.5f - (v / maxSpan).toFloat() * (h * 0.42f)).coerceIn(4f, h - 4f)
              if (i == 0) previewPath.moveTo(x, y) else previewPath.lineTo(x, y)
            }
            drawPath(previewPath, Channel1Color, style = Stroke(2.8f, cap = StrokeCap.Round))
          }
          Text(
            text = "${activeComp.label} • ${strings.choiceLabel(waveform)} • ${UnitFormatter.formatSI(freq, "Hz", 2)}",
            style = TabularMonoMedium,
            color = Channel1Color,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).testTag("fgen_preview_label"),
          )
        }

        if (activeComp.typeId == "function_generator") {
          Text(strings["fgen_waveform_shape"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("Sine", "Square", "Triangle", "Sawtooth", "Pulse", "DC").forEach { shape ->
              VoltLabFilterChip(
                selected = waveform == shape,
                label = strings.choiceLabel(shape),
                onClick = { onUpdateParams(activeComp.id, activeComp.params + ("waveform" to shape)) },
              )
            }
          }
        }

        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val fMin = (freqParam?.min ?: 0.1).coerceAtLeast(0.01)
            val fMax = (freqParam?.max ?: 1_000_000.0).coerceAtLeast(fMin * 10.0)
            val fLogMin = log10(fMin).toFloat()
            val fLogMax = log10(fMax).toFloat()
            Text(strings.format("fgen_freq", UnitFormatter.formatSI(freq, "Hz", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
            Slider(
              value = log10(freq.coerceIn(fMin, fMax)).toFloat().coerceIn(fLogMin, fLogMax),
              onValueChange = { exp ->
                val newFreq = 10.0.pow(exp.toDouble()).coerceIn(fMin, fMax)
                val formatted = String.format(Locale.US, if (newFreq < 10.0) "%.3f" else "%.2f", newFreq)
                freqInput = formatted
                onUpdateParams(activeComp.id, activeComp.params + ("frequency" to formatted))
              },
              valueRange = fLogMin..fLogMax,
            )
            val parsedFreq = UnitFormatter.parseSI(freqInput)
            val freqErr = freqInput.isNotBlank() && (parsedFreq == null || !parsedFreq.isFinite() || parsedFreq < fMin || parsedFreq > fMax)
            OutlinedTextField(
              value = freqInput,
              onValueChange = { txt ->
                freqInput = txt
                val p = UnitFormatter.parseSI(txt)
                if (p != null && p.isFinite() && p in fMin..fMax) {
                  onUpdateParams(activeComp.id, activeComp.params + ("frequency" to p.toString()))
                }
              },
              label = { Text(freqParam?.let { "${catalog.paramLabel(def.typeId, it)} (Hz)" } ?: "Hz") },
              isError = freqErr,
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )

            if (ampParam != null) {
              val aMin = (ampParam.min ?: 0.01).toFloat().coerceAtLeast(0.001f)
              val aMax = (ampParam.max ?: 100.0).toFloat().coerceAtLeast(aMin + 1f)
              Text(strings.format("fgen_amp", UnitFormatter.formatSI(amp, "V", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = amp.toFloat().coerceIn(aMin, aMax),
                onValueChange = {
                  val formatted = String.format(Locale.US, if (it < 1f) "%.3f" else "%.2f", it)
                  ampInput = formatted
                  onUpdateParams(activeComp.id, activeComp.params + ("amplitude" to formatted))
                },
                valueRange = aMin..aMax,
              )
              val parsedAmp = UnitFormatter.parseSI(ampInput)
              val ampErr = ampInput.isNotBlank() && (parsedAmp == null || !parsedAmp.isFinite() || parsedAmp < aMin || parsedAmp > aMax)
              OutlinedTextField(
                value = ampInput,
                onValueChange = { txt ->
                  ampInput = txt
                  val p = UnitFormatter.parseSI(txt)
                  if (p != null && p.isFinite() && p in aMin.toDouble()..aMax.toDouble()) {
                    onUpdateParams(activeComp.id, activeComp.params + ("amplitude" to p.toString()))
                  }
                },
                label = { Text("${catalog.paramLabel(def.typeId, ampParam)} (V)") },
                isError = ampErr,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (vHighParam != null) {
              val vHigh = UnitFormatter.getDouble(def, activeComp.params, "vHigh").finiteOr(5.0)
              val minH = (vHighParam.min?.toFloat() ?: -24f).coerceAtLeast(-50f)
              val maxH = (vHighParam.max?.toFloat() ?: 24f).coerceAtMost(50f)
              Text(
                text = "${catalog.paramLabel(def.typeId, vHighParam)}: ${UnitFormatter.formatSI(vHigh, "V", 2)}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textPrimary,
              )
              Slider(
                value = vHigh.toFloat().coerceIn(minH, maxH),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("vHigh" to String.format(Locale.US, "%.2f", it))) },
                valueRange = minH..maxH,
                modifier = Modifier.testTag("fgen_vhigh_slider"),
              )
            }

            if (vLowParam != null) {
              val vLow = UnitFormatter.getDouble(def, activeComp.params, "vLow").finiteOr(0.0)
              val minL = (vLowParam.min?.toFloat() ?: -24f).coerceAtLeast(-50f)
              val maxL = (vLowParam.max?.toFloat() ?: 24f).coerceAtMost(50f)
              Text(
                text = "${catalog.paramLabel(def.typeId, vLowParam)}: ${UnitFormatter.formatSI(vLow, "V", 2)}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textPrimary,
              )
              Slider(
                value = vLow.toFloat().coerceIn(minL, maxL),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("vLow" to String.format(Locale.US, "%.2f", it))) },
                valueRange = minL..maxL,
                modifier = Modifier.testTag("fgen_vlow_slider"),
              )
            }

            val offParam = def.params.firstOrNull { it.key == "offset" }
            if (offParam != null) {
              val offMin = (offParam.min?.toFloat() ?: -24f)
              val offMax = (offParam.max?.toFloat() ?: 24f)
              Text(strings.format("fgen_offset", UnitFormatter.formatSI(offset, "V", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = offset.toFloat().coerceIn(offMin, offMax),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("offset" to String.format(Locale.US, "%.2f", it))) },
                valueRange = offMin..offMax,
              )
            }

            if (def.params.any { it.key == "dutyCycle" }) {
              Text(strings.format("fgen_duty", String.format(strings.language.locale, "%.0f", duty)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = duty.toFloat().coerceIn(5f, 95f),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("dutyCycle" to String.format(Locale.US, "%.0f", it))) },
                valueRange = 5f..95f,
              )
            }

            if (def.params.any { it.key == "phase" }) {
              Text(strings.format("fgen_phase", String.format(strings.language.locale, "%.0f", phaseDeg)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = phaseDeg.toFloat().coerceIn(-180f, 180f),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("phase" to String.format(Locale.US, "%.0f", it))) },
                valueRange = -180f..180f,
              )
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}
