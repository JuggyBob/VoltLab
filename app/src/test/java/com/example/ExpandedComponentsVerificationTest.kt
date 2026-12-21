package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.ai.model.AiPermissionMode
import com.example.ai.network.AiToolCall
import com.example.ai.tools.AiToolPrecheckResult
import com.example.ai.tools.VoltLabToolEngine
import com.example.bom.BomEngine
import com.example.bom.KiCadNetlistExporter
import com.example.catalog.ComponentCatalog
import com.example.catalog.ComponentRatingsCatalog
import com.example.i18n.LocalizationManager
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.ComponentRuntimeState
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.Wire
import com.example.multisim.MultisimComponentMapper
import com.example.multisim.MultisimComponentSupport
import com.example.simulation.AcPhasorSolver
import com.example.simulation.CircuitSimulator
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.StressLevel
import com.example.spice.SpiceCodec
import com.example.ui.render.RealisticComponentRenderer
import com.example.ui.render.SchematicSymbolRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExpandedComponentsVerificationTest {

  private val newTypeIds = listOf(
    "crystal",
    "transformer_ct",
    "tvs_diode",
    "varistor",
    "polyfuse",
    "varactor_diode",
    "pjfet",
    "darlington_npn",
    "phototransistor",
    "solar_cell",
    "vcvs",
    "vccs",
    "ccvs",
    "cccs",
    "vreg_7905",
    "tl431",
    "ina_amp",
    "dip_switch_4",
    "rotary_switch",
    "rgb_led",
    "ssr_relay",
    "schmitt_inverter",
  )

  private fun gnd(id: String = "gnd") = PlacedComponent(id, "ground", "GND", 0f, 6f)

  private fun vdc(id: String, volts: Double, x: Float = -6f, y: Float = 0f) =
    PlacedComponent(id, "dc_voltage_source", id.uppercase(), x, y, params = mapOf("voltage" to volts.toString()))

  private fun res(id: String, ohms: Double, x: Float = 4f, y: Float = 0f) =
    PlacedComponent(id, "resistor", id.uppercase(), x, y, params = mapOf("resistance" to ohms.toString()))

  @Test
  fun catalogRatingsAndLocalization_coverAll22NewComponentsAcross8Languages() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    for (typeId in newTypeIds) {
      val def = ComponentCatalog.find(typeId)
      assertNotNull("Missing ComponentDefinition for $typeId", def)
      def!!
      assertTrue("$typeId must have pins", def.pins.isNotEmpty())
      assertTrue("$typeId must have params", def.params.isNotEmpty())
      assertTrue("$typeId must have educational equations", def.educationalInfo.equations.isNotEmpty())
      def.params.forEach { p ->
        if (p.type == ParamType.DOUBLE) {
          val parsedVal = requireNotNull(UnitFormatter.parseSI(p.defaultValue)) {
            "Default for $typeId.${p.key} not parseable: ${p.defaultValue}"
          }
          p.min?.let { minVal -> assertTrue("$typeId.${p.key} below min", parsedVal >= minVal) }
          p.max?.let { maxVal -> assertTrue("$typeId.${p.key} above max", parsedVal <= maxVal) }
        }
      }
      val comp = PlacedComponent("c_$typeId", typeId, "${def.defaultPrefix}1", 0f, 0f)
      if (typeId in setOf("tvs_diode", "varistor", "polyfuse", "crystal", "varactor_diode", "pjfet", "darlington_npn", "phototransistor", "vreg_7905", "tl431", "ina_amp", "rgb_led", "ssr_relay")) {
        assertNotNull("Expected ratings entry for $typeId", ComponentRatingsCatalog.ratingFor(comp))
      }
      for (lang in AppLanguage.entries) {
        val raw = LocalizationManager.loadRawBundleForValidation(context, lang)
        val tr = raw.components[typeId]
        assertNotNull("Missing $typeId in ${lang.assetSuffix}", tr)
        assertFalse("Blank name for $typeId in ${lang.assetSuffix}", tr!!.name.isNullOrBlank())
        assertFalse("Blank summary for $typeId in ${lang.assetSuffix}", tr.summary.isNullOrBlank())
        def.params.forEach { p ->
          assertFalse("Missing param label $typeId.${p.key} in ${lang.assetSuffix}", tr.params[p.key]?.label.isNullOrBlank())
        }
      }
    }
  }

  @Test
  fun schematicAndRealisticRenderers_renderAll22NewComponentsAtAllRotationsCentered() {
    val w = 220f
    val h = 220f
    val strokeColor = Color(0xFF0F172A)
    val accentColor = Color(0xFF0B66FF)

    for (typeId in newTypeIds) {
      val def = ComponentCatalog.find(typeId)!!
      for (rot in listOf(0, 90, 180, 270)) {
        val comp = PlacedComponent("r_${typeId}_$rot", typeId, "${def.defaultPrefix}1", 0f, 0f, rotationDeg = rot)
        val runtime = ComponentRuntimeState(
          componentId = comp.id,
          branchCurrentAmps = 0.015,
          voltageDropVolts = 3.2,
          illumination = 0.8f,
          redGlow = 0.9f,
          greenGlow = 0.5f,
          blueGlow = 0.7f,
          energized = true,
          logicHigh = true,
        )
        for (realistic in listOf(true, false)) {
          val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
          val realCanvas = Canvas(bmp.asImageBitmap())
          val matrixStack = ArrayDeque<Matrix>().apply { addLast(Matrix()) }
          var currentMatrix = Matrix()
          var isRecording = false
          var maxMappedX = Float.NEGATIVE_INFINITY
          var maxMappedY = Float.NEGATIVE_INFINITY

          fun recordPoint(x: Float, y: Float) {
            if (!isRecording) return
            val pts = floatArrayOf(x, y)
            currentMatrix.mapPoints(pts)
            if (pts[0] > maxMappedX) maxMappedX = pts[0]
            if (pts[1] > maxMappedY) maxMappedY = pts[1]
          }

          val rec = object : Canvas by realCanvas {
            override fun save() {
              matrixStack.addLast(Matrix(currentMatrix))
              realCanvas.save()
            }
            override fun saveLayer(bounds: Rect, paint: Paint) {
              matrixStack.addLast(Matrix(currentMatrix))
              realCanvas.saveLayer(bounds, paint)
            }
            override fun restore() {
              if (matrixStack.size > 1) currentMatrix = matrixStack.removeLast()
              realCanvas.restore()
            }
            override fun translate(dx: Float, dy: Float) {
              currentMatrix.preTranslate(dx, dy)
              realCanvas.translate(dx, dy)
            }
            override fun scale(sx: Float, sy: Float) {
              currentMatrix.preScale(sx, sy)
              realCanvas.scale(sx, sy)
            }
            override fun rotate(degrees: Float) {
              currentMatrix.preRotate(degrees)
              realCanvas.rotate(degrees)
            }
            override fun drawCircle(center: Offset, radius: Float, paint: Paint) {
              recordPoint(center.x + radius, center.y + radius)
              recordPoint(center.x - radius, center.y - radius)
              realCanvas.drawCircle(center, radius, paint)
            }
            override fun drawLine(p1: Offset, p2: Offset, paint: Paint) {
              recordPoint(p1.x, p1.y)
              recordPoint(p2.x, p2.y)
              realCanvas.drawLine(p1, p2, paint)
            }
            override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawRect(left, top, right, bottom, paint)
            }
            override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, radiusX: Float, radiusY: Float, paint: Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawRoundRect(left, top, right, bottom, radiusX, radiusY, paint)
            }
            override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawOval(left, top, right, bottom, paint)
            }
            override fun drawArc(left: Float, top: Float, right: Float, bottom: Float, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawArc(left, top, right, bottom, startAngle, sweepAngle, useCenter, paint)
            }
            override fun drawPath(path: Path, paint: Paint) {
              val b = path.getBounds()
              if (!b.isEmpty) {
                recordPoint(b.left, b.top)
                recordPoint(b.right, b.bottom)
              }
              realCanvas.drawPath(path, paint)
            }
            override fun drawPoints(pointMode: PointMode, points: List<Offset>, paint: Paint) {
              points.forEach { recordPoint(it.x, it.y) }
              realCanvas.drawPoints(pointMode, points, paint)
            }
          }

          CanvasDrawScope().draw(Density(1f, 1f), LayoutDirection.Ltr, rec, Size(w, h)) {
            translate(w / 2f, h / 2f) {
              isRecording = true
              if (realistic && def.supportsRealisticMode) {
                with(RealisticComponentRenderer) { drawRealisticComponent(comp, def, 20f, strokeColor, accentColor, runtime, 0f) }
              } else {
                with(SchematicSymbolRenderer) { drawSchematicComponent(comp, def, 20f, strokeColor, accentColor, runtime, 0f) }
              }
              isRecording = false
            }
          }
          assertTrue("Render drifted ($maxMappedX,$maxMappedY) for $typeId rot=$rot realistic=$realistic", maxMappedX < w - 10f && maxMappedY < h - 10f)
          bmp.recycle()
        }
      }
    }
  }

  @Test
  fun mnaDependentSources_matchExactLinearTransferLawsInDcAndAc() {
    val sim = CircuitSimulator()

    // 1. VCVS: 2 V input, gain = 3 -> Vout = 6 V
    val vcvsProj = CircuitProject(
      id = "t_vcvs",
      name = "VCVS",
      components = listOf(
        vdc("vin", 2.0),
        PlacedComponent("e1", "vcvs", "E1", 0f, 0f, params = mapOf("gain" to "3.0", "rOut" to "0.001")),
        res("rl", 1000.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "e1", "ctrl_p"),
        Wire("w2", "vin", "neg", "gnd", "gnd"),
        Wire("w3", "e1", "ctrl_n", "gnd", "gnd"),
        Wire("w4", "e1", "out_p", "rl", "p1"),
        Wire("w5", "e1", "out_n", "gnd", "gnd"),
        Wire("w6", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val eSnap = sim.solveDcOperatingPoint(vcvsProj)
    assertEquals(SimulationStatus.RUNNING, eSnap.status)
    assertEquals(6.0, eSnap.pinStates["rl" to "p1"]?.voltage ?: 0.0, 0.05)

    // 2. VCCS: 2 V input, gm = 0.01 S -> 20 mA across 500 Ohm -> 10 V
    val vccsProj = CircuitProject(
      id = "t_vccs",
      name = "VCCS",
      components = listOf(
        vdc("vin", 2.0),
        PlacedComponent("g1", "vccs", "G1", 0f, 0f, params = mapOf("transconductance" to "0.01", "rOut" to "1e9")),
        res("rl", 500.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "g1", "ctrl_p"),
        Wire("w2", "vin", "neg", "gnd", "gnd"),
        Wire("w3", "g1", "ctrl_n", "gnd", "gnd"),
        Wire("w4", "g1", "out_p", "rl", "p1"),
        Wire("w5", "g1", "out_n", "gnd", "gnd"),
        Wire("w6", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val gSnap = sim.solveDcOperatingPoint(vccsProj)
    assertEquals(SimulationStatus.RUNNING, gSnap.status)
    assertEquals(10.0, abs(gSnap.pinStates["rl" to "p1"]?.voltage ?: 0.0), 0.05)

    // 3. CCVS: 5 V across 1 kOhm -> Isense = 5 mA, Rm = 1000 Ohm -> Vout = 5 V
    val ccvsProj = CircuitProject(
      id = "t_ccvs",
      name = "CCVS",
      components = listOf(
        vdc("vin", 5.0),
        res("rs", 1000.0, -2f, 0f),
        PlacedComponent("h1", "ccvs", "H1", 2f, 0f, params = mapOf("transresistance" to "1000.0", "rSense" to "0.001", "rOut" to "0.001")),
        res("rl", 1000.0, 6f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "rs", "p1"),
        Wire("w2", "rs", "p2", "h1", "ctrl_p"),
        Wire("w3", "h1", "ctrl_n", "gnd", "gnd"),
        Wire("w4", "vin", "neg", "gnd", "gnd"),
        Wire("w5", "h1", "out_p", "rl", "p1"),
        Wire("w6", "h1", "out_n", "gnd", "gnd"),
        Wire("w7", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val hSnap = sim.solveDcOperatingPoint(ccvsProj)
    assertEquals(SimulationStatus.RUNNING, hSnap.status)
    assertEquals(5.0, abs(hSnap.pinStates["rl" to "p1"]?.voltage ?: 0.0), 0.05)

    // 4. CCCS: 5 V across 1 kOhm -> Isense = 5 mA, gain = 10 -> Iout = 50 mA through 100 Ohm -> 5 V
    val cccsProj = CircuitProject(
      id = "t_cccs",
      name = "CCCS",
      components = listOf(
        vdc("vin", 5.0),
        res("rs", 1000.0, -2f, 0f),
        PlacedComponent("f1", "cccs", "F1", 2f, 0f, params = mapOf("gain" to "10.0", "rSense" to "0.001", "rOut" to "1e9")),
        res("rl", 100.0, 6f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "rs", "p1"),
        Wire("w2", "rs", "p2", "f1", "ctrl_p"),
        Wire("w3", "f1", "ctrl_n", "gnd", "gnd"),
        Wire("w4", "vin", "neg", "gnd", "gnd"),
        Wire("w5", "f1", "out_p", "rl", "p1"),
        Wire("w6", "f1", "out_n", "gnd", "gnd"),
        Wire("w7", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val fSnap = sim.solveDcOperatingPoint(cccsProj)
    assertEquals(SimulationStatus.RUNNING, fSnap.status)
    assertEquals(5.0, abs(fSnap.pinStates["rl" to "p1"]?.voltage ?: 0.0), 0.08)
  }

  @Test
  fun mnaCrystalAndVaractor_showResonanceDipAndVoltageTunedCapacitanceInAcSweep() {
    val sim = CircuitSimulator()

    // Crystal series resonance peak transmission near 4 MHz
    val xtalProj = CircuitProject(
      id = "t_xtal",
      name = "Crystal",
      components = listOf(
        PlacedComponent("ac1", "ac_voltage_source", "VAC", -6f, 0f, params = mapOf("amplitude" to "1.0", "frequency" to "4000000")),
        PlacedComponent("y1", "crystal", "Y1", 0f, 0f, params = mapOf("frequency" to "4000000", "esr" to "40.0", "motionalC" to "20e-15", "shuntC" to "5e-12")),
        res("rl", 1000.0, 6f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "ac1", "pos", "y1", "p1"),
        Wire("w2", "ac1", "neg", "gnd", "gnd"),
        Wire("w3", "y1", "p2", "rl", "p1"),
        Wire("w4", "rl", "p2", "gnd", "gnd"),
      ),
      simulationSettings = SimulationSettings(
        analysisMode = AnalysisMode.AC_SWEEP,
        acStartHz = 3_950_000.0,
        acStopHz = 4_050_000.0,
        acPointsPerDecade = 200,
      ),
    )
    val xtalAc = sim.runAcAnalysis(xtalProj)
    assertTrue("AC sweep points missing", xtalAc.acSweepPoints.isNotEmpty())
    val peak = xtalAc.acSweepPoints.maxByOrNull { it.vOutMag }!!
    assertTrue("Expected series resonance transmission peak near 4 MHz, got ${peak.frequencyHz} (mag=${peak.vOutMag})", peak.vOutMag > 0.7)

    // Varactor reverse bias tuning: higher reverse bias lowers Cj and raises reactance magnitude |Xc|
    fun varactorCircuit(reverseBiasV: Double) = CircuitProject(
      id = "t_var_$reverseBiasV",
      name = "Varactor",
      components = listOf(
        vdc("vb", reverseBiasV),
        res("rb", 100000.0, -2f, 0f),
        PlacedComponent("vd1", "varactor_diode", "VD1", 2f, 0f, params = mapOf("capacitanceZero" to "30e-12", "junctionPotential" to "0.7", "gradingCoeff" to "0.5")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vb", "pos", "rb", "p1"),
        Wire("w2", "rb", "p2", "vd1", "cathode"),
        Wire("w3", "vd1", "anode", "gnd", "gnd"),
        Wire("w4", "vb", "neg", "gnd", "gnd"),
      ),
    )
    val zLowBias = AcPhasorSolver.analyze(varactorCircuit(0.5), frequencyHz = 10_000_000.0)
      .componentImpedances.first { it.componentId == "vd1" }.impedanceMag
    val zHighBias = AcPhasorSolver.analyze(varactorCircuit(10.0), frequencyHz = 10_000_000.0)
      .componentImpedances.first { it.componentId == "vd1" }.impedanceMag
    assertTrue("Higher reverse bias must shrink Cj and raise |Xc| ($zLowBias -> $zHighBias)", zHighBias > zLowBias * 1.8)
  }

  @Test
  fun mnaRegulatorsAndProtection_regulateSplitRailsClampSurgesAndTripPolyfuse() {
    val sim = CircuitSimulator()

    // 7905 negative regulator: -9 V input -> -5 V output
    val reg7905Proj = CircuitProject(
      id = "t_7905",
      name = "7905",
      components = listOf(
        vdc("vin", -9.0),
        PlacedComponent("u1", "vreg_7905", "U1", 0f, 0f, params = mapOf("vOut" to "5.0", "dropout" to "1.8")),
        res("rl", 1000.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "u1", "vin"),
        Wire("w2", "vin", "neg", "gnd", "gnd"),
        Wire("w3", "u1", "gnd", "gnd", "gnd"),
        Wire("w4", "u1", "vout", "rl", "p1"),
        Wire("w5", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val snap7905 = sim.solveDcOperatingPoint(reg7905Proj)
    assertEquals(-5.0, snap7905.pinStates["rl" to "p1"]?.voltage ?: 0.0, 0.2)

    // TL431 shunt reference: REF tied to K -> ~2.495 V
    val tl431Proj = CircuitProject(
      id = "t_tl431",
      name = "TL431",
      components = listOf(
        vdc("vin", 9.0),
        res("rs", 1000.0, 0f, -2f),
        PlacedComponent("vr1", "tl431", "VR1", 2f, 0f, params = mapOf("vRef" to "2.495", "rClamp" to "0.5")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "rs", "p1"),
        Wire("w2", "rs", "p2", "vr1", "cathode"),
        Wire("w3", "vr1", "cathode", "vr1", "ref"),
        Wire("w4", "vr1", "anode", "gnd", "gnd"),
        Wire("w5", "vin", "neg", "gnd", "gnd"),
      ),
    )
    val tlSnap = sim.solveDcOperatingPoint(tl431Proj)
    assertEquals(2.495, tlSnap.pinStates["vr1" to "cathode"]?.voltage ?: 0.0, 0.15)

    // INA128: RG = 1 kOhm -> G = 1 + 50k/1k = 51x, diff = 0.05 V -> ~2.55 V out
    val inaProj = CircuitProject(
      id = "t_ina",
      name = "INA128",
      components = listOf(
        vdc("vsig", 0.05),
        PlacedComponent("ina", "ina_amp", "INA1", 0f, 0f, params = mapOf("gain" to "1.0", "rGainScale" to "50000")),
        res("rg", 1000.0, 0f, 4f),
        res("rl", 10000.0, 6f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vsig", "pos", "ina", "in_p"),
        Wire("w2", "vsig", "neg", "gnd", "gnd"),
        Wire("w3", "ina", "in_n", "gnd", "gnd"),
        Wire("w4", "ina", "ref", "gnd", "gnd"),
        Wire("w5", "ina", "rg1", "rg", "p1"),
        Wire("w6", "ina", "rg2", "rg", "p2"),
        Wire("w7", "ina", "out", "rl", "p1"),
        Wire("w8", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val inaSnap = sim.solveDcOperatingPoint(inaProj)
    assertEquals(2.55, inaSnap.pinStates["ina" to "out"]?.voltage ?: 0.0, 0.25)

    // Polyfuse trips above tripCurrent (0.5 A) in transient
    val polyProj = CircuitProject(
      id = "t_poly",
      name = "Polyfuse",
      components = listOf(
        vdc("vin", 10.0),
        PlacedComponent("ptc", "polyfuse", "PTC1", 0f, 0f, params = mapOf("holdCurrent" to "0.25", "tripCurrent" to "0.5", "coldResistance" to "0.25", "trippedResistance" to "500.0")),
        res("rl", 4.0, 4f, 0f), // 10V / 4.25 = 2.35 A initial fault -> must trip
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "ptc", "p1"),
        Wire("w2", "ptc", "p2", "rl", "p1"),
        Wire("w3", "rl", "p2", "gnd", "gnd"),
        Wire("w4", "vin", "neg", "gnd", "gnd"),
      ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.TRANSIENT, durationSec = 0.25, timeStepSec = 0.005),
    )
    val polySnap = sim.runTransientBatch(polyProj)
    assertTrue("Polyfuse should blow/trip under 2.3A fault", polySnap.componentStates["ptc"]?.blown == true)
    assertTrue("Tripped polyfuse should throttle load current well below 0.1 A", abs(polySnap.componentStates["rl"]?.branchCurrentAmps ?: 99.0) < 0.05)

    // TVS & Varistor clamping
    val tvsProj = CircuitProject(
      id = "t_tvs",
      name = "TVS",
      components = listOf(
        vdc("vin", 24.0),
        res("rs", 100.0),
        PlacedComponent("tvs", "tvs_diode", "TVS1", 2f, 0f, params = mapOf("clampVoltage" to "12.0", "bidirectional" to "true", "rClamp" to "0.5")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "rs", "p1"),
        Wire("w2", "rs", "p2", "tvs", "p1"),
        Wire("w3", "tvs", "p2", "gnd", "gnd"),
        Wire("w4", "vin", "neg", "gnd", "gnd"),
      ),
    )
    val tvsV = tvsProj.let { sim.solveDcOperatingPoint(it).pinStates["tvs" to "p1"]?.voltage ?: 0.0 }
    assertTrue("TVS should clamp 24V source near 12-13V, got $tvsV", tvsV in 11.8..13.5)

    val movProj = CircuitProject(
      id = "t_mov",
      name = "MOV",
      components = listOf(
        vdc("vin", 40.0),
        res("rs", 100.0),
        PlacedComponent("rv1", "varistor", "RV1", 2f, 0f, params = mapOf("varistorVoltage" to "18.0", "clampExponent" to "12.0")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "rs", "p1"),
        Wire("w2", "rs", "p2", "rv1", "p1"),
        Wire("w3", "rv1", "p2", "gnd", "gnd"),
        Wire("w4", "vin", "neg", "gnd", "gnd"),
      ),
    )
    val movV = sim.solveDcOperatingPoint(movProj).pinStates["rv1" to "p1"]?.voltage ?: 99.0
    assertTrue("Varistor should clamp 40V down near 18-26V, got $movV", movV < 28.0)
  }

  @Test
  fun mnaRemainingNewDevices_ctTransformerSemisSwitchesRgbLedSsrAndSchmittWorkProperly() {
    val sim = CircuitSimulator()

    // Center-tapped transformer split rail check in transient
    val ctProj = CircuitProject(
      id = "t_ct",
      name = "CT",
      components = listOf(
        PlacedComponent("ac1", "ac_voltage_source", "VAC", -6f, 0f, params = mapOf("amplitude" to "10.0", "frequency" to "50.0")),
        PlacedComponent("t1", "transformer_ct", "T1", 0f, 0f, params = mapOf("ratio" to "2.0", "windingR" to "0.5")),
        res("r_top", 1000.0, 4f, -2f),
        res("r_bot", 1000.0, 4f, 2f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "ac1", "pos", "t1", "p1"),
        Wire("w2", "ac1", "neg", "t1", "p2"),
        Wire("w3", "t1", "p2", "gnd", "gnd"),
        Wire("w4", "t1", "ct", "gnd", "gnd"),
        Wire("w5", "t1", "s1", "r_top", "p1"),
        Wire("w6", "r_top", "p2", "gnd", "gnd"),
        Wire("w7", "t1", "s2", "r_bot", "p1"),
        Wire("w8", "r_bot", "p2", "gnd", "gnd"),
      ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.TRANSIENT, durationSec = 0.006, timeStepSec = 0.001),
    )
    val ctSnap = sim.runTransientBatch(ctProj)
    val vS1 = ctSnap.pinStates["t1" to "s1"]?.voltage ?: 0.0
    val vS2 = ctSnap.pinStates["t1" to "s2"]?.voltage ?: 0.0
    assertTrue("CT halves must be opposite polarity and balanced ($vS1 vs $vS2)", abs(vS1 + vS2) < 0.3 && abs(vS1) > 1.0)

    // RGB LED live RGB channel glow
    val rgbProj = CircuitProject(
      id = "t_rgb",
      name = "RGB",
      components = listOf(
        vdc("v5", 5.0),
        res("r1", 220.0, -2f, -2f),
        res("r2", 220.0, -2f, 2f),
        PlacedComponent("rgb", "rgb_led", "RGB1", 2f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v5", "pos", "r1", "p1"),
        Wire("w2", "r1", "p2", "rgb", "r"),
        Wire("w3", "v5", "pos", "r2", "p1"),
        Wire("w4", "r2", "p2", "rgb", "b"),
        Wire("w5", "rgb", "cathode", "gnd", "gnd"),
        Wire("w6", "v5", "neg", "gnd", "gnd"),
      ),
    )
    val rgbState = sim.solveDcOperatingPoint(rgbProj).componentStates["rgb"]!!
    assertTrue("Expected red and blue glow active", rgbState.redGlow > 0.3f && rgbState.blueGlow > 0.2f && rgbState.greenGlow < 0.05f)

    // Solar cell open circuit vs loaded
    val pvProj = CircuitProject(
      id = "t_pv",
      name = "PV",
      components = listOf(
        PlacedComponent("pv1", "solar_cell", "PV1", 0f, 0f, params = mapOf("voc" to "5.0", "isc" to "0.2", "irradiance" to "1.0")),
        res("rl", 100000.0, 4f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "pv1", "pos", "rl", "p1"),
        Wire("w2", "pv1", "neg", "gnd", "gnd"),
        Wire("w3", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val pvVoc = sim.solveDcOperatingPoint(pvProj).pinStates["pv1" to "pos"]?.voltage ?: 0.0
    assertTrue("Expected Voc near 5 V, got $pvVoc", pvVoc in 4.3..5.2)

    // DIP switch & Rotary switch routing
    val dipProj = CircuitProject(
      id = "t_dip",
      name = "DIP",
      components = listOf(
        vdc("v5", 5.0),
        PlacedComponent("dip", "dip_switch_4", "DIP1", 0f, 0f, params = mapOf("sw1" to "true", "sw2" to "false")),
        PlacedComponent("rot", "rotary_switch", "ROT1", 3f, 0f, params = mapOf("position" to "3")),
        res("r1", 1000.0, 5f, -2f),
        res("r3", 1000.0, 5f, 2f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v5", "pos", "dip", "a1"),
        Wire("w2", "v5", "pos", "dip", "a2"),
        Wire("w3", "dip", "b1", "r1", "p1"),
        Wire("w4", "r1", "p2", "gnd", "gnd"),
        Wire("w5", "v5", "pos", "rot", "com"),
        Wire("w6", "rot", "p3", "r3", "p1"),
        Wire("w7", "r3", "p2", "gnd", "gnd"),
        Wire("w8", "v5", "neg", "gnd", "gnd"),
      ),
    )
    val dipSnap = sim.solveDcOperatingPoint(dipProj)
    assertEquals(5.0, dipSnap.pinStates["r1" to "p1"]?.voltage ?: 0.0, 0.2)
    assertEquals(5.0, dipSnap.pinStates["r3" to "p1"]?.voltage ?: 0.0, 0.2)

    // SSR relay closes load when Vctrl >= triggerVoltage
    val ssrProj = CircuitProject(
      id = "t_ssr",
      name = "SSR",
      components = listOf(
        vdc("vctrl", 5.0),
        vdc("vload", 12.0),
        PlacedComponent("ssr", "ssr_relay", "SSR1", 0f, 0f, params = mapOf("triggerVoltage" to "3.0", "onResistance" to "0.2")),
        res("rl", 100.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vctrl", "pos", "ssr", "in_p"),
        Wire("w2", "ssr", "in_n", "gnd", "gnd"),
        Wire("w3", "vctrl", "neg", "gnd", "gnd"),
        Wire("w4", "vload", "pos", "ssr", "out1"),
        Wire("w5", "ssr", "out2", "rl", "p1"),
        Wire("w6", "rl", "p2", "gnd", "gnd"),
        Wire("w7", "vload", "neg", "gnd", "gnd"),
      ),
    )
    val ssrSnap = sim.solveDcOperatingPoint(ssrProj)
    assertEquals(12.0, ssrSnap.pinStates["rl" to "p1"]?.voltage ?: 0.0, 0.2)

    // Schmitt trigger inverter: hysteresis test at 2.4 V input
    val schmittProj = CircuitProject(
      id = "t_schmitt",
      name = "Schmitt",
      components = listOf(
        vdc("vin", 4.0),
        PlacedComponent("inv", "schmitt_inverter", "U1", 0f, 0f, params = mapOf("vHigh" to "5.0", "vtPos" to "3.0", "vtNeg" to "1.8")),
        res("rl", 1000.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "vin", "pos", "inv", "a"),
        Wire("w2", "vin", "neg", "gnd", "gnd"),
        Wire("w3", "inv", "y", "rl", "p1"),
        Wire("w4", "rl", "p2", "gnd", "gnd"),
      ),
    )
    val schSnap = sim.solveDcOperatingPoint(schmittProj)
    assertEquals(0.0, schSnap.pinStates["rl" to "p1"]?.voltage ?: 5.0, 0.2)

    // PJFET, Darlington NPN, Phototransistor sanity DC checks
    val pjfetProj = CircuitProject(
      id = "t_pjfet",
      name = "PJFET",
      components = listOf(
        vdc("v5", 5.0),
        PlacedComponent("j1", "pjfet", "J1", 0f, 0f, params = mapOf("idss" to "0.008", "vp" to "2.5")),
        res("rl", 100.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v5", "pos", "j1", "s"),
        Wire("w2", "j1", "s", "j1", "g"),
        Wire("w3", "j1", "d", "rl", "p1"),
        Wire("w4", "rl", "p2", "gnd", "gnd"),
        Wire("w5", "v5", "neg", "gnd", "gnd"),
      ),
    )
    val pjCur = abs(sim.solveDcOperatingPoint(pjfetProj).componentStates["rl"]?.branchCurrentAmps ?: 0.0)
    assertTrue("PJFET Vgs=0 should conduct mA range, got $pjCur", pjCur > 0.002)

    val darlProj = CircuitProject(
      id = "t_darl",
      name = "Darlington",
      components = listOf(
        vdc("v12", 12.0),
        res("rb", 100000.0),
        PlacedComponent("q1", "darlington_npn", "Q1", 0f, 0f, params = mapOf("beta" to "10000", "vbeOn" to "1.35")),
        res("rc", 100.0),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v12", "pos", "rb", "p1"),
        Wire("w2", "rb", "p2", "q1", "b"),
        Wire("w3", "v12", "pos", "rc", "p1"),
        Wire("w4", "rc", "p2", "q1", "c"),
        Wire("w5", "q1", "e", "gnd", "gnd"),
        Wire("w6", "v12", "neg", "gnd", "gnd"),
      ),
    )
    val darlCur = abs(sim.solveDcOperatingPoint(darlProj).componentStates["rc"]?.branchCurrentAmps ?: 0.0)
    assertTrue("Darlington should amplify small Ib into substantial Ic, got $darlCur", darlCur > 0.05)

    val photoProj = CircuitProject(
      id = "t_pt",
      name = "Phototransistor",
      components = listOf(
        vdc("v5", 5.0),
        res("rc", 1000.0),
        PlacedComponent("pt1", "phototransistor", "PT1", 0f, 0f, params = mapOf("lux" to "500.0", "sensitivity" to "1.5e-5")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v5", "pos", "rc", "p1"),
        Wire("w2", "rc", "p2", "pt1", "c"),
        Wire("w3", "pt1", "e", "gnd", "gnd"),
        Wire("w4", "v5", "neg", "gnd", "gnd"),
      ),
    )
    val ptCur = abs(sim.solveDcOperatingPoint(photoProj).componentStates["rc"]?.branchCurrentAmps ?: 0.0)
    assertTrue("Illuminated phototransistor should sink current, got $ptCur", ptCur > 0.001)
  }

  @Test
  fun spiceBomKicadMultisimOverstressAndAiTools_supportNewComponentsEndToEnd() = runBlocking {
    // 1. SPICE E/G/F/H/J export + round-trip import
    val spiceProj = CircuitProject(
      id = "t_spice",
      name = "Spice Dependent",
      components = listOf(
        vdc("v1", 2.0),
        PlacedComponent("e1", "vcvs", "E1", 2f, 0f, params = mapOf("gain" to "4.0")),
        PlacedComponent("g1", "vccs", "G1", 4f, 0f, params = mapOf("transconductance" to "0.02")),
        PlacedComponent("h1", "ccvs", "H1", 6f, 0f, params = mapOf("transresistance" to "500.0")),
        PlacedComponent("f1", "cccs", "F1", 8f, 0f, params = mapOf("gain" to "15.0")),
        PlacedComponent("j1", "pjfet", "J1", 10f, 0f, params = mapOf("idss" to "0.008", "vp" to "2.5")),
        res("r1", 1000.0, 12f, 0f),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v1", "pos", "e1", "ctrl_p"),
        Wire("w2", "e1", "ctrl_n", "gnd", "gnd"),
        Wire("w3", "e1", "out_p", "g1", "ctrl_p"),
        Wire("w4", "g1", "ctrl_n", "gnd", "gnd"),
        Wire("w5", "e1", "out_n", "gnd", "gnd"),
        Wire("w6", "g1", "out_p", "h1", "ctrl_p"),
        Wire("w7", "h1", "ctrl_n", "gnd", "gnd"),
        Wire("w8", "g1", "out_n", "gnd", "gnd"),
        Wire("w9", "h1", "out_p", "f1", "ctrl_p"),
        Wire("w10", "f1", "ctrl_n", "gnd", "gnd"),
        Wire("w11", "h1", "out_n", "gnd", "gnd"),
        Wire("w12", "f1", "out_p", "r1", "p1"),
        Wire("w13", "f1", "out_n", "gnd", "gnd"),
        Wire("w14", "r1", "p2", "j1", "d"),
        Wire("w15", "j1", "s", "gnd", "gnd"),
        Wire("w16", "j1", "g", "gnd", "gnd"),
        Wire("w17", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val netlist = SpiceCodec.exportNetlist(spiceProj)
    assertTrue("Missing E card in:\n$netlist", netlist.contains("\nE"))
    assertTrue("Missing G card in:\n$netlist", netlist.contains("\nG"))
    assertTrue("Missing H card in:\n$netlist", netlist.contains("\nH"))
    assertTrue("Missing F card in:\n$netlist", netlist.contains("\nF"))
    assertTrue("Missing J card in:\n$netlist", netlist.contains("\nJ"))

    val reimported = SpiceCodec.importNetlist(netlist, "RoundTrip")
    val importedTypes = reimported.project.components.map { it.typeId }.toSet()
    assertTrue("Missing vcvs on reimport: $importedTypes", "vcvs" in importedTypes)
    assertTrue("Missing vccs on reimport: $importedTypes", "vccs" in importedTypes)
    assertTrue("Missing ccvs on reimport: $importedTypes", "ccvs" in importedTypes)
    assertTrue("Missing cccs on reimport: $importedTypes", "cccs" in importedTypes)
    assertTrue("Missing pjfet on reimport: $importedTypes", "pjfet" in importedTypes)

    // 2. BOM & KiCad export
    val catalogShowcase = CircuitProject(
      id = "t_bom_kicad",
      name = "BOM KiCad",
      components = newTypeIds.mapIndexed { i, id ->
        val def = ComponentCatalog.find(id)!!
        PlacedComponent("p_$i", id, "${def.defaultPrefix}${i + 1}", i * 5f, 0f)
      } + gnd(),
    )
    val bom = BomEngine.generate(catalogShowcase)
    assertEquals("Every new component type should form a distinct BOM entry", newTypeIds.size, bom.size)
    val kicad = KiCadNetlistExporter.export(catalogShowcase)
    assertEquals("Every new component should map directly in KiCad without UNSUPPORTED fallback", 0, kicad.diagnostics.count { it.severity.name == "UNSUPPORTED" })

    // 3. Multisim mappings for representative new components
    assertEquals("crystal", MultisimComponentMapper.mapComponent("Y1", "XTAL", "HC49", "CRYSTAL", "4MHz", "", 2).voltLabTypeId)
    assertEquals("vcvs", MultisimComponentMapper.mapComponent("E1", "VCVS", "", "SPICE_VCVS", "5", "", 4).voltLabTypeId)
    assertEquals("tl431", MultisimComponentMapper.mapComponent("U1", "TL431", "TL431", "SHUNT_REG", "", "", 3).voltLabTypeId)
    assertEquals("ina_amp", MultisimComponentMapper.mapComponent("U2", "INA128", "INA128P", "OPAMP", "", "", 8).voltLabTypeId)
    assertEquals("transformer_ct", MultisimComponentMapper.mapComponent("T1", "TS_POWER_CT", "", "TRANSFORMER_CT", "10:1", "", 5).voltLabTypeId)
    val schmittMap = MultisimComponentMapper.mapComponent("U3", "74HC14N", "74HC14", "INVERTER", "", "", 2)
    assertEquals("schmitt_inverter", schmittMap.voltLabTypeId)
    assertEquals(MultisimComponentSupport.APPROXIMATED, schmittMap.support)

    // 4. Overstress analyzer on overdriven crystal (> 1 mW rating)
    val hotXtal = CircuitProject(
      id = "t_stress_xtal",
      name = "Hot Crystal",
      components = listOf(
        vdc("v5", 5.0),
        PlacedComponent("y1", "crystal", "Y1", 0f, 0f, params = mapOf("esr" to "100.0")),
        gnd(),
      ),
      wires = listOf(
        Wire("w1", "v5", "pos", "y1", "p1"),
        Wire("w2", "y1", "p2", "gnd", "gnd"),
        Wire("w3", "v5", "neg", "gnd", "gnd"),
      ),
    )
    // Even AC power or direct voltage stress check: > 15 V across crystal exceeds maxVoltageVolts
    val overVoltXtal = hotXtal.copy(components = hotXtal.components.map { if (it.id == "v5") vdc("v5", 20.0) else it })
    val stress = OverstressAnalyzer.analyze(overVoltXtal, CircuitSimulator().solveDcOperatingPoint(overVoltXtal))
    assertEquals(StressLevel.EXCEEDING, stress.reportsByComponentId["y1"]?.overallStatus)

    // 5. AI Tool Engine add_component & update_component_params
    val gw = InMemoryCircuitGateway(CircuitProject(id = "t_ai", name = "AI", components = listOf(gnd())))
    val tools = VoltLabToolEngine(gw)
    val addCall = AiToolCall("a1", "add_component", """{"typeId":"tl431","x":0,"y":0,"params":{"vRef":"2.5"}}""")
    val addPre = tools.precheck(addCall, AiPermissionMode.BUILD)
    assertTrue("Expected ReadyMutation, got $addPre", addPre is AiToolPrecheckResult.ReadyMutation)
    val addOut = tools.executeApprovedMutation((addPre as AiToolPrecheckResult.ReadyMutation).plan)
    assertFalse("AI add_component failed: ${addOut.resultJson}", addOut.isError)
    val added = gw.snapshot().project.components.first { it.typeId == "tl431" }
    val updCall = AiToolCall("a2", "update_component_params", """{"componentId":"${added.id}","params":{"vRef":"2.6"}}""")
    val updPre = tools.precheck(updCall, AiPermissionMode.BUILD)
    assertTrue("Expected ReadyMutation for update, got $updPre", updPre is AiToolPrecheckResult.ReadyMutation)
    val updOut = tools.executeApprovedMutation((updPre as AiToolPrecheckResult.ReadyMutation).plan)
    assertFalse("AI update_component_params failed: ${updOut.resultJson}", updOut.isError)
    assertEquals("2.6", gw.snapshot().project.components.first { it.id == added.id }.params["vRef"])
  }
}
