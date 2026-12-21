package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AudioOutputState
import com.example.audio.VoltLabAudioEngine
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.ComponentDefinition
import com.example.model.EngineeringValueHelper
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentGraticuleMajor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoLarge
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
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
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val haptic = rememberVoltLabHaptic()

  val audioEngine = remember(context) { VoltLabAudioEngine(context) }
  val outputState by audioEngine.outputState.collectAsStateWithLifecycle()
  var audioGain by rememberSaveable { mutableFloatStateOf(AudioOutputState.DEFAULT_SAFE_GAIN) }
  var showAudioNote by rememberSaveable { mutableStateOf(false) }

  // Automatically stop real audio playback on pause/stop/dispose.
  DisposableEffect(lifecycleOwner, audioEngine) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        audioEngine.stopOutput()
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      audioEngine.releaseAll()
    }
  }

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
  val fillPath = remember { Path() }

  VoltLabBottomSheet(onDismissRequest = {
    audioEngine.stopOutput()
    onDismiss()
  }) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 4.dp)
          .animateContentSize(tween(if (tokens.animationsEnabled) 180 else 0)),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Sleek compact instrument header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(
            modifier =
              Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.accentSoftFill)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          }
          Text(strings["fgen_title"], style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
        }
        if (activeComp != null) {
          val badgeBg by animateColorAsState(
            if (outputState.isPlaying) SuccessGreenColor.copy(alpha = 0.16f) else tokens.surfaceMuted,
            animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 180),
            label = "fgen_badge_bg",
          )
          val badgeBorder by animateColorAsState(
            if (outputState.isPlaying) SuccessGreenColor.copy(alpha = 0.5f) else tokens.borderSubtle,
            animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 180),
            label = "fgen_badge_border",
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeBg,
            border = BorderStroke(1.dp, badgeBorder),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              if (outputState.isPlaying) {
                VoltLabPulseDot(color = SuccessGreenColor, active = true, size = 7.dp)
              }
              Text(
                text = if (outputState.isPlaying) strings["audio_out_live_badge"] else activeComp.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (outputState.isPlaying) SuccessGreenColor else tokens.textSecondary,
              )
            }
          }
        }
      }

      if (activeComp == null || def == null) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(tokens.surfaceMuted)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(12.dp))
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(strings["fgen_empty_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
          Text(strings["fgen_empty_sub"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          Button(
            onClick = { onAddFunctionGenerator(); onDismiss() },
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(strings["fgen_insert_btn"])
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
        val offParam = def.params.firstOrNull { it.key == "offset" }
        val dutyParam = def.params.firstOrNull { it.key == "dutyCycle" }
        val phaseParam = def.params.firstOrNull { it.key == "phase" }

        // Keep live audio output in sync when playing
        LaunchedEffect(outputState.isPlaying, waveform, freq, audioGain, duty) {
          if (outputState.isPlaying) {
            if (waveform == "DC") audioEngine.stopOutput()
            else audioEngine.updateOutputParams(waveform, freq, audioGain, duty)
          }
        }

        var freqInput by rememberSaveable(activeComp.id) {
          mutableStateOf(activeComp.params["frequency"] ?: EngineeringValueHelper.formatPlainNumber(freq))
        }
        var ampInput by rememberSaveable(activeComp.id) {
          mutableStateOf(activeComp.params["amplitude"] ?: EngineeringValueHelper.formatPlainNumber(amp))
        }
        LaunchedEffect(activeComp.id, freq) {
          val parsed = UnitFormatter.parseSI(freqInput)
          if (parsed == null || !parsed.isFinite() || abs(parsed - freq) > 1e-6 * maxOf(1.0, abs(freq))) {
            freqInput = activeComp.params["frequency"] ?: EngineeringValueHelper.formatPlainNumber(freq)
          }
        }
        LaunchedEffect(activeComp.id, amp) {
          val parsed = UnitFormatter.parseSI(ampInput)
          if (parsed == null || !parsed.isFinite() || abs(parsed - amp) > 1e-6 * maxOf(1.0, abs(amp))) {
            ampInput = activeComp.params["amplitude"] ?: EngineeringValueHelper.formatPlainNumber(amp)
          }
        }

        // Compact High-Contrast Benchtop Waveform Display
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(86.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(InstrumentScreenBg)
              .border(1.dp, tokens.borderStrong, RoundedCornerShape(10.dp)),
        ) {
          Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            for (i in 1..7) drawLine(InstrumentGraticule, Offset(w * i / 8f, 0f), Offset(w * i / 8f, h), 0.7f)
            drawLine(InstrumentGraticule, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), 0.7f)
            drawLine(InstrumentGraticule, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), 0.7f)
            drawLine(InstrumentGraticuleMajor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1.3f)

            val maxSpan = generatorPreviewVerticalSpan(activeComp, def).finiteOr(1.0).coerceAtLeast(1e-6)
            previewPath.reset()
            fillPath.reset()
            val samples = 180
            val phaseRad = Math.toRadians(phaseDeg)
            for (i in 0..samples) {
              val x = (i.toFloat() / samples) * w
              val cycles = 2.5
              val ph = ((i.toDouble() / samples) * cycles + phaseRad / (2.0 * PI)) % 1.0
              val normPh = if (ph < 0) ph + 1.0 else ph
              val v = evaluateGeneratorPreviewSample(activeComp, def, normPh).finiteOr(0.0)
              val y = (h * 0.5f - (v / maxSpan).toFloat() * (h * 0.40f)).coerceIn(6f, h - 6f)
              if (i == 0) {
                previewPath.moveTo(x, y)
                fillPath.moveTo(x, h * 0.5f)
                fillPath.lineTo(x, y)
              } else {
                previewPath.lineTo(x, y)
                fillPath.lineTo(x, y)
              }
            }
            fillPath.lineTo(w, h * 0.5f)
            fillPath.close()
            drawPath(
              fillPath,
              brush = Brush.verticalGradient(listOf(Channel1Color.copy(alpha = 0.16f), Color.Transparent)),
            )
            drawPath(previewPath, Channel1Color, style = Stroke(2.4f, cap = StrokeCap.Round))
          }
          Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${activeComp.label} • ${strings.choiceLabel(waveform)} • ${UnitFormatter.formatSI(freq, "Hz", 2)}",
              style = TabularMonoMedium,
              color = Channel1Color,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f).testTag("fgen_preview_label"),
            )
            if (ampParam != null && waveform != "DC") {
              Text(
                text = "${UnitFormatter.formatSI(amp * 2.0, "V", 1)}pp",
                style = MaterialTheme.typography.labelSmall,
                color = Channel1Color.copy(alpha = 0.85f),
              )
            }
          }
        }

        // Compact waveform selector row (no extra section label bloat)
        if (activeComp.typeId == "function_generator") {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("Sine", "Square", "Triangle", "Sawtooth", "Pulse", "DC").forEach { shape ->
              VoltLabFilterChip(
                selected = waveform == shape,
                label = strings.choiceLabel(shape),
                onClick = {
                  haptic.tick()
                  onUpdateParams(activeComp.id, activeComp.params + ("waveform" to shape))
                },
              )
            }
          }
        }

        // PRIMARY CONTROLS: Unified compact instrument block (input + slider tightly paired, zero duplicate labels)
        val fMin = (freqParam?.min ?: 0.1).coerceAtLeast(0.01)
        val fMax = (freqParam?.max ?: 1_000_000.0).coerceAtLeast(fMin * 10.0)
        val fLogMin = log10(fMin).toFloat()
        val fLogMax = log10(fMax).toFloat()
        val parsedFreq = UnitFormatter.parseSI(freqInput)
        val freqErr = freqInput.isNotBlank() && (parsedFreq == null || !parsedFreq.isFinite() || parsedFreq < fMin || parsedFreq > fMax)

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            // Frequency input + live SI readout + log slider
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = freqParam?.let { catalog.paramLabel(def.typeId, it) } ?: "Freq",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = UnitFormatter.formatSI(freq, "Hz", 2),
                    style = TabularMonoLarge.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                  )
                }
                Slider(
                  value = log10(freq.coerceIn(fMin, fMax)).toFloat().coerceIn(fLogMin, fLogMax),
                  onValueChange = { exp ->
                    val newFreq = 10.0.pow(exp.toDouble()).coerceIn(fMin, fMax)
                    val formatted = String.format(Locale.US, if (newFreq < 10.0) "%.3f" else "%.2f", newFreq)
                    freqInput = formatted
                    onUpdateParams(activeComp.id, activeComp.params + ("frequency" to formatted))
                  },
                  valueRange = fLogMin..fLogMax,
                  modifier = Modifier.fillMaxWidth().height(34.dp),
                )
              }
              OutlinedTextField(
                value = freqInput,
                onValueChange = { txt ->
                  freqInput = txt
                  val p = UnitFormatter.parseSI(txt)
                  if (p != null && p.isFinite() && p in fMin..fMax) {
                    onUpdateParams(activeComp.id, activeComp.params + ("frequency" to p.toString()))
                  }
                },
                suffix = { Text("Hz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) },
                isError = freqErr,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(8.dp),
                textStyle = TabularMonoLarge.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                modifier = Modifier.width(116.dp).testTag("fgen_freq_input"),
              )
            }

            // Amplitude input + live SI readout + linear slider
            if (ampParam != null) {
              val aMin = (ampParam.min?.toDouble() ?: 0.01).coerceAtLeast(0.001)
              val aMax = (ampParam.max?.toDouble() ?: 100.0).coerceAtLeast(aMin + 1.0)
              val parsedAmp = UnitFormatter.parseSI(ampInput)
              val ampErr = ampInput.isNotBlank() && (parsedAmp == null || !parsedAmp.isFinite() || parsedAmp < aMin || parsedAmp > aMax)
              HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = catalog.paramLabel(def.typeId, ampParam),
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = UnitFormatter.formatSI(amp, "V", 2),
                      style = TabularMonoLarge.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize, fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                    )
                  }
                  Slider(
                    value = amp.toFloat().coerceIn(aMin.toFloat(), aMax.toFloat()),
                    onValueChange = {
                      val formatted = String.format(Locale.US, if (it < 1f) "%.3f" else "%.2f", it)
                      ampInput = formatted
                      onUpdateParams(activeComp.id, activeComp.params + ("amplitude" to formatted))
                    },
                    valueRange = aMin.toFloat()..aMax.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(34.dp),
                  )
                }
                OutlinedTextField(
                  value = ampInput,
                  onValueChange = { txt ->
                    ampInput = txt
                    val p = UnitFormatter.parseSI(txt)
                    if (p != null && p.isFinite() && p in aMin..aMax) {
                      onUpdateParams(activeComp.id, activeComp.params + ("amplitude" to p.toString()))
                    }
                  },
                  suffix = { Text("V", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) },
                  isError = ampErr,
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  shape = RoundedCornerShape(8.dp),
                  textStyle = TabularMonoLarge.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                  modifier = Modifier.width(116.dp).testTag("fgen_amp_input"),
                )
              }
            }
          }
        }

        // Secondary parameters grouped in one tight panel
        if (vHighParam != null || vLowParam != null || offParam != null || dutyParam != null || phaseParam != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              if (vHighParam != null || vLowParam != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  if (vHighParam != null) {
                    val vHigh = UnitFormatter.getDouble(def, activeComp.params, "vHigh").finiteOr(5.0)
                    val minH = (vHighParam.min?.toFloat() ?: -24f).coerceAtLeast(-50f)
                    val maxH = (vHighParam.max?.toFloat() ?: 24f).coerceAtMost(50f)
                    CompactParamSlider(
                      label = catalog.paramLabel(def.typeId, vHighParam),
                      valueText = UnitFormatter.formatSI(vHigh, "V", 1),
                      value = vHigh.toFloat().coerceIn(minH, maxH),
                      valueRange = minH..maxH,
                      onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("vHigh" to String.format(Locale.US, "%.2f", it))) },
                      sliderTestTag = "fgen_vhigh_slider",
                      modifier = Modifier.weight(1f),
                    )
                  }
                  if (vLowParam != null) {
                    val vLow = UnitFormatter.getDouble(def, activeComp.params, "vLow").finiteOr(0.0)
                    val minL = (vLowParam.min?.toFloat() ?: -24f).coerceAtLeast(-50f)
                    val maxL = (vLowParam.max?.toFloat() ?: 24f).coerceAtMost(50f)
                    CompactParamSlider(
                      label = catalog.paramLabel(def.typeId, vLowParam),
                      valueText = UnitFormatter.formatSI(vLow, "V", 1),
                      value = vLow.toFloat().coerceIn(minL, maxL),
                      valueRange = minL..maxL,
                      onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("vLow" to String.format(Locale.US, "%.2f", it))) },
                      sliderTestTag = "fgen_vlow_slider",
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }

              if (offParam != null || dutyParam != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  if (offParam != null) {
                    val offMin = offParam.min?.toFloat() ?: -24f
                    val offMax = offParam.max?.toFloat() ?: 24f
                    CompactParamSlider(
                      label = catalog.paramLabel(def.typeId, offParam),
                      valueText = UnitFormatter.formatSI(offset, "V", 1),
                      value = offset.toFloat().coerceIn(offMin, offMax),
                      valueRange = offMin..offMax,
                      onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("offset" to String.format(Locale.US, "%.2f", it))) },
                      modifier = Modifier.weight(1f),
                    )
                  }
                  if (dutyParam != null) {
                    CompactParamSlider(
                      label = catalog.paramLabel(def.typeId, dutyParam),
                      valueText = "${String.format(strings.language.locale, "%.0f", duty)}%",
                      value = duty.toFloat().coerceIn(5f, 95f),
                      valueRange = 5f..95f,
                      onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("dutyCycle" to String.format(Locale.US, "%.0f", it))) },
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }

              if (phaseParam != null) {
                CompactParamSlider(
                  label = catalog.paramLabel(def.typeId, phaseParam),
                  valueText = "${String.format(strings.language.locale, "%.0f", phaseDeg)}°",
                  value = phaseDeg.toFloat().coerceIn(-180f, 180f),
                  valueRange = -180f..180f,
                  onValueChange = { onUpdateParams(activeComp.id, activeComp.params + ("phase" to String.format(Locale.US, "%.0f", it))) },
                )
              }
            }
          }
        }

        // Real Android Audio Output Section (safe defaults, explicit Start/Stop, honest disclaimer)
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (outputState.isPlaying) SuccessGreenColor.copy(alpha = 0.08f) else tokens.surfaceMuted,
          border = BorderStroke(1.dp, if (outputState.isPlaying) SuccessGreenColor.copy(alpha = 0.45f) else tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth().testTag("fgen_audio_panel"),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = if (outputState.isPlaying) SuccessGreenColor else tokens.textSecondary,
                modifier = Modifier.size(18.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(strings["audio_out_title"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Text(
                  strings["audio_out_subtitle"],
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = {
                  haptic.tick()
                  showAudioNote = !showAudioNote
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Info, contentDescription = strings["audio_out_limits_cd"], modifier = Modifier.size(16.dp))
              }
              Button(
                onClick = {
                  haptic.tap()
                  if (outputState.isPlaying) {
                    audioEngine.stopOutput()
                  } else {
                    audioEngine.startOutput(waveform = waveform, frequencyHz = freq, gain = audioGain, dutyCyclePct = duty)
                  }
                },
                enabled = waveform != "DC" || outputState.isPlaying,
                colors =
                  if (outputState.isPlaying) ButtonDefaults.buttonColors(containerColor = ErrorRedColor)
                  else ButtonDefaults.buttonColors(),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("fgen_audio_toggle_btn"),
              ) {
                Icon(
                  if (outputState.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (outputState.isPlaying) strings["audio_stop"] else strings["audio_play"])
              }
            }

            CompactParamSlider(
              label = strings["audio_out_level"],
              valueText = "${(audioGain * 100f).roundToInt()}%",
              value = audioGain,
              valueRange = 0.02f..AudioOutputState.MAX_SAFE_GAIN,
              onValueChange = {
                audioGain = it
                if (outputState.isPlaying) audioEngine.updateOutputParams(waveform, freq, it, duty)
              },
              sliderTestTag = "fgen_audio_gain_slider",
            )

            AnimatedVisibility(
              visible = outputState.errorMessage != null,
              enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 160),
              exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 120),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(14.dp))
                Text(outputState.errorMessage.orEmpty(), style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
              }
            }

            AnimatedVisibility(
              visible = waveform != "Sine" && waveform != "DC",
              enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 160),
              exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 120),
            ) {
              Text(
                text = strings["audio_out_square_note"],
                style = MaterialTheme.typography.labelSmall,
                color = WarningAmberColor.copy(alpha = 0.9f),
              )
            }

            AnimatedVisibility(
              visible = showAudioNote,
              enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 170),
              exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 130),
            ) {
              Text(
                text = strings["audio_out_disclaimer"],
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.surfaceCard)
                    .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
                    .padding(8.dp),
              )
            }
          }
        }
      }

      Spacer(Modifier.height(6.dp))
    }
  }
}

@Composable
private fun CompactParamSlider(
  label: String,
  valueText: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  sliderTestTag: String? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(0.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = valueText,
        style = TabularMonoLarge.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
      )
    }
    Slider(
      value = value.coerceIn(valueRange.start, valueRange.endInclusive),
      onValueChange = onValueChange,
      valueRange = valueRange,
      modifier =
        Modifier
          .fillMaxWidth()
          .height(34.dp)
          .then(if (sliderTestTag != null) Modifier.testTag(sliderTestTag) else Modifier),
    )
  }
}
