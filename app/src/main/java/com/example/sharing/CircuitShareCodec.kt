package com.example.sharing

import android.net.Uri
import android.util.Base64
import com.example.catalog.ComponentCatalog
import com.example.data.CircuitJsonSerializer
import com.example.model.CircuitProject
import com.example.model.HierarchicalSubcircuitDef
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed interface ShareEncodeResult {
  data class Ready(
    val uriString: String,
    val encodedBytesLength: Int,
    val qrMatrix: QrMatrix?,
    val qrFitsCleanly: Boolean,
  ) : ShareEncodeResult

  data class ExceedsLinkCapacity(
    val encodedUriLength: Int,
    val reason: String,
  ) : ShareEncodeResult
}

/**
 * Compact, versioned, compressed offline circuit share link & QR payload codec (`voltlab://circuit?v=2&d=...`).
 * Never requires or fakes a cloud shortener server: validates payload bounds strictly and recommends
 * `.voltlab.json` / `.cir` file export when a circuit exceeds reliable QR/deep-link sizes.
 */
object CircuitShareCodec {
  const val SCHEME = "voltlab"
  const val HOST = "circuit"
  const val MAX_QR_URI_CHARS = 2200
  const val MAX_LINK_URI_CHARS = 8192
  const val MAX_DECOMPRESSED_BYTES = 262_144
  const val MAX_IMPORT_COMPONENTS = 500
  const val MAX_IMPORT_WIRES = 1500

  fun stripForSharing(project: CircuitProject): CircuitProject {
    return project.copy(
      snapshots = emptyList(),
      isFavorite = false,
      isDemo = false,
      // Keep circuit definition, tolerances, subcircuits, breadboard, wires, annotations
    )
  }

  fun encodeShareLink(project: CircuitProject): ShareEncodeResult {
    val cleanProj = stripForSharing(project)
    val rawJson = CircuitJsonSerializer.encodeCompact(cleanProj)
    val bos = ByteArrayOutputStream()
    GZIPOutputStream(bos).use { gz ->
      gz.write(rawJson.toByteArray(Charsets.UTF_8))
    }
    val compressed = bos.toByteArray()
    val encoded = Base64.encodeToString(compressed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    val uri = "$SCHEME://$HOST?v=2&d=$encoded"
    if (uri.length > MAX_LINK_URI_CHARS) {
      return ShareEncodeResult.ExceedsLinkCapacity(
        encodedUriLength = uri.length,
        reason = "Circuit payload (${uri.length} chars) exceeds maximum portable link size ($MAX_LINK_URI_CHARS chars). Export as a .voltlab.json or SPICE .cir file instead.",
      )
    }
    val qrMatrix = if (uri.length <= MAX_QR_URI_CHARS) QrCodeGenerator.encode(uri) else null
    return ShareEncodeResult.Ready(
      uriString = uri,
      encodedBytesLength = uri.length,
      qrMatrix = qrMatrix,
      qrFitsCleanly = qrMatrix != null,
    )
  }

  fun isVoltLabShareUri(rawText: String): Boolean {
    val trimmed = rawText.trim()
    val schemeEnd = trimmed.indexOf("://")
    if (schemeEnd <= 0) return false
    val scheme = trimmed.substring(0, schemeEnd)
    if (!scheme.equals(SCHEME, ignoreCase = true)) return false
    val afterScheme = trimmed.substring(schemeEnd + 3)
    val hostEnd = afterScheme.indexOfAny(charArrayOf('?', '/', '#')).let { if (it < 0) afterScheme.length else it }
    val host = afterScheme.substring(0, hostEnd)
    return host.equals(HOST, ignoreCase = true)
  }

  fun decodeShareLink(rawUri: String): Result<CircuitProject> =
    runCatching {
      val trimmed = rawUri.trim()
      require(isVoltLabShareUri(trimmed)) {
        "Not a valid VoltLab circuit link (expected $SCHEME://$HOST...)."
      }
      require(trimmed.length <= MAX_LINK_URI_CHARS * 2) {
        "Share link exceeds safe maximum length."
      }
      val uri = Uri.parse(trimmed)
      val ver = uri.getQueryParameter("v")?.trim()
      require(ver == null || ver == "1" || ver == "2") {
        "Unsupported share link version '${ver ?: ""}'."
      }
      val dataParam = uri.getQueryParameter("d")?.trim().orEmpty()
      require(dataParam.isNotBlank()) { "Share link payload is empty." }

      val compressed = Base64.decode(dataParam, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
      val out = ByteArrayOutputStream()
      GZIPInputStream(ByteArrayInputStream(compressed)).use { gz ->
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
          val n = gz.read(buf)
          if (n <= 0) break
          total += n
          require(total <= MAX_DECOMPRESSED_BYTES) {
            "Decompressed share payload exceeds safety limit ($MAX_DECOMPRESSED_BYTES bytes)."
          }
          out.write(buf, 0, n)
        }
      }

      val jsonText = out.toString(Charsets.UTF_8.name())
      val decoded = CircuitJsonSerializer.decode(jsonText).getOrThrow()
      require(decoded.components.size <= MAX_IMPORT_COMPONENTS) {
        "Shared circuit exceeds maximum supported component count ($MAX_IMPORT_COMPONENTS)."
      }
      require(decoded.wires.size <= MAX_IMPORT_WIRES) {
        "Shared circuit exceeds maximum supported wire count ($MAX_IMPORT_WIRES)."
      }
      val unknownTypes =
        decoded.components
          .filter { it.typeId != HierarchicalSubcircuitDef.TYPE_ID && ComponentCatalog.find(it.typeId) == null }
          .map { it.typeId }
          .distinct()
      require(unknownTypes.isEmpty()) {
        "Shared circuit contains unsupported component types: ${unknownTypes.joinToString()}."
      }

      // Validate wire endpoints point to valid component IDs in the decoded circuit
      val validCompIds = decoded.components.map { it.id }.toSet()
      val validWires =
        decoded.wires.filter { w ->
          w.fromComponentId in validCompIds && w.toComponentId in validCompIds
        }
      require(validWires.size == decoded.wires.size) {
        "Shared circuit contains ${decoded.wires.size - validWires.size} wire(s) referencing missing components."
      }

      decoded.copy(
        id = UUID.randomUUID().toString(),
        isFavorite = false,
        isDemo = false,
        snapshots = emptyList(),
        wires = validWires,
      )
    }
}
