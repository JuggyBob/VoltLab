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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalStrings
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
import kotlin.math.sin

@Composable
fun FunctionGeneratorSheet(
  components: List<PlacedComponent>,
  onUpdateParams: (String, Map<String, String>) -> Unit,
  onAddFunctionGenerator: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val generators =
    remember(components) {
      components.filter { it.typeId in setOf("function_generator", "ac_voltage_source", "pulse_generator", "clock_generator") }
    }
  var selectedId by remember(generators) { mutableStateOf(generators.firstOrNull()?.id) }
  val activeComp = generators.firstOrNull { it.id == selectedId } ?: generators.firstOrNull()
  val def = activeComp?.let { ComponentCatalog.find(it.typeId) }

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

        val waveform = if (activeComp.typeId == "function_generator") UnitFormatter.getString(def, activeComp.params, "waveform") else "Sine"
        val amp =
          when (activeComp.typeId) {
            "clock_generator" -> UnitFormatter.getDouble(def, activeComp.params, "vHigh") / 2.0
            "pulse_generator" -> (UnitFormatter.getDouble(def, activeComp.params, "vHigh") - UnitFormatter.getDouble(def, activeComp.params, "vLow")) / 2.0
            else -> UnitFormatter.getDouble(def, activeComp.params, "amplitude")
          }
        val freq = UnitFormatter.getDouble(def, activeComp.params, "frequency")
        val offset =
          if (def.params.any { it.key == "offset" }) UnitFormatter.getDouble(def, activeComp.params, "offset") else 0.0
        val duty =
          if (def.params.any { it.key == "dutyCycle" }) UnitFormatter.getDouble(def, activeComp.params, "dutyCycle") else 50.0
        val phaseDeg =
          if (def.params.any { it.key == "phase" }) UnitFormatter.getDouble(def, activeComp.params, "phase") else 0.0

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

            val maxSpan = kotlin.math.max(absMax(amp, offset), 1.0) * 1.2
            val path = Path()
            val samples = 160
            val phaseRad = Math.toRadians(phaseDeg)
            val d = (duty / 100.0).coerceIn(0.01, 0.99)
            for (i in 0..samples) {
              val x = (i.toFloat() / samples) * w
              val cycles = 2.5
              val ph = ((i.toDouble() / samples) * cycles + phaseRad / (2.0 * PI)) % 1.0
              val normPh = if (ph < 0) ph + 1.0 else ph
              val v =
                if (waveform == "DC") offset + amp
                else {
                  val ac =
                    when (waveform) {
                      "Square" -> if (normPh < d) amp else -amp
                      "Triangle" -> if (normPh < 0.5) (-amp + 4.0 * amp * normPh) else (amp - 4.0 * amp * (normPh - 0.5))
                      "Sawtooth" -> -amp + 2.0 * amp * normPh
                      "Pulse" -> if (normPh < d) amp else 0.0
                      else -> amp * sin(2.0 * PI * normPh)
                    }
                  offset + ac
                }
              val y = (h * 0.5f - (v / maxSpan).toFloat() * (h * 0.42f)).coerceIn(4f, h - 4f)
              if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Channel1Color, style = Stroke(2.8f, cap = StrokeCap.Round))
          }
          Text(
            text = "${activeComp.label} • ${strings.choiceLabel(waveform)} • ${UnitFormatter.formatSI(freq, "Hz", 2)}",
            style = TabularMonoMedium,
            color = Channel1Color,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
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
            Text(strings.format("fgen_freq", UnitFormatter.formatSI(freq, "Hz", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
            Slider(
              value = kotlin.math.log10(freq.coerceIn(0.5, 50000.0)).toFloat(),
              onValueChange = { exp ->
                val newFreq = Math.pow(10.0, exp.toDouble())
                onUpdateParams(activeComp.id, activeComp.params + ("frequency" to String.format(Locale.US, "%.2f", newFreq)))
              },
              valueRange = -0.3f..4.7f,
            )

            if (def.params.any { it.key == "amplitude" }) {
              Text(strings.format("fgen_amp", UnitFormatter.formatSI(amp, "V", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = amp.toFloat().coerceIn(0.1f, 24f),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("amplitude" to String.format(Locale.US, "%.2f", it))) },
                valueRange = 0.1f..24f,
              )
            }

            if (def.params.any { it.key == "offset" }) {
              Text(strings.format("fgen_offset", UnitFormatter.formatSI(offset, "V", 2)), style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
              Slider(
                value = offset.toFloat().coerceIn(-12f, 12f),
                onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("offset" to String.format(Locale.US, "%.2f", it))) },
                valueRange = -12f..12f,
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

private fun absMax(a: Double, b: Double): Double = kotlin.math.abs(a) + kotlin.math.abs(b)
