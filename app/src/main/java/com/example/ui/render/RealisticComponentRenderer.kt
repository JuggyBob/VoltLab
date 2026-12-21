package com.example.ui.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.ComponentDefinition
import com.example.model.ComponentRuntimeState
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object RealisticComponentRenderer {
  private val colorDigits =
    listOf(
      Color(0xFF111827), // 0 Black
      Color(0xFF78350F), // 1 Brown
      Color(0xFFDC2626), // 2 Red
      Color(0xFFF97316), // 3 Orange
      Color(0xFFEAB308), // 4 Yellow
      Color(0xFF16A34A), // 5 Green
      Color(0xFF2563EB), // 6 Blue
      Color(0xFF7C3AED), // 7 Violet
      Color(0xFF6B7280), // 8 Gray
      Color(0xFFF9FAFB), // 9 White
    )

  fun resistorBands(ohms: Double, tolerance: String): List<Color> {
    if (!ohms.isFinite() || ohms <= 0.0) {
      val neutral = Color(0xFF94A3B8)
      return listOf(neutral, neutral, neutral, neutral)
    }
    val rawExp = floor(log10(ohms)).toInt() - 1
    var exp = rawExp.coerceIn(-3, 9)
    var scaled = (ohms / 10.0.pow(exp.toDouble())).roundToInt()
    if (scaled >= 100 && exp < 9) {
      exp += 1
      scaled = 10
    } else {
      scaled = scaled.coerceIn(0, 99)
    }
    val d1 = (scaled / 10).coerceIn(0, 9)
    val d2 = (scaled % 10).coerceIn(0, 9)
    val multColor =
      when (exp) {
        in 0..9 -> colorDigits[exp]
        -1 -> Color(0xFFD4AF37) // Gold (×0.1)
        -2 -> Color(0xFFC0C0C0) // Silver (×0.01)
        -3 -> Color(0xFFEC4899) // Pink (×0.001)
        else -> Color(0xFF94A3B8)
      }
    val tolColor =
      when (tolerance) {
        "1%" -> colorDigits[1]
        "2%" -> colorDigits[2]
        "5%" -> Color(0xFFD4AF37)
        "10%" -> Color(0xFFC0C0C0)
        else -> Color(0xFFD4AF37)
      }
    return listOf(colorDigits[d1], colorDigits[d2], multColor, tolColor)
  }

  fun DrawScope.drawRealisticComponent(
    comp: PlacedComponent,
    def: ComponentDefinition,
    cellPx: Float,
    strokeColor: Color,
    accentColor: Color,
    runtime: ComponentRuntimeState?,
    animPhase: Float,
  ) {
    val leadW = (cellPx * 0.11f).coerceIn(2f, 5f)
    val metallicLead = Color(0xFFCBD5E1)
    val darkLeadStroke = Color(0xFF475569)

    withTransform({
      rotate(comp.rotationDeg.toFloat(), pivot = Offset.Zero)
      if (comp.mirrored) scale(-1f, 1f, pivot = Offset.Zero)
    }) {
      when (comp.typeId) {
        "resistor", "ferrite_bead" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          val bodyColor = if (comp.typeId == "ferrite_bead") Color(0xFF334155) else Color(0xFFE7C697)
          drawRoundRect(
            color = bodyColor,
            topLeft = Offset(-1.05f * cellPx, -0.42f * cellPx),
            size = Size(2.1f * cellPx, 0.84f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.28f),
          )
          if (comp.typeId == "resistor") {
            val r = UnitFormatter.getDouble(def, comp.params, "resistance")
            val tol = UnitFormatter.getString(def, comp.params, "tolerance")
            val bands = resistorBands(r, tol)
            val xs = listOf(-0.65f, -0.3f, 0.05f, 0.55f)
            bands.forEachIndexed { idx, col ->
              val bx = xs[idx] * cellPx
              drawRect(
                color = col,
                topLeft = Offset(bx, -0.42f * cellPx),
                size = Size(cellPx * 0.16f, 0.84f * cellPx),
              )
            }
          } else {
            drawRect(Color(0xFF94A3B8), Offset(-0.9f * cellPx, -0.42f * cellPx), Size(0.18f * cellPx, 0.84f * cellPx))
            drawRect(Color(0xFF94A3B8), Offset(0.72f * cellPx, -0.42f * cellPx), Size(0.18f * cellPx, 0.84f * cellPx))
          }
          drawRoundRect(
            color = darkLeadStroke.copy(alpha = 0.5f),
            topLeft = Offset(-1.05f * cellPx, -0.42f * cellPx),
            size = Size(2.1f * cellPx, 0.84f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.28f),
            style = Stroke(width = 1.5f),
          )
        }
        "variable_resistor" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(
            color = Color(0xFF0369A1),
            topLeft = Offset(-1.05f * cellPx, -0.52f * cellPx),
            size = Size(2.1f * cellPx, 1.04f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.2f),
          )
          drawCircle(Color(0xFFE2E8F0), radius = 0.36f * cellPx, center = Offset.Zero)
          val ratio = UnitFormatter.getDouble(def, comp.params, "wiperPos").takeIf { it.isFinite() }?.toFloat()?.coerceIn(0.01f, 0.99f) ?: 0.5f
          val ang = Math.toRadians((135f + 270f * ratio).toDouble()).toFloat()
          drawLine(
            Color(0xFF334155),
            Offset.Zero,
            Offset(cos(ang) * 0.28f * cellPx, sin(ang) * 0.28f * cellPx),
            strokeWidth = (cellPx * 0.12f).coerceAtLeast(1.8f),
            cap = StrokeCap.Round,
          )
        }
        "potentiometer", "trimmer" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.9f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(0.9f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawLine(Color(0xFFFBBF24), Offset(0f, -2f * cellPx), Offset(0f, -0.9f * cellPx), leadW)
          val housingColor = if (comp.typeId == "trimmer") Color(0xFF1D4ED8) else Color(0xFF334155)
          drawRoundRect(
            color = housingColor,
            topLeft = Offset(-1.05f * cellPx, -0.9f * cellPx),
            size = Size(2.1f * cellPx, 1.8f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.28f),
          )
          drawRoundRect(
            color = Color.White.copy(alpha = 0.2f),
            topLeft = Offset(-1.05f * cellPx, -0.9f * cellPx),
            size = Size(2.1f * cellPx, 1.8f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.28f),
            style = Stroke(width = 1.4f),
          )
          val knobR = 0.62f * cellPx
          drawCircle(if (comp.typeId == "trimmer") Color(0xFFFACC15) else Color(0xFF94A3B8), radius = knobR, center = Offset.Zero)
          drawCircle(Color(0xFF1E293B), radius = knobR * 0.72f, center = Offset.Zero)
          val wiperFrac = UnitFormatter.getDouble(def, comp.params, "wiperPos").takeIf { it.isFinite() }?.toFloat()?.coerceIn(0.01f, 0.99f) ?: 0.5f
          val ang = Math.toRadians((135f + 270f * wiperFrac).toDouble()).toFloat()
          drawLine(
            Color(0xFFF8FAFC),
            Offset.Zero,
            Offset(cos(ang) * knobR * 0.68f, sin(ang) * knobR * 0.68f),
            strokeWidth = (cellPx * 0.14f).coerceAtLeast(2f),
            cap = StrokeCap.Round,
          )
        }
        "thermistor_ntc", "thermistor_ptc", "ldr" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          when (comp.typeId) {
            "ldr" -> {
              drawCircle(Color(0xFFEA580C), radius = 0.78f * cellPx, center = Offset.Zero)
              drawCircle(Color(0xFFFDBA74), radius = 0.64f * cellPx, center = Offset.Zero)
              val track =
                androidx.compose.ui.graphics.Path().apply {
                  moveTo(-0.42f * cellPx, -0.25f * cellPx)
                  lineTo(0.42f * cellPx, -0.25f * cellPx)
                  lineTo(-0.42f * cellPx, 0f)
                  lineTo(0.42f * cellPx, 0f)
                  lineTo(-0.42f * cellPx, 0.25f * cellPx)
                  lineTo(0.42f * cellPx, 0.25f * cellPx)
                }
              drawPath(track, Color(0xFF991B1B), style = Stroke(width = (cellPx * 0.1f).coerceAtLeast(1.6f), cap = StrokeCap.Round))
            }
            "thermistor_ptc" -> {
              drawCircle(Color(0xFFB91C1C), radius = 0.7f * cellPx, center = Offset.Zero)
              drawCircle(Color.White.copy(alpha = 0.22f), radius = 0.22f * cellPx, center = Offset(-0.22f * cellPx, -0.22f * cellPx))
              drawCircle(Color(0xFF7F1D1D), radius = 0.7f * cellPx, center = Offset.Zero, style = Stroke(1.5f))
            }
            else -> {
              drawCircle(Color(0xFF065F46), radius = 0.66f * cellPx, center = Offset.Zero)
              drawCircle(Color.White.copy(alpha = 0.25f), radius = 0.2f * cellPx, center = Offset(-0.2f * cellPx, -0.2f * cellPx))
              drawCircle(Color(0xFF064E3B), radius = 0.66f * cellPx, center = Offset.Zero, style = Stroke(1.5f))
            }
          }
        }
        "capacitor_electrolytic" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          // Cylindrical insulated sleeve
          drawRoundRect(
            color = Color(0xFF1E40AF),
            topLeft = Offset(-1.0f * cellPx, -0.72f * cellPx),
            size = Size(2.0f * cellPx, 1.44f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.3f),
          )
          // Top metallic crimp rim on anode end
          drawRoundRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(-1.0f * cellPx, -0.72f * cellPx),
            size = Size(0.26f * cellPx, 1.44f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.15f),
          )
          // Cathode silver band with minus ticks
          drawRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(0.32f * cellPx, -0.72f * cellPx),
            size = Size(0.38f * cellPx, 1.44f * cellPx),
          )
          drawLine(Color(0xFF1E293B), Offset(0.41f * cellPx, -0.35f * cellPx), Offset(0.61f * cellPx, -0.35f * cellPx), (cellPx * 0.08f).coerceAtLeast(1.4f))
          drawLine(Color(0xFF1E293B), Offset(0.41f * cellPx, 0.35f * cellPx), Offset(0.61f * cellPx, 0.35f * cellPx), (cellPx * 0.08f).coerceAtLeast(1.4f))
          // Subtle specular highlight
          drawLine(
            Color.White.copy(alpha = 0.28f),
            Offset(-0.62f * cellPx, -0.45f * cellPx),
            Offset(0.22f * cellPx, -0.45f * cellPx),
            (cellPx * 0.1f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round,
          )
          drawRoundRect(
            color = Color(0xFF0F172A).copy(alpha = 0.45f),
            topLeft = Offset(-1.0f * cellPx, -0.72f * cellPx),
            size = Size(2.0f * cellPx, 1.44f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.3f),
            style = Stroke(1.5f),
          )
        }
        "capacitor_film" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          // Iconic rectangular polypropylene/MKT box capacitor
          drawRoundRect(
            color = Color(0xFFFACC15),
            topLeft = Offset(-0.98f * cellPx, -0.68f * cellPx),
            size = Size(1.96f * cellPx, 1.36f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.12f),
          )
          drawRect(
            color = Color(0xFFFEF08A),
            topLeft = Offset(-0.88f * cellPx, -0.58f * cellPx),
            size = Size(1.76f * cellPx, 0.24f * cellPx),
          )
          drawLine(
            Color(0xFF854D0E),
            Offset(-0.62f * cellPx, 0.15f * cellPx),
            Offset(0.62f * cellPx, 0.15f * cellPx),
            (cellPx * 0.08f).coerceAtLeast(1.5f),
          )
          drawRoundRect(
            color = Color(0xFFA16207),
            topLeft = Offset(-0.98f * cellPx, -0.68f * cellPx),
            size = Size(1.96f * cellPx, 1.36f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.12f),
            style = Stroke(1.5f),
          )
        }
        "capacitor_variable" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(
            color = Color(0xFF64748B),
            topLeft = Offset(-0.82f * cellPx, -0.82f * cellPx),
            size = Size(1.64f * cellPx, 1.64f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.28f),
          )
          drawCircle(Color(0xFFF1F5F9), radius = 0.56f * cellPx, center = Offset.Zero)
          // Interleaved rotor vanes semi-arc & slotted screw
          drawArc(
            color = Color(0xFFD97706),
            startAngle = -60f,
            sweepAngle = 150f,
            useCenter = true,
            topLeft = Offset(-0.46f * cellPx, -0.46f * cellPx),
            size = Size(0.92f * cellPx, 0.92f * cellPx),
          )
          drawLine(Color(0xFF334155), Offset(-0.32f * cellPx, 0f), Offset(0.32f * cellPx, 0f), (cellPx * 0.1f).coerceAtLeast(1.6f))
          drawLine(Color(0xFF334155), Offset(0f, -0.32f * cellPx), Offset(0f, 0.32f * cellPx), (cellPx * 0.1f).coerceAtLeast(1.6f))
        }
        "capacitor", "capacitor_ceramic" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          val body = if (comp.typeId == "capacitor_ceramic") Color(0xFFD97706) else Color(0xFFEA580C)
          val rim = if (comp.typeId == "capacitor_ceramic") Color(0xFF92400E) else Color(0xFF9A3412)
          drawCircle(body, radius = 0.72f * cellPx, center = Offset.Zero)
          // Gloss highlight & ceramic shoulder band
          drawCircle(Color(0xFFFED7AA).copy(alpha = 0.42f), radius = 0.24f * cellPx, center = Offset(-0.22f * cellPx, -0.24f * cellPx))
          drawLine(
            Color.Black.copy(alpha = 0.35f),
            Offset(-0.36f * cellPx, 0.26f * cellPx),
            Offset(0.36f * cellPx, 0.26f * cellPx),
            (cellPx * 0.08f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round,
          )
          drawCircle(rim, radius = 0.72f * cellPx, center = Offset.Zero, style = Stroke(1.6f))
        }
        "inductor" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          for (i in -2..1) {
            drawRoundRect(
              color = Color(0xFFB45309),
              topLeft = Offset((i * 0.5f + 0.05f) * cellPx, -0.5f * cellPx),
              size = Size(0.42f * cellPx, 1.0f * cellPx),
              cornerRadius = CornerRadius(cellPx * 0.2f),
            )
            drawLine(
              Color(0xFFFDE68A).copy(alpha = 0.4f),
              Offset((i * 0.5f + 0.16f) * cellPx, -0.35f * cellPx),
              Offset((i * 0.5f + 0.16f) * cellPx, 0.35f * cellPx),
              strokeWidth = 1.4f,
            )
          }
        }
        "fuse", "circuit_breaker" -> {
          val blown = runtime?.blown ?: UnitFormatter.getBool(def, comp.params, "blown")
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          if (comp.typeId == "fuse") {
            drawRect(
              color = Color(0xFFE0F2FE).copy(alpha = 0.35f),
              topLeft = Offset(-0.7f * cellPx, -0.38f * cellPx),
              size = Size(1.4f * cellPx, 0.76f * cellPx),
            )
            drawRoundRect(Color(0xFF94A3B8), Offset(-1.08f * cellPx, -0.44f * cellPx), Size(0.44f * cellPx, 0.88f * cellPx), CornerRadius(cellPx * 0.1f))
            drawRoundRect(Color(0xFF94A3B8), Offset(0.64f * cellPx, -0.44f * cellPx), Size(0.44f * cellPx, 0.88f * cellPx), CornerRadius(cellPx * 0.1f))
            if (!blown) {
              drawLine(Color(0xFFF59E0B), Offset(-0.64f * cellPx, 0f), Offset(0.64f * cellPx, 0f), (cellPx * 0.09f).coerceAtLeast(1.8f))
            } else {
              drawLine(Color(0xFFEF4444), Offset(-0.64f * cellPx, 0f), Offset(-0.18f * cellPx, -0.18f * cellPx), (cellPx * 0.09f).coerceAtLeast(1.8f))
              drawLine(Color(0xFFEF4444), Offset(0.18f * cellPx, 0.18f * cellPx), Offset(0.64f * cellPx, 0f), (cellPx * 0.09f).coerceAtLeast(1.8f))
            }
          } else {
            drawRoundRect(Color(0xFF1E293B), Offset(-1.05f * cellPx, -0.62f * cellPx), Size(2.1f * cellPx, 1.24f * cellPx), CornerRadius(cellPx * 0.18f))
            drawRoundRect(
              color = if (blown) Color(0xFFEF4444) else Color(0xFF22C55E),
              topLeft = Offset(if (blown) 0.05f * cellPx else -0.55f * cellPx, -0.35f * cellPx),
              size = Size(0.55f * cellPx, 0.7f * cellPx),
              cornerRadius = CornerRadius(cellPx * 0.12f),
            )
          }
        }
        "diode", "rectifier_diode", "schottky_diode", "zener_diode", "photodiode" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          when (comp.typeId) {
            "zener_diode" -> {
              drawRoundRect(Color(0xFFEA580C), Offset(-0.85f * cellPx, -0.44f * cellPx), Size(1.7f * cellPx, 0.88f * cellPx), CornerRadius(cellPx * 0.16f))
              drawRect(Color(0xFF0F172A), Offset(0.32f * cellPx, -0.44f * cellPx), Size(0.28f * cellPx, 0.88f * cellPx))
              drawRoundRect(darkLeadStroke, Offset(-0.85f * cellPx, -0.44f * cellPx), Size(1.7f * cellPx, 0.88f * cellPx), CornerRadius(cellPx * 0.16f), style = Stroke(1.4f))
            }
            "photodiode" -> {
              drawRoundRect(Color(0xFF1E293B), Offset(-0.85f * cellPx, -0.55f * cellPx), Size(1.7f * cellPx, 1.1f * cellPx), CornerRadius(cellPx * 0.2f))
              drawCircle(Color(0xFF60A5FA).copy(alpha = 0.75f), radius = 0.36f * cellPx, center = Offset.Zero)
              drawCircle(Color.White.copy(alpha = 0.55f), radius = 0.14f * cellPx, center = Offset(-0.12f * cellPx, -0.12f * cellPx))
              drawRoundRect(darkLeadStroke, Offset(-0.85f * cellPx, -0.55f * cellPx), Size(1.7f * cellPx, 1.1f * cellPx), CornerRadius(cellPx * 0.2f), style = Stroke(1.4f))
            }
            else -> {
              drawRoundRect(Color(0xFF1E293B), Offset(-0.85f * cellPx, -0.48f * cellPx), Size(1.7f * cellPx, 0.96f * cellPx), CornerRadius(cellPx * 0.16f))
              val bandColor = if (comp.typeId == "schottky_diode") Color(0xFFF59E0B) else Color(0xFFE2E8F0)
              drawRect(bandColor, Offset(0.35f * cellPx, -0.48f * cellPx), Size(0.26f * cellPx, 0.96f * cellPx))
              drawRoundRect(darkLeadStroke, Offset(-0.85f * cellPx, -0.48f * cellPx), Size(1.7f * cellPx, 0.96f * cellPx), CornerRadius(cellPx * 0.16f), style = Stroke(1.4f))
            }
          }
        }
        "led" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          val ledColor = SchematicSymbolRenderer.ledPaintColor(UnitFormatter.getString(def, comp.params, "color"))
          val illum = runtime?.illumination?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          if (illum > 0.04f) {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(ledColor.copy(alpha = (0.85f * illum).coerceIn(0f, 1f)), ledColor.copy(alpha = 0f)),
                  center = Offset.Zero,
                  radius = 1.6f * cellPx,
                ),
              radius = 1.6f * cellPx,
              center = Offset.Zero,
            )
          }
          drawCircle(
            color = ledColor.copy(alpha = (0.42f + 0.58f * illum).coerceIn(0.38f, 1f)),
            radius = 0.74f * cellPx,
            center = Offset.Zero,
          )
          drawCircle(Color.White.copy(alpha = 0.45f), radius = 0.22f * cellPx, center = Offset(-0.22f * cellPx, -0.22f * cellPx))
          drawCircle(ledColor, radius = 0.74f * cellPx, center = Offset.Zero, style = Stroke(2f))
        }
        "npn_bjt", "pnp_bjt" -> {
          // Pins: (-2,0), (1,-2), (1,2) -> draw TO-92 package with clean leads
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.3f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, -2f * cellPx), Offset(0.4f * cellPx, -0.55f * cellPx), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, 2f * cellPx), Offset(0.4f * cellPx, 0.55f * cellPx), leadW)
          drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(-0.65f * cellPx, -0.85f * cellPx),
            size = Size(1.35f * cellPx, 1.7f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.5f),
          )
          val badgeCol = if (comp.typeId == "npn_bjt") Color(0xFF38BDF8) else Color(0xFFF472B6)
          drawCircle(badgeCol, radius = 0.2f * cellPx, center = Offset(-0.15f * cellPx, 0f))
          drawRoundRect(darkLeadStroke, Offset(-0.65f * cellPx, -0.85f * cellPx), Size(1.35f * cellPx, 1.7f * cellPx), CornerRadius(cellPx * 0.5f), style = Stroke(1.4f))
        }
        "nmos", "pmos", "jfet_n", "igbt" -> {
          // Pins: (-2,0), (1,-2), (1,2) -> TO-220 heatsink tab + black epoxy body
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.55f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, -2f * cellPx), Offset(0.45f * cellPx, -0.7f * cellPx), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, 2f * cellPx), Offset(0.45f * cellPx, 0.7f * cellPx), leadW)
          // Silver TO-220 tab with mounting hole
          drawRoundRect(Color(0xFF94A3B8), Offset(-0.75f * cellPx, -1.05f * cellPx), Size(1.5f * cellPx, 0.7f * cellPx), CornerRadius(cellPx * 0.14f))
          drawCircle(Color(0xFF334155), radius = 0.18f * cellPx, center = Offset(0f, -0.76f * cellPx))
          // Black epoxy package
          drawRoundRect(Color(0xFF0F172A), Offset(-0.75f * cellPx, -0.45f * cellPx), Size(1.5f * cellPx, 1.4f * cellPx), CornerRadius(cellPx * 0.12f))
        }
        "spst_switch", "toggle_switch" -> {
          val closed = runtime?.energized ?: UnitFormatter.getBool(def, comp.params, "closed")
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.85f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(0.85f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(Color(0xFF334155), Offset(-0.95f * cellPx, -0.55f * cellPx), Size(1.9f * cellPx, 1.1f * cellPx), CornerRadius(cellPx * 0.2f))
          drawCircle(Color(0xFFCBD5E1), radius = 0.28f * cellPx, center = Offset.Zero)
          val leverEnd = if (closed) Offset(0.75f * cellPx, -0.35f * cellPx) else Offset(-0.75f * cellPx, -0.65f * cellPx)
          drawLine(Color(0xFFE2E8F0), Offset.Zero, leverEnd, (cellPx * 0.18f).coerceAtLeast(3f), cap = StrokeCap.Round)
          drawCircle(if (closed) Color(0xFF22C55E) else Color(0xFFEF4444), radius = 0.16f * cellPx, center = leverEnd)
        }
        "push_button" -> {
          val closed = runtime?.energized ?: UnitFormatter.getBool(def, comp.params, "closed")
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.8f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(0.8f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(Color(0xFFE2E8F0), Offset(-0.8f * cellPx, -0.8f * cellPx), Size(1.6f * cellPx, 1.6f * cellPx), CornerRadius(cellPx * 0.22f))
          drawRoundRect(Color(0xFF334155), Offset(-0.62f * cellPx, -0.62f * cellPx), Size(1.24f * cellPx, 1.24f * cellPx), CornerRadius(cellPx * 0.14f))
          drawCircle(if (closed) Color(0xFFEF4444) else Color(0xFFDC2626), radius = if (closed) 0.42f * cellPx else 0.48f * cellPx, center = Offset.Zero)
          drawCircle(Color.White.copy(alpha = 0.35f), radius = 0.14f * cellPx, center = Offset(-0.14f * cellPx, -0.14f * cellPx))
        }
        "relay_spdt" -> {
          val halfW = (def.widthUnits * 0.5f - 0.35f).coerceAtLeast(0.55f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.3f).coerceAtLeast(0.55f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF0284C7), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.22f))
          // Internal coil & contact indicator
          drawRoundRect(Color(0xFFB45309), Offset(-halfW * 0.65f, -halfH * 0.45f), Size(halfW * 0.5f, halfH * 0.9f), CornerRadius(cellPx * 0.12f))
          val active = runtime?.energized == true
          drawCircle(if (active) Color(0xFF22C55E) else Color(0xFF94A3B8), radius = 0.24f * cellPx, center = Offset(halfW * 0.4f, 0f))
        }
        "lamp" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          val illum = runtime?.illumination?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          if (illum > 0.04f) {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(Color(0xFFFDE047).copy(alpha = (0.85f * illum).coerceIn(0f, 1f)), Color.Transparent),
                  center = Offset.Zero,
                  radius = 1.8f * cellPx,
                ),
              radius = 1.8f * cellPx,
              center = Offset.Zero,
            )
          }
          drawCircle(Color(0xFFFEF3C7).copy(alpha = (0.25f + 0.7f * illum).coerceIn(0.25f, 1f)), radius = 0.88f * cellPx, center = Offset.Zero)
          drawCircle(Color(0xFF94A3B8), radius = 0.88f * cellPx, center = Offset.Zero, style = Stroke(2f))
          // Inner glowing filament arc centered cleanly at Offset.Zero
          val filColor = if (illum > 0.15f) Color(0xFFF59E0B) else Color(0xFF64748B)
          drawLine(filColor, Offset(-0.42f * cellPx, 0.2f * cellPx), Offset(-0.18f * cellPx, -0.22f * cellPx), (cellPx * 0.08f).coerceAtLeast(1.4f), StrokeCap.Round)
          drawLine(filColor, Offset(-0.18f * cellPx, -0.22f * cellPx), Offset(0.18f * cellPx, -0.22f * cellPx), (cellPx * 0.08f).coerceAtLeast(1.4f), StrokeCap.Round)
          drawLine(filColor, Offset(0.18f * cellPx, -0.22f * cellPx), Offset(0.42f * cellPx, 0.2f * cellPx), (cellPx * 0.08f).coerceAtLeast(1.4f), StrokeCap.Round)
        }
        "buzzer", "speaker", "microphone" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          if (comp.typeId == "microphone") {
            drawCircle(Color(0xFF94A3B8), radius = 0.85f * cellPx, center = Offset.Zero)
            drawCircle(Color(0xFF1E293B), radius = 0.62f * cellPx, center = Offset.Zero)
          } else {
            drawCircle(Color(0xFF1E293B), radius = 0.92f * cellPx, center = Offset.Zero)
            drawCircle(Color(0xFF475569), radius = 0.56f * cellPx, center = Offset.Zero, style = Stroke(1.6f))
            drawCircle(if (runtime?.energized == true) accentColor else Color(0xFFCBD5E1), radius = 0.22f * cellPx, center = Offset.Zero)
          }
        }
        "battery", "battery_pack" -> {
          drawLine(metallicLead, Offset(0f, -2f * cellPx), Offset(0f, 2f * cellPx), leadW)
          drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(-0.95f * cellPx, -1.45f * cellPx),
            size = Size(1.9f * cellPx, 2.9f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.22f),
          )
          // Copper/Amber top cap
          drawRoundRect(
            color = Color(0xFFD97706),
            topLeft = Offset(-0.95f * cellPx, -1.45f * cellPx),
            size = Size(1.9f * cellPx, 0.75f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.22f),
          )
          // + terminal stud
          drawRect(Color(0xFFCBD5E1), Offset(-0.25f * cellPx, -1.72f * cellPx), Size(0.5f * cellPx, 0.3f * cellPx))
        }
        "dc_voltage_source" -> {
          drawLine(metallicLead, Offset(0f, -2f * cellPx), Offset(0f, 2f * cellPx), leadW)
          drawRoundRect(Color(0xFF1E293B), Offset(-1.0f * cellPx, -1.3f * cellPx), Size(2.0f * cellPx, 2.6f * cellPx), CornerRadius(cellPx * 0.22f))
          drawRoundRect(Color(0xFF0F172A), Offset(-0.72f * cellPx, -0.75f * cellPx), Size(1.44f * cellPx, 0.9f * cellPx), CornerRadius(cellPx * 0.12f))
          drawCircle(Color(0xFFEF4444), radius = 0.22f * cellPx, center = Offset(-0.42f * cellPx, 0.65f * cellPx))
          drawCircle(Color(0xFF0F172A), radius = 0.22f * cellPx, center = Offset(0.42f * cellPx, 0.65f * cellPx))
          drawCircle(Color(0xFF94A3B8), radius = 0.22f * cellPx, center = Offset(0.42f * cellPx, 0.65f * cellPx), style = Stroke(1.4f))
        }
        "ground" -> {
          drawLine(metallicLead, Offset(0f, -1f * cellPx), Offset(0f, 0.1f * cellPx), leadW)
          drawRoundRect(
            color = Color(0xFF16A34A),
            topLeft = Offset(-0.72f * cellPx, 0.05f * cellPx),
            size = Size(1.44f * cellPx, 0.56f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.18f),
          )
          drawCircle(Color(0xFFFACC15), radius = 0.2f * cellPx, center = Offset(0f, 0.33f * cellPx))
        }
        "power_rail" -> {
          drawLine(Color(0xFFEF4444), Offset(0f, 1f * cellPx), Offset(0f, -0.25f * cellPx), leadW)
          drawCircle(Color(0xFFDC2626), radius = 0.48f * cellPx, center = Offset(0f, -0.45f * cellPx))
          drawCircle(Color(0xFFFCA5A5), radius = 0.18f * cellPx, center = Offset(0f, -0.45f * cellPx))
        }
        "arduino_uno", "arduino_nano", "arduino_mega", "esp32", "rpi_pico", "generic_mcu" -> {
          val pcbColor =
            when (comp.typeId) {
              "esp32" -> Color(0xFF1E293B)
              "rpi_pico" -> Color(0xFF065F46)
              "generic_mcu" -> Color(0xFF4338CA)
              else -> Color(0xFF0284C7) // Classic Arduino Teal-Blue
            }
          val halfW = (def.widthUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          drawRoundRect(
            color = pcbColor,
            topLeft = Offset(-halfW, -halfH),
            size = Size(halfW * 2f, halfH * 2f),
            cornerRadius = CornerRadius(cellPx * 0.28f),
          )
          // USB port at top
          drawRect(Color(0xFFCBD5E1), Offset(-0.55f * cellPx, -halfH - 0.1f * cellPx), Size(1.1f * cellPx, 0.7f * cellPx))
          // Main MCU black IC package
          drawRect(Color(0xFF0F172A), Offset(-0.75f * cellPx, -0.75f * cellPx), Size(1.5f * cellPx, 1.5f * cellPx))
          // Onboard LED indicator (D13)
          val ledOn = runtime?.logicHigh == true
          drawCircle(
            color = if (ledOn) Color(0xFFF59E0B) else Color(0xFF475569),
            radius = cellPx * 0.24f,
            center = Offset(halfW - 0.5f * cellPx, halfH - 0.55f * cellPx),
          )
          // Pin headers
          for (pin in def.pins) {
            drawCircle(Color(0xFFFACC15), radius = cellPx * 0.16f, center = Offset(pin.offsetX * cellPx, pin.offsetY * cellPx))
          }
        }
        "vreg_7805", "vreg_7905", "vreg_lm317" -> {
          val halfW = (def.widthUnits * 0.5f - 0.45f).coerceAtLeast(0.55f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.55f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF94A3B8), Offset(-halfW, -halfH - 0.35f * cellPx), Size(halfW * 2f, 0.55f * cellPx), CornerRadius(cellPx * 0.12f))
          drawCircle(Color(0xFF1E293B), radius = 0.2f * cellPx, center = Offset(0f, -halfH - 0.08f * cellPx))
          drawRoundRect(Color(0xFF0F172A), Offset(-halfW, -halfH * 0.65f), Size(halfW * 2f, halfH * 1.65f), CornerRadius(cellPx * 0.15f))
          if (comp.typeId == "vreg_7905") {
            drawRect(Color(0xFF38BDF8), Offset(-halfW * 0.85f, 0.12f * cellPx), Size(halfW * 1.7f, 0.22f * cellPx))
          }
        }
        "opamp", "comparator", "timer_555", "pwm_controller", "hbridge_driver",
        "adc_ic", "dac_ic", "counter_4bit", "shift_register", "mux_2to1", "demux_1to2",
        "decoder_2to4", "encoder_4to2", "flipflop_d", "flipflop_jk", "latch_sr",
        "optocoupler", "bridge_rectifier", "ina_amp", "schmitt_inverter" -> {
          val halfW = (def.widthUnits * 0.5f - 0.5f).coerceAtLeast(0.55f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.32f).coerceAtLeast(0.55f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF1E293B), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.16f))
          drawRoundRect(Color(0xFF475569), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.16f), style = Stroke(1.3f))
          // Pin-1 notch & dot
          drawArc(
            color = Color(0xFF0F172A),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(-0.28f * cellPx, -halfH - 0.18f * cellPx),
            size = Size(0.56f * cellPx, 0.36f * cellPx),
          )
          drawCircle(Color(0xFFE2E8F0), radius = 0.16f * cellPx, center = Offset(-halfW + 0.35f * cellPx, -halfH + 0.35f * cellPx))
          if (comp.typeId == "ina_amp" || comp.typeId == "schmitt_inverter") {
            val band = if (comp.typeId == "ina_amp") Color(0xFF0EA5E9) else Color(0xFF22D3EE)
            drawRect(band.copy(alpha = 0.7f), Offset(-halfW * 0.5f, -0.14f * cellPx), Size(halfW, 0.28f * cellPx))
          }
        }
        "voltmeter", "ammeter", "ohmmeter", "multimeter", "wattmeter",
        "oscilloscope", "logic_analyzer", "frequency_counter" -> {
          val halfW = (def.widthUnits * 0.5f - 0.45f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          val bezelColor = if (comp.typeId == "multimeter") Color(0xFFD97706) else Color(0xFF334155)
          drawRoundRect(bezelColor, Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.25f))
          drawRoundRect(
            Color(0xFF0F172A),
            Offset(-halfW * 0.78f, -halfH * 0.65f),
            Size(halfW * 1.56f, halfH * 0.85f),
            CornerRadius(cellPx * 0.12f),
          )
          drawCircle(Color(0xFFEF4444), radius = 0.18f * cellPx, center = Offset(-halfW * 0.45f, halfH * 0.52f))
          drawCircle(Color(0xFF0F172A), radius = 0.18f * cellPx, center = Offset(halfW * 0.45f, halfH * 0.52f))
        }
        "terminal_block" -> {
          val halfW = (def.widthUnits * 0.5f - 0.72f).coerceAtLeast(0.55f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.3f).coerceAtLeast(0.55f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF16A34A), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.15f))
          drawCircle(Color(0xFFCBD5E1), radius = 0.24f * cellPx, center = Offset(-halfW * 0.38f, 0f))
          drawCircle(Color(0xFFCBD5E1), radius = 0.24f * cellPx, center = Offset(halfW * 0.38f, 0f))
        }
        "dc_motor", "servo_motor", "stepper_motor" -> {
          val halfW = (def.widthUnits * 0.5f - 0.45f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(
            color = if (comp.typeId == "servo_motor") Color(0xFF2563EB) else Color(0xFF64748B),
            topLeft = Offset(-halfW, -halfH),
            size = Size(halfW * 2f, halfH * 2f),
            cornerRadius = CornerRadius(cellPx * 0.3f),
          )
          val r = minOf(halfW, halfH) * 0.72f
          drawCircle(Color(0xFFE2E8F0), radius = r, center = Offset.Zero)
          val rpm = runtime?.speedRpm?.takeIf { it.isFinite() } ?: 0f
          val rawAngleDeg = runtime?.angleDeg?.takeIf { it.isFinite() } ?: 0f
          val angleRad =
            if (comp.typeId == "dc_motor") {
              if (runtime?.energized == true && abs(rpm) > 1f) {
                val turnsPerCycle = (abs(rpm) / 250f).roundToInt().coerceIn(1, 10)
                val dir = if (rpm >= 0f) 1f else -1f
                animPhase * turnsPerCycle * 2f * PI.toFloat() * dir
              } else {
                0f
              }
            } else {
              Math.toRadians(rawAngleDeg.toDouble()).toFloat()
            }
          drawLine(
            Color(0xFFF59E0B),
            Offset.Zero,
            Offset(cos(angleRad) * r * 0.82f, sin(angleRad) * r * 0.82f),
            strokeWidth = cellPx * 0.24f,
            cap = StrokeCap.Round,
          )
        }
        "seven_segment" -> {
          val halfW = (def.widthUnits * 0.5f - 0.45f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(-halfW, -halfH),
            size = Size(halfW * 2f, halfH * 2f),
            cornerRadius = CornerRadius(cellPx * 0.2f),
          )
          val mask = runtime?.sevenSegMask ?: 0
          val onColor = SchematicSymbolRenderer.ledPaintColor(UnitFormatter.getString(def, comp.params, "color"))
          val offColor = Color(0xFF1E293B)
          val segW = halfW * 0.6f
          val segH = halfH * 0.65f
          val thick = cellPx * 0.22f
          fun segCol(bit: Int) = if ((mask and (1 shl bit)) != 0) onColor else offColor
          drawLine(segCol(0), Offset(-segW, -segH), Offset(segW, -segH), thick, StrokeCap.Round)
          drawLine(segCol(1), Offset(segW, -segH), Offset(segW, 0f), thick, StrokeCap.Round)
          drawLine(segCol(2), Offset(segW, 0f), Offset(segW, segH), thick, StrokeCap.Round)
          drawLine(segCol(3), Offset(-segW, segH), Offset(segW, segH), thick, StrokeCap.Round)
          drawLine(segCol(4), Offset(-segW, 0f), Offset(-segW, segH), thick, StrokeCap.Round)
          drawLine(segCol(5), Offset(-segW, -segH), Offset(-segW, 0f), thick, StrokeCap.Round)
          drawLine(segCol(6), Offset(-segW, 0f), Offset(segW, 0f), thick, StrokeCap.Round)
        }
        "breadboard_mini" -> {
          val halfW = (def.widthUnits * 0.5f - 0.1f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.1f).coerceAtLeast(0.65f) * cellPx
          drawRoundRect(
            color = Color(0xFFF1F5F9),
            topLeft = Offset(-halfW, -halfH),
            size = Size(halfW * 2f, halfH * 2f),
            cornerRadius = CornerRadius(cellPx * 0.18f),
          )
          for (pin in def.pins) {
            drawRect(
              Color(0xFF1E293B),
              Offset(pin.offsetX * cellPx - 0.16f * cellPx, pin.offsetY * cellPx - 0.16f * cellPx),
              Size(0.32f * cellPx, 0.32f * cellPx),
            )
          }
        }
        "crystal" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          // HC-49S brushed silver quartz can
          drawRoundRect(
            color = Color(0xFF94A3B8),
            topLeft = Offset(-1.05f * cellPx, -0.62f * cellPx),
            size = Size(2.1f * cellPx, 1.24f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.32f),
          )
          drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(-0.92f * cellPx, -0.48f * cellPx),
            size = Size(1.84f * cellPx, 0.96f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.24f),
          )
          drawRect(Color(0xFF475569), Offset(-0.45f * cellPx, -0.14f * cellPx), Size(0.9f * cellPx, 0.28f * cellPx))
        }
        "transformer_ct" -> {
          val halfW = 1.25f * cellPx
          val halfH = 1.75f * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          // Iron E-core outer frame
          drawRoundRect(Color(0xFF475569), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.16f))
          // Copper windings bobbin + amber tape
          drawRoundRect(Color(0xFFB45309), Offset(-halfW * 0.65f, -halfH * 0.72f), Size(halfW * 1.3f, halfH * 1.44f), CornerRadius(cellPx * 0.14f))
          drawRect(Color(0xFFF59E0B), Offset(-halfW * 0.55f, -halfH * 0.45f), Size(halfW * 1.1f, halfH * 0.9f))
          drawRoundRect(Color(0xFF94A3B8), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.16f), style = Stroke(1.6f))
        }
        "tvs_diode" -> {
          val bidi = UnitFormatter.getBool(def, comp.params, "bidirectional")
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(Color(0xFF0F172A), Offset(-0.9f * cellPx, -0.5f * cellPx), Size(1.8f * cellPx, 1.0f * cellPx), CornerRadius(cellPx * 0.16f))
          drawRect(Color(0xFFE2E8F0), Offset(0.38f * cellPx, -0.5f * cellPx), Size(0.24f * cellPx, 1.0f * cellPx))
          if (bidi) {
            drawRect(Color(0xFFE2E8F0), Offset(-0.62f * cellPx, -0.5f * cellPx), Size(0.24f * cellPx, 1.0f * cellPx))
          }
          drawRoundRect(darkLeadStroke, Offset(-0.9f * cellPx, -0.5f * cellPx), Size(1.8f * cellPx, 1.0f * cellPx), CornerRadius(cellPx * 0.16f), style = Stroke(1.4f))
        }
        "varistor" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawCircle(Color(0xFF1D4ED8), radius = 0.78f * cellPx, center = Offset.Zero)
          drawCircle(Color(0xFF93C5FD).copy(alpha = 0.35f), radius = 0.25f * cellPx, center = Offset(-0.22f * cellPx, -0.22f * cellPx))
          drawCircle(Color(0xFF1E3A8A), radius = 0.78f * cellPx, center = Offset.Zero, style = Stroke(1.8f))
        }
        "polyfuse" -> {
          val tripped = runtime?.blown == true
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          if (tripped) {
            drawCircle(Color(0xFFEF4444).copy(alpha = 0.45f), radius = 1.05f * cellPx, center = Offset.Zero)
          }
          drawCircle(Color(0xFFD97706), radius = 0.74f * cellPx, center = Offset.Zero)
          drawCircle(if (tripped) Color(0xFFEF4444) else Color(0xFFFDE68A), radius = 0.34f * cellPx, center = Offset.Zero)
          drawCircle(Color(0xFF78350F), radius = 0.74f * cellPx, center = Offset.Zero, style = Stroke(1.6f))
        }
        "varactor_diode" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          drawRoundRect(Color(0xFF312E81), Offset(-0.85f * cellPx, -0.46f * cellPx), Size(1.7f * cellPx, 0.92f * cellPx), CornerRadius(cellPx * 0.16f))
          drawRect(Color(0xFFFBBF24), Offset(0.32f * cellPx, -0.46f * cellPx), Size(0.24f * cellPx, 0.92f * cellPx))
          drawRoundRect(darkLeadStroke, Offset(-0.85f * cellPx, -0.46f * cellPx), Size(1.7f * cellPx, 0.92f * cellPx), CornerRadius(cellPx * 0.16f), style = Stroke(1.4f))
        }
        "pjfet", "tl431" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.3f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, -2f * cellPx), Offset(0.4f * cellPx, -0.55f * cellPx), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, 2f * cellPx), Offset(0.4f * cellPx, 0.55f * cellPx), leadW)
          drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(-0.65f * cellPx, -0.85f * cellPx),
            size = Size(1.35f * cellPx, 1.7f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.5f),
          )
          val markCol = if (comp.typeId == "tl431") Color(0xFFFACC15) else Color(0xFF10B981)
          drawCircle(markCol, radius = 0.2f * cellPx, center = Offset(-0.15f * cellPx, 0f))
          drawRoundRect(darkLeadStroke, Offset(-0.65f * cellPx, -0.85f * cellPx), Size(1.35f * cellPx, 1.7f * cellPx), CornerRadius(cellPx * 0.5f), style = Stroke(1.4f))
        }
        "darlington_npn" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.55f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, -2f * cellPx), Offset(0.45f * cellPx, -0.7f * cellPx), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, 2f * cellPx), Offset(0.45f * cellPx, 0.7f * cellPx), leadW)
          drawRoundRect(Color(0xFF94A3B8), Offset(-0.75f * cellPx, -1.05f * cellPx), Size(1.5f * cellPx, 0.7f * cellPx), CornerRadius(cellPx * 0.14f))
          drawCircle(Color(0xFF334155), radius = 0.18f * cellPx, center = Offset(0f, -0.76f * cellPx))
          drawRoundRect(Color(0xFF0F172A), Offset(-0.75f * cellPx, -0.45f * cellPx), Size(1.5f * cellPx, 1.4f * cellPx), CornerRadius(cellPx * 0.12f))
          drawRect(Color(0xFFD97706), Offset(-0.62f * cellPx, 0.18f * cellPx), Size(1.24f * cellPx, 0.22f * cellPx))
        }
        "phototransistor" -> {
          drawLine(metallicLead, Offset(-2f * cellPx, 0f), Offset(-0.3f * cellPx, 0f), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, -2f * cellPx), Offset(0.4f * cellPx, -0.55f * cellPx), leadW)
          drawLine(metallicLead, Offset(1f * cellPx, 2f * cellPx), Offset(0.4f * cellPx, 0.55f * cellPx), leadW)
          drawRoundRect(
            color = Color(0xFF0EA5E9).copy(alpha = 0.65f),
            topLeft = Offset(-0.68f * cellPx, -0.88f * cellPx),
            size = Size(1.4f * cellPx, 1.76f * cellPx),
            cornerRadius = CornerRadius(cellPx * 0.55f),
          )
          drawCircle(Color.White.copy(alpha = 0.5f), radius = 0.22f * cellPx, center = Offset(-0.18f * cellPx, -0.25f * cellPx))
          drawRoundRect(Color(0xFF38BDF8), Offset(-0.68f * cellPx, -0.88f * cellPx), Size(1.4f * cellPx, 1.76f * cellPx), CornerRadius(cellPx * 0.55f), style = Stroke(1.5f))
        }
        "solar_cell" -> {
          drawLine(metallicLead, Offset(0f, -2f * cellPx), Offset(0f, 2f * cellPx), leadW)
          drawRoundRect(Color(0xFFCBD5E1), Offset(-1.25f * cellPx, -1.4f * cellPx), Size(2.5f * cellPx, 2.8f * cellPx), CornerRadius(cellPx * 0.16f))
          drawRoundRect(Color(0xFF1E3A8A), Offset(-1.1f * cellPx, -1.25f * cellPx), Size(2.2f * cellPx, 2.5f * cellPx), CornerRadius(cellPx * 0.1f))
          for (gx in listOf(-0.4f, 0.4f)) {
            drawLine(Color(0xFF93C5FD).copy(alpha = 0.65f), Offset(gx * cellPx, -1.2f * cellPx), Offset(gx * cellPx, 1.2f * cellPx), 1.3f)
          }
          for (gy in listOf(-0.45f, 0.45f)) {
            drawLine(Color(0xFF93C5FD).copy(alpha = 0.65f), Offset(-1.05f * cellPx, gy * cellPx), Offset(1.05f * cellPx, gy * cellPx), 1.3f)
          }
        }
        "vcvs", "vccs", "ccvs", "cccs" -> {
          val halfW = (def.widthUnits * 0.5f - 0.45f).coerceAtLeast(0.6f) * cellPx
          val halfH = (def.heightUnits * 0.5f - 0.35f).coerceAtLeast(0.6f) * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          val badge =
            when (comp.typeId) {
              "vcvs" -> Color(0xFF0EA5E9)
              "vccs" -> Color(0xFF10B981)
              "ccvs" -> Color(0xFFF59E0B)
              else -> Color(0xFF8B5CF6)
            }
          drawRoundRect(Color(0xFF1E293B), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.22f))
          drawRect(badge, Offset(-halfW + 2f, -halfH + 2f), Size(halfW * 2f - 4f, 0.34f * cellPx))
          drawCircle(badge.copy(alpha = 0.8f), radius = 0.38f * cellPx, center = Offset(0f, 0.15f * cellPx))
          drawRoundRect(Color(0xFF475569), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.22f), style = Stroke(1.4f))
        }
        "dip_switch_4" -> {
          val halfW = 1.15f * cellPx
          val halfH = 1.9f * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFFDC2626), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.18f))
          val ys = listOf(-2f, -1f, 1f, 2f)
          ys.forEachIndexed { idx, py ->
            val closed = UnitFormatter.getBool(def, comp.params, "sw${idx + 1}")
            val rowY = py * cellPx * 0.72f
            drawRoundRect(Color(0xFF7F1D1D), Offset(-0.72f * cellPx, rowY - 0.18f * cellPx), Size(1.44f * cellPx, 0.36f * cellPx), CornerRadius(cellPx * 0.08f))
            drawRoundRect(
              color = if (closed) Color(0xFFF8FAFC) else Color(0xFFCBD5E1),
              topLeft = Offset(if (closed) 0.15f * cellPx else -0.62f * cellPx, rowY - 0.14f * cellPx),
              size = Size(0.48f * cellPx, 0.28f * cellPx),
              cornerRadius = CornerRadius(cellPx * 0.06f),
            )
          }
        }
        "rotary_switch" -> {
          val halfW = 1.1f * cellPx
          val halfH = 1.85f * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF334155), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.26f))
          drawCircle(Color(0xFF94A3B8), radius = 0.88f * cellPx, center = Offset.Zero)
          drawCircle(Color(0xFF0F172A), radius = 0.62f * cellPx, center = Offset.Zero)
          val pos = UnitFormatter.getString(def, comp.params, "position").toIntOrNull()?.coerceIn(1, 4) ?: 1
          val targetY = listOf(-2f, -1f, 1f, 2f)[pos - 1]
          val ang = kotlin.math.atan2(targetY, 1.8f)
          drawLine(
            Color(0xFFFACC15),
            Offset.Zero,
            Offset(cos(ang) * 0.56f * cellPx, sin(ang) * 0.56f * cellPx),
            (cellPx * 0.14f).coerceAtLeast(2f),
            cap = StrokeCap.Round,
          )
        }
        "rgb_led" -> {
          val r = runtime?.redGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val g = runtime?.greenGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val b = runtime?.blueGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val maxC = maxOf(r, g, b)
          val lensColor =
            if (maxC > 0.04f) {
              Color((r / maxC).coerceIn(0f, 1f), (g / maxC).coerceIn(0f, 1f), (b / maxC).coerceIn(0f, 1f), 1f)
            } else {
              Color(0xFFE2E8F0)
            }
          drawLine(Color(0xFFEF4444), Offset(-2f * cellPx, -2f * cellPx), Offset(-0.6f * cellPx, -0.55f * cellPx), leadW)
          drawLine(Color(0xFF22C55E), Offset(-2f * cellPx, 0f), Offset(-0.75f * cellPx, 0f), leadW)
          drawLine(Color(0xFF3B82F6), Offset(-2f * cellPx, 2f * cellPx), Offset(-0.6f * cellPx, 0.55f * cellPx), leadW)
          drawLine(metallicLead, Offset(0.75f * cellPx, 0f), Offset(2f * cellPx, 0f), leadW)
          if (maxC > 0.04f) {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(lensColor.copy(alpha = (0.85f * maxC).coerceIn(0f, 1f)), lensColor.copy(alpha = 0f)),
                  center = Offset.Zero,
                  radius = 1.9f * cellPx,
                ),
              radius = 1.9f * cellPx,
              center = Offset.Zero,
            )
          }
          drawCircle(
            color = lensColor.copy(alpha = (0.42f + 0.58f * maxC).coerceIn(0.4f, 1f)),
            radius = 0.92f * cellPx,
            center = Offset.Zero,
          )
          drawCircle(Color.White.copy(alpha = 0.5f), radius = 0.25f * cellPx, center = Offset(-0.28f * cellPx, -0.28f * cellPx))
          drawCircle(if (maxC > 0.04f) lensColor else Color(0xFF94A3B8), radius = 0.92f * cellPx, center = Offset.Zero, style = Stroke(2f))
        }
        "ssr_relay" -> {
          val halfW = 1.15f * cellPx
          val halfH = 1.35f * cellPx
          for (pin in def.pins) {
            val px = pin.offsetX * cellPx
            val py = pin.offsetY * cellPx
            drawLine(metallicLead, Offset(px, py), Offset(px.coerceIn(-halfW, halfW), py.coerceIn(-halfH, halfH)), leadW)
          }
          drawRoundRect(Color(0xFF0F172A), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.2f))
          drawLine(Color(0xFF475569), Offset(0f, -halfH * 0.78f), Offset(0f, halfH * 0.78f), 1.4f)
          val active = runtime?.energized == true
          drawCircle(if (active) Color(0xFF22C55E) else Color(0xFF475569), radius = 0.24f * cellPx, center = Offset(-halfW * 0.45f, 0f))
          drawRoundRect(Color(0xFF475569), Offset(-halfW, -halfH), Size(halfW * 2f, halfH * 2f), CornerRadius(cellPx * 0.2f), style = Stroke(1.4f))
        }
        else -> {
          with(SchematicSymbolRenderer) {
            drawSchematicComponent(comp, def, cellPx, strokeColor, accentColor, runtime, animPhase)
          }
        }
      }
    }
  }
}
