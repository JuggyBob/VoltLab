package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.math.CircuitMathSolver
import com.example.math.MathAnalysisTopic
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.AcPhasorSolver
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.PhasorConvention
import com.example.simulation.SignalProcessing
import com.example.simulation.StressLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

enum class LabReportPageSize(val widthPt: Int, val heightPt: Int, val label: String) {
  A4(595, 842, "A4 (210 × 297 mm)"),
  LETTER(612, 792, "US Letter (8.5 × 11 in)"),
}

enum class LabReportExportFormat {
  PDF,
  DOCX,
}

data class LabReportConfig(
  val title: String,
  val author: String = "",
  val courseOrLab: String = "",
  val dateText: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
  val notes: String = "",
  val pageSize: LabReportPageSize = LabReportPageSize.A4,
  val format: LabReportExportFormat = LabReportExportFormat.PDF,
  val includeSchematic: Boolean = true,
  val includeBom: Boolean = true,
  val includeDcResults: Boolean = true,
  val includePlots: Boolean = true,
  val includeMathDerivations: Boolean = true,
  val includeSafetyWarnings: Boolean = true,
)

internal data class LabBomGroup(
  val typeName: String,
  val valueDesc: String,
  val labels: MutableList<String>,
)

object LabReportPdfGenerator {
  private const val MARGIN_X = 40f
  private const val MARGIN_TOP = 42f
  private const val MARGIN_BOTTOM = 44f

  fun generateBytes(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
  ): ByteArray {
    val bos = ByteArrayOutputStream()
    writeToStream(bos, project, snapshot, config)
    return bos.toByteArray()
  }

  fun writeToStream(
    outputStream: OutputStream,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
  ) {
    val doc = PdfDocument()
    try {
      val pageW = config.pageSize.widthPt
      val pageH = config.pageSize.heightPt
      val contentW = pageW - 2f * MARGIN_X

      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(15, 23, 42)
        textSize = 18f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      val h1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(29, 78, 216)
        textSize = 12.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 41, 59)
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
      val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(15, 23, 42)
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 41, 59)
        textSize = 8.8f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
      }
      val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(100, 116, 139)
        textSize = 8.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
      val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(203, 213, 225)
        strokeWidth = 0.8f
        style = Paint.Style.STROKE
      }
      val boxBgPaint = Paint().apply {
        color = Color.rgb(248, 250, 252)
        style = Paint.Style.FILL
      }

      var pageNum = 0
      var currentPage: PdfDocument.Page? = null
      var canvas: Canvas = Canvas()
      var cursorY = MARGIN_TOP

      fun startNewPage() {
        currentPage?.let { doc.finishPage(it) }
        pageNum++
        val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
        val page = doc.startPage(info)
        currentPage = page
        canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        // Running Header on continuation pages
        if (pageNum > 1) {
          canvas.drawText(config.title.ifBlank { project.name }, MARGIN_X, 24f, mutedPaint)
          canvas.drawLine(MARGIN_X, 29f, pageW - MARGIN_X, 29f, linePaint)
        }
        // Footer
        val footerY = pageH - 18f
        canvas.drawLine(MARGIN_X, footerY - 10f, pageW - MARGIN_X, footerY - 10f, linePaint)
        canvas.drawText("Generated by VoltLab  •  ${config.dateText}", MARGIN_X, footerY, mutedPaint)
        val pLabel = "Page $pageNum"
        canvas.drawText(pLabel, pageW - MARGIN_X - mutedPaint.measureText(pLabel), footerY, mutedPaint)

        cursorY = MARGIN_TOP
      }

      fun ensureSpace(heightNeeded: Float) {
        if (currentPage == null || cursorY + heightNeeded > pageH - MARGIN_BOTTOM) {
          startNewPage()
        }
      }

      fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        for (para in text.split('\n')) {
          val words = para.split(Regex("\\s+")).filter { it.isNotEmpty() }
          if (words.isEmpty()) {
            result.add("")
            continue
          }
          var line = StringBuilder()
          for (w in words) {
            val cand = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(cand) <= maxWidth) {
              line = StringBuilder(cand)
            } else {
              if (line.isNotEmpty()) result.add(line.toString())
              line = StringBuilder(w)
            }
          }
          if (line.isNotEmpty()) result.add(line.toString())
        }
        return result
      }

      fun drawSectionHeader(title: String) {
        ensureSpace(28f)
        cursorY += 6f
        canvas.drawText(title, MARGIN_X, cursorY, h1Paint)
        cursorY += 5f
        canvas.drawLine(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY, linePaint)
        cursorY += 12f
      }

      fun drawParagraph(text: String, paint: Paint = bodyPaint, indent: Float = 0f, lineSpacing: Float = 13f) {
        val lines = wrapText(text, paint, contentW - indent)
        for (l in lines) {
          ensureSpace(lineSpacing + 4f)
          canvas.drawText(l, MARGIN_X + indent, cursorY, paint)
          cursorY += lineSpacing
        }
      }

      // ---- Page 1 Title & Metadata Banner ----
      startNewPage()
      val bannerRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + 74f)
      canvas.drawRoundRect(bannerRect, 6f, 6f, boxBgPaint)
      canvas.drawRoundRect(bannerRect, 6f, 6f, linePaint)
      canvas.drawText(config.title.ifBlank { project.name }, MARGIN_X + 12f, cursorY + 24f, titlePaint)

      val metaParts = buildList {
        if (config.author.isNotBlank()) add("Author: ${config.author}")
        if (config.courseOrLab.isNotBlank()) add("Lab/Course: ${config.courseOrLab}")
        add("Date: ${config.dateText}")
        add("Mode: ${snapshot.analysisMode.name}")
      }
      canvas.drawText(metaParts.joinToString("   |   "), MARGIN_X + 12f, cursorY + 44f, bodyPaint)
      val countSummary = "Components: ${project.components.size}   •   Wires: ${project.wires.size}   •   Nodes: ${snapshot.nodeVoltages.size}"
      canvas.drawText(countSummary, MARGIN_X + 12f, cursorY + 61f, mutedPaint)
      cursorY += 88f

      // ---- Section 1: Vector Circuit Schematic ----
      if (config.includeSchematic && project.components.isNotEmpty()) {
        drawSectionHeader("1. Circuit Schematic")
        val diagramH = 215f
        ensureSpace(diagramH + 10f)
        val diagRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + diagramH)
        canvas.drawRoundRect(diagRect, 4f, 4f, boxBgPaint)
        canvas.drawRoundRect(diagRect, 4f, 4f, linePaint)
        drawVectorSchematic(canvas, diagRect, project)
        cursorY += diagramH + 12f
      }

      // ---- Section 2: Grouped Bill of Materials (BOM) ----
      if (config.includeBom && project.components.isNotEmpty()) {
        drawSectionHeader("2. Bill of Materials & Component Summary")
        val groups = buildBomGroups(project)

        ensureSpace(20f)
        canvas.drawText("Qty", MARGIN_X + 4f, cursorY, boldBodyPaint)
        canvas.drawText("Component Type", MARGIN_X + 38f, cursorY, boldBodyPaint)
        canvas.drawText("Value / Parameters", MARGIN_X + 200f, cursorY, boldBodyPaint)
        canvas.drawText("Designators", MARGIN_X + 345f, cursorY, boldBodyPaint)
        cursorY += 5f
        canvas.drawLine(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY, linePaint)
        cursorY += 12f

        for (g in groups) {
          val refLines = wrapText(g.labels.joinToString(", "), monoPaint, contentW - 348f)
          val rowH = max(14f, refLines.size * 11f + 4f)
          ensureSpace(rowH)
          canvas.drawText("${g.labels.size}", MARGIN_X + 6f, cursorY, monoPaint)
          canvas.drawText(g.typeName.take(26), MARGIN_X + 38f, cursorY, bodyPaint)
          canvas.drawText(g.valueDesc.take(24), MARGIN_X + 200f, cursorY, monoPaint)
          var ry = cursorY
          for (rl in refLines) {
            canvas.drawText(rl, MARGIN_X + 345f, ry, monoPaint)
            ry += 11f
          }
          cursorY += rowH
        }
        cursorY += 6f
      }

      // ---- Section 3: Simulated Operating Point & Measurements ----
      if (config.includeDcResults) {
        drawSectionHeader("3. Simulation Results (${snapshot.analysisMode.name})")
        if (snapshot.nodeVoltages.isEmpty()) {
          drawParagraph("No solved DC node voltages present in the active simulation snapshot.", mutedPaint)
        } else {
          drawParagraph("Node Voltages:", boldBodyPaint)
          for ((netId, v) in snapshot.nodeVoltages.entries.sortedBy { it.key }) {
            ensureSpace(14f)
            val netName =
              project.netLabels[netId.toString()]?.let { "$it (Net $netId)" }
                ?: if (netId == 0) "GND (Net 0)" else "Net $netId"
            canvas.drawText(netName, MARGIN_X + 10f, cursorY, bodyPaint)
            canvas.drawText(UnitFormatter.formatSI(v, "V", 3), MARGIN_X + 210f, cursorY, monoPaint)
            cursorY += 13f
          }
          cursorY += 6f
        }

        val activeStates =
          project.components.mapNotNull { c ->
            val st = snapshot.componentStates[c.id] ?: return@mapNotNull null
            if (c.typeId in setOf("ground", "junction")) return@mapNotNull null
            c to st
          }
        if (activeStates.isNotEmpty()) {
          drawParagraph("Component Branch Measurements:", boldBodyPaint)
          ensureSpace(16f)
          canvas.drawText("Part", MARGIN_X + 10f, cursorY, boldBodyPaint)
          canvas.drawText("Voltage Drop", MARGIN_X + 110f, cursorY, boldBodyPaint)
          canvas.drawText("Current", MARGIN_X + 230f, cursorY, boldBodyPaint)
          canvas.drawText("Power", MARGIN_X + 350f, cursorY, boldBodyPaint)
          cursorY += 13f
          for ((c, st) in activeStates) {
            ensureSpace(13f)
            canvas.drawText(c.label, MARGIN_X + 10f, cursorY, monoPaint)
            canvas.drawText(UnitFormatter.formatSI(st.voltageDropVolts, "V", 3), MARGIN_X + 110f, cursorY, monoPaint)
            canvas.drawText(UnitFormatter.formatSI(st.branchCurrentAmps, "A", 3), MARGIN_X + 230f, cursorY, monoPaint)
            canvas.drawText(UnitFormatter.formatSI(st.powerWatts, "W", 3), MARGIN_X + 350f, cursorY, monoPaint)
            cursorY += 12.5f
          }
          cursorY += 6f
        }

        // Transient waveform measurements if oscilloscope buffer has data
        if (snapshot.oscilloscopeHistory.size >= 4) {
          val channels = snapshot.oscilloscopeHistory.flatMap { it.channelVoltages.keys }.distinct().take(4)
          if (channels.isNotEmpty()) {
            drawParagraph("Waveform Measurements:", boldBodyPaint)
            for (ch in channels) {
              val (ts, vs) = SignalProcessing.extractSeries(snapshot.oscilloscopeHistory, ch, useCurrent = false)
              val m = SignalProcessing.measureWaveform(ts, vs)
              val freqStr = if (m.frequencyHz > 0.0) UnitFormatter.formatSI(m.frequencyHz, "Hz", 2) else "DC/Aperiodic"
              drawParagraph(
                "$ch: Vpp=${UnitFormatter.formatSI(m.peakToPeak, "V", 2)}, " +
                  "Vrms=${UnitFormatter.formatSI(m.rms, "V", 2)}, " +
                  "Max=${UnitFormatter.formatSI(m.max, "V", 2)}, f=$freqStr",
                monoPaint,
                indent = 10f,
              )
            }
          }
        }
      }

      // ---- Section 4: Vector Waveforms, Bode & Phasor Diagrams ----
      if (config.includePlots) {
        val hasTransient = snapshot.oscilloscopeHistory.size >= 2
        val hasBode = snapshot.acSweepPoints.size >= 2
        val phasorResult =
          AcPhasorSolver.analyze(project, AcPhasorSolver.defaultFrequencyFor(project), PhasorConvention.RMS)
            .takeIf { it.converged && it.nodePhasors.isNotEmpty() }

        if (hasTransient || hasBode || phasorResult != null) {
          drawSectionHeader("4. Waveform, Frequency & Phasor Plots")
          if (hasTransient) {
            val plotH = 145f
            ensureSpace(plotH + 18f)
            canvas.drawText("Transient Oscilloscope Waveforms", MARGIN_X, cursorY, boldBodyPaint)
            cursorY += 10f
            val plotRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + plotH)
            drawTransientPlotPdf(canvas, plotRect, snapshot, bodyPaint, mutedPaint)
            cursorY += plotH + 14f
          }
          if (hasBode) {
            val plotH = 145f
            ensureSpace(plotH + 18f)
            canvas.drawText("AC Frequency Response (Bode Magnitude & Phase)", MARGIN_X, cursorY, boldBodyPaint)
            cursorY += 10f
            val plotRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + plotH)
            drawBodePlotPdf(canvas, plotRect, snapshot, mutedPaint)
            cursorY += plotH + 14f
          }
          if (phasorResult != null) {
            val plotH = 155f
            ensureSpace(plotH + 34f)
            canvas.drawText(
              "AC Phasor Analysis @ ${UnitFormatter.formatSI(phasorResult.frequencyHz, "Hz", 2)} (RMS)",
              MARGIN_X,
              cursorY,
              boldBodyPaint,
            )
            cursorY += 10f
            val plotRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + plotH)
            drawPhasorPlotPdf(canvas, plotRect, phasorResult.nodePhasors.map { it.netName.substringBefore(" (") to it.voltagePhasor }, mutedPaint)
            cursorY += plotH + 8f
            drawParagraph(
              "Real Power P = ${UnitFormatter.formatSI(phasorResult.totalRealPowerWatts, "W", 3)}  |  " +
                "Reactive Q = ${UnitFormatter.formatSI(phasorResult.totalReactivePowerVar, "VAR", 3)}  |  " +
                "PF = ${phasorResult.powerFactor?.let { String.format(Locale.US, "%.3f", it) } ?: "—"}",
              monoPaint,
              indent = 6f,
            )
          }
        }
      }

      // ---- Section 5: Step-by-Step Mathematical Derivations & Comparison ----
      if (config.includeMathDerivations) {
        val mathResult = CircuitMathSolver.solve(project, snapshot, MathAnalysisTopic.AUTO_OVERVIEW)
        if (mathResult.steps.isNotEmpty() || mathResult.comparisons.isNotEmpty()) {
          drawSectionHeader("5. Analytical Derivations & Theoretical Comparison")
          for (lim in mathResult.limitations) {
            drawParagraph("Note: $lim", mutedPaint)
          }
          for (step in mathResult.steps) {
            ensureSpace(44f)
            drawParagraph("${step.stepNumber}. ${step.title}", boldBodyPaint)
            if (step.equationLatex.isNotBlank()) {
              val readableFormula = com.example.ui.components.VoltLabLatexParser.formatReadableFormula(step.equationLatex)
              drawParagraph(readableFormula, monoPaint, indent = 10f)
            }
            if (step.substitutionText.isNotBlank()) {
              drawParagraph(step.substitutionText, monoPaint, indent = 10f)
            }
            drawParagraph("Result: ${step.resultSummary}", boldBodyPaint, indent = 10f)
            cursorY += 4f
          }
          if (mathResult.comparisons.isNotEmpty()) {
            ensureSpace(28f)
            drawParagraph("Theoretical vs. Simulated Verification:", boldBodyPaint)
            for (row in mathResult.comparisons) {
              val errStr = row.percentError?.let { String.format(Locale.US, "%.2f%%", it) } ?: "N/A (0 ref)"
              drawParagraph(
                "${row.quantityLabel}: Theory=${UnitFormatter.formatSI(row.theoreticalValue, row.unit, 3)}, " +
                  "Sim=${UnitFormatter.formatSI(row.simulatedValue, row.unit, 3)}, " +
                  "Err=$errStr",
                monoPaint,
                indent = 10f,
              )
            }
          }
        }
      }

      // ---- Section 6: Warnings, Component Stress & Lab Notes ----
      val stress = OverstressAnalyzer.analyze(project, snapshot)
      val activeAlerts =
        stress.reportsByComponentId.values.filter { it.overallStatus == StressLevel.EXCEEDING || it.overallStatus == StressLevel.APPROACHING }
      if ((config.includeSafetyWarnings && (activeAlerts.isNotEmpty() || snapshot.warnings.isNotEmpty())) || config.notes.isNotBlank()) {
        drawSectionHeader("6. Diagnostics, Safety Checks & Lab Notes")
        if (config.includeSafetyWarnings) {
          for (rep in activeAlerts) {
            drawParagraph("• [${rep.overallStatus.name}] ${rep.componentLabel}: ${rep.checks.joinToString("; ") { it.explanation }}", bodyPaint)
          }
          for (w in snapshot.warnings) {
            drawParagraph("• [${w.severity.name}] ${w.message}", bodyPaint)
          }
          if (activeAlerts.isEmpty() && snapshot.warnings.isEmpty()) {
            drawParagraph("All simulated components operating within rated limits; no topology errors detected.", bodyPaint)
          }
        }
        if (config.notes.isNotBlank()) {
          cursorY += 6f
          drawParagraph("Observations & Conclusions:", boldBodyPaint)
          drawParagraph(config.notes, bodyPaint, indent = 8f)
        }
      }

      currentPage?.let { doc.finishPage(it) }
      doc.writeTo(outputStream)
      outputStream.flush()
    } finally {
      doc.close()
    }
  }

  suspend fun writePdfToFile(
    context: Context,
    fileName: String,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val safeName = CircuitExporter.sanitizeExportFileName(fileName)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val target = File(exportDir, safeName)
        target.outputStream().use { out ->
          writeToStream(out, project, snapshot, config)
        }
        target
      }
    }

  suspend fun writePdfToUri(
    context: Context,
    uri: Uri,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          writeToStream(out, project, snapshot, config)
        } ?: error("Unable to open PDF destination URI.")
      }
    }

  suspend fun sharePdfReportAsync(
    context: Context,
    fileName: String,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
    chooserTitle: String,
  ): Result<Unit> =
    runCatching {
      val file = writePdfToFile(context, fileName, project, snapshot, config).getOrThrow()
      val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = "application/pdf"
          putExtra(Intent.EXTRA_STREAM, contentUri)
          putExtra(Intent.EXTRA_SUBJECT, config.title.ifBlank { project.name })
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      withContext(Dispatchers.Main) {
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
      }
    }

  // ---- Shared BOM & Vector Canvas Renderers (PDF + DOCX) ----

  internal fun buildBomGroups(project: CircuitProject): List<LabBomGroup> {
    val groups = linkedMapOf<String, LabBomGroup>()
    for (c in project.components) {
      if (c.typeId == "junction") continue
      val def = ComponentCatalog.resolve(c, project.subcircuitDefinitions)
      val typeName = def?.name ?: c.typeId
      val paramSummary =
        def?.params?.take(2)?.joinToString(", ") { p ->
          val v = UnitFormatter.getDouble(def, c.params, p.key)
          if (p.unit.isNotBlank() && v.isFinite()) UnitFormatter.formatSI(v, p.unit, 2)
          else c.params[p.key] ?: p.defaultValue
        }.orEmpty()
      val key = "$typeName|$paramSummary"
      val g = groups.getOrPut(key) { LabBomGroup(typeName, paramSummary.ifBlank { "—" }, mutableListOf()) }
      g.labels.add(c.label)
    }
    return groups.values.toList()
  }

  internal fun renderDiagramPng(
    widthPt: Float,
    heightPt: Float,
    scale: Float = 2.4f,
    drawBlock: (Canvas, RectF) -> Unit,
  ): ByteArray {
    val pxW = (widthPt * scale).toInt().coerceAtLeast(100)
    val pxH = (heightPt * scale).toInt().coerceAtLeast(80)
    val bmp = android.graphics.Bitmap.createBitmap(pxW, pxH, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.eraseColor(Color.WHITE)
    val canvas = Canvas(bmp)
    canvas.scale(scale, scale)
    val bounds = RectF(2f, 2f, widthPt - 2f, heightPt - 2f)
    drawBlock(canvas, bounds)
    val bos = ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
    bmp.recycle()
    return bos.toByteArray()
  }

  internal fun createDefaultPlotPaints(): Pair<Paint, Paint> {
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(30, 41, 59)
      textSize = 9.5f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(100, 116, 139)
      textSize = 8.2f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    return body to muted
  }

  internal fun drawVectorSchematic(
    canvas: Canvas,
    bounds: RectF,
    project: CircuitProject,
  ) {
    if (project.components.isEmpty()) return
    val minX = project.components.minOf { it.x } - 3f
    val maxX = project.components.maxOf { it.x } + 3f
    val minY = project.components.minOf { it.y } - 3f
    val maxY = project.components.maxOf { it.y } + 3f
    val worldW = (maxX - minX).coerceAtLeast(8f)
    val worldH = (maxY - minY).coerceAtLeast(6f)
    val pad = 16f
    val scale = minOf((bounds.width() - 2f * pad) / worldW, (bounds.height() - 2f * pad) / worldH)
    val ox = bounds.centerX() - (minX + maxX) * 0.5f * scale
    val oy = bounds.centerY() - (minY + maxY) * 0.5f * scale
    fun px(x: Float) = ox + x * scale
    fun py(y: Float) = oy + y * scale

    val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(37, 99, 235)
      strokeWidth = 1.3f
      style = Paint.Style.STROKE
    }
    val compFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.FILL
    }
    val compStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(15, 23, 42)
      strokeWidth = 1.2f
      style = Paint.Style.STROKE
    }
    val gndStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(5, 150, 105)
      strokeWidth = 1.3f
      style = Paint.Style.STROKE
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(15, 23, 42)
      textSize = 7.5f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(220, 38, 38)
      style = Paint.Style.FILL
    }

    val compById = project.components.associateBy { it.id }
    val routes =
      runCatching {
        GeometryHelper.routeAllWires(
          wires = project.wires,
          components = project.components,
          catalog = ComponentCatalog::find,
          resolveComponent = { c -> ComponentCatalog.resolve(c, project.subcircuitDefinitions) },
        )
      }.getOrDefault(emptyMap())
    for (w in project.wires) {
      val pts = routes[w.id]
      if (pts != null && pts.size >= 2) {
        val path = Path()
        pts.forEachIndexed { i, pt ->
          val sx = px(pt.x); val sy = py(pt.y)
          if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        }
        canvas.drawPath(path, wirePaint)
      } else {
        val c1 = compById[w.fromComponentId] ?: continue
        val c2 = compById[w.toComponentId] ?: continue
        val d1 = ComponentCatalog.resolve(c1, project.subcircuitDefinitions) ?: continue
        val d2 = ComponentCatalog.resolve(c2, project.subcircuitDefinitions) ?: continue
        val p1 = d1.pins.firstOrNull { it.id == w.fromPinId }?.let { GeometryHelper.pinWorldPosition(c1, it) } ?: continue
        val p2 = d2.pins.firstOrNull { it.id == w.toPinId }?.let { GeometryHelper.pinWorldPosition(c2, it) } ?: continue
        canvas.drawLine(px(p1.x), py(p1.y), px(p2.x), py(p2.y), wirePaint)
      }
    }

    for (c in project.components) {
      val cx = px(c.x)
      val cy = py(c.y)
      if (c.typeId == "junction") {
        canvas.drawCircle(cx, cy, 2.5f, pinPaint)
        continue
      }
      if (c.typeId == "ground") {
        canvas.drawLine(cx, cy - 6f, cx, cy + 2f, gndStroke)
        canvas.drawLine(cx - 7f, cy + 2f, cx + 7f, cy + 2f, gndStroke)
        canvas.drawLine(cx - 4f, cy + 5f, cx + 4f, cy + 5f, gndStroke)
        canvas.drawLine(cx - 1.5f, cy + 8f, cx + 1.5f, cy + 8f, gndStroke)
        continue
      }
      val def = ComponentCatalog.resolve(c, project.subcircuitDefinitions)
      val halfW = ((def?.widthUnits ?: 2f) * 0.42f * scale).coerceIn(9f, 24f)
      val halfH = ((def?.heightUnits ?: 1.5f) * 0.42f * scale).coerceIn(6f, 20f)
      val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
      canvas.drawRoundRect(rect, 3f, 3f, compFill)
      canvas.drawRoundRect(rect, 3f, 3f, compStroke)
      canvas.drawText(c.label, cx - labelPaint.measureText(c.label) * 0.5f, rect.top - 3f, labelPaint)
      def?.pins?.forEach { p ->
        val wp = GeometryHelper.pinWorldPosition(c, p)
        canvas.drawCircle(px(wp.x), py(wp.y), 1.8f, pinPaint)
      }
    }
  }

  internal fun drawTransientPlotPdf(
    canvas: Canvas,
    bounds: RectF,
    snapshot: SimulationSnapshot,
    bodyPaint: Paint,
    mutedPaint: Paint,
  ) {
    val boxPaint = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
    val borderPaint = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 0.8f }
    val gridPaint = Paint().apply { color = Color.rgb(226, 232, 240); style = Paint.Style.STROKE; strokeWidth = 0.6f }
    canvas.drawRect(bounds, boxPaint)
    canvas.drawRect(bounds, borderPaint)
    for (i in 1..4) {
      val y = bounds.top + bounds.height() * i / 5f
      canvas.drawLine(bounds.left, y, bounds.right, y, gridPaint)
    }

    val history = snapshot.oscilloscopeHistory
    val chKeys = history.flatMap { it.channelVoltages.keys }.distinct().take(3)
    var minV = Double.POSITIVE_INFINITY
    var maxV = Double.NEGATIVE_INFINITY
    for (s in history) {
      for (k in chKeys) {
        val v = s.channelVoltages[k] ?: continue
        if (v.isFinite()) {
          if (v < minV) minV = v
          if (v > maxV) maxV = v
        }
      }
    }
    if (!minV.isFinite() || !maxV.isFinite()) { minV = -1.0; maxV = 1.0 }
    val span = (maxV - minV).coerceAtLeast(1e-4)
    val inkPalette = listOf(Color.rgb(29, 78, 216), Color.rgb(220, 38, 38), Color.rgb(5, 150, 105))

    chKeys.forEachIndexed { cIdx, ch ->
      val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkPalette[cIdx % inkPalette.size]
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
      }
      val path = Path()
      history.forEachIndexed { idx, s ->
        val nx = idx.toFloat() / (history.size - 1).coerceAtLeast(1)
        val v = s.channelVoltages[ch]?.takeIf { it.isFinite() } ?: minV
        val x = bounds.left + nx * bounds.width()
        val y = (bounds.bottom - (((v - minV) / span).toFloat() * bounds.height() * 0.84f + bounds.height() * 0.08f))
          .coerceIn(bounds.top + 2f, bounds.bottom - 2f)
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      canvas.drawPath(path, tracePaint)
      canvas.drawText(ch, bounds.left + 8f + cIdx * 95f, bounds.top + 11f, tracePaint.apply { style = Paint.Style.FILL; textSize = 8f })
    }
    val rangeLbl = "${UnitFormatter.formatSI(minV, "V", 1)} .. ${UnitFormatter.formatSI(maxV, "V", 1)}"
    canvas.drawText(rangeLbl, bounds.right - mutedPaint.measureText(rangeLbl) - 6f, bounds.bottom - 4f, mutedPaint)
  }

  internal fun drawBodePlotPdf(
    canvas: Canvas,
    bounds: RectF,
    snapshot: SimulationSnapshot,
    mutedPaint: Paint,
  ) {
    val pts = snapshot.acSweepPoints.filter { it.frequencyHz.isFinite() && it.magnitudeDb.isFinite() }.sortedBy { it.frequencyHz }
    if (pts.size < 2) return
    val boxPaint = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
    val borderPaint = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 0.8f }
    canvas.drawRect(bounds, boxPaint)
    canvas.drawRect(bounds, borderPaint)

    val fMin = pts.first().frequencyHz.coerceAtLeast(1e-6)
    val fMax = pts.last().frequencyHz.coerceAtLeast(fMin * 2.0)
    val logMin = log10(fMin)
    val logSpan = (log10(fMax) - logMin).coerceAtLeast(1.0)
    val minDb = pts.minOf { it.magnitudeDb }.coerceAtLeast(-120.0)
    val maxDb = pts.maxOf { it.magnitudeDb }.coerceAtLeast(minDb + 6.0)

    val magPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(29, 78, 216); strokeWidth = 1.6f; style = Paint.Style.STROKE
    }
    val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(217, 119, 6); strokeWidth = 1.2f; style = Paint.Style.STROKE
      pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
    }

    val magPath = Path()
    val phPath = Path()
    pts.forEachIndexed { idx, p ->
      val nx = ((log10(p.frequencyHz.coerceAtLeast(1e-6)) - logMin) / logSpan).toFloat().coerceIn(0f, 1f)
      val nm = ((p.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
      val np = (p.phaseDeg.toFloat() / 180f).coerceIn(-1f, 1f)
      val x = bounds.left + nx * bounds.width()
      val ym = (bounds.bottom - (nm * bounds.height() * 0.84f + bounds.height() * 0.08f)).coerceIn(bounds.top + 2f, bounds.bottom - 2f)
      val yp = (bounds.centerY() - np * bounds.height() * 0.40f).coerceIn(bounds.top + 2f, bounds.bottom - 2f)
      if (idx == 0) { magPath.moveTo(x, ym); phPath.moveTo(x, yp) } else { magPath.lineTo(x, ym); phPath.lineTo(x, yp) }
    }
    canvas.drawPath(magPath, magPaint)
    canvas.drawPath(phPath, phPaint)
    canvas.drawText(
      "Blue: Mag (${String.format(Locale.US, "%.1f..%.1f dB", minDb, maxDb)})   Dashed: Phase (°)   [${UnitFormatter.formatSI(fMin, "Hz", 1)} - ${UnitFormatter.formatSI(fMax, "Hz", 1)}]",
      bounds.left + 6f,
      bounds.bottom - 4f,
      mutedPaint,
    )
  }

  internal fun drawPhasorPlotPdf(
    canvas: Canvas,
    bounds: RectF,
    vectors: List<Pair<String, com.example.simulation.PhasorQuantity>>,
    mutedPaint: Paint,
  ) {
    val boxPaint = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
    val borderPaint = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 0.8f }
    val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(148, 163, 184); style = Paint.Style.STROKE; strokeWidth = 0.7f }
    canvas.drawRect(bounds, boxPaint)
    canvas.drawRect(bounds, borderPaint)

    val cx = bounds.left + bounds.height() * 0.55f
    val cy = bounds.centerY()
    val rad = bounds.height() * 0.38f
    canvas.drawCircle(cx, cy, rad, axisPaint)
    canvas.drawLine(cx - rad - 8f, cy, cx + rad + 8f, cy, axisPaint)
    canvas.drawLine(cx, cy - rad - 8f, cx, cy + rad + 8f, axisPaint)

    val maxMag = (vectors.maxOfOrNull { it.second.mag } ?: 1.0).coerceAtLeast(1e-6)
    val palette = listOf(Color.rgb(29, 78, 216), Color.rgb(220, 38, 38), Color.rgb(5, 150, 105), Color.rgb(147, 51, 234))
    var listY = bounds.top + 16f
    val tableX = cx + rad + 26f

    vectors.take(6).forEachIndexed { idx, (lbl, q) ->
      val col = palette[idx % palette.size]
      val vecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 1.6f; style = Paint.Style.STROKE }
      val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; textSize = 8.2f; typeface = Typeface.MONOSPACE }
      val frac = (q.mag / maxMag).toFloat().coerceIn(0.08f, 1f)
      val angleRad = Math.toRadians(q.angleDeg)
      val ex = cx + (rad * frac * cos(angleRad)).toFloat()
      val ey = cy - (rad * frac * sin(angleRad)).toFloat()
      canvas.drawLine(cx, cy, ex, ey, vecPaint)
      canvas.drawCircle(ex, ey, 2.2f, txtPaint)
      if (tableX < bounds.right - 80f) {
        canvas.drawText("$lbl: ${q.formatPolar("V", 2)}", tableX, listY, txtPaint)
        listY += 13f
      }
    }
    canvas.drawText("Polar Phasor Plane", bounds.left + 6f, bounds.bottom - 4f, mutedPaint)
  }
}
