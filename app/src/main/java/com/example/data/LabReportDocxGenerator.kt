package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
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
import com.example.ui.components.VoltLabLatexParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML (.docx) generator producing genuinely editable Microsoft Word documents
 * with styled headings, bordered tables, formulas, headers/footers, and embedded high-DPI PNG
 * diagrams matching [LabReportPdfGenerator].
 */
object LabReportDocxGenerator {
  const val MIME_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

  private data class EmbeddedMedia(
    val rId: String,
    val docPrId: Int,
    val fileName: String,
    val pngBytes: ByteArray,
    val widthEmu: Long,
    val heightEmu: Long,
    val altTitle: String,
  )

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
    val reportTitle = config.title.ifBlank { project.name }
    val mediaList = mutableListOf<EmbeddedMedia>()
    var nextMediaIndex = 1
    val diagramWidthPt = 480f
    val ptToEmu = 12700L

    fun attachPng(
      fileBase: String,
      widthPt: Float,
      heightPt: Float,
      altTitle: String,
      pngBytes: ByteArray,
    ): EmbeddedMedia {
      val idx = nextMediaIndex++
      val rId = "rId${10 + idx}"
      val media =
        EmbeddedMedia(
          rId = rId,
          docPrId = idx,
          fileName = "media/${fileBase}_$idx.png",
          pngBytes = pngBytes,
          widthEmu = (widthPt * ptToEmu).toLong(),
          heightEmu = (heightPt * ptToEmu).toLong(),
          altTitle = altTitle,
        )
      mediaList.add(media)
      return media
    }

    val (bodyPaint, mutedPaint) = LabReportPdfGenerator.createDefaultPlotPaints()
    val schematicMedia =
      if (config.includeSchematic && project.components.isNotEmpty()) {
        val png =
          LabReportPdfGenerator.renderDiagramPng(diagramWidthPt, 210f) { canvas, bounds ->
            LabReportPdfGenerator.drawVectorSchematic(canvas, bounds, project)
          }
        attachPng("schematic", diagramWidthPt, 210f, "Circuit Schematic", png)
      } else null

    val hasTransient = config.includePlots && snapshot.oscilloscopeHistory.size >= 2
    val hasBode = config.includePlots && snapshot.acSweepPoints.size >= 2
    val phasorResult =
      if (config.includePlots) {
        AcPhasorSolver.analyze(project, AcPhasorSolver.defaultFrequencyFor(project), PhasorConvention.RMS)
          .takeIf { it.converged && it.nodePhasors.isNotEmpty() }
      } else null

    val transientMedia =
      if (hasTransient) {
        val png =
          LabReportPdfGenerator.renderDiagramPng(diagramWidthPt, 155f) { canvas, bounds ->
            LabReportPdfGenerator.drawTransientPlotPdf(canvas, bounds, snapshot, bodyPaint, mutedPaint)
          }
        attachPng("transient", diagramWidthPt, 155f, "Transient Oscilloscope Waveforms", png)
      } else null

    val bodeMedia =
      if (hasBode) {
        val png =
          LabReportPdfGenerator.renderDiagramPng(diagramWidthPt, 155f) { canvas, bounds ->
            LabReportPdfGenerator.drawBodePlotPdf(canvas, bounds, snapshot, mutedPaint)
          }
        attachPng("bode", diagramWidthPt, 155f, "AC Frequency Response Bode Plot", png)
      } else null

    val phasorMedia =
      if (phasorResult != null) {
        val png =
          LabReportPdfGenerator.renderDiagramPng(diagramWidthPt, 165f) { canvas, bounds ->
            LabReportPdfGenerator.drawPhasorPlotPdf(
              canvas,
              bounds,
              phasorResult.nodePhasors.map { it.netName.substringBefore(" (") to it.voltagePhasor },
              mutedPaint,
            )
          }
        attachPng("phasor", diagramWidthPt, 165f, "AC Phasor Diagram", png)
      } else null

    val documentXml =
      buildDocumentXml(
        project = project,
        snapshot = snapshot,
        config = config,
        reportTitle = reportTitle,
        schematicMedia = schematicMedia,
        transientMedia = transientMedia,
        bodeMedia = bodeMedia,
        phasorResult = phasorResult,
        phasorMedia = phasorMedia,
      )

    ZipOutputStream(outputStream).use { zip ->
      writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml())
      writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
      writeZipEntry(zip, "word/_rels/document.xml.rels", buildDocumentRelsXml(mediaList))
      writeZipEntry(zip, "word/styles.xml", buildStylesXml())
      writeZipEntry(zip, "word/header1.xml", buildHeaderXml(reportTitle, config.courseOrLab))
      writeZipEntry(zip, "word/footer1.xml", buildFooterXml(config.dateText))
      writeZipEntry(zip, "word/document.xml", documentXml)
      for (m in mediaList) {
        zip.putNextEntry(ZipEntry("word/${m.fileName}"))
        zip.write(m.pngBytes)
        zip.closeEntry()
      }
      zip.finish()
    }
    outputStream.flush()
  }

  suspend fun writeDocxToFile(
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

  suspend fun writeDocxToUri(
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
        } ?: error("Unable to open Word (.docx) destination URI.")
      }
    }

  suspend fun shareDocxReportAsync(
    context: Context,
    fileName: String,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
    chooserTitle: String,
  ): Result<Unit> =
    runCatching {
      val file = writeDocxToFile(context, fileName, project, snapshot, config).getOrThrow()
      val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = MIME_TYPE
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

  private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
    zip.putNextEntry(ZipEntry(path))
    zip.write(content.toByteArray(StandardCharsets.UTF_8))
    zip.closeEntry()
  }

  private fun buildDocumentXml(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    config: LabReportConfig,
    reportTitle: String,
    schematicMedia: EmbeddedMedia?,
    transientMedia: EmbeddedMedia?,
    bodeMedia: EmbeddedMedia?,
    phasorResult: com.example.simulation.AcPhasorResult?,
    phasorMedia: EmbeddedMedia?,
  ): String {
    val body = StringBuilder()

    // Title Banner & Metadata Table
    body.append(paragraphXml(reportTitle, styleId = "ReportTitle", spacingAfter = 80))
    val subtitleMeta = "Project: ${project.name}   •   Analysis Mode: ${snapshot.analysisMode.name}   •   Date: ${config.dateText}"
    body.append(paragraphXml(subtitleMeta, styleId = "MutedLine", spacingAfter = 140))

    val metaRows =
      buildList {
        if (config.author.isNotBlank()) add(listOf("Student / Author", config.author, "Date", config.dateText))
        else add(listOf("Date", config.dateText, "Analysis Mode", snapshot.analysisMode.name))
        if (config.courseOrLab.isNotBlank()) {
          add(listOf("Course / Lab", config.courseOrLab, "Topology", "${project.components.size} parts, ${project.wires.size} wires"))
        } else {
          add(listOf("Components", "${project.components.size}", "Wires / Solved Nets", "${project.wires.size} wires / ${snapshot.nodeVoltages.size} nets"))
        }
      }
    body.append(
      tableXml(
        headers = emptyList(),
        rows = metaRows,
        colWidthsTwips = listOf(2100, 2700, 2100, 2700),
        boldFirstCol = true,
      ),
    )

    // Section 1: Circuit Schematic
    if (schematicMedia != null) {
      body.append(heading1Xml("1. Circuit Schematic"))
      body.append(imageParagraphXml(schematicMedia))
      body.append(paragraphXml("Figure 1: Schematic diagram for ${project.name} (${project.components.size} components, ${project.wires.size} wires).", styleId = "CaptionLine", spacingAfter = 140))
    }

    // Section 2: Bill of Materials
    if (config.includeBom && project.components.isNotEmpty()) {
      body.append(heading1Xml("2. Bill of Materials & Component Summary"))
      val bomGroups = LabReportPdfGenerator.buildBomGroups(project)
      val bomRows =
        bomGroups.map { g ->
          listOf(g.labels.size.toString(), g.typeName, g.valueDesc, g.labels.joinToString(", "))
        }
      body.append(
        tableXml(
          headers = listOf("Qty", "Component Type", "Value / Parameters", "Designators"),
          rows = bomRows,
          colWidthsTwips = listOf(800, 3100, 2800, 2900),
          monoCols = setOf(0, 2, 3),
        ),
      )
    }

    // Section 3: Simulation Results
    if (config.includeDcResults) {
      body.append(heading1Xml("3. Simulation Results (${snapshot.analysisMode.name})"))
      if (snapshot.nodeVoltages.isEmpty()) {
        body.append(paragraphXml("No solved DC node voltages present in the active simulation snapshot.", styleId = "MutedLine"))
      } else {
        body.append(heading2Xml("Node Voltages"))
        val nodeRows =
          snapshot.nodeVoltages.entries.sortedBy { it.key }.map { (netId, v) ->
            val netName =
              project.netLabels[netId.toString()]?.let { "$it (Net $netId)" }
                ?: if (netId == 0) "GND (Net 0)" else "Net $netId"
            listOf(netName, UnitFormatter.formatSI(v, "V", 3))
          }
        body.append(
          tableXml(
            headers = listOf("Electrical Node", "Voltage"),
            rows = nodeRows,
            colWidthsTwips = listOf(5600, 4000),
            monoCols = setOf(1),
          ),
        )
      }

      val activeStates =
        project.components.mapNotNull { c ->
          val st = snapshot.componentStates[c.id] ?: return@mapNotNull null
          if (c.typeId in setOf("ground", "junction")) return@mapNotNull null
          c to st
        }
      if (activeStates.isNotEmpty()) {
        body.append(heading2Xml("Component Branch Measurements"))
        val branchRows =
          activeStates.map { (c, st) ->
            listOf(
              c.label,
              UnitFormatter.formatSI(st.voltageDropVolts, "V", 3),
              UnitFormatter.formatSI(st.branchCurrentAmps, "A", 3),
              UnitFormatter.formatSI(st.powerWatts, "W", 3),
            )
          }
        body.append(
          tableXml(
            headers = listOf("Part", "Voltage Drop", "Current", "Power"),
            rows = branchRows,
            colWidthsTwips = listOf(2200, 2500, 2500, 2400),
            monoCols = setOf(0, 1, 2, 3),
          ),
        )
      }

      if (snapshot.oscilloscopeHistory.size >= 4) {
        val channels = snapshot.oscilloscopeHistory.flatMap { it.channelVoltages.keys }.distinct().take(4)
        if (channels.isNotEmpty()) {
          body.append(heading2Xml("Waveform Measurements"))
          val wfRows =
            channels.map { ch ->
              val (ts, vs) = SignalProcessing.extractSeries(snapshot.oscilloscopeHistory, ch, useCurrent = false)
              val m = SignalProcessing.measureWaveform(ts, vs)
              val freqStr = if (m.frequencyHz > 0.0) UnitFormatter.formatSI(m.frequencyHz, "Hz", 2) else "DC / Aperiodic"
              listOf(
                ch,
                UnitFormatter.formatSI(m.peakToPeak, "V", 2),
                UnitFormatter.formatSI(m.rms, "V", 2),
                UnitFormatter.formatSI(m.max, "V", 2),
                freqStr,
              )
            }
          body.append(
            tableXml(
              headers = listOf("Channel", "Vpp", "Vrms", "Max", "Frequency"),
              rows = wfRows,
              colWidthsTwips = listOf(1800, 1950, 1950, 1950, 1950),
              monoCols = setOf(0, 1, 2, 3, 4),
            ),
          )
        }
      }
    }

    // Section 4: Waveform, Frequency & Phasor Plots
    if (transientMedia != null || bodeMedia != null || phasorMedia != null) {
      body.append(heading1Xml("4. Waveform, Frequency & Phasor Plots"))
      var figIndex = if (schematicMedia != null) 2 else 1
      if (transientMedia != null) {
        body.append(heading2Xml("Transient Oscilloscope Waveforms"))
        body.append(imageParagraphXml(transientMedia))
        body.append(paragraphXml("Figure ${figIndex++}: Simulated time-domain voltage waveforms.", styleId = "CaptionLine", spacingAfter = 120))
      }
      if (bodeMedia != null) {
        body.append(heading2Xml("AC Frequency Response (Bode Magnitude & Phase)"))
        body.append(imageParagraphXml(bodeMedia))
        body.append(paragraphXml("Figure ${figIndex++}: Magnitude (dB) and phase (°) frequency sweep.", styleId = "CaptionLine", spacingAfter = 120))
      }
      if (phasorMedia != null && phasorResult != null) {
        body.append(heading2Xml("AC Phasor Analysis @ ${UnitFormatter.formatSI(phasorResult.frequencyHz, "Hz", 2)} (RMS)"))
        body.append(imageParagraphXml(phasorMedia))
        body.append(paragraphXml("Figure ${figIndex}: Polar phasor plane for node voltages.", styleId = "CaptionLine", spacingAfter = 60))
        body.append(
          paragraphXml(
            "Real Power P = ${UnitFormatter.formatSI(phasorResult.totalRealPowerWatts, "W", 3)}   |   " +
              "Reactive Power Q = ${UnitFormatter.formatSI(phasorResult.totalReactivePowerVar, "VAR", 3)}   |   " +
              "PF = ${phasorResult.powerFactor?.let { String.format(Locale.US, "%.3f", it) } ?: "—"}",
            styleId = "CodeBlockLine",
            spacingAfter = 120,
          ),
        )
      }
    }

    // Section 5: Analytical Derivations & Theoretical Comparison
    if (config.includeMathDerivations) {
      val mathResult = CircuitMathSolver.solve(project, snapshot, MathAnalysisTopic.AUTO_OVERVIEW)
      if (mathResult.steps.isNotEmpty() || mathResult.comparisons.isNotEmpty()) {
        if (transientMedia != null || bodeMedia != null || phasorMedia != null || schematicMedia != null) {
          body.append(pageBreakXml())
        }
        body.append(heading1Xml("5. Analytical Derivations & Theoretical Comparison"))
        for (lim in mathResult.limitations) {
          body.append(paragraphXml("Note: $lim", styleId = "MutedLine", spacingAfter = 80))
        }
        for (step in mathResult.steps) {
          body.append(heading2Xml("${step.stepNumber}. ${step.title}"))
          if (step.equationLatex.isNotBlank()) {
            val readableFormula = VoltLabLatexParser.formatReadableFormula(step.equationLatex)
            body.append(paragraphXml(readableFormula, styleId = "CodeBlockLine", spacingAfter = 40))
          }
          if (step.substitutionText.isNotBlank()) {
            body.append(paragraphXml(step.substitutionText, styleId = "CodeBlockLine", spacingAfter = 40))
          }
          body.append(paragraphXml("Result: ${step.resultSummary}", styleId = "StrongBody", spacingAfter = 100))
        }
        if (mathResult.comparisons.isNotEmpty()) {
          body.append(heading2Xml("Theoretical vs. Simulated Verification"))
          val compRows =
            mathResult.comparisons.map { row ->
              val errStr = row.percentError?.let { String.format(Locale.US, "%.2f%%", it) } ?: "N/A (0 ref)"
              listOf(
                row.quantityLabel,
                UnitFormatter.formatSI(row.theoreticalValue, row.unit, 3),
                UnitFormatter.formatSI(row.simulatedValue, row.unit, 3),
                errStr,
              )
            }
          body.append(
            tableXml(
              headers = listOf("Quantity", "Theoretical", "Simulated", "% Error"),
              rows = compRows,
              colWidthsTwips = listOf(3300, 2200, 2200, 1900),
              monoCols = setOf(1, 2, 3),
            ),
          )
        }
      }
    }

    // Section 6: Diagnostics, Safety Checks & Lab Notes
    val stress = OverstressAnalyzer.analyze(project, snapshot)
    val activeAlerts =
      stress.reportsByComponentId.values.filter {
        it.overallStatus == StressLevel.EXCEEDING || it.overallStatus == StressLevel.APPROACHING
      }
    if ((config.includeSafetyWarnings && (activeAlerts.isNotEmpty() || snapshot.warnings.isNotEmpty())) || config.notes.isNotBlank() || config.includeSafetyWarnings) {
      body.append(heading1Xml("6. Diagnostics, Safety Checks & Lab Notes"))
      if (config.includeSafetyWarnings) {
        for (rep in activeAlerts) {
          body.append(paragraphXml("• [${rep.overallStatus.name}] ${rep.componentLabel}: ${rep.checks.joinToString("; ") { it.explanation }}", spacingAfter = 60))
        }
        for (w in snapshot.warnings) {
          body.append(paragraphXml("• [${w.severity.name}] ${w.message}", spacingAfter = 60))
        }
        if (activeAlerts.isEmpty() && snapshot.warnings.isEmpty()) {
          body.append(paragraphXml("All simulated components operating within rated limits; no topology errors detected.", spacingAfter = 80))
        }
      }
      if (config.notes.isNotBlank()) {
        body.append(heading2Xml("Observations & Conclusions"))
        for (line in config.notes.replace("\r\n", "\n").split('\n')) {
          body.append(paragraphXml(line.ifBlank { " " }, spacingAfter = 60))
        }
      }
    }

    val (pgWTwips, pgHTwips) =
      when (config.pageSize) {
        LabReportPageSize.A4 -> 11906 to 16838
        LabReportPageSize.LETTER -> 12240 to 15840
      }

    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append('\n')
      append(
        """
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                    xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                    xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
          <w:body>
        """.trimIndent(),
      )
      append('\n')
      append(body)
      append('\n')
      append(
        """
            <w:sectPr>
              <w:headerReference w:type="default" r:id="rId2"/>
              <w:footerReference w:type="default" r:id="rId3"/>
              <w:pgSz w:w="$pgWTwips" w:h="$pgHTwips"/>
              <w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080" w:header="540" w:footer="540" w:gutter="0"/>
            </w:sectPr>
          </w:body>
        </w:document>
        """.trimIndent(),
      )
    }
  }

  private fun heading1Xml(title: String): String =
    """
    <w:p>
      <w:pPr>
        <w:pStyle w:val="Heading1"/>
        <w:keepNext/>
        <w:pBdr><w:bottom w:val="single" w:sz="6" w:space="4" w:color="CBD5E1"/></w:pBdr>
        <w:spacing w:before="220" w:after="100"/>
      </w:pPr>
      <w:r><w:t xml:space="preserve">${escapeXml(title)}</w:t></w:r>
    </w:p>
    """.trimIndent()

  private fun heading2Xml(title: String): String =
    """
    <w:p>
      <w:pPr>
        <w:pStyle w:val="Heading2"/>
        <w:keepNext/>
        <w:spacing w:before="140" w:after="60"/>
      </w:pPr>
      <w:r><w:t xml:space="preserve">${escapeXml(title)}</w:t></w:r>
    </w:p>
    """.trimIndent()

  private fun paragraphXml(
    text: String,
    styleId: String = "Normal",
    spacingAfter: Int = 80,
  ): String =
    """
    <w:p>
      <w:pPr>
        <w:pStyle w:val="$styleId"/>
        <w:spacing w:after="$spacingAfter"/>
      </w:pPr>
      <w:r><w:t xml:space="preserve">${escapeXml(text)}</w:t></w:r>
    </w:p>
    """.trimIndent()

  private fun pageBreakXml(): String =
    """<w:p><w:r><w:br w:type="page"/></w:r></w:p>"""

  private fun tableXml(
    headers: List<String>,
    rows: List<List<String>>,
    colWidthsTwips: List<Int>,
    monoCols: Set<Int> = emptySet(),
    boldFirstCol: Boolean = false,
  ): String {
    val sb = StringBuilder()
    sb.append(
      """
      <w:tbl>
        <w:tblPr>
          <w:tblStyle w:val="TableGrid"/>
          <w:tblW w:w="${colWidthsTwips.sum()}" w:type="dxa"/>
          <w:tblBorders>
            <w:top w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
            <w:left w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
            <w:bottom w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
            <w:right w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
            <w:insideH w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>
            <w:insideV w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>
          </w:tblBorders>
          <w:tblCellMar>
            <w:top w:w="80" w:type="dxa"/>
            <w:left w:w="110" w:type="dxa"/>
            <w:bottom w:w="80" w:type="dxa"/>
            <w:right w:w="110" w:type="dxa"/>
          </w:tblCellMar>
        </w:tblPr>
        <w:tblGrid>
      """.trimIndent(),
    )
    colWidthsTwips.forEach { w -> sb.append("""<w:gridCol w:w="$w"/>""") }
    sb.append("</w:tblGrid>")

    if (headers.isNotEmpty()) {
      sb.append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
      headers.forEachIndexed { idx, h ->
        val w = colWidthsTwips.getOrElse(idx) { 2400 }
        sb.append(
          """
          <w:tc>
            <w:tcPr>
              <w:tcW w:w="$w" w:type="dxa"/>
              <w:shd w:val="clear" w:color="auto" w:fill="E2E8F0"/>
            </w:tcPr>
            <w:p>
              <w:pPr><w:spacing w:before="0" w:after="0"/></w:pPr>
              <w:r><w:rPr><w:b/><w:color w:val="0F172A"/><w:sz w:val="19"/></w:rPr><w:t xml:space="preserve">${escapeXml(h)}</w:t></w:r>
            </w:p>
          </w:tc>
          """.trimIndent(),
        )
      }
      sb.append("</w:tr>")
    }

    rows.forEachIndexed { rIdx, row ->
      sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
      val shade = if (rIdx % 2 == 1) "F8FAFC" else "FFFFFF"
      colWidthsTwips.indices.forEach { cIdx ->
        val w = colWidthsTwips[cIdx]
        val cellVal = row.getOrNull(cIdx).orEmpty()
        val isMono = cIdx in monoCols
        val isBold = boldFirstCol && (cIdx == 0 || cIdx == 2)
        sb.append(
          """
          <w:tc>
            <w:tcPr>
              <w:tcW w:w="$w" w:type="dxa"/>
              <w:shd w:val="clear" w:color="auto" w:fill="$shade"/>
            </w:tcPr>
            <w:p>
              <w:pPr><w:spacing w:before="0" w:after="0"/></w:pPr>
              <w:r>
                <w:rPr>
                  ${if (isBold) "<w:b/>" else ""}
                  ${if (isMono) """<w:rFonts w:ascii="Consolas" w:hAnsi="Consolas"/>""" else ""}
                  <w:color w:val="1E293B"/>
                  <w:sz w:val="19"/>
                </w:rPr>
                <w:t xml:space="preserve">${escapeXml(cellVal)}</w:t>
              </w:r>
            </w:p>
          </w:tc>
          """.trimIndent(),
        )
      }
      sb.append("</w:tr>")
    }
    sb.append("</w:tbl>")
    sb.append("""<w:p><w:pPr><w:spacing w:after="100"/></w:pPr></w:p>""")
    return sb.toString()
  }

  private fun imageParagraphXml(media: EmbeddedMedia): String =
    """
    <w:p>
      <w:pPr><w:jc w:val="center"/><w:spacing w:before="60" w:after="60"/></w:pPr>
      <w:r>
        <w:drawing>
          <wp:inline distT="0" distB="0" distL="0" distR="0">
            <wp:extent cx="${media.widthEmu}" cy="${media.heightEmu}"/>
            <wp:docPr id="${media.docPrId}" name="${escapeXml(media.altTitle)}"/>
            <wp:cNvGraphicFramePr>
              <a:graphicFrameLocks xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" noChangeAspect="1"/>
            </wp:cNvGraphicFramePr>
            <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                  <pic:nvPicPr>
                    <pic:cNvPr id="${media.docPrId}" name="${escapeXml(media.fileName)}"/>
                    <pic:cNvPicPr/>
                  </pic:nvPicPr>
                  <pic:blipFill>
                    <a:blip r:embed="${media.rId}"/>
                    <a:stretch><a:fillRect/></a:stretch>
                  </pic:blipFill>
                  <pic:spPr>
                    <a:xfrm><a:off x="0" y="0"/><a:ext cx="${media.widthEmu}" cy="${media.heightEmu}"/></a:xfrm>
                    <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                  </pic:spPr>
                </pic:pic>
              </a:graphicData>
            </a:graphic>
          </wp:inline>
        </w:drawing>
      </w:r>
    </w:p>
    """.trimIndent()

  private fun buildContentTypesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
      <Default Extension="xml" ContentType="application/xml"/>
      <Default Extension="png" ContentType="image/png"/>
      <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
      <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
      <Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>
      <Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>
    </Types>""".trimIndent()

  private fun buildRootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
    </Relationships>""".trimIndent()

  private fun buildDocumentRelsXml(media: List<EmbeddedMedia>): String {
    val sb = StringBuilder()
    sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    sb.append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
    sb.append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>""")
    sb.append("""<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>""")
    for (m in media) {
      sb.append("""<Relationship Id="${m.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="${m.fileName}"/>""")
    }
    sb.append("</Relationships>")
    return sb.toString()
  }

  private fun buildStylesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
      <w:docDefaults>
        <w:rPrDefault>
          <w:rPr>
            <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>
            <w:sz w:val="20"/>
            <w:color w:val="1E293B"/>
          </w:rPr>
        </w:rPrDefault>
      </w:docDefaults>
      <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
        <w:name w:val="Normal"/>
        <w:rPr><w:sz w:val="20"/><w:color w:val="1E293B"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="ReportTitle">
        <w:name w:val="Title"/>
        <w:basedOn w:val="Normal"/>
        <w:rPr><w:b/><w:sz w:val="36"/><w:color w:val="0F172A"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="Heading1">
        <w:name w:val="heading 1"/>
        <w:basedOn w:val="Normal"/>
        <w:rPr><w:b/><w:sz w:val="26"/><w:color w:val="1D4ED8"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="Heading2">
        <w:name w:val="heading 2"/>
        <w:basedOn w:val="Normal"/>
        <w:rPr><w:b/><w:sz w:val="22"/><w:color w:val="0F172A"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="StrongBody">
        <w:name w:val="StrongBody"/>
        <w:basedOn w:val="Normal"/>
        <w:rPr><w:b/><w:sz w:val="20"/><w:color w:val="0F172A"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="MutedLine">
        <w:name w:val="MutedLine"/>
        <w:basedOn w:val="Normal"/>
        <w:rPr><w:sz w:val="18"/><w:color w:val="64748B"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="CaptionLine">
        <w:name w:val="Caption"/>
        <w:basedOn w:val="Normal"/>
        <w:pPr><w:jc w:val="center"/></w:pPr>
        <w:rPr><w:i/><w:sz w:val="17"/><w:color w:val="64748B"/></w:rPr>
      </w:style>
      <w:style w:type="paragraph" w:styleId="CodeBlockLine">
        <w:name w:val="CodeBlockLine"/>
        <w:basedOn w:val="Normal"/>
        <w:pPr><w:ind w:left="240"/><w:shd w:val="clear" w:color="auto" w:fill="F8FAFC"/></w:pPr>
        <w:rPr><w:rFonts w:ascii="Consolas" w:hAnsi="Consolas"/><w:sz w:val="19"/><w:color w:val="0F172A"/></w:rPr>
      </w:style>
      <w:style w:type="table" w:styleId="TableGrid">
        <w:name w:val="Table Grid"/>
      </w:style>
    </w:styles>""".trimIndent()

  private fun buildHeaderXml(title: String, courseOrLab: String): String {
    val label = if (courseOrLab.isNotBlank()) "$title  •  $courseOrLab" else title
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p>
    <w:pPr><w:pBdr><w:bottom w:val="single" w:sz="4" w:space="4" w:color="E2E8F0"/></w:pBdr></w:pPr>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve">${escapeXml(label)}</w:t></w:r>
  </w:p>
</w:hdr>"""
  }

  private fun buildFooterXml(dateText: String): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p>
    <w:pPr>
      <w:pBdr><w:top w:val="single" w:sz="4" w:space="4" w:color="E2E8F0"/></w:pBdr>
      <w:tabs><w:tab w:val="right" w:pos="9600"/></w:tabs>
    </w:pPr>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve">Generated by VoltLab  •  ${escapeXml(dateText)}</w:t></w:r>
    <w:r><w:tab/></w:r>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve">Page </w:t></w:r>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:fldSimple w:instr="PAGE"/></w:r>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve"> of </w:t></w:r>
    <w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:fldSimple w:instr="NUMPAGES"/></w:r>
  </w:p>
</w:ftr>"""

  private fun escapeXml(raw: String): String =
    buildString(raw.length) {
      for (ch in raw) {
        val code = ch.code
        // Strip disallowed XML 1.0 control characters
        if (code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') continue
        when (ch) {
          '&' -> append("&amp;")
          '<' -> append("&lt;")
          '>' -> append("&gt;")
          '"' -> append("&quot;")
          '\'' -> append("&apos;")
          else -> append(ch)
        }
      }
    }
}
