package com.example.multisim

import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.Wire
import com.example.spice.SpiceCodec
import com.example.spice.SpiceDialect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MultisimImporterTest {

  private val sampleMultisimXml = """
    <?xml version="1.0" encoding="UTF-8"?>
    <Circuit Title="NI Lab RC Divider" Author="Student">
      <Components>
        <Component ID="C_V1" RefDes="V1" ComponentName="DC_POWER" Type="Source" Value="12V" X="100" Y="200" Orientation="0">
          <Pin Name="+" Number="1" Net="VCC" />
          <Pin Name="-" Number="2" Net="0" />
        </Component>
        <Component ID="C_R1" RefDes="R1" ComponentName="RESISTOR" Type="Resistor" Value="2.2kOhm" X="300" Y="200" Orientation="0">
          <Pin Name="A" Number="1" Net="VCC" />
          <Pin Name="B" Number="2" Net="VOUT" />
        </Component>
        <Component ID="C_R2" RefDes="R2" ComponentName="RESISTOR" Type="Resistor" Value="4.7k" X="300" Y="400" Orientation="90">
          <Pin Name="A" Number="1" Net="VOUT" />
          <Pin Name="B" Number="2" Net="0" />
        </Component>
        <Component ID="C_GND" RefDes="GND1" ComponentName="GROUND" Type="Ground" X="100" Y="500">
          <Pin Name="GND" Number="1" Net="0" />
        </Component>
        <Component ID="C_XBP" RefDes="XBP1" ComponentName="BODE_PLOTTER" Type="VirtualInstrument" X="500" Y="200">
          <Pin Name="IN+" Number="1" Net="VOUT" />
          <Pin Name="IN-" Number="2" Net="0" />
        </Component>
      </Components>
    </Circuit>
  """.trimIndent()

  @Test
  fun importFromBytes_rawXmlAndZipAndZlib_reconstructsCircuitAndReportsVirtualInstruments() {
    // 1. Raw XML
    val rawResult = MultisimImporter.importFromBytes(sampleMultisimXml.toByteArray(StandardCharsets.UTF_8), "lab1.ms14")
    assertTrue(rawResult.success)
    assertEquals(CoordinatePreservationStatus.PRESERVED, rawResult.coordinateStatus)
    assertEquals(4, rawResult.project.components.size) // V1, R1, R2, GND1 (XBP1 omitted honestly)
    assertTrue(rawResult.wires.size >= 3 || rawResult.project.wires.size >= 3)
    assertEquals(1, rawResult.unsupportedInstrumentCount)
    assertTrue(rawResult.diagnostics.any { it.componentRef == "XBP1" && it.severity == MultisimDiagnosticSeverity.UNSUPPORTED_VIRTUAL_INSTRUMENT })

    // 2. ZIP container (.ms14 package)
    val zipBaos = ByteArrayOutputStream()
    ZipOutputStream(zipBaos).use { zos ->
      zos.putNextEntry(ZipEntry("circuit/schematic.xml"))
      zos.write(sampleMultisimXml.toByteArray(StandardCharsets.UTF_8))
      zos.closeEntry()
    }
    val zipResult = MultisimImporter.importFromBytes(zipBaos.toByteArray(), "lab1_zip.ms14")
    assertTrue(zipResult.success)
    assertEquals("ZIP_ARCHIVE", zipResult.containerFormat)
    assertEquals(4, zipResult.project.components.size)

    // 3. Zlib stream
    val rawBytes = sampleMultisimXml.toByteArray(StandardCharsets.UTF_8)
    val deflater = Deflater()
    deflater.setInput(rawBytes)
    deflater.finish()
    val zBuf = ByteArray(rawBytes.size * 2 + 64)
    val zLen = deflater.deflate(zBuf)
    deflater.end()
    val zlibRes = MultisimImporter.importFromBytes(zBuf.copyOf(zLen), "lab1_zlib.ms14")
    assertTrue(zlibRes.success)
    assertEquals("ZLIB_STREAM", zlibRes.containerFormat)
  }

  @Test
  fun archiveReader_blocksXxeAndHandlesOle2AndInvalidPayloadsSafely() {
    val xxeXml = """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><Circuit Title="&xxe;" />"""
    val xxeRes = MultisimImporter.importFromBytes(xxeXml.toByteArray(StandardCharsets.UTF_8), "evil.ms14")
    assertFalse(xxeRes.success)

    val oleHeader = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(), 0, 0, 0, 0)
    val oleRes = MultisimImporter.importFromBytes(oleHeader, "legacy.ms10")
    assertFalse(oleRes.success)
    assertTrue(oleRes.errorMessage.orEmpty().contains("OLE2", ignoreCase = true) || oleRes.errorMessage.orEmpty().contains("SPICE", ignoreCase = true))
  }

  @Test
  fun spiceCodec_multisimDialect_roundTripsAndFlagsVirtualInstruments() {
    val proj =
      CircuitProject(
        id = "ms_spice",
        name = "NI Filter",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
            PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
            PlacedComponent("c1", "capacitor", "C1", 0f, 2f, params = mapOf("capacitance" to "100n")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "c1", "p1"),
            Wire("w3", "c1", "p2", "v1", "neg"),
            Wire("w4", "v1", "neg", "g1", "gnd"),
          ),
      )

    val exported = SpiceCodec.exportNetlist(proj, SpiceDialect.MULTISIM)
    assertTrue(exported.contains("NI Multisim", ignoreCase = true))
    assertEquals(SpiceDialect.MULTISIM, SpiceCodec.detectDialect(exported))

    val imported = SpiceCodec.importNetlist(exported, dialect = SpiceDialect.MULTISIM)
    assertEquals(4, imported.project.components.size)

    val netlistWithInstrument = """
      * Multisim 14 Export
      V1 N001 0 DC 5V
      R_LOAD N001 0 1kOhm
      XBP1 N001 0 N001 0 BODE_PLOTTER
      .OP
      .END
    """.trimIndent()
    val instRes = SpiceCodec.importNetlist(netlistWithInstrument, dialect = SpiceDialect.MULTISIM)
    assertTrue(instRes.diagnostics.any { it.rawLine.contains("XBP1") && it.severity.name == "UNSUPPORTED" })
  }

  @Test
  fun partsNetTableExporter_outputsCsvAndMarkdown() {
    val proj =
      CircuitProject(
        id = "tbl",
        name = "Table Circuit",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "5")),
            PlacedComponent("r1", "resistor", "R1", 0f, 0f, params = mapOf("resistance" to "1k")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "v1", "neg"),
            Wire("w3", "v1", "neg", "g1", "gnd"),
          ),
      )
    val csv = PartsNetTableExporter.export(proj, PartsNetTableFormat.CSV)
    assertTrue(csv.contains("RefDes,Component,Value,Pin_Net_Connections"))
    assertTrue(csv.contains("R1"))
    assertTrue(csv.contains("0 (GND)"))

    val md = PartsNetTableExporter.export(proj, PartsNetTableFormat.MARKDOWN)
    assertTrue(md.contains("| RefDes |"))
    assertTrue(md.contains("N001"))
  }

  @Test
  fun importFromBytes_msmCompressedDclEnvelope_explodesAndReconstructsCircuit() {
    val rawBytes = sampleMultisimXml.toByteArray(StandardCharsets.UTF_8)
    val dclStream = encodePkwareDclUncompressedLiterals(rawBytes)
    val header = "MSMCompressedElectronicsWorkbenchXML".toByteArray(StandardCharsets.US_ASCII)
    val payload = header + byteArrayOf(0x01, 0x00, 0x0E, 0x00) + dclStream

    val res = MultisimImporter.importFromBytes(payload, "school_lab.ms14")
    assertTrue("Expected DCL import success, got error: ${res.errorMessage}", res.success)
    assertEquals("MSM_COMPRESSED_DCL", res.containerFormat)
    assertEquals(4, res.project.components.size)
    assertEquals(1, res.unsupportedInstrumentCount)
  }

  private fun encodePkwareDclUncompressedLiterals(input: ByteArray): ByteArray {
    // Emit PKWare DCL stream with litFlag=0 (8-bit raw literals), dictBits=6, plus EOF marker (lenSym=15, extra=255 -> 519).
    val out = ByteArrayOutputStream()
    out.write(0) // litFlag = 0
    out.write(6) // dictBits = 6 (4096-byte window)
    var bitBuf = 0
    var bitCount = 0
    fun writeBits(value: Int, count: Int) {
      var v = value
      for (i in 0 until count) {
        bitBuf = bitBuf or ((v and 1) shl bitCount)
        bitCount++
        if (bitCount == 8) {
          out.write(bitBuf)
          bitBuf = 0
          bitCount = 0
        }
        v = v ushr 1
      }
    }
    for (b in input) {
      writeBits(0, 1) // literal flag
      writeBits(b.toInt() and 0xFF, 8)
    }
    // Canonical code for lenSym=15 (length 8 in LEN_LENGTH_RUNS=[2,35,36,53,38,23]):
    // counts = [0,0,0,1,3,3,4,3,2]; syms=15 has canonical code 0b11111111 (8 bits) -> inverted 0b00000000!
    // Verify dynamically from runs so the encoder cannot drift from PkwareDclExploder's table:
    val runs = intArrayOf(2, 35, 36, 53, 38, 23)
    val lengths = IntArray(16)
    var sIdx = 0
    for (r in runs) {
      val len = (r and 0x0F) + 1
      val rep = (r ushr 4) + 1
      repeat(rep) { if (sIdx < 16) lengths[sIdx++] = len }
    }
    val counts = IntArray(14)
    lengths.forEach { counts[it]++ }
    var code = 0
    val nextCode = IntArray(14)
    for (b in 1..13) {
      code = (code + counts[b - 1]) shl 1
      nextCode[b] = code
    }
    val len15Len = lengths[15]
    var len15Code = nextCode[len15Len]
    // Find offset of symbol 15 among len15Len symbols:
    for (i in 0 until 15) if (lengths[i] == len15Len) len15Code++
    writeBits(1, 1) // copy/EOF token
    // decodeSymbol reads MSB-first of canonical code, bit-inverted (bit XOR 1)
    for (bPos in len15Len - 1 downTo 0) {
      val bit = ((len15Code ushr bPos) and 1) xor 1
      writeBits(bit, 1)
    }
    writeBits(255, 8) // extra bits for lenSym=15 -> 264 + 255 = 519 (EOF)
    if (bitCount > 0) out.write(bitBuf)
    return out.toByteArray()
  }

  // Convenience extension in test for readability
  private val MultisimImportResult.wires get() = project.wires
}
