package com.example.ui.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.ComponentDefinition
import com.example.model.ComponentRuntimeState
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object SchematicSymbolRenderer {
  fun DrawScope.drawSchematicComponent(
    comp: PlacedComponent,
    def: ComponentDefinition,
    cellPx: Float,
    strokeColor: Color,
    accentColor: Color,
    runtime: ComponentRuntimeState?,
    animPhase: Float,
  ) {
    val strokeW = (cellPx * 0.095f).coerceIn(1.8f, 4.5f)
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thinStroke = Stroke(width = strokeW * 0.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    withTransform({
      rotate(comp.rotationDeg.toFloat(), pivot = Offset.Zero)
      if (comp.mirrored) scale(-1f, 1f, pivot = Offset.Zero)
    }) {
      when (comp.typeId) {
        "resistor", "variable_resistor", "ldr" -> {
          // Leads
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-1.1f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(1.1f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          // Zig-zag
          val path = Path().apply {
            moveTo(-1.1f * cellPx, 0f)
            val peaks = 6
            val step = (2.2f * cellPx) / peaks
            for (i in 0 until peaks) {
              val x1 = -1.1f * cellPx + step * (i + 0.25f)
              val x2 = -1.1f * cellPx + step * (i + 0.75f)
              val y = if (i % 2 == 0) -0.45f * cellPx else 0.45f * cellPx
              lineTo(x1, y)
              lineTo(x2, -y)
            }
            lineTo(1.1f * cellPx, 0f)
          }
          drawPath(path, strokeColor, style = stroke)
          if (comp.typeId == "variable_resistor") {
            drawLine(accentColor, Offset(-0.7f * cellPx, 0.8f * cellPx), Offset(0.7f * cellPx, -0.8f * cellPx), strokeW)
          }
          if (comp.typeId == "ldr") {
            drawCircle(Color(0xFFF59E0B), radius = 0.85f * cellPx, center = Offset.Zero, style = thinStroke)
          }
        }
        "thermistor_ntc", "thermistor_ptc" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-1.1f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(1.1f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val path = Path().apply {
            moveTo(-1.1f * cellPx, 0f)
            val peaks = 6
            val step = (2.2f * cellPx) / peaks
            for (i in 0 until peaks) {
              val x1 = -1.1f * cellPx + step * (i + 0.25f)
              val x2 = -1.1f * cellPx + step * (i + 0.75f)
              val y = if (i % 2 == 0) -0.45f * cellPx else 0.45f * cellPx
              lineTo(x1, y)
              lineTo(x2, -y)
            }
            lineTo(1.1f * cellPx, 0f)
          }
          drawPath(path, strokeColor, style = stroke)
          // IEC temperature-dependent hockey-stick stroke + NTC (−) / PTC (+) indicator tick
          val footColor = if (comp.typeId == "thermistor_ntc") Color(0xFF38BDF8) else Color(0xFFF97316)
          drawLine(footColor, Offset(-0.95f * cellPx, 0.78f * cellPx), Offset(-0.55f * cellPx, 0.78f * cellPx), strokeW * 0.9f)
          drawLine(footColor, Offset(-0.55f * cellPx, 0.78f * cellPx), Offset(0.65f * cellPx, -0.78f * cellPx), strokeW * 0.9f)
          if (comp.typeId == "thermistor_ptc") {
            // Small '+' temperature coefficient cue at upper right
            drawLine(footColor, Offset(0.55f * cellPx, -0.58f * cellPx), Offset(0.95f * cellPx, -0.58f * cellPx), strokeW * 0.8f)
            drawLine(footColor, Offset(0.75f * cellPx, -0.78f * cellPx), Offset(0.75f * cellPx, -0.38f * cellPx), strokeW * 0.8f)
          } else {
            // Small '−' negative temperature coefficient cue at upper right
            drawLine(footColor, Offset(0.55f * cellPx, -0.58f * cellPx), Offset(0.95f * cellPx, -0.58f * cellPx), strokeW * 0.8f)
          }
        }
        "ferrite_bead" -> {
          // Conductor straight through a hollow magnetic ferrite sleeve rectangle
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawRoundRect(
            color = accentColor.copy(alpha = 0.20f),
            topLeft = Offset(-0.75f * cellPx, -0.46f * cellPx),
            size = Size(1.5f * cellPx, 0.92f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.14f),
          )
          drawRoundRect(
            color = strokeColor,
            topLeft = Offset(-0.75f * cellPx, -0.46f * cellPx),
            size = Size(1.5f * cellPx, 0.92f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.14f),
            style = stroke,
          )
        }
        "potentiometer", "trimmer" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-1.1f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(1.1f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val path = Path().apply {
            moveTo(-1.1f * cellPx, 0f)
            lineTo(-0.8f * cellPx, -0.45f * cellPx)
            lineTo(-0.3f * cellPx, 0.45f * cellPx)
            lineTo(0.2f * cellPx, -0.45f * cellPx)
            lineTo(0.7f * cellPx, 0.45f * cellPx)
            lineTo(1.1f * cellPx, 0f)
          }
          drawPath(path, strokeColor, style = stroke)
          // Wiper arrow from top (0, -2)
          val wiperFrac = UnitFormatter.getDouble(def, comp.params, "wiperPos").toFloat().coerceIn(0.05f, 0.95f)
          val wx = (-1f + 2f * wiperFrac) * cellPx
          drawLine(accentColor, Offset(0f, -2f * cellPx), Offset(0f, -1.2f * cellPx), strokeW)
          drawLine(accentColor, Offset(0f, -1.2f * cellPx), Offset(wx, -0.45f * cellPx), strokeW)
          drawCircle(accentColor, radius = cellPx * 0.14f, center = Offset(wx, -0.45f * cellPx))
        }
        "capacitor", "capacitor_ceramic", "capacitor_film", "capacitor_variable" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.22f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.22f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.22f * cellPx, -0.75f * cellPx), Offset(-0.22f * cellPx, 0.75f * cellPx), strokeW * 1.25f)
          drawLine(strokeColor, Offset(0.22f * cellPx, -0.75f * cellPx), Offset(0.22f * cellPx, 0.75f * cellPx), strokeW * 1.25f)
          if (comp.typeId == "capacitor_variable") {
            drawLine(accentColor, Offset(-0.6f * cellPx, 0.7f * cellPx), Offset(0.6f * cellPx, -0.7f * cellPx), strokeW)
          }
        }
        "capacitor_electrolytic" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.22f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.22f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.22f * cellPx, -0.75f * cellPx), Offset(-0.22f * cellPx, 0.75f * cellPx), strokeW * 1.25f)
          val arcPath = Path().apply {
            moveTo(0.32f * cellPx, -0.75f * cellPx)
            quadraticTo(0.05f * cellPx, 0f, 0.32f * cellPx, 0.75f * cellPx)
          }
          drawPath(arcPath, strokeColor, style = stroke)
          // '+' mark
          drawLine(Color(0xFFEF4444), Offset(-0.85f * cellPx, -0.5f * cellPx), Offset(-0.45f * cellPx, -0.5f * cellPx), strokeW * 0.8f)
          drawLine(Color(0xFFEF4444), Offset(-0.65f * cellPx, -0.7f * cellPx), Offset(-0.65f * cellPx, -0.3f * cellPx), strokeW * 0.8f)
        }
        "inductor" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-1.2f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(1.2f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val arcW = (2.4f * cellPx) / 4f
          for (i in 0 until 4) {
            val left = -1.2f * cellPx + i * arcW
            drawArc(
              color = strokeColor,
              startAngle = 180f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(left, -0.45f * cellPx),
              size = Size(arcW, 0.9f * cellPx),
              style = stroke,
            )
          }
        }
        "transformer", "coupled_inductor" -> {
          drawRoundRect(
            color = strokeColor.copy(alpha = 0.20f),
            topLeft = Offset(-1.4f * cellPx, -1.5f * cellPx),
            size = Size(2.8f * cellPx, 3f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.2f),
            style = thinStroke,
          )
          // Dual core lines
          drawLine(strokeColor, Offset(-0.12f * cellPx, -1.2f * cellPx), Offset(-0.12f * cellPx, 1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.12f * cellPx, -1.2f * cellPx), Offset(0.12f * cellPx, 1.2f * cellPx), strokeW)
          // Primary & secondary terminal leads
          drawLine(strokeColor, Offset(-2f * cellPx, -1f * cellPx), Offset(-0.6f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, 1f * cellPx), Offset(-0.6f * cellPx, 1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(2f * cellPx, -1f * cellPx), Offset(0.6f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(2f * cellPx, 1f * cellPx), Offset(0.6f * cellPx, 1f * cellPx), strokeW)
          // Coil winding arcs (no shorting vertical lines)
          val coilArcH = (2.0f * cellPx) / 4f
          for (i in 0 until 4) {
            val topY = -1f * cellPx + i * coilArcH
            drawArc(
              color = strokeColor,
              startAngle = -90f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(-0.95f * cellPx, topY),
              size = Size(0.70f * cellPx, coilArcH),
              style = stroke,
            )
            drawArc(
              color = strokeColor,
              startAngle = 90f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(0.25f * cellPx, topY),
              size = Size(0.70f * cellPx, coilArcH),
              style = stroke,
            )
          }
        }
        "transformer_ct" -> {
          drawRoundRect(
            color = strokeColor.copy(alpha = 0.20f),
            topLeft = Offset(-1.4f * cellPx, -2.15f * cellPx),
            size = Size(2.8f * cellPx, 4.3f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.2f),
            style = thinStroke,
          )
          drawLine(strokeColor, Offset(-0.12f * cellPx, -1.8f * cellPx), Offset(-0.12f * cellPx, 1.8f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.12f * cellPx, -1.8f * cellPx), Offset(0.12f * cellPx, 1.8f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, -1f * cellPx), Offset(-0.6f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, 1f * cellPx), Offset(-0.6f * cellPx, 1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(2f * cellPx, -2f * cellPx), Offset(0.6f * cellPx, -2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(2f * cellPx, 0f), Offset(0.6f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(2f * cellPx, 2f * cellPx), Offset(0.6f * cellPx, 2f * cellPx), strokeW)
          drawCircle(accentColor, radius = cellPx * 0.14f, center = Offset(0.6f * cellPx, 0f))
          val priArcH = (2.0f * cellPx) / 4f
          for (i in 0 until 4) {
            val topY = -1f * cellPx + i * priArcH
            drawArc(
              color = strokeColor,
              startAngle = -90f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(-0.95f * cellPx, topY),
              size = Size(0.70f * cellPx, priArcH),
              style = stroke,
            )
          }
          val halfArcH = (2.0f * cellPx) / 3f
          for (i in 0 until 3) {
            drawArc(
              color = strokeColor,
              startAngle = 90f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(0.25f * cellPx, -2f * cellPx + i * halfArcH),
              size = Size(0.70f * cellPx, halfArcH),
              style = stroke,
            )
            drawArc(
              color = strokeColor,
              startAngle = 90f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(0.25f * cellPx, 0f + i * halfArcH),
              size = Size(0.70f * cellPx, halfArcH),
              style = stroke,
            )
          }
        }
        "crystal" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.6f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.6f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.6f * cellPx, -0.68f * cellPx), Offset(-0.6f * cellPx, 0.68f * cellPx), strokeW * 1.15f)
          drawLine(strokeColor, Offset(0.6f * cellPx, -0.68f * cellPx), Offset(0.6f * cellPx, 0.68f * cellPx), strokeW * 1.15f)
          drawRect(
            color = accentColor.copy(alpha = 0.16f),
            topLeft = Offset(-0.32f * cellPx, -0.82f * cellPx),
            size = Size(0.64f * cellPx, 1.64f * cellPx),
          )
          drawRect(
            color = strokeColor,
            topLeft = Offset(-0.32f * cellPx, -0.82f * cellPx),
            size = Size(0.64f * cellPx, 1.64f * cellPx),
            style = stroke,
          )
        }
        "varistor" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.95f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.95f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawRect(
            color = accentColor.copy(alpha = 0.12f),
            topLeft = Offset(-0.95f * cellPx, -0.45f * cellPx),
            size = Size(1.9f * cellPx, 0.9f * cellPx),
          )
          drawRect(
            color = strokeColor,
            topLeft = Offset(-0.95f * cellPx, -0.45f * cellPx),
            size = Size(1.9f * cellPx, 0.9f * cellPx),
            style = stroke,
          )
          drawLine(accentColor, Offset(-0.9f * cellPx, 0.72f * cellPx), Offset(-0.55f * cellPx, 0.72f * cellPx), strokeW)
          drawLine(accentColor, Offset(-0.55f * cellPx, 0.72f * cellPx), Offset(0.65f * cellPx, -0.72f * cellPx), strokeW)
          drawLine(accentColor, Offset(0.65f * cellPx, -0.72f * cellPx), Offset(0.9f * cellPx, -0.72f * cellPx), strokeW)
        }
        "tvs_diode" -> {
          val bi = UnitFormatter.getBool(def, comp.params, "bidirectional")
          if (bi) {
            drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.85f * cellPx, 0f), strokeW)
            drawLine(strokeColor, Offset(0.85f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
            val leftTri = Path().apply {
              moveTo(-0.85f * cellPx, -0.52f * cellPx)
              lineTo(-0.85f * cellPx, 0.52f * cellPx)
              lineTo(0f, 0f)
              close()
            }
            val rightTri = Path().apply {
              moveTo(0.85f * cellPx, -0.52f * cellPx)
              lineTo(0.85f * cellPx, 0.52f * cellPx)
              lineTo(0f, 0f)
              close()
            }
            drawPath(leftTri, strokeColor, style = stroke)
            drawPath(rightTri, strokeColor, style = stroke)
            drawLine(accentColor, Offset(0f, -0.62f * cellPx), Offset(0f, 0.62f * cellPx), strokeW)
            drawLine(accentColor, Offset(0f, -0.62f * cellPx), Offset(-0.24f * cellPx, -0.82f * cellPx), strokeW)
            drawLine(accentColor, Offset(0f, 0.62f * cellPx), Offset(0.24f * cellPx, 0.82f * cellPx), strokeW)
          } else {
            drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.55f * cellPx, 0f), strokeW)
            drawLine(strokeColor, Offset(0.55f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
            val tri = Path().apply {
              moveTo(-0.55f * cellPx, -0.58f * cellPx)
              lineTo(-0.55f * cellPx, 0.58f * cellPx)
              lineTo(0.55f * cellPx, 0f)
              close()
            }
            drawPath(tri, strokeColor, style = stroke)
            drawLine(accentColor, Offset(0.55f * cellPx, -0.65f * cellPx), Offset(0.55f * cellPx, 0.65f * cellPx), strokeW)
            drawLine(accentColor, Offset(0.55f * cellPx, -0.65f * cellPx), Offset(0.25f * cellPx, -0.85f * cellPx), strokeW)
            drawLine(accentColor, Offset(0.55f * cellPx, 0.65f * cellPx), Offset(0.85f * cellPx, 0.85f * cellPx), strokeW)
          }
        }
        "fuse", "circuit_breaker", "polyfuse" -> {
          val blown = runtime?.blown == true || (comp.typeId != "polyfuse" && UnitFormatter.getBool(def, comp.params, "blown"))
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.9f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.9f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawRect(
            color = if (blown) Color(0xFFEF4444) else strokeColor,
            topLeft = Offset(-0.9f * cellPx, -0.45f * cellPx),
            size = Size(1.8f * cellPx, 0.9f * cellPx),
            style = stroke,
          )
          if (!blown) {
            val sPath = Path().apply {
              moveTo(-0.9f * cellPx, 0f)
              cubicTo(-0.3f * cellPx, -0.55f * cellPx, 0.3f * cellPx, 0.55f * cellPx, 0.9f * cellPx, 0f)
            }
            drawPath(sPath, accentColor, style = stroke)
          } else {
            drawLine(Color(0xFFEF4444), Offset(-0.5f * cellPx, -0.25f * cellPx), Offset(-0.1f * cellPx, 0f), strokeW)
            drawLine(Color(0xFFEF4444), Offset(0.1f * cellPx, 0f), Offset(0.5f * cellPx, 0.25f * cellPx), strokeW)
          }
          if (comp.typeId == "polyfuse") {
            val ptcCol = if (blown) Color(0xFFEF4444) else Color(0xFFF59E0B)
            drawLine(ptcCol, Offset(-0.75f * cellPx, 0.68f * cellPx), Offset(-0.4f * cellPx, 0.68f * cellPx), strokeW * 0.85f)
            drawLine(ptcCol, Offset(-0.4f * cellPx, 0.68f * cellPx), Offset(0.55f * cellPx, -0.68f * cellPx), strokeW * 0.85f)
          }
        }
        "diode", "rectifier_diode", "schottky_diode", "zener_diode", "led", "photodiode" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.55f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.55f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val ledColor =
            if (comp.typeId == "led") ledPaintColor(UnitFormatter.getString(def, comp.params, "color"))
            else strokeColor
          val illum = runtime?.illumination?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          if (comp.typeId == "led" && illum > 0.05f) {
            drawCircle(
              color = ledColor.copy(alpha = (0.35f * illum).coerceIn(0.1f, 0.55f)),
              radius = cellPx * (0.9f + 0.45f * illum),
              center = Offset.Zero,
            )
          }
          val tri = Path().apply {
            moveTo(-0.55f * cellPx, -0.6f * cellPx)
            lineTo(-0.55f * cellPx, 0.6f * cellPx)
            lineTo(0.55f * cellPx, 0f)
            close()
          }
          drawPath(tri, if (comp.typeId == "led" && illum > 0.1f) ledColor else strokeColor, style = stroke)
          drawLine(strokeColor, Offset(0.55f * cellPx, -0.65f * cellPx), Offset(0.55f * cellPx, 0.65f * cellPx), strokeW)
          if (comp.typeId == "zener_diode") {
            drawLine(strokeColor, Offset(0.55f * cellPx, -0.65f * cellPx), Offset(0.25f * cellPx, -0.85f * cellPx), strokeW)
            drawLine(strokeColor, Offset(0.55f * cellPx, 0.65f * cellPx), Offset(0.85f * cellPx, 0.85f * cellPx), strokeW)
          } else if (comp.typeId == "schottky_diode") {
            drawLine(strokeColor, Offset(0.55f * cellPx, -0.65f * cellPx), Offset(0.85f * cellPx, -0.65f * cellPx), strokeW)
            drawLine(strokeColor, Offset(0.55f * cellPx, 0.65f * cellPx), Offset(0.25f * cellPx, 0.65f * cellPx), strokeW)
          } else if (comp.typeId == "led") {
            // Emitting light rays (outgoing arrowheads)
            val rayColor = if (illum > 0.08f) ledColor else accentColor
            drawLine(rayColor, Offset(0.1f * cellPx, -0.8f * cellPx), Offset(0.6f * cellPx, -1.25f * cellPx), strokeW * 0.8f)
            drawLine(rayColor, Offset(0.6f * cellPx, -1.25f * cellPx), Offset(0.35f * cellPx, -1.25f * cellPx), strokeW * 0.7f)
            drawLine(rayColor, Offset(0.6f * cellPx, -1.25f * cellPx), Offset(0.6f * cellPx, -1.0f * cellPx), strokeW * 0.7f)
            drawLine(rayColor, Offset(0.5f * cellPx, -0.6f * cellPx), Offset(1.0f * cellPx, -1.05f * cellPx), strokeW * 0.8f)
          } else if (comp.typeId == "photodiode") {
            // Receiving light rays (incoming arrows toward diode junction)
            drawLine(accentColor, Offset(0.6f * cellPx, -1.25f * cellPx), Offset(0.1f * cellPx, -0.8f * cellPx), strokeW * 0.8f)
            drawLine(accentColor, Offset(0.1f * cellPx, -0.8f * cellPx), Offset(0.35f * cellPx, -0.8f * cellPx), strokeW * 0.7f)
            drawLine(accentColor, Offset(0.1f * cellPx, -0.8f * cellPx), Offset(0.1f * cellPx, -1.05f * cellPx), strokeW * 0.7f)
            drawLine(accentColor, Offset(1.0f * cellPx, -1.05f * cellPx), Offset(0.5f * cellPx, -0.6f * cellPx), strokeW * 0.8f)
            drawLine(accentColor, Offset(0.5f * cellPx, -0.6f * cellPx), Offset(0.75f * cellPx, -0.6f * cellPx), strokeW * 0.7f)
            drawLine(accentColor, Offset(0.5f * cellPx, -0.6f * cellPx), Offset(0.5f * cellPx, -0.85f * cellPx), strokeW * 0.7f)
          }
        }
        "varactor_diode" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.7f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.65f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val tri = Path().apply {
            moveTo(-0.7f * cellPx, -0.58f * cellPx)
            lineTo(-0.7f * cellPx, 0.58f * cellPx)
            lineTo(0.28f * cellPx, 0f)
            close()
          }
          drawPath(tri, strokeColor, style = stroke)
          drawLine(accentColor, Offset(0.30f * cellPx, -0.65f * cellPx), Offset(0.30f * cellPx, 0.65f * cellPx), strokeW)
          drawLine(accentColor, Offset(0.65f * cellPx, -0.65f * cellPx), Offset(0.65f * cellPx, 0.65f * cellPx), strokeW)
        }
        "rgb_led" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, -2f * cellPx), Offset(-0.85f * cellPx, -1.2f * cellPx), strokeW * 0.9f)
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.85f * cellPx, 0f), strokeW * 0.9f)
          drawLine(strokeColor, Offset(-2f * cellPx, 2f * cellPx), Offset(-0.85f * cellPx, 1.2f * cellPx), strokeW * 0.9f)
          drawLine(strokeColor, Offset(-0.85f * cellPx, -1.2f * cellPx), Offset(-0.85f * cellPx, 1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.75f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          val rg = runtime?.redGlow?.coerceIn(0f, 1f) ?: 0f
          val gg = runtime?.greenGlow?.coerceIn(0f, 1f) ?: 0f
          val bg = runtime?.blueGlow?.coerceIn(0f, 1f) ?: 0f
          val maxGlow = maxOf(rg, gg, bg)
          val mixedCol =
            if (maxGlow > 0.04f) {
              val s = maxGlow.coerceAtLeast(1e-3f)
              Color((rg / s).coerceIn(0f, 1f), (gg / s).coerceIn(0f, 1f), (bg / s).coerceIn(0f, 1f), 1f)
            } else accentColor
          if (maxGlow > 0.05f) {
            drawCircle(mixedCol.copy(alpha = (0.45f * maxGlow).coerceIn(0.1f, 0.65f)), radius = cellPx * (1.0f + 0.45f * maxGlow), center = Offset.Zero)
          }
          val tri = Path().apply {
            moveTo(-0.55f * cellPx, -0.78f * cellPx)
            lineTo(-0.55f * cellPx, 0.78f * cellPx)
            lineTo(0.75f * cellPx, 0f)
            close()
          }
          drawPath(tri, if (maxGlow > 0.08f) mixedCol else strokeColor, style = stroke)
          drawLine(strokeColor, Offset(0.75f * cellPx, -0.82f * cellPx), Offset(0.75f * cellPx, 0.82f * cellPx), strokeW)
          drawLine(Color(0xFFEF4444), Offset(-1.45f * cellPx, -1.6f * cellPx), Offset(-1.15f * cellPx, -1.6f * cellPx), strokeW * 0.9f)
          drawLine(Color(0xFF22C55E), Offset(-1.45f * cellPx, -0.25f * cellPx), Offset(-1.15f * cellPx, -0.25f * cellPx), strokeW * 0.9f)
          drawLine(Color(0xFF3B82F6), Offset(-1.45f * cellPx, 1.6f * cellPx), Offset(-1.15f * cellPx, 1.6f * cellPx), strokeW * 0.9f)
        }
        "npn_bjt", "pnp_bjt", "phototransistor" -> {
          drawCircle(strokeColor.copy(alpha = 0.55f), radius = 1.2f * cellPx, center = Offset.Zero, style = thinStroke)
          // Base lead & bar
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.35f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.35f * cellPx, -0.7f * cellPx), Offset(-0.35f * cellPx, 0.7f * cellPx), strokeW * 1.25f)
          // Collector & Emitter
          drawLine(strokeColor, Offset(-0.35f * cellPx, -0.35f * cellPx), Offset(1f * cellPx, -1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, -1.2f * cellPx), Offset(1f * cellPx, -2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.35f * cellPx, 0.35f * cellPx), Offset(1f * cellPx, 1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 1.2f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          // Emitter arrowhead
          val arrow = Path().apply {
            if (comp.typeId != "pnp_bjt") {
              moveTo(0.85f * cellPx, 1.1f * cellPx)
              lineTo(0.32f * cellPx, 1.04f * cellPx)
              lineTo(0.55f * cellPx, 0.64f * cellPx)
              close()
            } else {
              moveTo(-0.22f * cellPx, 0.43f * cellPx)
              lineTo(0.32f * cellPx, 0.48f * cellPx)
              lineTo(0.10f * cellPx, 0.88f * cellPx)
              close()
            }
          }
          drawPath(arrow, accentColor)
          if (comp.typeId == "phototransistor") {
            drawLine(Color(0xFFF59E0B), Offset(-1.55f * cellPx, -1.55f * cellPx), Offset(-0.85f * cellPx, -0.95f * cellPx), strokeW * 0.8f)
            drawLine(Color(0xFFF59E0B), Offset(-1.25f * cellPx, -1.8f * cellPx), Offset(-0.55f * cellPx, -1.2f * cellPx), strokeW * 0.8f)
          }
        }
        "darlington_npn" -> {
          drawCircle(strokeColor.copy(alpha = 0.55f), radius = 1.35f * cellPx, center = Offset.Zero, style = thinStroke)
          // Input Q1 base
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.78f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.78f * cellPx, -0.52f * cellPx), Offset(-0.78f * cellPx, 0.52f * cellPx), strokeW * 1.1f)
          // Collectors tied to (1, -2)
          drawLine(strokeColor, Offset(-0.78f * cellPx, -0.25f * cellPx), Offset(0.18f * cellPx, -0.95f * cellPx), strokeW * 0.85f)
          drawLine(strokeColor, Offset(0.18f * cellPx, -0.95f * cellPx), Offset(1f * cellPx, -1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, -1.2f * cellPx), Offset(1f * cellPx, -2f * cellPx), strokeW)
          // Q1 emitter -> Q2 base
          drawLine(strokeColor, Offset(-0.78f * cellPx, 0.25f * cellPx), Offset(0.12f * cellPx, 0.45f * cellPx), strokeW * 0.85f)
          drawLine(strokeColor, Offset(0.12f * cellPx, -0.1f * cellPx), Offset(0.12f * cellPx, 0.85f * cellPx), strokeW * 1.1f)
          drawLine(strokeColor, Offset(0.12f * cellPx, 0.1f * cellPx), Offset(1f * cellPx, -1.2f * cellPx), strokeW * 0.85f)
          drawLine(strokeColor, Offset(0.12f * cellPx, 0.55f * cellPx), Offset(1f * cellPx, 1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 1.2f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          val arrow = Path().apply {
            moveTo(0.88f * cellPx, 1.12f * cellPx)
            lineTo(0.38f * cellPx, 1.04f * cellPx)
            lineTo(0.58f * cellPx, 0.68f * cellPx)
            close()
          }
          drawPath(arrow, accentColor)
        }
        "nmos", "pmos" -> {
          val isPmos = comp.typeId == "pmos"
          drawCircle(strokeColor.copy(alpha = 0.55f), radius = 1.2f * cellPx, center = Offset.Zero, style = thinStroke)
          // Gate lead + insulated gate bar
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.55f * cellPx, 0f), strokeW)
          if (isPmos) {
            drawCircle(strokeColor, radius = 0.14f * cellPx, center = Offset(-0.72f * cellPx, 0f), style = thinStroke)
          }
          drawLine(strokeColor, Offset(-0.52f * cellPx, -0.7f * cellPx), Offset(-0.52f * cellPx, 0.7f * cellPx), strokeW)
          // Enhancement mode: 3 segmented vertical channel bars
          drawLine(strokeColor, Offset(-0.2f * cellPx, -0.75f * cellPx), Offset(-0.2f * cellPx, -0.30f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.2f * cellPx, -0.18f * cellPx), Offset(-0.2f * cellPx, 0.18f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.2f * cellPx, 0.30f * cellPx), Offset(-0.2f * cellPx, 0.75f * cellPx), strokeW)
          // Drain (top) and Source (bottom)
          drawLine(strokeColor, Offset(-0.2f * cellPx, -0.5f * cellPx), Offset(1f * cellPx, -0.5f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, -0.5f * cellPx), Offset(1f * cellPx, -2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.2f * cellPx, 0.5f * cellPx), Offset(1f * cellPx, 0.5f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 0.5f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          // Body-source tie + substrate arrow (inward for NMOS, outward for PMOS)
          drawLine(accentColor, Offset(-0.15f * cellPx, 0f), Offset(0.65f * cellPx, 0f), strokeW * 0.85f)
          drawLine(strokeColor, Offset(0.65f * cellPx, 0f), Offset(0.65f * cellPx, 0.5f * cellPx), strokeW * 0.8f)
          val fetArrow = Path().apply {
            if (!isPmos) {
              moveTo(-0.12f * cellPx, 0f)
              lineTo(0.28f * cellPx, -0.20f * cellPx)
              lineTo(0.28f * cellPx, 0.20f * cellPx)
            } else {
              moveTo(0.45f * cellPx, 0f)
              lineTo(0.05f * cellPx, -0.20f * cellPx)
              lineTo(0.05f * cellPx, 0.20f * cellPx)
            }
            close()
          }
          drawPath(fetArrow, accentColor)
        }
        "jfet_n", "pjfet" -> {
          val isP = comp.typeId == "pjfet"
          drawCircle(strokeColor.copy(alpha = 0.55f), radius = 1.2f * cellPx, center = Offset.Zero, style = thinStroke)
          // Continuous depletion channel bar (no insulated gap) + Gate touches channel
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.2f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.2f * cellPx, -0.8f * cellPx), Offset(-0.2f * cellPx, 0.8f * cellPx), strokeW * 1.15f)
          drawLine(strokeColor, Offset(-0.2f * cellPx, -0.5f * cellPx), Offset(1f * cellPx, -0.5f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, -0.5f * cellPx), Offset(1f * cellPx, -2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.2f * cellPx, 0.5f * cellPx), Offset(1f * cellPx, 0.5f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 0.5f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          val jfetArrow = Path().apply {
            if (!isP) {
              moveTo(-0.30f * cellPx, 0f)
              lineTo(-0.78f * cellPx, -0.22f * cellPx)
              lineTo(-0.78f * cellPx, 0.22f * cellPx)
            } else {
              moveTo(-0.82f * cellPx, 0f)
              lineTo(-0.34f * cellPx, -0.22f * cellPx)
              lineTo(-0.34f * cellPx, 0.22f * cellPx)
            }
            close()
          }
          drawPath(jfetArrow, accentColor)
        }
        "igbt" -> {
          drawCircle(strokeColor.copy(alpha = 0.55f), radius = 1.2f * cellPx, center = Offset.Zero, style = thinStroke)
          // Insulated MOS gate + BJT angled collector/emitter
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.62f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.62f * cellPx, -0.65f * cellPx), Offset(-0.62f * cellPx, 0.65f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.30f * cellPx, -0.72f * cellPx), Offset(-0.30f * cellPx, 0.72f * cellPx), strokeW * 1.2f)
          drawLine(strokeColor, Offset(-0.30f * cellPx, -0.35f * cellPx), Offset(1f * cellPx, -1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, -1.2f * cellPx), Offset(1f * cellPx, -2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.30f * cellPx, 0.35f * cellPx), Offset(1f * cellPx, 1.2f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 1.2f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          // Outward emitter arrowhead
          val igbtArrow = Path().apply {
            moveTo(0.85f * cellPx, 1.1f * cellPx)
            lineTo(0.32f * cellPx, 1.04f * cellPx)
            lineTo(0.55f * cellPx, 0.64f * cellPx)
            close()
          }
          drawPath(igbtArrow, accentColor)
        }
        "opamp", "comparator" -> {
          val tri = Path().apply {
            moveTo(-1.3f * cellPx, -1.5f * cellPx)
            lineTo(-1.3f * cellPx, 1.5f * cellPx)
            lineTo(1.4f * cellPx, 0f)
            close()
          }
          drawPath(tri, accentColor.copy(alpha = 0.1f))
          drawPath(tri, strokeColor, style = stroke)
          drawLine(strokeColor, Offset(-2f * cellPx, -1f * cellPx), Offset(-1.3f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, 1f * cellPx), Offset(-1.3f * cellPx, 1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1.4f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          // Draw vertical supply leads only when matching supply pins exist on definition
          if (def.pins.any { it.id == "vcc" }) {
            drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -0.8f * cellPx), strokeW * 0.7f)
          }
          if (def.pins.any { it.id == "vee" || it.id == "gnd" }) {
            drawLine(strokeColor, Offset(0f, 2f * cellPx), Offset(0f, 0.8f * cellPx), strokeW * 0.7f)
          }
          // Non-inverting (+) and Inverting (−) input markings inside triangle
          val markStroke = (strokeW * 0.85f).coerceAtLeast(1.5f)
          val mx = -0.95f * cellPx
          val mHalf = 0.20f * cellPx
          // '+' at top non-inverting input (y = -0.95)
          val py = -0.95f * cellPx
          drawLine(strokeColor, Offset(mx - mHalf, py), Offset(mx + mHalf, py), markStroke, cap = StrokeCap.Round)
          drawLine(strokeColor, Offset(mx, py - mHalf), Offset(mx, py + mHalf), markStroke, cap = StrokeCap.Round)
          // '−' at bottom inverting input (y = +0.95)
          val ny = 0.95f * cellPx
          drawLine(strokeColor, Offset(mx - mHalf, ny), Offset(mx + mHalf, ny), markStroke, cap = StrokeCap.Round)
          if (comp.typeId == "comparator") {
            // Open-collector indicator circle inside output tip
            drawCircle(accentColor, radius = 0.14f * cellPx, center = Offset(0.9f * cellPx, 0f), style = thinStroke)
          }
        }
        "dc_voltage_source" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -0.95f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 0.95f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 0.95f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 0.95f * cellPx, center = Offset.Zero, style = stroke)
          // '+' inside top half
          drawLine(Color(0xFFEF4444), Offset(-0.26f * cellPx, -0.42f * cellPx), Offset(0.26f * cellPx, -0.42f * cellPx), strokeW * 0.95f)
          drawLine(Color(0xFFEF4444), Offset(0f, -0.68f * cellPx), Offset(0f, -0.16f * cellPx), strokeW * 0.95f)
          // '−' inside bottom half
          drawLine(strokeColor, Offset(-0.26f * cellPx, 0.42f * cellPx), Offset(0.26f * cellPx, 0.42f * cellPx), strokeW * 0.95f)
        }
        "battery" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -0.25f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 0.25f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          // Single cell: one long positive plate + one short thick negative plate
          drawLine(Color(0xFFEF4444), Offset(-0.85f * cellPx, -0.25f * cellPx), Offset(0.85f * cellPx, -0.25f * cellPx), strokeW * 1.15f)
          drawLine(strokeColor, Offset(-0.42f * cellPx, 0.25f * cellPx), Offset(0.42f * cellPx, 0.25f * cellPx), strokeW * 1.55f)
          // Small '+' indicator
          drawLine(Color(0xFFEF4444), Offset(-0.75f * cellPx, -0.68f * cellPx), Offset(-0.45f * cellPx, -0.68f * cellPx), strokeW * 0.75f)
          drawLine(Color(0xFFEF4444), Offset(-0.6f * cellPx, -0.83f * cellPx), Offset(-0.6f * cellPx, -0.53f * cellPx), strokeW * 0.75f)
        }
        "battery_pack" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -0.6f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 0.6f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          // Multi-cell stack: alternating long (+) and short thick (−) plates
          drawLine(Color(0xFFEF4444), Offset(-0.85f * cellPx, -0.6f * cellPx), Offset(0.85f * cellPx, -0.6f * cellPx), strokeW * 1.1f)
          drawLine(strokeColor, Offset(-0.40f * cellPx, -0.2f * cellPx), Offset(0.40f * cellPx, -0.2f * cellPx), strokeW * 1.45f)
          drawLine(Color(0xFFEF4444), Offset(-0.85f * cellPx, 0.2f * cellPx), Offset(0.85f * cellPx, 0.2f * cellPx), strokeW * 1.1f)
          drawLine(strokeColor, Offset(-0.40f * cellPx, 0.6f * cellPx), Offset(0.40f * cellPx, 0.6f * cellPx), strokeW * 1.45f)
        }
        "dc_current_source" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -1.0f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 1.0f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 1.0f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 1.0f * cellPx, center = Offset.Zero, style = stroke)
          // Upward current arrow inside circle
          drawLine(accentColor, Offset(0f, 0.55f * cellPx), Offset(0f, -0.55f * cellPx), strokeW * 1.05f)
          val arr = Path().apply {
            moveTo(0f, -0.65f * cellPx)
            lineTo(-0.28f * cellPx, -0.25f * cellPx)
            lineTo(0.28f * cellPx, -0.25f * cellPx)
            close()
          }
          drawPath(arr, accentColor)
        }
        "pulse_generator" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -1.0f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 1.0f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 1.0f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 1.0f * cellPx, center = Offset.Zero, style = stroke)
          val sq = Path().apply {
            moveTo(-0.55f * cellPx, 0.28f * cellPx)
            lineTo(-0.55f * cellPx, -0.32f * cellPx)
            lineTo(-0.05f * cellPx, -0.32f * cellPx)
            lineTo(-0.05f * cellPx, 0.28f * cellPx)
            lineTo(0.45f * cellPx, 0.28f * cellPx)
            lineTo(0.45f * cellPx, -0.32f * cellPx)
          }
          drawPath(sq, accentColor, style = stroke)
        }
        "function_generator" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -1.0f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 1.0f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 1.0f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 1.0f * cellPx, center = Offset.Zero, style = stroke)
          // Dual-waveform glyph (sine top + square bottom)
          val sineP = Path().apply {
            moveTo(-0.52f * cellPx, -0.22f * cellPx)
            quadraticTo(-0.26f * cellPx, -0.62f * cellPx, 0f, -0.22f * cellPx)
            quadraticTo(0.26f * cellPx, 0.18f * cellPx, 0.52f * cellPx, -0.22f * cellPx)
          }
          drawPath(sineP, accentColor, style = thinStroke)
          val triP = Path().apply {
            moveTo(-0.48f * cellPx, 0.42f * cellPx)
            lineTo(-0.16f * cellPx, 0.12f * cellPx)
            lineTo(0.16f * cellPx, 0.42f * cellPx)
            lineTo(0.48f * cellPx, 0.12f * cellPx)
          }
          drawPath(triP, strokeColor, style = thinStroke)
        }
        "ac_voltage_source", "ac_current_source" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -1.0f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 1.0f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 1.0f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 1.0f * cellPx, center = Offset.Zero, style = stroke)
          val waveYOff = if (comp.typeId == "ac_current_source") -0.25f * cellPx else 0f
          val wave = Path().apply {
            moveTo(-0.52f * cellPx, waveYOff)
            quadraticTo(-0.26f * cellPx, waveYOff - 0.48f * cellPx, 0f, waveYOff)
            quadraticTo(0.26f * cellPx, waveYOff + 0.48f * cellPx, 0.52f * cellPx, waveYOff)
          }
          drawPath(wave, accentColor, style = stroke)
          if (comp.typeId == "ac_current_source") {
            drawLine(accentColor, Offset(-0.4f * cellPx, 0.38f * cellPx), Offset(0.4f * cellPx, 0.38f * cellPx), strokeW * 0.9f)
            drawLine(accentColor, Offset(0.4f * cellPx, 0.38f * cellPx), Offset(0.18f * cellPx, 0.20f * cellPx), strokeW * 0.8f)
            drawLine(accentColor, Offset(0.4f * cellPx, 0.38f * cellPx), Offset(0.18f * cellPx, 0.56f * cellPx), strokeW * 0.8f)
          }
        }
        "ground" -> {
          drawLine(strokeColor, Offset(0f, -1f * cellPx), Offset(0f, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.85f * cellPx, 0f), Offset(0.85f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(-0.55f * cellPx, 0.35f * cellPx), Offset(0.55f * cellPx, 0.35f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.25f * cellPx, 0.7f * cellPx), Offset(0.25f * cellPx, 0.7f * cellPx), strokeW)
        }
        "power_rail" -> {
          drawLine(Color(0xFFEF4444), Offset(0f, 1f * cellPx), Offset(0f, -0.4f * cellPx), strokeW)
          drawLine(Color(0xFFEF4444), Offset(-0.7f * cellPx, -0.4f * cellPx), Offset(0.7f * cellPx, -0.4f * cellPx), strokeW * 1.3f)
        }
        "junction" -> {
          drawCircle(accentColor, radius = cellPx * 0.25f, center = Offset.Zero)
        }
        "spst_switch", "toggle_switch" -> {
          val closed = UnitFormatter.getBool(def, comp.params, "closed")
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.8f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.8f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(-0.8f * cellPx, 0f))
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(0.8f * cellPx, 0f))
          val tipY = if (closed) 0f else -0.75f * cellPx
          drawLine(accentColor, Offset(-0.8f * cellPx, 0f), Offset(0.8f * cellPx, tipY), strokeW * 1.15f)
        }
        "push_button" -> {
          val closed = UnitFormatter.getBool(def, comp.params, "closed")
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.8f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.8f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(-0.8f * cellPx, 0f))
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(0.8f * cellPx, 0f))
          val barY = if (closed) -0.05f * cellPx else -0.55f * cellPx
          drawLine(accentColor, Offset(-0.85f * cellPx, barY), Offset(0.85f * cellPx, barY), strokeW * 1.15f)
          drawLine(accentColor, Offset(0f, barY), Offset(0f, barY - 0.55f * cellPx), strokeW)
          drawLine(accentColor, Offset(-0.45f * cellPx, barY - 0.55f * cellPx), Offset(0.45f * cellPx, barY - 0.55f * cellPx), strokeW)
        }
        "solar_cell" -> {
          drawLine(strokeColor, Offset(0f, -2f * cellPx), Offset(0f, -0.35f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0f, 0.35f * cellPx), Offset(0f, 2f * cellPx), strokeW)
          drawCircle(accentColor.copy(alpha = 0.1f), radius = 1.0f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 1.0f * cellPx, center = Offset.Zero, style = thinStroke)
          drawLine(Color(0xFFEF4444), Offset(-0.8f * cellPx, -0.35f * cellPx), Offset(0.8f * cellPx, -0.35f * cellPx), strokeW * 1.15f)
          drawLine(strokeColor, Offset(-0.38f * cellPx, 0.35f * cellPx), Offset(0.38f * cellPx, 0.35f * cellPx), strokeW * 1.5f)
          drawLine(Color(0xFFF59E0B), Offset(-1.55f * cellPx, -1.55f * cellPx), Offset(-0.9f * cellPx, -0.95f * cellPx), strokeW * 0.85f)
          drawLine(Color(0xFFF59E0B), Offset(-1.2f * cellPx, -1.8f * cellPx), Offset(-0.55f * cellPx, -1.2f * cellPx), strokeW * 0.85f)
        }
        "vcvs", "vccs", "ccvs", "cccs" -> {
          val isCurrentCtrl = comp.typeId == "ccvs" || comp.typeId == "cccs"
          val isCurrentOut = comp.typeId == "vccs" || comp.typeId == "cccs"
          // Left input sense port (-2, -1) and (-2, +1)
          drawLine(strokeColor, Offset(-2f * cellPx, -1f * cellPx), Offset(-1.15f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, 1f * cellPx), Offset(-1.15f * cellPx, 1f * cellPx), strokeW)
          if (isCurrentCtrl) {
            drawLine(accentColor, Offset(-1.15f * cellPx, -1f * cellPx), Offset(-1.15f * cellPx, 1f * cellPx), strokeW)
            val sArr = Path().apply {
              moveTo(-1.15f * cellPx, 0.35f * cellPx)
              lineTo(-1.38f * cellPx, -0.05f * cellPx)
              lineTo(-0.92f * cellPx, -0.05f * cellPx)
              close()
            }
            drawPath(sArr, accentColor)
          } else {
            drawCircle(strokeColor, radius = 0.14f * cellPx, center = Offset(-1.15f * cellPx, -1f * cellPx))
            drawCircle(strokeColor, radius = 0.14f * cellPx, center = Offset(-1.15f * cellPx, 1f * cellPx))
          }
          // Right output port (2, -1) and (2, +1) routed via centered diamond
          val diamond = Path().apply {
            moveTo(0.45f * cellPx, -1.25f * cellPx)
            lineTo(1.55f * cellPx, 0f)
            lineTo(0.45f * cellPx, 1.25f * cellPx)
            lineTo(-0.65f * cellPx, 0f)
            close()
          }
          drawPath(diamond, accentColor.copy(alpha = 0.14f))
          drawPath(diamond, strokeColor, style = stroke)
          drawLine(strokeColor, Offset(0.45f * cellPx, -1.25f * cellPx), Offset(0.45f * cellPx, -1.55f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.45f * cellPx, -1.55f * cellPx), Offset(2f * cellPx, -1.0f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.45f * cellPx, 1.25f * cellPx), Offset(0.45f * cellPx, 1.55f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.45f * cellPx, 1.55f * cellPx), Offset(2f * cellPx, 1.0f * cellPx), strokeW)
          if (isCurrentOut) {
            drawLine(accentColor, Offset(0.45f * cellPx, 0.55f * cellPx), Offset(0.45f * cellPx, -0.55f * cellPx), strokeW)
            val arr = Path().apply {
              moveTo(0.45f * cellPx, -0.68f * cellPx)
              lineTo(0.20f * cellPx, -0.25f * cellPx)
              lineTo(0.70f * cellPx, -0.25f * cellPx)
              close()
            }
            drawPath(arr, accentColor)
          } else {
            drawLine(Color(0xFFEF4444), Offset(0.25f * cellPx, -0.45f * cellPx), Offset(0.65f * cellPx, -0.45f * cellPx), strokeW * 0.9f)
            drawLine(Color(0xFFEF4444), Offset(0.45f * cellPx, -0.65f * cellPx), Offset(0.45f * cellPx, -0.25f * cellPx), strokeW * 0.9f)
            drawLine(strokeColor, Offset(0.25f * cellPx, 0.45f * cellPx), Offset(0.65f * cellPx, 0.45f * cellPx), strokeW * 0.9f)
          }
        }
        "tl431" -> {
          drawLine(strokeColor, Offset(1f * cellPx, -2f * cellPx), Offset(1f * cellPx, -0.45f * cellPx), strokeW)
          drawLine(strokeColor, Offset(1f * cellPx, 0.45f * cellPx), Offset(1f * cellPx, 2f * cellPx), strokeW)
          val tri = Path().apply {
            moveTo(0.45f * cellPx, 0.45f * cellPx)
            lineTo(1.55f * cellPx, 0.45f * cellPx)
            lineTo(1f * cellPx, -0.45f * cellPx)
            close()
          }
          drawPath(tri, strokeColor, style = stroke)
          drawLine(accentColor, Offset(0.4f * cellPx, -0.45f * cellPx), Offset(1.6f * cellPx, -0.45f * cellPx), strokeW)
          drawLine(accentColor, Offset(0.4f * cellPx, -0.45f * cellPx), Offset(0.15f * cellPx, -0.7f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(0.72f * cellPx, 0f), strokeW)
        }
        "spdt_switch" -> {
          val posA = UnitFormatter.getString(def, comp.params, "position").uppercase(Locale.ROOT) == "A"
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.75f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.85f * cellPx, -1f * cellPx), Offset(2f * cellPx, -1f * cellPx), strokeW)
          drawLine(strokeColor, Offset(0.85f * cellPx, 1f * cellPx), Offset(2f * cellPx, 1f * cellPx), strokeW)
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(-0.75f * cellPx, 0f))
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(0.85f * cellPx, -1f * cellPx))
          drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(0.85f * cellPx, 1f * cellPx))
          drawLine(accentColor, Offset(-0.75f * cellPx, 0f), Offset(0.85f * cellPx, if (posA) -1f * cellPx else 1f * cellPx), strokeW * 1.15f)
        }
        "rotary_switch" -> {
          val pos = UnitFormatter.getString(def, comp.params, "position").toIntOrNull()?.coerceIn(1, 4) ?: 1
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.85f * cellPx, 0f), strokeW)
          drawCircle(strokeColor, radius = cellPx * 0.18f, center = Offset(-0.85f * cellPx, 0f))
          val throwYs = listOf(-2f, -1f, 1f, 2f)
          throwYs.forEach { ty ->
            drawLine(strokeColor, Offset(0.95f * cellPx, ty * cellPx), Offset(2f * cellPx, ty * cellPx), strokeW)
            drawCircle(strokeColor, radius = cellPx * 0.16f, center = Offset(0.95f * cellPx, ty * cellPx))
          }
          val activeY = throwYs[pos - 1] * cellPx
          drawLine(accentColor, Offset(-0.85f * cellPx, 0f), Offset(0.95f * cellPx, activeY), strokeW * 1.2f)
        }
        "dip_switch_4" -> {
          drawDefaultChipBox(def, cellPx, strokeColor, accentColor, stroke, comp)
          val ys = listOf(-2f, -1f, 1f, 2f)
          ys.forEachIndexed { idx, py ->
            val closed = UnitFormatter.getBool(def, comp.params, "sw${idx + 1}")
            val y = py * cellPx * 0.72f
            drawCircle(strokeColor, radius = cellPx * 0.12f, center = Offset(-0.65f * cellPx, y))
            drawCircle(strokeColor, radius = cellPx * 0.12f, center = Offset(0.65f * cellPx, y))
            drawLine(
              if (closed) accentColor else strokeColor.copy(alpha = 0.65f),
              Offset(-0.65f * cellPx, y),
              Offset(0.65f * cellPx, if (closed) y else y - 0.35f * cellPx),
              strokeW * 0.95f,
            )
          }
        }
        "ssr_relay" -> {
          drawDefaultChipBox(def, cellPx, strokeColor, accentColor, stroke, comp)
          val on = runtime?.energized == true
          // Input LED left side
          val ledTri = Path().apply {
            moveTo(-0.95f * cellPx, -0.35f * cellPx)
            lineTo(-0.4f * cellPx, -0.35f * cellPx)
            lineTo(-0.68f * cellPx, 0.25f * cellPx)
            close()
          }
          drawPath(ledTri, if (on) Color(0xFF22C55E) else strokeColor, style = thinStroke)
          drawLine(strokeColor, Offset(-0.95f * cellPx, 0.25f * cellPx), Offset(-0.4f * cellPx, 0.25f * cellPx), strokeW * 0.8f)
          // Optical arrows
          drawLine(accentColor, Offset(-0.25f * cellPx, -0.15f * cellPx), Offset(0.25f * cellPx, -0.15f * cellPx), strokeW * 0.75f)
          drawLine(accentColor, Offset(-0.25f * cellPx, 0.15f * cellPx), Offset(0.25f * cellPx, 0.15f * cellPx), strokeW * 0.75f)
          // Output isolated switch on right
          drawLine(if (on) Color(0xFF22C55E) else strokeColor, Offset(0.75f * cellPx, -0.55f * cellPx), Offset(if (on) 0.75f * cellPx else 0.4f * cellPx, 0.45f * cellPx), strokeW)
        }
        "voltmeter", "ammeter", "ohmmeter", "multimeter" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.95f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.95f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          drawCircle(accentColor.copy(alpha = 0.12f), radius = 0.95f * cellPx, center = Offset.Zero)
          drawCircle(strokeColor, radius = 0.95f * cellPx, center = Offset.Zero, style = stroke)
          when (comp.typeId) {
            "voltmeter" -> {
              drawLine(accentColor, Offset(-0.38f * cellPx, -0.45f * cellPx), Offset(0f, 0.45f * cellPx), strokeW * 1.1f)
              drawLine(accentColor, Offset(0.38f * cellPx, -0.45f * cellPx), Offset(0f, 0.45f * cellPx), strokeW * 1.1f)
            }
            "ammeter" -> {
              drawLine(accentColor, Offset(-0.38f * cellPx, 0.45f * cellPx), Offset(0f, -0.45f * cellPx), strokeW * 1.1f)
              drawLine(accentColor, Offset(0.38f * cellPx, 0.45f * cellPx), Offset(0f, -0.45f * cellPx), strokeW * 1.1f)
              drawLine(accentColor, Offset(-0.22f * cellPx, 0.12f * cellPx), Offset(0.22f * cellPx, 0.12f * cellPx), strokeW * 0.9f)
            }
            "ohmmeter" -> {
              drawArc(accentColor, 145f, 250f, false, Offset(-0.42f * cellPx, -0.48f * cellPx), Size(0.84f * cellPx, 0.84f * cellPx), style = stroke)
              drawLine(accentColor, Offset(-0.45f * cellPx, 0.4f * cellPx), Offset(-0.18f * cellPx, 0.4f * cellPx), strokeW)
              drawLine(accentColor, Offset(0.18f * cellPx, 0.4f * cellPx), Offset(0.45f * cellPx, 0.4f * cellPx), strokeW)
            }
            else -> {
              val mPath = Path().apply {
                moveTo(-0.4f * cellPx, 0.42f * cellPx)
                lineTo(-0.4f * cellPx, -0.42f * cellPx)
                lineTo(0f, 0.08f * cellPx)
                lineTo(0.4f * cellPx, -0.42f * cellPx)
                lineTo(0.4f * cellPx, 0.42f * cellPx)
              }
              drawPath(mPath, accentColor, style = stroke)
            }
          }
        }
        "lamp" -> {
          val illum = runtime?.illumination?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.9f * cellPx, 0f), strokeW)
          drawLine(strokeColor, Offset(0.9f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          if (illum > 0.05f) {
            drawCircle(Color(0xFFFBBF24).copy(alpha = (0.5f * illum).coerceIn(0.1f, 0.7f)), radius = 1.25f * cellPx, center = Offset.Zero)
          }
          drawCircle(strokeColor, radius = 0.9f * cellPx, center = Offset.Zero, style = stroke)
          drawLine(strokeColor, Offset(-0.6f * cellPx, -0.6f * cellPx), Offset(0.6f * cellPx, 0.6f * cellPx), strokeW)
          drawLine(strokeColor, Offset(-0.6f * cellPx, 0.6f * cellPx), Offset(0.6f * cellPx, -0.6f * cellPx), strokeW)
        }
        "dc_motor", "servo_motor", "stepper_motor" -> {
          drawDefaultChipBox(def, cellPx, strokeColor, accentColor, stroke, comp)
          val r = (minOf(def.widthUnits, def.heightUnits) * 0.32f) * cellPx
          drawCircle(accentColor.copy(alpha = 0.14f), radius = r, center = Offset.Zero)
          drawCircle(strokeColor, radius = r, center = Offset.Zero, style = stroke)
          val angleRad =
            when (comp.typeId) {
              "dc_motor" -> animPhase * 2f * PI.toFloat() * (if ((runtime?.speedRpm ?: 0f) >= 0f) 1f else -1f) * (if (runtime?.energized == true) 1f else 0f)
              else -> Math.toRadians((runtime?.angleDeg ?: 0f).toDouble()).toFloat()
            }
          drawLine(
            accentColor,
            Offset.Zero,
            Offset(cos(angleRad) * r * 0.78f, sin(angleRad) * r * 0.78f),
            strokeW * 1.3f,
          )
        }
        "gate_and", "gate_nand" -> {
          drawLogicGateShape(cellPx, strokeColor, accentColor, stroke, isOr = false, isXor = false, negated = comp.typeId == "gate_nand")
        }
        "gate_or", "gate_nor", "gate_xor", "gate_xnor" -> {
          drawLogicGateShape(
            cellPx,
            strokeColor,
            accentColor,
            stroke,
            isOr = true,
            isXor = comp.typeId == "gate_xor" || comp.typeId == "gate_xnor",
            negated = comp.typeId == "gate_nor" || comp.typeId == "gate_xnor",
          )
        }
        "gate_not", "gate_buffer", "schmitt_inverter" -> {
          drawLine(strokeColor, Offset(-2f * cellPx, 0f), Offset(-0.85f * cellPx, 0f), strokeW)
          val tri = Path().apply {
            moveTo(-0.85f * cellPx, -0.75f * cellPx)
            lineTo(-0.85f * cellPx, 0.75f * cellPx)
            lineTo(0.75f * cellPx, 0f)
            close()
          }
          drawPath(tri, strokeColor, style = stroke)
          if (comp.typeId == "schmitt_inverter") {
            val hys = Path().apply {
              moveTo(-0.62f * cellPx, 0.24f * cellPx)
              lineTo(-0.22f * cellPx, 0.24f * cellPx)
              lineTo(-0.22f * cellPx, -0.24f * cellPx)
              lineTo(0.08f * cellPx, -0.24f * cellPx)
              moveTo(-0.22f * cellPx, 0.24f * cellPx)
              lineTo(-0.42f * cellPx, 0.24f * cellPx)
              moveTo(-0.42f * cellPx, -0.24f * cellPx)
              lineTo(-0.42f * cellPx, 0.24f * cellPx)
              moveTo(-0.42f * cellPx, -0.24f * cellPx)
              lineTo(-0.12f * cellPx, -0.24f * cellPx)
            }
            drawPath(hys, accentColor, style = thinStroke)
          }
          if (comp.typeId == "gate_not" || comp.typeId == "schmitt_inverter") {
            drawCircle(strokeColor, radius = cellPx * 0.22f, center = Offset(0.98f * cellPx, 0f), style = stroke)
            drawLine(strokeColor, Offset(1.2f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          } else {
            drawLine(strokeColor, Offset(0.75f * cellPx, 0f), Offset(2f * cellPx, 0f), strokeW)
          }
        }
        "custom_subcircuit_2pin", "custom_subcircuit_3pin", "hierarchical_subcircuit" -> {
          drawDefaultChipBox(def, cellPx, strokeColor, accentColor, stroke, comp)
          val halfW = (def.widthUnits * 0.5f - 0.55f).coerceAtLeast(0.45f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.45f) * cellPx
          if (comp.typeId == "hierarchical_subcircuit") {
            drawRoundRect(
              color = accentColor.copy(alpha = 0.22f),
              topLeft = Offset(-halfW + 2f, -halfH + 2f),
              size = Size((halfW * 2f - 4f).coerceAtLeast(4f), (cellPx * 0.36f).coerceAtMost(halfH * 0.6f)),
              cornerRadius = CornerRadius(cellPx * 0.12f),
            )
            // Inner subcircuit mini-nodes glyph
            val rMini = cellPx * 0.22f
            drawRect(accentColor, Offset(-rMini * 2.2f, -rMini * 0.6f), Size(rMini * 1.4f, rMini * 1.4f), style = thinStroke)
            drawRect(accentColor, Offset(rMini * 0.8f, -rMini * 0.6f), Size(rMini * 1.4f, rMini * 1.4f), style = thinStroke)
            drawLine(accentColor, Offset(-rMini * 0.8f, rMini * 0.1f), Offset(rMini * 0.8f, rMini * 0.1f), strokeW * 0.8f)
          } else {
            drawCircle(accentColor, radius = cellPx * 0.14f, center = Offset(-halfW + cellPx * 0.3f, -halfH + cellPx * 0.3f))
            val innerPath = Path().apply {
              moveTo(-halfW * 0.55f, 0f)
              lineTo(-halfW * 0.25f, -halfH * 0.35f)
              lineTo(0f, halfH * 0.35f)
              lineTo(halfW * 0.25f, -halfH * 0.35f)
              lineTo(halfW * 0.55f, 0f)
            }
            drawPath(innerPath, accentColor, style = thinStroke)
          }
        }
        else -> {
          drawDefaultChipBox(def, cellPx, strokeColor, accentColor, stroke, comp)
        }
      }
    }
  }

  private fun DrawScope.drawLogicGateShape(
    cellPx: Float,
    strokeColor: Color,
    accentColor: Color,
    stroke: Stroke,
    isOr: Boolean,
    isXor: Boolean,
    negated: Boolean,
  ) {
    val sw = stroke.width
    drawLine(strokeColor, Offset(-2f * cellPx, -1f * cellPx), Offset(-0.9f * cellPx, -1f * cellPx), sw)
    drawLine(strokeColor, Offset(-2f * cellPx, 1f * cellPx), Offset(-0.9f * cellPx, 1f * cellPx), sw)
    val path = Path().apply {
      if (!isOr) {
        moveTo(-0.9f * cellPx, -1.25f * cellPx)
        lineTo(0.1f * cellPx, -1.25f * cellPx)
        cubicTo(1.2f * cellPx, -1.25f * cellPx, 1.2f * cellPx, 1.25f * cellPx, 0.1f * cellPx, 1.25f * cellPx)
        lineTo(-0.9f * cellPx, 1.25f * cellPx)
        close()
      } else {
        moveTo(-1.0f * cellPx, -1.25f * cellPx)
        quadraticTo(0.4f * cellPx, -1.2f * cellPx, 1.15f * cellPx, 0f)
        quadraticTo(0.4f * cellPx, 1.2f * cellPx, -1.0f * cellPx, 1.25f * cellPx)
        quadraticTo(-0.45f * cellPx, 0f, -1.0f * cellPx, -1.25f * cellPx)
        close()
      }
    }
    drawPath(path, accentColor.copy(alpha = 0.08f))
    drawPath(path, strokeColor, style = stroke)
    if (isXor) {
      val extra = Path().apply {
        moveTo(-1.3f * cellPx, -1.25f * cellPx)
        quadraticTo(-0.75f * cellPx, 0f, -1.3f * cellPx, 1.25f * cellPx)
      }
      drawPath(extra, strokeColor, style = stroke)
    }
    val outStart = if (isOr) 1.15f * cellPx else 0.95f * cellPx
    if (negated) {
      drawCircle(strokeColor, radius = cellPx * 0.2f, center = Offset(outStart + cellPx * 0.2f, 0f), style = stroke)
      drawLine(strokeColor, Offset(outStart + cellPx * 0.4f, 0f), Offset(2f * cellPx, 0f), sw)
    } else {
      drawLine(strokeColor, Offset(outStart, 0f), Offset(2f * cellPx, 0f), sw)
    }
  }

  private fun DrawScope.drawDefaultChipBox(
    def: ComponentDefinition,
    cellPx: Float,
    strokeColor: Color,
    accentColor: Color,
    stroke: Stroke,
    comp: PlacedComponent,
  ) {
    val halfW = (def.widthUnits * 0.5f - 0.55f).coerceAtLeast(0.45f) * cellPx
    val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.45f) * cellPx
    drawRoundRect(
      color = accentColor.copy(alpha = 0.1f),
      topLeft = Offset(-halfW, -halfH),
      size = Size(halfW * 2f, halfH * 2f),
      cornerRadius = CornerRadius(cellPx * 0.22f),
    )
    drawRoundRect(
      color = strokeColor,
      topLeft = Offset(-halfW, -halfH),
      size = Size(halfW * 2f, halfH * 2f),
      cornerRadius = CornerRadius(cellPx * 0.22f),
      style = stroke,
    )
    // Pin stubs to box edge
    for (pin in def.pins) {
      val px = pin.offsetX * cellPx
      val py = pin.offsetY * cellPx
      val edgeX = px.coerceIn(-halfW, halfW)
      val edgeY = py.coerceIn(-halfH, halfH)
      drawLine(strokeColor, Offset(px, py), Offset(edgeX, edgeY), stroke.width * 0.9f)
    }
  }

  fun computePreviewTransform(
    def: ComponentDefinition,
    canvasWidth: Float,
    canvasHeight: Float,
    maxCellPx: Float = Float.MAX_VALUE,
  ): Triple<Float, Float, Float> {
    if (canvasWidth <= 0f || canvasHeight <= 0f || !canvasWidth.isFinite() || !canvasHeight.isFinite()) {
      return Triple(6f.coerceAtMost(maxCellPx.coerceAtLeast(1f)), 0f, 0f)
    }
    val minX = minOf(-def.widthUnits * 0.5f, def.pins.minOfOrNull { it.offsetX } ?: 0f) - 0.55f
    val maxX = maxOf(def.widthUnits * 0.5f, def.pins.maxOfOrNull { it.offsetX } ?: 0f) + 0.55f
    val minY = minOf(-def.heightUnits * 0.5f, def.pins.minOfOrNull { it.offsetY } ?: 0f) - 0.55f
    val maxY = maxOf(def.heightUnits * 0.5f, def.pins.maxOfOrNull { it.offsetY } ?: 0f) + 0.55f
    val spanX = (maxX - minX).coerceAtLeast(2.6f)
    val spanY = (maxY - minY).coerceAtLeast(2.6f)
    val safeMax = maxCellPx.coerceAtLeast(1f)
    val cellPx = minOf(canvasWidth / spanX, canvasHeight / spanY).coerceIn(6f.coerceAtMost(safeMax), safeMax)
    val midX = (minX + maxX) * 0.5f
    val midY = (minY + maxY) * 0.5f
    return Triple(cellPx, canvasWidth * 0.5f - midX * cellPx, canvasHeight * 0.5f - midY * cellPx)
  }

  fun ledPaintColor(colorName: String): Color =
    when (colorName.lowercase(Locale.ROOT)) {
      "green" -> Color(0xFF22C55E)
      "blue" -> Color(0xFF3B82F6)
      "yellow", "amber" -> Color(0xFFFBBF24)
      "white" -> Color(0xFFF8FAFC)
      "cyan" -> Color(0xFF06B6D4)
      else -> Color(0xFFEF4444)
    }
}
