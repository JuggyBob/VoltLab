package com.example.multisim

import com.example.layout.AutoLayoutEngine
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.Wire
import kotlinx.serialization.Serializable
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class MultisimDiagnosticSeverity {
  FULLY_IMPORTED,
  APPROXIMATED,
  UNSUPPORTED_COMPONENT,
  UNSUPPORTED_VIRTUAL_INSTRUMENT,
  UNRESOLVED_CONNECTION,
  MISSING_MODEL,
}

@Serializable
enum class CoordinatePreservationStatus {
  PRESERVED,
  PARTIALLY_PRESERVED,
  AUTO_ARRANGED,
}

@Serializable
data class MultisimDiagnostic(
  val componentRef: String,
  val componentName: String,
  val severity: MultisimDiagnosticSeverity,
  val message: String,
)

@Serializable
data class MultisimImportResult(
  val success: Boolean,
  val project: CircuitProject,
  val sourceFileName: String = "",
  val containerFormat: String = "",
  val diagnostics: List<MultisimDiagnostic> = emptyList(),
  val coordinateStatus: CoordinatePreservationStatus = CoordinatePreservationStatus.AUTO_ARRANGED,
  val detectedComponentCount: Int = 0,
  val detectedNetCount: Int = 0,
  val fullyImportedCount: Int = 0,
  val approximatedCount: Int = 0,
  val unsupportedComponentCount: Int = 0,
  val unsupportedInstrumentCount: Int = 0,
  val unresolvedConnectionCount: Int = 0,
  val missingModelCount: Int = 0,
  val errorMessage: String? = null,
)

private data class RawMsPin(
  val name: String,
  val number: String,
  val netRef: String,
  val x: Float?,
  val y: Float?,
)

private data class RawMsComponent(
  val id: String,
  val refDes: String,
  val componentName: String,
  val partNumber: String,
  val rawType: String,
  val rawValue: String,
  val spiceModel: String,
  val x: Float?,
  val y: Float?,
  val rotationDeg: Int,
  val mirroredX: Boolean,
  val pins: List<RawMsPin>,
)

private data class RawMsWireEndpoint(
  val componentRef: String,
  val pinRef: String,
  val netName: String,
)

private data class RawMsNet(
  val id: String,
  val name: String,
  val isGround: Boolean,
  val members: List<Pair<String, String>>,
)

/**
 * Full National Instruments Multisim (`.ms14`–`.ms10`, `.ewprj`) project importer.
 */
object MultisimImporter {
  fun importFromBytes(
    bytes: ByteArray,
    fileName: String? = null,
  ): MultisimImportResult {
    val cleanName = fileName?.trim().orEmpty().ifBlank { "multisim_circuit.ms14" }
    val extraction = MultisimArchiveReader.extractXml(bytes, cleanName)
    if (!extraction.success || extraction.xmlContent.isNullOrBlank()) {
      return MultisimImportResult(
        success = false,
        project = CircuitProject(id = UUID.randomUUID().toString(), name = cleanName.substringBeforeLast('.')),
        sourceFileName = cleanName,
        containerFormat = extraction.format.name,
        errorMessage = extraction.errorMessage ?: "Failed to read Multisim file.",
      )
    }
    return importFromXml(
      xmlContent = extraction.xmlContent,
      fileName = cleanName,
      containerFormat = extraction.format.name,
      archiveWarnings = extraction.warnings,
    )
  }

  fun importFromXml(
    xmlContent: String,
    fileName: String = "multisim_circuit.ms14",
    containerFormat: String = "RAW_XML",
    archiveWarnings: List<String> = emptyList(),
  ): MultisimImportResult {
    val fallbackTitle = fileName.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Multisim Import" }
    val parsed =
      runCatching { parseMultisimXmlTree(xmlContent) }.getOrElse { err ->
        return MultisimImportResult(
          success = false,
          project = CircuitProject(id = UUID.randomUUID().toString(), name = fallbackTitle),
          sourceFileName = fileName,
          containerFormat = containerFormat,
          errorMessage = "Malformed Multisim XML schematic: ${err.message ?: "parse error"}",
        )
      }

    val rawComponents = parsed.components
    val rawNets = parsed.nets
    val rawWires = parsed.wires
    val diagnostics = mutableListOf<MultisimDiagnostic>()
    archiveWarnings.forEach { warn ->
      diagnostics.add(MultisimDiagnostic("Archive", fileName, MultisimDiagnosticSeverity.APPROXIMATED, warn))
    }

    if (rawComponents.isEmpty()) {
      return MultisimImportResult(
        success = false,
        project = CircuitProject(id = UUID.randomUUID().toString(), name = parsed.title.ifBlank { fallbackTitle }),
        sourceFileName = fileName,
        containerFormat = containerFormat,
        diagnostics = diagnostics,
        errorMessage = "No schematic components were found inside the Multisim document.",
      )
    }

    // Coordinate scaling: preserve original relative schematic positions when reliably present.
    val validCoords = rawComponents.filter { it.x != null && it.y != null }
    val coordStatus: CoordinatePreservationStatus
    val coordMapper: (RawMsComponent, Int) -> Pair<Float, Float>
    if (validCoords.size == rawComponents.size && hasDistinctCoordinates(validCoords)) {
      coordStatus = CoordinatePreservationStatus.PRESERVED
      coordMapper = scaleCoordinates(validCoords)
    } else if (validCoords.size >= 2 && hasDistinctCoordinates(validCoords)) {
      coordStatus = CoordinatePreservationStatus.PARTIALLY_PRESERVED
      val baseScale = scaleCoordinates(validCoords)
      coordMapper = { comp, idx ->
        if (comp.x != null && comp.y != null) baseScale(comp, idx)
        else Pair(((idx % 4) - 1.5f) * 7f, ((idx / 4) - 1f) * 6f)
      }
    } else {
      coordStatus = CoordinatePreservationStatus.AUTO_ARRANGED
      coordMapper = { _, idx -> Pair(((idx % 4) - 1.5f) * 7f, ((idx / 4) - 1f) * 6f) }
    }

    // Track component mappings and pin resolutions
    val placedByMsId = linkedMapOf<String, PlacedComponent>()
    val placedByRef = linkedMapOf<String, PlacedComponent>()
    val pinMappingByMsId = mutableMapOf<String, Map<String, String>>()
    val supportedPlaced = mutableListOf<PlacedComponent>()
    val netMembers = linkedMapOf<String, MutableList<Pair<String, String>>>()
    val groundNetKeys = mutableSetOf<String>()

    rawComponents.forEachIndexed { idx, raw ->
      val mapped =
        MultisimComponentMapper.mapComponent(
          refDes = raw.refDes,
          componentName = raw.componentName,
          partNumber = raw.partNumber,
          rawType = raw.rawType,
          rawValue = raw.rawValue,
          spiceModel = raw.spiceModel,
          pinCountHint = raw.pins.size,
        )

      when (mapped.support) {
        MultisimComponentSupport.UNSUPPORTED_COMPONENT -> {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = raw.refDes,
              componentName = raw.componentName.ifBlank { raw.partNumber },
              severity = MultisimDiagnosticSeverity.UNSUPPORTED_COMPONENT,
              message = mapped.reason,
            ),
          )
          return@forEachIndexed
        }
        MultisimComponentSupport.UNSUPPORTED_VIRTUAL_INSTRUMENT -> {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = raw.refDes,
              componentName = raw.componentName.ifBlank { raw.partNumber },
              severity = MultisimDiagnosticSeverity.UNSUPPORTED_VIRTUAL_INSTRUMENT,
              message = mapped.reason,
            ),
          )
          return@forEachIndexed
        }
        MultisimComponentSupport.MISSING_MODEL -> {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = raw.refDes,
              componentName = raw.componentName.ifBlank { raw.partNumber },
              severity = MultisimDiagnosticSeverity.MISSING_MODEL,
              message = mapped.reason,
            ),
          )
          return@forEachIndexed
        }
        MultisimComponentSupport.APPROXIMATED -> {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = raw.refDes,
              componentName = raw.componentName.ifBlank { raw.partNumber },
              severity = MultisimDiagnosticSeverity.APPROXIMATED,
              message = mapped.reason.ifBlank { "${raw.refDes} imported with approximated model." },
            ),
          )
        }
        MultisimComponentSupport.FULLY_IMPORTED -> {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = raw.refDes,
              componentName = raw.componentName.ifBlank { raw.partNumber },
              severity = MultisimDiagnosticSeverity.FULLY_IMPORTED,
              message = "Imported ${raw.refDes} (${mapped.voltLabTypeId}) accurately.",
            ),
          )
        }
      }

      val typeId = mapped.voltLabTypeId ?: return@forEachIndexed
      val (vx, vy) = coordMapper(raw, idx)
      val cid = "ms_${idx}_${UUID.randomUUID().toString().take(10)}"
      val placed =
        PlacedComponent(
          id = cid,
          typeId = typeId,
          label = raw.refDes.ifBlank { "${typeId.uppercase(Locale.ROOT).take(1)}${idx + 1}" },
          x = vx,
          y = vy,
          rotationDeg = normalizeRotationDeg(raw.rotationDeg),
          mirrored = raw.mirroredX,
          params = mapped.defaultParams,
        )
      supportedPlaced.add(placed)
      placedByMsId[raw.id] = placed
      if (raw.refDes.isNotBlank()) placedByRef[raw.refDes.uppercase(Locale.ROOT)] = placed

      // Build pin lookup (Multisim pin name / number -> VoltLab pin ID)
      val resolvedPinLookup = mutableMapOf<String, String>()
      raw.pins.forEachIndexed { pIdx, p ->
        val vlPin =
          mapped.pinNameMap[p.name.uppercase(Locale.ROOT)]
            ?: mapped.pinNameMap[p.number.uppercase(Locale.ROOT)]
            ?: mapped.positionalPins.getOrNull(pIdx)
        if (vlPin != null) {
          if (p.name.isNotBlank()) resolvedPinLookup[p.name.uppercase(Locale.ROOT)] = vlPin
          if (p.number.isNotBlank()) resolvedPinLookup[p.number.uppercase(Locale.ROOT)] = vlPin
          resolvedPinLookup[(pIdx + 1).toString()] = vlPin
          if (p.netRef.isNotBlank()) {
            val nKey = normalizeNetKey(p.netRef)
            netMembers.getOrPut(nKey) { mutableListOf() }.add(cid to vlPin)
            if (isGroundNetName(p.netRef) || typeId == "ground") {
              groundNetKeys.add(nKey)
            }
          }
        }
      }
      mapped.pinNameMap.forEach { (k, v) -> resolvedPinLookup.putIfAbsent(k, v) }
      pinMappingByMsId[raw.id] = resolvedPinLookup
    }

    // Merge explicit <Net> definitions from Multisim XML
    for (n in rawNets) {
      val nKey = normalizeNetKey(n.name.ifBlank { n.id })
      if (n.isGround || isGroundNetName(n.name)) {
        groundNetKeys.add(nKey)
      }
      for ((compRef, pinRef) in n.members) {
        val placed =
          placedByMsId[compRef]
            ?: placedByRef[compRef.uppercase(Locale.ROOT)]
        if (placed == null) {
          diagnostics.add(
            MultisimDiagnostic(
              componentRef = compRef,
              componentName = n.name.ifBlank { n.id },
              severity = MultisimDiagnosticSeverity.UNRESOLVED_CONNECTION,
              message = "Net '${n.name.ifBlank { n.id }}' connects to omitted/unsupported component '$compRef' (pin $pinRef).",
            ),
          )
          continue
        }
        val origMsId = rawComponents.firstOrNull { it.id == compRef || it.refDes.equals(compRef, true) }?.id
        val vlPin =
          origMsId?.let { pinMappingByMsId[it]?.get(pinRef.uppercase(Locale.ROOT)) }
            ?: pinRef.lowercase(Locale.ROOT)
        netMembers.getOrPut(nKey) { mutableListOf() }.add(placed.id to vlPin)
      }
    }

    // Merge explicit <Wire> definitions (pairwise endpoints)
    val explicitWires = mutableListOf<Wire>()
    var wireIdx = 1
    for ((a, b) in rawWires) {
      val compA = placedByMsId[a.componentRef] ?: placedByRef[a.componentRef.uppercase(Locale.ROOT)]
      val compB = placedByMsId[b.componentRef] ?: placedByRef[b.componentRef.uppercase(Locale.ROOT)]
      if (compA == null || compB == null) {
        val missingRef = if (compA == null) a.componentRef else b.componentRef
        diagnostics.add(
          MultisimDiagnostic(
            componentRef = missingRef,
            componentName = "Wire",
            severity = MultisimDiagnosticSeverity.UNRESOLVED_CONNECTION,
            message = "Wire between ${a.componentRef}.${a.pinRef} and ${b.componentRef}.${b.pinRef} could not be reconstructed because '$missingRef' was not imported.",
          ),
        )
        continue
      }
      val msIdA = rawComponents.firstOrNull { it.id == a.componentRef || it.refDes.equals(a.componentRef, true) }?.id
      val msIdB = rawComponents.firstOrNull { it.id == b.componentRef || it.refDes.equals(b.componentRef, true) }?.id
      val pinA = msIdA?.let { pinMappingByMsId[it]?.get(a.pinRef.uppercase(Locale.ROOT)) } ?: a.pinRef.lowercase(Locale.ROOT)
      val pinB = msIdB?.let { pinMappingByMsId[it]?.get(b.pinRef.uppercase(Locale.ROOT)) } ?: b.pinRef.lowercase(Locale.ROOT)
      if (a.netName.isNotBlank()) {
        val nKey = normalizeNetKey(a.netName)
        netMembers.getOrPut(nKey) { mutableListOf() }.add(compA.id to pinA)
        netMembers.getOrPut(nKey) { mutableListOf() }.add(compB.id to pinB)
      } else {
        explicitWires.add(
          Wire(
            id = "msw_${wireIdx++}",
            fromComponentId = compA.id,
            fromPinId = pinA,
            toComponentId = compB.id,
            toPinId = pinB,
          ),
        )
      }
    }

    // Ensure ground component exists if ground net members are present without an explicit ground part
    val hasGroundComp = supportedPlaced.any { it.typeId == "ground" }
    if (!hasGroundComp && groundNetKeys.isNotEmpty()) {
      val gndId = "ms_gnd_${UUID.randomUUID().toString().take(8)}"
      val maxY = supportedPlaced.maxOfOrNull { it.y } ?: 4f
      val gndComp = PlacedComponent(id = gndId, typeId = "ground", label = "GND1", x = 0f, y = maxY + 4f)
      supportedPlaced.add(gndComp)
      val gKey = groundNetKeys.first()
      netMembers.getOrPut(gKey) { mutableListOf() }.add(gndId to "gnd")
    }

    // Build spanning chain wires for each net
    val allWires = explicitWires.toMutableList()
    val existingPairs =
      explicitWires.map { setOf(it.fromComponentId to it.fromPinId, it.toComponentId to it.toPinId) }.toMutableSet()
    for ((_, termsRaw) in netMembers) {
      val terms = termsRaw.distinct()
      if (terms.size < 2) continue
      for (i in 0 until terms.size - 1) {
        val a = terms[i]
        val b = terms[i + 1]
        val pairKey = setOf(a, b)
        if (existingPairs.add(pairKey)) {
          allWires.add(
            Wire(
              id = "msw_${wireIdx++}",
              fromComponentId = a.first,
              fromPinId = a.second,
              toComponentId = b.first,
              toPinId = b.second,
            ),
          )
        }
      }
    }

    val rawProject =
      CircuitProject(
        id = UUID.randomUUID().toString(),
        name = parsed.title.ifBlank { fallbackTitle },
        description =
          buildString {
            append("Imported from Multisim ($fileName)")
            if (parsed.author.isNotBlank()) append(" • Author: ${parsed.author}")
          },
        components = supportedPlaced,
        wires = allWires,
      )

    val finalProject =
      if (coordStatus == CoordinatePreservationStatus.AUTO_ARRANGED && supportedPlaced.isNotEmpty()) {
        AutoLayoutEngine.plan(rawProject).updatedProject
      } else {
        rawProject
      }

    return MultisimImportResult(
      success = true,
      project = finalProject,
      sourceFileName = fileName,
      containerFormat = containerFormat,
      diagnostics = diagnostics,
      coordinateStatus = coordStatus,
      detectedComponentCount = rawComponents.size,
      detectedNetCount = maxOf(rawNets.size, netMembers.size),
      fullyImportedCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.FULLY_IMPORTED },
      approximatedCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.APPROXIMATED },
      unsupportedComponentCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.UNSUPPORTED_COMPONENT },
      unsupportedInstrumentCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.UNSUPPORTED_VIRTUAL_INSTRUMENT },
      unresolvedConnectionCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.UNRESOLVED_CONNECTION },
      missingModelCount = diagnostics.count { it.severity == MultisimDiagnosticSeverity.MISSING_MODEL },
    )
  }

  private fun hasDistinctCoordinates(comps: List<RawMsComponent>): Boolean {
    if (comps.size <= 1) return true
    val xs = comps.mapNotNull { it.x }.distinct()
    val ys = comps.mapNotNull { it.y }.distinct()
    return xs.size > 1 || ys.size > 1
  }

  private fun scaleCoordinates(comps: List<RawMsComponent>): (RawMsComponent, Int) -> Pair<Float, Float> {
    val xs = comps.mapNotNull { it.x }
    val ys = comps.mapNotNull { it.y }
    val minX = xs.minOrNull() ?: 0f
    val maxX = xs.maxOrNull() ?: minX
    val minY = ys.minOrNull() ?: 0f
    val maxY = ys.maxOrNull() ?: minY
    val spanX = (maxX - minX).coerceAtLeast(1f)
    val spanY = (maxY - minY).coerceAtLeast(1f)
    val maxRawSpan = maxOf(spanX, spanY)
    // Multisim schematics are typically measured in pixels/mils (hundreds to thousands) or inches.
    // Normalize onto a comfortable [-14..14] VoltLab world grid unit span while keeping 0.5f snaps.
    val targetSpan = (comps.size * 3.5f).coerceIn(12f, 28f)
    val scale = targetSpan / maxRawSpan
    val midX = (minX + maxX) * 0.5f
    val midY = (minY + maxY) * 0.5f
    return { c, _ ->
      val gx = (((c.x ?: midX) - midX) * scale * 2f).roundToInt() / 2f
      val gy = (((c.y ?: midY) - midY) * scale * 2f).roundToInt() / 2f
      gx to gy
    }
  }

  private fun normalizeRotationDeg(rawDeg: Int): Int {
    val norm = ((rawDeg % 360) + 360) % 360
    return ((norm + 45) / 90 * 90) % 360
  }

  private fun normalizeNetKey(raw: String): String {
    val clean = raw.trim().uppercase(Locale.ROOT)
    return if (isGroundNetName(clean)) "0" else clean
  }

  private fun isGroundNetName(raw: String): Boolean {
    val up = raw.trim().uppercase(Locale.ROOT)
    return up == "0" || up == "GND" || up == "DGND" || up == "AGND" || up == "GROUND" || up == "VSS_GND"
  }

  private data class ParsedMultisimDoc(
    val title: String,
    val author: String,
    val components: List<RawMsComponent>,
    val nets: List<RawMsNet>,
    val wires: List<Pair<RawMsWireEndpoint, RawMsWireEndpoint>>,
  )

  private class XmlNode(
    val tag: String,
    val attrs: MutableMap<String, String> = linkedMapOf(),
    val children: MutableList<XmlNode> = mutableListOf(),
    var text: String = "",
  ) {
    fun attr(vararg keys: String): String {
      for (k in keys) {
        attrs[k]?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        attrs.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }?.let { return it.trim() }
      }
      return ""
    }

    fun childText(vararg tags: String): String {
      for (t in tags) {
        children.firstOrNull { it.tag.equals(t, ignoreCase = true) }?.let { c ->
          val v = c.text.trim().ifBlank { c.attr("Value", "Text", "Name") }
          if (v.isNotBlank()) return v
        }
      }
      return ""
    }

    fun field(vararg names: String): String =
      attr(*names).ifBlank { childText(*names) }
  }

  private fun parseMultisimXmlTree(xml: String): ParsedMultisimDoc {
    val factory = DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware = false
      isExpandEntityReferences = false
      runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
      runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
      runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
      runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
      runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
    }
    val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml.trimStart())))
    val rootElement = doc.documentElement
      ?: return ParsedMultisimDoc("", "", emptyList(), emptyList(), emptyList())

    fun toXmlNode(el: Element): XmlNode {
      val node = XmlNode(el.tagName)
      val attrs = el.attributes
      for (i in 0 until attrs.length) {
        val attr = attrs.item(i)
        if (attr != null) {
          node.attrs[attr.nodeName] = attr.nodeValue.orEmpty()
        }
      }
      val textParts = StringBuilder()
      val childNodes = el.childNodes
      for (i in 0 until childNodes.length) {
        val ch = childNodes.item(i) ?: continue
        when (ch.nodeType) {
          Node.ELEMENT_NODE -> node.children.add(toXmlNode(ch as Element))
          Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
            val t = ch.nodeValue.orEmpty().trim()
            if (t.isNotEmpty()) {
              if (textParts.isNotEmpty()) textParts.append(' ')
              textParts.append(t)
            }
          }
        }
      }
      node.text = textParts.toString()
      return node
    }

    val docRoot = toXmlNode(rootElement)
    val allNodes = mutableListOf<XmlNode>()
    fun collect(n: XmlNode) {
      allNodes.add(n)
      n.children.forEach { collect(it) }
    }
    collect(docRoot)

    val title = docRoot.field("Title", "CircuitName", "Name", "ProjectName")
    val author = docRoot.field("Author", "CreatedBy")

    val components = mutableListOf<RawMsComponent>()
    val nets = mutableListOf<RawMsNet>()
    val wires = mutableListOf<Pair<RawMsWireEndpoint, RawMsWireEndpoint>>()

    for (node in allNodes) {
      val tagLower = node.tag.lowercase(Locale.ROOT)
      when (tagLower) {
        "component", "device", "part", "virtualinstrument", "instrument", "symbol" -> {
          val id = node.field("ID", "ComponentID", "Id", "InstanceID").ifBlank { "ms_c_${components.size + 1}" }
          val ref = node.field("RefDes", "InstanceName", "Label", "Designator", "Name").ifBlank { id }
          val compName = node.field("ComponentName", "DeviceName", "Title", "SubType")
          val partNo = node.field("PartNumber", "Part", "PartID", "CatalogName")
          val rawType = node.field("Type", "Category", "Family")
          val spiceModel = node.field("SpiceModel", "Model", "ModelName")
          val rawVal =
            node.field("Value", "Resistance", "Capacitance", "Inductance", "Voltage", "Current", "Frequency", "Ratio")
              .ifBlank { extractParamFromProperties(node) }
          val x = node.field("X", "PosX", "LocationX", "CoordX").toFloatOrNull()
          val y = node.field("Y", "PosY", "LocationY", "CoordY").toFloatOrNull()
          val rot = node.field("Orientation", "Rotation", "Angle", "Rot").toFloatOrNull()?.roundToInt() ?: 0
          val flip = node.field("MirroredX", "FlipX", "Mirror").equals("true", ignoreCase = true)

          val pins = mutableListOf<RawMsPin>()
          for (ch in node.children) {
            val cTag = ch.tag.lowercase(Locale.ROOT)
            if (cTag == "pin" || cTag == "terminal" || cTag == "pins" || cTag == "port") {
              if (cTag == "pins") {
                ch.children.forEach { pNode -> parsePinNode(pNode)?.let { pins.add(it) } }
              } else {
                parsePinNode(ch)?.let { pins.add(it) }
              }
            }
          }
          components.add(
            RawMsComponent(
              id = id,
              refDes = ref,
              componentName = compName,
              partNumber = partNo,
              rawType = rawType,
              rawValue = rawVal,
              spiceModel = spiceModel,
              x = x,
              y = y,
              rotationDeg = rot,
              mirroredX = flip,
              pins = pins,
            ),
          )
        }
        "net", "signal", "nodegroup" -> {
          val id = node.field("ID", "NetID", "Id").ifBlank { "NET_${nets.size + 1}" }
          val name = node.field("Name", "NetName", "Label").ifBlank { id }
          val isGnd = node.field("IsGround", "Ground").equals("true", true) || isGroundNetName(name)
          val members = mutableListOf<Pair<String, String>>()
          for (ch in node.children) {
            val cTag = ch.tag.lowercase(Locale.ROOT)
            if (cTag == "connection" || cTag == "pinref" || cTag == "node" || cTag == "member" || cTag == "terminal") {
              val cRef = ch.field("Component", "ComponentID", "RefDes", "Instance", "Part")
              val pRef = ch.field("Pin", "PinID", "PinName", "PinNumber", "Terminal")
              if (cRef.isNotBlank() && pRef.isNotBlank()) {
                members.add(cRef to pRef)
              }
            }
          }
          if (members.isNotEmpty() || isGnd) {
            nets.add(RawMsNet(id = id, name = name, isGround = isGnd, members = members))
          }
        }
        "wire", "connectionline" -> {
          val fromComp = node.field("FromComponent", "SourceComponent", "CompA", "FromRef", "From")
          val fromPin = node.field("FromPin", "SourcePin", "PinA")
          val toComp = node.field("ToComponent", "TargetComponent", "CompB", "ToRef", "To")
          val toPin = node.field("ToPin", "TargetPin", "PinB")
          val netName = node.field("Net", "NetName", "Signal")
          if (fromComp.isNotBlank() && toComp.isNotBlank()) {
            wires.add(
              RawMsWireEndpoint(fromComp, fromPin.ifBlank { "1" }, netName) to
                RawMsWireEndpoint(toComp, toPin.ifBlank { "1" }, netName),
            )
          }
        }
      }
    }

    return ParsedMultisimDoc(
      title = title,
      author = author,
      components = components,
      nets = nets,
      wires = wires,
    )
  }

  private fun parsePinNode(node: XmlNode): RawMsPin? {
    val name = node.field("Name", "PinName", "Label")
    val num = node.field("Number", "Index", "PinNumber", "ID")
    val net = node.field("Net", "NetID", "NetName", "Signal", "Node")
    val x = node.field("X").toFloatOrNull()
    val y = node.field("Y").toFloatOrNull()
    if (name.isBlank() && num.isBlank() && net.isBlank()) return null
    return RawMsPin(name = name, number = num, netRef = net, x = x, y = y)
  }

  private fun extractParamFromProperties(node: XmlNode): String {
    for (ch in node.children) {
      if (ch.tag.equals("Properties", true) || ch.tag.equals("Params", true)) {
        for (p in ch.children) {
          val k = p.field("Name", "Key")
          if (k.equals("Value", true) || k.equals("Resistance", true) || k.equals("Capacitance", true) ||
            k.equals("Inductance", true) || k.equals("Voltage", true)
          ) {
            return p.field("Value", "Text").ifBlank { p.text }
          }
        }
      }
    }
    return ""
  }
}
