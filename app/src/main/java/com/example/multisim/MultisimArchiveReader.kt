package com.example.multisim

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

enum class MultisimContainerFormat {
  RAW_XML,
  ZIP_ARCHIVE,
  ZLIB_STREAM,
  MSM_COMPRESSED_DCL,
  OLE2_COMPOUND,
  UNKNOWN,
}

data class MultisimArchiveExtraction(
  val success: Boolean,
  val xmlContent: String? = null,
  val format: MultisimContainerFormat = MultisimContainerFormat.UNKNOWN,
  val warnings: List<String> = emptyList(),
  val errorMessage: String? = null,
)

/**
 * Inspects and unpacks National Instruments Multisim project files (`.ms14`, `.ms13`, `.ms12`,
 * `.ms11`, `.ms10`, `.ewprj`) into sanitized XML text with strict size and XXE safety limits.
 */
object MultisimArchiveReader {
  const val MAX_INPUT_BYTES: Int = 25 * 1024 * 1024 // 25 MiB
  const val MAX_DECOMPRESSED_BYTES: Int = 20 * 1024 * 1024 // 20 MiB

  private val MSM_MAGIC = "MSMCompressedElectronicsWorkbenchXML".toByteArray(StandardCharsets.US_ASCII)
  private val EWB_MAGIC = "CompressedElectronicsWorkbenchXML".toByteArray(StandardCharsets.US_ASCII)
  private val OLE2_MAGIC = byteArrayOf(
    0xD0.toByte(),
    0xCF.toByte(),
    0x11.toByte(),
    0xE0.toByte(),
    0xA1.toByte(),
    0xB1.toByte(),
    0x1A.toByte(),
    0xE1.toByte(),
  )

  fun detectContainerFormat(bytes: ByteArray): MultisimContainerFormat {
    if (bytes.isEmpty()) return MultisimContainerFormat.UNKNOWN
    if (bytes.size >= 4 &&
      bytes[0] == 0x50.toByte() &&
      bytes[1] == 0x4B.toByte() &&
      (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
    ) {
      return MultisimContainerFormat.ZIP_ARCHIVE
    }
    if (bytes.size >= 8 && (0 until 8).all { bytes[it] == OLE2_MAGIC[it] }) {
      return MultisimContainerFormat.OLE2_COMPOUND
    }
    if (indexOfBytes(bytes, MSM_MAGIC, 256) >= 0 || indexOfBytes(bytes, EWB_MAGIC, 256) >= 0) {
      return MultisimContainerFormat.MSM_COMPRESSED_DCL
    }
    if (looksLikeZlibHeader(bytes, 0)) {
      return MultisimContainerFormat.ZLIB_STREAM
    }
    if (looksLikeXmlPrefix(bytes)) {
      return MultisimContainerFormat.RAW_XML
    }
    return MultisimContainerFormat.UNKNOWN
  }

  fun extractXml(
    bytes: ByteArray,
    fileName: String? = null,
  ): MultisimArchiveExtraction {
    if (bytes.isEmpty()) {
      return MultisimArchiveExtraction(
        success = false,
        errorMessage = "The selected Multisim file is empty.",
      )
    }
    if (bytes.size > MAX_INPUT_BYTES) {
      return MultisimArchiveExtraction(
        success = false,
        errorMessage = "File exceeds the 25 MB safety limit (${bytes.size / (1024 * 1024)} MB).",
      )
    }

    val format = detectContainerFormat(bytes)
    val warnings = mutableListOf<String>()

    val rawXmlResult: Result<String> =
      when (format) {
        MultisimContainerFormat.RAW_XML -> decodeXmlText(bytes)
        MultisimContainerFormat.ZIP_ARCHIVE -> extractXmlFromZip(bytes, warnings)
        MultisimContainerFormat.ZLIB_STREAM -> {
          val inflated = inflateZlib(bytes, 0)
          inflated.fold(
            onSuccess = { decodeXmlText(it) },
            onFailure = { err -> Result.failure(err) },
          )
        }
        MultisimContainerFormat.MSM_COMPRESSED_DCL -> extractMsmCompressedEnvelope(bytes, warnings)
        MultisimContainerFormat.OLE2_COMPOUND -> extractEmbeddedFromOle2(bytes, fileName, warnings)
        MultisimContainerFormat.UNKNOWN -> scanArbitraryBinaryForXmlOrCompressed(bytes, warnings)
      }

    return rawXmlResult.fold(
      onSuccess = { xml ->
        val validationErr = validateSafeXml(xml)
        if (validationErr != null) {
          MultisimArchiveExtraction(
            success = false,
            format = format,
            warnings = warnings,
            errorMessage = validationErr,
          )
        } else {
          MultisimArchiveExtraction(
            success = true,
            xmlContent = xml,
            format = format,
            warnings = warnings,
          )
        }
      },
      onFailure = { err ->
        MultisimArchiveExtraction(
          success = false,
          format = format,
          warnings = warnings,
          errorMessage = err.message ?: "Unable to extract circuit schematic data from ${fileName ?: "Multisim file"}.",
        )
      },
    )
  }

  private fun extractXmlFromZip(
    bytes: ByteArray,
    warnings: MutableList<String>,
  ): Result<String> = runCatching {
    val xmlCandidates = mutableListOf<Pair<String, String>>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var totalUncompressed = 0L
      var entry = zis.nextEntry
      while (entry != null) {
        val safeEntryName = entry.name.orEmpty().replace('\\', '/')
        if (safeEntryName.contains("..")) {
          throw IllegalArgumentException("Blocked unsafe ZIP entry path: $safeEntryName")
        }
        if (!entry.isDirectory) {
          val lower = safeEntryName.lowercase(Locale.ROOT)
          val entryBytes = readStreamCapped(zis, MAX_DECOMPRESSED_BYTES)
          totalUncompressed += entryBytes.size
          if (totalUncompressed > MAX_DECOMPRESSED_BYTES) {
            throw IllegalArgumentException("Archive uncompressed content exceeded 20 MB limit.")
          }
          if (lower.endsWith(".xml") || lower.endsWith(".cir") || looksLikeXmlPrefix(entryBytes)) {
            decodeXmlText(entryBytes).getOrNull()?.let { xmlText ->
              if (xmlText.contains("<") && xmlText.contains(">")) {
                xmlCandidates.add(safeEntryName to xmlText)
              }
            }
          } else if (indexOfBytes(entryBytes, MSM_MAGIC, 256) >= 0) {
            extractMsmCompressedEnvelope(entryBytes, warnings).getOrNull()?.let {
              xmlCandidates.add(safeEntryName to it)
            }
          }
        }
        entry = zis.nextEntry
      }
    }
    val best =
      xmlCandidates.maxByOrNull { (name, body) ->
        val scoreBonus =
          when {
            name.contains("circuit", ignoreCase = true) || name.contains("schematic", ignoreCase = true) -> 500_000
            body.contains("<Component", ignoreCase = true) || body.contains("<Device", ignoreCase = true) -> 250_000
            else -> 0
          }
        scoreBonus + body.length
      } ?: throw IllegalArgumentException("ZIP container did not include readable Multisim XML schematic entries.")
    best.second
  }

  private fun extractMsmCompressedEnvelope(
    bytes: ByteArray,
    warnings: MutableList<String>,
  ): Result<String> = runCatching {
    val headerIdx =
      indexOfBytes(bytes, MSM_MAGIC, 512).takeIf { it >= 0 }
        ?: indexOfBytes(bytes, EWB_MAGIC, 512)
    val magicLen =
      if (indexOfBytes(bytes, MSM_MAGIC, 512) >= 0) MSM_MAGIC.size else EWB_MAGIC.size
    val searchStart = (headerIdx.coerceAtLeast(0) + magicLen).coerceAtMost(bytes.size)

    // NI Multisim compressed XML envelope has variable-length header bytes (length/CRC/version fields)
    // followed by one or more PKWare DCL streams (or zlib in some builds). Scan nearby offsets deterministically.
    val scanLimit = minOf(bytes.size - 3, searchStart + 128)
    for (candidate in searchStart..scanLimit) {
      if (looksLikeZlibHeader(bytes, candidate)) {
        val inflated = inflateZlib(bytes, candidate).getOrNull()
        if (inflated != null) {
          val text = decodeXmlText(inflated).getOrNull()
          if (text != null && looksLikeCircuitXml(text)) {
            return@runCatching text
          }
        }
      }
      if (PkwareDclExploder.isValidHeader(bytes, candidate)) {
        val chunks = tryExplodeSequence(bytes, candidate, warnings)
        if (chunks != null && looksLikeCircuitXml(chunks)) {
          return@runCatching chunks
        }
      }
    }

    // Fallback: wider scan across the entire header/stream in case a custom metadata block precedes payload
    for (candidate in 0 until bytes.size - 3) {
      if (PkwareDclExploder.isValidHeader(bytes, candidate)) {
        val exploded =
          runCatching {
            PkwareDclExploder.explode(bytes, candidate, MAX_DECOMPRESSED_BYTES)
          }.getOrNull()
        if (exploded != null) {
          val text = decodeXmlText(exploded).getOrNull()
          if (text != null && looksLikeCircuitXml(text)) {
            return@runCatching text
          }
        }
      }
    }
    throw IllegalArgumentException(
      "Recognized Multisim compressed XML header, but failed to decompress its internal PKWare DCL payload. " +
        "Exporting a SPICE netlist (.cir) via Transfer → Export SPICE Netlist in Multisim is also supported.",
    )
  }

  private fun tryExplodeSequence(
    bytes: ByteArray,
    startOffset: Int,
    warnings: MutableList<String>,
  ): String? {
    val combined = ByteArrayOutputStream()
    var cursor = startOffset
    var chunkCount = 0
    while (cursor < bytes.size - 3 && chunkCount < 64) {
      if (!PkwareDclExploder.isValidHeader(bytes, cursor)) break
      val (chunk, nextPos) =
        runCatching {
          PkwareDclExploder.explodeWithConsumedEnd(
            input = bytes,
            offset = cursor,
            maxOutputBytes = (MAX_DECOMPRESSED_BYTES - combined.size()).coerceAtLeast(1024),
          )
        }.getOrNull() ?: break
      if (chunk.isEmpty()) break
      combined.write(chunk)
      chunkCount++
      if (nextPos <= cursor) break
      // Skip 0..8 byte inter-chunk padding or length fields if another chunk follows
      var jumped = nextPos
      var foundNext = false
      for (pad in 0..16) {
        if (jumped + pad + 2 < bytes.size && PkwareDclExploder.isValidHeader(bytes, jumped + pad)) {
          val probe =
            runCatching { PkwareDclExploder.explode(bytes, jumped + pad, 64 * 1024) }.getOrNull()
          if (probe != null && probe.isNotEmpty()) {
            cursor = jumped + pad
            foundNext = true
            break
          }
        }
      }
      if (!foundNext) break
    }
    if (combined.size() == 0) return null
    if (chunkCount > 1) {
      warnings.add("Reassembled $chunkCount compressed XML chunks from Multisim container.")
    }
    return decodeXmlText(combined.toByteArray()).getOrNull()
  }

  private fun extractEmbeddedFromOle2(
    bytes: ByteArray,
    fileName: String?,
    warnings: MutableList<String>,
  ): Result<String> = runCatching {
    // Older NI Multisim / Electronics Workbench OLE2 Compound File Binary containers store either
    // embedded UTF-16/UTF-8 XML streams, zlib streams, or proprietary binary serialization.
    val embeddedXml = scanArbitraryBinaryForXmlOrCompressed(bytes, warnings).getOrNull()
    if (embeddedXml != null && looksLikeCircuitXml(embeddedXml)) {
      warnings.add("Extracted embedded schematic XML from Multisim OLE2 container.")
      return@runCatching embeddedXml
    }
    throw IllegalArgumentException(
      "This Multisim file (${fileName ?: "circuit.ms14"}) uses a legacy OLE2 binary container without a readable embedded XML stream. " +
        "In NI Multisim, save as Multisim 14 standard XML format or use Transfer → Export SPICE Netlist (.cir) and import that file into VoltLab.",
    )
  }

  private fun scanArbitraryBinaryForXmlOrCompressed(
    bytes: ByteArray,
    warnings: MutableList<String>,
  ): Result<String> = runCatching {
    // 1. Scan for UTF-8 XML markers
    val utf8Start =
      indexOfBytes(bytes, "<?xml".toByteArray(StandardCharsets.US_ASCII))
        .takeIf { it >= 0 }
        ?: indexOfBytes(bytes, "<Circuit".toByteArray(StandardCharsets.US_ASCII))
        .takeIf { it >= 0 }
        ?: indexOfBytes(bytes, "<Schematic".toByteArray(StandardCharsets.US_ASCII))
    if (utf8Start >= 0) {
      val slice = bytes.copyOfRange(utf8Start, bytes.size)
      val text = decodeXmlText(slice).getOrNull()
      if (text != null && looksLikeCircuitXml(text)) {
        return@runCatching trimTrailingGarbageAfterXml(text)
      }
    }

    // 2. Scan for UTF-16LE XML markers (e.g., "<\u0000C\u0000i\u0000r\u0000")
    val utf16Start =
      indexOfBytes(bytes, byteArrayOf('<'.code.toByte(), 0, '?'.code.toByte(), 0, 'x'.code.toByte(), 0))
        .takeIf { it >= 0 }
        ?: indexOfBytes(bytes, byteArrayOf('<'.code.toByte(), 0, 'C'.code.toByte(), 0, 'i'.code.toByte(), 0))
    if (utf16Start >= 0) {
      val end = (bytes.size - ((bytes.size - utf16Start) % 2))
      val decoded = String(bytes, utf16Start, end - utf16Start, StandardCharsets.UTF_16LE)
      if (looksLikeCircuitXml(decoded)) {
        return@runCatching trimTrailingGarbageAfterXml(decoded)
      }
    }

    // 3. Scan for embedded zlib streams
    for (i in 0 until bytes.size - 8) {
      if (looksLikeZlibHeader(bytes, i)) {
        val inflated = inflateZlib(bytes, i).getOrNull() ?: continue
        val text = decodeXmlText(inflated).getOrNull() ?: continue
        if (looksLikeCircuitXml(text)) {
          warnings.add("Recovered schematic XML from embedded zlib stream at offset 0x${i.toString(16)}.")
          return@runCatching text
        }
      }
    }

    throw IllegalArgumentException(
      "File does not appear to be a valid readable Multisim project or XML schematic.",
    )
  }

  private fun trimTrailingGarbageAfterXml(text: String): String {
    val clean = text.replace("\u0000", "").trim()
    val lastClose = clean.lastIndexOf('>')
    return if (lastClose >= 0) clean.substring(0, lastClose + 1) else clean
  }

  private fun looksLikeZlibHeader(bytes: ByteArray, offset: Int): Boolean {
    if (offset < 0 || offset + 1 >= bytes.size) return false
    val cmf = bytes[offset].toInt() and 0xFF
    val flg = bytes[offset + 1].toInt() and 0xFF
    if ((cmf and 0x0F) != 8) return false // Deflate
    if ((cmf ushr 4) > 7) return false
    return ((cmf shl 8) or flg) % 31 == 0
  }

  private fun inflateZlib(bytes: ByteArray, offset: Int): Result<ByteArray> = runCatching {
    val inflater = Inflater()
    try {
      inflater.setInput(bytes, offset, bytes.size - offset)
      val out = ByteArrayOutputStream()
      val buf = ByteArray(8192)
      while (!inflater.finished()) {
        val n = inflater.inflate(buf)
        if (n == 0) {
          if (inflater.needsInput() || inflater.needsDictionary()) break
        } else {
          if (out.size() + n > MAX_DECOMPRESSED_BYTES) {
            throw IllegalArgumentException("Zlib payload exceeded 20 MB safety limit.")
          }
          out.write(buf, 0, n)
        }
      }
      val arr = out.toByteArray()
      require(arr.isNotEmpty()) { "Empty zlib payload." }
      arr
    } finally {
      inflater.end()
    }
  }

  private fun readStreamCapped(input: ZipInputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
      val read = input.read(buf)
      if (read <= 0) break
      if (out.size() + read > maxBytes) {
        throw IllegalArgumentException("Archive entry exceeded $maxBytes byte safety limit.")
      }
      out.write(buf, 0, read)
    }
    return out.toByteArray()
  }

  private fun looksLikeXmlPrefix(bytes: ByteArray): Boolean {
    var i = 0
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
      i = 3
    }
    if (bytes.size >= 2 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) || (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))) {
      return true
    }
    while (i < bytes.size && i < 64 && (bytes[i] == ' '.code.toByte() || bytes[i] == '\t'.code.toByte() || bytes[i] == '\r'.code.toByte() || bytes[i] == '\n'.code.toByte())) {
      i++
    }
    return i < bytes.size && bytes[i] == '<'.code.toByte()
  }

  private fun decodeXmlText(bytes: ByteArray): Result<String> = runCatching {
    val charset: Charset
    val startOffset: Int
    when {
      bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> {
        charset = StandardCharsets.UTF_8
        startOffset = 3
      }
      bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> {
        charset = StandardCharsets.UTF_16LE
        startOffset = 2
      }
      bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> {
        charset = StandardCharsets.UTF_16BE
        startOffset = 2
      }
      else -> {
        charset = StandardCharsets.UTF_8
        startOffset = 0
      }
    }
    String(bytes, startOffset, bytes.size - startOffset, charset).replace("\u0000", "").trim()
  }

  private fun looksLikeCircuitXml(text: String): Boolean {
    val sample = text.take(4096).lowercase(Locale.ROOT)
    return sample.contains("<circuit") ||
      sample.contains("<schematic") ||
      sample.contains("<electronicsworkbench") ||
      sample.contains("<multisim") ||
      sample.contains("<component") ||
      sample.contains("<net") ||
      (sample.contains("<?xml") && text.contains("<Component", ignoreCase = true))
  }

  private fun validateSafeXml(xml: String): String? {
    val head = xml.take(8192).uppercase(Locale.ROOT)
    if (head.contains("<!DOCTYPE") || head.contains("<!ENTITY")) {
      return "Blocked XML document containing unsafe DOCTYPE/ENTITY declarations."
    }
    if (!xml.contains("<")) {
      return "Extracted Multisim payload is not valid XML."
    }
    return null
  }

  private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, maxSearchEnd: Int = haystack.size): Int {
    if (needle.isEmpty() || haystack.size < needle.size) return -1
    val limit = minOf(maxSearchEnd, haystack.size) - needle.size
    for (i in 0..limit) {
      var matched = true
      for (j in needle.indices) {
        if (haystack[i + j] != needle[j]) {
          matched = false
          break
        }
      }
      if (matched) return i
    }
    return -1
  }
}
