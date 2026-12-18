package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.model.AcFrequencyPoint
import com.example.model.CircuitProject
import com.example.model.LocalizedCatalogBundle
import com.example.model.OscilloscopeSample
import com.example.model.ParameterSweepPoint
import com.example.model.SimulationSnapshot
import com.example.model.UiStrings
import com.example.model.UnitFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

object CircuitExporter {
  fun exportSvg(project: CircuitProject): String {
    val comps = project.components
    val minX = (comps.minOfOrNull { it.x - 4f } ?: -10f)
    val maxX = (comps.maxOfOrNull { it.x + 4f } ?: 10f)
    val minY = (comps.minOfOrNull { it.y - 4f } ?: -8f)
    val maxY = (comps.maxOfOrNull { it.y + 4f } ?: 8f)
    val scale = 28f
    val pad = 40f
    val width = max(480f, (maxX - minX) * scale + pad * 2f)
    val height = max(320f, (maxY - minY) * scale + pad * 2f)

    fun sx(x: Float): Float = (x - minX) * scale + pad
    fun sy(y: Float): Float = (y - minY) * scale + pad

    val sb = StringBuilder()
    sb.appendLine("""<svg xmlns="http://www.w3.org/2000/svg" width="${width.toInt()}" height="${height.toInt()}" viewBox="0 0 ${width.toInt()} ${height.toInt()}">""")
    sb.appendLine("""  <rect width="100%" height="100%" fill="#0D1117" />""")
    sb.appendLine("""  <text x="16" y="24" fill="#E6EDF3" font-family="monospace" font-size="14" font-weight="bold">${escapeXml(project.name)}</text>""")

    val resolveComp: (com.example.model.PlacedComponent) -> com.example.model.ComponentDefinition? = {
      ComponentCatalog.resolve(it, project.subcircuitDefinitions)
    }
    val routedWires = GeometryHelper.routeAllWires(project.wires, comps, ComponentCatalog::find, resolveComponent = resolveComp)
    // Wires
    for (w in project.wires) {
      val poly = routedWires[w.id] ?: continue
      if (poly.size < 2) continue
      val ptsStr = poly.joinToString(" ") { "${sx(it.x)},${sy(it.y)}" }
      sb.appendLine("""  <polyline points="$ptsStr" fill="none" stroke="#58A6FF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" />""")
    }

    // Components
    for (c in comps) {
      val def = resolveComp(c) ?: continue
      val (bw, bh) = GeometryHelper.rotatedBounds(def, c.rotationDeg)
      val cx = sx(c.x)
      val cy = sy(c.y)
      val rw = bw * scale * 0.72f
      val rh = bh * scale * 0.72f
      sb.appendLine("""  <rect x="${cx - rw / 2f}" y="${cy - rh / 2f}" width="$rw" height="$rh" rx="6" fill="#161B22" stroke="#E6EDF3" stroke-width="1.6" />""")
      sb.appendLine("""  <text x="$cx" y="${cy - rh / 2f - 6f}" text-anchor="middle" fill="#E6EDF3" font-family="monospace" font-size="11">${escapeXml(c.label)}</text>""")
      for (p in def.pins) {
        val wp = GeometryHelper.pinWorldPosition(c, p)
        sb.appendLine("""  <circle cx="${sx(wp.x)}" cy="${sy(wp.y)}" r="3" fill="#3FB950" />""")
      }
    }

    // Annotations
    for (ann in project.annotations) {
      sb.appendLine("""  <text x="${sx(ann.x)}" y="${sy(ann.y)}" fill="#D29922" font-family="sans-serif" font-size="12">${escapeXml(ann.text)}</text>""")
    }

    sb.appendLine("</svg>")
    return sb.toString()
  }

  fun exportCsvTransient(samples: List<OscilloscopeSample>): String {
    if (samples.isEmpty()) return "time_s\n"
    val vKeys = samples.flatMap { it.channelVoltages.keys }.distinct()
    val iKeys = samples.flatMap { it.channelCurrents.keys }.distinct()
    val sb = StringBuilder()
    val headers = listOf("time_s") + vKeys.map { "V($it)" } + iKeys.map { "I($it)" }
    sb.appendLine(headers.joinToString(",") { csvCell(it) })
    for (s in samples) {
      val row =
        listOf(s.timeSec.toString()) +
          vKeys.map { k -> s.channelVoltages[k]?.toString() ?: "" } +
          iKeys.map { k -> s.channelCurrents[k]?.toString() ?: "" }
      sb.appendLine(row.joinToString(","))
    }
    return sb.toString()
  }

  fun exportCsvAcSweep(points: List<AcFrequencyPoint>): String {
    val sb = StringBuilder()
    sb.appendLine("frequency_hz,magnitude_db,phase_deg,v_out_mag")
    for (pt in points) {
      sb.appendLine("${pt.frequencyHz},${pt.magnitudeDb},${pt.phaseDeg},${pt.vOutMag}")
    }
    return sb.toString()
  }

  fun exportCsvParameterSweep(paramName: String, points: List<ParameterSweepPoint>): String {
    val sb = StringBuilder()
    sb.appendLine("${csvCell(paramName)},output_voltage_v,output_current_a,total_power_w")
    for (pt in points) {
      sb.appendLine("${pt.paramValue},${pt.outputVoltage},${pt.outputCurrent},${pt.totalPowerWatts}")
    }
    return sb.toString()
  }

  fun writePdfSchematic(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    outputStream: OutputStream,
    strings: UiStrings? = null,
    catalog: LocalizedCatalogBundle? = null,
  ) {
    val doc = PdfDocument()
    try {
      val pageInfo = PdfDocument.PageInfo.Builder(842, 595, 1).create() // A4 Landscape
      val page = doc.startPage(pageInfo)
      val canvas: Canvas = page.canvas

      val bgPaint = Paint().apply { color = Color.WHITE }
      canvas.drawRect(0f, 0f, 842f, 595f, bgPaint)

      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0D1117")
        textSize = 18f
        isFakeBoldText = true
      }
      val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4B5563")
        textSize = 11f
      }
      val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        strokeWidth = 2.2f
        style = Paint.Style.STROKE
      }
      val boxFill = Paint().apply {
        color = Color.parseColor("#F3F4F6")
        style = Paint.Style.FILL
      }
      val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111827")
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
      }
      val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111827")
        textSize = 10f
        textAlign = Paint.Align.CENTER
      }

      val projTitle = catalog?.projectDisplayName(project) ?: project.name
      canvas.drawText(
        strings?.format("export_pdf_title", projTitle) ?: "VoltLab Schematic: $projTitle",
        32f,
        34f,
        titlePaint,
      )
      val powerStr = UnitFormatter.formatSI(snapshot.totalPowerWatts, "W", 2)
      canvas.drawText(
        strings?.format(
          "export_pdf_stats",
          project.components.size,
          project.wires.size,
          powerStr,
          snapshot.nodeVoltages.size,
        ) ?: "Parts: ${project.components.size}   Wires: ${project.wires.size}   Total Power: $powerStr   Nets: ${snapshot.nodeVoltages.size}",
        32f,
        52f,
        subPaint,
      )

      val comps = project.components
      val minX = comps.minOfOrNull { it.x - 3f } ?: -8f
      val maxX = comps.maxOfOrNull { it.x + 3f } ?: 8f
      val minY = comps.minOfOrNull { it.y - 3f } ?: -6f
      val maxY = comps.maxOfOrNull { it.y + 3f } ?: 6f
      val drawW = 760f
      val drawH = 420f
      val spanX = max(4f, maxX - minX)
      val spanY = max(4f, maxY - minY)
      val scale = min(drawW / spanX, drawH / spanY).coerceIn(10f, 34f)
      val offX = 41f + (drawW - spanX * scale) * 0.5f - minX * scale
      val offY = 76f + (drawH - spanY * scale) * 0.5f - minY * scale
      val resolveComp: (com.example.model.PlacedComponent) -> com.example.model.ComponentDefinition? = {
        ComponentCatalog.resolve(it, project.subcircuitDefinitions)
      }
      val routedWires = GeometryHelper.routeAllWires(project.wires, comps, ComponentCatalog::find, resolveComponent = resolveComp)

      for (w in project.wires) {
        val poly = routedWires[w.id] ?: continue
        for (i in 0 until poly.size - 1) {
          canvas.drawLine(
            offX + poly[i].x * scale,
            offY + poly[i].y * scale,
            offX + poly[i + 1].x * scale,
            offY + poly[i + 1].y * scale,
            wirePaint,
          )
        }
      }

      for (c in comps) {
        val def = resolveComp(c) ?: continue
        val (bw, bh) = GeometryHelper.rotatedBounds(def, c.rotationDeg)
        val cx = offX + c.x * scale
        val cy = offY + c.y * scale
        val hw = bw * scale * 0.36f
        val hh = bh * scale * 0.36f
        canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, 5f, 5f, boxFill)
        canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, 5f, 5f, boxStroke)
        canvas.drawText(c.label, cx, cy - hh - 4f, labelPaint)
      }

      for (ann in project.annotations) {
        canvas.drawText(ann.text, offX + ann.x * scale, offY + ann.y * scale, subPaint)
      }

      // Footer BOM strip
      val bomSummary =
        comps.take(8).joinToString("  |  ") { comp ->
          val def = resolveComp(comp)
          val partName = def?.let { catalog?.componentName(it) ?: it.name } ?: comp.typeId
          "${comp.label}: $partName"
        }
      canvas.drawText(bomSummary, 32f, 560f, subPaint)

      doc.finishPage(page)
      doc.writeTo(outputStream)
    } finally {
      doc.close()
    }
  }

  suspend fun writeTextToUri(
    context: Context,
    uri: Uri,
    contentProvider: () -> String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val content = contentProvider()
        val stream =
          context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Unable to open destination stream")
        stream.bufferedWriter().use { writer ->
          writer.write(content)
        }
      }
    }

  suspend fun writePdfToUri(
    context: Context,
    uri: Uri,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    strings: UiStrings? = null,
    catalog: LocalizedCatalogBundle? = null,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val stream =
          context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Unable to open PDF destination stream")
        stream.use { out ->
          writePdfSchematic(project, snapshot, out, strings = strings, catalog = catalog)
        }
      }
    }

  suspend fun readTextFromUri(
    context: Context,
    uri: Uri,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val stream =
          context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open source stream")
        stream.bufferedReader().use { it.readText() }
      }
    }

  suspend fun readBytesFromUri(
    context: Context,
    uri: Uri,
    maxBytes: Int = 25 * 1024 * 1024,
  ): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      runCatching {
        val stream =
          context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open source stream")
        stream.use { input ->
          val buf = ByteArray(8192)
          val out = java.io.ByteArrayOutputStream()
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            if (out.size() + read > maxBytes) {
              throw IOException("Selected file exceeds ${maxBytes / (1024 * 1024)} MB limit")
            }
            out.write(buf, 0, read)
          }
          out.toByteArray()
        }
      }
    }

  suspend fun shareTextFileAsync(
    context: Context,
    fileName: String,
    mimeType: String,
    contentProvider: () -> String,
    chooserTitle: String? = null,
    subject: String? = null,
  ): Result<Unit> =
    runCatching {
      val safeName = sanitizeExportFileName(fileName)
      val file =
        withContext(Dispatchers.IO) {
          val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
          val outFile = File(exportDir, safeName)
          outFile.writeText(contentProvider())
          outFile
        }
      withContext(Dispatchers.Main.immediate) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent =
          Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!subject.isNullOrBlank()) {
              putExtra(Intent.EXTRA_SUBJECT, subject)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
        context.startActivity(Intent.createChooser(intent, chooserTitle ?: "Share $safeName"))
      }
    }

  fun shareTextFile(
    context: Context,
    fileName: String,
    mimeType: String,
    content: String,
    chooserTitle: String? = null,
  ): Result<Unit> =
    runCatching {
      val safeName = sanitizeExportFileName(fileName)
      val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
      val file = File(exportDir, safeName)
      file.writeText(content)
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = mimeType
          putExtra(Intent.EXTRA_STREAM, uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(Intent.createChooser(intent, chooserTitle ?: "Share $safeName"))
    }

  fun sanitizeExportFileName(fileName: String): String =
    fileName.substringAfterLast('/').substringAfterLast('\\')
      .replace(Regex("\\.{2,}"), ".")
      .replace(Regex("[^A-Za-z0-9._-]"), "_")
      .trim('.')
      .ifBlank { "export.txt" }

  private fun escapeXml(s: String): String =
    s.replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")

  private fun csvCell(s: String): String {
    val sanitized =
      if (s.isNotEmpty() && s[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) "'$s" else s
    return if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains("\n") || sanitized.contains("\r")) {
      "\"${sanitized.replace("\"", "\"\"")}\""
    } else {
      sanitized
    }
  }
}
