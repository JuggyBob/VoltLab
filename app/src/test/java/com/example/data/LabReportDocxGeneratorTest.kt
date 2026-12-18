package com.example.data

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ComponentRuntimeState
import com.example.model.OscilloscopeSample
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.Wire
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LabReportDocxGeneratorTest {

  private fun sampleDividerWithWaveforms(): Pair<CircuitProject, SimulationSnapshot> {
    val project =
      CircuitProject(
        id = "docx_test_proj",
        name = "Voltage Divider & RC Filter <Test>",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
            PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
            PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "2.2k")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "r2", "p1"),
            Wire("w3", "r2", "p2", "v1", "neg"),
            Wire("w4", "v1", "neg", "g1", "gnd"),
          ),
      )
    val snapshot =
      SimulationSnapshot(
        analysisMode = AnalysisMode.DC_OP,
        nodeVoltages = mapOf(1 to 9.0, 2 to 6.1875, 0 to 0.0),
        componentStates =
          mapOf(
            "r1" to ComponentRuntimeState(componentId = "r1", voltageDropVolts = 2.8125, branchCurrentAmps = 0.0028125, powerWatts = 0.00791),
            "r2" to ComponentRuntimeState(componentId = "r2", voltageDropVolts = 6.1875, branchCurrentAmps = 0.0028125, powerWatts = 0.0174),
          ),
        oscilloscopeHistory =
          listOf(
            OscilloscopeSample(0.0, mapOf("Net 2" to 0.0)),
            OscilloscopeSample(0.001, mapOf("Net 2" to 3.1)),
            OscilloscopeSample(0.002, mapOf("Net 2" to 5.4)),
            OscilloscopeSample(0.003, mapOf("Net 2" to 6.18)),
          ),
      )
    return project to snapshot
  }

  private fun parseXmlStrictly(xmlBytes: ByteArray) {
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
  }

  @Test
  fun `generateBytes produces valid OOXML docx archive with well formed xml and embedded figures`() {
    val (project, snapshot) = sampleDividerWithWaveforms()
    val config =
      LabReportConfig(
        title = "Lab 3: R & C <Network> \"Check\"",
        author = "Ada Lovelace & Team",
        courseOrLab = "ECE 201 — Section 'A'",
        dateText = "2026-12-18",
        notes = "Measured Vout matches V_in * R2 / (R1 + R2) -> 6.19 V.\nTested 100% pass.",
        includeSchematic = true,
        includeBom = true,
        includeDcResults = true,
        includePlots = true,
        includeMathDerivations = true,
        includeSafetyWarnings = true,
      )

    val bytes = LabReportDocxGenerator.generateBytes(project, snapshot, config)
    assertTrue("DOCX output should be non-trivial", bytes.size > 4096)

    val entries = linkedMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        entries[entry.name] = zis.readBytes()
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val requiredXmlParts =
      listOf(
        "[Content_Types].xml",
        "_rels/.rels",
        "word/_rels/document.xml.rels",
        "word/styles.xml",
        "word/header1.xml",
        "word/footer1.xml",
        "word/document.xml",
      )
    for (part in requiredXmlParts) {
      val xml = entries[part] ?: error("Missing OOXML part: $part")
      parseXmlStrictly(xml)
    }

    val mediaEntries = entries.keys.filter { it.startsWith("word/media/") && it.endsWith(".png") }
    assertTrue("Expected embedded schematic and transient PNG figures", mediaEntries.size >= 2)

    val docXml = entries.getValue("word/document.xml").toString(StandardCharsets.UTF_8)
    assertTrue(docXml.contains("Lab 3: R &amp; C &lt;Network&gt; &quot;Check&quot;"))
    assertTrue(docXml.contains("Ada Lovelace &amp; Team"))
    assertTrue(docXml.contains("Bill of Materials"))
    assertTrue(docXml.contains("Analytical Derivations"))
    assertTrue(docXml.contains("Observations &amp; Conclusions"))
    assertFalse("Raw control bytes must never leak into document.xml", docXml.contains('\u0000'))
  }

  @Test
  fun `disabled sections omit optional headings cleanly`() {
    val (project, snapshot) = sampleDividerWithWaveforms()
    val minimalConfig =
      LabReportConfig(
        title = "Minimal Report",
        includeSchematic = false,
        includeBom = false,
        includeDcResults = false,
        includePlots = false,
        includeMathDerivations = false,
        includeSafetyWarnings = false,
        notes = "",
      )

    val bytes = LabReportDocxGenerator.generateBytes(project, snapshot, minimalConfig)
    val entries = linkedMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        entries[entry.name] = zis.readBytes()
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val docBytes = entries.getValue("word/document.xml")
    parseXmlStrictly(docBytes)
    val docXml = docBytes.toString(StandardCharsets.UTF_8)
    assertTrue(docXml.contains("Minimal Report"))
    assertFalse(docXml.contains("1. Circuit Schematic"))
    assertFalse(docXml.contains("2. Bill of Materials"))
    assertFalse(docXml.contains("5. Analytical Derivations"))
    assertTrue(entries.keys.none { it.startsWith("word/media/") })
  }
}
