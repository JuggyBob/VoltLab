package com.example.ui.components.physics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.UnitFormatter
import com.example.physics.PhysicsDemoEngine
import com.example.physics.PhysicsDemoMode
import com.example.physics.PhysicsDemoResult
import com.example.physics.PhysicsDemoSpec
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.Channel3Color
import com.example.ui.theme.Channel4Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun demoTraceColor(key: String, primary: Color): Color =
  when (key) {
    "ch1" -> Channel1Color
    "ch2" -> Channel2Color
    "ch3" -> Channel3Color
    "ch4" -> Channel4Color
    else -> primary
  }

private fun isAnimatedDemo(demoId: String): Boolean =
  demoId in setOf("model_conductor_drift", "model_faraday_flux", "model_phasor_diagram", "model_transmission_line")

@Composable
fun PhysicsDemoCard(
  spec: PhysicsDemoSpec,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val defaults = remember(spec) { PhysicsDemoEngine.defaultParams(spec) }
  var paramValues by remember(spec) { mutableStateOf(defaults) }
  var isPlaying by remember(spec.demoId) { mutableStateOf(isAnimatedDemo(spec.demoId) && tokens.animationsEnabled) }
  var phaseRad by remember(spec.demoId) { mutableDoubleStateOf(0.4) }

  LaunchedEffect(tokens.animationsEnabled) {
    if (!tokens.animationsEnabled && isPlaying) isPlaying = false
  }

  LaunchedEffect(isPlaying, tokens.animationsEnabled, spec.demoId) {
    if (!isPlaying || !tokens.animationsEnabled || !isAnimatedDemo(spec.demoId)) return@LaunchedEffect
    var lastNs = withFrameNanos { it }
    while (true) {
      val nowNs = withFrameNanos { it }
      val dtSec = ((nowNs - lastNs) / 1e9).coerceIn(0.0, 0.05)
      lastNs = nowNs
      phaseRad = (phaseRad + dtSec * 2.1) % (2.0 * PI)
    }
  }

  val result = remember(spec, paramValues, phaseRad) {
    PhysicsDemoEngine.evaluate(spec, paramValues, phaseRad)
  }

  val isSim = spec.mode == PhysicsDemoMode.LIVE_SIMULATOR
  val badgeColor = if (isSim) SuccessGreenColor else InfoCyanColor

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = tokens.surfaceCard,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    modifier = modifier.fillMaxWidth().testTag("physics_demo_card"),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // Header + Mode Badge + Controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (isSim) Icons.Rounded.Bolt else Icons.Rounded.Science,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = if (isSim) strings["physics_mode_simulator"] else strings["physics_mode_conceptual"],
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
          Text(
            text = spec.title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isAnimatedDemo(spec.demoId)) {
            OutlinedButton(
              onClick = { isPlaying = !isPlaying },
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("physics_demo_play_btn"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) strings["physics_demo_pause"] else strings["physics_demo_play"],
                modifier = Modifier.size(16.dp),
              )
            }
          }
          OutlinedButton(
            onClick = {
              paramValues = defaults
              phaseRad = 0.4
            },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("physics_demo_reset_btn"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = strings["physics_demo_reset"], modifier = Modifier.size(16.dp))
          }
        }
      }

      if (spec.caption.isNotBlank()) {
        Text(
          text = spec.caption,
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      // Dedicated Physics / Oscilloscope Canvas
      val primaryColor = MaterialTheme.colorScheme.primary
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(InstrumentScreenBg)
            .border(1.dp, tokens.borderStrong, RoundedCornerShape(10.dp)),
      ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
          drawDemoCanvas(result = result, primary = primaryColor)
        }
        if (result.xLabel.isNotBlank() || result.yLabel.isNotBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(result.yLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA5B5))
            Text(result.xLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA5B5))
          }
        }
        if (result.traces.isNotEmpty()) {
          Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            result.traces.forEach { tr ->
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).background(demoTraceColor(tr.colorKey, primaryColor), RoundedCornerShape(2.dp)))
                Text(tr.label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD6D6DD))
              }
            }
          }
        }
        val isBarMode = result.demoId in setOf("sim_series_resistors", "sim_parallel_resistors", "sim_voltage_divider_load", "sim_zener_regulator")
        if (isBarMode) {
          val barItems = result.readouts.filter { ro -> ro.value.any { it.isDigit() } }
          if (barItems.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              barItems.forEach { ro ->
                Text(
                  text = ro.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = demoTraceColor(ro.accent, primaryColor),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Live Readout Tiles
      if (result.readouts.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          result.readouts.forEach { ro ->
            val accent = demoTraceColor(ro.accent, MaterialTheme.colorScheme.primary)
            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(8.dp))
                  .background(tokens.surfaceMuted)
                  .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
                  .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
              Text(ro.label, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(
                text = ro.value,
                style = TabularMonoMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Bounded Read-Only Parameter Controls
      if (spec.params.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          spec.params.forEach { param ->
            val cur = (paramValues[param.key] ?: param.defaultValue).coerceIn(param.min, param.max)
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(param.label, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                Text(
                  text = "${UnitFormatter.formatNumber(cur, if (param.max - param.min >= 20) 1 else 2)}${if (param.unit.isNotBlank()) " ${param.unit}" else ""}",
                  style = TabularMonoMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Slider(
                value = cur.toFloat(),
                onValueChange = { next ->
                  val rounded = if (param.step > 0.0) kotlin.math.round(next / param.step) * param.step else next.toDouble()
                  paramValues = paramValues + (param.key to rounded.coerceIn(param.min, param.max))
                },
                valueRange = param.min.toFloat()..param.max.toFloat(),
                colors = SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("physics_param_${param.key}"),
              )
            }
          }
        }
      }

      // Read-only assumption note
      if (spec.assumptionNote.isNotBlank()) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(tokens.surfaceMuted.copy(alpha = 0.6f))
              .padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = spec.assumptionNote,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
        }
      }
    }
  }
}

private fun DrawScope.drawDemoCanvas(result: PhysicsDemoResult, primary: Color) {
  // Subtle graticule background
  val cols = 6
  val rows = 4
  for (i in 1 until cols) {
    val x = size.width * i / cols
    drawLine(InstrumentGraticule, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
  }
  for (j in 1 until rows) {
    val y = size.height * j / rows
    drawLine(InstrumentGraticule, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
  }

  when (result.demoId) {
    "model_coulomb_field" -> drawCoulombDiagram(result)
    "model_conductor_drift" -> drawConductorDrift(result)
    "model_capacitor_field" -> drawCapacitorDiagram(result)
    "model_magnetic_field" -> drawMagneticSolenoid(result)
    "model_phasor_diagram" -> drawPhasorDiagram(result)
    "model_energy_bands" -> drawEnergyBandsDiagram(result)
    "model_pn_junction" -> drawPnJunctionDiagram(result)
    "sim_series_resistors", "sim_parallel_resistors", "sim_voltage_divider_load", "sim_zener_regulator" -> drawBarComparison(result, primary)
    else -> drawTracePlot(result, primary)
  }
}

private fun DrawScope.drawTracePlot(result: PhysicsDemoResult, primary: Color) {
  val traces = result.traces
  if (traces.isEmpty()) return
  val padTop = 22f
  val padBottom = 22f
  val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)
  val xVals = traces.flatMap { t -> t.points.map { it.first } }
  val xMin = xVals.minOrNull() ?: 0.0
  val xMax = (xVals.maxOrNull() ?: 1.0).let { if (it <= xMin) xMin + 1.0 else it }
  val yMin = result.yMin
  val yMax = if (result.yMax <= yMin) yMin + 1.0 else result.yMax

  // Zero axis line
  if (yMin < 0.0 && yMax > 0.0) {
    val y0 = padTop + ((yMax - 0.0) / (yMax - yMin) * plotH).toFloat()
    drawLine(Color(0xFF42424A), Offset(0f, y0), Offset(size.width, y0), strokeWidth = 1.5f)
  }

  traces.forEach { trace ->
    if (trace.points.size < 2) return@forEach
    val path = Path()
    trace.points.forEachIndexed { idx, (x, y) ->
      val px = (((x - xMin) / (xMax - xMin)) * size.width).toFloat()
      val py = padTop + (((yMax - y.coerceIn(yMin, yMax)) / (yMax - yMin)) * plotH).toFloat()
      if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    drawPath(
      path = path,
      color = demoTraceColor(trace.colorKey, primary),
      style = Stroke(width = 3.5f, cap = StrokeCap.Round),
    )
  }

  // Highlight operating point marker using explicit demo-specific coordinate pairs
  val opPoint: Pair<Double?, Double?> =
    when (result.demoId) {
      "sim_ohms_law" -> result.scalarState["v"] to result.scalarState["i_ma"]
      "sim_max_power_transfer" -> result.scalarState["ratio"] to result.scalarState["p_pct"]
      "sim_ac_rc_filter" -> result.scalarState["log_f"] to result.scalarState["gain_db"]
      "sim_ac_rlc_resonance" -> result.scalarState["f"] to result.scalarState["i_pct"]
      "sim_bjt_common_emitter" -> result.scalarState["q_vce"] to result.scalarState["q_ic_ma"]
      "sim_opamp_inverting" -> result.scalarState["vin"] to result.scalarState["vout"]
      "model_mosfet_channel" -> result.scalarState["vds"] to result.scalarState["id"]
      else -> null to null
    }
  val qx = opPoint.first
  val qy = opPoint.second
  if (qx != null && qy != null && qx in xMin..xMax) {
    val px = (((qx - xMin) / (xMax - xMin)) * size.width).toFloat()
    val py = padTop + (((yMax - qy.coerceIn(yMin, yMax)) / (yMax - yMin)) * plotH).toFloat()
    drawCircle(Color.White.copy(alpha = 0.25f), radius = 12f, center = Offset(px, py))
    drawCircle(WarningAmberColor, radius = 6f, center = Offset(px, py))
  }
}

private fun DrawScope.drawBarComparison(result: PhysicsDemoResult, primary: Color) {
  val items = result.readouts.filter { ro -> ro.value.any { it.isDigit() } }
  if (items.isEmpty()) return
  val barW = (size.width / (items.size * 2f)).coerceAtMost(72f)
  val gap = (size.width - barW * items.size) / (items.size + 1)
  val values = items.map { ro ->
    val num = Regex("""[0-9]+(\.[0-9]+)?""").find(ro.value)?.value?.toFloatOrNull() ?: 0f
    num
  }
  val maxV = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
  items.forEachIndexed { idx, ro ->
    val frac = (values[idx] / maxV).coerceIn(0.08f, 1f)
    val h = (size.height - 46f) * frac
    val x = gap + idx * (barW + gap)
    val y = size.height - 24f - h
    val c = demoTraceColor(ro.accent, primary)
    drawRoundRect(c.copy(alpha = 0.22f), topLeft = Offset(x, 22f), size = Size(barW, size.height - 46f), cornerRadius = CornerRadius(8f))
    drawRoundRect(c, topLeft = Offset(x, y), size = Size(barW, h), cornerRadius = CornerRadius(8f))
  }
}

private fun DrawScope.drawCoulombDiagram(result: PhysicsDemoResult) {
  val q1 = result.scalarState["q1"] ?: 4.0
  val q2 = result.scalarState["q2"] ?: -4.0
  val dNorm = ((result.scalarState["d_cm"] ?: 10.0) / 25.0).toFloat().coerceIn(0.25f, 0.78f)
  val cx = size.width / 2f
  val cy = size.height / 2f
  val offset = size.width * 0.42f * dNorm
  val p1 = Offset(cx - offset, cy)
  val p2 = Offset(cx + offset, cy)
  // Field arcs connecting opposite charges or diverging for same-sign charges
  val attract = q1 * q2 < 0
  val arcColor = if (attract) Channel1Color else Channel4Color
  for (k in -3..3) {
    val curveH = k * 28f
    val path = Path().apply {
      if (attract) {
        moveTo(p1.x, p1.y)
        quadraticTo(cx, cy + curveH * 1.4f, p2.x, p2.y)
      } else {
        moveTo(p1.x, p1.y)
        quadraticTo(cx - offset * 0.3f, cy + curveH * 1.3f, cx - 8f, cy + curveH * 2.2f)
        moveTo(p2.x, p2.y)
        quadraticTo(cx + offset * 0.3f, cy + curveH * 1.3f, cx + 8f, cy + curveH * 2.2f)
      }
    }
    drawPath(path, arcColor.copy(alpha = 0.5f), style = Stroke(width = 2.2f))
  }
  drawCircle(if (q1 >= 0) ErrorRedColor else InfoCyanColor, radius = 18f, center = p1)
  drawCircle(if (q2 >= 0) ErrorRedColor else InfoCyanColor, radius = 18f, center = p2)
  drawCircle(Color.White.copy(alpha = 0.6f), radius = 18f, center = p1, style = Stroke(2f))
  drawCircle(Color.White.copy(alpha = 0.6f), radius = 18f, center = p2, style = Stroke(2f))
}

private fun DrawScope.drawConductorDrift(result: PhysicsDemoResult) {
  val e = (result.scalarState["e"] ?: 1.0).toFloat()
  val temp = (result.scalarState["temp"] ?: 25.0).toFloat()
  val phase = (result.scalarState["phase"] ?: 0.0).toFloat()
  val jitter = (temp / 120f).coerceIn(0.1f, 1.2f) * 8f
  val driftShift = (phase * e * 22f) % 44f
  // Lattice ions
  for (ix in 0..7) {
    for (iy in 0..2) {
      val x = 32f + ix * ((size.width - 64f) / 7f)
      val y = 42f + iy * ((size.height - 84f) / 2f)
      drawCircle(WarningAmberColor.copy(alpha = 0.55f), radius = 9f, center = Offset(x, y))
    }
  }
  // Free electrons drifting opposite to E-field
  for (k in 0..13) {
    val bx = ((k * 73f - driftShift * 2f) % size.width + size.width) % size.width
    val by = 28f + ((k * 47f) % (size.height - 56f)) + sin(k + jitter) * jitter
    drawCircle(Channel1Color, radius = 5.5f, center = Offset(bx, by))
  }
}

private fun DrawScope.drawCapacitorDiagram(result: PhysicsDemoResult) {
  val dMm = (result.scalarState["d_mm"] ?: 1.0).toFloat()
  val er = (result.scalarState["er"] ?: 4.0).toFloat()
  val gap = (34f + dMm * 14f).coerceIn(32f, size.height * 0.55f)
  val topY = (size.height - gap) / 2f
  val botY = topY + gap
  val px0 = size.width * 0.14f
  val pw = size.width * 0.72f
  // Dielectric region
  drawRect(InfoCyanColor.copy(alpha = (0.06f + er * 0.025f).coerceAtMost(0.35f)), Offset(px0, topY + 8f), Size(pw, gap - 16f))
  // Plates
  drawRoundRect(ErrorRedColor, Offset(px0, topY), Size(pw, 10f), CornerRadius(4f))
  drawRoundRect(InfoCyanColor, Offset(px0, botY - 10f), Size(pw, 10f), CornerRadius(4f))
  // Vertical E-field arrows
  for (i in 0..7) {
    val fx = px0 + (pw / 8f) * (i + 0.5f)
    drawLine(Color.White.copy(alpha = 0.5f), Offset(fx, topY + 12f), Offset(fx, botY - 12f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
  }
}

private fun DrawScope.drawMagneticSolenoid(result: PhysicsDemoResult) {
  val i = (result.scalarState["i"] ?: 2.0).toFloat()
  val intensity = (abs(i) / 5f).coerceIn(0.2f, 1f)
  val cy = size.height / 2f
  // Flux lines inside & returning around coil
  for (k in -2..2) {
    val y = cy + k * 14f
    drawLine(Channel1Color.copy(alpha = intensity), Offset(size.width * 0.08f, y), Offset(size.width * 0.92f, y), strokeWidth = 2.5f)
  }
  // Solenoid windings
  val coils = 8
  val x0 = size.width * 0.22f
  val step = (size.width * 0.56f) / coils
  for (k in 0..coils) {
    val x = x0 + k * step
    drawOval(WarningAmberColor, topLeft = Offset(x - 10f, cy - 42f), size = Size(20f, 84f), style = Stroke(4f))
  }
}

private fun DrawScope.drawPhasorDiagram(result: PhysicsDemoResult) {
  val phase = result.scalarState["phase"] ?: 0.0
  val phi = result.scalarState["phi"] ?: 0.0
  val cx = size.width * 0.5f
  val cy = size.height * 0.5f
  val r = (minOf(size.width, size.height) * 0.36f)
  drawCircle(Color(0xFF323238), radius = r, center = Offset(cx, cy), style = Stroke(2f))
  val vx = cx + (r * cos(phase)).toFloat()
  val vy = cy - (r * sin(phase)).toFloat()
  val ix = cx + (r * 0.72f * cos(phase - phi)).toFloat()
  val iy = cy - (r * 0.72f * sin(phase - phi)).toFloat()
  drawLine(Channel1Color, Offset(cx, cy), Offset(vx, vy), strokeWidth = 5f, cap = StrokeCap.Round)
  drawLine(Channel2Color, Offset(cx, cy), Offset(ix, iy), strokeWidth = 4.5f, cap = StrokeCap.Round)
  drawCircle(Channel1Color, radius = 6f, center = Offset(vx, vy))
  drawCircle(Channel2Color, radius = 6f, center = Offset(ix, iy))
}

private fun DrawScope.drawEnergyBandsDiagram(result: PhysicsDemoResult) {
  val eg = (result.scalarState["eg"] ?: 1.12).toFloat().coerceIn(0.4f, 3.5f)
  val doping = (result.scalarState["doping"] ?: 0.0).toFloat()
  val gapPx = (eg / 3.5f * size.height * 0.42f).coerceIn(24f, size.height * 0.48f)
  val midY = size.height / 2f
  val cBot = midY - gapPx / 2f
  val vTop = midY + gapPx / 2f
  drawRect(InfoCyanColor.copy(alpha = 0.25f), Offset(24f, 12f), Size(size.width - 48f, (cBot - 12f).coerceAtLeast(8f)))
  drawRect(ErrorRedColor.copy(alpha = 0.25f), Offset(24f, vTop), Size(size.width - 48f, (size.height - vTop - 12f).coerceAtLeast(8f)))
  drawLine(InfoCyanColor, Offset(24f, cBot), Offset(size.width - 24f, cBot), strokeWidth = 3f)
  drawLine(ErrorRedColor, Offset(24f, vTop), Offset(size.width - 24f, vTop), strokeWidth = 3f)
  val efY = midY - (doping.coerceIn(-1f, 1f) * gapPx * 0.36f)
  drawLine(SuccessGreenColor, Offset(24f, efY), Offset(size.width - 24f, efY), strokeWidth = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
}

private fun DrawScope.drawPnJunctionDiagram(result: PhysicsDemoResult) {
  val wNorm = (result.scalarState["w_norm"] ?: 0.45).toFloat()
  val mid = size.width / 2f
  val depHalf = (size.width * 0.28f * wNorm).coerceIn(10f, size.width * 0.36f)
  // P region
  drawRect(ErrorRedColor.copy(alpha = 0.22f), Offset(16f, 24f), Size((mid - depHalf - 16f).coerceAtLeast(4f), size.height - 48f))
  // N region
  drawRect(InfoCyanColor.copy(alpha = 0.22f), Offset(mid + depHalf, 24f), Size((size.width - mid - depHalf - 16f).coerceAtLeast(4f), size.height - 48f))
  // Depletion zone
  drawRect(WarningAmberColor.copy(alpha = 0.14f), Offset(mid - depHalf, 24f), Size(depHalf * 2f, size.height - 48f))
  drawRect(WarningAmberColor, Offset(mid - depHalf, 24f), Size(depHalf * 2f, size.height - 48f), style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
}
