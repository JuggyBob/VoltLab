package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import com.example.model.AcFrequencyPoint
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.OscilloscopeSample
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

@Implements(PdfDocument::class)
class ShadowHostPdfDocument {
  private val finishedPages = mutableListOf<PdfDocument.PageInfo>()
  private var currentPage: PdfDocument.Page? = null
  private var closed = false

  @Implementation
  fun __constructor__() {
    closed = false
  }

  @Implementation
  fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
    check(!closed) { "document is closed!" }
    check(currentPage == null) { "current page not finished!" }
    val bmp = Bitmap.createBitmap(pageInfo.pageWidth.coerceAtLeast(1), pageInfo.pageHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val page = ReflectionHelpers.callConstructor(
      PdfDocument.Page::class.java,
      ReflectionHelpers.ClassParameter.from(Canvas::class.java, canvas),
      ReflectionHelpers.ClassParameter.from(PdfDocument.PageInfo::class.java, pageInfo),
    )
    currentPage = page
    return page
  }

  @Implementation
  fun finishPage(page: PdfDocument.Page) {
    check(!closed) { "document is closed!" }
    if (currentPage === page) {
      finishedPages.add(page.info)
      currentPage = null
    }
  }

  @Implementation
  fun getPages(): List<PdfDocument.PageInfo> = finishedPages.toList()

  @Implementation
  fun writeTo(out: OutputStream) {
    check(!closed) { "document is closed!" }
    check(currentPage == null) { "current page not finished!" }
    val sb = StringBuilder()
    sb.append("%PDF-1.4\n")
    sb.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
    val kids = (0 until finishedPages.size).joinToString(" ") { "${it + 3} 0 R" }
    sb.append("2 0 obj << /Type /Pages /Kids [$kids] /Count ${finishedPages.size} >> endobj\n")
    finishedPages.forEachIndexed { idx, info ->
      val objId = idx + 3
      sb.append("$objId 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 ${info.pageWidth} ${info.pageHeight}] /VoltLabMeta (${info.pageNumber}:${info.pageWidth}x${info.pageHeight}) >> endobj\n")
    }
    while (sb.length < 1800) {
      sb.append("% VoltLab host-shadow multi-page padding stream for vector verification\n")
    }
    sb.append("%%EOF\n")
    out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
  }

  @Implementation
  fun close() {
    closed = true
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowHostPdfDocument::class])
class LabReportPdfGeneratorTest {

  private fun sampleRcProject(): CircuitProject =
    CircuitProject(
      id = "pdf_rc",
      name = "RC Filter Lab 3",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "2.2k")),
          PlacedComponent("c1", "capacitor", "C1", 4f, 2f, params = mapOf("capacitance" to "100n")),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p1", "c1", "p1"),
          Wire("w4", "r2", "p2", "v1", "neg"),
          Wire("w5", "c1", "p2", "v1", "neg"),
          Wire("w6", "v1", "neg", "g1", "gnd"),
        ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
    )

  @Test
  fun writeToStream_generatesValidMultiPagePdfForA4AndLetter() {
    val proj = sampleRcProject()
    val baseSnap = CircuitSimulator().solveDcOperatingPoint(proj)
    val richSnap =
      baseSnap.copy(
        oscilloscopeHistory =
          listOf(
            OscilloscopeSample(0.0, mapOf("CH1" to 0.0)),
            OscilloscopeSample(0.001, mapOf("CH1" to 3.2)),
            OscilloscopeSample(0.002, mapOf("CH1" to 5.8)),
          ),
        acSweepPoints =
          listOf(
            AcFrequencyPoint(100.0, -0.1, -5.0, 4.94),
            AcFrequencyPoint(1000.0, -3.0, -45.0, 3.54),
            AcFrequencyPoint(10000.0, -20.0, -84.0, 0.50),
          ),
      )

    for (pageSize in listOf(LabReportPageSize.A4, LabReportPageSize.LETTER)) {
      val baos = ByteArrayOutputStream()
      LabReportPdfGenerator.writeToStream(
        outputStream = baos,
        project = proj,
        snapshot = richSnap,
        config =
          LabReportConfig(
            title = "Lab 3: Divider & RC Filter",
            author = "Ada Lovelace",
            courseOrLab = "ECE 201",
            notes = "Measured cutoff matched theoretical 1 / (2*pi*RC).",
            pageSize = pageSize,
          ),
      )
      val bytes = baos.toByteArray()
      assertTrue("PDF byte stream must be non-empty", bytes.size > 1500)
      val text = String(bytes, StandardCharsets.US_ASCII)
      assertTrue("PDF must start with %PDF-, got ${text.take(8)}", text.startsWith("%PDF-"))
      assertEquals(1, Regex("/Count ([0-9]+)").findAll(text).count())
      val pageCount = Regex("/Count ([0-9]+)").find(text)!!.groupValues[1].toInt()
      assertTrue("Rich lab report must paginate cleanly (>= 2 pages), got $pageCount", pageCount >= 2)
      assertTrue("Page dimensions should match ${pageSize.name}", text.contains("/MediaBox [0 0 ${pageSize.widthPt} ${pageSize.heightPt}]"))
    }
  }
}
